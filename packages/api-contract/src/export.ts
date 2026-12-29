import {
  AccentPaletteSchema,
  CurrencyCodeSchema,
  IsoDateTimeSchema,
  LocaleSchema,
  ThemeSchema,
  TransactionStatusSchema,
  TransactionTypeSchema,
  WrappedSettingsSchema,
  z,
} from "./common";
import {
  AccountSchema,
  CategorySchema,
  DebtSchema,
  GoalSchema,
  GoalTransferSchema,
  RecurringPaymentMarkSchema,
  RecurringPaymentSchema,
  SavingsRuleSchema,
  TransactionSchema,
  TransactionSplitSchema,
} from "./entities";
import { SyncEntityNameSchema } from "./sync";

export const ExportJsonQuerySchema = z.object({
  include_deleted: z
    .enum(["true", "false"])
    .optional()
    .openapi({ param: { name: "include_deleted", in: "query" } }),
});
export type ExportJsonQuery = z.infer<typeof ExportJsonQuerySchema>;

export const ExportProfileSnapshotSchema = z
  .object({
    display_name: z.string(),
    locale: LocaleSchema,
    base_currency: CurrencyCodeSchema,
    theme: ThemeSchema,
    accent: AccentPaletteSchema,
    privacy_blur_default: z.boolean(),
    wrapped_settings: WrappedSettingsSchema,
  })
  .openapi("ExportProfileSnapshot");
export type ExportProfileSnapshot = z.infer<typeof ExportProfileSnapshotSchema>;

export const ExportJsonResponseSchema = z
  .object({
    schema_version: z.literal("1.0"),
    exported_at: IsoDateTimeSchema,
    profile: ExportProfileSnapshotSchema,
    accounts: z.array(AccountSchema),
    savings_rules: z.array(SavingsRuleSchema),
    categories: z.array(CategorySchema),
    goals: z.array(GoalSchema),
    goal_transfers: z.array(GoalTransferSchema),
    recurring_payments: z.array(RecurringPaymentSchema),
    recurring_payment_marks: z.array(RecurringPaymentMarkSchema),
    debts: z.array(DebtSchema),
    transactions: z.array(TransactionSchema),
    transaction_splits: z.array(TransactionSplitSchema).default([]),
  })
  .openapi("ExportJsonResponse");
export type ExportJsonResponse = z.infer<typeof ExportJsonResponseSchema>;

export const ExportCsvQuerySchema = z.object({
  from: IsoDateTimeSchema.optional().openapi({ param: { name: "from", in: "query" } }),
  to: IsoDateTimeSchema.optional().openapi({ param: { name: "to", in: "query" } }),
  account_id: z.uuid().optional().openapi({ param: { name: "account_id", in: "query" } }),
  category_id: z.uuid().optional().openapi({ param: { name: "category_id", in: "query" } }),
  type: TransactionTypeSchema.optional().openapi({ param: { name: "type", in: "query" } }),
  status: TransactionStatusSchema.optional().openapi({ param: { name: "status", in: "query" } }),
});
export type ExportCsvQuery = z.infer<typeof ExportCsvQuerySchema>;

export const BackupConflictStrategySchema = z
  .enum(["skip_existing", "prefer_newer", "overwrite_existing"])
  .openapi("BackupConflictStrategy");
export type BackupConflictStrategy = z.infer<typeof BackupConflictStrategySchema>;

export const BackupEntitySummarySchema = z
  .object({
    in_backup: z.int().nonnegative(),
    to_create: z.int().nonnegative(),
    to_update: z.int().nonnegative(),
    unchanged: z.int().nonnegative(),
    conflicts_skipped: z.int().nonnegative(),
    duplicates_skipped: z.int().nonnegative(),
  })
  .openapi("BackupEntitySummary");
export type BackupEntitySummary = z.infer<typeof BackupEntitySummarySchema>;

export const BackupSummaryTotalsSchema = z
  .object({
    total_in_backup: z.int().nonnegative(),
    to_create: z.int().nonnegative(),
    to_update: z.int().nonnegative(),
    unchanged: z.int().nonnegative(),
    conflicts_skipped: z.int().nonnegative(),
    duplicates_skipped: z.int().nonnegative(),
    profile_will_update: z.boolean(),
  })
  .openapi("BackupSummaryTotals");
export type BackupSummaryTotals = z.infer<typeof BackupSummaryTotalsSchema>;

export const ImportBackupRequestSchema = z
  .object({
    backup: ExportJsonResponseSchema,
    conflict_strategy: BackupConflictStrategySchema.default("skip_existing"),
    restore_profile: z.boolean().default(false),
    dry_run: z.boolean().default(true),
  })
  .openapi("ImportBackupRequest");
export type ImportBackupRequest = z.infer<typeof ImportBackupRequestSchema>;

export const ImportBackupResponseSchema = z
  .object({
    dry_run: z.boolean(),
    conflict_strategy: BackupConflictStrategySchema,
    schema_version: z.literal("1.0"),
    exported_at: IsoDateTimeSchema,
    can_apply: z.boolean(),
    applied: z.boolean(),
    summary: BackupSummaryTotalsSchema,
    entities: z.record(SyncEntityNameSchema, BackupEntitySummarySchema),
    warnings: z.array(z.string()),
    errors: z.array(z.string()),
  })
  .openapi("ImportBackupResponse");
export type ImportBackupResponse = z.infer<typeof ImportBackupResponseSchema>;
