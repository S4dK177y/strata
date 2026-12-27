import {
  AccountTypeSchema,
  CurrencyCodeSchema,
  IsoDateSchema,
  MinorUnitsSchema,
  NonNegativeMinorUnitsSchema,
  z,
} from "./common";
import { AccountSchema } from "./entities";

export const AccountsListQuerySchema = z.object({
  active_only: z
    .enum(["true", "false"])
    .optional()
    .openapi({
      param: { name: "active_only", in: "query", required: false },
      description: "Filter to active (non-archived) accounts when true",
    }),
});
export type AccountsListQuery = z.infer<typeof AccountsListQuerySchema>;

export const AccountCreateRequestSchema = z
  .object({
    name: z.string().trim().min(1).max(120),
    type: AccountTypeSchema,
    currency: CurrencyCodeSchema.default("RUB"),
    initial_balance_minor: MinorUnitsSchema.default(0),
    credit_limit_minor: NonNegativeMinorUnitsSchema.default(0),
    bank_name: z.string().trim().max(120).nullable().optional(),
    last4_digits: z
      .string()
      .regex(/^\d{4}$/)
      .nullable()
      .optional(),
    is_active: z.boolean().default(true),
    is_default: z.boolean().default(false),
    credit_payment_due_day: z.int().min(1).max(31).nullable().optional(),
    credit_grace_end_date: IsoDateSchema.nullable().optional(),
    credit_min_payment_minor: NonNegativeMinorUnitsSchema.nullable().optional(),
    sort_order: z.int().optional(),
  })
  .openapi("AccountCreateRequest");
export type AccountCreateRequest = z.infer<typeof AccountCreateRequestSchema>;

export const AccountUpdateRequestSchema = z
  .object({
    name: z.string().trim().min(1).max(120).optional(),
    type: AccountTypeSchema.optional(),
    currency: CurrencyCodeSchema.optional(),
    initial_balance_minor: MinorUnitsSchema.optional(),
    credit_limit_minor: NonNegativeMinorUnitsSchema.optional(),
    bank_name: z.string().trim().max(120).nullable().optional(),
    last4_digits: z
      .string()
      .regex(/^\d{4}$/)
      .nullable()
      .optional(),
    is_active: z.boolean().optional(),
    is_default: z.boolean().optional(),
    credit_payment_due_day: z.int().min(1).max(31).nullable().optional(),
    credit_grace_end_date: IsoDateSchema.nullable().optional(),
    credit_min_payment_minor: NonNegativeMinorUnitsSchema.nullable().optional(),
    sort_order: z.int().optional(),
  })
  .refine((v) => Object.keys(v).length > 0, {
    message: "At least one field must be provided",
  })
  .openapi("AccountUpdateRequest");
export type AccountUpdateRequest = z.infer<typeof AccountUpdateRequestSchema>;

export const AccountReorderRequestSchema = z
  .object({
    ordered_ids: z.array(z.uuid()).min(1).max(200),
  })
  .openapi("AccountReorderRequest");
export type AccountReorderRequest = z.infer<typeof AccountReorderRequestSchema>;

export const AccountReorderResponseSchema = z
  .object({
    accounts: z.array(AccountSchema),
  })
  .openapi("AccountReorderResponse");
export type AccountReorderResponse = z.infer<typeof AccountReorderResponseSchema>;

export const AccountResponseSchema = z
  .object({
    account: AccountSchema,
  })
  .openapi("AccountResponse");
export type AccountResponse = z.infer<typeof AccountResponseSchema>;

export const AccountsListResponseSchema = z
  .object({
    accounts: z.array(AccountSchema),
  })
  .openapi("AccountsListResponse");
export type AccountsListResponse = z.infer<typeof AccountsListResponseSchema>;
