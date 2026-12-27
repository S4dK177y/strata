import {
  IsoDateSchema,
  NonNegativeMinorUnitsSchema,
  PeriodKeySchema,
  RateDecimalSchema,
  SavingsAccrualTypeSchema,
  SavingsAutoAccrualModeSchema,
  z,
} from "./common";
import { SavingsRuleSchema, TransactionSchema } from "./entities";

export const SavingsRuleCreateRequestSchema = z
  .object({
    account_id: z.uuid(),
    accrual_type: SavingsAccrualTypeSchema.default("daily_balance"),
    base_rate: RateDecimalSchema,
    promo_rate: RateDecimalSchema.default(0),
    promo_end_date: IsoDateSchema.nullable().default(null),
    capitalization: z.boolean().default(true),
    min_balance_override_minor: NonNegativeMinorUnitsSchema.nullable().default(null),
    auto_accrual: z.boolean().default(false),
    payout_day: z.int().min(1).max(31).default(1),
    auto_accrual_mode: SavingsAutoAccrualModeSchema.default("draft"),
    payout_account_id: z.uuid().nullable().default(null),
  })
  .superRefine((val, ctx) => {
    if (val.promo_rate > 0 && !val.promo_end_date) {
      ctx.addIssue({
        code: "custom",
        message: "promo_end_date is required when promo_rate > 0",
        path: ["promo_end_date"],
      });
    }
  })
  .openapi("SavingsRuleCreateRequest");
export type SavingsRuleCreateRequest = z.infer<typeof SavingsRuleCreateRequestSchema>;

export const SavingsRuleUpdateRequestSchema = z
  .object({
    accrual_type: SavingsAccrualTypeSchema.optional(),
    base_rate: RateDecimalSchema.optional(),
    promo_rate: RateDecimalSchema.optional(),
    promo_end_date: IsoDateSchema.nullable().optional(),
    capitalization: z.boolean().optional(),
    min_balance_override_minor: NonNegativeMinorUnitsSchema.nullable().optional(),
    auto_accrual: z.boolean().optional(),
    payout_day: z.int().min(1).max(31).optional(),
    auto_accrual_mode: SavingsAutoAccrualModeSchema.optional(),
    payout_account_id: z.uuid().nullable().optional(),
  })
  .refine((v) => Object.keys(v).length > 0, {
    message: "At least one field must be provided",
  })
  .openapi("SavingsRuleUpdateRequest");
export type SavingsRuleUpdateRequest = z.infer<typeof SavingsRuleUpdateRequestSchema>;

export const SavingsAccrualRunRequestSchema = z
  .object({
    rule_id: z.uuid().optional(),
    period_key: PeriodKeySchema.optional(),
    as_of_date: IsoDateSchema.optional(),
  })
  .openapi("SavingsAccrualRunRequest");
export type SavingsAccrualRunRequest = z.infer<typeof SavingsAccrualRunRequestSchema>;

export const SavingsAccrualRunResponseSchema = z
  .object({
    created: z.array(TransactionSchema),
    skipped_count: z.int().nonnegative(),
    evaluated_count: z.int().nonnegative(),
  })
  .openapi("SavingsAccrualRunResponse");
export type SavingsAccrualRunResponse = z.infer<typeof SavingsAccrualRunResponseSchema>;

export const SavingsRuleResponseSchema = z
  .object({
    savings_rule: SavingsRuleSchema,
  })
  .openapi("SavingsRuleResponse");
export type SavingsRuleResponse = z.infer<typeof SavingsRuleResponseSchema>;

export const SavingsRulesListResponseSchema = z
  .object({
    savings_rules: z.array(SavingsRuleSchema),
  })
  .openapi("SavingsRulesListResponse");
export type SavingsRulesListResponse = z.infer<typeof SavingsRulesListResponseSchema>;
