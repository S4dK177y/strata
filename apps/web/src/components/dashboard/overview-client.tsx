"use client";

import { useCallback, useEffect, useMemo, useState, type ReactNode } from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowDown,
  ArrowRight,
  ArrowUp,
  ArrowUpDown,
  Check,
  ChevronLeft,
  ChevronRight,
  CreditCard,
  Eye,
  EyeOff,
  GripVertical,
  Handshake,
  Plus,
  Repeat,
  RotateCcw,
  Star,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import {
  DEFAULT_DASHBOARD_LAYOUT,
  DashboardSectionIdSchema,
  type Account,
  type Category,
  type DashboardSectionId,
  type Debt,
  type Profile,
  type RecurringPayment,
  type RecurringPaymentMark,
  type SavingsRule,
  type StoryFeedItem,
  type Transaction,
} from "@strata/api-contract";
import {
  computeAllAccountBalances,
  computeCategoryBreakdown,
  computeCreditCardAvailable,
  computeCreditCardSummary,
  computeDebtsLedger,
  computeMonthlySeries,
  computeNetWorth,
  computePeriodComparison,
  computePeriodSummary,
  computeSafeToSpend,
  computeSavingsPortfolioSummary,
  convertAccountBalancesToBase,
  convertMinorAmount,
  convertTransactionsToBase,
  evaluateRecurringPayments,
  formatDeltaPercent,
  type ComparisonMode,
  type MetricDelta,
} from "@strata/finance-core";
import { CashflowTrendChart } from "@/components/dashboard/cashflow-trend-chart";
import { CategoryBreakdownCard } from "@/components/dashboard/category-breakdown-card";
import { StoriesStrip, type WrappedEntryBanner } from "@/components/stories/stories-strip";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { useQuickAdd } from "@/components/transactions/quick-add-provider";
import { AmountText } from "@/components/ui/amount-text";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import {
  ACCOUNT_TYPE_ICONS,
  getCategoryIcon,
  TRANSACTION_TYPE_META,
} from "@/lib/category-icons";
import { apiFetch, fetchAllTransactions } from "@/lib/client-fetch";
import {
  toCoreAccount,
  toCoreCategory,
  toCoreDebt,
  toCoreRecurringPayment,
  toCoreRecurringPaymentMark,
  toCoreSavingsRule,
  toCoreTransaction,
} from "@/lib/finance-mappers";
import { useI18n } from "@/lib/i18n/client";
import { useSyncedState } from "@/lib/use-synced-state";
import { cn } from "@/lib/utils";

interface OverviewClientProps {
  profile: Profile;
  accounts: Account[];
  categories: Category[];
  transactions: Transaction[];
  debts: Debt[];
  savingsRules: SavingsRule[];
  recurringPayments: RecurringPayment[];
  recurringMarks: RecurringPaymentMark[];
  initialStories?: StoryFeedItem[];
  wrappedEntry?: WrappedEntryBanner;
  currentYear: number;
  currentMonth: number;
  asOfDate: string;
}

function normalizeDashboardLayout(raw: string[] | null | undefined): DashboardSectionId[] {
  const result: DashboardSectionId[] = [];
  const seen = new Set<DashboardSectionId>();

  if (Array.isArray(raw)) {
    for (const item of raw) {
      const parsed = DashboardSectionIdSchema.safeParse(item);
      if (parsed.success && !seen.has(parsed.data)) {
        seen.add(parsed.data);
        result.push(parsed.data);
      }
    }
  }

  for (const fallback of DEFAULT_DASHBOARD_LAYOUT) {
    if (!seen.has(fallback)) {
      seen.add(fallback);
      result.push(fallback);
    }
  }

  return result;
}

export function OverviewClient({
  profile,
  accounts: initialAccounts,
  categories: initialCategories,
  transactions: initialTransactions,
  debts: initialDebts,
  savingsRules: initialSavingsRules,
  recurringPayments: initialRecurringPayments,
  recurringMarks: initialRecurringMarks,
  initialStories = [],
  wrappedEntry = { active: false, year: 2026, isAdminPreview: false },
  currentYear,
  currentMonth,
  asOfDate,
}: OverviewClientProps) {
  const { locale, t } = useI18n();
  const { privacyBlur, togglePrivacyBlur } = usePrivacy();
  const { openQuickAdd, registerOnMutated } = useQuickAdd();

  const [accounts, setAccounts] = useSyncedState<Account[]>(initialAccounts);
  const [categories, setCategories] = useSyncedState<Category[]>(initialCategories);
  const [transactions, setTransactions] = useSyncedState<Transaction[]>(initialTransactions);
  const [debts, setDebts] = useSyncedState<Debt[]>(initialDebts);
  const [savingsRules, setSavingsRules] = useSyncedState<SavingsRule[]>(initialSavingsRules);
  const [recurringPayments, setRecurringPayments] = useSyncedState<RecurringPayment[]>(
    initialRecurringPayments
  );
  const [recurringMarks, setRecurringMarks] = useSyncedState<RecurringPaymentMark[]>(
    initialRecurringMarks
  );
  const [stories, setStories] = useSyncedState<StoryFeedItem[]>(initialStories);

  const handleStoryViewed = useCallback(
    (storyId: string) => {
      setStories((prev) =>
        prev.map((s) =>
          s.id === storyId
            ? { ...s, is_viewed: true, viewed_at: s.viewed_at ?? new Date().toISOString() }
            : s
        )
      );
    },
    [setStories]
  );

  const [periodMode, setPeriodMode] = useState<"month" | "year">("month");
  const [comparisonMode, setComparisonMode] = useState<ComparisonMode>("mom");
  const [selectedYear, setSelectedYear] = useState(currentYear);
  const [selectedMonth, setSelectedMonth] = useState(currentMonth);

  const [layoutOrder, setLayoutOrder] = useState<DashboardSectionId[]>(() =>
    normalizeDashboardLayout(profile.dashboard_layout)
  );
  const [editingLayout, setEditingLayout] = useState(false);
  const [draggingId, setDraggingId] = useState<DashboardSectionId | null>(null);
  const [savingLayout, setSavingLayout] = useState(false);

  const refreshOverview = useCallback(async () => {
    try {
      const [accRes, catRes, debtsRes, rulesRes, recRes, allTxs] = await Promise.all([
        apiFetch("/api/v1/accounts"),
        apiFetch("/api/v1/categories"),
        apiFetch("/api/v1/debts"),
        apiFetch("/api/v1/savings-rules"),
        apiFetch("/api/v1/recurring-payments"),
        fetchAllTransactions(),
      ]);

      if (accRes.ok) {
        const json = (await accRes.json()) as { accounts: Account[] };
        setAccounts(json.accounts);
      }
      if (catRes.ok) {
        const json = (await catRes.json()) as { categories: Category[] };
        setCategories(json.categories);
      }
      if (debtsRes.ok) {
        const json = (await debtsRes.json()) as { debts: Debt[] };
        setDebts(json.debts);
      }
      if (rulesRes.ok) {
        const json = (await rulesRes.json()) as { savings_rules: SavingsRule[] };
        setSavingsRules(json.savings_rules);
      }
      if (recRes.ok) {
        const json = (await recRes.json()) as {
          recurring_payments: RecurringPayment[];
          marks: RecurringPaymentMark[];
        };
        setRecurringPayments(json.recurring_payments);
        setRecurringMarks(json.marks);
      }
      if (allTxs !== null) {
        setTransactions(allTxs);
      }
    } catch {
      // ignore transient refresh failure
    }
  }, []);

  useEffect(() => {
    return registerOnMutated(() => {
      void refreshOverview();
    });
  }, [registerOnMutated, refreshOverview]);

  const activeAccounts = useMemo(
    () => accounts.filter((a) => a.is_active && !a.deleted_at),
    [accounts]
  );

  const accountMap = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts]);
  const categoryMap = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories]);

  const promoWarningDays =
    typeof profile.wrapped_settings?.promoWarningDays === "number"
      ? profile.wrapped_settings.promoWarningDays
      : 14;

  const metrics = useMemo(() => {
    const coreAccounts = accounts.map(toCoreAccount);
    const coreCats = categories.map(toCoreCategory);
    const coreTxs = transactions.map(toCoreTransaction);
    const coreDebts = debts.map(toCoreDebt);
    const coreRules = savingsRules.map(toCoreSavingsRule);
    const corePayments = recurringPayments.map(toCoreRecurringPayment);
    const coreMarks = recurringMarks.map(toCoreRecurringPaymentMark);

    const balances = computeAllAccountBalances(coreAccounts, coreTxs);
    const exchangeRates = profile.wrapped_settings?.exchangeRates ?? null;
    const convAccounts = convertAccountBalancesToBase(
      coreAccounts,
      balances,
      profile.base_currency,
      exchangeRates
    );
    const convTxs = convertTransactionsToBase(
      coreTxs,
      coreAccounts,
      profile.base_currency,
      exchangeRates
    );
    const missingCurrencies = Array.from(
      new Set([...convAccounts.missingCurrencies, ...convTxs.missingCurrencies])
    ).sort();

    const debtLedger = computeDebtsLedger(coreDebts, coreTxs, asOfDate);
    const netWorth = computeNetWorth(
      convAccounts.convertedAccounts,
      convAccounts.convertedBalances,
      debtLedger.totalBorrowedRemainingMinor
    );
    const recurringSummary = evaluateRecurringPayments({
      payments: corePayments,
      marks: coreMarks,
      transactions: coreTxs,
      year: currentYear,
      month: currentMonth,
      asOfDate,
    });
    const savingsSummary = computeSavingsPortfolioSummary(
      convAccounts.convertedAccounts,
      coreRules,
      convAccounts.convertedBalances,
      asOfDate,
      promoWarningDays
    );
    const creditMode = profile.wrapped_settings?.safeToSpendCreditMode ?? "exclude_credit";
    const safeToSpend = computeSafeToSpend(
      convAccounts.convertedAccounts,
      convAccounts.convertedBalances,
      recurringSummary.unpaidActiveRecurringMinor,
      creditMode
    );
    const creditSummary = computeCreditCardSummary(
      convAccounts.convertedAccounts,
      convAccounts.convertedBalances,
      asOfDate
    );
    const monthFilter = periodMode === "month" ? selectedMonth : null;
    const periodSummary = computePeriodSummary(
      convTxs.convertedTransactions,
      selectedYear,
      monthFilter
    );
    const periodComparison = computePeriodComparison(
      coreCats,
      convTxs.convertedTransactions,
      selectedYear,
      monthFilter,
      comparisonMode
    );
    const categoryBreakdown = computeCategoryBreakdown(
      coreCats,
      convTxs.convertedTransactions,
      selectedYear,
      monthFilter
    );
    const monthlySeries = computeMonthlySeries(coreAccounts, coreTxs, coreDebts, selectedYear, {
      baseCurrency: profile.base_currency,
      exchangeRates,
    });

    return {
      balances,
      convertedBalances: convAccounts.convertedBalances,
      missingCurrencies,
      exchangeRates,
      netWorth,
      safeToSpend,
      creditMode,
      creditSummary,
      unpaidRecurringMinor: recurringSummary.unpaidActiveRecurringMinor,
      recurringAlertCount: recurringSummary.overdueCount + recurringSummary.dueSoonCount,
      recurringOverdueCount: recurringSummary.overdueCount,
      promoAlertCount: savingsSummary.alertCount,
      promoExpiredCount: savingsSummary.expiredCount,
      debtOverdueCount: debtLedger.overdueCount,
      periodSummary,
      periodComparison,
      categoryBreakdown,
      monthlySeries,
      hasCreditCards: creditSummary.hasCreditCards,
      creditLimitMinor: creditSummary.totalLimitMinor,
      creditAvailableMinor: creditSummary.totalAvailableMinor,
      creditDebtMinor: creditSummary.totalDebtMinor,
    };
  }, [
    accounts,
    categories,
    transactions,
    debts,
    savingsRules,
    recurringPayments,
    recurringMarks,
    profile.base_currency,
    profile.wrapped_settings?.exchangeRates,
    profile.wrapped_settings?.safeToSpendCreditMode,
    promoWarningDays,
    currentYear,
    currentMonth,
    asOfDate,
    periodMode,
    comparisonMode,
    selectedYear,
    selectedMonth,
  ]);

  const recentTransactions = useMemo(() => transactions.slice(0, 6), [transactions]);

  const periodLabel = useMemo(() => {
    if (periodMode === "year") return String(selectedYear);
    const formatted = new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
      month: "long",
      year: "numeric",
    }).format(new Date(selectedYear, selectedMonth - 1, 1));
    return formatted.charAt(0).toUpperCase() + formatted.slice(1);
  }, [periodMode, selectedYear, selectedMonth, locale]);

  const isCurrentPeriod =
    periodMode === "year"
      ? selectedYear === currentYear
      : selectedYear === currentYear && selectedMonth === currentMonth;

  function shiftPeriod(delta: number) {
    if (periodMode === "year") {
      setSelectedYear((y) => y + delta);
      return;
    }
    const next = new Date(selectedYear, selectedMonth - 1 + delta, 1);
    setSelectedYear(next.getFullYear());
    setSelectedMonth(next.getMonth() + 1);
  }

  function resetToCurrentPeriod() {
    setSelectedYear(currentYear);
    setSelectedMonth(currentMonth);
  }

  async function persistLayout(nextOrder: DashboardSectionId[]) {
    setSavingLayout(true);
    try {
      const res = await apiFetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ dashboard_layout: nextOrder }),
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
      }
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setSavingLayout(false);
    }
  }

  function moveSectionBy(index: number, delta: -1 | 1) {
    const targetIdx = index + delta;
    if (targetIdx < 0 || targetIdx >= layoutOrder.length) return;
    const next = [...layoutOrder];
    const [moved] = next.splice(index, 1);
    if (!moved) return;
    next.splice(targetIdx, 0, moved);
    setLayoutOrder(next);
    void persistLayout(next);
  }

  function reorderSection(sourceId: DashboardSectionId, targetId: DashboardSectionId) {
    if (sourceId === targetId) return;
    const fromIdx = layoutOrder.indexOf(sourceId);
    const toIdx = layoutOrder.indexOf(targetId);
    if (fromIdx < 0 || toIdx < 0) return;
    const next = [...layoutOrder];
    const [moved] = next.splice(fromIdx, 1);
    if (!moved) return;
    next.splice(toIdx, 0, moved);
    setLayoutOrder(next);
    void persistLayout(next);
  }

  function resetLayoutOrder() {
    const defaults = [...DEFAULT_DASHBOARD_LAYOUT];
    setLayoutOrder(defaults);
    void persistLayout(defaults);
    toast.success(t.dashboard.layout.resetToast);
  }

  const decimalSep = locale === "ru" ? "," : ".";
  const renderDeltaPill = (delta: MetricDelta) => {
    if (!metrics.periodComparison.hasBaselineData) return null;
    const toneClass =
      delta.sentiment === "positive"
        ? "bg-[var(--strata-money-income)]/12 text-[var(--strata-money-income)]"
        : delta.sentiment === "negative"
          ? "bg-[var(--strata-money-expense)]/12 text-[var(--strata-money-expense)]"
          : "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-muted)]";
    return (
      <span
        data-testid="kpi-delta-pill"
        className={cn(
          "strata-money mt-1.5 inline-flex items-center rounded-full px-1.5 py-0.5 text-[10px] font-semibold leading-none",
          toneClass
        )}
      >
        {formatDeltaPercent(delta, t.dashboard.analytics.deltaNew, decimalSep)}
      </span>
    );
  };
  const savingsDeltaPp = metrics.periodComparison.savingsRateDeltaPp;
  const savingsDeltaLabel =
    savingsDeltaPp === null
      ? null
      : `${savingsDeltaPp > 0 ? "+" : savingsDeltaPp < 0 ? "−" : ""}${
          Number.isInteger(Math.abs(savingsDeltaPp))
            ? Math.abs(savingsDeltaPp)
            : Math.abs(savingsDeltaPp).toFixed(1).replace(".", decimalSep)
        } ${t.dashboard.analytics.ppUnit}`;

  const savingsRateFormatted = useMemo(() => {
    const pct = Math.round(metrics.periodSummary.savingsRate * 1000) / 10;
    return `${new Intl.NumberFormat(locale === "ru" ? "ru-RU" : "en-US", {
      maximumFractionDigits: 1,
    }).format(pct)}%`;
  }, [metrics.periodSummary.savingsRate, locale]);

  function renderSectionContent(sectionId: DashboardSectionId): ReactNode {
    switch (sectionId) {
      case "analytics_kpis":
        return (
          <div data-tour="analytics-charts" className="grid grid-cols-2 gap-2.5 sm:grid-cols-4 sm:gap-3">
            <Card className="min-w-0 p-4">
              <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.monthIncome}
              </div>
              <div className="mt-1 overflow-visible text-base font-bold text-[var(--strata-money-income)] sm:text-lg">
                <AmountText
                  minor={metrics.periodSummary.totalIncomeMinor}
                  currency={profile.base_currency}
                  showSign
                />
              </div>
              {metrics.periodSummary.passiveIncomeMinor > 0 ? (
                <div className="mt-0.5 truncate text-[11px] text-[var(--strata-text-muted)]">
                  {t.dashboard.analytics.passiveShort}:{" "}
                  <AmountText
                    minor={metrics.periodSummary.passiveIncomeMinor}
                    currency={profile.base_currency}
                  />
                </div>
              ) : null}
              {renderDeltaPill(metrics.periodComparison.income)}
            </Card>

            <Card className="min-w-0 p-4">
              <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.monthExpense}
              </div>
              <div className="mt-1 overflow-visible text-base font-bold text-[var(--strata-money-expense)] sm:text-lg">
                <AmountText
                  minor={
                    metrics.periodSummary.netExpenseMinor > 0
                      ? -metrics.periodSummary.netExpenseMinor
                      : 0
                  }
                  currency={profile.base_currency}
                />
              </div>
              {metrics.periodSummary.compensationMinor > 0 ? (
                <div className="mt-0.5 truncate text-[11px] text-[var(--strata-money-compensation)]">
                  {t.dashboard.analytics.refundOffset}:{" "}
                  <AmountText
                    minor={metrics.periodSummary.compensationMinor}
                    currency={profile.base_currency}
                  />
                </div>
              ) : null}
              {renderDeltaPill(metrics.periodComparison.netExpense)}
            </Card>

            <Card className="min-w-0 p-4">
              <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.monthSaldo}
              </div>
              <div className="mt-1 overflow-visible text-base font-bold text-[var(--strata-text-primary)] sm:text-lg">
                <AmountText
                  minor={metrics.periodSummary.netBalanceMinor}
                  currency={profile.base_currency}
                  showSign
                />
              </div>
              {renderDeltaPill(metrics.periodComparison.netBalance)}
            </Card>

            <Card className="min-w-0 p-4">
              <div className="truncate text-xs font-medium text-[var(--strata-text-muted)]">
                {t.dashboard.analytics.savingsRate}
              </div>
              <div
                className={cn(
                  "strata-money mt-1 text-base font-bold sm:text-lg",
                  metrics.periodSummary.savingsRate > 0
                    ? "text-[var(--strata-money-income)]"
                    : metrics.periodSummary.savingsRate < 0
                      ? "text-[var(--strata-money-expense)]"
                      : "text-[var(--strata-text-primary)]"
                )}
              >
                {savingsRateFormatted}
              </div>
              {savingsDeltaLabel !== null && savingsDeltaPp !== null ? (
                <span
                  data-testid="kpi-delta-pill"
                  className={cn(
                    "strata-money mt-1.5 inline-flex items-center rounded-full px-1.5 py-0.5 text-[10px] font-semibold leading-none",
                    savingsDeltaPp > 0
                      ? "bg-[var(--strata-money-income)]/12 text-[var(--strata-money-income)]"
                      : savingsDeltaPp < 0
                        ? "bg-[var(--strata-money-expense)]/12 text-[var(--strata-money-expense)]"
                        : "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-muted)]"
                  )}
                >
                  {savingsDeltaLabel}
                </span>
              ) : null}
            </Card>
          </div>
        );

      case "cashflow_trend":
        return (
          <CashflowTrendChart
            series={metrics.monthlySeries}
            year={selectedYear}
            baseCurrency={profile.base_currency}
          />
        );

      case "category_breakdown":
        return (
          <CategoryBreakdownCard
            items={metrics.categoryBreakdown}
            categories={categories}
            baseCurrency={profile.base_currency}
            periodLabel={periodLabel}
            categoryDeltas={
              metrics.periodComparison.hasBaselineData
                ? metrics.periodComparison.categoryDeltas
                : undefined
            }
          />
        );

      case "accounts":
        return (
          <Card className="space-y-4">
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-lg font-bold tracking-tight text-[var(--strata-text-primary)]">
                {t.dashboard.accountsTitle}
              </h2>
              <Link
                href="/capital"
                className="inline-flex items-center gap-1 text-xs font-semibold text-[var(--strata-accent-brand)] hover:underline"
              >
                {t.dashboard.manageAccounts}
                <ArrowRight className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
              </Link>
            </div>

            {activeAccounts.length === 0 ? (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-[var(--strata-bg-elevated)] p-4 text-sm text-[var(--strata-text-muted)]">
                <span>{t.dashboard.noAccounts}</span>
                <Button asChild size="sm" variant="secondary">
                  <Link href="/capital">{t.dashboard.addFirstAccount}</Link>
                </Button>
              </div>
            ) : (
              <div className="divide-y divide-[var(--strata-border-subtle)]">
                {activeAccounts.map((acc) => {
                  const balance = metrics.balances[acc.id] ?? acc.initial_balance_minor;
                  const AccountIcon = ACCOUNT_TYPE_ICONS[acc.type] ?? Wallet;
                  const creditAvailable =
                    acc.type === "credit" && acc.credit_limit_minor > 0
                      ? computeCreditCardAvailable(toCoreAccount(acc), balance)
                      : null;

                  return (
                    <Link
                      key={acc.id}
                      href={`/operations?account=${acc.id}`}
                      className="flex min-h-14 items-center justify-between gap-4 py-3 transition first:pt-1 last:pb-1 hover:opacity-85"
                    >
                      <div className="flex min-w-0 items-center gap-3.5">
                        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[14px] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-secondary)]">
                          <AccountIcon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                        </div>
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="truncate text-sm font-semibold text-[var(--strata-text-primary)]">
                              {acc.name}
                            </span>
                            {acc.is_default ? (
                              <Star
                                className="h-3.5 w-3.5 shrink-0 fill-current text-[var(--strata-accent-brand)]"
                                strokeWidth={1.75}
                                aria-label={t.dashboard.primaryCardBadge}
                              />
                            ) : null}
                          </div>
                          <div className="text-xs text-[var(--strata-text-muted)]">
                            {t.onboarding.accountTypes[acc.type]}
                            {creditAvailable !== null ? (
                              <span>
                                {" "}
                                · {t.dashboard.creditAvailableLabel}:{" "}
                                <AmountText minor={creditAvailable} currency={acc.currency} />
                              </span>
                            ) : null}
                          </div>
                        </div>
                      </div>
                      <div className="shrink-0 whitespace-nowrap text-right">
                        <div className="text-base font-bold text-[var(--strata-text-primary)]">
                          <AmountText minor={balance} currency={acc.currency} />
                        </div>
                        {acc.currency.toUpperCase() !== profile.base_currency.toUpperCase() ? (
                          (() => {
                            const conv = convertMinorAmount(
                              balance,
                              acc.currency,
                              profile.base_currency,
                              metrics.exchangeRates
                            );
                            if (conv.missingRate) {
                              return (
                                <Badge tone="warn" className="mt-0.5">
                                  {t.currency.noRate}
                                </Badge>
                              );
                            }
                            return (
                              <div className="mt-0.5 text-[11px] font-medium text-[var(--strata-text-muted)]">
                                {t.currency.approxPrefix}{" "}
                                <AmountText
                                  minor={conv.amountMinor}
                                  currency={profile.base_currency}
                                />
                              </div>
                            );
                          })()
                        ) : null}
                      </div>
                    </Link>
                  );
                })}
              </div>
            )}
          </Card>
        );

      case "recent_operations":
        return (
          <Card className="space-y-4">
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-lg font-bold tracking-tight text-[var(--strata-text-primary)]">
                {t.dashboard.recentOperationsTitle}
              </h2>
              <Link
                href="/operations"
                className="inline-flex items-center gap-1 text-xs font-semibold text-[var(--strata-accent-brand)] hover:underline"
              >
                {t.dashboard.allOperations}
                <ArrowRight className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
              </Link>
            </div>

            {recentTransactions.length === 0 ? (
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-[var(--strata-bg-elevated)] p-4 text-sm text-[var(--strata-text-muted)]">
                <span>{t.dashboard.noOperations}</span>
                <Button type="button" size="sm" onClick={() => openQuickAdd()}>
                  <Plus className="h-3.5 w-3.5" strokeWidth={2} aria-hidden="true" />
                  {t.nav.quickAdd}
                </Button>
              </div>
            ) : (
              <div className="divide-y divide-[var(--strata-border-subtle)]">
                {recentTransactions.map((tx) => {
                  const meta = TRANSACTION_TYPE_META[tx.type];
                  const activeSplits = (tx.splits ?? []).filter((s) => !s.deleted_at);
                  const isSplit = activeSplits.length >= 2;
                  const category = tx.category_id ? categoryMap.get(tx.category_id) : null;
                  const splitCategoryNames = isSplit
                    ? activeSplits
                        .map((s) => (s.category_id ? categoryMap.get(s.category_id)?.name : null))
                        .filter((n): n is string => Boolean(n))
                    : [];
                  const primarySplitCat = isSplit && activeSplits[0]?.category_id
                    ? categoryMap.get(activeSplits[0].category_id)
                    : null;
                  const fromAcc = tx.account_from_id ? accountMap.get(tx.account_from_id) : null;
                  const toAcc = tx.account_to_id ? accountMap.get(tx.account_to_id) : null;
                  const Icon = primarySplitCat
                    ? getCategoryIcon(primarySplitCat.icon, primarySplitCat.name)
                    : category
                      ? getCategoryIcon(category.icon, category.name)
                      : meta.icon;
                  const signedMinor = meta.sign === "-" ? -tx.amount_minor : tx.amount_minor;
                  const displayCurrency = fromAcc?.currency ?? profile.base_currency;

                  return (
                    <button
                      key={tx.id}
                      type="button"
                      onClick={() => openQuickAdd({ transaction: tx })}
                      className="flex min-h-14 w-full cursor-pointer items-center justify-between gap-4 py-3 text-left transition first:pt-1 last:pb-1 hover:opacity-85"
                    >
                      <div className="flex min-w-0 items-center gap-3.5">
                        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[14px] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-secondary)]">
                          <Icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                        </div>
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="truncate text-sm font-semibold text-[var(--strata-text-primary)]">
                              {isSplit
                                ? splitCategoryNames.slice(0, 2).join(", ") ||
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
                            ) : null}
                            {tx.status === "draft" ? (
                              <Badge tone="warn">{t.transactions.draftBadge}</Badge>
                            ) : null}
                          </div>
                          <div className="truncate text-xs text-[var(--strata-text-muted)]">
                            {tx.type === "transfer"
                              ? `${fromAcc?.name ?? t.transactions.filters.unknownAccount} → ${toAcc?.name ?? t.transactions.filters.unknownAccount}`
                              : fromAcc?.name ?? t.transactions.noAccountOption}
                            {tx.comment ? ` · ${tx.comment}` : ""}
                          </div>
                        </div>
                      </div>
                      <div className="shrink-0 whitespace-nowrap text-right">
                        <div
                          className="text-base font-bold"
                          style={{ color: meta.colorVar }}
                        >
                          <AmountText
                            minor={signedMinor}
                            currency={displayCurrency}
                            showSign={meta.sign === "+"}
                          />
                        </div>
                        {displayCurrency.toUpperCase() !== profile.base_currency.toUpperCase() ? (
                          (() => {
                            const conv = convertMinorAmount(
                              signedMinor,
                              displayCurrency,
                              profile.base_currency,
                              metrics.exchangeRates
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
                                  currency={profile.base_currency}
                                  showSign={meta.sign === "+"}
                                />
                              </div>
                            );
                          })()
                        ) : null}
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </Card>
        );
    }
  }

  return (
    <div className="space-y-6">
      {/* Compact Stories & Wrapped Strip */}
      <StoriesStrip
        stories={stories}
        wrappedEntry={wrappedEntry}
        onStoryViewed={handleStoryViewed}
      />

      {/* Pinned Open Aurora Balance Header (Variant C) */}
      <section
        data-tour="hero-balance"
        className="strata-aurora-hero rounded-[28px] p-4 sm:p-6 lg:p-7"
      >
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between lg:gap-8">
          <div className="min-w-0 flex-1">
            <div className="flex items-center justify-between gap-2 lg:justify-start">
              <span className="text-xs font-medium text-[var(--strata-text-secondary)]">
                {t.dashboard.netWorth}
              </span>
              <button
                type="button"
                onClick={togglePrivacyBlur}
                aria-label={t.privacy.label}
                aria-pressed={privacyBlur}
                className="flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-full text-[var(--strata-text-secondary)] transition hover:bg-black/5 hover:text-[var(--strata-text-primary)] dark:hover:bg-white/10"
              >
                {privacyBlur ? (
                  <EyeOff className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                ) : (
                  <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                )}
              </button>
            </div>
            <div className="mt-1 min-w-0 overflow-visible break-words text-[30px] leading-tight font-extrabold tracking-tight text-[var(--strata-text-primary)] sm:text-4xl lg:text-[42px]">
              <AmountText
                minor={metrics.netWorth}
                currency={profile.base_currency}
                alwaysShowDecimals
              />
            </div>
            <div className="mt-1.5 hidden text-xs text-[var(--strata-text-muted)] lg:block">
              {t.dashboard.safeToSpendNote}
            </div>
            {metrics.missingCurrencies.length > 0 ? (
              <Link
                href="/settings#exchange-rates"
                className="mt-2 inline-flex flex-wrap items-center gap-1.5 rounded-full border border-[var(--strata-status-warn)]/40 bg-[var(--strata-status-warn)]/10 px-2.5 py-1 text-[11px] font-semibold text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-status-warn)]/20"
              >
                <AlertTriangle
                  className="h-3.5 w-3.5 shrink-0 text-[var(--strata-status-warn)]"
                  strokeWidth={2}
                  aria-hidden="true"
                />
                <span>
                  {t.currency.missingRatesBanner.replace(
                    "{currencies}",
                    metrics.missingCurrencies.join(", ")
                  )}
                </span>
                <span className="underline decoration-dotted">
                  {t.currency.missingRatesAction}
                </span>
              </Link>
            ) : null}
          </div>

          <div className="grid grid-cols-2 gap-2.5 border-t border-[var(--strata-border-subtle)] pt-3.5 lg:w-[440px] lg:shrink-0 lg:gap-3.5 lg:border-t-0 lg:pt-0">
            <div className="rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 px-3.5 py-3 lg:px-5 lg:py-4">
              <div className="truncate text-[11px] font-medium text-[var(--strata-text-secondary)] lg:text-xs">
                {t.dashboard.safeToSpend}
              </div>
              <div className="mt-1 overflow-visible text-base font-bold text-[var(--strata-text-primary)] lg:mt-1.5 lg:text-xl">
                <AmountText minor={metrics.safeToSpend} currency={profile.base_currency} />
              </div>
              {metrics.unpaidRecurringMinor > 0 ? (
                <Link
                  href="/plans?tab=recurring"
                  className="mt-1 block truncate text-[11px] font-medium text-[var(--strata-text-muted)] transition hover:text-[var(--strata-text-primary)]"
                >
                  {t.dashboard.safeToSpendBillsNote}: −
                  <AmountText
                    minor={metrics.unpaidRecurringMinor}
                    currency={profile.base_currency}
                  />
                </Link>
              ) : null}
              {metrics.creditMode === "deduct_min_payment" &&
              metrics.creditSummary.totalMinPaymentMinor > 0 ? (
                <div className="mt-0.5 truncate text-[11px] font-medium text-[var(--strata-text-muted)]">
                  {t.dashboard.safeToSpendMinPaymentNote}: −
                  <AmountText
                    minor={metrics.creditSummary.totalMinPaymentMinor}
                    currency={profile.base_currency}
                  />
                </div>
              ) : null}
              {metrics.creditMode === "deduct_full_debt" && metrics.creditDebtMinor > 0 ? (
                <div className="mt-0.5 truncate text-[11px] font-medium text-[var(--strata-money-expense)]">
                  {t.dashboard.safeToSpendFullDebtNote}: −
                  <AmountText
                    minor={metrics.creditDebtMinor}
                    currency={profile.base_currency}
                  />
                </div>
              ) : null}
            </div>

            <div className="rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 px-3.5 py-3 lg:px-5 lg:py-4">
              <div className="truncate text-[11px] font-medium text-[var(--strata-text-secondary)] lg:text-xs">
                {periodMode === "month"
                  ? t.dashboard.periodNetMonth
                  : t.dashboard.periodNetYear}
              </div>
              <div
                className={cn(
                  "mt-1 overflow-visible text-base font-bold lg:mt-1.5 lg:text-xl",
                  metrics.periodSummary.netBalanceMinor > 0
                    ? "text-[var(--strata-money-income)]"
                    : metrics.periodSummary.netBalanceMinor < 0
                      ? "text-[var(--strata-money-expense)]"
                      : "text-[var(--strata-text-primary)]"
                )}
              >
                <AmountText
                  minor={metrics.periodSummary.netBalanceMinor}
                  currency={profile.base_currency}
                  showSign
                />
              </div>
            </div>
          </div>
        </div>

        {metrics.hasCreditCards ? (
          <Link
            href="/capital"
            className="mt-3.5 block overflow-hidden rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 transition hover:border-[var(--strata-border-strong)] lg:mt-4"
          >
            <div className="flex items-center justify-between gap-2 px-3.5 py-2.5 text-xs">
              <span className="inline-flex min-w-0 items-center gap-1.5 text-[var(--strata-text-secondary)]">
                <CreditCard
                  className="h-3.5 w-3.5 shrink-0 text-[var(--strata-accent-brand)]"
                  strokeWidth={1.75}
                  aria-hidden="true"
                />
                <span className="truncate sm:hidden">{t.dashboard.creditCardsShort}:</span>
                <span className="hidden truncate sm:inline">{t.dashboard.creditLimitAvailable}:</span>
                <strong className="shrink-0 whitespace-nowrap font-bold text-[var(--strata-text-primary)]">
                  <AmountText
                    minor={metrics.creditAvailableMinor}
                    currency={profile.base_currency}
                  />
                </strong>
              </span>

              <span className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap text-[var(--strata-text-secondary)]">
                {metrics.creditDebtMinor > 0 ? (
                  <>
                    <span className="text-[var(--strata-text-muted)]">
                      {t.dashboard.creditDebtShort}:
                    </span>
                    <strong className="font-bold text-[var(--strata-money-expense)]">
                      <AmountText
                        minor={metrics.creditDebtMinor}
                        currency={profile.base_currency}
                      />
                    </strong>
                  </>
                ) : (
                  <>
                    <span className="text-[var(--strata-text-muted)]">
                      {t.dashboard.creditLimitShort}:
                    </span>
                    <strong className="font-bold text-[var(--strata-text-primary)]">
                      <AmountText
                        minor={metrics.creditLimitMinor}
                        currency={profile.base_currency}
                      />
                    </strong>
                  </>
                )}
                <ChevronRight
                  className="h-3.5 w-3.5 text-[var(--strata-text-muted)]"
                  strokeWidth={1.75}
                  aria-hidden="true"
                />
              </span>
            </div>

            {metrics.creditLimitMinor > 0 ? (
              <div
                aria-hidden="true"
                className="h-1 w-full bg-[var(--strata-border-strong)]/60"
              >
                <div
                  className="h-full bg-[var(--strata-accent-brand)] transition-all duration-300"
                  style={{
                    width: `${Math.round(
                      Math.max(
                        0,
                        Math.min(1, metrics.creditAvailableMinor / metrics.creditLimitMinor)
                      ) * 100
                    )}%`,
                  }}
                />
              </div>
            ) : null}
            {metrics.creditDebtMinor > 0 || metrics.creditSummary.nextDueDate ? (
              <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--strata-border-subtle)]/70 px-3.5 py-2 text-[11px]">
                <div className="flex min-w-0 items-center gap-1.5">
                  {metrics.creditSummary.coverageStatus === "covered_liquid" ? (
                    <Badge tone="ok">{t.dashboard.creditCoveredLiquid}</Badge>
                  ) : metrics.creditSummary.coverageStatus === "covered_with_savings" ? (
                    <Badge tone="warn">{t.dashboard.creditCoveredSavings}</Badge>
                  ) : metrics.creditSummary.coverageStatus === "shortfall" ? (
                    <Badge tone="danger">
                      {t.dashboard.creditShortfall}:{" "}
                      <AmountText
                        minor={metrics.creditSummary.shortfallMinor}
                        currency={profile.base_currency}
                      />
                    </Badge>
                  ) : null}
                </div>
                {metrics.creditSummary.nextDueDate ? (
                  <span
                    className={cn(
                      "strata-mono shrink-0 font-medium",
                      metrics.creditSummary.daysUntilDue !== null &&
                        metrics.creditSummary.daysUntilDue < 0
                        ? "text-[var(--strata-radar-expired)]"
                        : metrics.creditSummary.daysUntilDue !== null &&
                            metrics.creditSummary.daysUntilDue <= 5
                          ? "text-[var(--strata-radar-warn)]"
                          : "text-[var(--strata-text-muted)]"
                    )}
                  >
                    {metrics.creditSummary.daysUntilDue !== null &&
                    metrics.creditSummary.daysUntilDue < 0
                      ? t.dashboard.creditOverdue.replace(
                          "{days}",
                          String(Math.abs(metrics.creditSummary.daysUntilDue))
                        )
                      : metrics.creditSummary.daysUntilDue === 0
                        ? t.dashboard.creditDueToday
                        : metrics.creditSummary.daysUntilDue !== null &&
                            metrics.creditSummary.daysUntilDue <= 7
                          ? t.dashboard.creditDueSoon.replace(
                              "{days}",
                              String(metrics.creditSummary.daysUntilDue)
                            )
                          : t.dashboard.creditDueLabel.replace(
                              "{date}",
                              new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
                                day: "numeric",
                                month: "short",
                              }).format(
                                new Date(`${metrics.creditSummary.nextDueDate}T00:00:00`)
                              )
                            )}
                  </span>
                ) : null}
              </div>
            ) : null}
          </Link>
        ) : null}

        {metrics.promoAlertCount > 0 ||
        metrics.recurringAlertCount > 0 ||
        metrics.debtOverdueCount > 0 ? (
          <div className="mt-2.5 flex flex-col gap-2 sm:flex-row">
            {metrics.promoAlertCount > 0 ? (
              <Link
                href="/plans?tab=savings"
                className="flex min-w-0 flex-1 items-center justify-between gap-2 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 px-3.5 py-2.5 text-xs transition hover:border-[var(--strata-border-strong)]"
              >
                <span className="inline-flex min-w-0 items-center gap-2 text-[var(--strata-text-secondary)]">
                  <AlertTriangle
                    className="h-3.5 w-3.5 shrink-0"
                    style={{
                      color:
                        metrics.promoExpiredCount > 0
                          ? "var(--strata-radar-expired)"
                          : "var(--strata-radar-warn)",
                    }}
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <span className="truncate font-medium">
                    {(() => {
                      const n = metrics.promoAlertCount;
                      if (locale === "ru") {
                        const mod10 = n % 10;
                        const mod100 = n % 100;
                        const phrase =
                          mod10 === 1 && mod100 !== 11
                            ? "ставка требует внимания"
                            : mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)
                              ? "ставки требуют внимания"
                              : "ставок требуют внимания";
                        return `Промо-радар: ${n} ${phrase}`;
                      }
                      return n === 1
                        ? "Promo Radar: 1 rate needs attention"
                        : t.dashboard.promoAlertStrip.replace("{count}", String(n));
                    })()}
                  </span>
                </span>
                <ChevronRight
                  className="h-3.5 w-3.5 shrink-0 text-[var(--strata-text-muted)]"
                  strokeWidth={1.75}
                  aria-hidden="true"
                />
              </Link>
            ) : null}

            {metrics.recurringAlertCount > 0 ? (
              <Link
                href="/plans?tab=recurring"
                className="flex min-w-0 flex-1 items-center justify-between gap-2 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 px-3.5 py-2.5 text-xs transition hover:border-[var(--strata-border-strong)]"
              >
                <span className="inline-flex min-w-0 items-center gap-2 text-[var(--strata-text-secondary)]">
                  <Repeat
                    className="h-3.5 w-3.5 shrink-0"
                    style={{
                      color:
                        metrics.recurringOverdueCount > 0
                          ? "var(--strata-radar-expired)"
                          : "var(--strata-radar-warn)",
                    }}
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <span className="truncate font-medium">
                    {t.dashboard.recurringAlertStrip.replace(
                      "{count}",
                      String(metrics.recurringAlertCount)
                    )}
                  </span>
                </span>
                <ChevronRight
                  className="h-3.5 w-3.5 shrink-0 text-[var(--strata-text-muted)]"
                  strokeWidth={1.75}
                  aria-hidden="true"
                />
              </Link>
            ) : null}

            {metrics.debtOverdueCount > 0 ? (
              <Link
                href="/plans?tab=debts"
                className="flex min-w-0 flex-1 items-center justify-between gap-2 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/55 px-3.5 py-2.5 text-xs transition hover:border-[var(--strata-border-strong)]"
              >
                <span className="inline-flex min-w-0 items-center gap-2 text-[var(--strata-text-secondary)]">
                  <Handshake
                    className="h-3.5 w-3.5 shrink-0"
                    style={{ color: "var(--strata-radar-expired)" }}
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <span className="truncate font-medium">
                    {t.dashboard.debtOverdueStrip.replace(
                      "{count}",
                      String(metrics.debtOverdueCount)
                    )}
                  </span>
                </span>
                <ChevronRight
                  className="h-3.5 w-3.5 shrink-0 text-[var(--strata-text-muted)]"
                  strokeWidth={1.75}
                  aria-hidden="true"
                />
              </Link>
            ) : null}
          </div>
        ) : null}
      </section>

      {/* Period Selector & Layout Customize Controls */}
      <div className="flex flex-col gap-2.5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex w-full items-center justify-between gap-2 sm:w-auto sm:justify-start">
          <Button
            type="button"
            variant="secondary"
            size="icon"
            aria-label={t.dashboard.analytics.prevPeriod}
            onClick={() => shiftPeriod(-1)}
          >
            <ChevronLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
          </Button>
          <div className="flex min-w-0 flex-1 items-center justify-center gap-2 sm:flex-initial">
            <span className="min-w-28 truncate px-1 text-center text-sm font-bold text-[var(--strata-text-primary)] sm:min-w-36">
              {periodLabel}
            </span>
            {!isCurrentPeriod ? (
              <button
                type="button"
                onClick={resetToCurrentPeriod}
                className="min-h-8 shrink-0 cursor-pointer rounded-full border border-[var(--strata-border-subtle)] px-2.5 text-xs font-semibold text-[var(--strata-accent-brand)] transition hover:border-[var(--strata-border-strong)]"
              >
                {t.dashboard.analytics.currentPeriod}
              </button>
            ) : null}
          </div>
          <Button
            type="button"
            variant="secondary"
            size="icon"
            aria-label={t.dashboard.analytics.nextPeriod}
            onClick={() => shiftPeriod(1)}
          >
            <ChevronRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
          </Button>
        </div>

        <div className="flex w-full flex-wrap items-center justify-between gap-2 sm:w-auto sm:justify-end">
          <div
            role="tablist"
            aria-label={t.dashboard.analytics.periodModeLabel}
            className="inline-flex rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] p-1"
          >
            <button
              type="button"
              role="tab"
              aria-selected={periodMode === "month"}
              onClick={() => setPeriodMode("month")}
              className={cn(
                "min-h-8 cursor-pointer rounded-full px-3 text-xs font-semibold transition",
                periodMode === "month"
                  ? "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                  : "text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
              )}
            >
              {t.dashboard.analytics.periodMonth}
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={periodMode === "year"}
              onClick={() => setPeriodMode("year")}
              className={cn(
                "min-h-8 cursor-pointer rounded-full px-3 text-xs font-semibold transition",
                periodMode === "year"
                  ? "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                  : "text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
              )}
            >
              {t.dashboard.analytics.periodYear}
            </button>
          </div>

          {periodMode === "month" ? (
            <div
              role="group"
              aria-label={t.dashboard.analytics.compareLabel}
              className="inline-flex rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] p-1"
            >
              <button
                type="button"
                aria-pressed={comparisonMode === "mom"}
                onClick={() => setComparisonMode("mom")}
                className={cn(
                  "min-h-8 cursor-pointer rounded-full px-2.5 text-xs font-semibold transition",
                  comparisonMode === "mom"
                    ? "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                    : "text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
                )}
              >
                {t.dashboard.analytics.compareMom}
              </button>
              <button
                type="button"
                aria-pressed={comparisonMode === "yoy"}
                onClick={() => setComparisonMode("yoy")}
                className={cn(
                  "min-h-8 cursor-pointer rounded-full px-2.5 text-xs font-semibold transition",
                  comparisonMode === "yoy"
                    ? "bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                    : "text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
                )}
              >
                {t.dashboard.analytics.compareYoy}
              </button>
            </div>
          ) : (
            <Badge tone="default">
              {t.dashboard.analytics.vsYear.replace("{year}", String(selectedYear - 1))}
            </Badge>
          )}

          <Button
            type="button"
            variant={editingLayout ? "primary" : "secondary"}
            size="sm"
            aria-pressed={editingLayout}
            onClick={() => setEditingLayout((v) => !v)}
          >
            {editingLayout ? (
              <Check className="h-3.5 w-3.5" strokeWidth={2} aria-hidden="true" />
            ) : (
              <ArrowUpDown className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            )}
            <span>{editingLayout ? t.dashboard.layout.done : t.dashboard.layout.customize}</span>
          </Button>
        </div>
      </div>

      {editingLayout ? (
        <Card className="flex flex-wrap items-center justify-between gap-3 border-[var(--strata-border-glow)] bg-[var(--strata-bg-elevated)]/80 p-3.5">
          <div className="min-w-0 flex-1 text-xs text-[var(--strata-text-secondary)]">
            {t.dashboard.layout.hint}
            {savingLayout ? ` (${t.common.saving})` : ""}
          </div>
          <div className="flex shrink-0 items-center gap-2">
            <Button type="button" variant="ghost" size="sm" onClick={resetLayoutOrder}>
              <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
              {t.dashboard.layout.reset}
            </Button>
          </div>
        </Card>
      ) : null}

      {/* Reorderable Overview Cards */}
      <div className="space-y-6">
        {layoutOrder.map((sectionId, idx) => {
          const sectionTitle = t.dashboard.layout.sections[sectionId];
          if (!editingLayout) {
            return (
              <div key={sectionId} data-overview-section={sectionId}>
                {renderSectionContent(sectionId)}
              </div>
            );
          }

          return (
            <div
              key={sectionId}
              data-overview-section={sectionId}
              draggable
              onDragStart={() => setDraggingId(sectionId)}
              onDragOver={(e) => {
                e.preventDefault();
              }}
              onDrop={(e) => {
                e.preventDefault();
                if (draggingId) {
                  reorderSection(draggingId, sectionId);
                }
                setDraggingId(null);
              }}
              onDragEnd={() => setDraggingId(null)}
              className={cn(
                "space-y-2 rounded-3xl border-2 border-dashed p-2.5 transition",
                draggingId === sectionId
                  ? "border-[var(--strata-accent-brand)] opacity-60"
                  : "border-[var(--strata-border-strong)]"
              )}
            >
              <div className="flex items-center justify-between gap-2 px-1.5">
                <div className="flex min-w-0 cursor-grab items-center gap-2 text-xs font-bold text-[var(--strata-text-primary)] active:cursor-grabbing">
                  <GripVertical
                    className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <span className="truncate">{sectionTitle}</span>
                </div>

                <div className="flex shrink-0 items-center gap-1">
                  <Button
                    type="button"
                    variant="secondary"
                    size="icon"
                    disabled={idx === 0}
                    aria-label={t.dashboard.layout.moveUp.replace("{section}", sectionTitle)}
                    onClick={() => moveSectionBy(idx, -1)}
                    className="h-8 w-8"
                  >
                    <ArrowUp className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                  </Button>
                  <Button
                    type="button"
                    variant="secondary"
                    size="icon"
                    disabled={idx === layoutOrder.length - 1}
                    aria-label={t.dashboard.layout.moveDown.replace("{section}", sectionTitle)}
                    onClick={() => moveSectionBy(idx, 1)}
                    className="h-8 w-8"
                  >
                    <ArrowDown className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                  </Button>
                </div>
              </div>

              {renderSectionContent(sectionId)}
            </div>
          );
        })}
      </div>
    </div>
  );
}
