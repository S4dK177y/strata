import { computeAllAccountBalances } from "./balances";
import { convertAccountBalancesToBase, convertMinorAmount } from "./currency";
import { evaluateRecurringPayments, getDaysInMonth, getPeriodKey } from "./recurring";
import { computeSavingsForecast } from "./savings";
import type {
  Account,
  ExchangeRatesConfig,
  RecurringPayment,
  RecurringPaymentMark,
  SavingsRule,
  Transaction,
} from "./types";

export type CashflowForecastHorizon = 30 | 90;

export type CashflowForecastEventKind = "recurring" | "credit_payment" | "savings_interest";

export interface CashflowForecastEvent {
  id: string;
  date: string; // YYYY-MM-DD
  kind: CashflowForecastEventKind;
  title: string;
  amountMinor: number; // positive for inflow, negative for outflow (in baseCurrency)
  accountId: string | null;
  sourceId: string;
  isPartial?: boolean;
}

export interface CashflowForecastPoint {
  dayOffset: number;
  date: string; // YYYY-MM-DD
  deltaMinor: number;
  balanceMinor: number;
  events: CashflowForecastEvent[];
}

export interface CashflowForecastResult {
  horizonDays: CashflowForecastHorizon;
  asOfDate: string;
  endDate: string;
  baseCurrency: string;
  startingLiquidMinor: number;
  endingLiquidMinor: number;
  minBalanceMinor: number;
  minBalanceDate: string;
  totalInflowMinor: number;
  totalOutflowMinor: number; // positive magnitude
  netDeltaMinor: number;
  hasCashGap: boolean;
  firstCashGapDate: string | null;
  cashGapShortfallMinor: number; // positive magnitude when hasCashGap
  missingCurrencies: string[];
  events: CashflowForecastEvent[];
  points: CashflowForecastPoint[];
}

export interface ComputeCashflowForecastParams {
  horizonDays: CashflowForecastHorizon;
  asOfDate: string;
  accounts: Account[];
  transactions: Transaction[];
  recurringPayments: RecurringPayment[];
  recurringMarks: RecurringPaymentMark[];
  savingsRules: SavingsRule[];
  baseCurrency?: string;
  exchangeRates?: ExchangeRatesConfig | null;
  precomputedBalances?: Record<string, number>;
}

const MS_PER_DAY = 86_400_000;

const EVENT_KIND_ORDER: Record<CashflowForecastEventKind, number> = {
  savings_interest: 0,
  recurring: 1,
  credit_payment: 2,
};

function parseDateParts(dateStr: string): { year: number; month: number; day: number; ms: number } {
  const clean = dateStr.slice(0, 10);
  const parts = clean.split("-");
  const year = Number(parts[0] ?? 1970);
  const month = Number(parts[1] ?? 1);
  const day = Number(parts[2] ?? 1);
  return { year, month, day, ms: Date.UTC(year, month - 1, day) };
}

function formatUtcMs(ms: number): string {
  const d = new Date(ms);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function addUtcDays(dateStr: string, days: number): string {
  const { ms } = parseDateParts(dateStr);
  return formatUtcMs(ms + days * MS_PER_DAY);
}

function shiftYearMonth(year: number, month: number, offsetMonths: number): { year: number; month: number } {
  const total = year * 12 + (month - 1) + offsetMonths;
  return {
    year: Math.floor(total / 12),
    month: (total % 12) + 1,
  };
}

function clampDayDate(year: number, month: number, dayOfMonth: number): string {
  const clampedDay = Math.min(Math.max(1, Math.trunc(dayOfMonth)), getDaysInMonth(year, month));
  return `${getPeriodKey(year, month)}-${String(clampedDay).padStart(2, "0")}`;
}

function normalizeCurrency(code: string | null | undefined, fallback: string): string {
  const cleaned = (code ?? "").trim().toUpperCase();
  return cleaned.length > 0 ? cleaned : fallback;
}

export function computeCashflowForecast(
  params: ComputeCashflowForecastParams,
): CashflowForecastResult {
  const {
    horizonDays,
    accounts,
    transactions,
    recurringPayments,
    recurringMarks,
    savingsRules,
    exchangeRates = null,
  } = params;
  const asOfDate = params.asOfDate.slice(0, 10);
  const endDate = addUtcDays(asOfDate, horizonDays);
  const baseCurrency = normalizeCurrency(params.baseCurrency, "RUB");
  const startParts = parseDateParts(asOfDate);
  const currentPeriodKey = getPeriodKey(startParts.year, startParts.month);

  const activeAccounts = accounts.filter((a) => !a.deletedAt && a.isActive);
  const accountById = new Map<string, Account>();
  for (const acc of activeAccounts) {
    accountById.set(acc.id, acc);
  }

  const nativeBalances = params.precomputedBalances ?? computeAllAccountBalances(accounts, transactions);
  const missingCurrencySet = new Set<string>();

  const convertedBalancesResult = exchangeRates
    ? convertAccountBalancesToBase(activeAccounts, nativeBalances, baseCurrency, exchangeRates)
    : null;

  if (convertedBalancesResult) {
    for (const cur of convertedBalancesResult.missingCurrencies) {
      missingCurrencySet.add(cur);
    }
  }

  let startingLiquidMinor = 0;
  for (const acc of activeAccounts) {
    if (acc.type === "credit") continue;
    const accCur = normalizeCurrency(acc.currency, baseCurrency);
    if (convertedBalancesResult) {
      if (convertedBalancesResult.missingAccountIds.includes(acc.id)) continue;
      startingLiquidMinor += convertedBalancesResult.convertedBalances[acc.id] ?? 0;
    } else if (accCur !== baseCurrency) {
      missingCurrencySet.add(accCur);
    } else {
      startingLiquidMinor += nativeBalances[acc.id] ?? 0;
    }
  }

  const convertToBase = (amountMinor: number, accountId: string | null): number | null => {
    if (!accountId) return Math.trunc(amountMinor);
    const acc = accountById.get(accountId);
    if (!acc) return Math.trunc(amountMinor);
    const accCur = normalizeCurrency(acc.currency, baseCurrency);
    if (accCur === baseCurrency) return Math.trunc(amountMinor);
    const conv = convertMinorAmount(amountMinor, accCur, baseCurrency, exchangeRates);
    if (conv.missingRate) {
      missingCurrencySet.add(accCur);
      return null;
    }
    return conv.amountMinor;
  };

  const events: CashflowForecastEvent[] = [];

  // 1. Recurring payments
  const currentRecurringSummary = evaluateRecurringPayments({
    payments: recurringPayments,
    marks: recurringMarks,
    transactions,
    year: startParts.year,
    month: startParts.month,
    asOfDate,
  });
  const currentEvalByPaymentId = new Map(
    currentRecurringSummary.items.map((item) => [item.payment.id, item]),
  );

  for (const payment of recurringPayments) {
    if (payment.deletedAt || !payment.isActive || payment.amountMinor <= 0) continue;
    const currentEval = currentEvalByPaymentId.get(payment.id);

    const pushRecurring = (date: string, amountMinor: number, isPartial: boolean, seq: number) => {
      if (amountMinor <= 0) return;
      const converted = convertToBase(amountMinor, payment.accountId);
      if (converted === null || converted <= 0) return;
      events.push({
        id: `rec:${payment.id}:${date}:${seq}`,
        date,
        kind: "recurring",
        title: payment.name,
        amountMinor: -converted,
        accountId: payment.accountId,
        sourceId: payment.id,
        ...(isPartial ? { isPartial: true } : {}),
      });
    };

    if (payment.cadence === "weekly") {
      let cursor = clampDayDate(startParts.year, startParts.month, payment.dayOfMonth);
      while (cursor < asOfDate) {
        cursor = addUtcDays(cursor, 7);
      }
      let firstInCurrentUsed = false;
      let seq = 0;
      while (cursor <= endDate) {
        const periodKey = cursor.slice(0, 7);
        if (periodKey === currentPeriodKey && currentEval?.isPaid) {
          cursor = addUtcDays(cursor, 7);
          continue;
        }
        const usePartial =
          periodKey === currentPeriodKey && !firstInCurrentUsed && Boolean(currentEval?.isPartial);
        if (periodKey === currentPeriodKey) firstInCurrentUsed = true;
        const amt = usePartial ? (currentEval?.remainingAmountMinor ?? payment.amountMinor) : payment.amountMinor;
        pushRecurring(cursor, amt, usePartial, seq++);
        cursor = addUtcDays(cursor, 7);
      }
      continue;
    }

    const monthStep = payment.cadence === "quarterly" ? 3 : payment.cadence === "yearly" ? 12 : 1;
    const maxOffset = payment.cadence === "yearly" ? 0 : 4;
    for (let m = 0; m <= maxOffset; m += monthStep) {
      const { year, month } = shiftYearMonth(startParts.year, startParts.month, m);
      const date = clampDayDate(year, month, payment.dayOfMonth);
      if (date < asOfDate || date > endDate) continue;
      if (m === 0 && currentEval?.isPaid) continue;
      const usePartial = m === 0 && Boolean(currentEval?.isPartial);
      const amt = usePartial ? (currentEval?.remainingAmountMinor ?? payment.amountMinor) : payment.amountMinor;
      pushRecurring(date, amt, usePartial, m);
    }
  }

  // 2. Credit card payments (grace end full payoff OR monthly minimum payments)
  for (const acc of activeAccounts) {
    if (acc.type !== "credit") continue;
    const nativeBal = nativeBalances[acc.id] ?? 0;
    if (nativeBal >= 0) continue;
    let remainingDebt = -nativeBal;

    const pushCredit = (date: string, rawAmountMinor: number, tag: string) => {
      if (rawAmountMinor <= 0) return;
      const converted = convertToBase(rawAmountMinor, acc.id);
      if (converted === null || converted <= 0) return;
      events.push({
        id: `cc:${acc.id}:${date}:${tag}`,
        date,
        kind: "credit_payment",
        title: acc.name,
        amountMinor: -converted,
        accountId: acc.id,
        sourceId: acc.id,
      });
    };

    const graceDate = acc.creditGraceEndDate?.slice(0, 10) ?? null;
    if (graceDate && graceDate >= asOfDate && graceDate <= endDate) {
      pushCredit(graceDate, remainingDebt, "grace");
      remainingDebt = 0;
    }

    const dueDay = acc.creditPaymentDueDay ?? null;
    if (remainingDebt > 0 && dueDay !== null && dueDay >= 1 && dueDay <= 31) {
      const minPay =
        acc.creditMinPaymentMinor && acc.creditMinPaymentMinor > 0
          ? acc.creditMinPaymentMinor
          : remainingDebt;
      for (let m = 0; m <= 4 && remainingDebt > 0; m += 1) {
        const { year, month } = shiftYearMonth(startParts.year, startParts.month, m);
        const date = clampDayDate(year, month, dueDay);
        if (date < asOfDate || date > endDate) continue;
        const payAmt = Math.min(minPay, remainingDebt);
        pushCredit(date, payAmt, `due-${m}`);
        remainingDebt -= payAmt;
      }
    }
  }

  // 3. Expected savings interest payouts (evaluated at each payout date so promo expiry drops rate)
  for (const rule of savingsRules) {
    if (rule.deletedAt) continue;
    const acc = accountById.get(rule.accountId);
    if (!acc) continue;
    const nativeBal = nativeBalances[acc.id] ?? 0;
    if (nativeBal <= 0) continue;

    const payoutDay = rule.payoutDay ?? 1;
    const targetAccId = rule.payoutAccountId && accountById.has(rule.payoutAccountId)
      ? rule.payoutAccountId
      : acc.id;

    for (let m = 0; m <= 4; m += 1) {
      const { year, month } = shiftYearMonth(startParts.year, startParts.month, m);
      const periodKey = getPeriodKey(year, month);
      const date = clampDayDate(year, month, payoutDay);
      if (date < asOfDate || date > endDate) continue;
      if (m === 0 && rule.lastAccruedPeriod === periodKey) continue;

      const forecast = computeSavingsForecast(rule, nativeBal, date);
      if (forecast.monthlyInterestMinor <= 0) continue;
      const converted = convertToBase(forecast.monthlyInterestMinor, acc.id);
      if (converted === null || converted <= 0) continue;
      events.push({
        id: `sav:${rule.id}:${date}`,
        date,
        kind: "savings_interest",
        title: acc.name,
        amountMinor: converted,
        accountId: targetAccId,
        sourceId: rule.id,
      });
    }
  }

  events.sort((a, b) => {
    const dateDiff = a.date.localeCompare(b.date);
    if (dateDiff !== 0) return dateDiff;
    const kindDiff = EVENT_KIND_ORDER[a.kind] - EVENT_KIND_ORDER[b.kind];
    if (kindDiff !== 0) return kindDiff;
    return a.id.localeCompare(b.id);
  });

  const eventsByDate = new Map<string, CashflowForecastEvent[]>();
  let totalInflowMinor = 0;
  let totalOutflowMinor = 0;
  for (const ev of events) {
    const bucket = eventsByDate.get(ev.date);
    if (bucket) {
      bucket.push(ev);
    } else {
      eventsByDate.set(ev.date, [ev]);
    }
    if (ev.amountMinor >= 0) {
      totalInflowMinor += ev.amountMinor;
    } else {
      totalOutflowMinor += -ev.amountMinor;
    }
  }

  const points: CashflowForecastPoint[] = [];
  let runningBalance = startingLiquidMinor;
  let minBalanceMinor = startingLiquidMinor;
  let minBalanceDate = asOfDate;
  let firstCashGapDate: string | null = null;

  for (let offset = 0; offset <= horizonDays; offset += 1) {
    const date = addUtcDays(asOfDate, offset);
    const dayEvents = eventsByDate.get(date) ?? [];
    let deltaMinor = 0;
    for (const ev of dayEvents) {
      deltaMinor += ev.amountMinor;
    }
    runningBalance += deltaMinor;
    if (runningBalance < minBalanceMinor) {
      minBalanceMinor = runningBalance;
      minBalanceDate = date;
    }
    if (firstCashGapDate === null && runningBalance < 0) {
      firstCashGapDate = date;
    }
    points.push({
      dayOffset: offset,
      date,
      deltaMinor,
      balanceMinor: runningBalance,
      events: dayEvents,
    });
  }

  const hasCashGap = minBalanceMinor < 0;
  return {
    horizonDays,
    asOfDate,
    endDate,
    baseCurrency,
    startingLiquidMinor,
    endingLiquidMinor: runningBalance,
    minBalanceMinor,
    minBalanceDate,
    totalInflowMinor,
    totalOutflowMinor,
    netDeltaMinor: totalInflowMinor - totalOutflowMinor,
    hasCashGap,
    firstCashGapDate,
    cashGapShortfallMinor: hasCashGap ? -minBalanceMinor : 0,
    missingCurrencies: Array.from(missingCurrencySet).sort(),
    events,
    points,
  };
}
