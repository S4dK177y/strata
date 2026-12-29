import {
  convertAccountBalancesToBase,
  convertTransactionsToBase,
  type CurrencyConversionOptions,
} from "./currency";
import type {
  Account,
  Category,
  Debt,
  SafeToSpendCreditMode,
  Transaction,
  TransactionType,
} from "./types";

export const SPLITTABLE_TRANSACTION_TYPES: ReadonlySet<TransactionType> = new Set<TransactionType>([
  "expense",
  "compensation",
  "income",
  "passive_income",
]);

export const MAX_TRANSACTION_SPLITS = 20;

export type SplitValidationReason =
  | "unsupported_type"
  | "too_few_splits"
  | "too_many_splits"
  | "non_positive_amount"
  | "sum_mismatch";

export interface SplitValidationResult {
  valid: boolean;
  reason?: SplitValidationReason;
  sumMinor: number;
}

export function validateTransactionSplits(
  type: TransactionType,
  amountMinor: number,
  splits: ReadonlyArray<{ amountMinor: number; deletedAt?: string | null }>,
): SplitValidationResult {
  const active = splits.filter((s) => !s.deletedAt);
  if (active.length === 0) {
    return { valid: true, sumMinor: 0 };
  }
  if (!SPLITTABLE_TRANSACTION_TYPES.has(type)) {
    return { valid: false, reason: "unsupported_type", sumMinor: 0 };
  }
  if (active.length < 2) {
    return {
      valid: false,
      reason: "too_few_splits",
      sumMinor: active.reduce((acc, s) => acc + (Number.isFinite(s.amountMinor) ? Math.trunc(s.amountMinor) : 0), 0),
    };
  }
  if (active.length > MAX_TRANSACTION_SPLITS) {
    return {
      valid: false,
      reason: "too_many_splits",
      sumMinor: active.reduce((acc, s) => acc + (Number.isFinite(s.amountMinor) ? Math.trunc(s.amountMinor) : 0), 0),
    };
  }

  let sumMinor = 0;
  for (const s of active) {
    if (!Number.isInteger(s.amountMinor) || s.amountMinor <= 0) {
      return { valid: false, reason: "non_positive_amount", sumMinor };
    }
    sumMinor += s.amountMinor;
  }

  if (sumMinor !== Math.trunc(amountMinor)) {
    return { valid: false, reason: "sum_mismatch", sumMinor };
  }

  return { valid: true, sumMinor };
}

export function isConfirmedActiveTx(tx: Transaction): boolean {
  return !tx.deletedAt && tx.status === "confirmed";
}

export function extractYearMonth(occurredAt: string): { year: number; month: number; dateStr: string } {
  const dateStr = occurredAt.slice(0, 10);
  const parts = dateStr.split("-");
  const year = Number(parts[0] ?? 0);
  const month = Number(parts[1] ?? 0);
  return { year, month, dateStr };
}

export function computeAccountBalance(account: Account, transactions: Transaction[]): number {
  let balance = account.initialBalanceMinor;

  for (const tx of transactions) {
    if (!isConfirmedActiveTx(tx)) continue;

    if (tx.accountFromId === account.id) {
      switch (tx.type) {
        case "income":
        case "passive_income":
        case "compensation":
        case "transit_in":
        case "debt_received_back":
        case "debt_borrowed":
          balance += tx.amountMinor;
          break;
        case "expense":
        case "transfer":
        case "transit_out":
        case "debt_given":
        case "debt_paid_back":
          balance -= tx.amountMinor;
          break;
      }
    }

    if (tx.type === "transfer" && tx.accountToId === account.id) {
      balance += tx.amountMinor;
    }
  }

  return balance;
}

export function computeAllAccountBalances(
  accounts: Account[],
  transactions: Transaction[],
): Record<string, number> {
  const result: Record<string, number> = {};
  for (const acc of accounts) {
    if (acc.deletedAt) continue;
    result[acc.id] = computeAccountBalance(acc, transactions);
  }
  return result;
}

export function computeCreditCardDebt(
  accounts: Account[],
  balances: Record<string, number>,
): number {
  let creditSum = 0;
  for (const acc of accounts) {
    if (acc.deletedAt || acc.type !== "credit") continue;
    creditSum += balances[acc.id] ?? 0;
  }
  return Math.max(0, -creditSum);
}

export function computeCreditCardAvailable(account: Account, currentBalanceMinor: number): number {
  return Math.max(0, account.creditLimitMinor + currentBalanceMinor);
}

export function computeNetWorth(
  accounts: Account[],
  balances: Record<string, number>,
  totalBorrowedRemainingMinor: number,
): number {
  let sumAccounts = 0;
  for (const acc of accounts) {
    if (acc.deletedAt) continue;
    sumAccounts += balances[acc.id] ?? 0;
  }
  return sumAccounts - totalBorrowedRemainingMinor;
}

export type CreditCoverageStatus =
  | "no_debt"
  | "covered_liquid"
  | "covered_with_savings"
  | "shortfall";

export interface CreditCardSummary {
  hasCreditCards: boolean;
  totalLimitMinor: number;
  totalAvailableMinor: number;
  totalDebtMinor: number;
  totalMinPaymentMinor: number;
  liquidMinor: number;
  savingsMinor: number;
  totalOwnBufferMinor: number;
  shortfallMinor: number;
  coverageStatus: CreditCoverageStatus;
  nextDueDate: string | null; // YYYY-MM-DD
  daysUntilDue: number | null;
}

function daysInCalendarMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

function parseIsoDayParts(dateStr: string): { year: number; month: number; day: number } {
  const clean = dateStr.slice(0, 10);
  const parts = clean.split("-").map(Number);
  return {
    year: parts[0] ?? 1970,
    month: parts[1] ?? 1,
    day: parts[2] ?? 1,
  };
}

function diffUtcCalendarDays(targetDate: string, asOfDate: string): number {
  const t = parseIsoDayParts(targetDate);
  const a = parseIsoDayParts(asOfDate);
  const msPerDay = 86_400_000;
  return Math.round(
    (Date.UTC(t.year, t.month - 1, t.day) - Date.UTC(a.year, a.month - 1, a.day)) / msPerDay,
  );
}

function formatDateYmd(year: number, month: number, day: number): string {
  return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

export function computeCreditCardSummary(
  accounts: Account[],
  balances: Record<string, number>,
  asOfDate: string,
): CreditCardSummary {
  const activeAccounts = accounts.filter((a) => !a.deletedAt && a.isActive);
  const creditAccounts = activeAccounts.filter((a) => a.type === "credit");

  let liquidMinor = 0;
  let savingsMinor = 0;
  for (const acc of activeAccounts) {
    const bal = balances[acc.id] ?? acc.initialBalanceMinor;
    if (acc.type === "debit" || acc.type === "cash") liquidMinor += bal;
    else if (acc.type === "savings" || acc.type === "deposit") savingsMinor += bal;
  }

  let totalLimitMinor = 0;
  let totalAvailableMinor = 0;
  let totalDebtMinor = 0;
  let totalMinPaymentMinor = 0;

  const cardsWithDebt: Array<{ acc: Account; debtMinor: number }> = [];
  for (const acc of creditAccounts) {
    const bal = balances[acc.id] ?? acc.initialBalanceMinor;
    const debt = Math.max(0, -bal);
    totalLimitMinor += Math.max(0, acc.creditLimitMinor);
    totalAvailableMinor += computeCreditCardAvailable(acc, bal);
    totalDebtMinor += debt;
    if (debt > 0) {
      totalMinPaymentMinor += Math.min(debt, Math.max(0, acc.creditMinPaymentMinor ?? 0));
      cardsWithDebt.push({ acc, debtMinor: debt });
    }
  }

  const positiveLiquid = Math.max(0, liquidMinor);
  const positiveSavings = Math.max(0, savingsMinor);
  const totalOwnBufferMinor = positiveLiquid + positiveSavings;
  const shortfallMinor = Math.max(0, totalDebtMinor - totalOwnBufferMinor);

  let coverageStatus: CreditCoverageStatus;
  if (totalDebtMinor <= 0) {
    coverageStatus = "no_debt";
  } else if (positiveLiquid >= totalDebtMinor) {
    coverageStatus = "covered_liquid";
  } else if (totalOwnBufferMinor >= totalDebtMinor) {
    coverageStatus = "covered_with_savings";
  } else {
    coverageStatus = "shortfall";
  }

  const dueCandidates = cardsWithDebt.length > 0
    ? cardsWithDebt.map((c) => ({ acc: c.acc, hasDebt: true }))
    : creditAccounts.map((acc) => ({ acc, hasDebt: false }));

  const asOf = parseIsoDayParts(asOfDate);
  let nextDueDate: string | null = null;
  let daysUntilDue: number | null = null;

  for (const candidate of dueCandidates) {
    const { acc, hasDebt } = candidate;
    let cardDue: string | null = null;

    if (acc.creditGraceEndDate) {
      const graceDiff = diffUtcCalendarDays(acc.creditGraceEndDate, asOfDate);
      if (graceDiff >= 0 || (hasDebt && graceDiff >= -30)) {
        cardDue = acc.creditGraceEndDate.slice(0, 10);
      }
    }

    if (!cardDue && acc.creditPaymentDueDay != null) {
      const dueDay = Math.max(1, Math.min(31, Math.trunc(acc.creditPaymentDueDay)));
      const currentMonthClamped = Math.min(dueDay, daysInCalendarMonth(asOf.year, asOf.month));
      if (currentMonthClamped >= asOf.day) {
        cardDue = formatDateYmd(asOf.year, asOf.month, currentMonthClamped);
      } else {
        const nextMonth = asOf.month === 12 ? 1 : asOf.month + 1;
        const nextYear = asOf.month === 12 ? asOf.year + 1 : asOf.year;
        const nextMonthClamped = Math.min(dueDay, daysInCalendarMonth(nextYear, nextMonth));
        cardDue = formatDateYmd(nextYear, nextMonth, nextMonthClamped);
      }
    }

    if (cardDue && (!nextDueDate || cardDue < nextDueDate)) {
      nextDueDate = cardDue;
      daysUntilDue = diffUtcCalendarDays(cardDue, asOfDate);
    }
  }

  return {
    hasCreditCards: creditAccounts.length > 0,
    totalLimitMinor,
    totalAvailableMinor,
    totalDebtMinor,
    totalMinPaymentMinor,
    liquidMinor,
    savingsMinor,
    totalOwnBufferMinor,
    shortfallMinor,
    coverageStatus,
    nextDueDate,
    daysUntilDue,
  };
}

export function computeSafeToSpend(
  accounts: Account[],
  balances: Record<string, number>,
  unpaidActiveRecurringMinor: number,
  creditMode: SafeToSpendCreditMode = "exclude_credit",
): number {
  let liquidSum = 0;
  for (const acc of accounts) {
    if (acc.deletedAt) continue;
    if (acc.type === "debit" || acc.type === "cash") {
      liquidSum += balances[acc.id] ?? 0;
    }
  }

  if (creditMode === "deduct_full_debt") {
    const creditDebt = computeCreditCardDebt(accounts, balances);
    return liquidSum - unpaidActiveRecurringMinor - creditDebt;
  }

  if (creditMode === "deduct_min_payment") {
    let minPaymentTotal = 0;
    for (const acc of accounts) {
      if (acc.deletedAt || acc.type !== "credit") continue;
      const debt = Math.max(0, -(balances[acc.id] ?? 0));
      if (debt > 0) {
        minPaymentTotal += Math.min(debt, Math.max(0, acc.creditMinPaymentMinor ?? 0));
      }
    }
    return liquidSum - unpaidActiveRecurringMinor - minPaymentTotal;
  }

  return liquidSum - unpaidActiveRecurringMinor;
}

export interface PeriodSummary {
  activeIncomeMinor: number;
  passiveIncomeMinor: number;
  totalIncomeMinor: number;
  grossExpenseMinor: number;
  compensationMinor: number;
  netExpenseMinor: number;
  netBalanceMinor: number;
  savingsRate: number;
  transactionCount: number;
}

export function computePeriodSummary(
  transactions: Transaction[],
  year: number,
  month: number | null = null,
): PeriodSummary {
  let activeIncomeMinor = 0;
  let passiveIncomeMinor = 0;
  let grossExpenseMinor = 0;
  let compensationMinor = 0;
  let transactionCount = 0;

  for (const tx of transactions) {
    if (!isConfirmedActiveTx(tx)) continue;
    const ym = extractYearMonth(tx.occurredAt);
    if (ym.year !== year) continue;
    if (month !== null && month !== 0 && ym.month !== month) continue;

    transactionCount += 1;
    if (tx.type === "income") activeIncomeMinor += tx.amountMinor;
    else if (tx.type === "passive_income") passiveIncomeMinor += tx.amountMinor;
    else if (tx.type === "expense") grossExpenseMinor += tx.amountMinor;
    else if (tx.type === "compensation") compensationMinor += tx.amountMinor;
  }

  const totalIncomeMinor = activeIncomeMinor + passiveIncomeMinor;
  const netExpenseMinor = Math.max(0, grossExpenseMinor - compensationMinor);
  const netBalanceMinor = totalIncomeMinor - netExpenseMinor;
  const savingsRate = totalIncomeMinor <= 0 ? 0 : netBalanceMinor / totalIncomeMinor;

  return {
    activeIncomeMinor,
    passiveIncomeMinor,
    totalIncomeMinor,
    grossExpenseMinor,
    compensationMinor,
    netExpenseMinor,
    netBalanceMinor,
    savingsRate,
    transactionCount,
  };
}

export interface CategoryBreakdownItem {
  categoryId: string;
  categoryName: string;
  netSpentMinor: number;
  monthlyLimitMinor: number | null;
  periodLimitMinor: number | null;
  share: number;
  isOverLimit: boolean;
}

export function computeCategoryBreakdown(
  categories: Category[],
  transactions: Transaction[],
  year: number,
  month: number | null = null,
): CategoryBreakdownItem[] {
  const expenseCats = categories.filter((c) => !c.deletedAt && c.kind === "expense");
  const grossByCat = new Map<string, number>();
  const compByCat = new Map<string, number>();

  for (const tx of transactions) {
    if (!isConfirmedActiveTx(tx)) continue;
    if (tx.type !== "expense" && tx.type !== "compensation") continue;
    const ym = extractYearMonth(tx.occurredAt);
    if (ym.year !== year) continue;
    if (month !== null && month !== 0 && ym.month !== month) continue;

    const targetMap = tx.type === "expense" ? grossByCat : compByCat;
    const activeSplits = (tx.splits ?? []).filter((s) => !s.deletedAt);
    if (activeSplits.length > 0) {
      for (const split of activeSplits) {
        if (!split.categoryId) continue;
        targetMap.set(split.categoryId, (targetMap.get(split.categoryId) ?? 0) + split.amountMinor);
      }
    } else if (tx.categoryId) {
      targetMap.set(tx.categoryId, (targetMap.get(tx.categoryId) ?? 0) + tx.amountMinor);
    }
  }

  const raw = expenseCats.map((cat) => {
    const netSpentMinor = Math.max(0, (grossByCat.get(cat.id) ?? 0) - (compByCat.get(cat.id) ?? 0));
    const isWholeYear = month === null || month === 0;
    const periodLimitMinor =
      cat.monthlyLimitMinor === null
        ? null
        : isWholeYear
          ? cat.monthlyLimitMinor * 12
          : cat.monthlyLimitMinor;

    return {
      categoryId: cat.id,
      categoryName: cat.name,
      netSpentMinor,
      monthlyLimitMinor: cat.monthlyLimitMinor,
      periodLimitMinor,
      isOverLimit: periodLimitMinor !== null && netSpentMinor > periodLimitMinor,
    };
  });

  const totalNet = raw.reduce((acc, item) => acc + item.netSpentMinor, 0);

  return raw.map((item) => ({
    ...item,
    share: totalNet <= 0 ? 0 : item.netSpentMinor / totalNet,
  }));
}

export interface MonthlySeriesPoint {
  month: number; // 1..12
  incomeMinor: number;
  passiveIncomeMinor: number;
  netExpenseMinor: number;
  netBalanceMinor: number;
  savingsRate: number;
  netWorthMinor: number | null;
}

export function computeMonthlySeries(
  accounts: Account[],
  transactions: Transaction[],
  debts: Debt[],
  year: number,
  currencyOptions?: CurrencyConversionOptions,
): MonthlySeriesPoint[] {
  const points: MonthlySeriesPoint[] = [];
  const flowTransactions = currencyOptions
    ? convertTransactionsToBase(
        transactions,
        accounts,
        currencyOptions.baseCurrency,
        currencyOptions.exchangeRates,
      ).convertedTransactions
    : transactions;

  for (let m = 1; m <= 12; m += 1) {
    const summary = computePeriodSummary(flowTransactions, year, m);
    const eomKey = `${year}-${String(m).padStart(2, "0")}-31`;

    let hasAnyTxInMonth = false;
    for (const tx of transactions) {
      if (!isConfirmedActiveTx(tx)) continue;
      const ym = extractYearMonth(tx.occurredAt);
      if (ym.year === year && ym.month === m) {
        hasAnyTxInMonth = true;
        break;
      }
    }

    let netWorthMinor: number | null = null;
    if (hasAnyTxInMonth) {
      const txUpToEom = transactions.filter(
        (tx) => isConfirmedActiveTx(tx) && extractYearMonth(tx.occurredAt).dateStr <= eomKey,
      );
      const balancesEom = computeAllAccountBalances(accounts, txUpToEom);

      const borrowedDebtsUpToEom = debts.filter(
        (d) => !d.deletedAt && d.direction === "borrowed" && d.openedAt.slice(0, 10) <= eomKey,
      );
      let borrowedInitial = 0;
      for (const d of borrowedDebtsUpToEom) {
        borrowedInitial += Math.max(0, d.amountMinor - d.manualRepaidMinor);
      }
      let borrowedRepaidUpToEom = 0;
      for (const tx of txUpToEom) {
        if (tx.type === "debt_paid_back") {
          borrowedRepaidUpToEom += tx.amountMinor;
        }
      }
      const borrowedRemainingEom = Math.max(0, borrowedInitial - borrowedRepaidUpToEom);
      if (currencyOptions) {
        const convEom = convertAccountBalancesToBase(
          accounts,
          balancesEom,
          currencyOptions.baseCurrency,
          currencyOptions.exchangeRates,
        );
        netWorthMinor = computeNetWorth(
          convEom.convertedAccounts,
          convEom.convertedBalances,
          borrowedRemainingEom,
        );
      } else {
        netWorthMinor = computeNetWorth(accounts, balancesEom, borrowedRemainingEom);
      }
    }

    points.push({
      month: m,
      incomeMinor: summary.totalIncomeMinor,
      passiveIncomeMinor: summary.passiveIncomeMinor,
      netExpenseMinor: summary.netExpenseMinor,
      netBalanceMinor: summary.netBalanceMinor,
      savingsRate: summary.savingsRate,
      netWorthMinor,
    });
  }

  return points;
}
