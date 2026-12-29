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

test.describe("v1.14 Web Keyboard Shortcuts & Command Palette", () => {
  test.skip(!supabaseUrl || !serviceRoleKey, "Supabase env not available");

  test("searches entities & transactions via Ctrl+K, enforces non-admin stealth, executes shortcuts, and fits viewports", async ({
    page,
  }) => {
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    const suffix = crypto.randomBytes(4).toString("hex");
    const email = `e2e-v114-${suffix}@strata.local`;
    const password = `Qa!${crypto.randomBytes(12).toString("base64url")}`;

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
      user_metadata: { display_name: "E2E v114 CmdK" },
    });
    expect(createErr).toBeNull();
    const userId = created.user!.id;

    try {
      await admin
        .from("profiles")
        .update({
          display_name: "E2E v114 CmdK",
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
        name: "Command Card",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 500_000,
        is_default: true,
        sort_order: 0,
      });
      await admin.from("categories").insert({
        id: catId,
        user_id: userId,
        name: "Transport",
        kind: "expense",
        icon: "car",
        sort_order: 0,
      });
      await admin.from("goals").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        name: "Trip QA",
        priority: "medium",
        target_amount_minor: 1_000_000,
        initial_amount_minor: 100_000,
        monthly_plan_minor: 100_000,
      });
      await admin.from("debts").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        direction: "lent",
        counterparty: "Alex Debt",
        amount_minor: 50_000,
        manual_repaid_minor: 0,
        opened_at: new Date().toISOString().slice(0, 10),
      });
      await admin.from("transactions").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        occurred_at: new Date().toISOString(),
        type: "expense",
        amount_minor: 6_500,
        category_id: catId,
        account_from_id: accId,
        comment: "Metro Ticket QA",
        status: "confirmed",
        source: "web",
      });

      await page.goto("/login");
      await page.fill('input[type="email"]', email);
      await page.fill('input[type="password"]', password);
      await page.locator('button[type="submit"]').click();
      await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20_000 });
      await page.waitForLoadState("networkidle");

      // Open with Ctrl+K
      await page.keyboard.press("Control+k");
      const palette = page.getByTestId("command-palette-dialog");
      const input = page.getByTestId("command-palette-input");
      await expect(palette).toBeVisible();

      // Search transaction via debounced API
      await input.fill("Metro");
      await expect(palette.getByText("Metro Ticket QA")).toBeVisible({ timeout: 8_000 });

      // Search account, goal, debt
      await input.fill("Command Card");
      await expect(palette.getByRole("option", { name: /^Command Card/i })).toBeVisible();
      await input.fill("Trip QA");
      await expect(palette.getByRole("option", { name: /^Trip QA/i })).toBeVisible();
      await input.fill("Alex Debt");
      await expect(palette.getByRole("option", { name: /^Alex Debt/i })).toBeVisible();

      // Non-admin stealth: Admin nav must NOT appear
      await input.fill("admin");
      await expect(palette.getByRole("option", { name: /^Admin$/i })).toHaveCount(0);

      // Navigate to Cashflow Forecast via palette
      await input.fill("forecast");
      await page.keyboard.press("Enter");
      await page.waitForURL(/\/plans\?tab=forecast/, { timeout: 10_000 });

      // Global 'B' shortcut toggles Privacy Blur
      await page.keyboard.press("b");
      await expect(page.locator("html")).toHaveClass(/privacy-blur/);
      await page.keyboard.press("b");
      await expect(page.locator("html")).not.toHaveClass(/privacy-blur/);

      // Global 'G' then 'L' chord navigates to /operations
      await page.keyboard.press("g");
      await page.keyboard.press("l");
      await page.waitForURL(/\/operations/, { timeout: 10_000 });

      // Responsive overflow check across 360 / 412 / 768 / 1280 (closed & open palette)
      for (const width of [360, 412, 768, 1280]) {
        await page.setViewportSize({ width, height: 800 });
        const overflowClosed = await page.evaluate(
          () => document.documentElement.scrollWidth > window.innerWidth + 1
        );
        expect(overflowClosed, `overflow closed at ${width}px`).toBe(false);
      }

      await page.setViewportSize({ width: 360, height: 800 });
      await page.getByTestId("command-palette-trigger-mobile").click();
      await expect(palette).toBeVisible();
      const overflowOpen = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 1
      );
      expect(overflowOpen, "overflow open at 360px").toBe(false);
      await page.keyboard.press("Escape");
      await expect(palette).not.toBeVisible();
    } finally {
      await admin.auth.admin.deleteUser(userId);
    }
  });
});
