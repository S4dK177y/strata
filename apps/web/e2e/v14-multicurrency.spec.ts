import { expect, test, type Page } from "@playwright/test";
import {
  createEphemeralUser,
  deleteEphemeralUser,
  getAdminSupabaseClient,
  type EphemeralUserContext,
} from "./helpers/supabase-admin";

async function signIn(page: Page, user: EphemeralUserContext) {
  await page.goto("/login");
  await page.locator("#signin-email").fill(user.email);
  await page.locator("#signin-password").fill(user.password);
  await page
    .locator('button[type="submit"]')
    .filter({ hasText: /Sign in|Войти/i })
    .click();
  await page.waitForURL("**/");
  await expect(page.locator('main [data-tour="hero-balance"]')).toBeVisible({ timeout: 15_000 });
}

test.describe("v1.4.0 Multi-Currency Conversion in Net Worth", () => {
  const admin = getAdminSupabaseClient();
  let user: EphemeralUserContext | null = null;

  test.skip(!admin, "Requires SUPABASE_SERVICE_ROLE_KEY for isolated ephemeral QA users");

  test.beforeAll(async () => {
    if (!admin) return;
    user = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: false,
    });

    const { error: profileErr } = await admin
      .from("profiles")
      .update({ base_currency: "RUB", locale: "ru" })
      .eq("id", user.userId);
    if (profileErr) throw profileErr;

    const rubId = "10000000-0000-4000-8000-000000000101";
    const usdId = "10000000-0000-4000-8000-000000000102";
    const eurId = "10000000-0000-4000-8000-000000000103";

    const { error: accErr } = await admin.from("accounts").insert([
      {
        id: rubId,
        user_id: user.userId,
        name: "RUB Main",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 10_000_000, // 100,000.00 RUB
        credit_limit_minor: 0,
        is_active: true,
        is_default: true,
        sort_order: 0,
      },
      {
        id: usdId,
        user_id: user.userId,
        name: "USD Card",
        type: "debit",
        currency: "USD",
        initial_balance_minor: 100_000, // $1,000.00
        credit_limit_minor: 0,
        is_active: true,
        is_default: false,
        sort_order: 1,
      },
      {
        id: eurId,
        user_id: user.userId,
        name: "EUR Vault",
        type: "savings",
        currency: "EUR",
        initial_balance_minor: 20_000, // €200.00
        credit_limit_minor: 0,
        is_active: true,
        is_default: false,
        sort_order: 2,
      },
    ]);
    if (accErr) throw accErr;

    const nowIso = new Date().toISOString();
    const { error: txErr } = await admin.from("transactions").insert({
      user_id: user.userId,
      occurred_at: nowIso,
      type: "expense",
      amount_minor: 2_500, // $25.00
      account_from_id: usdId,
      comment: "USD Coffee",
      status: "confirmed",
      source: "web",
    });
    if (txErr) throw txErr;
  });

  test.afterAll(async () => {
    if (!admin) return;
    await deleteEphemeralUser(admin, user?.userId);
  });

  test("handles missing rates, manual overrides, cross-rate base switch, Privacy Blur & responsive layout", async ({
    page,
  }) => {
    test.setTimeout(120_000);
    if (!admin || !user) return;

    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });
    page.on("pageerror", (err) => pageErrors.push(err.message));

    await signIn(page, user);

    // 1. Before any rates are set, Hero shows missing-rate warning for EUR and USD
    const hero = page.locator('main [data-tour="hero-balance"]');
    const warningLink = hero.locator('a[href="/settings#exchange-rates"]');
    await expect(warningLink).toBeVisible();
    await expect(warningLink).toContainText(/EUR/);
    await expect(warningLink).toContainText(/USD/);
    // Unconverted foreign funds must NOT be summed into RUB Net Worth (stays 100 000,00 ₽)
    await expect(hero).toContainText(/100[\s\u00A0\u202F]?000,00/);

    // Check desktop & mobile horizontal overflow
    await page.setViewportSize({ width: 1280, height: 800 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth + 1)).toBe(true);
    await page.setViewportSize({ width: 360, height: 800 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth + 1)).toBe(true);
    await page.setViewportSize({ width: 1280, height: 800 });

    // 2. Navigate to Settings -> Exchange Rates and set manual override USD = 90
    await warningLink.click();
    await page.waitForURL("**/settings**");
    const fxCard = page.locator("#exchange-rates");
    await expect(fxCard).toBeVisible();

    const usdInput = fxCard.locator('input[aria-label="USD → RUB"]');
    await usdInput.fill("90");
    await fxCard.locator("button").filter({ hasText: /Сохранить курсы|Save rates/i }).click();
    await expect(fxCard).toContainText("1 USD = 90 RUB");

    // 3. Overview now converts USD ($975 * 90 = 87 750 ₽) + RUB (100 000 ₽) = 187 750,00 ₽
    //    EUR still lacks a rate so banner stays visible for EUR only
    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/187[\s\u00A0\u202F]?750,00/);
    const heroWarnAfter = page.locator('main [data-tour="hero-balance"] a[href="/settings#exchange-rates"]');
    await expect(heroWarnAfter).toBeVisible();
    await expect(heroWarnAfter).toContainText(/EUR/);
    await expect(heroWarnAfter).not.toContainText(/USD/);
    await expect(page.locator("main")).toContainText(/≈[\s\u00A0\u202F]?87[\s\u00A0\u202F]?750/);

    // 4. Capital shows converted portfolio total and native + ≈ equivalent on USD account
    await page.goto("/capital");
    await expect(page.locator("main")).toContainText(/187[\s\u00A0\u202F]?750/);
    await expect(page.locator("main")).toContainText(/975/);
    await expect(page.locator("main")).toContainText(/≈[\s\u00A0\u202F]?87[\s\u00A0\u202F]?750/);

    // 5. Operations converts $25 expense to ≈ −2 250 ₽ in period summary & row
    await page.goto("/operations");
    await expect(page.locator("main")).toContainText(/2[\s\u00A0\u202F]?250/);
    await expect(page.locator("main")).toContainText(/25/);

    // 6. Privacy Blur toggles cleanly on converted equivalents
    await page.goto("/");
    const privacyBtn = page.locator('main [data-tour="hero-balance"] button[aria-pressed]').first();
    await privacyBtn.click();
    await expect(privacyBtn).toHaveAttribute("aria-pressed", "true");
    await privacyBtn.click();
    await expect(privacyBtn).toHaveAttribute("aria-pressed", "false");

    // 7. Switching base_currency to USD re-bases cross-rates (100,000 RUB / 90 ≈ $1,111.11 + $975 = $2,086.11)
    const switchRes = await page.request.patch("/api/v1/me", {
      data: {
        base_currency: "USD",
      },
    });
    expect(switchRes.ok()).toBe(true);

    await page.goto("/");
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText(/2[\s\u00A0\u202F]?086[,.]11/);
    await expect(page.locator('main [data-tour="hero-balance"]')).toContainText("$");

    expect(consoleErrors).toEqual([]);
    expect(pageErrors).toEqual([]);
  });
});
