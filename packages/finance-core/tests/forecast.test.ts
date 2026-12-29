import { describe, expect, it } from "vitest";
import {
  computeCashflowForecast,
  type Account,
  type ExchangeRatesConfig,
  type RecurringPayment,
  type RecurringPaymentMark,
  type SavingsRule,
  type Transaction,
} from "../src";

const baseDebit: Account = {
  id: "acc-debit",
  name: "Main Debit",
  type: "debit",
  currency: "RUB",
  initialBalanceMinor: 500_000, // 5 000 ₽
  creditLimitMinor: 0,
  isActive: true,
};

const baseSavings: Account = {
  id: "acc-sav",
  name: "Promo Vault",
  type: "savings",
  currency: "RUB",
  initialBalanceMinor: 12_000_000, // 120 000 ₽
  creditLimitMinor: 0,
  isActive: true,
};

describe("computeCashflowForecast", () => {
  it("handles empty state cleanly without cash gap", () => {
    const res = computeCashflowForecast({
      horizonDays: 30,
      asOfDate: "2026-03-10",
      accounts: [],
      transactions: [],
      recurringPayments: [],
      recurringMarks: [],
      savingsRules: [],
      baseCurrency: "RUB",
    });

    expect(res.startingLiquidMinor).toBe(0);
    expect(res.endingLiquidMinor).toBe(0);
    expect(res.minBalanceMinor).toBe(0);
    expect(res.hasCashGap).toBe(false);
    expect(res.firstCashGapDate).toBeNull();
    expect(res.cashGapShortfallMinor).toBe(0);
    expect(res.events).toHaveLength(0);
    expect(res.points).toHaveLength(31);
  });

  it("detects cash gap, skips paid recurring, and uses remaining amount for partial recurring", () => {
    const payments: RecurringPayment[] = [
      {
        id: "rec-rent",
        name: "Rent",
        categoryId: null,
        accountId: baseDebit.id,
        amountMinor: 700_000, // 7 000 ₽ -> triggers cash gap on 5 000 ₽ balance
        dayOfMonth: 25,
        cadence: "monthly",
        matchKeyword: null,
        isActive: true,
      },
      {
        id: "rec-paid",
        name: "Internet",
        categoryId: null,
        accountId: baseDebit.id,
        amountMinor: 100_000,
        dayOfMonth: 22,
        cadence: "monthly",
        matchKeyword: null,
        isActive: true,
      },
      {
        id: "rec-partial",
        name: "Utilities",
        categoryId: null,
        accountId: baseDebit.id,
        amountMinor: 200_000,
        dayOfMonth: 20,
        cadence: "monthly",
        matchKeyword: null,
        isActive: true,
      },
    ];
    const marks: RecurringPaymentMark[] = [
      {
        id: "mark-1",
        recurringPaymentId: "rec-paid",
        periodKey: "2026-03",
        markedAt: "2026-03-05T10:00:00Z",
      },
    ];
    const txs: Transaction[] = [
      {
        id: "tx-part",
        occurredAt: "2026-03-08T10:00:00Z",
        type: "expense",
        amountMinor: 80_000,
        categoryId: null,
        accountFromId: baseDebit.id,
        accountToId: null,
        goalId: null,
        recurringPaymentId: "rec-partial",
        comment: "Utilities part",
        status: "confirmed",
      },
    ];

    const res = computeCashflowForecast({
      horizonDays: 30,
      asOfDate: "2026-03-10",
      accounts: [baseDebit],
      transactions: txs,
      recurringPayments: payments,
      recurringMarks: marks,
      savingsRules: [],
      baseCurrency: "RUB",
    });

    // Starting liquid = 500_000 - 80_000 = 420_000
    expect(res.startingLiquidMinor).toBe(420_000);
    // Current-month Internet (paid) must be skipped; Utilities uses remaining 120_000
    const marPaid = res.events.filter((e) => e.sourceId === "rec-paid" && e.date.startsWith("2026-03"));
    expect(marPaid).toHaveLength(0);
    const marPartial = res.events.find((e) => e.sourceId === "rec-partial" && e.date.startsWith("2026-03"));
    expect(marPartial?.amountMinor).toBe(-120_000);
    expect(marPartial?.isPartial).toBe(true);

    // Cash gap occurs on Rent due date 2026-03-25: 420_000 - 120_000 - 700_000 = -400_000
    expect(res.hasCashGap).toBe(true);
    expect(res.firstCashGapDate).toBe("2026-03-25");
    expect(res.minBalanceMinor).toBe(-400_000);
    expect(res.cashGapShortfallMinor).toBe(400_000);
  });

  it("drops savings interest from promo rate to base rate mid-90-day horizon and skips accrued current month", () => {
    const rule: SavingsRule = {
      id: "rule-1",
      accountId: baseSavings.id,
      accrualType: "daily_balance",
      baseRate: 0.10, // 100 000 / mo
      promoRate: 0.20, // 200 000 / mo
      promoEndDate: "2026-02-28",
      capitalization: false,
      minBalanceOverrideMinor: null,
      payoutDay: 31, // tests short-month clamping (Feb 2026 = 28)
      lastAccruedPeriod: "2026-01",
    };

    const res = computeCashflowForecast({
      horizonDays: 90,
      asOfDate: "2026-01-15",
      accounts: [baseSavings],
      transactions: [],
      recurringPayments: [],
      recurringMarks: [],
      savingsRules: [rule],
      baseCurrency: "RUB",
    });

    // Jan skipped (lastAccruedPeriod = 2026-01)
    // Feb 28: promo still active (>= 2026-02-28) -> 12_000_000 * 0.20 / 12 = 200_000
    // Mar 31: promo expired -> 12_000_000 * 0.10 / 12 = 100_000
    expect(res.events).toHaveLength(2);
    expect(res.events[0]?.date).toBe("2026-02-28");
    expect(res.events[0]?.amountMinor).toBe(200_000);
    expect(res.events[1]?.date).toBe("2026-03-31");
    expect(res.events[1]?.amountMinor).toBe(100_000);
    expect(res.totalInflowMinor).toBe(300_000);
  });

  it("handles credit card grace end full payoff and min-payment capping across 90 days", () => {
    const ccGrace: Account = {
      id: "cc-grace",
      name: "Grace Card",
      type: "credit",
      currency: "RUB",
      initialBalanceMinor: -250_000,
      creditLimitMinor: 1_000_000,
      isActive: true,
      creditGraceEndDate: "2026-02-10",
      creditPaymentDueDay: 15,
      creditMinPaymentMinor: 50_000,
    };
    const ccMin: Account = {
      id: "cc-min",
      name: "MinPay Card",
      type: "credit",
      currency: "RUB",
      initialBalanceMinor: -120_000,
      creditLimitMinor: 500_000,
      isActive: true,
      creditPaymentDueDay: 29, // leap-year / short month clamping
      creditMinPaymentMinor: 50_000,
    };

    const res = computeCashflowForecast({
      horizonDays: 90,
      asOfDate: "2024-02-01", // leap year 2024 -> Feb has 29 days!
      accounts: [baseDebit, ccGrace, ccMin],
      transactions: [],
      recurringPayments: [],
      recurringMarks: [],
      savingsRules: [],
      baseCurrency: "RUB",
    });

    // Starting liquid excludes credit cards
    expect(res.startingLiquidMinor).toBe(500_000);
    // Grace card skipped (2026-02-10 outside 90d from 2024-02-01), falls back to min payments: 50k Feb 15, 50k Mar 15, 50k Apr 15
    const graceEvents = res.events.filter((e) => e.sourceId === "cc-grace");
    expect(graceEvents.map((e) => [e.date, e.amountMinor])).toEqual([
      ["2024-02-15", -50_000],
      ["2024-03-15", -50_000],
      ["2024-04-15", -50_000],
    ]);

    // MinPay card debt 120k: Feb 29 (-50k), Mar 29 (-50k), Apr 29 (-20k capped!)
    const minEvents = res.events.filter((e) => e.sourceId === "cc-min");
    expect(minEvents.map((e) => [e.date, e.amountMinor])).toEqual([
      ["2024-02-29", -50_000],
      ["2024-03-29", -50_000],
      ["2024-04-29", -20_000],
    ]);
  });

  it("converts foreign currency balances and recurring outflows to baseCurrency using exchangeRates", () => {
    const usdDebit: Account = {
      id: "acc-usd",
      name: "USD Card",
      type: "debit",
      currency: "USD",
      initialBalanceMinor: 10_000, // $100
      creditLimitMinor: 0,
      isActive: true,
    };
    const usdSub: RecurringPayment = {
      id: "rec-usd",
      name: "Cloud",
      categoryId: null,
      accountId: "acc-usd",
      amountMinor: 2_000, // $20
      dayOfMonth: 15,
      cadence: "monthly",
      matchKeyword: null,
      isActive: true,
    };
    const fx: ExchangeRatesConfig = {
      baseCurrency: "RUB",
      ratesMicro: { USD: 90_000_000 }, // 1 USD = 90 RUB
      manualOverridesMicro: {},
    };

    const res = computeCashflowForecast({
      horizonDays: 30,
      asOfDate: "2026-04-01",
      accounts: [baseDebit, usdDebit],
      transactions: [],
      recurringPayments: [usdSub],
      recurringMarks: [],
      savingsRules: [],
      baseCurrency: "RUB",
      exchangeRates: fx,
    });

    // 500_000 RUB + 10_000 * 90 = 1_400_000 RUB
    expect(res.startingLiquidMinor).toBe(1_400_000);
    // $20 * 90 = 180_000 RUB outflow
    expect(res.events).toHaveLength(1);
    expect(res.events[0]?.amountMinor).toBe(-180_000);
    expect(res.endingLiquidMinor).toBe(1_220_000);
    expect(res.missingCurrencies).toEqual([]);
  });

  it("supports weekly cadence and quarterly cadence cleanly", () => {
    const weekly: RecurringPayment = {
      id: "rec-wk",
      name: "Coffee pass",
      categoryId: null,
      accountId: baseDebit.id,
      amountMinor: 10_000,
      dayOfMonth: 1,
      cadence: "weekly",
      matchKeyword: null,
      isActive: true,
    };
    const res = computeCashflowForecast({
      horizonDays: 30,
      asOfDate: "2026-03-01",
      accounts: [baseDebit],
      transactions: [],
      recurringPayments: [weekly],
      recurringMarks: [],
      savingsRules: [],
      baseCurrency: "RUB",
    });

    // Mar 1, 8, 15, 22, 29 -> 5 occurrences
    expect(res.events.map((e) => e.date)).toEqual([
      "2026-03-01",
      "2026-03-08",
      "2026-03-15",
      "2026-03-22",
      "2026-03-29",
    ]);
    expect(res.totalOutflowMinor).toBe(50_000);
  });
});
