import type { SyncEntityName, SyncMutation } from "@strata/api-contract";

export const OFFLINE_DB_NAME = "strata_pwa_offline_v1";
export const OFFLINE_DB_VERSION = 1;
const SNAPSHOTS_STORE = "snapshots";
const QUEUE_STORE = "mutation_queue";

export interface OfflineSnapshotRecord {
  key: string;
  userId: string;
  scope: string;
  data: unknown;
  updatedAt: string;
}

export interface OfflineQueuedMutation {
  queueId: string;
  userId: string;
  entity: SyncEntityName;
  entityId: string;
  mutation: SyncMutation;
  createdAt: string;
  attempts: number;
  lastError: string | null;
}

export interface OfflineStorageAdapter {
  putSnapshot(record: OfflineSnapshotRecord): Promise<void>;
  getSnapshot(key: string): Promise<OfflineSnapshotRecord | null>;
  putQueuedMutation(record: OfflineQueuedMutation): Promise<void>;
  getQueuedMutation(queueId: string): Promise<OfflineQueuedMutation | null>;
  listQueuedMutations(userId: string): Promise<OfflineQueuedMutation[]>;
  deleteQueuedMutation(queueId: string): Promise<void>;
  clearUserData(userId: string): Promise<void>;
}

function wrapRequest<T>(req: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error("IndexedDB request failed"));
  });
}

function openOfflineDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(OFFLINE_DB_NAME, OFFLINE_DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(SNAPSHOTS_STORE)) {
        const snapStore = db.createObjectStore(SNAPSHOTS_STORE, { keyPath: "key" });
        snapStore.createIndex("by_user", "userId", { unique: false });
      }
      if (!db.objectStoreNames.contains(QUEUE_STORE)) {
        const queueStore = db.createObjectStore(QUEUE_STORE, { keyPath: "queueId" });
        queueStore.createIndex("by_user", "userId", { unique: false });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error("Failed to open IndexedDB"));
  });
}

export function createIndexedDbStorage(): OfflineStorageAdapter {
  let dbPromise: Promise<IDBDatabase> | null = null;
  const getDb = () => {
    if (!dbPromise) dbPromise = openOfflineDb();
    return dbPromise;
  };

  return {
    async putSnapshot(record) {
      const db = await getDb();
      const tx = db.transaction(SNAPSHOTS_STORE, "readwrite");
      await wrapRequest(tx.objectStore(SNAPSHOTS_STORE).put(record));
    },
    async getSnapshot(key) {
      const db = await getDb();
      const tx = db.transaction(SNAPSHOTS_STORE, "readonly");
      const res = await wrapRequest(tx.objectStore(SNAPSHOTS_STORE).get(key));
      return (res as OfflineSnapshotRecord | undefined) ?? null;
    },
    async putQueuedMutation(record) {
      const db = await getDb();
      const tx = db.transaction(QUEUE_STORE, "readwrite");
      await wrapRequest(tx.objectStore(QUEUE_STORE).put(record));
    },
    async getQueuedMutation(queueId) {
      const db = await getDb();
      const tx = db.transaction(QUEUE_STORE, "readonly");
      const res = await wrapRequest(tx.objectStore(QUEUE_STORE).get(queueId));
      return (res as OfflineQueuedMutation | undefined) ?? null;
    },
    async listQueuedMutations(userId) {
      const db = await getDb();
      const tx = db.transaction(QUEUE_STORE, "readonly");
      const index = tx.objectStore(QUEUE_STORE).index("by_user");
      const rows = await wrapRequest(index.getAll(userId));
      return (rows as OfflineQueuedMutation[]) ?? [];
    },
    async deleteQueuedMutation(queueId) {
      const db = await getDb();
      const tx = db.transaction(QUEUE_STORE, "readwrite");
      await wrapRequest(tx.objectStore(QUEUE_STORE).delete(queueId));
    },
    async clearUserData(userId) {
      const db = await getDb();
      const snapTx = db.transaction(SNAPSHOTS_STORE, "readwrite");
      const snapIndex = snapTx.objectStore(SNAPSHOTS_STORE).index("by_user");
      const snapKeys = (await wrapRequest(snapIndex.getAllKeys(userId))) as IDBValidKey[];
      for (const k of snapKeys) {
        snapTx.objectStore(SNAPSHOTS_STORE).delete(k);
      }

      const qTx = db.transaction(QUEUE_STORE, "readwrite");
      const qIndex = qTx.objectStore(QUEUE_STORE).index("by_user");
      const qKeys = (await wrapRequest(qIndex.getAllKeys(userId))) as IDBValidKey[];
      for (const k of qKeys) {
        qTx.objectStore(QUEUE_STORE).delete(k);
      }
    },
  };
}

export function createMemoryOfflineStorage(): OfflineStorageAdapter {
  const snapshots = new Map<string, OfflineSnapshotRecord>();
  const queue = new Map<string, OfflineQueuedMutation>();

  return {
    async putSnapshot(record) {
      snapshots.set(record.key, record);
    },
    async getSnapshot(key) {
      return snapshots.get(key) ?? null;
    },
    async putQueuedMutation(record) {
      queue.set(record.queueId, record);
    },
    async getQueuedMutation(queueId) {
      return queue.get(queueId) ?? null;
    },
    async listQueuedMutations(userId) {
      return [...queue.values()].filter((r) => r.userId === userId);
    },
    async deleteQueuedMutation(queueId) {
      queue.delete(queueId);
    },
    async clearUserData(userId) {
      for (const [k, v] of snapshots.entries()) {
        if (v.userId === userId) snapshots.delete(k);
      }
      for (const [k, v] of queue.entries()) {
        if (v.userId === userId) queue.delete(k);
      }
    },
  };
}

let cachedDefaultStorage: OfflineStorageAdapter | null = null;

export function getDefaultOfflineStorage(): OfflineStorageAdapter {
  if (typeof indexedDB !== "undefined") {
    if (!cachedDefaultStorage) cachedDefaultStorage = createIndexedDbStorage();
    return cachedDefaultStorage;
  }
  return createMemoryOfflineStorage();
}
