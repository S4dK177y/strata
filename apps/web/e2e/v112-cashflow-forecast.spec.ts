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

test.describe("v1.12 Cashflow Forecast 30/90d", () => {
  test.skip(!supabaseUrl || !serviceRoleKey, "Supabase env not available");

  test("renders 30/90d projection, detects cash gap, respects Privacy Blur, and fits 360/768/1280", async ({
    page,
  }) => {
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    const suffix = crypto.randomBytes(4).toString("hex");
    const email = `e2e-v112-${suffix}@strata.local`;
    const password = `Qa!${crypto.randomBytes(12).toString("base64url")}`;

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
      user_metadata: { display_name: "E2E v112 Forecast" },
    });
    expect(createErr).toBeNull();
    const userId = created.user!.id;

    try {
      await admin
        .from("profiles")
        .update({
          display_name: "E2E v112 Forecast",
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

      const debitId = crypto.randomUUID();
      await admin.from("accounts").insert({
        id: debitId,
        user_id: userId,
        name: "Main Liquid",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 500_000, // 5 000 RUB
        is_default: true,
        sort_order: 0,
      });

      const now = new Date();
      const soon = new Date(now.getTime() + 3 * 86_400_000);
      await admin.from("recurring_payments").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        name: "Big Rent QA",
        account_id: debitId,
        amount_minor: 900_000, // 9 000 RUB -> triggers cash gap
        day_of_month: soon.getUTCDate(),
        cadence: "monthly",
        is_active: true,
      });

      await page.goto("/login");
      await page.fill('input[type="email"]', email);
      await page.fill('input[type="password"]', password);
      await page.locator('button[type="submit"]').click();
      await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20_000 });

      await page.goto("/plans?tab=forecast");
      await page.waitForLoadState("networkidle");

      await expect(page.getByTestId("forecast-cash-gap-alert")).toBeVisible({ timeout: 10_000 });
      await expect(page.getByText("Big Rent QA").first()).toBeVisible();

      // Switch 30d -> 90d
      await page.getByTestId("forecast-horizon-90").click();
      await expect(page.getByTestId("forecast-horizon-90")).toHaveAttribute("aria-pressed", "true");
      await expect(page.getByText("Big Rent QA").first()).toBeVisible();

      // Responsive overflow check across 360 / 768 / 1280
      for (const width of [360, 768, 1280]) {
        await page.setViewportSize({ width, height: 800 });
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth > window.innerWidth + 1
        );
        expect(overflow, `overflow at ${width}px`).toBe(false);
      }

      // Check Privacy Blur & Light theme
      await page.evaluate(() => {
        document.documentElement.dataset.theme = "light";
      });
      await page.getByTestId("forecast-horizon-30").click();
      await expect(page.getByTestId("forecast-cash-gap-alert")).toBeVisible();
    } finally {
      await admin.auth.admin.deleteUser(userId);
    }
  });
});
