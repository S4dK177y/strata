import {
  SYNC_ENTITY_ORDER,
  type SyncEntityName,
  type SyncMutation,
  type SyncPushResponse,
} from "@strata/api-contract";
import {
  getDefaultOfflineStorage,
  type OfflineQueuedMutation,
  type OfflineStorageAdapter,
} from "./offline-db";

export const OFFLINE_QUEUE_CHANGED_EVENT = "strata:offline-queue-changed";

const ENTITY_RANK = new Map<SyncEntityName, number>(
  SYNC_ENTITY_ORDER.map((entity, idx) => [entity, idx])
);

function dispatchQueueChanged() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent(OFFLINE_QUEUE_CHANGED_EVENT));
  }
}

export function buildQueueId(userId: string, entity: SyncEntityName, entityId: string): string {
  return `${userId}:${entity}:${entityId}`;
}

export function sortQueuedMutationsForPush(
  items: OfflineQueuedMutation[]
): OfflineQueuedMutation[] {
  return [...items].sort((a, b) => {
    const rankDiff = (ENTITY_RANK.get(a.entity) ?? 99) - (ENTITY_RANK.get(b.entity) ?? 99);
    if (rankDiff !== 0) return rankDiff;
    const tDiff = Date.parse(a.createdAt) - Date.parse(b.createdAt);
    if (!Number.isNaN(tDiff) && tDiff !== 0) return tDiff;
    return a.queueId.localeCompare(b.queueId);
  });
}

export async function enqueueOfflineMutations(
  userId: string,
  mutations: SyncMutation[],
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<number> {
  if (!userId || mutations.length === 0) return 0;
  const nowIso = new Date().toISOString();
  for (const mutation of mutations) {
    const queueId = buildQueueId(userId, mutation.entity, mutation.id);
    const existing = await storage.getQueuedMutation(queueId);
    const record: OfflineQueuedMutation = {
      queueId,
      userId,
      entity: mutation.entity,
      entityId: mutation.id,
      mutation,
      createdAt: existing?.createdAt ?? nowIso,
      attempts: existing?.attempts ?? 0,
      lastError: null,
    };
    await storage.putQueuedMutation(record);
  }
  dispatchQueueChanged();
  const pending = await storage.listQueuedMutations(userId);
  return pending.length;
}

export async function listPendingMutations(
  userId: string,
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<OfflineQueuedMutation[]> {
  if (!userId) return [];
  const rows = await storage.listQueuedMutations(userId);
  return sortQueuedMutationsForPush(rows);
}

export async function saveOfflineSnapshot<T>(
  userId: string,
  scope: string,
  data: T,
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<void> {
  if (!userId) return;
  await storage.putSnapshot({
    key: `${userId}:${scope}`,
    userId,
    scope,
    data,
    updatedAt: new Date().toISOString(),
  });
}

export async function loadOfflineSnapshot<T>(
  userId: string,
  scope: string,
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<T | null> {
  if (!userId) return null;
  const record = await storage.getSnapshot(`${userId}:${scope}`);
  return record ? (record.data as T) : null;
}

export async function clearUserOfflineData(
  userId: string,
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<void> {
  if (!userId) return;
  await storage.clearUserData(userId);
  dispatchQueueChanged();
}

export interface FlushQueueResult {
  appliedCount: number;
  conflictCount: number;
  rejectedCount: number;
  remainingCount: number;
  hadNetworkError: boolean;
}

export async function flushOfflineQueue(
  userId: string,
  pushFn: (mutations: SyncMutation[]) => Promise<SyncPushResponse>,
  storage: OfflineStorageAdapter = getDefaultOfflineStorage()
): Promise<FlushQueueResult> {
  const pending = await listPendingMutations(userId, storage);
  if (pending.length === 0) {
    return {
      appliedCount: 0,
      conflictCount: 0,
      rejectedCount: 0,
      remainingCount: 0,
      hadNetworkError: false,
    };
  }

  let response: SyncPushResponse;
  try {
    response = await pushFn(pending.map((item) => item.mutation));
  } catch (err) {
    const message = err instanceof Error ? err.message : "Network error";
    for (const item of pending) {
      await storage.putQueuedMutation({
        ...item,
        attempts: item.attempts + 1,
        lastError: message,
      });
    }
    dispatchQueueChanged();
    return {
      appliedCount: 0,
      conflictCount: 0,
      rejectedCount: 0,
      remainingCount: pending.length,
      hadNetworkError: true,
    };
  }

  let appliedCount = 0;
  let conflictCount = 0;
  let rejectedCount = 0;

  for (const res of response.results) {
    const queueId = buildQueueId(userId, res.entity, res.id);
    if (res.status === "applied") {
      appliedCount += 1;
      await storage.deleteQueuedMutation(queueId);
    } else if (res.status === "conflict_server_wins") {
      conflictCount += 1;
      await storage.deleteQueuedMutation(queueId);
    } else if (res.status === "rejected") {
      rejectedCount += 1;
      await storage.deleteQueuedMutation(queueId);
    }
  }

  dispatchQueueChanged();
  const remaining = await storage.listQueuedMutations(userId);
  return {
    appliedCount,
    conflictCount,
    rejectedCount,
    remainingCount: remaining.length,
    hadNetworkError: false,
  };
}
