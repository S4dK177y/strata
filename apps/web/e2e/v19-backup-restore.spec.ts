import { expect, test } from "@playwright/test";
import { createClient } from "@supabase/supabase-js";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

function loadEnvLocal(): Record<string, string> {
  const out: Record<string, string> = {};
  const envPath = path.resolve(process.cwd(), ".env.local");
  if (!fs.existsSync(envPath)) return out;
  for (const line of fs.readFileSync(envPath, "utf8").split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#") || !trimmed.includes("=")) continue;
    const idx = trimmed.indexOf("=");
    const key = trimmed.slice(0, idx).trim();
    const val = trimmed.slice(idx + 1).trim().replace(/^['"]|['"]$/g, "");
    out[key] = val;
  }
  return out;
}

const env = loadEnvLocal();
const supabaseUrl = process.env.NEXT_PUBLIC_SUPABASE_URL ?? env.NEXT_PUBLIC_SUPABASE_URL ?? "";
const serviceRoleKey = process.env.SUPABASE_SERVICE_ROLE_KEY ?? env.SUPABASE_SERVICE_ROLE_KEY ?? "";

test.describe("v1.9 Strata JSON v1.0 backup restore", () => {
  test.skip(!supabaseUrl || !serviceRoleKey, "Supabase env not available");

  test("dry-run preview, strategy toggle, commit restore, invalid file rejection, and responsive check", async ({
    page,
  }) => {
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    const suffix = crypto.randomBytes(4).toString("hex");
    const email = `e2e-v19-${suffix}@strata.local`;
    const password = `Qa!${crypto.randomBytes(12).toString("base64url")}`;

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
      user_metadata: { display_name: "E2E v19 Restore" },
    });
    expect(createErr).toBeNull();
    const userId = created.user!.id;

    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });
    page.on("pageerror", (err) => pageErrors.push(err.message));

    try {
      await admin
        .from("profiles")
        .update({
          display_name: "E2E v19 Restore",
          locale: "en",
          theme: "dark",
          accent: "emerald",
          base_currency: "RUB",
          privacy_blur_default: false,
          onboarding_completed: true,
          invite_redeemed_at: new Date().toISOString(),
        })
        .eq("id", userId);

      // Sign in via UI
      await page.goto("/login");
      await page.fill('input[type="email"]', email);
      await page.fill('input[type="password"]', password);
      await page.locator('button[type="submit"]').click();
      await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20_000 });

      await page.goto("/settings");
      await page.waitForLoadState("networkidle");

      // 1) Negative test: invalid non-1.0 JSON shows clean error
      const fileInput = page.getByTestId("backup-restore-input");
      await fileInput.setInputFiles({
        name: "bad-backup.json",
        mimeType: "application/json",
        buffer: Buffer.from(JSON.stringify({ schema_version: "2.0" })),
      });
      await expect(
        page.getByRole("alert").filter({ hasText: /valid Strata JSON v1\.0/i })
      ).toBeVisible();

      // 2) Valid Strata JSON v1.0 backup with account, category, split transaction
      const now = new Date().toISOString();
      const accId = crypto.randomUUID();
      const cat1 = crypto.randomUUID();
      const cat2 = crypto.randomUUID();
      const txId = crypto.randomUUID();
      const sp1 = crypto.randomUUID();
      const sp2 = crypto.randomUUID();

      const backupPayload = {
        schema_version: "1.0",
        exported_at: now,
        profile: {
          display_name: "Restored E2E",
          locale: "en",
          base_currency: "RUB",
          theme: "dark",
          accent: "emerald",
          privacy_blur_default: false,
          wrapped_settings: {
            coffeePriceMinor: 35000,
            shawarmaPriceMinor: 30000,
            subscriptionAvgMinor: 49900,
            workHoursPerMonth: 160,
            safeToSpendCreditMode: "exclude_credit",
            promoWarningDays: 14,
          },
        },
        accounts: [
          {
            id: accId,
            user_id: crypto.randomUUID(), // Deliberately different user_id to verify server overrides
            name: "Restored Main",
            type: "debit",
            currency: "RUB",
            initial_balance_minor: 500000,
            credit_limit_minor: 0,
            bank_name: null,
            last4_digits: null,
            is_active: true,
            is_default: true,
            credit_payment_due_day: null,
            credit_grace_end_date: null,
            credit_min_payment_minor: null,
            sort_order: 0,
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
        ],
        savings_rules: [],
        categories: [
          {
            id: cat1,
            user_id: crypto.randomUUID(),
            name: "Groceries",
            kind: "expense",
            is_passive: false,
            monthly_limit_minor: null,
            icon: "shopping-cart",
            color: null,
            hint: null,
            sort_order: 0,
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
          {
            id: cat2,
            user_id: crypto.randomUUID(),
            name: "Household",
            kind: "expense",
            is_passive: false,
            monthly_limit_minor: null,
            icon: "home",
            color: null,
            hint: null,
            sort_order: 1,
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
        ],
        goals: [],
        goal_transfers: [],
        recurring_payments: [],
        recurring_payment_marks: [],
        debts: [],
        transactions: [
          {
            id: txId,
            user_id: crypto.randomUUID(),
            occurred_at: now,
            type: "expense",
            amount_minor: 100000,
            category_id: cat1,
            account_from_id: accId,
            account_to_id: null,
            goal_id: null,
            debt_id: null,
            recurring_payment_id: null,
            comment: "Restored Supermarket",
            status: "confirmed",
            source: "web",
            external_hash: "e2e:v19:hash1",
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
        ],
        transaction_splits: [
          {
            id: sp1,
            user_id: crypto.randomUUID(),
            transaction_id: txId,
            category_id: cat1,
            amount_minor: 70000,
            comment: "Food",
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
          {
            id: sp2,
            user_id: crypto.randomUUID(),
            transaction_id: txId,
            category_id: cat2,
            amount_minor: 30000,
            comment: "Soap",
            created_at: now,
            updated_at: now,
            deleted_at: null,
          },
        ],
      };

      await fileInput.setInputFiles({
        name: "strata-backup-v1.json",
        mimeType: "application/json",
        buffer: Buffer.from(JSON.stringify(backupPayload)),
      });

      const preview = page.getByTestId("backup-restore-preview");
      await expect(preview).toBeVisible({ timeout: 15_000 });
      await expect(preview).toContainText("6"); // 1 acc + 2 cats + 1 tx + 2 splits = 6 new

      // Switch strategy and confirm preview stays accurate
      await page.getByRole("button", { name: "Keep newer" }).click();
      await expect(preview).toContainText("6");

      // Check zero horizontal overflow on mobile 360px
      await page.setViewportSize({ width: 360, height: 800 });
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 1
      );
      expect(overflow).toBe(false);
      await page.setViewportSize({ width: 1280, height: 800 });

      // Apply restore
      await page.getByRole("button", { name: "Restore backup" }).click();
      await expect(page.getByText(/Backup restored: 6 added, 0 updated/i)).toBeVisible({
        timeout: 15_000,
      });

      // Verify persisted rows belong to THIS user in Supabase
      const { data: accRows } = await admin
        .from("accounts")
        .select("id,name,user_id")
        .eq("user_id", userId);
      expect(accRows?.length).toBe(1);
      expect(accRows?.[0]?.name).toBe("Restored Main");

      const { data: splitRows } = await admin
        .from("transaction_splits")
        .select("id,amount_minor,user_id")
        .eq("user_id", userId);
      expect(splitRows?.length).toBe(2);

      // Re-uploading the same file should show 0 new, 6 unchanged!
      await fileInput.setInputFiles({
        name: "strata-backup-v1.json",
        mimeType: "application/json",
        buffer: Buffer.from(JSON.stringify(backupPayload)),
      });
      await expect(page.getByTestId("backup-restore-preview")).toContainText(
        "Everything is already up to date.",
        { timeout: 15_000 }
      );

      // Confirm restored data renders on Overview
      await page.goto("/");
      await expect(page.getByRole("link", { name: /Restored Main/i })).toBeVisible({
        timeout: 15_000,
      });
      await expect(page.getByText(/Split \(2\)/i)).toBeVisible({ timeout: 15_000 });

      expect(consoleErrors).toEqual([]);
      expect(pageErrors).toEqual([]);
    } finally {
      await admin.auth.admin.deleteUser(userId);
    }
  });
});
