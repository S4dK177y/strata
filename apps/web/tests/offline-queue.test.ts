import { describe, expect, it } from "vitest";
import type { SyncMutation } from "@strata/api-contract";
import { createMemoryOfflineStorage } from "@/lib/offline/offline-db";
import {
  clearUserOfflineData,
  enqueueOfflineMutations,
  flushOfflineQueue,
  listPendingMutations,
  loadOfflineSnapshot,
  saveOfflineSnapshot,
} from "@/lib/offline/offline-sync-queue";

const USER_A = "11111111-1111-4111-8111-111111111111";
const USER_B = "22222222-2222-4222-8222-222222222222";
const DEBT_ID = "dddddddd-dddd-4ddd-8ddd-000000000001";
const TX_ID = "aaaaaaaa-aaaa-4aaa-8aaa-000000000001";
const SPLIT_ID = "bbbbbbbb-bbbb-4bbb-8bbb-000000000001";
const T1 = "2026-12-29T10:00:00.000Z";
const T2 = "2026-12-29T10:05:00.000Z";

function makeTxUpsert(id: string, amountMinor: number, updatedAt = T1): SyncMutation {
  return {
    entity: "transactions",
    operation: "upsert",
    id,
    updated_at: updatedAt,
    payload: {
      occurred_at: updatedAt,
      type: "expense",
      amount_minor: amountMinor,
      category_id: null,
      account_from_id: null,
      account_to_id: null,
      goal_id: null,
      debt_id: null,
      recurring_payment_id: null,
      comment: "Offline item",
      status: "draft",
      source: "web",
      external_hash: null,
    },
  };
}

describe("offline IndexedDB mutation queue", () => {
  it("sorts queued mutations in FK order and coalesces repeated edits to the same entity ID", async () => {
    const storage = createMemoryOfflineStorage();
    const splitMut: SyncMutation = {
      entity: "transaction_splits",
      operation: "upsert",
      id: SPLIT_ID,
      updated_at: T1,
      payload: {
        transaction_id: TX_ID,
        category_id: null,
        amount_minor: 10000,
        comment: "Part",
      },
    };
    const debtMut: SyncMutation = {
      entity: "debts",
      operation: "upsert",
      id: DEBT_ID,
      updated_at: T1,
      payload: {
        direction: "lent",
        counterparty: "Alex",
        amount_minor: 50000,
        manual_repaid_minor: 0,
        opened_at: "2026-12-29",
        due_date: null,
        comment: "",
      },
    };

    await enqueueOfflineMutations(USER_A, [splitMut, makeTxUpsert(TX_ID, 10000, T1), debtMut], storage);
    // Coalesce repeated edit to TX_ID
    await enqueueOfflineMutations(USER_A, [makeTxUpsert(TX_ID, 25000, T2)], storage);

    const pending = await listPendingMutations(USER_A, storage);
    expect(pending.map((p) => p.entity)).toEqual([
      "debts",
      "transactions",
      "transaction_splits",
    ]);
    const txItem = pending.find((p) => p.entity === "transactions");
    expect(txItem?.mutation.operation).toBe("upsert");
    if (txItem?.mutation.operation === "upsert" && txItem.mutation.entity === "transactions") {
      expect(txItem.mutation.payload.amount_minor).toBe(25000);
    }
  });

  it("keeps queued mutations and increments attempts on network error, then clears on applied", async () => {
    const storage = createMemoryOfflineStorage();
    await enqueueOfflineMutations(USER_A, [makeTxUpsert(TX_ID, 15000)], storage);

    const failed = await flushOfflineQueue(
      USER_A,
      async () => {
        throw new TypeError("Failed to fetch");
      },
      storage
    );
    expect(failed.hadNetworkError).toBe(true);
    expect(failed.remainingCount).toBe(1);
    const afterFail = await listPendingMutations(USER_A, storage);
    expect(afterFail[0]?.attempts).toBe(1);
    expect(afterFail[0]?.lastError).toBe("Failed to fetch");

    const ok = await flushOfflineQueue(
      USER_A,
      async (muts) => ({
        server_time: T2,
        results: muts.map((m) => ({
          entity: m.entity,
          id: m.id,
          status: "applied" as const,
        })),
      }),
      storage
    );
    expect(ok.hadNetworkError).toBe(false);
    expect(ok.appliedCount).toBe(1);
    expect(ok.remainingCount).toBe(0);
  });

  it("isolates snapshots and queues strictly per user_id", async () => {
    const storage = createMemoryOfflineStorage();
    await saveOfflineSnapshot(USER_A, "accounts", [{ name: "User A Acc" }], storage);
    await saveOfflineSnapshot(USER_B, "accounts", [{ name: "User B Acc" }], storage);
    await enqueueOfflineMutations(USER_A, [makeTxUpsert(TX_ID, 1000)], storage);
    await enqueueOfflineMutations(USER_B, [makeTxUpsert(TX_ID, 2000)], storage);

    await clearUserOfflineData(USER_A, storage);

    expect(await loadOfflineSnapshot(USER_A, "accounts", storage)).toBeNull();
    expect(await listPendingMutations(USER_A, storage)).toHaveLength(0);
    expect(await loadOfflineSnapshot<Array<{ name: string }>>(USER_B, "accounts", storage)).toEqual([
      { name: "User B Acc" },
    ]);
    expect(await listPendingMutations(USER_B, storage)).toHaveLength(1);
  });
});
