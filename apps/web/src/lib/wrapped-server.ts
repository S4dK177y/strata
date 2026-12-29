import {
  DEFAULT_WRAPPED_SETTINGS,
  computeAllAccountBalances,
  computeDebtsLedger,
  computeNetWorth,
  computeYearlyWrapped,
  extractYearMonth,
  isConfirmedActiveTx,
} from "@strata/finance-core";
import type {
  Account,
  Category,
  Debt,
  Transaction,
  WrappedResponse,
  WrappedSettings,
} from "@strata/api-contract";
import type { AppSupabaseClient } from "@/lib/supabase/server";
import {
  toCoreAccount,
  toCoreCategory,
  toCoreDebt,
  toCoreTransaction,
} from "@/lib/finance-mappers";
import { attachSplitsToTransactions } from "@/lib/transaction-splits-server";

const TRANSACTION_PAGE_SIZE = 1000;

export function mergeWrappedSettings(raw: unknown): WrappedSettings {
  const base: WrappedSettings = {
    coffeePriceMinor: DEFAULT_WRAPPED_SETTINGS.coffeePriceMinor,
    shawarmaPriceMinor: DEFAULT_WRAPPED_SETTINGS.shawarmaPriceMinor,
    subscriptionAvgMinor: DEFAULT_WRAPPED_SETTINGS.subscriptionAvgMinor,
    workHoursPerMonth: DEFAULT_WRAPPED_SETTINGS.workHoursPerMonth,
    promoWarningDays: DEFAULT_WRAPPED_SETTINGS.promoWarningDays,
    safeToSpendCreditMode: "exclude_credit",
  };

  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    return base;
  }

  const obj = raw as Record<string, unknown>;
  const positiveInt = (v: unknown, fallback: number) =>
    typeof v === "number" && Number.isInteger(v) && v > 0 ? v : fallback;
  const nonNegInt = (v: unknown, fallback: number) =>
    typeof v === "number" && Number.isInteger(v) && v >= 0 ? v : fallback;

  const creditMode =
    obj.safeToSpendCreditMode === "deduct_min_payment" ||
    obj.safeToSpendCreditMode === "deduct_full_debt" ||
    obj.safeToSpendCreditMode === "exclude_credit"
      ? obj.safeToSpendCreditMode
      : base.safeToSpendCreditMode;

  return {
    coffeePriceMinor: positiveInt(obj.coffeePriceMinor, base.coffeePriceMinor),
    shawarmaPriceMinor: positiveInt(obj.shawarmaPriceMinor, base.shawarmaPriceMinor),
    subscriptionAvgMinor: positiveInt(obj.subscriptionAvgMinor, base.subscriptionAvgMinor),
    workHoursPerMonth: positiveInt(obj.workHoursPerMonth, base.workHoursPerMonth),
    promoWarningDays: nonNegInt(obj.promoWarningDays, base.promoWarningDays),
    safeToSpendCreditMode: creditMode,
  };
}

export async function loadAllUserTransactions(
  supabase: AppSupabaseClient,
  userId: string
): Promise<{ data: Transaction[]; error: string | null }> {
  const collected: Transaction[] = [];
  let offset = 0;

  while (true) {
    const { data, error } = await supabase
      .from("transactions")
      .select("*")
      .eq("user_id", userId)
      .is("deleted_at", null)
      .order("occurred_at", { ascending: true })
      .order("id", { ascending: true })
      .range(offset, offset + TRANSACTION_PAGE_SIZE - 1);

    if (error) {
      return { data: [], error: error.message };
    }

    const batch = (data ?? []) as Transaction[];
    collected.push(...batch);
    if (batch.length < TRANSACTION_PAGE_SIZE) {
      break;
    }
    offset += TRANSACTION_PAGE_SIZE;
  }

  const hydrated = await attachSplitsToTransactions(supabase, userId, collected);
  return { data: hydrated, error: null };
}

export function buildWrappedResponse(params: {
  year: number;
  currency: string;
  isAdminPreview: boolean;
  rawSettings: unknown;
  accounts: Account[];
  categories: Category[];
  transactions: Transaction[];
  debts: Debt[];
}): WrappedResponse {
  const settings = mergeWrappedSettings(params.rawSettings);
  const coreAccounts = params.accounts.map(toCoreAccount);
  const coreCategories = params.categories.map(toCoreCategory);
  const coreTransactions = params.transactions.map(toCoreTransaction);
  const coreDebts = params.debts.map(toCoreDebt);

  const yearsSet = new Set<number>([params.year]);
  for (const tx of coreTransactions) {
    if (!isConfirmedActiveTx(tx)) continue;
    const { year } = extractYearMonth(tx.occurredAt);
    if (year >= 2000 && year <= 2100) {
      yearsSet.add(year);
    }
  }
  const availableYears = Array.from(yearsSet).sort((a, b) => b - a);

  const accountBalances = computeAllAccountBalances(coreAccounts, coreTransactions);
  const debtLedger = computeDebtsLedger(coreDebts, coreTransactions);
  const currentNetWorthMinor = computeNetWorth(
    coreAccounts,
    accountBalances,
    debtLedger.totalBorrowedRemainingMinor
  );

  const report = computeYearlyWrapped({
    year: params.year,
    accounts: coreAccounts,
    categories: coreCategories,
    transactions: coreTransactions,
    debts: coreDebts,
    currentNetWorthMinor,
    settings,
  });

  return {
    year: params.year,
    available_years: availableYears,
    currency: params.currency,
    is_admin_preview: params.isAdminPreview,
    settings,
    report,
  };
}
