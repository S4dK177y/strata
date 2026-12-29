"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import { useRouter } from "next/navigation";
import { CloudUpload, RefreshCw, WifiOff } from "lucide-react";
import { toast } from "sonner";
import type {
  Account,
  Category,
  Debt,
  Goal,
  SyncMutation,
  SyncPushResponse,
} from "@strata/api-contract";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";
import {
  OFFLINE_QUEUE_CHANGED_EVENT,
  clearUserOfflineData,
  enqueueOfflineMutations,
  flushOfflineQueue,
  listPendingMutations,
  saveOfflineSnapshot,
} from "@/lib/offline/offline-sync-queue";
import { cn } from "@/lib/utils";

interface OfflineSyncContextValue {
  userId: string;
  isOnline: boolean;
  pendingCount: number;
  isSyncing: boolean;
  enqueueMutations: (mutations: SyncMutation[]) => Promise<number>;
  syncNow: (opts?: { silentIfEmpty?: boolean }) => Promise<void>;
  clearOfflineData: () => Promise<void>;
}

const DEFAULT_VALUE: OfflineSyncContextValue = {
  userId: "",
  isOnline: true,
  pendingCount: 0,
  isSyncing: false,
  enqueueMutations: async () => 0,
  syncNow: async () => {},
  clearOfflineData: async () => {},
};

function subscribeOnlineStatus(callback: () => void): () => void {
  if (typeof window === "undefined") return () => {};
  window.addEventListener("online", callback);
  window.addEventListener("offline", callback);
  return () => {
    window.removeEventListener("online", callback);
    window.removeEventListener("offline", callback);
  };
}

function getClientOnlineSnapshot(): boolean {
  return typeof navigator === "undefined" ? true : navigator.onLine;
}

function getServerOnlineSnapshot(): boolean {
  return true;
}

const OfflineSyncContext = createContext<OfflineSyncContextValue>(DEFAULT_VALUE);

export function useOfflineSync(): OfflineSyncContextValue {
  return useContext(OfflineSyncContext);
}

interface OfflineSyncProviderProps {
  userId: string;
  initialAccounts?: Account[];
  initialCategories?: Category[];
  initialGoals?: Goal[];
  initialDebts?: Debt[];
  children: ReactNode;
}

export function OfflineSyncProvider({
  userId,
  initialAccounts,
  initialCategories,
  initialGoals,
  initialDebts,
  children,
}: OfflineSyncProviderProps) {
  const { t } = useI18n();
  const router = useRouter();
  const isOnline = useSyncExternalStore(
    subscribeOnlineStatus,
    getClientOnlineSnapshot,
    getServerOnlineSnapshot
  );
  const [pendingCount, setPendingCount] = useState<number>(0);
  const [isSyncing, setIsSyncing] = useState<boolean>(false);
  const syncingRef = useRef(false);

  const refreshPendingCount = useCallback(async () => {
    if (!userId) return;
    try {
      const items = await listPendingMutations(userId);
      setPendingCount(items.length);
    } catch {
      // IndexedDB may be unavailable in restricted private browsing modes
    }
  }, [userId]);

  const syncNow = useCallback(
    async (opts?: { silentIfEmpty?: boolean }) => {
      if (!userId || syncingRef.current) return;
      if (typeof navigator !== "undefined" && !navigator.onLine) {
        if (!opts?.silentIfEmpty) toast.info(t.offline.syncFailedToast);
        return;
      }
      syncingRef.current = true;
      setIsSyncing(true);
      try {
        const result = await flushOfflineQueue(userId, async (mutations) => {
          const res = await apiFetch("/api/v1/sync/push", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ mutations }),
          });
          if (!res.ok) {
            if (res.status >= 500) {
              throw new Error(`Server error (${res.status})`);
            }
            const errBody = (await res.json().catch(() => null)) as { message?: string } | null;
            throw new Error(errBody?.message ?? `Sync push failed (${res.status})`);
          }
          return (await res.json()) as SyncPushResponse;
        });

        setPendingCount(result.remainingCount);
        if (result.hadNetworkError) {
          if (!opts?.silentIfEmpty) toast.info(t.offline.syncFailedToast);
          return;
        }
        const totalSynced = result.appliedCount + result.conflictCount;
        if (totalSynced > 0) {
          toast.success(
            t.offline.syncedToast.replace("{count}", String(result.appliedCount))
          );
          router.refresh();
        }
      } finally {
        syncingRef.current = false;
        setIsSyncing(false);
      }
    },
    [userId, router, t.offline.syncFailedToast, t.offline.syncedToast]
  );

  // Register lightweight shell-only service worker (never caches /api/* or /auth/*)
  useEffect(() => {
    if (typeof window === "undefined" || !("serviceWorker" in navigator)) return;
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => {
      // Ignore registration failure in restricted environments
    });
  }, []);

  // Refresh queue count and auto-flush on mount/reconnect
  useEffect(() => {
    if (typeof window === "undefined") return;
    let cancelled = false;
    const init = async () => {
      if (!userId) return;
      try {
        const items = await listPendingMutations(userId);
        if (!cancelled) setPendingCount(items.length);
      } catch {
        // IndexedDB may be unavailable in restricted private browsing modes
      }
      if (!cancelled && navigator.onLine) {
        await syncNow({ silentIfEmpty: true });
      }
    };
    const timer = window.setTimeout(() => {
      void init();
    }, 0);

    const handleOnline = () => {
      void syncNow({ silentIfEmpty: true });
    };
    const handleQueueChanged = () => {
      void refreshPendingCount();
    };

    window.addEventListener("online", handleOnline);
    window.addEventListener(OFFLINE_QUEUE_CHANGED_EVENT, handleQueueChanged);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
      window.removeEventListener("online", handleOnline);
      window.removeEventListener(OFFLINE_QUEUE_CHANGED_EVENT, handleQueueChanged);
    };
  }, [userId, refreshPendingCount, syncNow]);

  // Keep latest reference snapshots cached in IndexedDB per user
  useEffect(() => {
    if (!userId) return;
    const tasks: Array<Promise<void>> = [];
    if (initialAccounts) tasks.push(saveOfflineSnapshot(userId, "accounts", initialAccounts));
    if (initialCategories) tasks.push(saveOfflineSnapshot(userId, "categories", initialCategories));
    if (initialGoals) tasks.push(saveOfflineSnapshot(userId, "goals", initialGoals));
    if (initialDebts) tasks.push(saveOfflineSnapshot(userId, "debts", initialDebts));
    void Promise.allSettled(tasks);
  }, [userId, initialAccounts, initialCategories, initialGoals, initialDebts]);

  const enqueueMutations = useCallback(
    async (mutations: SyncMutation[]) => {
      const count = await enqueueOfflineMutations(userId, mutations);
      setPendingCount(count);
      return count;
    },
    [userId]
  );

  const clearOfflineData = useCallback(async () => {
    await clearUserOfflineData(userId);
    setPendingCount(0);
  }, [userId]);

  const value = useMemo<OfflineSyncContextValue>(
    () => ({
      userId,
      isOnline,
      pendingCount,
      isSyncing,
      enqueueMutations,
      syncNow,
      clearOfflineData,
    }),
    [userId, isOnline, pendingCount, isSyncing, enqueueMutations, syncNow, clearOfflineData]
  );

  return <OfflineSyncContext.Provider value={value}>{children}</OfflineSyncContext.Provider>;
}

export function OfflineQueuePill() {
  const { isOnline, pendingCount, isSyncing, syncNow } = useOfflineSync();
  const { t } = useI18n();

  if (isOnline && pendingCount === 0 && !isSyncing) {
    return null;
  }

  const label = isSyncing
    ? t.offline.syncing
    : !isOnline && pendingCount === 0
      ? t.offline.offlineBadge
      : t.offline.queuedBadge.replace("{count}", String(pendingCount));

  return (
    <button
      type="button"
      data-testid="offline-queue-pill"
      disabled={!isOnline || isSyncing || pendingCount === 0}
      onClick={() => void syncNow()}
      title={
        pendingCount > 0
          ? t.offline.syncNowTitle.replace("{count}", String(pendingCount))
          : t.offline.offlineBadge
      }
      className={cn(
        "inline-flex h-9 shrink-0 items-center gap-1.5 rounded-full border px-2.5 text-[11px] font-semibold transition",
        !isOnline
          ? "border-[var(--strata-radar-warn)]/50 bg-[var(--strata-radar-warn)]/15 text-[var(--strata-text-primary)]"
          : "cursor-pointer border-[var(--strata-accent-brand)]/50 bg-[var(--strata-bg-elevated)] text-[var(--strata-accent-brand)] hover:border-[var(--strata-accent-brand)]"
      )}
    >
      {isSyncing ? (
        <RefreshCw className="h-3.5 w-3.5 shrink-0 animate-spin" strokeWidth={2} aria-hidden="true" />
      ) : !isOnline ? (
        <WifiOff className="h-3.5 w-3.5 shrink-0 text-[var(--strata-radar-warn)]" strokeWidth={2} aria-hidden="true" />
      ) : (
        <CloudUpload className="h-3.5 w-3.5 shrink-0" strokeWidth={2} aria-hidden="true" />
      )}
      <span className="max-w-28 truncate">{label}</span>
    </button>
  );
}
