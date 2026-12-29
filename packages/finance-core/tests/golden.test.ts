import { describe, expect, it } from "vitest";
import golden from "../test-vectors/golden-scenarios.json";
import {
  buildSavingsAccrualExternalHash,
  computeAccruedInterestForPeriod,
  computeAllAccountBalances,
  computeCategoryBreakdown,
  computeCreditCardAvailable,
  computeCreditCardDebt,
  computeCreditCardSummary,
  computeDebtsLedger,
  computeGoalEnvelope,
  computeGoalsPortfolioSummary,
  computeMonthlySeries,
  computeNetWorth,
  computePeriodSummary,
  computeSafeToSpend,
  computeSavingsForecast,
  computeSavingsPortfolioSummary,
  computeYearlyWrapped,
  convertAccountBalancesToBase,
  convertMinorAmount,
  convertTransactionsToBase,
  evaluateRecurringPayments,
  formatRateFromMicro,
  getDaysInMonth,
  getDueSavingsAccrualPeriod,
  getMonthlyEquivalentMinor,
  getPreviousPeriodKey,
  parseRateToMicro,
  rebaseExchangeRates,
  resolveEffectiveRateMicro,
  roundDivJs,
  validateTransactionSplits,
  type Account,
  type Category,
  type Debt,
  type ExchangeRatesConfig,
  type Goal,
  type GoalTransfer,
  type RecurringPayment,
  type RecurringPaymentMark,
  type SavingsRule,
  type Transaction,
} from "../src/index";

describe("Strata Golden Test Vectors", () => {
  const accounts = golden.accounts as Account[];
  const categories = golden.categories as Category[];
  const transactions = golden.transactions as Transaction[];
  const savingsRules = golden.savingsRules as SavingsRule[];
  const goals = golden.goals as Goal[];
  const debts = golden.debts as Debt[];
  const recurringPayments = golden.recurringPayments as RecurringPayment[];
  const recurringMarks = golden.recurringPaymentMarks as RecurringPaymentMark[];

  it("computes exact account balances across all 11 tx types and ignores drafts", () => {
    const balances = computeAllAccountBalances(accounts, transactions);
    expect(balances).toEqual(golden.expected.accountBalances);

    const creditAcc = accounts.find((a) => a.id === "acc-alfa-cred")!;
    expect(computeCreditCardDebt(accounts, balances)).toBe(golden.expected.creditCardDebtMinor);
    expect(computeCreditCardAvailable(creditAcc, balances["acc-alfa-cred"] ?? 0)).toBe(
      golden.expected.creditCardAvailableMinor,
    );
  });

  it("computes Net Worth vs Safe-to-Spend and 2-way FIFO debt ledger", () => {
    const balances = computeAllAccountBalances(accounts, transactions);
    const debtsLedger = computeDebtsLedger(debts, transactions);

    expect(debtsLedger.totalLentRemainingMinor).toBe(golden.expected.debts.totalLentRemainingMinor);
    expect(debtsLedger.totalBorrowedRemainingMinor).toBe(
      golden.expected.debts.totalBorrowedRemainingMinor,
    );
    expect(debtsLedger.netDebtBalanceMinor).toBe(golden.expected.debts.netDebtBalanceMinor);
    expect(debtsLedger.openCount).toBe(golden.expected.debts.openCount);
    expect(debtsLedger.closedCount).toBe(golden.expected.debts.closedCount);

    for (const row of debtsLedger.rows) {
      expect(row.remainingMinor).toBe(
        golden.expected.debts.byIdRemaining[row.debtId as keyof typeof golden.expected.debts.byIdRemaining],
      );
    }

    const netWorth = computeNetWorth(accounts, balances, debtsLedger.totalBorrowedRemainingMinor);
    const safeToSpend = computeSafeToSpend(
      accounts,
      balances,
      golden.unpaidActiveRecurringMinor,
    );
    const safeToSpendFullDebt = computeSafeToSpend(
      accounts,
      balances,
      golden.unpaidActiveRecurringMinor,
      "deduct_full_debt",
    );

    expect(netWorth).toBe(golden.expected.netWorthMinor);
    expect(safeToSpend).toBe(golden.expected.safeToSpendMinor);
    expect(safeToSpendFullDebt).toBe(golden.expected.safeToSpendFullDebtMinor);
  });

  it("computes net period summary with compensation deduplication", () => {
    const summary = computePeriodSummary(transactions, golden.year, golden.month);
    expect(summary.activeIncomeMinor).toBe(golden.expected.period.activeIncomeMinor);
    expect(summary.passiveIncomeMinor).toBe(golden.expected.period.passiveIncomeMinor);
    expect(summary.totalIncomeMinor).toBe(golden.expected.period.totalIncomeMinor);
    expect(summary.grossExpenseMinor).toBe(golden.expected.period.grossExpenseMinor);
    expect(summary.compensationMinor).toBe(golden.expected.period.compensationMinor);
    expect(summary.netExpenseMinor).toBe(golden.expected.period.netExpenseMinor);
    expect(summary.netBalanceMinor).toBe(golden.expected.period.netBalanceMinor);
    expect(summary.transactionCount).toBe(golden.expected.period.transactionCount);

    const catBreakdown = computeCategoryBreakdown(categories, transactions, golden.year, golden.month);
    const cafe = catBreakdown.find((c) => c.categoryId === "cat-cafe")!;
    expect(cafe.netSpentMinor).toBe(120000);
    expect(cafe.isOverLimit).toBe(false);
  });

  it("computes promo radar and savings forecast", () => {
    const balances = computeAllAccountBalances(accounts, transactions);
    const rule = savingsRules[0]!;
    const forecast = computeSavingsForecast(rule, balances[rule.accountId] ?? 0, golden.asOfDate, 14);

    expect(forecast.radar.status).toBe(golden.expected.promoRadar.status);
    expect(forecast.radar.daysLeft).toBe(golden.expected.promoRadar.daysLeft);
    expect(forecast.effectiveRate).toBe(golden.expected.promoRadar.effectiveRate);
    expect(forecast.monthlyInterestMinor).toBeGreaterThan(0);
    expect(forecast.annualInterestMinor).toBeGreaterThan(forecast.monthlyInterestMinor);

    const portfolio = computeSavingsPortfolioSummary(
      accounts,
      savingsRules,
      balances,
      golden.asOfDate,
      14,
    );
    expect(portfolio.items).toHaveLength(1);
    expect(portfolio.totalTrackedBalanceMinor).toBe(balances["acc-sav-1"]);
    expect(portfolio.weightedEffectiveRate).toBe(0.16);
    expect(portfolio.expiringSoonCount).toBe(1);
    expect(portfolio.alertCount).toBe(1);
  });

  it("evaluates recurring payments with manual marks, keyword match, pauses, and Safe-to-Spend reserve", () => {
    const summary = evaluateRecurringPayments({
      payments: recurringPayments,
      marks: recurringMarks,
      transactions,
      year: golden.year,
      month: golden.month,
      asOfDate: golden.asOfDate,
    });

    expect(summary.periodKey).toBe("2026-11");
    expect(summary.activeCount).toBe(3);
    expect(summary.paidCount).toBe(2);
    expect(summary.unpaidCount).toBe(1);
    expect(summary.unpaidActiveRecurringMinor).toBe(golden.unpaidActiveRecurringMinor);

    const byId = new Map(summary.items.map((item) => [item.payment.id, item]));
    expect(byId.get("rec-internet")?.status).toBe("due_soon");
    expect(byId.get("rec-internet")?.paidVia).toBeNull();
    expect(byId.get("rec-dinner-auto")?.status).toBe("paid");
    expect(byId.get("rec-dinner-auto")?.paidVia).toBe("keyword");
    expect(byId.get("rec-dinner-auto")?.matchedTransactionId).toBe("tx-3");
    expect(byId.get("rec-cloud-mark")?.status).toBe("paid");
    expect(byId.get("rec-cloud-mark")?.paidVia).toBe("mark");
    expect(byId.get("rec-paused")?.status).toBe("paused");
    expect(byId.get("rec-paused")?.periodReserveMinor).toBe(0);

    // Day-of-month clamping for February and cadence monthly equivalents
    expect(getDaysInMonth(2026, 2)).toBe(28);
    expect(getDaysInMonth(2024, 2)).toBe(29);
    const feb = evaluateRecurringPayments({
      payments: [
        {
          id: "rec-feb",
          name: "End of month",
          categoryId: null,
          accountId: null,
          amountMinor: 120000,
          dayOfMonth: 31,
          cadence: "yearly",
          matchKeyword: null,
          isActive: true,
        },
      ],
      marks: [],
      transactions: [],
      year: 2026,
      month: 2,
      asOfDate: "2026-02-27",
    });
    expect(feb.items[0]?.dueDate).toBe("2026-02-28");
    expect(feb.items[0]?.daysUntilDue).toBe(1);
    expect(feb.items[0]?.status).toBe("due_soon");
    expect(getMonthlyEquivalentMinor(120000, "yearly")).toBe(10000);
    expect(getMonthlyEquivalentMinor(300000, "quarterly")).toBe(100000);
    expect(getMonthlyEquivalentMinor(10000, "weekly")).toBe(43333);
  });

  it("treats partial recurring payments as unpaid until total matched >= target amount", () => {
    const bill: RecurringPayment = {
      id: "rec-test-1000",
      name: "Тестовый платёж",
      categoryId: "cat-cafe",
      accountId: "acc-sber",
      amountMinor: 100000,
      dayOfMonth: 28,
      cadence: "monthly",
      matchKeyword: "Тест",
      isActive: true,
    };

    const txHalf: Transaction = {
      id: "tx-half-1",
      occurredAt: "2026-11-10T10:00:00Z",
      type: "expense",
      amountMinor: 50000,
      categoryId: "cat-cafe",
      accountFromId: "acc-sber",
      accountToId: null,
      goalId: null,
      comment: "Тест часть 1",
      status: "confirmed",
    };

    const partial = evaluateRecurringPayments({
      payments: [bill],
      marks: [],
      transactions: [txHalf],
      year: 2026,
      month: 11,
      asOfDate: "2026-11-26",
    });

    expect(partial.paidCount).toBe(0);
    expect(partial.unpaidCount).toBe(1);
    expect(partial.unpaidActiveRecurringMinor).toBe(50000);
    expect(partial.items[0]?.isPaid).toBe(false);
    expect(partial.items[0]?.isPartial).toBe(true);
    expect(partial.items[0]?.paidAmountMinor).toBe(50000);
    expect(partial.items[0]?.remainingAmountMinor).toBe(50000);
    expect(partial.items[0]?.status).toBe("due_soon");

    const txRest: Transaction = {
      ...txHalf,
      id: "tx-half-2",
      amountMinor: 50000,
      comment: "Тест часть 2",
    };

    const completed = evaluateRecurringPayments({
      payments: [bill],
      marks: [],
      transactions: [txHalf, txRest],
      year: 2026,
      month: 11,
      asOfDate: "2026-11-26",
    });

    expect(completed.paidCount).toBe(1);
    expect(completed.unpaidCount).toBe(0);
    expect(completed.unpaidActiveRecurringMinor).toBe(0);
    expect(completed.items[0]?.isPaid).toBe(true);
    expect(completed.items[0]?.isPartial).toBe(false);
    expect(completed.items[0]?.paidAmountMinor).toBe(100000);
    expect(completed.items[0]?.remainingAmountMinor).toBe(0);
    expect(completed.items[0]?.matchedTransactionIds).toEqual(["tx-half-1", "tx-half-2"]);
    expect(completed.items[0]?.status).toBe("paid");
  });

  it("computes virtual goal envelopes with NPER and preserves balance on savings-to-savings transfer", () => {
    for (const goal of goals) {
      const env = computeGoalEnvelope(
        goal,
        accounts,
        savingsRules,
        transactions,
        golden.goalTransfers,
        golden.asOfDate,
      );
      const expected =
        golden.expected.goals[goal.id as keyof typeof golden.expected.goals];
      expect(env.currentMinor).toBe(expected.currentMinor);
      expect(env.remainingMinor).toBe(expected.remainingMinor);
      expect(env.monthsToGoal).toBe(expected.monthsToGoal);
      expect(env.effectiveRate).toBe(0.16);
    }

    const goalTransfers: GoalTransfer[] = [
      {
        id: "gt-1",
        fromGoalId: "goal-pixel",
        toGoalId: "goal-tax",
        amountMinor: 3200,
        occurredAt: "2026-11-26T12:00:00Z",
      },
    ];
    const archivedGoal: Goal = {
      id: "goal-archived",
      name: "Архивная цель",
      priority: "low",
      targetAmountMinor: 500000,
      initialAmountMinor: 100000,
      monthlyPlanMinor: 50000,
      storageAccountId: "acc-sav-1",
      isArchived: true,
    };

    const balances = computeAllAccountBalances(accounts, transactions);
    const portfolio = computeGoalsPortfolioSummary(
      [...goals, archivedGoal],
      accounts,
      savingsRules,
      balances,
      transactions,
      goalTransfers,
      golden.asOfDate,
    );

    expect(portfolio.activeCount).toBe(2);
    expect(portfolio.archivedCount).toBe(1);
    expect(portfolio.achievedCount).toBe(1);
    expect(portfolio.totalSavedMinor).toBe(2446800);
    expect(portfolio.totalTargetMinor).toBe(11450000);
    expect(portfolio.totalRemainingMinor).toBe(9003200);
    expect(portfolio.totalMonthlyPlanMinor).toBe(1500000);
    expect(portfolio.storageAllocation["acc-sav-1"]?.allocatedMinor).toBe(2446800);
    expect(portfolio.storageAllocation["acc-sav-1"]?.freeMinor).toBe(
      (balances["acc-sav-1"] ?? 0) - 2446800,
    );
  });

  it("computes deterministic 2-way FIFO debts with due dates, overdue counts, and repayment IDs", () => {
    const extraDebts: Debt[] = [
      {
        id: "debt-overdue",
        direction: "lent",
        counterparty: "Макс",
        amountMinor: 300000,
        manualRepaidMinor: 0,
        openedAt: "2026-11-10",
        dueDate: "2026-11-20",
        comment: "Билеты",
      },
      {
        id: "debt-soon",
        direction: "lent",
        counterparty: "Макс",
        amountMinor: 200000,
        manualRepaidMinor: 0,
        openedAt: "2026-11-15",
        dueDate: "2026-11-30",
        comment: "Такси",
      },
      {
        id: "debt-borrowed",
        direction: "borrowed",
        counterparty: "Мама",
        amountMinor: 1000000,
        manualRepaidMinor: 1500000,
        openedAt: "2026-11-20",
        dueDate: "2026-11-25",
      },
    ];

    const txsAsc: Transaction[] = [
      {
        id: "tx-repay-1",
        occurredAt: "2026-11-18T10:00:00Z",
        type: "debt_received_back",
        amountMinor: 100000,
        categoryId: null,
        accountFromId: "acc-sber",
        accountToId: null,
        goalId: null,
        comment: "Макс часть 1",
        status: "confirmed",
      },
      {
        id: "tx-repay-2",
        occurredAt: "2026-11-22T10:00:00Z",
        type: "debt_received_back",
        amountMinor: 250000,
        categoryId: null,
        accountFromId: "acc-sber",
        accountToId: null,
        goalId: null,
        comment: "Макс часть 2",
        status: "confirmed",
      },
    ];

    const summaryAsc = computeDebtsLedger(extraDebts, txsAsc, "2026-11-26");
    const summaryDesc = computeDebtsLedger(extraDebts, [...txsAsc].reverse(), "2026-11-26");

    expect(summaryDesc).toEqual(summaryAsc);
    expect(summaryAsc.openCount).toBe(1);
    expect(summaryAsc.closedCount).toBe(2);
    expect(summaryAsc.overdueCount).toBe(0);
    expect(summaryAsc.dueSoonCount).toBe(1);

    const firstRow = summaryAsc.rows.find((r) => r.debtId === "debt-overdue")!;
    expect(firstRow.status).toBe("closed");
    expect(firstRow.repaymentTransactionIds).toEqual(["tx-repay-1", "tx-repay-2"]);

    const secondRow = summaryAsc.rows.find((r) => r.debtId === "debt-soon")!;
    expect(secondRow.remainingMinor).toBe(150000);
    expect(secondRow.daysUntilDue).toBe(4);
    expect(secondRow.isOverdue).toBe(false);
    expect(secondRow.repaymentTransactionIds).toEqual(["tx-repay-2"]);

    const borrowedRow = summaryAsc.rows.find((r) => r.debtId === "debt-borrowed")!;
    expect(borrowedRow.manualRepaidMinor).toBe(1000000);
    expect(borrowedRow.remainingMinor).toBe(0);
    expect(borrowedRow.isOverdue).toBe(false);

    // Verify overdue detection on an open debt
    const overdueOnly = computeDebtsLedger([extraDebts[0]!], [], "2026-11-26");
    expect(overdueOnly.overdueCount).toBe(1);
    expect(overdueOnly.rows[0]?.isOverdue).toBe(true);
    expect(overdueOnly.rows[0]?.daysUntilDue).toBe(-6);
  });

  it("computes accurate monthly series Net Worth matching current Net Worth in active month", () => {
    const balances = computeAllAccountBalances(accounts, transactions);
    const debtsLedger = computeDebtsLedger(debts, transactions);
    const currentNetWorth = computeNetWorth(
      accounts,
      balances,
      debtsLedger.totalBorrowedRemainingMinor,
    );
    const series = computeMonthlySeries(accounts, transactions, debts, golden.year);
    const nov = series.find((p) => p.month === 11)!;
    expect(nov.netWorthMinor).toBe(currentNetWorth);
    expect(series.find((p) => p.month === 1)!.netWorthMinor).toBeNull();
  });

  it("computes Yearly Wrapped metrics accurately", () => {
    const balances = computeAllAccountBalances(accounts, transactions);
    const debtsLedger = computeDebtsLedger(debts, transactions);
    const currentNetWorth = computeNetWorth(
      accounts,
      balances,
      debtsLedger.totalBorrowedRemainingMinor,
    );

    const wrapped = computeYearlyWrapped({
      year: golden.year,
      accounts,
      categories,
      transactions,
      debts,
      currentNetWorthMinor: currentNetWorth,
    });

    expect(wrapped.titleKey).toBe(golden.expected.wrapped.titleKey);
    expect(wrapped.disciplineRankKey).toBe(golden.expected.wrapped.disciplineRankKey);
    expect(wrapped.freeCoffeesCount).toBe(golden.expected.wrapped.freeCoffeesCount);
    expect(wrapped.freeShawarmasCount).toBe(golden.expected.wrapped.freeShawarmasCount);
    expect(wrapped.antiFakeFilteredMinor).toBe(golden.expected.wrapped.antiFakeFilteredMinor);
    expect(wrapped.lentHallOfFame.mostFrequentBorrower?.counterparty).toBe(
      golden.expected.wrapped.lentFrequent,
    );
    expect(wrapped.borrowedHallOfFame.mainSavior?.counterparty).toBe(
      golden.expected.wrapped.borrowedMainSavior,
    );
  });

  it("supports all 3 Safe-to-Spend credit modes and computes credit coverage & due dates", () => {
    const testAccounts: Account[] = [
      {
        id: "deb",
        name: "Debit",
        type: "debit",
        initialBalanceMinor: 500000,
        creditLimitMinor: 0,
        isActive: true,
      },
      {
        id: "sav",
        name: "Savings",
        type: "savings",
        initialBalanceMinor: 1000000,
        creditLimitMinor: 0,
        isActive: true,
      },
      {
        id: "cred",
        name: "Credit",
        type: "credit",
        initialBalanceMinor: -800000,
        creditLimitMinor: 2000000,
        isActive: true,
        creditPaymentDueDay: 31,
        creditMinPaymentMinor: 120000,
      },
    ];
    const balances = computeAllAccountBalances(testAccounts, []);
    expect(computeSafeToSpend(testAccounts, balances, 100000, "exclude_credit")).toBe(400000);
    expect(computeSafeToSpend(testAccounts, balances, 100000, "deduct_min_payment")).toBe(280000);
    expect(computeSafeToSpend(testAccounts, balances, 100000, "deduct_full_debt")).toBe(-400000);

    // Covered by savings (debit 5k < debt 8k <= debit 5k + savings 10k)
    const summarySavings = computeCreditCardSummary(testAccounts, balances, "2026-02-20");
    expect(summarySavings.coverageStatus).toBe("covered_with_savings");
    expect(summarySavings.totalDebtMinor).toBe(800000);
    expect(summarySavings.totalAvailableMinor).toBe(1200000);
    expect(summarySavings.totalMinPaymentMinor).toBe(120000);
    expect(summarySavings.shortfallMinor).toBe(0);
    // Feb 2026 clamps day 31 -> Feb 28
    expect(summarySavings.nextDueDate).toBe("2026-02-28");
    expect(summarySavings.daysUntilDue).toBe(8);

    // Shortfall when savings removed
    const shortfallAccounts = testAccounts.filter((a) => a.id !== "sav");
    const shortfallSummary = computeCreditCardSummary(
      shortfallAccounts,
      computeAllAccountBalances(shortfallAccounts, []),
      "2026-02-20",
    );
    expect(shortfallSummary.coverageStatus).toBe("shortfall");
    expect(shortfallSummary.shortfallMinor).toBe(300000);

    // No debt
    const noDebtAccounts: Account[] = [
      { ...testAccounts[2]!, initialBalanceMinor: 0, creditGraceEndDate: "2026-03-10" },
    ];
    const noDebtSummary = computeCreditCardSummary(
      noDebtAccounts,
      computeAllAccountBalances(noDebtAccounts, []),
      "2026-02-20",
    );
    expect(noDebtSummary.coverageStatus).toBe("no_debt");
    expect(noDebtSummary.nextDueDate).toBe("2026-03-10");
  });

  it("computes historical daily_balance & min_balance interest accrual idempotently", () => {
    const savAcc: Account = {
      id: "acc-hist",
      name: "Savings",
      type: "savings",
      initialBalanceMinor: 10000000, // 100,000.00
      creditLimitMinor: 0,
      isActive: true,
    };
    const dailyRule: SavingsRule = {
      id: "rule-hist",
      accountId: "acc-hist",
      accrualType: "daily_balance",
      baseRate: 0.12,
      promoRate: 0.18,
      promoEndDate: "2026-04-15",
      capitalization: true,
      minBalanceOverrideMinor: null,
      autoAccrual: true,
      payoutDay: 31,
      lastAccruedPeriod: null,
    };

    const txs: Transaction[] = [
      {
        id: "tx-dep-1",
        occurredAt: "2026-04-16T10:00:00Z",
        type: "transfer",
        amountMinor: 5000000,
        categoryId: null,
        accountFromId: "acc-other",
        accountToId: "acc-hist",
        goalId: null,
        comment: "Top-up",
        status: "confirmed",
      },
      // Existing accrual tx with matching hash must be ignored on recompute
      {
        id: "tx-existing-accrual",
        occurredAt: "2026-04-30T09:00:00Z",
        type: "passive_income",
        amountMinor: 9999999,
        categoryId: null,
        accountFromId: "acc-hist",
        accountToId: null,
        goalId: null,
        comment: "Already accrued",
        status: "confirmed",
        externalHash: buildSavingsAccrualExternalHash("rule-hist", "2026-04"),
      },
    ];

    const dailyRes = computeAccruedInterestForPeriod({
      account: savAcc,
      rule: dailyRule,
      transactions: txs,
      periodKey: "2026-04",
    });
    // 15 days * 100,000 * 0.18 / 365 + 15 days * 150,000 * 0.12 / 365
    const expectedDaily = Math.round(
      (15 * 10000000 * 0.18) / 365 + (15 * 15000000 * 0.12) / 365,
    );
    expect(dailyRes.interestMinor).toBe(expectedDaily);
    expect(dailyRes.daysCount).toBe(30);
    expect(dailyRes.minBalanceMinor).toBe(10000000);

    // min_balance with mid-month dip
    const minRule: SavingsRule = { ...dailyRule, accrualType: "min_balance" };
    const dipRes = computeAccruedInterestForPeriod({
      account: savAcc,
      rule: minRule,
      transactions: [
        {
          id: "tx-dip",
          occurredAt: "2026-04-10T10:00:00Z",
          type: "expense",
          amountMinor: 4000000,
          categoryId: null,
          accountFromId: "acc-hist",
          accountToId: null,
          goalId: null,
          comment: "Dip",
          status: "confirmed",
        },
      ],
      periodKey: "2026-04",
    });
    expect(dipRes.minBalanceMinor).toBe(6000000);
    const expectedMin = Math.round(6000000 * ((15 * 0.18 + 15 * 0.12) / 365));
    expect(dipRes.interestMinor).toBe(expectedMin);

    // Leap year check (2024 has 366 days, Feb has 29)
    const leapRes = computeAccruedInterestForPeriod({
      account: savAcc,
      rule: { ...dailyRule, promoRate: 0, promoEndDate: null },
      transactions: [],
      periodKey: "2024-02",
    });
    expect(leapRes.daysCount).toBe(29);
    expect(leapRes.interestMinor).toBe(Math.round((29 * 10000000 * 0.12) / 366));

    // Payout day clamping & idempotency guard
    expect(getPreviousPeriodKey(2026, 1)).toBe("2025-12");
    expect(getDueSavingsAccrualPeriod(dailyRule, "2026-02-27")).toBeNull();
    expect(getDueSavingsAccrualPeriod(dailyRule, "2026-02-28")).toBe("2026-01");
    expect(
      getDueSavingsAccrualPeriod({ ...dailyRule, lastAccruedPeriod: "2026-01" }, "2026-02-28"),
    ).toBeNull();
  });

  it("includes unlinked debt_given and debt_borrowed transactions in the debt ledger", () => {
    const unlinkedTxs: Transaction[] = [
      {
        id: "tx-lent-1",
        occurredAt: "2026-12-01T12:00:00Z",
        type: "debt_given",
        amountMinor: 500000,
        categoryId: null,
        accountFromId: "acc-sber",
        accountToId: null,
        goalId: null,
        comment: "Игорь за билеты",
        status: "confirmed",
      },
      {
        id: "tx-lent-repay",
        occurredAt: "2026-12-05T12:00:00Z",
        type: "debt_received_back",
        amountMinor: 200000,
        categoryId: null,
        accountFromId: "acc-sber",
        accountToId: null,
        goalId: null,
        comment: "Игорь за билеты часть",
        status: "confirmed",
      },
      {
        id: "tx-lent-empty-comment",
        occurredAt: "2026-12-06T12:00:00Z",
        type: "debt_given",
        amountMinor: 100000,
        categoryId: null,
        accountFromId: "acc-sber",
        accountToId: null,
        goalId: null,
        comment: "",
        status: "confirmed",
      },
    ];

    const ledger = computeDebtsLedger([], unlinkedTxs, "2026-12-10");
    expect(ledger.rows).toHaveLength(2);
    expect(ledger.totalLentRemainingMinor).toBe(400000);
    expect(ledger.openCount).toBe(2);

    const igor = ledger.rows.find((r) => r.sourceTransactionId === "tx-lent-1")!;
    expect(igor.isFromTransaction).toBe(true);
    expect(igor.remainingMinor).toBe(300000);
    expect(igor.repaymentTransactionIds).toEqual(["tx-lent-repay"]);

    const unnamed = ledger.rows.find((r) => r.sourceTransactionId === "tx-lent-empty-comment")!;
    expect(unnamed.isFromTransaction).toBe(true);
    expect(unnamed.counterparty).toBe("");
    expect(unnamed.remainingMinor).toBe(100000);
  });

  it("matches golden multi-currency conversion, roundDivJs, rebasing, and missing-rate vectors", () => {
    const mc = golden.expected.multiCurrency;
    const cfg = mc.config as ExchangeRatesConfig;

    for (const c of mc.conversions) {
      const res = convertMinorAmount(c.amountMinor, c.from, c.to, cfg);
      expect(res.amountMinor).toBe(c.expectedMinor);
      expect(res.missingRate).toBe(c.missingRate);
    }

    for (const r of mc.roundDivJsCases) {
      expect(roundDivJs(BigInt(r.numerator), BigInt(r.denominator)).toString()).toBe(r.expected);
    }

    expect(resolveEffectiveRateMicro("USD", "RUB", cfg)).toBe(90_000_000);
    expect(resolveEffectiveRateMicro("GBP", "RUB", cfg)).toBeNull();

    const rebased = rebaseExchangeRates(cfg, "USD");
    expect(rebased.baseCurrency).toBe("USD");
    expect(rebased.ratesMicro.RUB).toBe(mc.rebaseToUsd.expectedRubRateMicro);
    expect(rebased.ratesMicro.EUR).toBe(mc.rebaseToUsd.expectedEurRateMicro);

    expect(parseRateToMicro("92,50")).toBe(92_500_000);
    expect(parseRateToMicro("0.185")).toBe(185_000);
    expect(parseRateToMicro("abc")).toBeNull();
    expect(formatRateFromMicro(92_500_000)).toBe("92.5");
    expect(formatRateFromMicro(185_000)).toBe("0.185");

    const multiAccounts: Account[] = [
      { id: "a-rub", name: "RUB", type: "debit", currency: "RUB", initialBalanceMinor: 1000000, creditLimitMinor: 0, isActive: true },
      { id: "a-usd", name: "USD", type: "debit", currency: "USD", initialBalanceMinor: 10000, creditLimitMinor: 0, isActive: true },
      { id: "a-gbp", name: "GBP", type: "debit", currency: "GBP", initialBalanceMinor: 5000, creditLimitMinor: 0, isActive: true },
    ];
    const native = computeAllAccountBalances(multiAccounts, []);
    const conv = convertAccountBalancesToBase(multiAccounts, native, "RUB", cfg);
    expect(conv.convertedBalances["a-rub"]).toBe(1000000);
    expect(conv.convertedBalances["a-usd"]).toBe(900000);
    expect(conv.convertedBalances["a-gbp"]).toBe(0);
    expect(conv.missingCurrencies).toEqual(["GBP"]);
    expect(computeNetWorth(conv.convertedAccounts, conv.convertedBalances, 0)).toBe(1900000);

    const txConv = convertTransactionsToBase(
      [
        {
          id: "tx-usd",
          occurredAt: "2026-12-01T10:00:00Z",
          type: "expense",
          amountMinor: 2000,
          categoryId: null,
          accountFromId: "a-usd",
          accountToId: null,
          goalId: null,
          comment: "USD coffee",
          status: "confirmed",
        },
      ],
      multiAccounts,
      "RUB",
      cfg,
    );
    expect(txConv.convertedTransactions[0]?.amountMinor).toBe(180000);
    expect(txConv.missingCurrencies).toEqual([]);
  });

  it("matches golden receipt split math, fallback, validation, and FX residual reconciliation", () => {
    const sp = golden.expected.transactionSplits;
    const cfg = golden.expected.multiCurrency.config as ExchangeRatesConfig;

    const accounts: Account[] = [
      { id: "acc-sp", name: "Main", type: "debit", currency: "RUB", initialBalanceMinor: sp.accountInitialMinor, creditLimitMinor: 0, isActive: true },
      { id: "acc-eur", name: "EUR", type: "debit", currency: "EUR", initialBalanceMinor: 50000, creditLimitMinor: 0, isActive: true },
    ];
    const categories: Category[] = [
      { id: "cat-a", name: "Groceries", kind: "expense", isPassive: false, monthlyLimitMinor: null },
      { id: "cat-b", name: "Household", kind: "expense", isPassive: false, monthlyLimitMinor: null },
    ];
    const txs: Transaction[] = [
      {
        id: "tx-exp-split",
        occurredAt: "2026-12-05T12:00:00Z",
        type: "expense",
        amountMinor: sp.expenseTx.amountMinor,
        categoryId: null,
        accountFromId: "acc-sp",
        accountToId: null,
        goalId: null,
        comment: "Supermarket",
        status: "confirmed",
        splits: [
          { id: "s1", transactionId: "tx-exp-split", categoryId: "cat-a", amountMinor: sp.expenseTx.splitA },
          { id: "s2", transactionId: "tx-exp-split", categoryId: "cat-b", amountMinor: sp.expenseTx.splitB },
          { id: "s-del", transactionId: "tx-exp-split", categoryId: "cat-a", amountMinor: 9999, deletedAt: "2026-12-05T12:01:00Z" },
        ],
      },
      {
        id: "tx-comp-split",
        occurredAt: "2026-12-06T12:00:00Z",
        type: "compensation",
        amountMinor: sp.compensationTx.amountMinor,
        categoryId: null,
        accountFromId: "acc-sp",
        accountToId: null,
        goalId: null,
        comment: "Partial refund",
        status: "confirmed",
        splits: [
          { id: "s3", transactionId: "tx-comp-split", categoryId: "cat-a", amountMinor: sp.compensationTx.splitA },
          { id: "s4", transactionId: "tx-comp-split", categoryId: "cat-b", amountMinor: sp.compensationTx.splitB },
        ],
      },
      {
        id: "tx-all-deleted-splits",
        occurredAt: "2026-12-07T12:00:00Z",
        type: "expense",
        amountMinor: 1000,
        categoryId: "cat-a",
        accountFromId: "acc-sp",
        accountToId: null,
        goalId: null,
        comment: "Unsplit fallback",
        status: "confirmed",
        splits: [
          { id: "s-gone-1", transactionId: "tx-all-deleted-splits", categoryId: "cat-b", amountMinor: 1000, deletedAt: "2026-12-07T12:01:00Z" },
        ],
      },
    ];

    const balances = computeAllAccountBalances(accounts, txs);
    expect(balances["acc-sp"]).toBe(sp.expectedAccountBalanceMinor - 1000);

    const breakdown = computeCategoryBreakdown(categories, txs, 2026, 12);
    expect(breakdown.find((c) => c.categoryId === "cat-a")?.netSpentMinor).toBe(sp.expectedNetCatAMinor + 1000);
    expect(breakdown.find((c) => c.categoryId === "cat-b")?.netSpentMinor).toBe(sp.expectedNetCatBMinor);

    const fxRes = convertTransactionsToBase(
      [
        {
          id: "tx-fx-neg",
          occurredAt: "2026-12-01T10:00:00Z",
          type: "expense",
          amountMinor: sp.fxResidualNegative.txAmountMinor,
          categoryId: null,
          accountFromId: "acc-eur",
          accountToId: null,
          goalId: null,
          comment: "FX neg",
          status: "confirmed",
          splits: sp.fxResidualNegative.splits.map((amt, i) => ({
            id: `fn-${i}`,
            transactionId: "tx-fx-neg",
            categoryId: i === 0 ? "cat-a" : "cat-b",
            amountMinor: amt,
          })),
        },
        {
          id: "tx-fx-pos",
          occurredAt: "2026-12-02T10:00:00Z",
          type: "expense",
          amountMinor: sp.fxResidualPositive.txAmountMinor,
          categoryId: null,
          accountFromId: "acc-eur",
          accountToId: null,
          goalId: null,
          comment: "FX pos",
          status: "confirmed",
          splits: sp.fxResidualPositive.splits.map((amt, i) => ({
            id: `fp-${i}`,
            transactionId: "tx-fx-pos",
            categoryId: i === 0 ? "cat-a" : "cat-b",
            amountMinor: amt,
          })),
        },
      ],
      accounts,
      sp.fxResidualNegative.to,
      cfg,
    );
    expect(fxRes.convertedTransactions[0]?.amountMinor).toBe(sp.fxResidualNegative.expectedTxMinor);
    expect(fxRes.convertedTransactions[0]?.splits?.map((s) => s.amountMinor)).toEqual(sp.fxResidualNegative.expectedSplits);
    expect(fxRes.convertedTransactions[1]?.amountMinor).toBe(sp.fxResidualPositive.expectedTxMinor);
    expect(fxRes.convertedTransactions[1]?.splits?.map((s) => s.amountMinor)).toEqual(sp.fxResidualPositive.expectedSplits);

    expect(validateTransactionSplits("expense", 50000, []).valid).toBe(true);
    expect(validateTransactionSplits("expense", 50000, [{ amountMinor: 30000 }, { amountMinor: 20000 }]).valid).toBe(true);
    expect(validateTransactionSplits("transfer", 50000, [{ amountMinor: 30000 }, { amountMinor: 20000 }]).reason).toBe("unsupported_type");
    expect(validateTransactionSplits("expense", 50000, [{ amountMinor: 50000 }]).reason).toBe("too_few_splits");
    expect(validateTransactionSplits("expense", 50000, [{ amountMinor: 50000 }, { amountMinor: 0 }]).reason).toBe("non_positive_amount");
    expect(validateTransactionSplits("expense", 50000, [{ amountMinor: 30000 }, { amountMinor: 10000 }]).reason).toBe("sum_mismatch");

    const wrapped = computeYearlyWrapped({
      year: 2026,
      accounts,
      categories,
      transactions: txs,
      debts: [],
      currentNetWorthMinor: balances["acc-sp"] ?? 0,
    });
    expect(wrapped.topPurchase?.categoryName).toBe("Groceries");
  });
});
