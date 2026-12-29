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

test.describe("v1.7.0 Receipt Multi-Category Splits & Bulk Edit", () => {
  const admin = getAdminSupabaseClient();
  let user: EphemeralUserContext | null = null;
  const accMainId = "17000000-0000-4000-8000-000000000101";
  const accAltId = "17000000-0000-4000-8000-000000000102";
  const catFoodId = "17000000-0000-4000-8000-000000000201";
  const catHomeId = "17000000-0000-4000-8000-000000000202";
  const catFunId = "17000000-0000-4000-8000-000000000203";

  test.skip(!admin, "Requires SUPABASE_SERVICE_ROLE_KEY for isolated ephemeral QA users");

  test.beforeAll(async () => {
    if (!admin) return;
    user = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: false,
    });

    await admin
      .from("profiles")
      .update({ base_currency: "RUB", locale: "en" })
      .eq("id", user.userId);

    const { error: accErr } = await admin.from("accounts").insert([
      {
        id: accMainId,
        user_id: user.userId,
        name: "Main Card",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 100_000, // 1,000.00 RUB
        credit_limit_minor: 0,
        is_active: true,
        is_default: true,
        sort_order: 0,
      },
      {
        id: accAltId,
        user_id: user.userId,
        name: "Alt Wallet",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 200_000, // 2,000.00 RUB
        credit_limit_minor: 0,
        is_active: true,
        is_default: false,
        sort_order: 1,
      },
    ]);
    if (accErr) throw accErr;

    const { error: catErr } = await admin.from("categories").insert([
      {
        id: catFoodId,
        user_id: user.userId,
        name: "Groceries",
        kind: "expense",
        is_passive: false,
        sort_order: 0,
      },
      {
        id: catHomeId,
        user_id: user.userId,
        name: "Household",
        kind: "expense",
        is_passive: false,
        sort_order: 1,
      },
      {
        id: catFunId,
        user_id: user.userId,
        name: "Fun",
        kind: "expense",
        is_passive: false,
        sort_order: 2,
      },
    ]);
    if (catErr) throw catErr;
  });

  test.afterAll(async () => {
    if (admin && user) {
      await deleteEphemeralUser(admin, user.userId);
    }
  });

  test("split receipt creation, no balance double-count, search/filter, bulk edit/delete + undo, export & responsive", async ({
    page,
  }) => {
    test.setTimeout(120_000);
    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });
    page.on("pageerror", (err) => pageErrors.push(err.message));

    await signIn(page, user!);

    // 1. Create a split expense via authenticated API (500 = 350 Groceries + 150 Household)
    const nowIso = new Date().toISOString();
    const createSplitRes = await page.request.post("/api/v1/transactions", {
      data: {
        occurred_at: nowIso,
        type: "expense",
        amount_minor: 50_000,
        account_from_id: accMainId,
        comment: "Hypermarket Run",
        status: "confirmed",
        source: "web",
        splits: [
          { category_id: catFoodId, amount_minor: 35_000, comment: "Fresh apples" },
          { category_id: catHomeId, amount_minor: 15_000, comment: "Laundry soap" },
        ],
      },
    });
    expect(createSplitRes.status()).toBe(201);
    const splitTxId = ((await createSplitRes.json()) as { transaction: { id: string } }).transaction.id;

    // 2. Also create a second normal transaction for bulk operations
    const createSingleRes = await page.request.post("/api/v1/transactions", {
      data: {
        occurred_at: nowIso,
        type: "expense",
        amount_minor: 10_000,
        account_from_id: accMainId,
        category_id: catFoodId,
        comment: "Morning espresso",
        status: "confirmed",
        source: "web",
      },
    });
    expect(createSingleRes.status()).toBe(201);

    // 3. Reload Overview: Net Worth = (1000 + 2000) - 500 - 100 = 2,400.00 (no double count!)
    await page.reload();
    await expect(page.locator('main [data-tour="hero-balance"]').first()).toContainText(/2[\s\u00A0,]400/);
    await expect(page.locator("main").getByText("Split (2)").first()).toBeVisible();

    // 4. Open Operations & verify split chips + search by split comment + category filter
    await page.goto("/operations");
    await expect(page.locator("main").getByText("Split (2)").first()).toBeVisible();
    await expect(page.locator("main").getByText("Hypermarket Run").first()).toBeVisible();

    // Verify search finds split tx via split line comment ("Laundry soap")
    const searchInput = page.locator("main input[type='search'], main input[placeholder*='Search']").first();
    await searchInput.fill("Laundry");
    await expect(page.locator("main").getByText("Hypermarket Run").first()).toBeVisible({ timeout: 10_000 });
    await expect(page.locator("main").getByText("Morning espresso")).toHaveCount(0);
    await searchInput.fill("");
    await expect(page.locator("main").getByText("Morning espresso").first()).toBeVisible({ timeout: 10_000 });

    // 5. Filter by split category via URL param
    await page.goto(`/operations?category=${catHomeId}`);
    await expect(page.locator("main").getByText("Hypermarket Run").first()).toBeVisible();
    await expect(page.locator("main").getByText("Morning espresso")).toHaveCount(0);

    // 6. Verify Quick Add split editor renders when clicking the split tx
    await page.locator("main").getByText("Hypermarket Run").first().click();
    await expect(page.getByText(/Split receipt \(2\)/)).toBeVisible();
    await expect(page.getByText("Split matches total")).toBeVisible();
    await page.getByRole("button", { name: /Close|Закрыть/i }).first().click();

    // 7. Verify JSON & CSV export include splits without doubling amount
    const expJsonRes = await page.request.get("/api/v1/export/json");
    expect(expJsonRes.status()).toBe(200);
    const expJson = (await expJsonRes.json()) as { transaction_splits: unknown[] };
    expect(expJson.transaction_splits).toHaveLength(2);

    const expCsvRes = await page.request.get("/api/v1/export/csv");
    expect(expCsvRes.status()).toBe(200);
    const csvText = await expCsvRes.text();
    expect(csvText).toContain("split_id");
    expect(csvText).toContain("350.00");
    expect(csvText).toContain("150.00");
    expect(csvText).toContain("Laundry soap");

    // 8. Multi-select bulk delete + Undo on /operations
    await page.goto("/operations");
    await page.locator("main").getByRole("button", { name: "Select" }).click();
    await page.locator("main").getByRole("button", { name: "Select all" }).click();
    await expect(page.getByText("Selected: 2")).toBeVisible();
    await page.getByRole("region", { name: "Selected: 2" }).getByRole("button", { name: "Delete" }).click();
    await page.getByRole("dialog").getByRole("button", { name: "Delete" }).click();
    await expect(page.getByText("Deleted 2 operations.")).toBeVisible({ timeout: 10_000 });
    await page.getByRole("button", { name: "Undo" }).click();
    await expect(page.getByText("Restored 2 operations.")).toBeVisible({ timeout: 10_000 });
    await expect(page.locator("main").getByText("Hypermarket Run").first()).toBeVisible({ timeout: 10_000 });

    // 9. Verify bulk category update via API skips non-splittable? Here changes both to Fun (clears splits)
    const bulkCatRes = await page.request.post("/api/v1/transactions/bulk", {
      data: { action: "update", ids: [splitTxId], category_id: catFunId, account_from_id: accAltId },
    });
    expect(bulkCatRes.status()).toBe(200);
    const listAfter = await page.request.get(`/api/v1/transactions?category_id=${catFunId}`);
    const listJson = (await listAfter.json()) as {
      transactions: Array<{ id: string; account_from_id: string; splits?: unknown[] }>;
    };
    const updatedTx = listJson.transactions.find((t) => t.id === splitTxId);
    expect(updatedTx?.account_from_id).toBe(accAltId);
    expect(updatedTx?.splits ?? []).toHaveLength(0);

    // 10. Responsive horizontal overflow check across 360px, 412px, 768px, 1280px
    for (const width of [360, 412, 768, 1280]) {
      await page.setViewportSize({ width, height: 844 });
      await page.goto("/operations");
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth > document.documentElement.clientWidth + 1
      );
      expect(overflow, `Unexpected horizontal overflow at ${width}px`).toBe(false);
    }

    expect(pageErrors, "Uncaught page errors").toEqual([]);
    expect(
      consoleErrors.filter((e) => !e.includes("favicon")),
      "Browser console errors"
    ).toEqual([]);
  });
});
