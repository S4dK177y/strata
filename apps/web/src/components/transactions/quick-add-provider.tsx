"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { useRouter } from "next/navigation";
import { toast } from "sonner";
import type { Account, Category, Debt, Goal, Transaction } from "@strata/api-contract";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";
import { useSyncedState } from "@/lib/use-synced-state";
import { QuickAddDialog, type QuickAddPreset } from "./quick-add-dialog";

interface QuickAddContextValue {
  isOpen: boolean;
  accounts: Account[];
  categories: Category[];
  goals: Goal[];
  debts: Debt[];
  openQuickAdd: (preset?: QuickAddPreset) => void;
  closeQuickAdd: () => void;
  notifyMutated: () => void;
  registerOnMutated: (listener: () => void) => () => void;
  refreshReferenceData: () => Promise<void>;
  setReferenceData: (data: {
    accounts?: Account[];
    categories?: Category[];
    goals?: Goal[];
    debts?: Debt[];
  }) => void;
}

const QuickAddContext = createContext<QuickAddContextValue | null>(null);

export function useQuickAdd() {
  const ctx = useContext(QuickAddContext);
  if (!ctx) {
    throw new Error("useQuickAdd must be used inside QuickAddProvider");
  }
  return ctx;
}

interface QuickAddProviderProps {
  baseCurrency: string;
  initialAccounts?: Account[];
  initialCategories?: Category[];
  initialGoals?: Goal[];
  initialDebts?: Debt[];
  children: ReactNode;
}

export function QuickAddProvider({
  baseCurrency,
  initialAccounts,
  initialCategories,
  initialGoals = [],
  initialDebts = [],
  children,
}: QuickAddProviderProps) {
  const router = useRouter();
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const [openSeq, setOpenSeq] = useState(0);
  const [preset, setPreset] = useState<QuickAddPreset | null>(null);
  const [accounts, setAccounts] = useSyncedState<Account[]>(initialAccounts ?? []);
  const [categories, setCategories] = useSyncedState<Category[]>(initialCategories ?? []);
  const [goals, setGoals] = useSyncedState<Goal[]>(initialGoals);
  const [debts, setDebts] = useSyncedState<Debt[]>(initialDebts);
  const [hasLoadedRemote, setHasLoadedRemote] = useState(false);
  const listenersRef = useRef(new Set<() => void>());
  const autoAccrualCheckedRef = useRef(false);

  const isHydrated =
    hasLoadedRemote ||
    initialAccounts !== undefined ||
    initialCategories !== undefined;

  const fetchReferenceData = useCallback(async () => {
    try {
      const [accRes, catRes, goalsRes, debtsRes] = await Promise.all([
        apiFetch("/api/v1/accounts"),
        apiFetch("/api/v1/categories"),
        apiFetch("/api/v1/goals"),
        apiFetch("/api/v1/debts"),
      ]);
      if (accRes.ok) {
        const accJson = (await accRes.json()) as { accounts: Account[] };
        setAccounts(accJson.accounts);
      }
      if (catRes.ok) {
        const catJson = (await catRes.json()) as { categories: Category[] };
        setCategories(catJson.categories);
      }
      if (goalsRes.ok) {
        const goalsJson = (await goalsRes.json()) as { goals: Goal[] };
        setGoals(goalsJson.goals);
      }
      if (debtsRes.ok) {
        const debtsJson = (await debtsRes.json()) as { debts: Debt[] };
        setDebts(debtsJson.debts);
      }
      setHasLoadedRemote(true);
    } catch {
      // Non-fatal; user still sees current reference state
    }
  }, [setAccounts, setCategories, setGoals, setDebts]);

  const openQuickAdd = useCallback(
    (nextPreset?: QuickAddPreset) => {
      setPreset(nextPreset ?? null);
      setOpenSeq((n) => n + 1);
      setOpen(true);
      if (!isHydrated) {
        void fetchReferenceData();
      }
    },
    [fetchReferenceData, isHydrated]
  );

  const closeQuickAdd = useCallback(() => {
    setOpen(false);
  }, []);

  const registerOnMutated = useCallback((listener: () => void) => {
    listenersRef.current.add(listener);
    return () => {
      listenersRef.current.delete(listener);
    };
  }, []);

  const setReferenceData = useCallback(
    (data: {
      accounts?: Account[];
      categories?: Category[];
      goals?: Goal[];
      debts?: Debt[];
    }) => {
      if (data.accounts !== undefined) setAccounts(data.accounts);
      if (data.categories !== undefined) setCategories(data.categories);
      if (data.goals !== undefined) setGoals(data.goals);
      if (data.debts !== undefined) setDebts(data.debts);
    },
    [setAccounts, setCategories, setGoals, setDebts]
  );

  const notifyMutated = useCallback(() => {
    void fetchReferenceData();
    for (const listener of listenersRef.current) {
      listener();
    }
    router.refresh();
  }, [fetchReferenceData, router]);

  // Silent idempotent auto-accrual check once per calendar day per browser session
  useEffect(() => {
    if (autoAccrualCheckedRef.current) return;
    autoAccrualCheckedRef.current = true;
    const now = new Date();
    const todayKey = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(
      now.getDate()
    ).padStart(2, "0")}`;
    const storageKey = `strata:auto-accrual:${todayKey}`;
    try {
      if (window.sessionStorage.getItem(storageKey) === "1") return;
      window.sessionStorage.setItem(storageKey, "1");
    } catch {
      // proceed even if sessionStorage is unavailable
    }

    void apiFetch("/api/v1/savings-rules/accrue", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ as_of_date: todayKey }),
    })
      .then(async (res) => {
        if (!res.ok) return;
        const json = (await res.json()) as { created?: Transaction[] };
        const count = json.created?.length ?? 0;
        if (count > 0) {
          toast.success(
            t.plans.savings.autoAccrualPostedToast.replace("{count}", String(count))
          );
          notifyMutated();
        }
      })
      .catch(() => {
        // Non-fatal background check
      });
  }, [notifyMutated, t.plans.savings.autoAccrualPostedToast]);

  // Global keyboard shortcut: 'N' opens Quick Add when not typing or inside a modal
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
      if (e.key !== "n" && e.key !== "N" && e.code !== "KeyN") return;

      const activeEl = document.activeElement;
      if (
        activeEl instanceof HTMLInputElement ||
        activeEl instanceof HTMLTextAreaElement ||
        activeEl instanceof HTMLSelectElement ||
        (activeEl instanceof HTMLElement && activeEl.isContentEditable)
      ) {
        return;
      }

      if (document.querySelector("dialog[open]")) {
        return;
      }

      e.preventDefault();
      openQuickAdd();
    };

    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [openQuickAdd]);

  const value = useMemo<QuickAddContextValue>(
    () => ({
      isOpen: open,
      accounts,
      categories,
      goals,
      debts,
      openQuickAdd,
      closeQuickAdd,
      notifyMutated,
      registerOnMutated,
      refreshReferenceData: fetchReferenceData,
      setReferenceData,
    }),
    [
      open,
      accounts,
      categories,
      goals,
      debts,
      openQuickAdd,
      closeQuickAdd,
      notifyMutated,
      registerOnMutated,
      fetchReferenceData,
      setReferenceData,
    ]
  );

  return (
    <QuickAddContext.Provider value={value}>
      {children}
      <QuickAddDialog
        open={open}
        openSeq={openSeq}
        onOpenChange={setOpen}
        baseCurrency={baseCurrency}
        accounts={accounts}
        categories={categories}
        goals={goals}
        debts={debts}
        preset={preset}
        onSuccess={notifyMutated}
      />
    </QuickAddContext.Provider>
  );
}
