"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import {
  ArrowRight,
  Check,
  CheckSquare,
  ChevronLeft,
  ChevronRight,
  Clock,
  Plus,
  RotateCcw,
  Search,
  SlidersHorizontal,
  Square,
} from "lucide-react";
import { toast } from "sonner";
import {
  computePeriodSummary,
  convertMinorAmount,
  convertTransactionsToBase,
  type ExchangeRatesConfig,
} from "@strata/finance-core";
import type {
  Account,
  Category,
  Transaction,
  TransactionStatus,
  TransactionType,
} from "@strata/api-contract";
import { OperationsBulkBar } from "@/components/operations/operations-bulk-bar";
import { useQuickAdd } from "@/components/transactions/quick-add-provider";
import { AmountText } from "@/components/ui/amount-text";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  ALL_TRANSACTION_TYPES,
  getCategoryIcon,
  TRANSACTION_TYPE_META,
} from "@/lib/category-icons";
import { apiFetch } from "@/lib/client-fetch";
import { toCoreAccount, toCoreTransaction } from "@/lib/finance-mappers";
import { useI18n } from "@/lib/i18n/client";
import { cn } from "@/lib/utils";

interface OperationsClientProps {
  baseCurrency: string;
  exchangeRates?: ExchangeRatesConfig | null;
  accounts: Account[];
  categories: Category[];
  initialTransactions: Transaction[];
  initialTotal: number;
  initialHasMore: boolean;
  initialPeriodYear: number;
  initialPeriodMonth: number;
  initialAccountFilter?: string;
  initialCategoryFilter?: string;
  initialTypeFilter?: TransactionType | "";
  initialStatusFilter?: TransactionStatus | "";
}

const PAGE_LIMIT = 50;

function getMonthBoundsIso(year: number, month: number): { from: string; to: string } {
  const from = new Date(year, month - 1, 1, 0, 0, 0, 0).toISOString();
  const to = new Date(year, month, 0, 23, 59, 59, 999).toISOString();
  return { from, to };
}

function getLocalDateKey(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso.slice(0, 10);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function OperationsClient({
  baseCurrency,
  exchangeRates = null,
  accounts,
  categories,
  initialTransactions,
  initialTotal,
  initialHasMore,
  initialPeriodYear,
  initialPeriodMonth,
  initialAccountFilter = "",
  initialCategoryFilter = "",
  initialTypeFilter = "",
  initialStatusFilter = "",
}: OperationsClientProps) {
  const { locale, t } = useI18n();
  const { openQuickAdd, notifyMutated, registerOnMutated } = useQuickAdd();

  const [transactions, setTransactions] = useState<Transaction[]>(initialTransactions);
  const [total, setTotal] = useState(initialTotal);
  const [hasMore, setHasMore] = useState(initialHasMore);
  const [loading, setLoading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [confirmingId, setConfirmingId] = useState<string | null>(null);
  const [selectionMode, setSelectionMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [bulkBusy, setBulkBusy] = useState(false);

  // Filters
  const [allTime, setAllTime] = useState(false);
  const [periodYear, setPeriodYear] = useState(initialPeriodYear);
  const [periodMonth, setPeriodMonth] = useState(initialPeriodMonth);
  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState<TransactionType | "">(initialTypeFilter);
  const [accountFilter, setAccountFilter] = useState(initialAccountFilter);
  const [categoryFilter, setCategoryFilter] = useState(initialCategoryFilter);
  const [statusFilter, setStatusFilter] = useState<TransactionStatus | "">(initialStatusFilter);
  const [filtersOpen, setFiltersOpen] = useState(
    Boolean(
      initialAccountFilter || initialCategoryFilter || initialTypeFilter || initialStatusFilter
    )
  );

  const isFirstMountRef = useRef(true);

  const accountMap = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts]);
  const categoryMap = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories]);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
    }, 260);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const fetchTransactions = useCallback(
    async (opts: { offset?: number; append?: boolean } = {}) => {
      const offset = opts.offset ?? 0;
      const append = opts.append ?? false;
      if (append) setLoadingMore(true);
      else setLoading(true);

      try {
        const params = new URLSearchParams();
        params.set("limit", String(PAGE_LIMIT));
        params.set("offset", String(offset));

        if (!allTime) {
          const { from, to } = getMonthBoundsIso(periodYear, periodMonth);
          params.set("from", from);
          params.set("to", to);
        }
        if (typeFilter) params.set("type", typeFilter);
        if (accountFilter) params.set("account_id", accountFilter);
        if (categoryFilter) params.set("category_id", categoryFilter);
        if (statusFilter) params.set("status", statusFilter);
        if (debouncedSearch) params.set("search", debouncedSearch);

        const res = await apiFetch(`/api/v1/transactions?${params.toString()}`);
        if (!res.ok) {
          toast.error(t.errors.generic);
          return;
        }

        const json = (await res.json()) as {
          transactions: Transaction[];
          total: number;
          has_more: boolean;
        };

        setTransactions((prev) => (append ? [...prev, ...json.transactions] : json.transactions));
        setTotal(json.total);
        setHasMore(json.has_more);
      } catch {
        toast.error(t.errors.generic);
      } finally {
        setLoading(false);
        setLoadingMore(false);
      }
    },
    [
      allTime,
      periodYear,
      periodMonth,
      typeFilter,
      accountFilter,
      categoryFilter,
      statusFilter,
      debouncedSearch,
      t.errors.generic,
    ]
  );

  useEffect(() => {
    if (isFirstMountRef.current) {
      isFirstMountRef.current = false;
      return;
    }
    void fetchTransactions({ offset: 0, append: false });
  }, [fetchTransactions]);

  useEffect(() => {
    return registerOnMutated(() => {
      void fetchTransactions({ offset: 0, append: false });
    });
  }, [registerOnMutated, fetchTransactions]);

  const convertedTxState = useMemo(
    () =>
      convertTransactionsToBase(
        transactions.map(toCoreTransaction),
        accounts.map(toCoreAccount),
        baseCurrency,
        exchangeRates
      ),
    [transactions, accounts, baseCurrency, exchangeRates]
  );

  const periodSummary = useMemo(() => {
    const coreTxs = convertedTxState.convertedTransactions;
    if (allTime) {
      let activeIncomeMinor = 0;
      let passiveIncomeMinor = 0;
      let grossExpenseMinor = 0;
      let compensationMinor = 0;
      for (const tx of coreTxs) {
        if (tx.deletedAt || tx.status !== "confirmed") continue;
        if (tx.type === "income") activeIncomeMinor += tx.amountMinor;
        else if (tx.type === "passive_income") passiveIncomeMinor += tx.amountMinor;
        else if (tx.type === "expense") grossExpenseMinor += tx.amountMinor;
        else if (tx.type === "compensation") compensationMinor += tx.amountMinor;
      }
      const totalIncomeMinor = activeIncomeMinor + passiveIncomeMinor;
      const netExpenseMinor = Math.max(0, grossExpenseMinor - compensationMinor);
      const netBalanceMinor = totalIncomeMinor - netExpenseMinor;
      return { totalIncomeMinor, netExpenseMinor, netBalanceMinor, compensationMinor };
    }
    return computePeriodSummary(coreTxs, periodYear, periodMonth);
  }, [convertedTxState.convertedTransactions, allTime, periodYear, periodMonth]);

  const cashflowRatio = useMemo(() => {
    const totalFlow = periodSummary.totalIncomeMinor + periodSummary.netExpenseMinor;
    if (totalFlow <= 0) return { hasData: false, incomePct: 0, expensePct: 0 };
    const incomePct = Math.round((periodSummary.totalIncomeMinor / totalFlow) * 100);
    return {
      hasData: true,
      incomePct,
      expensePct: Math.max(0, 100 - incomePct),
    };
  }, [periodSummary]);

  const draftsCount = useMemo(
    () => transactions.filter((tx) => tx.status === "draft").length,
    [transactions]
  );

  const groupedByDay = useMemo(() => {
    const groups: Array<{
      dateKey: string;
      label: string;
      dayNetMinor: number;
      items: Transaction[];
    }> = [];
    const byKey = new Map<string, (typeof groups)[number]>();

    const todayKey = getLocalDateKey(new Date().toISOString());
    const yest = new Date();
    yest.setDate(yest.getDate() - 1);
    const yesterdayKey = getLocalDateKey(yest.toISOString());

    const formatter = new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
      weekday: "short",
      day: "numeric",
      month: "long",
    });

    for (const tx of transactions) {
      const dateKey = getLocalDateKey(tx.occurred_at);
      let group = byKey.get(dateKey);
      if (!group) {
        let label = formatter.format(new Date(`${dateKey}T12:00:00`));
        if (dateKey === todayKey) label = t.transactions.today;
        else if (dateKey === yesterdayKey) label = t.transactions.yesterday;

        group = { dateKey, label, dayNetMinor: 0, items: [] };
        byKey.set(dateKey, group);
        groups.push(group);
      }

      group.items.push(tx);
      if (tx.status === "confirmed") {
        const srcCurrency =
          (tx.account_from_id ? accountMap.get(tx.account_from_id)?.currency : undefined) ??
          baseCurrency;
        const convAmt = convertMinorAmount(
          tx.amount_minor,
          srcCurrency,
          baseCurrency,
          exchangeRates
        ).amountMinor;
        if (tx.type === "income" || tx.type === "passive_income" || tx.type === "compensation") {
          group.dayNetMinor += convAmt;
        } else if (tx.type === "expense") {
          group.dayNetMinor -= convAmt;
        }
      }
    }

    return groups;
  }, [transactions, accountMap, baseCurrency, exchangeRates, locale, t.transactions.today, t.transactions.yesterday]);

  const periodLabel = useMemo(() => {
    if (allTime) return t.transactions.filters.allTime;
    const formatted = new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
      month: "long",
      year: "numeric",
    })
      .format(new Date(periodYear, periodMonth - 1, 1))
      .replace(/\s*г\.$/i, "");
    return formatted.charAt(0).toUpperCase() + formatted.slice(1);
  }, [allTime, locale, periodYear, periodMonth, t.transactions.filters.allTime]);

  function shiftMonth(delta: number) {
    setAllTime(false);
    const next = new Date(periodYear, periodMonth - 1 + delta, 1);
    setPeriodYear(next.getFullYear());
    setPeriodMonth(next.getMonth() + 1);
  }

  function resetFilters() {
    setSearchInput("");
    setDebouncedSearch("");
    setTypeFilter("");
    setAccountFilter("");
    setCategoryFilter("");
    setStatusFilter("");
    setAllTime(false);
    setPeriodYear(initialPeriodYear);
    setPeriodMonth(initialPeriodMonth);
  }

  async function handleConfirmDraft(tx: Transaction) {
    if (!tx.account_from_id || (tx.type === "transfer" && !tx.account_to_id)) {
      openQuickAdd({ transaction: tx });
      return;
    }

    setConfirmingId(tx.id);
    try {
      const res = await apiFetch(`/api/v1/transactions/${tx.id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ status: "confirmed" }),
      });

      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }

      toast.success(t.transactions.confirmedToast);
      notifyMutated();
      void fetchTransactions({ offset: 0, append: false });
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setConfirmingId(null);
    }
  }

  const activeAdvancedCount = [typeFilter, accountFilter, categoryFilter, statusFilter].filter(
    Boolean
  ).length;
  const hasActiveFilters = Boolean(
    debouncedSearch || activeAdvancedCount > 0 || allTime
  );

  const quickChips: Array<{
    key: "all" | "expense" | "income" | "transfer" | "draft";
    label: string;
    active: boolean;
    onClick: () => void;
  }> = [
    {
      key: "all",
      label: t.transactions.filters.quickAll,
      active: typeFilter === "" && statusFilter === "",
      onClick: () => {
        setTypeFilter("");
        setStatusFilter("");
      },
    },
    {
      key: "expense",
      label: t.transactions.filters.quickExpenses,
      active: typeFilter === "expense" && statusFilter !== "draft",
      onClick: () => {
        setStatusFilter("");
        setTypeFilter((prev) => (prev === "expense" ? "" : "expense"));
      },
    },
    {
      key: "income",
      label: t.transactions.filters.quickIncome,
      active: typeFilter === "income" && statusFilter !== "draft",
      onClick: () => {
        setStatusFilter("");
        setTypeFilter((prev) => (prev === "income" ? "" : "income"));
      },
    },
    {
      key: "transfer",
      label: t.transactions.filters.quickTransfers,
      active: typeFilter === "transfer" && statusFilter !== "draft",
      onClick: () => {
        setStatusFilter("");
        setTypeFilter((prev) => (prev === "transfer" ? "" : "transfer"));
      },
    },
    {
      key: "draft",
      label: t.transactions.filters.quickDrafts,
      active: statusFilter === "draft",
      onClick: () => {
        setTypeFilter("");
        setStatusFilter((prev) => (prev === "draft" ? "" : "draft"));
      },
    },
  ];

  const hasDraftSelected = useMemo(
    () => transactions.some((tx) => selectedIds.has(tx.id) && tx.status === "draft"),
    [transactions, selectedIds]
  );

  function toggleSelectTx(id: string) {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  function clearSelection() {
    setSelectionMode(false);
    setSelectedIds(new Set());
  }

  function toggleSelectAll() {
    if (selectedIds.size === transactions.length && transactions.length > 0) {
      setSelectedIds(new Set());
    } else {
      setSelectedIds(new Set(transactions.map((tx) => tx.id)));
    }
  }

  async function runBulkUpdate(patch: {
    category_id?: string | null;
    account_from_id?: string;
    status?: TransactionStatus;
  }) {
    const ids = Array.from(selectedIds);
    if (ids.length === 0) return;
    setBulkBusy(true);
    try {
      const res = await apiFetch("/api/v1/transactions/bulk", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action: "update", ids, ...patch }),
      });
      if (!res.ok) {
        const err = (await res.json().catch(() => null)) as { message?: string } | null;
        toast.error(err?.message ?? t.errors.generic);
        return;
      }
      const data = (await res.json()) as { updated_count: number; skipped_ids: string[] };
      const msg = t.transactions.bulk.updatedToast.replace(
        "{count}",
        String(data.updated_count)
      );
      toast.success(
        data.skipped_ids.length > 0
          ? `${msg} ${t.transactions.bulk.skippedHint.replace("{count}", String(data.skipped_ids.length))}`
          : msg
      );
      clearSelection();
      notifyMutated();
      await fetchTransactions();
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setBulkBusy(false);
    }
  }

  async function runBulkDelete() {
    const ids = Array.from(selectedIds);
    if (ids.length === 0) return;
    setBulkBusy(true);
    try {
      const res = await apiFetch("/api/v1/transactions/bulk", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action: "delete", ids }),
      });
      if (!res.ok) {
        const err = (await res.json().catch(() => null)) as { message?: string } | null;
        toast.error(err?.message ?? t.errors.generic);
        return;
      }
      const data = (await res.json()) as { deleted_count: number; affected_ids: string[] };
      const deletedIds = data.affected_ids;
      clearSelection();
      notifyMutated();
      await fetchTransactions();

      toast.success(
        t.transactions.bulk.deletedToast.replace("{count}", String(data.deleted_count)),
        {
          action:
            deletedIds.length > 0
              ? {
                  label: t.transactions.bulk.undo,
                  onClick: () => {
                    void (async () => {
                      const undoRes = await apiFetch("/api/v1/transactions/bulk", {
                        method: "POST",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify({ action: "restore", ids: deletedIds }),
                      });
                      if (!undoRes.ok) {
                        toast.error(t.errors.generic);
                        return;
                      }
                      const undoData = (await undoRes.json()) as { restored_count: number };
                      toast.success(
                        t.transactions.bulk.restoredToast.replace(
                          "{count}",
                          String(undoData.restored_count)
                        )
                      );
                      notifyMutated();
                      await fetchTransactions();
                    })();
                  },
                }
              : undefined,
        }
      );
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setBulkBusy(false);
    }
  }

  return (
    <div className={cn("space-y-5 sm:space-y-6", selectedIds.size > 0 && "pb-24")}>
      {/* Compact Header with Optional Drafts Pill & Select Mode Toggle */}
      <div className="flex flex-wrap items-start justify-between gap-2 sm:items-center">
        <div className="min-w-0">
          <h1 className="text-2xl font-bold tracking-tight text-[var(--strata-text-primary)]">
            {t.transactions.title}
          </h1>
          <p className="text-sm text-[var(--strata-text-muted)]">
            {t.transactions.filters.showingCount
              .replace("{shown}", String(transactions.length))
              .replace("{total}", String(total))}
          </p>
        </div>

        <div className="flex shrink-0 items-center gap-2">
          {draftsCount > 0 ? (
            <button
              type="button"
              onClick={() => setStatusFilter((prev) => (prev === "draft" ? "" : "draft"))}
              aria-pressed={statusFilter === "draft"}
              className={cn(
                "inline-flex shrink-0 cursor-pointer items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-semibold transition",
                statusFilter === "draft"
                  ? "border-[var(--strata-radar-warn)] bg-[var(--strata-bg-elevated)] text-[var(--strata-radar-warn)]"
                  : "border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] text-[var(--strata-radar-warn)] hover:border-[var(--strata-border-strong)]"
              )}
            >
              <Clock className="h-3.5 w-3.5 shrink-0" strokeWidth={1.75} aria-hidden="true" />
              <span>
                {t.transactions.filters.draftsBadge.replace("{count}", String(draftsCount))}
              </span>
            </button>
          ) : null}

          {transactions.length > 0 ? (
            selectionMode ? (
              <>
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  onClick={toggleSelectAll}
                  className="h-8 px-2.5 text-xs"
                >
                  {selectedIds.size === transactions.length
                    ? t.transactions.bulk.deselectAll
                    : t.transactions.bulk.selectAll}
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={clearSelection}
                  className="h-8 px-2.5 text-xs"
                >
                  {t.transactions.bulk.cancel}
                </Button>
              </>
            ) : (
              <Button
                type="button"
                variant="secondary"
                size="sm"
                onClick={() => setSelectionMode(true)}
                className="h-8 px-2.5 text-xs"
              >
                <CheckSquare className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                <span>{t.transactions.bulk.selectMode}</span>
              </Button>
            )
          ) : null}
        </div>
      </div>

      {/* Unified Period & Zero-Truncation Cashflow Summary Card */}
      <Card className="space-y-3.5 p-4 sm:p-5">
        <div className="flex items-center justify-between gap-1.5 sm:gap-2">
          <div className="flex min-w-0 items-center gap-1 sm:gap-2">
            <Button
              type="button"
              variant="secondary"
              size="icon"
              aria-label={t.transactions.filters.prevMonth}
              onClick={() => shiftMonth(-1)}
              className="h-8 w-8 shrink-0 rounded-full sm:h-9 sm:w-9"
            >
              <ChevronLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Button>

            <span className="whitespace-nowrap px-1 text-center text-xs font-bold text-[var(--strata-text-primary)] sm:min-w-32 sm:text-sm">
              {periodLabel}
            </span>

            <Button
              type="button"
              variant="secondary"
              size="icon"
              aria-label={t.transactions.filters.nextMonth}
              onClick={() => shiftMonth(1)}
              className="h-8 w-8 shrink-0 rounded-full sm:h-9 sm:w-9"
            >
              <ChevronRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Button>
          </div>

          <button
            type="button"
            onClick={() => setAllTime((v) => !v)}
            aria-pressed={allTime}
            className={cn(
              "min-h-8 shrink-0 cursor-pointer rounded-full border px-2.5 text-xs font-semibold transition sm:min-h-9 sm:px-3.5",
              allTime
                ? "border-[var(--strata-accent-brand)] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                : "border-[var(--strata-border-subtle)] text-[var(--strata-text-secondary)] hover:border-[var(--strata-border-strong)]"
            )}
          >
            {t.transactions.filters.allTime}
          </button>
        </div>

        {convertedTxState.missingCurrencies.length > 0 ? (
          <Link
            href="/settings#exchange-rates"
            className="inline-flex flex-wrap items-center gap-1.5 rounded-full border border-[var(--strata-status-warn)]/40 bg-[var(--strata-status-warn)]/10 px-2.5 py-1 text-[11px] font-semibold text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-status-warn)]/20"
          >
            <span>
              {t.currency.missingRatesBanner.replace(
                "{currencies}",
                convertedTxState.missingCurrencies.join(", ")
              )}
            </span>
            <span className="underline decoration-dotted">
              {t.currency.missingRatesAction}
            </span>
          </Link>
        ) : null}

        {/* Mobile (< sm): Full-width Period Saldo + 2 Spacious Income/Expense Tiles (Zero Truncation) */}
        <div className="space-y-2.5 sm:hidden">
          <div className="flex items-baseline justify-between gap-3 rounded-2xl bg-[var(--strata-bg-elevated)] px-3.5 py-2.5">
            <span className="text-xs font-medium text-[var(--strata-text-muted)]">
              {t.transactions.filters.periodSaldo}
            </span>
            <span className="whitespace-nowrap text-lg font-extrabold text-[var(--strata-text-primary)]">
              <AmountText
                minor={periodSummary.netBalanceMinor}
                currency={baseCurrency}
                showSign
              />
            </span>
          </div>

          <div className="grid grid-cols-2 gap-2.5">
            <div className="min-w-0 rounded-2xl bg-[var(--strata-bg-elevated)] px-3.5 py-2.5">
              <div className="text-[11px] font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.monthIncome}
              </div>
              <div className="mt-0.5 whitespace-nowrap text-[15px] font-bold text-[var(--strata-money-income)]">
                <AmountText
                  minor={periodSummary.totalIncomeMinor}
                  currency={baseCurrency}
                  showSign
                />
              </div>
            </div>

            <div className="min-w-0 rounded-2xl bg-[var(--strata-bg-elevated)] px-3.5 py-2.5">
              <div className="text-[11px] font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.monthExpense}
              </div>
              <div className="mt-0.5 whitespace-nowrap text-[15px] font-bold text-[var(--strata-money-expense)]">
                <AmountText
                  minor={periodSummary.netExpenseMinor > 0 ? -periodSummary.netExpenseMinor : 0}
                  currency={baseCurrency}
                />
              </div>
            </div>
          </div>
        </div>

        {/* Tablet & Desktop (sm+): Clean 3-Column KPI Tiles */}
        <div className="hidden sm:grid sm:grid-cols-3 sm:gap-3">
          <div className="min-w-0 rounded-2xl bg-[var(--strata-bg-elevated)] p-3.5">
            <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
              {t.dashboard.monthIncome}
            </div>
            <div className="mt-1 whitespace-nowrap text-lg font-bold text-[var(--strata-money-income)]">
              <AmountText
                minor={periodSummary.totalIncomeMinor}
                currency={baseCurrency}
                showSign
              />
            </div>
          </div>

          <div className="min-w-0 rounded-2xl bg-[var(--strata-bg-elevated)] p-3.5">
            <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
              {t.dashboard.monthExpense}
            </div>
            <div className="mt-1 whitespace-nowrap text-lg font-bold text-[var(--strata-money-expense)]">
              <AmountText
                minor={periodSummary.netExpenseMinor > 0 ? -periodSummary.netExpenseMinor : 0}
                currency={baseCurrency}
              />
            </div>
          </div>

          <div className="min-w-0 rounded-2xl bg-[var(--strata-bg-elevated)] p-3.5">
            <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
              {t.dashboard.monthSaldo}
            </div>
            <div className="mt-1 whitespace-nowrap text-lg font-bold text-[var(--strata-text-primary)]">
              <AmountText
                minor={periodSummary.netBalanceMinor}
                currency={baseCurrency}
                showSign
              />
            </div>
          </div>
        </div>

        {/* Two-tone Cashflow Ratio Bar */}
        <div
          aria-hidden="true"
          className="flex h-1.5 w-full gap-0.5 overflow-hidden rounded-full bg-[var(--strata-bg-elevated)]"
        >
          {cashflowRatio.hasData ? (
            <>
              {cashflowRatio.incomePct > 0 ? (
                <div
                  className="h-full transition-all duration-500"
                  style={{
                    width: `${cashflowRatio.incomePct}%`,
                    backgroundColor: "var(--strata-money-income)",
                  }}
                />
              ) : null}
              {cashflowRatio.expensePct > 0 ? (
                <div
                  className="h-full transition-all duration-500"
                  style={{
                    width: `${cashflowRatio.expensePct}%`,
                    backgroundColor: "var(--strata-money-expense)",
                  }}
                />
              ) : null}
            </>
          ) : null}
        </div>
      </Card>

      {/* Compact Search Bar + Collapsible Filters Drawer + Quick Chips */}
      <Card className="space-y-2.5 p-3.5 sm:p-4">
        <div className="flex items-center gap-2">
          <div className="relative min-w-0 flex-1">
            <Search
              className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-[var(--strata-text-muted)]"
              strokeWidth={1.75}
              aria-hidden="true"
            />
            <Input
              type="search"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder={t.transactions.filters.searchPlaceholder}
              className="h-10 pl-10"
            />
          </div>

          <Button
            type="button"
            variant="secondary"
            onClick={() => setFiltersOpen((v) => !v)}
            aria-expanded={filtersOpen}
            className={cn(
              "h-10 shrink-0 gap-1.5 rounded-2xl border px-3 text-xs font-semibold",
              filtersOpen || activeAdvancedCount > 0
                ? "border-[var(--strata-accent-brand)] text-[var(--strata-accent-brand)]"
                : "border-[var(--strata-border-subtle)] text-[var(--strata-text-secondary)]"
            )}
          >
            <SlidersHorizontal className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            <span>{t.transactions.filters.filtersButton}</span>
            {activeAdvancedCount > 0 ? (
              <span className="flex h-4 min-w-4 items-center justify-center rounded-full bg-[var(--strata-accent-brand)] px-1 text-[10px] font-bold text-[var(--strata-text-onAccent)]">
                {activeAdvancedCount}
              </span>
            ) : null}
          </Button>
        </div>

        {/* Collapsible Select Filters */}
        <div
          className={cn(
            "grid transition-[grid-template-rows,opacity] duration-200 ease-out",
            filtersOpen
              ? "grid-rows-[1fr] opacity-100"
              : "pointer-events-none grid-rows-[0fr] opacity-0"
          )}
          aria-hidden={!filtersOpen}
        >
          <div className="overflow-hidden">
            <div className="grid grid-cols-1 gap-2.5 pt-1 sm:grid-cols-2 lg:grid-cols-4">
              <Select
                value={typeFilter || "__all__"}
                onValueChange={(val) =>
                  setTypeFilter(val === "__all__" ? "" : (val as TransactionType))
                }
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">{t.transactions.filters.allTypes}</SelectItem>
                  {ALL_TRANSACTION_TYPES.map((key) => (
                    <SelectItem key={key} value={key}>
                      {t.transactions.types[key]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>

              <Select
                value={accountFilter || "__all__"}
                onValueChange={(val) => setAccountFilter(val === "__all__" ? "" : val)}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">{t.transactions.filters.allAccounts}</SelectItem>
                  {accounts.map((acc) => (
                    <SelectItem key={acc.id} value={acc.id}>
                      {acc.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>

              <Select
                value={categoryFilter || "__all__"}
                onValueChange={(val) => setCategoryFilter(val === "__all__" ? "" : val)}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">{t.transactions.filters.allCategories}</SelectItem>
                  {categories.map((cat) => (
                    <SelectItem key={cat.id} value={cat.id}>
                      {cat.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>

              <Select
                value={statusFilter || "__all__"}
                onValueChange={(val) =>
                  setStatusFilter(val === "__all__" ? "" : (val as TransactionStatus))
                }
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">{t.transactions.filters.statusAll}</SelectItem>
                  <SelectItem value="confirmed">
                    {t.transactions.filters.statusConfirmed}
                  </SelectItem>
                  <SelectItem value="draft">{t.transactions.filters.statusDraft}</SelectItem>
                </SelectContent>
              </Select>
            </div>
          </div>
        </div>

        {/* Wrapping Quick Chips + Reset */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5">
            {quickChips.map((chip) => (
              <button
                key={chip.key}
                type="button"
                onClick={chip.onClick}
                aria-pressed={chip.active}
                className={cn(
                  "min-h-8 cursor-pointer rounded-full border px-3 text-xs font-medium transition",
                  chip.active
                    ? "border-[var(--strata-accent-brand)] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                    : "border-[var(--strata-border-subtle)] text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
                )}
              >
                {chip.label}
              </button>
            ))}
          </div>

          {hasActiveFilters ? (
            <button
              type="button"
              onClick={resetFilters}
              className="inline-flex cursor-pointer items-center gap-1 text-xs font-semibold text-[var(--strata-accent-brand)] hover:underline"
            >
              <RotateCcw className="h-3 w-3" strokeWidth={1.75} aria-hidden="true" />
              {t.transactions.filters.resetFilters}
            </button>
          ) : null}
        </div>
      </Card>

      {/* Date-grouped Ledger */}
      {loading ? (
        <Card className="p-8 text-center text-sm text-[var(--strata-text-muted)]">
          {t.common.loading}
        </Card>
      ) : groupedByDay.length === 0 ? (
        <Card className="space-y-3 py-10 text-center">
          <p className="text-base font-semibold text-[var(--strata-text-primary)]">
            {t.transactions.filters.emptyTitle}
          </p>
          <p className="text-sm text-[var(--strata-text-muted)]">
            {t.transactions.filters.emptyBody}
          </p>
          <div className="pt-2">
            <Button type="button" onClick={() => openQuickAdd()}>
              <Plus className="h-4 w-4" strokeWidth={2} aria-hidden="true" />
              {t.nav.addOperation}
            </Button>
          </div>
        </Card>
      ) : (
        <div className="space-y-3.5">
          {groupedByDay.map((group) => (
            <Card key={group.dateKey} className="space-y-3 p-4 sm:p-5">
              <div className="flex items-center justify-between gap-2 border-b border-[var(--strata-border-subtle)] pb-2.5">
                <span className="text-xs font-bold capitalize tracking-wide text-[var(--strata-text-secondary)]">
                  {group.label}
                </span>
                {group.dayNetMinor !== 0 ? (
                  <span className="text-xs font-semibold text-[var(--strata-text-muted)]">
                    <AmountText
                      minor={group.dayNetMinor}
                      currency={baseCurrency}
                      showSign
                    />
                  </span>
                ) : null}
              </div>

              <div className="divide-y divide-[var(--strata-border-subtle)]">
                {group.items.map((tx) => {
                  const meta = TRANSACTION_TYPE_META[tx.type];
                  const activeSplits = (tx.splits ?? []).filter((s) => !s.deleted_at);
                  const isSplit = activeSplits.length >= 2;
                  const category = tx.category_id ? categoryMap.get(tx.category_id) : null;
                  const primarySplitCat =
                    isSplit && activeSplits[0]?.category_id
                      ? categoryMap.get(activeSplits[0].category_id)
                      : null;
                  const splitCatNames = isSplit
                    ? activeSplits
                        .map((s) => (s.category_id ? categoryMap.get(s.category_id)?.name : null))
                        .filter((n): n is string => Boolean(n))
                    : [];
                  const fromAcc = tx.account_from_id ? accountMap.get(tx.account_from_id) : null;
                  const toAcc = tx.account_to_id ? accountMap.get(tx.account_to_id) : null;
                  const Icon = primarySplitCat
                    ? getCategoryIcon(primarySplitCat.icon, primarySplitCat.name)
                    : category
                      ? getCategoryIcon(category.icon, category.name)
                      : meta.icon;
                  const signedMinor =
                    meta.sign === "-" ? -tx.amount_minor : tx.amount_minor;
                  const displayCurrency = fromAcc?.currency ?? baseCurrency;
                  const isSelected = selectedIds.has(tx.id);

                  return (
                    <div
                      key={tx.id}
                      className={cn(
                        "flex items-center justify-between gap-3 py-3 first:pt-1 last:pb-1",
                        selectionMode && isSelected && "rounded-2xl bg-[var(--strata-bg-elevated)]/60 px-2"
                      )}
                    >
                      <button
                        type="button"
                        onClick={() =>
                          selectionMode
                            ? toggleSelectTx(tx.id)
                            : openQuickAdd({ transaction: tx })
                        }
                        aria-pressed={selectionMode ? isSelected : undefined}
                        className="flex min-w-0 flex-1 cursor-pointer items-center gap-3 text-left transition hover:opacity-85"
                      >
                        {selectionMode ? (
                          <span
                            className={cn(
                              "flex h-6 w-6 shrink-0 items-center justify-center rounded-lg",
                              isSelected
                                ? "text-[var(--strata-accent-brand)]"
                                : "text-[var(--strata-text-muted)]"
                            )}
                            aria-hidden="true"
                          >
                            {isSelected ? (
                              <CheckSquare className="h-5 w-5" strokeWidth={2} />
                            ) : (
                              <Square className="h-5 w-5" strokeWidth={1.75} />
                            )}
                          </span>
                        ) : null}

                        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[14px] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-secondary)]">
                          <Icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                        </div>

                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="truncate text-sm font-semibold text-[var(--strata-text-primary)]">
                              {isSplit
                                ? splitCatNames.slice(0, 2).join(", ") ||
                                  t.transactions.types[tx.type]
                                : category?.name ?? t.transactions.types[tx.type]}
                            </span>
                            {isSplit ? (
                              <Badge tone="default">
                                {t.transactions.split.badge.replace(
                                  "{count}",
                                  String(activeSplits.length)
                                )}
                              </Badge>
                            ) : category ? (
                              <span className="text-[11px] text-[var(--strata-text-muted)]">
                                · {t.transactions.types[tx.type]}
                              </span>
                            ) : null}
                            {tx.status === "draft" ? (
                              <Badge tone="warn">{t.transactions.draftBadge}</Badge>
                            ) : null}
                          </div>

                          <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-[var(--strata-text-muted)]">
                            {tx.type === "transfer" ? (
                              <span className="inline-flex items-center gap-1">
                                <span>
                                  {fromAcc?.name ?? t.transactions.filters.unknownAccount}
                                </span>
                                <ArrowRight className="h-3 w-3" strokeWidth={1.75} aria-hidden="true" />
                                <span>
                                  {toAcc?.name ?? t.transactions.filters.unknownAccount}
                                </span>
                              </span>
                            ) : (
                              <span>
                                {fromAcc?.name ??
                                  (tx.status === "draft"
                                    ? t.transactions.noAccountOption
                                    : t.transactions.filters.unknownAccount)}
                              </span>
                            )}
                            {tx.comment ? (
                              <span className="truncate text-[var(--strata-text-secondary)]">
                                · {tx.comment}
                              </span>
                            ) : null}
                          </div>

                          {isSplit ? (
                            <div className="mt-1.5 flex flex-wrap gap-1.5">
                              {activeSplits.map((sp) => {
                                const spCat = sp.category_id
                                  ? categoryMap.get(sp.category_id)?.name
                                  : null;
                                return (
                                  <span
                                    key={sp.id}
                                    className="inline-flex items-center gap-1 rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] px-2 py-0.5 text-[11px] text-[var(--strata-text-secondary)]"
                                  >
                                    <span className="max-w-28 truncate">
                                      {spCat ?? t.transactions.noCategory}
                                    </span>
                                    <span className="font-semibold text-[var(--strata-text-primary)]">
                                      <AmountText
                                        minor={sp.amount_minor}
                                        currency={displayCurrency}
                                      />
                                    </span>
                                  </span>
                                );
                              })}
                            </div>
                          ) : null}
                        </div>
                      </button>

                      <div className="flex shrink-0 items-center gap-2">
                        {!selectionMode && tx.status === "draft" ? (
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            disabled={confirmingId === tx.id}
                            onClick={() => void handleConfirmDraft(tx)}
                            title={t.transactions.confirmDraft}
                            aria-label={t.transactions.confirmDraft}
                            className="h-8 w-8 p-0 sm:h-9 sm:w-auto sm:px-3"
                          >
                            <Check className="h-3.5 w-3.5" strokeWidth={2} aria-hidden="true" />
                            <span className="hidden sm:inline">{t.transactions.confirmDraft}</span>
                          </Button>
                        ) : null}

                        <button
                          type="button"
                          onClick={() =>
                            selectionMode
                              ? toggleSelectTx(tx.id)
                              : openQuickAdd({ transaction: tx })
                          }
                          className="cursor-pointer whitespace-nowrap text-right"
                        >
                          <div
                            className="text-sm font-bold sm:text-base"
                            style={{ color: meta.colorVar }}
                          >
                            <AmountText
                              minor={signedMinor}
                              currency={displayCurrency}
                              showSign={meta.sign === "+"}
                            />
                          </div>
                          {displayCurrency.toUpperCase() !== baseCurrency.toUpperCase() ? (
                            (() => {
                              const conv = convertMinorAmount(
                                signedMinor,
                                displayCurrency,
                                baseCurrency,
                                exchangeRates
                              );
                              if (conv.missingRate) {
                                return (
                                  <div className="mt-0.5 text-[11px] font-medium text-[var(--strata-status-warn)]">
                                    {t.currency.noRate}
                                  </div>
                                );
                              }
                              return (
                                <div className="mt-0.5 text-[11px] font-medium text-[var(--strata-text-muted)]">
                                  {t.currency.approxPrefix}{" "}
                                  <AmountText
                                    minor={conv.amountMinor}
                                    currency={baseCurrency}
                                    showSign={meta.sign === "+"}
                                  />
                                </div>
                              );
                            })()
                          ) : null}
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            </Card>
          ))}

          {hasMore ? (
            <div className="flex justify-center pt-1">
              <Button
                type="button"
                variant="outline"
                disabled={loadingMore}
                onClick={() =>
                  void fetchTransactions({ offset: transactions.length, append: true })
                }
              >
                {loadingMore ? t.common.loading : t.transactions.filters.loadMore}
              </Button>
            </div>
          ) : null}
        </div>
      )}

      <OperationsBulkBar
        selectedCount={selectedIds.size}
        hasDraftSelected={hasDraftSelected}
        categories={categories}
        accounts={accounts}
        busy={bulkBusy}
        onApplyCategory={(catId) => runBulkUpdate({ category_id: catId })}
        onApplyAccount={(accId) => runBulkUpdate({ account_from_id: accId })}
        onConfirmDrafts={() => runBulkUpdate({ status: "confirmed" })}
        onDeleteSelected={runBulkDelete}
        onClearSelection={clearSelection}
      />
    </div>
  );
}
