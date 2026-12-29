import { describe, expect, it } from "vitest";
import {
  ExportJsonResponseSchema,
  SYNC_ENTITY_ORDER,
  SyncPushRequestSchema,
  TransactionBulkRequestSchema,
  TransactionCreateRequestSchema,
  TransactionUpdateRequestSchema,
} from "../src/index";

const UUID_1 = "11111111-1111-4111-8111-111111111111";
const UUID_2 = "22222222-2222-4222-8222-222222222222";
const UUID_3 = "33333333-3333-4333-8333-333333333333";

describe("@strata/api-contract v1.7.0 splits & bulk", () => {
  it("orders transaction_splits strictly after transactions in SYNC_ENTITY_ORDER", () => {
    const txIdx = SYNC_ENTITY_ORDER.indexOf("transactions");
    const splitIdx = SYNC_ENTITY_ORDER.indexOf("transaction_splits");
    expect(txIdx).toBeGreaterThanOrEqual(0);
    expect(splitIdx).toBeGreaterThan(txIdx);
  });

  it("validates split invariants on TransactionCreateRequestSchema", () => {
    const valid = TransactionCreateRequestSchema.safeParse({
      occurred_at: "2026-12-29T10:00:00Z",
      type: "expense",
      amount_minor: 50000,
      account_from_id: UUID_1,
      splits: [
        { category_id: UUID_2, amount_minor: 35000, comment: "Groceries" },
        { category_id: UUID_3, amount_minor: 15000, comment: "Household" },
      ],
    });
    expect(valid.success).toBe(true);

    const mismatch = TransactionCreateRequestSchema.safeParse({
      occurred_at: "2026-12-29T10:00:00Z",
      type: "expense",
      amount_minor: 50000,
      account_from_id: UUID_1,
      splits: [
        { category_id: UUID_2, amount_minor: 30000 },
        { category_id: UUID_3, amount_minor: 10000 },
      ],
    });
    expect(mismatch.success).toBe(false);

    const singleSplit = TransactionCreateRequestSchema.safeParse({
      occurred_at: "2026-12-29T10:00:00Z",
      type: "expense",
      amount_minor: 50000,
      account_from_id: UUID_1,
      splits: [{ category_id: UUID_2, amount_minor: 50000 }],
    });
    expect(singleSplit.success).toBe(false);

    const transferSplit = TransactionCreateRequestSchema.safeParse({
      occurred_at: "2026-12-29T10:00:00Z",
      type: "transfer",
      amount_minor: 50000,
      account_from_id: UUID_1,
      account_to_id: UUID_2,
      splits: [
        { category_id: null, amount_minor: 30000 },
        { category_id: null, amount_minor: 20000 },
      ],
    });
    expect(transferSplit.success).toBe(false);

    const clearSplits = TransactionUpdateRequestSchema.safeParse({ splits: [] });
    expect(clearSplits.success).toBe(true);
  });

  it("validates TransactionBulkRequestSchema actions", () => {
    expect(
      TransactionBulkRequestSchema.safeParse({
        action: "update",
        ids: [UUID_1, UUID_2],
        category_id: UUID_3,
      }).success
    ).toBe(true);
    expect(
      TransactionBulkRequestSchema.safeParse({
        action: "update",
        ids: [UUID_1],
      }).success
    ).toBe(false);
    expect(
      TransactionBulkRequestSchema.safeParse({
        action: "delete",
        ids: [UUID_1],
      }).success
    ).toBe(true);
    expect(
      TransactionBulkRequestSchema.safeParse({
        action: "restore",
        ids: [UUID_1],
      }).success
    ).toBe(true);
    expect(
      TransactionBulkRequestSchema.safeParse({
        action: "delete",
        ids: [],
      }).success
    ).toBe(false);
  });

  it("accepts transaction_splits mutations in SyncPushRequestSchema and default empty array in ExportJsonResponseSchema", () => {
    const push = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transaction_splits",
          operation: "upsert",
          id: UUID_3,
          updated_at: "2026-12-29T10:00:00Z",
          payload: {
            transaction_id: UUID_1,
            category_id: UUID_2,
            amount_minor: 25000,
            comment: "Split line",
          },
        },
        {
          entity: "transaction_splits",
          operation: "delete",
          id: UUID_3,
          updated_at: "2026-12-29T10:05:00Z",
        },
      ],
    });
    expect(push.success).toBe(true);

    const exported = ExportJsonResponseSchema.parse({
      schema_version: "1.0",
      exported_at: "2026-12-29T10:00:00Z",
      profile: {
        display_name: "Demo",
        locale: "en",
        base_currency: "RUB",
        theme: "dark",
        accent: "emerald",
        privacy_blur_default: false,
        wrapped_settings: {},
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
    });
    expect(exported.transaction_splits).toEqual([]);
  });
});
