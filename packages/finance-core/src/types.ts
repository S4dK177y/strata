export type AccountType = "debit" | "credit" | "cash" | "savings" | "deposit";

export type TransactionType =
  | "expense"
  | "income"
  | "passive_income"
  | "transfer"
  | "compensation"
  | "transit_in"
  | "transit_out"
  | "debt_given"
  | "debt_received_back"
  | "debt_borrowed"
  | "debt_paid_back";

export type DebtDirection = "lent" | "borrowed";
export type SavingsAccrualType = "daily_balance" | "min_balance";
export type SavingsAutoAccrualMode = "draft" | "confirmed";
export type SafeToSpendCreditMode =
  | "exclude_credit"
  | "deduct_min_payment"
  | "deduct_full_debt";
export type GoalPriority = "high" | "medium" | "low";
export type RecurringCadence = "weekly" | "monthly" | "quarterly" | "yearly";
export type TransactionStatus = "confirmed" | "draft";

export interface Account {
  id: string;
  name: string;
  type: AccountType;
  currency?: string;
  initialBalanceMinor: number;
  creditLimitMinor: number;
  isActive: boolean;
  isDefault?: boolean;
  sortOrder?: number;
  creditPaymentDueDay?: number | null;
  creditGraceEndDate?: string | null; // YYYY-MM-DD
  creditMinPaymentMinor?: number | null;
  deletedAt?: string | null;
}

export interface Category {
  id: string;
  name: string;
  kind: "expense" | "income";
  isPassive: boolean;
  monthlyLimitMinor: number | null;
  deletedAt?: string | null;
}

export interface TransactionSplit {
  id: string;
  transactionId: string;
  categoryId: string | null;
  amountMinor: number; // strictly > 0
  comment?: string;
  deletedAt?: string | null;
}

export interface Transaction {
  id: string;
  occurredAt: string; // YYYY-MM-DD or ISO timestamp
  type: TransactionType;
  amountMinor: number; // strictly > 0
  categoryId: string | null;
  accountFromId: string | null;
  accountToId: string | null;
  goalId: string | null;
  debtId?: string | null;
  recurringPaymentId?: string | null;
  comment: string;
  status: TransactionStatus;
  externalHash?: string | null;
  deletedAt?: string | null;
  splits?: TransactionSplit[];
}

export interface SavingsRule {
  id: string;
  accountId: string;
  accrualType: SavingsAccrualType;
  baseRate: number; // decimal e.g. 0.10 for 10%
  promoRate: number; // decimal e.g. 0.16 for 16%
  promoEndDate: string | null; // YYYY-MM-DD
  capitalization: boolean;
  minBalanceOverrideMinor: number | null;
  autoAccrual?: boolean;
  payoutDay?: number;
  autoAccrualMode?: SavingsAutoAccrualMode;
  payoutAccountId?: string | null;
  lastAccruedPeriod?: string | null; // YYYY-MM
  deletedAt?: string | null;
}

export interface Goal {
  id: string;
  name: string;
  priority: GoalPriority;
  targetAmountMinor: number;
  initialAmountMinor: number;
  monthlyPlanMinor: number;
  storageAccountId: string | null;
  isArchived?: boolean;
  sortOrder?: number;
  deletedAt?: string | null;
}

export interface GoalTransfer {
  id: string;
  fromGoalId: string;
  toGoalId: string;
  amountMinor: number;
  occurredAt: string;
  deletedAt?: string | null;
}

export interface Debt {
  id: string;
  direction: DebtDirection;
  counterparty: string;
  amountMinor: number;
  manualRepaidMinor: number;
  openedAt: string; // YYYY-MM-DD
  dueDate?: string | null; // YYYY-MM-DD
  comment?: string;
  deletedAt?: string | null;
}

export interface RecurringPayment {
  id: string;
  name: string;
  categoryId: string | null;
  accountId: string | null;
  amountMinor: number;
  dayOfMonth: number;
  cadence: RecurringCadence;
  matchKeyword: string | null;
  isActive: boolean;
  deletedAt?: string | null;
}

export interface RecurringPaymentMark {
  id: string;
  recurringPaymentId: string;
  periodKey: string; // YYYY-MM
  markedAt: string;
  deletedAt?: string | null;
}

export interface ExchangeRatesConfig {
  baseCurrency: string;
  ratesMicro: Record<string, number>;
  manualOverridesMicro: Record<string, number>;
  updatedAt?: string | null;
  source?: string | null;
}

export interface WrappedSettings {
  coffeePriceMinor: number;
  shawarmaPriceMinor: number;
  subscriptionAvgMinor: number;
  workHoursPerMonth: number;
  promoWarningDays: number;
  safeToSpendCreditMode?: SafeToSpendCreditMode;
  exchangeRates?: ExchangeRatesConfig;
}
