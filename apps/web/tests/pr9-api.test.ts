import { describe, expect, it } from "vitest";
import { createApiApp } from "../src/server/api/app";
import type { ApiDependencies } from "../src/server/api/types";

type Row = Record<string, unknown>;

interface MockDb {
  profiles: Row[];
  feature_flags: Row[];
  stories: Row[];
  story_slides: Row[];
  story_views: Row[];
  accounts: Row[];
  categories: Row[];
  debts: Row[];
  transactions: Row[];
  transaction_splits?: Row[];
}

function createMockSupabase(db: MockDb, callerId: string) {
  function applyFilters(rows: Row[], filters: Array<(r: Row) => boolean>) {
    return rows.filter((row) => filters.every((fn) => fn(row)));
  }

  function makeBuilder(table: keyof MockDb) {
    const filters: Array<(r: Row) => boolean> = [];
    const orders: Array<{ col: string; asc: boolean }> = [];
    let rangeBounds: [number, number] | null = null;
    let limitCount: number | null = null;
    let op: "select" | "insert" | "update" | "delete" | "upsert" = "select";
    let payload: unknown = null;
    let upsertConflict: string | null = null;

    const execute = () => {
      const rows = db[table] ?? [];
      if (op === "insert") {
        const items = Array.isArray(payload) ? (payload as Row[]) : [payload as Row];
        const inserted: Row[] = [];
        for (const item of items) {
          if (table === "stories" && rows.some((r) => r.slug === item.slug)) {
            return { data: null, error: { code: "23505", message: "duplicate key" } };
          }
          const created: Row = {
            id: (item.id as string) ?? crypto.randomUUID(),
            created_at: new Date().toISOString(),
            updated_at: new Date().toISOString(),
            deleted_at: null,
            ...item,
          };
          rows.push(created);
          inserted.push(created);
        }
        return { data: Array.isArray(payload) ? inserted : inserted[0], error: null };
      }

      if (op === "upsert") {
        const item = payload as Row;
        const keys = upsertConflict ? upsertConflict.split(",") : [];
        const existing = rows.find((r) => keys.every((k) => r[k] === item[k]));
        if (existing) {
          Object.assign(existing, item);
          return { data: existing, error: null };
        }
        const created: Row = { id: crypto.randomUUID(), ...item };
        rows.push(created);
        return { data: created, error: null };
      }

      if (op === "update") {
        const patch = payload as Row;
        const targets = applyFilters(rows, filters);
        if (table === "stories" && patch.slug !== undefined) {
          const conflict = rows.find((r) => r.slug === patch.slug && !targets.includes(r));
          if (conflict) {
            return { data: null, error: { code: "23505", message: "duplicate key" } };
          }
        }
        for (const row of targets) {
          Object.assign(row, patch, { updated_at: new Date().toISOString() });
        }
        return { data: targets, error: null };
      }

      if (op === "delete") {
        const targets = applyFilters(rows, filters);
        db[table] = rows.filter((r) => !targets.includes(r));
        return { data: targets, error: null };
      }

      let result = [...applyFilters(rows, filters)];
      for (let i = orders.length - 1; i >= 0; i -= 1) {
        const ord = orders[i]!;
        result.sort((a, b) => {
          const av = a[ord.col];
          const bv = b[ord.col];
          if (av === bv) return 0;
          if (av == null) return 1;
          if (bv == null) return -1;
          const cmp = av < bv ? -1 : 1;
          return ord.asc ? cmp : -cmp;
        });
      }
      if (rangeBounds) {
        result = result.slice(rangeBounds[0], rangeBounds[1] + 1);
      }
      if (limitCount !== null) {
        result = result.slice(0, limitCount);
      }
      return { data: result, error: null };
    };

    const builder = {
      select() {
        return builder;
      },
      insert(data: unknown) {
        op = "insert";
        payload = data;
        return builder;
      },
      upsert(data: unknown, opts?: { onConflict?: string }) {
        op = "upsert";
        payload = data;
        upsertConflict = opts?.onConflict ?? null;
        return builder;
      },
      update(data: unknown) {
        op = "update";
        payload = data;
        return builder;
      },
      delete() {
        op = "delete";
        return builder;
      },
      eq(col: string, val: unknown) {
        filters.push((r) => r[col] === val);
        return builder;
      },
      in(col: string, vals: unknown[]) {
        const set = new Set(vals);
        filters.push((r) => set.has(r[col]));
        return builder;
      },
      is(col: string, val: unknown) {
        filters.push((r) => (val === null ? r[col] == null : r[col] === val));
        return builder;
      },
      order(col: string, opts?: { ascending?: boolean }) {
        orders.push({ col, asc: opts?.ascending !== false });
        return builder;
      },
      range(from: number, to: number) {
        rangeBounds = [from, to];
        return builder;
      },
      limit(n: number) {
        limitCount = n;
        return builder;
      },
      async maybeSingle() {
        const res = execute();
        if (res.error) return res;
        const first = Array.isArray(res.data) ? res.data[0] ?? null : res.data;
        return { data: first, error: null };
      },
      async single() {
        const res = execute();
        if (res.error) return res;
        const first = Array.isArray(res.data) ? res.data[0] ?? null : res.data;
        if (!first) return { data: null, error: { message: "Not found" } };
        return { data: first, error: null };
      },
      then(resolve: (value: unknown) => unknown, reject?: (err: unknown) => unknown) {
        return Promise.resolve(execute()).then(resolve, reject);
      },
    };

    return builder;
  }

  return {
    from(table: keyof MockDb) {
      return makeBuilder(table);
    },
    storage: {
      from() {
        return {
          async upload(path: string) {
            return { data: { path }, error: null };
          },
          getPublicUrl(path: string) {
            return { data: { publicUrl: `https://example.supabase.co/storage/v1/object/public/stories-media/${path}` } };
          },
        };
      },
    },
    async rpc(fn: string) {
      if (fn === "get_my_auth_state") {
        return {
          data: [
            {
              session_active: true,
              session_id: `sess-${callerId}`,
              current_aal: "aal1",
              mfa_enrolled: false,
              mfa_required: false,
            },
          ],
          error: null,
        };
      }
      return { data: null, error: { message: `Unknown rpc: ${fn}` } };
    },
  };
}

function createTestHarness() {
  const adminId = "00000000-0000-4000-8000-000000000001";
  const userId = "00000000-0000-4000-8000-000000000002";
  const liveStoryId = "11111111-1111-4111-8111-111111111111";
  const previewStoryId = "22222222-2222-4222-8222-222222222222";
  const expiredStoryId = "33333333-3333-4333-8333-333333333333";
  const emptyStoryId = "44444444-4444-4444-8444-444444444444";

  const db: MockDb = {
    profiles: [
      { id: adminId, role: "admin", invite_redeemed_at: "2026-01-01T00:00:00.000Z", base_currency: "RUB", wrapped_settings: {} },
      { id: userId, role: "user", invite_redeemed_at: "2026-01-01T00:00:00.000Z", base_currency: "RUB", wrapped_settings: { coffeePriceMinor: 20000 } },
    ],
    feature_flags: [
      { key: "registration_invite_only", enabled: true, starts_at: null, ends_at: null, admin_preview: false, config: {} },
      { key: "stories_feed", enabled: true, starts_at: null, ends_at: null, admin_preview: false, config: {} },
      { key: "wrapped_2026", enabled: false, starts_at: null, ends_at: null, admin_preview: true, config: { year: 2026 } },
    ],
    stories: [
      {
        id: liveStoryId, slug: "live-story", title_ru: "Живая", title_en: "Live",
        cover_image_url: null, badge_ru: null, badge_en: null, is_published: true,
        admin_preview: false, starts_at: null, ends_at: null, sort_order: 1,
        created_by: adminId, created_at: "2026-12-01T00:00:00.000Z", updated_at: "2026-12-01T00:00:00.000Z", deleted_at: null,
      },
      {
        id: previewStoryId, slug: "preview-story", title_ru: "Превью", title_en: "Preview",
        cover_image_url: null, badge_ru: null, badge_en: null, is_published: false,
        admin_preview: true, starts_at: null, ends_at: null, sort_order: 0,
        created_by: adminId, created_at: "2026-12-02T00:00:00.000Z", updated_at: "2026-12-02T00:00:00.000Z", deleted_at: null,
      },
      {
        id: expiredStoryId, slug: "expired-story", title_ru: "Истекла", title_en: "Expired",
        cover_image_url: null, badge_ru: null, badge_en: null, is_published: true,
        admin_preview: false, starts_at: "2025-01-01T00:00:00.000Z", ends_at: "2025-02-01T00:00:00.000Z", sort_order: 2,
        created_by: adminId, created_at: "2026-12-03T00:00:00.000Z", updated_at: "2026-12-03T00:00:00.000Z", deleted_at: null,
      },
      {
        id: emptyStoryId, slug: "empty-story", title_ru: "Пустая", title_en: "Empty",
        cover_image_url: null, badge_ru: null, badge_en: null, is_published: true,
        admin_preview: false, starts_at: null, ends_at: null, sort_order: 3,
        created_by: adminId, created_at: "2026-12-04T00:00:00.000Z", updated_at: "2026-12-04T00:00:00.000Z", deleted_at: null,
      },
    ],
    story_slides: [
      {
        id: "55555555-5555-4555-8555-555555555551", story_id: liveStoryId, slide_order: 0,
        title_ru: "S1", title_en: "S1", body_ru: "B1", body_en: "B1",
        media_url: null, cta_label_ru: null, cta_label_en: null, cta_href: null, accent_token: "emerald",
        created_at: "2026-12-01T00:00:00.000Z", updated_at: "2026-12-01T00:00:00.000Z",
      },
      {
        id: "55555555-5555-4555-8555-555555555552", story_id: previewStoryId, slide_order: 0,
        title_ru: "P1", title_en: "P1", body_ru: "B1", body_en: "B1",
        media_url: null, cta_label_ru: null, cta_label_en: null, cta_href: null, accent_token: "ocean",
        created_at: "2026-12-02T00:00:00.000Z", updated_at: "2026-12-02T00:00:00.000Z",
      },
      {
        id: "55555555-5555-4555-8555-555555555553", story_id: expiredStoryId, slide_order: 0,
        title_ru: "E1", title_en: "E1", body_ru: "B1", body_en: "B1",
        media_url: null, cta_label_ru: null, cta_label_en: null, cta_href: null, accent_token: "sunset",
        created_at: "2026-12-03T00:00:00.000Z", updated_at: "2026-12-03T00:00:00.000Z",
      },
    ],
    story_views: [],
    accounts: [
      {
        id: "acc-admin-1", user_id: adminId, name: "Card", type: "debit", currency: "RUB",
        initial_balance_minor: 1000000, credit_limit_minor: 0, is_active: true, is_default: true, sort_order: 0,
        credit_payment_due_day: null, credit_grace_end_date: null, credit_min_payment_minor: null,
        bank_name: null, last4_digits: null, created_at: "2026-01-01T00:00:00.000Z", updated_at: "2026-01-01T00:00:00.000Z", deleted_at: null,
      },
    ],
    categories: [
      { id: "cat-1", user_id: adminId, name: "Food", kind: "expense", is_passive: false, monthly_limit_minor: null, icon: null, color: null, hint: "", sort_order: 0, created_at: "2026-01-01T00:00:00.000Z", updated_at: "2026-01-01T00:00:00.000Z", deleted_at: null },
    ],
    debts: [],
    transactions: [
      {
        id: "tx-1", user_id: adminId, occurred_at: "2026-03-10T10:00:00.000Z", type: "income",
        amount_minor: 10000000, category_id: null, account_from_id: "acc-admin-1", account_to_id: null,
        goal_id: null, debt_id: null, recurring_payment_id: null, comment: "Salary", status: "confirmed",
        source: "web", external_hash: null, created_at: "2026-03-10T10:00:00.000Z", updated_at: "2026-03-10T10:00:00.000Z", deleted_at: null,
      },
      {
        id: "tx-2", user_id: adminId, occurred_at: "2026-03-12T10:00:00.000Z", type: "passive_income",
        amount_minor: 90000, category_id: null, account_from_id: "acc-admin-1", account_to_id: null,
        goal_id: null, debt_id: null, recurring_payment_id: null, comment: "Cashback", status: "confirmed",
        source: "web", external_hash: null, created_at: "2026-03-12T10:00:00.000Z", updated_at: "2026-03-12T10:00:00.000Z", deleted_at: null,
      },
      {
        id: "tx-3", user_id: adminId, occurred_at: "2026-03-15T10:00:00.000Z", type: "expense",
        amount_minor: 200000, category_id: "cat-1", account_from_id: "acc-admin-1", account_to_id: null,
        goal_id: null, debt_id: null, recurring_payment_id: null, comment: "Groceries", status: "confirmed",
        source: "web", external_hash: null, created_at: "2026-03-15T10:00:00.000Z", updated_at: "2026-03-15T10:00:00.000Z", deleted_at: null,
      },
    ],
  };

  const deps: ApiDependencies = {
    async resolveAuth(req) {
      const token = req.headers.get("authorization");
      if (token === "Bearer admin") {
        return {
          userId: adminId,
          email: "admin@example.com",
          sessionId: `sess-${adminId}`,
          aal: "aal1",
          authMode: "bearer",
          supabase: createMockSupabase(db, adminId) as never,
        };
      }
      if (token === "Bearer user") {
        return {
          userId,
          email: "user@example.com",
          sessionId: `sess-${userId}`,
          aal: "aal1",
          authMode: "bearer",
          supabase: createMockSupabase(db, userId) as never,
        };
      }
      return null;
    },
    getPublicClient: () => null,
    getServiceClient: () => null,
  };

  return { app: createApiApp(deps), db, ids: { liveStoryId, previewStoryId, expiredStoryId, emptyStoryId } };
}

describe("PR 9 API routes (Stories, Admin Stories & Wrapped)", () => {
  it("hides admin_preview, expired, and 0-slide stories from regular users and blocks viewing hidden stories", async () => {
    const { app, ids } = createTestHarness();

    const userFeed = await app.request("/api/v1/stories", {
      headers: { Authorization: "Bearer user" },
    });
    expect(userFeed.status).toBe(200);
    const userJson = (await userFeed.json()) as { enabled: boolean; stories: Array<{ id: string; is_viewed: boolean }> };
    expect(userJson.enabled).toBe(true);
    expect(userJson.stories.map((s) => s.id)).toEqual([ids.liveStoryId]);

    const adminFeed = await app.request("/api/v1/stories", {
      headers: { Authorization: "Bearer admin" },
    });
    const adminJson = (await adminFeed.json()) as { stories: Array<{ id: string; is_admin_preview: boolean }> };
    expect(adminJson.stories.map((s) => s.id)).toEqual([ids.previewStoryId, ids.liveStoryId]);
    expect(adminJson.stories[0]?.is_admin_preview).toBe(true);

    const hiddenView = await app.request(`/api/v1/stories/${ids.previewStoryId}/view`, {
      method: "POST",
      headers: { Authorization: "Bearer user" },
    });
    expect(hiddenView.status).toBe(404);

    const liveView = await app.request(`/api/v1/stories/${ids.liveStoryId}/view`, {
      method: "POST",
      headers: { Authorization: "Bearer user" },
    });
    expect(liveView.status).toBe(200);

    const afterFeed = await app.request("/api/v1/stories", {
      headers: { Authorization: "Bearer user" },
    });
    const afterJson = (await afterFeed.json()) as { stories: Array<{ is_viewed: boolean }> };
    expect(afterJson.stories[0]?.is_viewed).toBe(true);
  });

  it("blocks non-admins from admin stories routes and supports admin CRUD + media magic-byte checks", async () => {
    const { app } = createTestHarness();

    const forbidden = await app.request("/api/v1/admin/stories", {
      headers: { Authorization: "Bearer user" },
    });
    expect(forbidden.status).toBe(403);

    const createdRes = await app.request("/api/v1/admin/stories", {
      method: "POST",
      headers: { Authorization: "Bearer admin", "Content-Type": "application/json" },
      body: JSON.stringify({
        slug: "new-feature-2026",
        title_ru: "Новинка",
        title_en: "New Feature",
        is_published: false,
        admin_preview: true,
        slides: [{ title_ru: "Слайд 1", title_en: "Slide 1", body_ru: "Описание", body_en: "Desc" }],
      }),
    });
    expect(createdRes.status).toBe(201);
    const created = (await createdRes.json()) as { story: { id: string; slides: Array<{ id: string }> } };
    expect(created.story.slides).toHaveLength(1);

    const dupRes = await app.request("/api/v1/admin/stories", {
      method: "POST",
      headers: { Authorization: "Bearer admin", "Content-Type": "application/json" },
      body: JSON.stringify({
        slug: "new-feature-2026",
        title_ru: "Дубль",
        title_en: "Dup",
      }),
    });
    expect(dupRes.status).toBe(409);

    // Reject spoofed PNG magic bytes
    const badForm = new FormData();
    badForm.append("file", new File([new Uint8Array([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12])], "fake.png", { type: "image/png" }));
    const badUpload = await app.request("/api/v1/admin/stories/media", {
      method: "POST",
      headers: { Authorization: "Bearer admin" },
      body: badForm,
    });
    expect(badUpload.status).toBe(400);

    // Accept valid PNG signature
    const pngBytes = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d]);
    const okForm = new FormData();
    okForm.append("file", new File([pngBytes], "cover.png", { type: "image/png" }));
    const okUpload = await app.request("/api/v1/admin/stories/media", {
      method: "POST",
      headers: { Authorization: "Bearer admin" },
      body: okForm,
    });
    expect(okUpload.status).toBe(201);
    const okJson = (await okUpload.json()) as { url: string };
    expect(okJson.url).toContain("/stories-media/");
  });

  it("gates /api/v1/wrapped behind wrapped_2026 flag + admin_preview and computes report accurately", async () => {
    const { app, db } = createTestHarness();

    const userRes = await app.request("/api/v1/wrapped", {
      headers: { Authorization: "Bearer user" },
    });
    expect(userRes.status).toBe(403);

    const adminRes = await app.request("/api/v1/wrapped?year=2026", {
      headers: { Authorization: "Bearer admin" },
    });
    expect(adminRes.status).toBe(200);
    const adminJson = (await adminRes.json()) as {
      year: number;
      is_admin_preview: boolean;
      report: { totalIncomeMinor: number; passiveIncomeMinor: number; freeCoffeesCount: number; netExpenseMinor: number };
    };
    expect(adminJson.year).toBe(2026);
    expect(adminJson.is_admin_preview).toBe(true);
    expect(adminJson.report.totalIncomeMinor).toBe(10090000);
    expect(adminJson.report.passiveIncomeMinor).toBe(90000);
    expect(adminJson.report.freeCoffeesCount).toBe(3); // 90000 / 30000 default from finance-core
    expect(adminJson.report.netExpenseMinor).toBe(200000);

    // Enable wrapped_2026 and check empty year for regular user
    const flag = db.feature_flags.find((f) => f.key === "wrapped_2026")!;
    flag.enabled = true;
    const enabledUserRes = await app.request("/api/v1/wrapped?year=2020", {
      headers: { Authorization: "Bearer user" },
    });
    expect(enabledUserRes.status).toBe(200);
    const enabledUserJson = (await enabledUserRes.json()) as {
      is_admin_preview: boolean;
      report: { transactionCount: number; titleKey: string };
    };
    expect(enabledUserJson.is_admin_preview).toBe(false);
    expect(enabledUserJson.report.transactionCount).toBe(0);
    expect(enabledUserJson.report.titleKey).toBe("starter");
  });
});
