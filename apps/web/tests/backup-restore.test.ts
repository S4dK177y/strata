import { describe, expect, it } from "vitest";
import type { ExportJsonResponse } from "@strata/api-contract";
import {
  planStrataBackupRestore,
  type ExistingBackupSnapshot,
} from "@/lib/backup-restore-planner";
import type { AppSupabaseClient, RequestAuthContext } from "@/lib/supabase/server";
import { createApiApp } from "@/server/api/app";
import type { ApiDependencies } from "@/server/api/types";

const USER_ID = "11111111-1111-4111-8111-111111111111";
const OTHER_USER_ID = "99999999-9999-4999-8999-999999999999";
const ACC_1 = "aaaaaaaa-aaaa-4aaa-8aaa-000000000001";
const ACC_2 = "aaaaaaaa-aaaa-4aaa-8aaa-000000000002";
const CAT_1 = "cccccccc-cccc-4ccc-8ccc-000000000001";
const CAT_2 = "cccccccc-cccc-4ccc-8ccc-000000000002";
const CAT_MISSING = "cccccccc-cccc-4ccc-8ccc-000000000099";
const RULE_1 = "12121212-1212-4121-8121-000000000001";
const RULE_2 = "12121212-1212-4121-8121-000000000002";
const TX_1 = "22222222-2222-4222-8222-000000000001";
const TX_2 = "22222222-2222-4222-8222-000000000002";
const TX_DUP = "22222222-2222-4222-8222-000000000003";
const SPLIT_1 = "33333333-3333-4333-8333-000000000001";
const SPLIT_2 = "33333333-3333-4333-8333-000000000002";
const T_OLD = "2026-12-01T10:00:00.000Z";
const T_MID = "2026-12-10T10:00:00.000Z";
const T_NEW = "2026-12-20T10:00:00.000Z";

function emptyExisting(): ExistingBackupSnapshot {
  return {
    profile: {
      display_name: "Current User",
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
    accounts: [],
    savings_rules: [],
    categories: [],
    goals: [],
    debts: [],
    recurring_payments: [],
    goal_transfers: [],
    recurring_payment_marks: [],
    transactions: [],
    transaction_splits: [],
  };
}

function makeAccount(id: string, name: string, overrides: Record<string, unknown> = {}) {
  return {
    id,
    user_id: OTHER_USER_ID,
    name,
    type: "debit" as const,
    currency: "RUB",
    initial_balance_minor: 100000,
    credit_limit_minor: 0,
    bank_name: null,
    last4_digits: null,
    is_active: true,
    is_default: false,
    credit_payment_due_day: null,
    credit_grace_end_date: null,
    credit_min_payment_minor: null,
    sort_order: 0,
    created_at: T_OLD,
    updated_at: T_MID,
    deleted_at: null,
    ...overrides,
  };
}

function makeTx(id: string, overrides: Record<string, unknown> = {}) {
  return {
    id,
    user_id: OTHER_USER_ID,
    occurred_at: T_MID,
    type: "expense" as const,
    amount_minor: 50000,
    category_id: CAT_1,
    account_from_id: ACC_1,
    account_to_id: null,
    goal_id: null,
    debt_id: null,
    recurring_payment_id: null,
    comment: "Groceries",
    status: "confirmed" as const,
    source: "web" as const,
    external_hash: null,
    created_at: T_OLD,
    updated_at: T_MID,
    deleted_at: null,
    ...overrides,
  };
}

function makeBackup(overrides: Partial<ExportJsonResponse> = {}): ExportJsonResponse {
  return {
    schema_version: "1.0",
    exported_at: T_NEW,
    profile: {
      display_name: "Restored Name",
      locale: "ru",
      base_currency: "RUB",
      theme: "light",
      accent: "ocean",
      privacy_blur_default: true,
      wrapped_settings: {
        coffeePriceMinor: 35000,
        shawarmaPriceMinor: 30000,
        subscriptionAvgMinor: 49900,
        workHoursPerMonth: 160,
        safeToSpendCreditMode: "exclude_credit",
        promoWarningDays: 14,
      },
    },
    accounts: [],
    savings_rules: [],
    categories: [],
    goals: [],
    goal_transfers: [],
    recurring_payments: [],
    recurring_payment_marks: [],
    debts: [],
    transactions: [],
    transaction_splits: [],
    ...overrides,
  };
}

describe("backup-restore planner", () => {
  it("handles skip_existing, prefer_newer, and overwrite_existing accurately", () => {
    const existing = emptyExisting();
    existing.accounts = [
      makeAccount(ACC_1, "Local Name", { user_id: USER_ID, updated_at: T_MID }),
      makeAccount(ACC_2, "Same Name", { user_id: USER_ID, updated_at: T_MID }),
    ];

    const backup = makeBackup({
      accounts: [
        makeAccount(ACC_1, "Newer Backup Name", { updated_at: T_NEW }),
        makeAccount(ACC_2, "Same Name", { updated_at: T_OLD }),
      ],
    });

    const skipPlan = planStrataBackupRestore({
      backup,
      existing,
      userId: USER_ID,
      conflictStrategy: "skip_existing",
      restoreProfile: false,
    });
    expect(skipPlan.preview.summary.unchanged).toBe(1);
    expect(skipPlan.preview.summary.conflicts_skipped).toBe(1);
    expect(skipPlan.preview.summary.to_update).toBe(0);

    const newerPlan = planStrataBackupRestore({
      backup,
      existing,
      userId: USER_ID,
      conflictStrategy: "prefer_newer",
      restoreProfile: false,
    });
    expect(newerPlan.preview.summary.unchanged).toBe(1);
    expect(newerPlan.preview.summary.to_update).toBe(1);
    expect(newerPlan.rpcPayload.accounts[0]?.user_id).toBe(USER_ID);

    // Older backup row should be skipped under prefer_newer, updated under overwrite_existing
    const olderBackup = makeBackup({
      accounts: [makeAccount(ACC_1, "Older Backup Name", { updated_at: T_OLD })],
    });
    expect(
      planStrataBackupRestore({
        backup: olderBackup,
        existing,
        userId: USER_ID,
        conflictStrategy: "prefer_newer",
        restoreProfile: false,
      }).preview.summary.conflicts_skipped
    ).toBe(1);
    expect(
      planStrataBackupRestore({
        backup: olderBackup,
        existing,
        userId: USER_ID,
        conflictStrategy: "overwrite_existing",
        restoreProfile: false,
      }).preview.summary.to_update
    ).toBe(1);
  });

  it("deduplicates external_hash and skips child splits of duplicate transactions", () => {
    const existing = emptyExisting();
    existing.accounts = [makeAccount(ACC_1, "Main", { user_id: USER_ID })];
    existing.transactions = [
      makeTx(TX_1, { user_id: USER_ID, external_hash: "apush:abc123" }),
    ];

    const backup = makeBackup({
      transactions: [
        makeTx(TX_DUP, { external_hash: "apush:abc123" }),
      ],
      transaction_splits: [
        {
          id: SPLIT_1,
          user_id: OTHER_USER_ID,
          transaction_id: TX_DUP,
          category_id: null,
          amount_minor: 20000,
          comment: "A",
          created_at: T_OLD,
          updated_at: T_MID,
          deleted_at: null,
        },
        {
          id: SPLIT_2,
          user_id: OTHER_USER_ID,
          transaction_id: TX_DUP,
          category_id: null,
          amount_minor: 30000,
          comment: "B",
          created_at: T_OLD,
          updated_at: T_MID,
          deleted_at: null,
        },
      ],
    });

    const plan = planStrataBackupRestore({
      backup,
      existing,
      userId: USER_ID,
      conflictStrategy: "skip_existing",
      restoreProfile: false,
    });
    expect(plan.preview.can_apply).toBe(true);
    expect(plan.preview.entities.transactions.duplicates_skipped).toBe(1);
    expect(plan.preview.entities.transaction_splits.duplicates_skipped).toBe(1 + 1);
    expect(plan.rpcPayload.transactions).toHaveLength(0);
    expect(plan.rpcPayload.transaction_splits).toHaveLength(0);
  });

  it("protects single active is_default account and skips conflicting savings_rules", () => {
    const existing = emptyExisting();
    existing.accounts = [
      makeAccount(ACC_1, "Local Primary", { user_id: USER_ID, is_default: true }),
    ];
    existing.savings_rules = [
      {
        id: RULE_1,
        user_id: USER_ID,
        account_id: ACC_1,
        accrual_type: "daily_balance",
        base_rate: 0.1,
        promo_rate: 0.15,
        promo_end_date: null,
        capitalization: true,
        min_balance_override_minor: null,
        auto_accrual: false,
        payout_day: 1,
        auto_accrual_mode: "draft",
        payout_account_id: null,
        last_accrued_period: null,
        created_at: T_OLD,
        updated_at: T_MID,
        deleted_at: null,
      },
    ];

    const backup = makeBackup({
      accounts: [makeAccount(ACC_2, "Incoming Primary", { is_default: true })],
      savings_rules: [
        {
          id: RULE_2,
          user_id: OTHER_USER_ID,
          account_id: ACC_1,
          accrual_type: "daily_balance",
          base_rate: 0.1,
          promo_rate: 0.15,
          promo_end_date: null,
          capitalization: true,
          min_balance_override_minor: null,
          auto_accrual: false,
          payout_day: 1,
          auto_accrual_mode: "draft",
          payout_account_id: null,
          last_accrued_period: null,
          created_at: T_OLD,
          updated_at: T_MID,
          deleted_at: null,
        },
      ],
    });

    const skipPlan = planStrataBackupRestore({
      backup,
      existing,
      userId: USER_ID,
      conflictStrategy: "skip_existing",
      restoreProfile: false,
    });
    expect(skipPlan.rpcPayload.accounts[0]?.is_default).toBe(false);
    expect(skipPlan.rpcPayload.clear_existing_default).toBe(false);
    expect(skipPlan.preview.entities.savings_rules.conflicts_skipped).toBe(1);

    const overwritePlan = planStrataBackupRestore({
      backup,
      existing,
      userId: USER_ID,
      conflictStrategy: "overwrite_existing",
      restoreProfile: true,
    });
    expect(overwritePlan.rpcPayload.accounts[0]?.is_default).toBe(true);
    expect(overwritePlan.rpcPayload.clear_existing_default).toBe(true);
    expect(overwritePlan.rpcPayload.incoming_default_account_id).toBe(ACC_2);
    expect(overwritePlan.preview.summary.profile_will_update).toBe(true);
  });

  it("clears dangling optional FKs with warnings and blocks invalid split sums", () => {
    const existing = emptyExisting();
    existing.accounts = [makeAccount(ACC_1, "Main", { user_id: USER_ID })];

    const danglingPlan = planStrataBackupRestore({
      backup: makeBackup({
        transactions: [makeTx(TX_1, { category_id: CAT_MISSING })],
      }),
      existing,
      userId: USER_ID,
      conflictStrategy: "skip_existing",
      restoreProfile: false,
    });
    expect(danglingPlan.preview.can_apply).toBe(true);
    expect(danglingPlan.rpcPayload.transactions[0]?.category_id).toBeNull();
    expect(danglingPlan.preview.warnings.length).toBeGreaterThan(0);

    const badSplitsPlan = planStrataBackupRestore({
      backup: makeBackup({
        categories: [
          {
            id: CAT_1,
            user_id: OTHER_USER_ID,
            name: "Food",
            kind: "expense",
            is_passive: false,
            monthly_limit_minor: null,
            icon: null,
            color: null,
            hint: null,
            sort_order: 0,
            created_at: T_OLD,
            updated_at: T_MID,
            deleted_at: null,
          },
          {
            id: CAT_2,
            user_id: OTHER_USER_ID,
            name: "Home",
            kind: "expense",
            is_passive: false,
            monthly_limit_minor: null,
            icon: null,
            color: null,
            hint: null,
            sort_order: 1,
            created_at: T_OLD,
            updated_at: T_MID,
            deleted_at: null,
          },
        ],
        transactions: [makeTx(TX_2, { amount_minor: 50000 })],
        transaction_splits: [
          {
            id: SPLIT_1,
            user_id: OTHER_USER_ID,
            transaction_id: TX_2,
            category_id: CAT_1,
            amount_minor: 20000,
            comment: "A",
            created_at: T_OLD,
            updated_at: T_MID,
            deleted_at: null,
          },
          {
            id: SPLIT_2,
            user_id: OTHER_USER_ID,
            transaction_id: TX_2,
            category_id: CAT_2,
            amount_minor: 20000,
            comment: "B",
            created_at: T_OLD,
            updated_at: T_MID,
            deleted_at: null,
          },
        ],
      }),
      existing,
      userId: USER_ID,
      conflictStrategy: "skip_existing",
      restoreProfile: false,
    });
    expect(badSplitsPlan.preview.can_apply).toBe(false);
    expect(badSplitsPlan.preview.errors.some((e) => e.includes("does not match"))).toBe(true);
  });
});

describe("POST /api/v1/import/json route", () => {
  function createHarness() {
    const rpcCalls: Array<{ fn: string; args: Record<string, unknown> }> = [];
    const tables: Record<string, Array<Record<string, unknown>>> = {
      feature_flags: [
        {
          key: "registration_invite_only",
          enabled: true,
          starts_at: null,
          ends_at: null,
          admin_preview: false,
          config: {},
          updated_at: T_OLD,
        },
      ],
      profiles: [
        {
          id: USER_ID,
          role: "user",
          display_name: "Current User",
          locale: "en",
          base_currency: "RUB",
          theme: "dark",
          accent: "emerald",
          privacy_blur_default: false,
          onboarding_completed: true,
          invite_redeemed_at: T_OLD,
          tour_completed_at: null,
          dashboard_layout: null,
          wrapped_settings: {},
          created_at: T_OLD,
          updated_at: T_OLD,
        },
      ],
      accounts: [],
      savings_rules: [],
      categories: [],
      goals: [],
      debts: [],
      recurring_payments: [],
      goal_transfers: [],
      recurring_payment_marks: [],
      transactions: [],
      transaction_splits: [],
    };

    const mockClient = {
      from(table: string) {
        const filters: Array<(row: Record<string, unknown>) => boolean> = [];
        const builder = {
          select() {
            return builder;
          },
          eq(col: string, val: unknown) {
            filters.push((r) => r[col] === val);
            return builder;
          },
          maybeSingle: async () => {
            const rows = (tables[table] ?? []).filter((r) => filters.every((fn) => fn(r)));
            return { data: rows[0] ?? null, error: null };
          },
          then: (onFulfilled: (v: { data: Array<Record<string, unknown>>; error: null }) => unknown) => {
            const rows = (tables[table] ?? []).filter((r) => filters.every((fn) => fn(r)));
            return Promise.resolve({ data: rows, error: null }).then(onFulfilled);
          },
        };
        return builder;
      },
      async rpc(fn: string, args: Record<string, unknown>) {
        if (fn === "get_my_auth_state") {
          return {
            data: {
              session_active: true,
              session_id: "sess-1",
              current_aal: "aal1",
              mfa_enrolled: false,
              mfa_required: false,
            },
            error: null,
          };
        }
        rpcCalls.push({ fn, args });
        return { data: { ok: true }, error: null };
      },
    } as unknown as AppSupabaseClient;

    const deps: ApiDependencies = {
      async resolveAuth(req) {
        if (req.headers.get("authorization") !== "Bearer valid-token") return null;
        return {
          userId: USER_ID,
          email: "user@strata.local",
          sessionId: "sess-1",
          aal: "aal1",
          supabase: mockClient,
          authMode: "bearer",
        } as RequestAuthContext;
      },
      getPublicClient() {
        return mockClient;
      },
      getServiceClient() {
        return mockClient;
      },
    };

    return { app: createApiApp(deps), rpcCalls };
  }

  it("rejects unauthenticated requests with 401 and invalid schema_version with 400", async () => {
    const { app } = createHarness();
    const unauth = await app.request("/api/v1/import/json", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ backup: makeBackup() }),
    });
    expect(unauth.status).toBe(401);

    const badVer = await app.request("/api/v1/import/json", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer valid-token",
      },
      body: JSON.stringify({ backup: { ...makeBackup(), schema_version: "2.0" } }),
    });
    expect(badVer.status).toBe(400);
  });

  it("previews without RPC write on dry_run=true and calls apply_strata_backup_v1 on dry_run=false", async () => {
    const { app, rpcCalls } = createHarness();
    const backup = makeBackup({
      accounts: [makeAccount(ACC_1, "Imported Debit", { is_default: true })],
    });

    const dryRes = await app.request("/api/v1/import/json", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer valid-token",
      },
      body: JSON.stringify({ backup, dry_run: true }),
    });
    expect(dryRes.status).toBe(200);
    const dryBody = (await dryRes.json()) as {
      applied: boolean;
      can_apply: boolean;
      summary: { to_create: number };
    };
    expect(dryBody.applied).toBe(false);
    expect(dryBody.can_apply).toBe(true);
    expect(dryBody.summary.to_create).toBe(1);
    expect(rpcCalls).toHaveLength(0);

    const applyRes = await app.request("/api/v1/import/json", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer valid-token",
      },
      body: JSON.stringify({ backup, dry_run: false, restore_profile: false }),
    });
    expect(applyRes.status).toBe(200);
    const applyBody = (await applyRes.json()) as { applied: boolean; dry_run: boolean };
    expect(applyBody.applied).toBe(true);
    expect(applyBody.dry_run).toBe(false);
    expect(rpcCalls).toHaveLength(1);
    expect(rpcCalls[0]?.fn).toBe("apply_strata_backup_v1");
  });
});
