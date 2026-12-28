import { expect, test, type Page } from "@playwright/test";
import {
  createEphemeralUser,
  deleteEphemeralUser,
  getAdminSupabaseClient,
} from "./helpers/supabase-admin";

async function signIn(page: Page, email: string, password: string) {
  await page.goto("/login");
  await page.locator('input[type="email"]').fill(email);
  await page.locator('input[type="password"]').fill(password);
  await page.locator('button[type="submit"]').click();
  await page.waitForURL((url) => url.pathname === "/", { timeout: 20_000 });
}

test.describe("PR 9 — Quick Add default account, Stories Engine & Yearly Wrapped", () => {
  test("smart default account priority & instant sync in Quick Add without page reload", async ({
    page,
  }) => {
    const admin = getAdminSupabaseClient();
    test.skip(!admin, "SUPABASE_SERVICE_ROLE_KEY is required for isolated E2E tests");
    if (!admin) return;

    const user = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: false,
    });

    const consoleErrors: string[] = [];
    const pageErrors: string[] = [];
    page.on("console", (msg) => {
      if (msg.type() === "error") consoleErrors.push(msg.text());
    });
    page.on("pageerror", (err) => pageErrors.push(err.message));

    try {
      // Credit card with sort_order = 0, Debit card with sort_order = 1, neither is_default
      await admin.from("accounts").insert([
        {
          user_id: user.userId,
          name: "E2E Credit Zero",
          type: "credit",
          currency: "RUB",
          initial_balance_minor: 0,
          credit_limit_minor: 10000000,
          is_active: true,
          is_default: false,
          sort_order: 0,
        },
        {
          user_id: user.userId,
          name: "E2E Debit One",
          type: "debit",
          currency: "RUB",
          initial_balance_minor: 5000000,
          credit_limit_minor: 0,
          is_active: true,
          is_default: false,
          sort_order: 1,
        },
      ]);

      await page.setViewportSize({ width: 1280, height: 800 });
      await signIn(page, user.email, user.password);

      // Open Quick Add and verify Debit is auto-selected over Credit
      await page.locator('[data-tour="quick-add"]').first().click();
      const dialog = page.locator("dialog[open]");
      await expect(dialog).toBeVisible();
      await expect(dialog).toContainText("E2E Debit One");

      // Close Quick Add and go to /capital to mark Credit as primary (is_default = true)
      await page.keyboard.press("Escape");
      await page.goto("/capital");
      await expect(page.getByRole("link", { name: "E2E Credit Zero" }).first()).toBeVisible();

      const creditRow = page
        .locator("div", { has: page.getByRole("link", { name: "E2E Credit Zero" }) })
        .filter({ has: page.locator('button[aria-haspopup="menu"]') })
        .last();
      await creditRow.locator('button[aria-haspopup="menu"]').first().click();
      await page.getByRole("menuitem", { name: /Сделать основной|Сделать основным|Make primary/i }).click();
      await expect(page.getByText(/Основная|Primary/i).first()).toBeVisible();

      // Open Quick Add WITHOUT page reload — Credit Zero must now be auto-selected & show primary badge
      await page.locator('[data-tour="quick-add"]').first().click();
      await expect(dialog).toBeVisible();
      await expect(dialog).toContainText("E2E Credit Zero");
      await expect(dialog).toContainText(/Основная|Primary/i);

      // Confirm zero console errors before sign-out revokes session
      await page.keyboard.press("Escape");
      expect(consoleErrors).toEqual([]);

      // Regression check for P1 sign-out CSP form-action 'self' fix (127.0.0.1 vs localhost)
      await page.getByRole("button", { name: /Меню аккаунта|Account menu/i }).first().click();
      await page.getByRole("menuitem", { name: /Выйти|Sign out/i }).first().click();
      await page.waitForURL((url) => url.pathname === "/login", { timeout: 15_000 });

      expect(
        consoleErrors.filter((m) => /Content Security Policy|form-action|blocked/i.test(m))
      ).toEqual([]);
      expect(pageErrors).toEqual([]);
    } finally {
      await deleteEphemeralUser(admin, user.userId);
    }
  });

  test("Stories CMS (upload/reorder/preview/publish), edge-case hiding, RBAC, Yearly Wrapped settings/Privacy Blur/PNG, and responsive viewports", async ({
    browser,
  }) => {
    test.setTimeout(90_000);
    const admin = getAdminSupabaseClient();
    test.skip(!admin, "SUPABASE_SERVICE_ROLE_KEY is required for isolated E2E tests");
    if (!admin) return;

    const adminUser = await createEphemeralUser(admin, {
      role: "admin",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: true,
    });
    const regularUser = await createEphemeralUser(admin, {
      role: "user",
      onboardingCompleted: true,
      tourCompleted: true,
      seedStarterData: true,
    });

    const ts = Date.now();
    const liveSlug = `e2e-story-${ts}`;
    const expiredSlug = `e2e-expired-${ts}`;
    const emptySlug = `e2e-empty-${ts}`;
    const createdStoryIds: string[] = [];
    const uploadedPaths: string[] = [];

    const adminCtx = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const userCtx = await browser.newContext({ viewport: { width: 412, height: 915 } });
    const adminPage = await adminCtx.newPage();
    const userPage = await userCtx.newPage();

    const errors: string[] = [];
    for (const p of [adminPage, userPage]) {
      p.on("pageerror", (err) => errors.push(`pageerror: ${err.message}`));
      p.on("console", (msg) => {
        if (msg.type() === "error") errors.push(`console.error: ${msg.text()}`);
      });
      p.on("response", (res) => {
        if (res.status() >= 400) {
          console.log(`[http ${res.status()}] ${res.request().method()} ${res.url()}`);
        }
        if (res.status() >= 500) errors.push(`5xx: ${res.status()} ${res.url()}`);
      });
    }

    try {
      // Seed passive income & expense for Wrapped (1200 RUB passive = 4 coffees @ 300, 6 coffees @ 200)
      if (adminUser.accountId && adminUser.categoryId) {
        await admin.from("transactions").insert([
          {
            user_id: adminUser.userId,
            occurred_at: "2026-04-10T10:00:00.000Z",
            type: "passive_income",
            amount_minor: 120000,
            account_from_id: adminUser.accountId,
            comment: "E2E Cashback",
            status: "confirmed",
            source: "web",
          },
          {
            user_id: adminUser.userId,
            occurred_at: "2026-05-12T10:00:00.000Z",
            type: "expense",
            amount_minor: 800000,
            account_from_id: adminUser.accountId,
            category_id: adminUser.categoryId,
            comment: "E2E Big Grocery",
            status: "confirmed",
            source: "web",
          },
        ]);
      }

      // 1) Admin signs in, uploads valid 1x1 PNG, creates 3 stories:
      //    - preview story with 2 slides (will reorder & preview in /admin UI, then publish)
      //    - expired published story with 1 slide (must stay hidden from regular users)
      //    - 0-slide published story (must stay hidden from regular users)
      await signIn(adminPage, adminUser.email, adminUser.password);

      const pngBase64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";
      const uploadRes = await adminPage.request.post("/api/v1/admin/stories/media", {
        multipart: {
          file: {
            name: "e2e-cover.png",
            mimeType: "image/png",
            buffer: Buffer.from(pngBase64, "base64"),
          },
        },
      });
      expect(uploadRes.status()).toBe(201);
      const uploaded = (await uploadRes.json()) as { url: string; path: string };
      uploadedPaths.push(uploaded.path);

      const createStoryRes = await adminPage.request.post("/api/v1/admin/stories", {
        data: {
          slug: liveSlug,
          title_ru: "E2E Сторис",
          title_en: "E2E Story",
          cover_image_url: uploaded.url,
          badge_ru: "New",
          badge_en: "New",
          is_published: false,
          admin_preview: true,
          slides: [
            {
              title_ru: "Слайд Первый",
              title_en: "Slide First",
              body_ru: "Описание E2E 1",
              body_en: "E2E Body 1",
              accent_token: "ocean",
            },
            {
              title_ru: "Слайд Второй",
              title_en: "Slide Second",
              body_ru: "Описание E2E 2",
              body_en: "E2E Body 2",
              accent_token: "emerald",
              cta_label_ru: "Открыть Капитал",
              cta_label_en: "Open Capital",
              cta_href: "/capital",
            },
          ],
        },
      });
      expect(createStoryRes.status()).toBe(201);
      const createdStory = (await createStoryRes.json()) as { story: { id: string } };
      createdStoryIds.push(createdStory.story.id);

      const expiredRes = await adminPage.request.post("/api/v1/admin/stories", {
        data: {
          slug: expiredSlug,
          title_ru: "E2E Истёкшая",
          title_en: "E2E Expired",
          is_published: true,
          admin_preview: false,
          starts_at: "2024-01-01T00:00:00.000Z",
          ends_at: "2024-02-01T00:00:00.000Z",
          slides: [{ title_ru: "Old", title_en: "Old", body_ru: "Old", body_en: "Old" }],
        },
      });
      expect(expiredRes.status()).toBe(201);
      createdStoryIds.push(((await expiredRes.json()) as { story: { id: string } }).story.id);

      const emptyRes = await adminPage.request.post("/api/v1/admin/stories", {
        data: {
          slug: emptySlug,
          title_ru: "E2E Пустая",
          title_en: "E2E Empty",
          is_published: true,
          admin_preview: false,
        },
      });
      expect(emptyRes.status()).toBe(201);
      createdStoryIds.push(((await emptyRes.json()) as { story: { id: string } }).story.id);

      // 2) Admin UI: reorder slides in /admin and open Preview modal
      await adminPage.goto("/admin");
      const storyCard = adminPage.locator(`[data-story-slug="${liveSlug}"]`);
      await expect(storyCard).toBeVisible();

      const moveDownBtn = storyCard
        .getByRole("button", { name: /Опустить слайд ниже|Move slide down/i })
        .first();
      await moveDownBtn.click();
      await expect(
        storyCard.locator("span", { hasText: /^1$/ }).locator("..").getByText("Слайд Второй")
      ).toBeVisible();

      await storyCard.getByRole("button", { name: /Предпросмотр|Preview story/i }).click();
      const previewDialog = adminPage.getByRole("dialog", { name: "E2E Сторис" });
      await expect(previewDialog).toBeVisible();
      // After moving Slide First down, Slide Second is now shown first!
      await expect(previewDialog.getByText("Слайд Второй")).toBeVisible();
      await adminPage.keyboard.press("Escape");
      await expect(previewDialog).toHaveCount(0);

      // Check /admin responsiveness on 360px too
      await adminPage.setViewportSize({ width: 360, height: 800 });
      expect(
        await adminPage.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1)
      ).toBe(false);
      await adminPage.setViewportSize({ width: 1280, height: 800 });

      // 3) Regular user checks RBAC & hidden stories isolation
      await signIn(userPage, regularUser.email, regularUser.password);

      const errorCountBefore404 = errors.length;
      const adminPageRes = await userPage.goto("/admin");
      expect(adminPageRes?.status()).toBe(404);
      // Drop Chromium's expected "404 (Not Found)" resource log from the intentional RBAC check
      if (
        errors.length > errorCountBefore404 &&
        errors[errors.length - 1]?.includes("status of 404")
      ) {
        errors.pop();
      }

      // Read live wrapped_2026 flag state without modifying it
      const { data: wrappedFlag } = await admin
        .from("feature_flags")
        .select("enabled, starts_at, ends_at, admin_preview")
        .eq("key", "wrapped_2026")
        .maybeSingle();
      const nowMs = Date.now();
      const wrappedLiveForUsers = Boolean(
        wrappedFlag?.enabled &&
          (!wrappedFlag.starts_at || Date.parse(wrappedFlag.starts_at) <= nowMs) &&
          (!wrappedFlag.ends_at || Date.parse(wrappedFlag.ends_at) >= nowMs)
      );

      expect((await userPage.request.get("/api/v1/admin/stories")).status()).toBe(403);
      expect((await userPage.request.get("/api/v1/wrapped")).status()).toBe(
        wrappedLiveForUsers ? 200 : 403
      );
      expect(
        (await userPage.request.post(`/api/v1/stories/${createdStory.story.id}/view`)).status()
      ).toBe(404);

      await userPage.goto("/");
      await expect(userPage.getByText("E2E Сторис")).toHaveCount(0);
      await expect(userPage.getByText("E2E Истёкшая")).toHaveCount(0);
      await expect(userPage.getByText("E2E Пустая")).toHaveCount(0);

      // /wrapped respects live wrapped_2026 flag for regular users
      await userPage.goto("/wrapped");
      if (wrappedLiveForUsers) {
        await expect(
          userPage.getByRole("dialog", { name: /Итоги 2026|Wrapped 2026/i })
        ).toBeVisible();
        await expect(userPage.getByText("Preview")).toHaveCount(0);
      } else {
        await expect(
          userPage.getByText(/Итоги года пока закрыты|Yearly Wrapped is closed/i)
        ).toBeVisible();
      }

      // 4) Admin verifies fullscreen Stories-style /wrapped preview, pause/play, year dropdown, keyboard nav, live settings recompute, Privacy Blur & PNG export
      await adminPage.goto("/wrapped?year=2026");
      const wrappedDialog = adminPage.getByRole("dialog", { name: /Итоги 2026|Wrapped 2026/i });
      await expect(wrappedDialog).toBeVisible();
      if (!wrappedLiveForUsers) {
        await expect(wrappedDialog.getByText("Preview")).toBeVisible();
      }

      // Pause auto-advance so slide assertions are deterministic
      const pauseBtn = wrappedDialog.getByRole("button", { name: /^Пауза$|^Pause$/i });
      await pauseBtn.click();
      await expect(wrappedDialog.getByRole("button", { name: /^Продолжить$|^Play$/i })).toBeVisible();

      // Year dropdown must render visibly ABOVE the z-[110] fullscreen overlay,
      // and pressing Escape must close ONLY the dropdown (not Wrapped itself).
      const yearCombo = wrappedDialog.getByRole("combobox");
      await yearCombo.click();
      await expect(adminPage.getByRole("option", { name: "2026" })).toBeVisible();
      await adminPage.keyboard.press("Escape");
      await expect(adminPage.getByRole("option", { name: "2026" })).toHaveCount(0);
      await expect(wrappedDialog).toBeVisible();

      // Keyboard navigation (ArrowRight -> Slide 2, ArrowLeft -> Slide 1)
      await adminPage.keyboard.press("ArrowRight");
      await expect(wrappedDialog.getByRole("tab", { name: "2 / 9" })).toHaveAttribute(
        "aria-selected",
        "true"
      );
      await adminPage.keyboard.press("ArrowLeft");
      await expect(wrappedDialog.getByRole("tab", { name: "1 / 9" })).toHaveAttribute(
        "aria-selected",
        "true"
      );

      // Verify Slide 5 (index 4) Passive Income coffees count recomputes when coffeePrice changes
      const tabs = wrappedDialog.getByRole("tab");
      await tabs.nth(4).click();
      await expect(wrappedDialog.getByText("4", { exact: true }).first()).toBeVisible();

      await wrappedDialog
        .getByRole("button", { name: /Настроить коэффициенты Wrapped|Edit Wrapped settings/i })
        .click();
      const coffeeInput = adminPage.locator("#w-coffee");
      await expect(coffeeInput).toBeVisible();
      await coffeeInput.fill("200");
      await adminPage.getByRole("button", { name: /^Сохранить$|^Save$/i }).click();
      await expect(
        adminPage.getByText(/Коэффициенты Wrapped сохранены|Wrapped settings saved/i)
      ).toBeVisible();
      // Must stay on Slide 5 (not reset back to Slide 1) and recompute 1200 / 200 = 6 coffees
      await expect(wrappedDialog.getByRole("tab", { name: "5 / 9" })).toHaveAttribute(
        "aria-selected",
        "true"
      );
      await expect(wrappedDialog.getByText("6", { exact: true }).first()).toBeVisible();

      // Enable Privacy Blur and export PNG share card
      const blurBtn = wrappedDialog
        .getByRole("button", { name: /Приватность|Скрыть суммы|Privacy/i })
        .first();
      await blurBtn.click();
      await expect(
        adminPage.locator("html.privacy-blur, body.privacy-blur, .privacy-blur").first()
      ).toBeAttached();

      await tabs.last().click();
      await expect(
        wrappedDialog.getByText(/Режим приватности включён|Privacy Blur is ON/i)
      ).toBeVisible();
      const downloadPromise = adminPage.waitForEvent("download");
      await wrappedDialog.getByRole("button", { name: /скачать PNG|Download PNG/i }).click();
      const download = await downloadPromise;
      expect(download.suggestedFilename()).toContain("strata-wrapped-2026");

      // Multi-viewport overflow check on fullscreen Stories /wrapped (360, 412, 768, 1280)
      for (const vp of [
        { width: 360, height: 800 },
        { width: 412, height: 915 },
        { width: 768, height: 1024 },
        { width: 1280, height: 800 },
      ]) {
        await adminPage.setViewportSize(vp);
        const overflow = await adminPage.evaluate(
          () => document.documentElement.scrollWidth > window.innerWidth + 1
        );
        expect(overflow, `Overflow on /wrapped at ${vp.width}x${vp.height}`).toBe(false);
      }

      // Close button (X) returns cleanly to /
      await wrappedDialog.getByRole("button", { name: /^Закрыть$|^Close$/i }).click();
      await adminPage.waitForURL((url) => url.pathname === "/", { timeout: 15_000 });

      // Empty year check
      await adminPage.goto("/wrapped?year=2020");
      await expect(
        adminPage.getByRole("heading", { name: /Тихий старт|Quiet Start/i }).first()
      ).toBeVisible();

      // 5) Admin publishes the story; regular user views it on Pixel-class 412×915 viewport
      const pubRes = await adminPage.request.patch(
        `/api/v1/admin/stories/${createdStory.story.id}`,
        { data: { is_published: true, admin_preview: false } }
      );
      expect(pubRes.status()).toBe(200);

      await userPage.goto("/");
      // Verify Spotlight Tour targets remain present
      for (const target of ["hero-balance", "privacy-toggle", "quick-add", "analytics-charts", "nav-sections"]) {
        await expect(userPage.locator(`[data-tour="${target}"]`).first()).toBeAttached();
      }
      await expect(userPage.getByText("E2E Истёкшая")).toHaveCount(0);
      await expect(userPage.getByText("E2E Пустая")).toHaveCount(0);

      const storyBtn = userPage
        .locator('button[data-story-viewed="false"]', {
          hasText: "E2E Сторис",
        })
        .first();
      await expect(storyBtn).toBeVisible();

      expect(
        await userPage.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1)
      ).toBe(false);

      await storyBtn.click();
      await expect(userPage.getByRole("dialog", { name: "E2E Сторис" })).toBeVisible();
      // Wait for POST /api/v1/stories/{id}/view to complete before navigating
      await userPage.waitForResponse(
        (res) => res.url().includes(`/api/v1/stories/${createdStory.story.id}/view`) && res.status() === 200
      );
      await userPage.getByRole("link", { name: /Открыть Капитал|Open Capital/i }).click();
      await userPage.waitForURL((url) => url.pathname === "/capital");

      // Story should now be marked viewed
      await userPage.goto("/");
      await expect(
        userPage.locator('button[data-story-viewed="true"]', { hasText: "E2E Сторис" }).first()
      ).toBeVisible();

      expect(errors).toEqual([]);
    } finally {
      for (const sid of createdStoryIds) {
        await admin.from("stories").delete().eq("id", sid);
      }
      if (uploadedPaths.length > 0) {
        await admin.storage.from("stories-media").remove(uploadedPaths).catch(() => {});
      }
      await deleteEphemeralUser(admin, adminUser.userId);
      await deleteEphemeralUser(admin, regularUser.userId);
      await adminCtx.close();
      await userCtx.close();
    }
  });
});
