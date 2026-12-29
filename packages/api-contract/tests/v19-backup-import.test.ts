import { describe, expect, it } from "vitest";
import {
  BackupConflictStrategySchema,
  ImportBackupRequestSchema,
  ImportBackupResponseSchema,
  SYNC_ENTITY_ORDER,
} from "../src";

const NOW = "2026-12-29T12:00:00.000Z";
const USER_ID = "00000000-0000-4000-8000-000000000001";
const ACC_ID = "00000000-0000-4000-8000-000000000010";
const TX_ID = "00000000-0000-4000-8000-000000000020";

function makeMinimalBackup(overrides: Record<string, unknown> = {}) {
  return {
    schema_version: "1.0",
    exported_at: NOW,
    profile: {
      display_name: "Test User",
      locale: "en",
      base_currency: "RUB",
      theme: "dark",
      accent: "emerald",
      privacy_blur_default: false,
      wrapped_settings: {},
    },
    accounts: [
      {
        id: ACC_ID,
        user_id: USER_ID,
        name: "Main Debit",
        type: "debit",
        currency: "RUB",
        initial_balance_minor: 100000,
        credit_limit_minor: 0,
        bank_name: null,
        last4_digits: null,
        is_active: true,
        is_default: true,
        credit_payment_due_day: null,
        credit_grace_end_date: null,
        credit_min_payment_minor: null,
        sort_order: 0,
        created_at: NOW,
        updated_at: NOW,
        deleted_at: null,
      },
    ],
    savings_rules: [],
    categories: [],
    goals: [],
    goal_transfers: [],
    recurring_payments: [],
    recurring_payment_marks: [],
    debts: [],
    transactions: [
      {
        id: TX_ID,
        user_id: USER_ID,
        occurred_at: NOW,
        type: "expense",
        amount_minor: 15000,
        category_id: null,
        account_from_id: ACC_ID,
        account_to_id: null,
        goal_id: null,
        debt_id: null,
        recurring_payment_id: null,
        comment: "Lunch",
        status: "confirmed",
        source: "web",
        external_hash: null,
        created_at: NOW,
        updated_at: NOW,
        deleted_at: null,
      },
    ],
    ...overrides,
  };
}

describe("v1.9 backup import contract", () => {
  it("accepts valid Strata JSON v1.0 backup including pre-v1.7 files without transaction_splits", () => {
    const parsed = ImportBackupRequestSchema.parse({
      backup: makeMinimalBackup(),
    });
    expect(parsed.conflict_strategy).toBe("skip_existing");
    expect(parsed.restore_profile).toBe(false);
    expect(parsed.dry_run).toBe(true);
    expect(parsed.backup.transaction_splits).toEqual([]);
  });

  it("rejects non-1.0 schema_version and invalid amounts", () => {
    expect(
      ImportBackupRequestSchema.safeParse({
        backup: makeMinimalBackup({ schema_version: "2.0" }),
      }).success
    ).toBe(false);

    const badTx = {
      ...makeMinimalBackup().transactions[0],
      amount_minor: -500,
    };
    expect(
      ImportBackupRequestSchema.safeParse({
        backup: makeMinimalBackup({ transactions: [badTx] }),
      }).success
    ).toBe(false);
  });

  it("validates conflict strategies and response shape", () => {
    expect(BackupConflictStrategySchema.parse("prefer_newer")).toBe("prefer_newer");
    expect(BackupConflictStrategySchema.parse("overwrite_existing")).toBe("overwrite_existing");
    expect(BackupConflictStrategySchema.safeParse("drop_all").success).toBe(false);

    const entities = Object.fromEntries(
      SYNC_ENTITY_ORDER.map((k) => [
        k,
        {
          in_backup: 0,
          to_create: 0,
          to_update: 0,
          unchanged: 0,
          conflicts_skipped: 0,
          duplicates_skipped: 0,
        },
      ])
    );
    const resp = ImportBackupResponseSchema.parse({
      dry_run: true,
      conflict_strategy: "skip_existing",
      schema_version: "1.0",
      exported_at: NOW,
      can_apply: true,
      applied: false,
      summary: {
        total_in_backup: 2,
        to_create: 2,
        to_update: 0,
        unchanged: 0,
        conflicts_skipped: 0,
        duplicates_skipped: 0,
        profile_will_update: false,
      },
      entities,
      warnings: [],
      errors: [],
    });
    expect(resp.can_apply).toBe(true);
  });
});
