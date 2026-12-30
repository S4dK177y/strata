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

test.describe("v1.18 Period Comparison (MoM / YoY)", () => {
  test.skip(!supabaseUrl || !serviceRoleKey, "Supabase env not available");

  test("displays MoM & YoY deltas on KPIs and categories, blurs with Privacy Blur, and fits all viewports", async ({
    page,
  }) => {
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    const suffix = crypto.randomBytes(4).toString("hex");
    const email = `e2e-v118-${suffix}@strata.local`;
    const password = `Qa!${crypto.randomBytes(12).toString("base64url")}`;

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
      user_metadata: { display_name: "E2E v118 Compare" },
    });
    expect(createErr).toBeNull();
    const userId = created.user!.id;

    const consoleErrors: string[] = [];
    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });

    try {
      await admin
        .from("profiles")
        .update({
          display_name: "E2E v118 Compare",
          locale: "en",
          theme: "dark",
          accent: "emerald",
          base_currency: "RUB",
          privacy_blur_default: false,
          onboarding_completed: true,
          tour_completed_at: new Date().toISOString(),
          invite_redeemed_at: new Date().toISOString(),
        })
        .eq("id", userId);

      const accId = crypto.randomUUID();
      const catId = crypto.randomUUID();
      await admin.from("accounts").insert({
        id: accId,
        user_id: userId,
        name: "Compare Card",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 5_000_000,
        is_default: true,
        sort_order: 0,
      });
      await admin.from("categories").insert({
        id: catId,
        user_id: userId,
        name: "Groceries",
        kind: "expense",
        is_passive: false,
        sort_order: 0,
      });

      const now = new Date();
      const cy = now.getUTCFullYear();
      const cm = now.getUTCMonth() + 1;
      const pmYear = cm === 1 ? cy - 1 : cy;
      const pmMonth = cm === 1 ? 12 : cm - 1;
      const pad = (n: number) => String(n).padStart(2, "0");

      await admin.from("transactions").insert([
        // Current month: Income 200k, Groceries 30k
        {
          user_id: userId,
          occurred_at: `${cy}-${pad(cm)}-05T10:00:00Z`,
          type: "income",
          amount_minor: 20_000_000,
          account_to_id: accId,
          comment: "Current income",
          status: "confirmed",
          source: "web",
        },
        {
          user_id: userId,
          occurred_at: `${cy}-${pad(cm)}-06T10:00:00Z`,
          type: "expense",
          amount_minor: 3_000_000,
          account_from_id: accId,
          category_id: catId,
          comment: "Current groceries",
          status: "confirmed",
          source: "web",
        },
        // Previous month (MoM): Income 100k, Groceries 40k -> Inc +100%, Exp -25%
        {
          user_id: userId,
          occurred_at: `${pmYear}-${pad(pmMonth)}-05T10:00:00Z`,
          type: "income",
          amount_minor: 10_000_000,
          account_to_id: accId,
          comment: "Prev month income",
          status: "confirmed",
          source: "web",
        },
        {
          user_id: userId,
          occurred_at: `${pmYear}-${pad(pmMonth)}-06T10:00:00Z`,
          type: "expense",
          amount_minor: 4_000_000,
          account_from_id: accId,
          category_id: catId,
          comment: "Prev month groceries",
          status: "confirmed",
          source: "web",
        },
        // Prior year same month (YoY): Income 160k, Groceries 20k -> Inc +25%, Exp +50%
        {
          user_id: userId,
          occurred_at: `${cy - 1}-${pad(cm)}-05T10:00:00Z`,
          type: "income",
          amount_minor: 16_000_000,
          account_to_id: accId,
          comment: "Last year income",
          status: "confirmed",
          source: "web",
        },
        {
          user_id: userId,
          occurred_at: `${cy - 1}-${pad(cm)}-06T10:00:00Z`,
          type: "expense",
          amount_minor: 2_000_000,
          account_from_id: accId,
          category_id: catId,
          comment: "Last year groceries",
          status: "confirmed",
          source: "web",
        },
      ]);

      await page.goto("/login");
      await page.locator('input[type="email"]').fill(email);
      await page.locator('input[type="password"]').fill(password);
      await page.getByRole("button", { name: /^Sign in$/i }).click();
      await page.waitForURL((u) => u.pathname === "/", { timeout: 20_000 });

      // MoM mode active by default
      const momBtn = page.getByRole("button", { name: /^MoM$/i });
      await expect(momBtn).toHaveAttribute("aria-pressed", "true");
      await expect(page.locator('[data-testid="kpi-delta-pill"]').filter({ hasText: "+100%" }).first()).toBeVisible();
      await expect(page.locator('[data-testid="kpi-delta-pill"]').filter({ hasText: "−25%" }).first()).toBeVisible();

      // Switch to YoY
      const yoyBtn = page.getByRole("button", { name: /^YoY$/i });
      await yoyBtn.click();
      await expect(yoyBtn).toHaveAttribute("aria-pressed", "true");
      await expect(page.locator('[data-testid="kpi-delta-pill"]').filter({ hasText: "+25%" }).first()).toBeVisible();
      await expect(page.locator('[data-testid="kpi-delta-pill"]').filter({ hasText: "+50%" }).first()).toBeVisible();

      // Privacy Blur masks deltas via .strata-money
      const hasStrataMoney = await page
        .locator('[data-testid="kpi-delta-pill"]')
        .first()
        .evaluate((el) => el.classList.contains("strata-money"));
      expect(hasStrataMoney).toBe(true);

      // Responsive overflow check across 360px / 412px / 768px / 1280px
      for (const width of [360, 412, 768, 1280]) {
        await page.setViewportSize({ width, height: 800 });
        await page.waitForTimeout(150);
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth > window.innerWidth + 1
        );
        expect(overflow, `Horizontal overflow at width ${width}`).toBe(false);
      }

      // Year mode shows "vs <prevYear>" badge
      await page.getByRole("tab", { name: /^Year$/i }).click();
      await expect(page.getByText(`vs ${cy - 1}`)).toBeVisible();

      expect(consoleErrors).toEqual([]);
    } finally {
      await admin.auth.admin.deleteUser(userId);
    }
  });
});
