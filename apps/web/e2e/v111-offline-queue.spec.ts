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

test.describe("v1.11 Web PWA offline IndexedDB mutation queue", () => {
  test.skip(!supabaseUrl || !serviceRoleKey, "Supabase env not available");

  test("queues transaction offline, shows header pill cleanly at 360px, and auto-flushes on reconnect", async ({
    page,
    context,
  }) => {
    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    const suffix = crypto.randomBytes(4).toString("hex");
    const email = `e2e-v111-${suffix}@strata.local`;
    const password = `Qa!${crypto.randomBytes(12).toString("base64url")}`;

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
      user_metadata: { display_name: "E2E v111 Offline" },
    });
    expect(createErr).toBeNull();
    const userId = created.user!.id;

    try {
      await admin
        .from("profiles")
        .update({
          display_name: "E2E v111 Offline",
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

      await admin.from("accounts").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        name: "Main Debit",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 500000,
        is_default: true,
        sort_order: 0,
      });
      await admin.from("categories").insert({
        id: crypto.randomUUID(),
        user_id: userId,
        name: "Food",
        kind: "expense",
        icon: "shopping-cart",
        sort_order: 0,
      });

      await page.goto("/login");
      await page.fill('input[type="email"]', email);
      await page.fill('input[type="password"]', password);
      await page.locator('button[type="submit"]').click();
      await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20_000 });
      await page.waitForLoadState("networkidle");

      // Go offline
      await context.setOffline(true);
      await page.evaluate(() => window.dispatchEvent(new Event("offline")));

      // Open Quick Add via keyboard 'n' or desktop CTA
      await page.keyboard.press("n");
      const dialog = page.getByRole("dialog", { name: /New operation/i });
      await expect(dialog).toBeVisible({ timeout: 5_000 });
      await dialog.locator('input[inputmode="decimal"], input[placeholder*="0"]').first().fill("450");
      await dialog.locator('input[type="text"]').last().fill("Offline Coffee QA");
      await dialog.locator('button[type="submit"]').click();

      await expect(
        page.getByText(/Saved offline — will sync automatically when back online/i)
      ).toBeVisible({ timeout: 8_000 });

      const pill = page.getByTestId("offline-queue-pill").first();
      await expect(pill).toBeVisible();
      await expect(pill).toContainText("1 queued");

      // Mobile 360px overflow check with offline pill visible
      await page.setViewportSize({ width: 360, height: 800 });
      const mobilePill = page.getByTestId("offline-queue-pill").last();
      await expect(mobilePill).toBeVisible();
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 1
      );
      expect(overflow).toBe(false);
      await page.setViewportSize({ width: 1280, height: 800 });

      // Reconnect -> auto-flush /api/v1/sync/push!
      await context.setOffline(false);
      await page.evaluate(() => window.dispatchEvent(new Event("online")));

      await expect(page.getByText(/Synced 1 offline changes/i)).toBeVisible({
        timeout: 15_000,
      });
      await expect(page.getByTestId("offline-queue-pill")).toHaveCount(0);

      // Confirm persisted in Supabase
      const { data: txRows } = await admin
        .from("transactions")
        .select("amount_minor,comment")
        .eq("user_id", userId);
      expect(txRows?.length).toBe(1);
      expect(txRows?.[0]?.amount_minor).toBe(45000);
      expect(txRows?.[0]?.comment).toBe("Offline Coffee QA");
    } finally {
      await context.setOffline(false).catch(() => {});
      await admin.auth.admin.deleteUser(userId);
    }
  });
});
