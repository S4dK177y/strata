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

test.describe("v1.1.0 Atomic Transaction + Debt Creation", () => {
  const admin = getAdminSupabaseClient();
  let user: EphemeralUserContext | null = null;

  test.skip(!admin, "Requires SUPABASE_SERVICE_ROLE_KEY for isolated ephemeral QA users");

  test.beforeAll(async () => {
    if (!admin) return;
    user = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: true,
    });
  });

  test.afterAll(async () => {
    if (!admin) return;
    await deleteEphemeralUser(admin, user?.userId);
  });

  test("QuickAdd and DebtFormDialog use single atomic POST /api/v1/transactions/with-debt + live RPC rollback/idempotency", async ({
    page,
  }) => {
    test.setTimeout(120_000);
    if (!admin || !user || !user.accountId) return;

    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    const atomicCalls: number[] = [];
    const separateDebtPosts: string[] = [];

    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });
    page.on("pageerror", (err) => pageErrors.push(err.message));
    page.on("response", (res) => {
      const req = res.request();
      if (req.method() !== "POST") return;
      const pathname = new URL(res.url()).pathname;
      if (pathname === "/api/v1/transactions/with-debt") {
        atomicCalls.push(res.status());
      } else if (pathname === "/api/v1/debts") {
        separateDebtPosts.push(`${res.status()} ${pathname}`);
      }
    });

    await signIn(page, user);

    // 1. Create debt_given via QuickAddDialog -> MUST use atomic endpoint (0 separate POST /api/v1/debts)
    await page.locator('[data-tour="quick-add"]').first().click();
    const dialog = page.locator("dialog[open]");
    await expect(dialog).toBeVisible();

    // Expand extended types and select "Дал в долг" / "Lent money"
    await dialog.getByRole("button", { name: /Все 11 типов|All 11 types/i }).click();
    await dialog.getByRole("button", { name: /Дал в долг|Lent money/i }).click();
    await dialog.locator("#qa-amount").fill("1500");
    await dialog.getByPlaceholder(/Макс|Max|Имя или заметка|Name or note/i).first().fill("E2E Алексей");
    await dialog.locator('button[type="submit"]').click();
    await expect(dialog).toBeHidden({ timeout: 10_000 });

    expect(atomicCalls).toEqual([201]);
    expect(separateDebtPosts).toEqual([]);

    // Verify in live Supabase: 1 debt + 1 linked transaction
    const { data: debtsAfterQa } = await admin
      .from("debts")
      .select("id, direction, counterparty, amount_minor")
      .eq("user_id", user.userId)
      .is("deleted_at", null);
    expect(debtsAfterQa).toHaveLength(1);
    expect(debtsAfterQa![0]?.direction).toBe("lent");
    expect(debtsAfterQa![0]?.amount_minor).toBe(150000);

    const { data: txsAfterQa } = await admin
      .from("transactions")
      .select("id, type, debt_id, amount_minor")
      .eq("user_id", user.userId)
      .in("type", ["debt_given", "debt_borrowed"])
      .is("deleted_at", null);
    expect(txsAfterQa).toHaveLength(1);
    expect(txsAfterQa![0]?.type).toBe("debt_given");
    expect(txsAfterQa![0]?.debt_id).toBe(debtsAfterQa![0]?.id);

    // 2. Verify live UI visibility on /operations and /plans?tab=debts
    await page.goto("/operations");
    await expect(page.getByText("E2E Алексей").first()).toBeVisible({ timeout: 10_000 });

    await page.goto("/plans?tab=debts");
    await expect(page.getByText("E2E Алексей").first()).toBeVisible({ timeout: 10_000 });

    // 2.5. Create borrowed debt with linked account operation via DebtFormDialog -> ALSO atomic
    await page
      .getByRole("button", { name: /New debt|Новый долг|Добавить долг|Add debt/i })
      .first()
      .click();
    const debtDialog = page.locator("dialog[open]");
    await expect(debtDialog).toBeVisible();
    await debtDialog.getByRole("button", { name: /Я должен|I owe|Borrowed/i }).click();
    await debtDialog.locator("#debt-counterparty").fill("E2E Дмитрий");
    await debtDialog.locator("#debt-amount").fill("900");
    await debtDialog.locator("#debt-create-tx").click();
    await debtDialog.locator('button[type="submit"]').click();
    await expect(debtDialog).toBeHidden({ timeout: 10_000 });

    expect(atomicCalls).toEqual([201, 201]);
    expect(separateDebtPosts).toEqual([]);
    await expect(page.getByText("E2E Дмитрий").first()).toBeVisible({ timeout: 10_000 });

    // 3. Direct API negative, rollback & idempotency checks against REAL Supabase RPC
    const debtId = crypto.randomUUID();
    const txId = crypto.randomUUID();
    const dupHash = `e2e-atomic-hash-${Date.now()}`;

    const apiResult = await page.evaluate(
      async ({ accountId, debtId, txId, dupHash }) => {
        const post = async (body: unknown) => {
          const r = await fetch("/api/v1/transactions/with-debt", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(body),
          });
          return { status: r.status, json: await r.json() };
        };

        const payload = {
          debt_id: debtId,
          transaction_id: txId,
          occurred_at: new Date().toISOString(),
          type: "debt_borrowed",
          amount_minor: 250000,
          account_from_id: accountId,
          comment: "E2E Заём",
          status: "confirmed",
          source: "web",
          external_hash: dupHash,
          debt: {
            counterparty: "E2E Мария",
            due_date: null,
            manual_repaid_minor: 0,
            comment: "E2E Заём",
          },
        };

        const created = await post(payload);
        const replay = await post(payload);
        const mismatch = await post({ ...payload, amount_minor: 300000 });
        const invalidType = await post({ ...payload, type: "expense" });
        const invalidRef = await post({
          ...payload,
          debt_id: crypto.randomUUID(),
          transaction_id: crypto.randomUUID(),
          external_hash: `${dupHash}-ref`,
          account_from_id: "99999999-0000-4000-8000-999999999999",
        });
        const dupExternalHash = await post({
          ...payload,
          debt_id: crypto.randomUUID(),
          transaction_id: crypto.randomUUID(),
          external_hash: dupHash,
          debt: { ...payload.debt, counterparty: "Orphan Attempt" },
        });

        return { created, replay, mismatch, invalidType, invalidRef, dupExternalHash };
      },
      { accountId: user.accountId, debtId, txId, dupHash }
    );

    expect(apiResult.created.status).toBe(201);
    expect(apiResult.created.json.idempotent_replay).toBe(false);
    expect(apiResult.replay.status).toBe(200);
    expect(apiResult.replay.json.idempotent_replay).toBe(true);
    expect(apiResult.mismatch.status).toBe(409);
    expect(apiResult.invalidType.status).toBe(400);
    expect(apiResult.invalidRef.status).toBe(400);
    expect(apiResult.dupExternalHash.status).toBe(409);

    // Crucial: zero orphan debts or duplicate transactions in live Supabase!
    const { data: finalDebts } = await admin
      .from("debts")
      .select("id, counterparty")
      .eq("user_id", user.userId)
      .is("deleted_at", null);
    expect(finalDebts).toHaveLength(3);
    expect(finalDebts!.some((d) => d.counterparty === "Orphan Attempt")).toBe(false);

    const { data: finalTxs } = await admin
      .from("transactions")
      .select("id")
      .eq("user_id", user.userId)
      .in("type", ["debt_given", "debt_borrowed"])
      .is("deleted_at", null);
    expect(finalTxs).toHaveLength(3);

    // Note: browser logs expected 400/409 network console entries from our explicit negative fetch() checks,
    // so filter out only those expected status lines while asserting zero JS runtime errors.
    const unexpectedConsole = consoleErrors.filter(
      (msg) => !msg.includes("400 (Bad Request)") && !msg.includes("409 (Conflict)")
    );
    expect(unexpectedConsole).toEqual([]);
    expect(pageErrors).toEqual([]);
  });
});
