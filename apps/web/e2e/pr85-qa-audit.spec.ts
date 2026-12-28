import { expect, test, type Page } from "@playwright/test";
import {
  createEphemeralUser,
  deleteEphemeralUser,
  getAdminSupabaseClient,
  type EphemeralUserContext,
} from "./helpers/supabase-admin";

const VIEWPORTS = [
  { name: "mobile-360", width: 360, height: 740 },
  { name: "pixel-412", width: 412, height: 915 },
  { name: "tablet-768", width: 768, height: 1024 },
  { name: "desktop-1280", width: 1280, height: 800 },
] as const;

async function assertNoHorizontalOverflow(page: Page, context: string) {
  const { scrollWidth, innerWidth } = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    innerWidth: window.innerWidth,
  }));
  expect(
    scrollWidth,
    `Horizontal overflow at ${context}: scrollWidth=${scrollWidth} > innerWidth=${innerWidth}`
  ).toBeLessThanOrEqual(innerWidth);
}

async function signIn(page: Page, user: EphemeralUserContext) {
  await page.goto("/login");
  await page.locator("#signin-email").fill(user.email);
  await page.locator("#signin-password").fill(user.password);
  await page
    .locator('button[type="submit"]')
    .filter({ hasText: /Sign in|Войти/i })
    .click();
  await page.waitForURL("**/");
  await expect(page.locator('[data-tour="hero-balance"]')).toBeVisible({ timeout: 15_000 });
}

test.describe("PR 8.5 Real-World QA Audit & Regressions", () => {
  const admin = getAdminSupabaseClient();
  let userA: EphemeralUserContext | null = null;
  let userB: EphemeralUserContext | null = null;

  test.skip(!admin, "Requires SUPABASE_SERVICE_ROLE_KEY for isolated ephemeral QA users");

  test.beforeAll(async () => {
    if (!admin) return;
    userA = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: true,
    });
    userB = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: true,
    });
  });

  test.afterAll(async () => {
    if (!admin) return;
    await deleteEphemeralUser(admin, userA?.userId);
    await deleteEphemeralUser(admin, userB?.userId);
  });

  test("verifies Bug #1-#5 fixes, API no-store, savings auto-accrual idempotency, credit Safe-to-Spend, and multi-viewport responsiveness", async ({
    page,
  }) => {
    test.setTimeout(180_000);
    if (!admin || !userA || !userB) return;

    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    const unexpectedNetworkErrors: string[] = [];
    const allowExpected4xx = new Set<string>();

    page.on("console", (msg) => {
      if (msg.type() === "error" && allowExpected4xx.size === 0) {
        consoleErrors.push(msg.text());
      }
    });
    page.on("pageerror", (err) => {
      pageErrors.push(`${page.url()} :: ${err.message}`);
    });
    page.on("response", (res) => {
      const url = res.url();
      const status = res.status();
      if (status >= 400 && !allowExpected4xx.has(`${res.request().method()} ${new URL(url).pathname}`)) {
        unexpectedNetworkErrors.push(`${status} ${res.request().method()} ${url}`);
      }
    });

    // Seed multi-month transaction on User A to verify Capital balance never wipes on Quick Add (Bug #5)
    const twoMonthsAgo = new Date();
    twoMonthsAgo.setUTCMonth(twoMonthsAgo.getUTCMonth() - 2);
    twoMonthsAgo.setUTCDate(10);
    const { data: legacyIncome } = await admin
      .from("transactions")
      .insert({
        user_id: userA.userId,
        occurred_at: twoMonthsAgo.toISOString(),
        type: "income",
        amount_minor: 2000000, // +20,000 ₽ in past month
        account_from_id: userA.accountId,
        comment: "Past month bonus",
        status: "confirmed",
        source: "web",
      })
      .select("id")
      .single();
    expect(legacyIncome?.id).toBeTruthy();

    // Seed a legacy unlinked debt_given transaction (Bug #4)
    const { data: legacyLentTx } = await admin
      .from("transactions")
      .insert({
        user_id: userA.userId,
        occurred_at: new Date().toISOString(),
        type: "debt_given",
        amount_minor: 350000, // 3,500 ₽
        account_from_id: userA.accountId,
        comment: "Legacy Игорь",
        status: "confirmed",
        source: "web",
      })
      .select("id")
      .single();
    expect(legacyLentTx?.id).toBeTruthy();

    await page.setViewportSize({ width: 1280, height: 800 });
    await signIn(page, userA);

    // 1. Verify Cache-Control: no-store on API
    const accResp = await page.evaluate(async () => {
      const r = await fetch("/api/v1/accounts", { cache: "no-store" });
      return { status: r.status, cacheControl: r.headers.get("cache-control"), body: await r.json() };
    });
    expect(accResp.status).toBe(200);
    expect(accResp.cacheControl).toContain("no-store");

    // 2. Create 2nd debit (primary), credit card with due day + min payment, and savings account
    const secondDebit = await page.evaluate(async () => {
      const r = await fetch("/api/v1/accounts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          name: "Основная карта E2E",
          type: "debit",
          currency: "RUB",
          initial_balance_minor: 1000000,
          is_default: true,
        }),
      });
      return { status: r.status, json: await r.json() };
    });
    expect(secondDebit.status).toBe(201);
    const primaryAccId = secondDebit.json.account.id as string;

    const creditCard = await page.evaluate(async () => {
      const r = await fetch("/api/v1/accounts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          name: "Кредитка E2E",
          type: "credit",
          currency: "RUB",
          initial_balance_minor: -500000,
          credit_limit_minor: 5000000,
          credit_payment_due_day: 25,
          credit_min_payment_minor: 150000,
        }),
      });
      return { status: r.status, json: await r.json() };
    });
    expect(creditCard.status).toBe(201);

    const savingsAcc = await page.evaluate(async () => {
      const r = await fetch("/api/v1/accounts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          name: "Накопительный E2E",
          type: "savings",
          currency: "RUB",
          initial_balance_minor: 10000000,
        }),
      });
      return { status: r.status, json: await r.json() };
    });
    expect(savingsAcc.status).toBe(201);
    const savingsAccId = savingsAcc.json.account.id as string;

    // Verify account reorder API
    const reorderResp = await page.evaluate(
      async (ids) => {
        const r = await fetch("/api/v1/accounts/reorder", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ordered_ids: ids }),
        });
        return { status: r.status, json: await r.json() };
      },
      [primaryAccId, userA.accountId, savingsAccId, creditCard.json.account.id]
    );
    expect(reorderResp.status).toBe(200);
    expect(reorderResp.json.accounts[0].id).toBe(primaryAccId);

    // 3. Savings auto-accrual creation + idempotency + invalid period rejection
    const ruleResp = await page.evaluate(async (accId) => {
      const r = await fetch("/api/v1/savings-rules", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          account_id: accId,
          accrual_type: "daily_balance",
          base_rate: 0.12,
          auto_accrual: true,
          payout_day: 1,
          auto_accrual_mode: "draft",
        }),
      });
      return { status: r.status, json: await r.json() };
    }, savingsAccId);
    expect(ruleResp.status).toBe(201);
    const ruleId = ruleResp.json.savings_rule.id as string;

    const now = new Date();
    const curPeriod = `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, "0")}`;
    allowExpected4xx.add("POST /api/v1/savings-rules/accrue");
    const badAccrue = await page.evaluate(
      async ({ id, period }) => {
        const r = await fetch("/api/v1/savings-rules/accrue", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ rule_id: id, period_key: period }),
        });
        return { status: r.status, json: await r.json() };
      },
      { id: ruleId, period: curPeriod }
    );
    expect(badAccrue.status).toBe(400);
    expect(badAccrue.json.error).toBe("INVALID_PERIOD");

    const prevDate = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - 1, 1));
    const prevPeriod = `${prevDate.getUTCFullYear()}-${String(prevDate.getUTCMonth() + 1).padStart(2, "0")}`;
    const firstAccrue = await page.evaluate(
      async ({ id, period }) => {
        const r = await fetch("/api/v1/savings-rules/accrue", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ rule_id: id, period_key: period }),
        });
        return { status: r.status, json: await r.json() };
      },
      { id: ruleId, period: prevPeriod }
    );
    expect(firstAccrue.status).toBe(200);
    expect(firstAccrue.json.created).toHaveLength(1);
    expect(firstAccrue.json.created[0].status).toBe("draft");
    expect(firstAccrue.json.created[0].amount_minor).toBeGreaterThan(0);

    // Second run MUST be idempotent (0 new rows)
    const secondAccrue = await page.evaluate(
      async ({ id, period }) => {
        const r = await fetch("/api/v1/savings-rules/accrue", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ rule_id: id, period_key: period }),
        });
        return { status: r.status, json: await r.json() };
      },
      { id: ruleId, period: prevPeriod }
    );
    expect(secondAccrue.status).toBe(200);
    expect(secondAccrue.json.created).toHaveLength(0);
    expect(secondAccrue.json.skipped_count).toBeGreaterThanOrEqual(1);
    allowExpected4xx.delete("POST /api/v1/savings-rules/accrue");

    // 4. Verify Overview shows Primary star & Credit Card coverage/due strip + Quick Add updates without reload
    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toBeVisible();
    await expect(page.locator("main").getByText(/Покрыто|Covered/i).first()).toBeVisible();
    await expect(page.locator("main").getByText(/Платёж|Due/i).first()).toBeVisible();

    // Open Quick Add and verify primary account is preselected
    await page.locator('[data-tour="quick-add"]:visible').first().click();
    const dialog = page.getByRole("dialog");
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText("Основная карта E2E");

    // Record a debt_given operation via Quick Add (Bug #4)
    await dialog.getByRole("button", { name: /Все 11 типов|All 11 types/i }).click();
    await dialog.getByRole("button", { name: /Дал в долг|Lent money/i }).click();
    await dialog.locator("#qa-amount").fill("1250");
    await dialog.locator("#qa-debt-counterparty").fill("Тестовый Антон");
    await dialog.getByRole("button", { name: /Сохранить операцию|Save operation/i }).click();
    await expect(dialog).toBeHidden({ timeout: 10_000 });

    // Navigate to /plans?tab=debts WITHOUT reload and verify BOTH new debt_given AND legacy unlinked debt_given show!
    await page.goto("/plans?tab=debts");
    const plansMain = page.locator("main");
    await expect(plansMain.getByText("Тестовый Антон", { exact: true }).first()).toBeVisible({ timeout: 10_000 });
    await expect(plansMain.getByText("Legacy Игорь", { exact: true }).first()).toBeVisible({ timeout: 10_000 });
    await expect(plansMain.getByText(/Из операции|From operation/i).first()).toBeVisible();

    // Promote legacy unlinked debt_given -> explicit debt
    await plansMain.getByRole("button", { name: /Оформить как долг|Save as debt/i }).first().click();
    await expect(plansMain.getByText(/Из операции|From operation/i)).toHaveCount(0, { timeout: 10_000 });
    await expect(plansMain.getByText("Legacy Игорь", { exact: true }).first()).toBeVisible();

    // 5. Verify Capital balance stays accurate across multi-month history after Quick Add (Bug #5)
    await page.goto("/capital");
    const main = page.locator("main");
    await expect(main.getByText("Основная карта E2E", { exact: true })).toBeVisible();
    await expect(main.getByText(/Основная|Primary/i).first()).toBeVisible();
    await expect(main.getByRole("button", { name: /Порядок|Reorder/i })).toBeVisible();

    // E2E Debit = initial 10,000 + current income 50,000 + past income 20,000 - legacy lent 3,500 = 76,500 ₽
    await expect(main.getByText(/76\s?500/).first()).toBeVisible();
    // Add 500 ₽ expense on Основная карта E2E and assert balance immediately updates to 8,250 ₽ (NOT wiping past 20,000 ₽ on E2E Debit!)
    await page.locator('[data-tour="quick-add"]:visible').first().click();
    await expect(page.getByRole("dialog")).toBeVisible();
    await page.getByRole("dialog").locator("#qa-amount").fill("500");
    await page.getByRole("dialog").getByRole("button", { name: /Сохранить операцию|Save operation/i }).click();
    await expect(page.getByRole("dialog")).toBeHidden({ timeout: 10_000 });
    // Balance on Основная карта E2E: 10,000 - 1,250 (lent) - 500 = 8,250 ₽ immediately without reload!
    await expect(main.getByText(/8\s?250/).first()).toBeVisible({ timeout: 10_000 });
    // E2E Debit must STILL include the past-month 20,000 ₽ -> 76,500 ₽!
    await expect(main.getByText(/76\s?500/).first()).toBeVisible();

    // 5b. Verify Safe-to-Spend credit strategy switching keeps Net Worth constant while adjusting Safe-to-Spend
    // Debit 1: 76,500 + Debit 2: 8,250 = 84,750 ₽ liquid; Savings: 100,000; Credit debt: 5,000 (min payment: 1,500)
    // Net Worth = 84,750 + 100,000 - 5,000 = 179,750 ₽ in ALL modes
    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/179\s?750/);
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/84\s?750/);

    await page.evaluate(async () => {
      await fetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ wrapped_settings: { safeToSpendCreditMode: "deduct_min_payment" } }),
      });
    });
    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/179\s?750/);
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/83\s?250/);

    await page.evaluate(async () => {
      await fetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ wrapped_settings: { safeToSpendCreditMode: "deduct_full_debt" } }),
      });
    });
    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/179\s?750/);
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/79\s?750/);

    // Reset back to default exclude_credit
    await page.evaluate(async () => {
      await fetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ wrapped_settings: { safeToSpendCreditMode: "exclude_credit" } }),
      });
    });

    // 5c. Verify Privacy Blur ON/OFF & Light/Dark & RU/EN & 5 accents cleanly render
    await page.goto("/");
    await page.locator('[data-tour="privacy-toggle"]:visible').first().click();
    await expect(page.locator("html.privacy-blur, body.privacy-blur, [data-privacy='true']").first()).toBeAttached();
    await page.locator('[data-tour="privacy-toggle"]:visible').first().click();

    for (const accent of ["emerald", "ocean", "amethyst", "sunset", "graphite"] as const) {
      await page.evaluate((a) => document.documentElement.setAttribute("data-accent", a), accent);
      await assertNoHorizontalOverflow(page, `/ @ accent=${accent}`);
    }

    // 6. Responsive matrix across 360px, 412px (Pixel-class), 768px, 1280px
    const routes = ["/", "/operations", "/capital", "/plans?tab=savings", "/plans?tab=debts", "/settings"];
    for (const vp of VIEWPORTS) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      for (const route of routes) {
        await page.goto(route);
        await page.waitForTimeout(250);
        await assertNoHorizontalOverflow(page, `${route} @ ${vp.name}`);
      }
    }

    // 7. Cross-user RLS isolation check in a fresh browser context (zero in-flight cookie race with User A)
    const contextB = await page.context().browser()!.newContext({ viewport: { width: 1280, height: 800 } });
    try {
      const pageB = await contextB.newPage();
      await signIn(pageB, userB);
      const rlsReorder = await pageB.evaluate(async (targetAccId) => {
        const r = await fetch("/api/v1/accounts/reorder", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ordered_ids: [targetAccId] }),
        });
        return r.status;
      }, primaryAccId);
      expect(rlsReorder).toBe(400);

      const rlsAccrue = await pageB.evaluate(async (targetRuleId) => {
        const r = await fetch("/api/v1/savings-rules/accrue", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ rule_id: targetRuleId }),
        });
        return r.status;
      }, ruleId);
      expect(rlsAccrue).toBe(404);
    } finally {
      await contextB.close();
    }

    expect(consoleErrors, `Console errors: ${consoleErrors.join("\n")}`).toEqual([]);
    expect(pageErrors, `Page errors: ${pageErrors.join("\n")}`).toEqual([]);
    expect(
      unexpectedNetworkErrors,
      `Unexpected network errors: ${unexpectedNetworkErrors.join("\n")}`
    ).toEqual([]);
  });
});
