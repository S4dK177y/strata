import { describe, expect, it } from "vitest";
import {
  computeMetricDelta,
  computePeriodComparison,
  formatDeltaPercent,
  resolveComparisonPeriod,
} from "../src/comparison";
import type { Category, Transaction } from "../src/types";

const categories: Category[] = [
  { id: "groceries", name: "Groceries", kind: "expense", isPassive: false, monthlyLimitMinor: 5_000_000 },
  { id: "coffee", name: "Coffee", kind: "expense", isPassive: false, monthlyLimitMinor: null },
];

const tx = (
  id: string,
  occurredAt: string,
  type: Transaction["type"],
  amountMinor: number,
  categoryId: string | null = null,
): Transaction => ({
  id,
  occurredAt,
  type,
  amountMinor,
  categoryId,
  accountFromId: type === "expense" ? "acc-1" : null,
  accountToId: type === "income" ? "acc-1" : null,
  goalId: null,
  comment: id,
  status: "confirmed",
});

describe("period comparison (MoM / YoY)", () => {
  it("resolves January MoM to December of previous year and forces YoY in year mode", () => {
    expect(resolveComparisonPeriod(2026, 1, "mom")).toEqual({
      year: 2025,
      month: 12,
      effectiveMode: "mom",
    });
    expect(resolveComparisonPeriod(2026, 12, "mom")).toEqual({
      year: 2026,
      month: 11,
      effectiveMode: "mom",
    });
    expect(resolveComparisonPeriod(2026, 6, "yoy")).toEqual({
      year: 2025,
      month: 6,
      effectiveMode: "yoy",
    });
    expect(resolveComparisonPeriod(2026, null, "mom")).toEqual({
      year: 2025,
      month: null,
      effectiveMode: "yoy",
    });
  });

  it("computes metric deltas with inverted polarity and zero baseline handling", () => {
    const inc = computeMetricDelta(20_000_000, 10_000_000, false);
    expect(inc.percentChange).toBe(100);
    expect(inc.sentiment).toBe("positive");
    expect(formatDeltaPercent(inc, "New")).toBe("+100%");

    const expDrop = computeMetricDelta(3_000_000, 4_000_000, true);
    expect(expDrop.percentChange).toBe(-25);
    expect(expDrop.sentiment).toBe("positive");
    expect(formatDeltaPercent(expDrop, "New")).toBe("−25%");

    const expUp = computeMetricDelta(4_500_000, 4_000_000, true);
    expect(expUp.percentChange).toBe(12.5);
    expect(expUp.sentiment).toBe("negative");
    expect(formatDeltaPercent(expUp, "New", ",")).toBe("+12,5%");

    const fresh = computeMetricDelta(500_000, 0, true);
    expect(fresh.isNew).toBe(true);
    expect(fresh.percentChange).toBeNull();
    expect(fresh.sentiment).toBe("negative");
    expect(formatDeltaPercent(fresh, "New")).toBe("New");

    const flatZero = computeMetricDelta(0, 0, false);
    expect(flatZero.isNew).toBe(false);
    expect(flatZero.percentChange).toBe(0);
    expect(flatZero.sentiment).toBe("neutral");
    expect(formatDeltaPercent(flatZero, "New")).toBe("0%");
  });

  it("computes full MoM and YoY comparisons with category deltas and savings rate pp", () => {
    const txs: Transaction[] = [
      // Current: 2026-12 -> income 200k, groceries 30k, coffee 5k (net 165k, savingsRate 0.825)
      tx("c-inc", "2026-12-05T10:00:00Z", "income", 20_000_000),
      tx("c-groc", "2026-12-06T10:00:00Z", "expense", 3_000_000, "groceries"),
      tx("c-cof", "2026-12-07T10:00:00Z", "expense", 500_000, "coffee"),
      // MoM baseline: 2026-11 -> income 100k, groceries 40k (net 60k, savingsRate 0.6)
      tx("m-inc", "2026-11-05T10:00:00Z", "income", 10_000_000),
      tx("m-groc", "2026-11-06T10:00:00Z", "expense", 4_000_000, "groceries"),
      // YoY baseline: 2025-12 -> income 160k, groceries 20k (net 140k, savingsRate 0.875)
      tx("y-inc", "2025-12-05T10:00:00Z", "income", 16_000_000),
      tx("y-groc", "2025-12-06T10:00:00Z", "expense", 2_000_000, "groceries"),
    ];

    const mom = computePeriodComparison(categories, txs, 2026, 12, "mom");
    expect(mom.hasBaselineData).toBe(true);
    expect(mom.baselineYear).toBe(2026);
    expect(mom.baselineMonth).toBe(11);
    expect(mom.income.percentChange).toBe(100);
    expect(mom.income.sentiment).toBe("positive");
    expect(mom.netExpense.percentChange).toBe(-12.5); // 35k vs 40k
    expect(mom.netExpense.sentiment).toBe("positive");
    expect(mom.savingsRateDeltaPp).toBe(22.5); // 82.5% - 60.0%
    expect(mom.categoryDeltas.groceries?.percentChange).toBe(-25);
    expect(mom.categoryDeltas.coffee?.isNew).toBe(true);

    const yoy = computePeriodComparison(categories, txs, 2026, 12, "yoy");
    expect(yoy.hasBaselineData).toBe(true);
    expect(yoy.baselineYear).toBe(2025);
    expect(yoy.baselineMonth).toBe(12);
    expect(yoy.income.percentChange).toBe(25); // 200k vs 160k
    expect(yoy.netExpense.percentChange).toBe(75); // 35k vs 20k
    expect(yoy.netExpense.sentiment).toBe("negative");
    expect(yoy.savingsRateDeltaPp).toBe(-5); // 82.5% - 87.5%
    expect(yoy.categoryDeltas.groceries?.percentChange).toBe(50);
  });

  it("handles missing baseline cleanly", () => {
    const txs = [tx("c-inc", "2026-12-05T10:00:00Z", "income", 10_000_000)];
    const res = computePeriodComparison(categories, txs, 2026, 12, "mom");
    expect(res.hasBaselineData).toBe(false);
    expect(res.savingsRateDeltaPp).toBeNull();
  });
});
