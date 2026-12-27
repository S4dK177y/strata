import { CurrencyCodeSchema, WrappedSettingsSchema, z } from "./common";

export const FinancialTitleKeySchema = z
  .enum([
    "starter",
    "live_once",
    "on_the_edge",
    "builder",
    "money_master",
    "financial_ninja",
  ])
  .openapi("FinancialTitleKey");
export type FinancialTitleKey = z.infer<typeof FinancialTitleKeySchema>;

export const DisciplineRankKeySchema = z
  .enum(["observer", "apprentice", "tracker", "legend"])
  .openapi("DisciplineRankKey");
export type DisciplineRankKey = z.infer<typeof DisciplineRankKeySchema>;

export const CounterpartyStatsSchema = z
  .object({
    counterparty: z.string(),
    count: z.int().nonnegative(),
    totalAmountMinor: z.int().nonnegative(),
    remainingMinor: z.int().nonnegative(),
  })
  .openapi("CounterpartyStats");
export type CounterpartyStats = z.infer<typeof CounterpartyStatsSchema>;

export const YearlyWrappedReportSchema = z
  .object({
    year: z.int().min(2000).max(2100),
    titleKey: FinancialTitleKeySchema,
    totalIncomeMinor: z.int(),
    avgMonthlyIncomeMinor: z.int(),
    netExpenseMinor: z.int(),
    avgMonthlyExpenseMinor: z.int(),
    netBalanceMinor: z.int(),
    positiveMonthsCount: z.int().nonnegative(),
    savingsRate: z.number(),
    transactionCount: z.int().nonnegative(),
    disciplineRankKey: DisciplineRankKeySchema,
    topCategories: z.array(
      z.object({
        categoryId: z.string(),
        categoryName: z.string(),
        netSpentMinor: z.int(),
        shareOfTotalExpense: z.number(),
      })
    ),
    mostProfitableMonth: z
      .object({ month: z.int().min(1).max(12), incomeMinor: z.int() })
      .nullable(),
    highestSpendMonth: z
      .object({ month: z.int().min(1).max(12), netExpenseMinor: z.int() })
      .nullable(),
    mostFrugalMonth: z
      .object({ month: z.int().min(1).max(12), netExpenseMinor: z.int() })
      .nullable(),
    bestBalanceMonth: z
      .object({ month: z.int().min(1).max(12), netBalanceMinor: z.int() })
      .nullable(),
    topPurchase: z
      .object({
        amountMinor: z.int().nonnegative(),
        categoryName: z.string(),
        accountName: z.string(),
        comment: z.string(),
        dateStr: z.string(),
        workHoursCost: z.number().nullable(),
      })
      .nullable(),
    passiveIncomeMinor: z.int(),
    freeCoffeesCount: z.int().nonnegative(),
    freeShawarmasCount: z.int().nonnegative(),
    freeSubscriptionMonths: z.number().nonnegative(),
    favoriteCard: z
      .object({
        accountId: z.string(),
        accountName: z.string(),
        expenseCount: z.int().nonnegative(),
      })
      .nullable(),
    avgExpenseCheckMinor: z.int().nonnegative(),
    costPerDayMinor: z.int().nonnegative(),
    antiFakeFilteredMinor: z.int().nonnegative(),
    autonomyMonths: z.number().nullable(),
    lentHallOfFame: z.object({
      totalLentMinor: z.int().nonnegative(),
      totalReturnedMinor: z.int().nonnegative(),
      returnRate: z.number(),
      totalRemainingMinor: z.int().nonnegative(),
      mostFrequentBorrower: CounterpartyStatsSchema.nullable(),
      biggestBorrower: CounterpartyStatsSchema.nullable(),
      biggestPendingDebtor: CounterpartyStatsSchema.nullable(),
    }),
    borrowedHallOfFame: z.object({
      totalBorrowedMinor: z.int().nonnegative(),
      totalRepaidMinor: z.int().nonnegative(),
      repayRate: z.number(),
      totalRemainingMinor: z.int().nonnegative(),
      mainSavior: CounterpartyStatsSchema.nullable(),
      biggestCreditor: CounterpartyStatsSchema.nullable(),
      biggestPendingCreditor: CounterpartyStatsSchema.nullable(),
    }),
  })
  .openapi("YearlyWrappedReport");
export type YearlyWrappedReportDto = z.infer<typeof YearlyWrappedReportSchema>;

export const WrappedQuerySchema = z.object({
  year: z.coerce
    .number()
    .int()
    .min(2000)
    .max(2100)
    .optional()
    .openapi({
      param: { name: "year", in: "query" },
      example: 2026,
    }),
});
export type WrappedQuery = z.infer<typeof WrappedQuerySchema>;

export const WrappedResponseSchema = z
  .object({
    year: z.int().min(2000).max(2100),
    available_years: z.array(z.int().min(2000).max(2100)),
    currency: CurrencyCodeSchema,
    is_admin_preview: z.boolean(),
    settings: WrappedSettingsSchema,
    report: YearlyWrappedReportSchema,
  })
  .openapi("WrappedResponse");
export type WrappedResponse = z.infer<typeof WrappedResponseSchema>;
