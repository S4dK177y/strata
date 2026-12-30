import { computeCategoryBreakdown, computePeriodSummary } from "./balances";
import type { Category, Transaction } from "./types";

export type ComparisonMode = "mom" | "yoy";
export type DeltaSentiment = "positive" | "negative" | "neutral";

export interface MetricDelta {
  currentMinor: number;
  previousMinor: number;
  deltaMinor: number;
  /** Rounded to 1 decimal place (e.g. +12.5 or -25). Null when baseline is 0 and current != 0. */
  percentChange: number | null;
  isNew: boolean;
  sentiment: DeltaSentiment;
}

export interface PeriodComparisonResult {
  requestedMode: ComparisonMode;
  effectiveMode: ComparisonMode;
  baselineYear: number;
  baselineMonth: number | null;
  hasBaselineData: boolean;
  income: MetricDelta;
  netExpense: MetricDelta;
  netBalance: MetricDelta;
  /** Percentage-point delta: round((currRate - prevRate) * 1000) / 10. Null when no baseline data. */
  savingsRateDeltaPp: number | null;
  categoryDeltas: Record<string, MetricDelta>;
}

export const UNCATEGORIZED_KEY = "__uncategorized__";

export function resolveComparisonPeriod(
  year: number,
  month: number | null,
  mode: ComparisonMode,
): { year: number; month: number | null; effectiveMode: ComparisonMode } {
  if (month === null || month === 0) {
    return { year: year - 1, month: null, effectiveMode: "yoy" };
  }
  if (mode === "yoy") {
    return { year: year - 1, month, effectiveMode: "yoy" };
  }
  return month === 1
    ? { year: year - 1, month: 12, effectiveMode: "mom" }
    : { year, month: month - 1, effectiveMode: "mom" };
}

export function computeMetricDelta(
  currentMinor: number,
  previousMinor: number,
  invertPolarity = false,
): MetricDelta {
  const deltaMinor = currentMinor - previousMinor;
  const isNew = previousMinor === 0 && currentMinor !== 0;
  const percentChange =
    previousMinor === 0
      ? currentMinor === 0
        ? 0
        : null
      : Math.round((deltaMinor * 1000) / Math.abs(previousMinor)) / 10;

  let sentiment: DeltaSentiment = "neutral";
  if (deltaMinor !== 0) {
    const isGood = invertPolarity ? deltaMinor < 0 : deltaMinor > 0;
    sentiment = isGood ? "positive" : "negative";
  }

  return {
    currentMinor,
    previousMinor,
    deltaMinor,
    percentChange,
    isNew,
    sentiment,
  };
}

export function computePeriodComparison(
  categories: Category[],
  transactions: Transaction[],
  year: number,
  month: number | null,
  mode: ComparisonMode,
): PeriodComparisonResult {
  const baseline = resolveComparisonPeriod(year, month, mode);
  const currSummary = computePeriodSummary(transactions, year, month);
  const prevSummary = computePeriodSummary(transactions, baseline.year, baseline.month);
  const currBreakdown = computeCategoryBreakdown(categories, transactions, year, month);
  const prevBreakdown = computeCategoryBreakdown(categories, transactions, baseline.year, baseline.month);

  const hasBaselineData =
    prevSummary.totalIncomeMinor > 0 || prevSummary.netExpenseMinor > 0;

  const prevCatMap = new Map<string, number>();
  for (const item of prevBreakdown) {
    const key = item.categoryId ?? UNCATEGORIZED_KEY;
    prevCatMap.set(key, item.netSpentMinor);
  }

  const categoryDeltas: Record<string, MetricDelta> = {};
  for (const item of currBreakdown) {
    const key = item.categoryId ?? UNCATEGORIZED_KEY;
    const prevMinor = prevCatMap.get(key) ?? 0;
    categoryDeltas[key] = computeMetricDelta(item.netSpentMinor, prevMinor, true);
  }

  const savingsRateDeltaPp = hasBaselineData
    ? Math.round((currSummary.savingsRate - prevSummary.savingsRate) * 1000) / 10
    : null;

  return {
    requestedMode: mode,
    effectiveMode: baseline.effectiveMode,
    baselineYear: baseline.year,
    baselineMonth: baseline.month,
    hasBaselineData,
    income: computeMetricDelta(currSummary.totalIncomeMinor, prevSummary.totalIncomeMinor, false),
    netExpense: computeMetricDelta(currSummary.netExpenseMinor, prevSummary.netExpenseMinor, true),
    netBalance: computeMetricDelta(currSummary.netBalanceMinor, prevSummary.netBalanceMinor, false),
    savingsRateDeltaPp,
    categoryDeltas,
  };
}

export function formatDeltaPercent(delta: MetricDelta, newLabel: string, decimalSep = "."): string {
  if (delta.isNew || delta.percentChange === null) {
    return newLabel;
  }
  const absVal = Math.abs(delta.percentChange);
  const formatted = Number.isInteger(absVal)
    ? String(absVal)
    : absVal.toFixed(1).replace(".", decimalSep);
  if (delta.percentChange > 0) return `+${formatted}%`;
  if (delta.percentChange < 0) return `−${formatted}%`;
  return "0%";
}
