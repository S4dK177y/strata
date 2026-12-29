import {
  IsoDateSchema,
  IsoDateTimeSchema,
  NonNegativeMinorUnitsSchema,
  PositiveMinorUnitsSchema,
  TransactionSourceSchema,
  TransactionStatusSchema,
  TransactionTypeSchema,
  type TransactionStatus,
  type TransactionType,
  z,
} from "./common";
import { DebtSchema, TransactionSchema } from "./entities";

const SPLITTABLE_API_TYPES = new Set<TransactionType>([
  "expense",
  "compensation",
  "income",
  "passive_income",
]);

export const TransactionSplitInputSchema = z
  .object({
    id: z.uuid().optional(),
    category_id: z.uuid().nullable().default(null),
    amount_minor: PositiveMinorUnitsSchema,
    comment: z.string().trim().max(500).default(""),
  })
  .openapi("TransactionSplitInput");
export type TransactionSplitInput = z.infer<typeof TransactionSplitInputSchema>;

export function validateTransactionSplitsDomainRules(
  val: {
    type: TransactionType;
    amount_minor: number;
    splits?: ReadonlyArray<{ amount_minor: number }>;
  },
  ctx: z.RefinementCtx
): void {
  if (!val.splits || val.splits.length === 0) return;
  if (!SPLITTABLE_API_TYPES.has(val.type)) {
    ctx.addIssue({
      code: "custom",
      message: "Splits are supported only for expense, compensation, income, and passive_income",
      path: ["splits"],
    });
    return;
  }
  if (val.splits.length < 2) {
    ctx.addIssue({
      code: "custom",
      message: "At least 2 split lines are required when splitting a transaction",
      path: ["splits"],
    });
    return;
  }
  if (val.splits.length > 20) {
    ctx.addIssue({
      code: "custom",
      message: "At most 20 split lines are allowed",
      path: ["splits"],
    });
    return;
  }
  const sum = val.splits.reduce((acc, s) => acc + s.amount_minor, 0);
  if (sum !== val.amount_minor) {
    ctx.addIssue({
      code: "custom",
      message: `Split amounts sum (${sum}) must equal transaction amount_minor (${val.amount_minor})`,
      path: ["splits"],
    });
  }
}

export function validateTransactionDomainRules(
  val: {
    type: TransactionType;
    status: TransactionStatus;
    account_from_id: string | null;
    account_to_id: string | null;
    amount_minor?: number;
    splits?: ReadonlyArray<{ amount_minor: number }>;
  },
  ctx: z.RefinementCtx
): void {
  if (val.type !== "transfer" && val.account_to_id !== null) {
    ctx.addIssue({
      code: "custom",
      message: "Only transfer transactions may set account_to_id",
      path: ["account_to_id"],
    });
  }

  if (val.status === "confirmed") {
    if (val.type === "transfer") {
      if (!val.account_from_id || !val.account_to_id) {
        ctx.addIssue({
          code: "custom",
          message: "Confirmed transfers require both account_from_id and account_to_id",
          path: ["account_to_id"],
        });
      } else if (val.account_from_id === val.account_to_id) {
        ctx.addIssue({
          code: "custom",
          message: "Transfer source and destination accounts must differ",
          path: ["account_to_id"],
        });
      }
    } else if (!val.account_from_id) {
      ctx.addIssue({
        code: "custom",
        message: "Confirmed transactions require account_from_id",
        path: ["account_from_id"],
      });
    }
  }

  if (val.amount_minor !== undefined && val.splits && val.splits.length > 0) {
    validateTransactionSplitsDomainRules(
      { type: val.type, amount_minor: val.amount_minor, splits: val.splits },
      ctx
    );
  }
}

export const TransactionCreateRequestSchema = z
  .object({
    occurred_at: IsoDateTimeSchema,
    type: TransactionTypeSchema,
    amount_minor: PositiveMinorUnitsSchema,
    category_id: z.uuid().nullable().default(null),
    account_from_id: z.uuid().nullable().default(null),
    account_to_id: z.uuid().nullable().default(null),
    goal_id: z.uuid().nullable().default(null),
    debt_id: z.uuid().nullable().default(null),
    recurring_payment_id: z.uuid().nullable().default(null),
    comment: z.string().trim().max(1000).default(""),
    status: TransactionStatusSchema.default("confirmed"),
    source: TransactionSourceSchema.default("web"),
    external_hash: z.string().trim().min(1).max(255).nullable().default(null),
    splits: z.array(TransactionSplitInputSchema).max(20).optional(),
  })
  .superRefine(validateTransactionDomainRules)
  .openapi("TransactionCreateRequest");
export type TransactionCreateRequest = z.infer<typeof TransactionCreateRequestSchema>;

export const TransactionUpdateRequestSchema = z
  .object({
    occurred_at: IsoDateTimeSchema.optional(),
    type: TransactionTypeSchema.optional(),
    amount_minor: PositiveMinorUnitsSchema.optional(),
    category_id: z.uuid().nullable().optional(),
    account_from_id: z.uuid().nullable().optional(),
    account_to_id: z.uuid().nullable().optional(),
    goal_id: z.uuid().nullable().optional(),
    debt_id: z.uuid().nullable().optional(),
    recurring_payment_id: z.uuid().nullable().optional(),
    comment: z.string().trim().max(1000).optional(),
    status: TransactionStatusSchema.optional(),
    external_hash: z.string().trim().min(1).max(255).nullable().optional(),
    splits: z.array(TransactionSplitInputSchema).max(20).optional(),
  })
  .refine((v) => Object.keys(v).length > 0, {
    message: "At least one field must be provided",
  })
  .openapi("TransactionUpdateRequest");
export type TransactionUpdateRequest = z.infer<typeof TransactionUpdateRequestSchema>;

export const TransactionsListQuerySchema = z.object({
  from: IsoDateTimeSchema.optional().openapi({
    param: { name: "from", in: "query", required: false },
    description: "Inclusive start occurred_at timestamp (ISO-8601)",
  }),
  to: IsoDateTimeSchema.optional().openapi({
    param: { name: "to", in: "query", required: false },
    description: "Inclusive end occurred_at timestamp (ISO-8601)",
  }),
  type: TransactionTypeSchema.optional().openapi({
    param: { name: "type", in: "query", required: false },
  }),
  account_id: z.uuid().optional().openapi({
    param: { name: "account_id", in: "query", required: false },
    description: "Matches either account_from_id or account_to_id",
  }),
  category_id: z.uuid().optional().openapi({
    param: { name: "category_id", in: "query", required: false },
  }),
  goal_id: z.uuid().optional().openapi({
    param: { name: "goal_id", in: "query", required: false },
  }),
  debt_id: z.uuid().optional().openapi({
    param: { name: "debt_id", in: "query", required: false },
  }),
  status: TransactionStatusSchema.optional().openapi({
    param: { name: "status", in: "query", required: false },
  }),
  search: z.string().trim().max(120).optional().openapi({
    param: { name: "search", in: "query", required: false },
    description: "Case-insensitive substring search in comment",
  }),
  limit: z.coerce
    .number()
    .int()
    .min(1)
    .max(200)
    .default(50)
    .openapi({
      param: { name: "limit", in: "query", required: false },
    }),
  offset: z.coerce
    .number()
    .int()
    .min(0)
    .default(0)
    .openapi({
      param: { name: "offset", in: "query", required: false },
    }),
});
export type TransactionsListQuery = z.infer<typeof TransactionsListQuerySchema>;

export const TransactionResponseSchema = z
  .object({
    transaction: TransactionSchema,
  })
  .openapi("TransactionResponse");
export type TransactionResponse = z.infer<typeof TransactionResponseSchema>;

export const TransactionsListResponseSchema = z
  .object({
    transactions: z.array(TransactionSchema),
    total: z.int().nonnegative(),
    has_more: z.boolean(),
  })
  .openapi("TransactionsListResponse");
export type TransactionsListResponse = z.infer<typeof TransactionsListResponseSchema>;

export const DebtTransactionTypeSchema = z
  .enum(["debt_given", "debt_borrowed"])
  .openapi("DebtTransactionType");
export type DebtTransactionType = z.infer<typeof DebtTransactionTypeSchema>;

export const TransactionWithDebtInputSchema = z
  .object({
    counterparty: z.string().trim().min(1).max(120),
    opened_at: IsoDateSchema.optional(),
    due_date: IsoDateSchema.nullable().default(null),
    manual_repaid_minor: NonNegativeMinorUnitsSchema.default(0),
    comment: z.string().trim().max(1000).optional(),
  })
  .openapi("TransactionWithDebtInput");
export type TransactionWithDebtInput = z.infer<typeof TransactionWithDebtInputSchema>;

export const TransactionWithDebtCreateRequestSchema = z
  .object({
    transaction_id: z.uuid().optional(),
    debt_id: z.uuid().optional(),
    occurred_at: IsoDateTimeSchema,
    type: DebtTransactionTypeSchema,
    amount_minor: PositiveMinorUnitsSchema,
    category_id: z.uuid().nullable().default(null),
    account_from_id: z.uuid().nullable().default(null),
    goal_id: z.uuid().nullable().default(null),
    recurring_payment_id: z.uuid().nullable().default(null),
    comment: z.string().trim().max(1000).default(""),
    status: TransactionStatusSchema.default("confirmed"),
    source: TransactionSourceSchema.default("web"),
    external_hash: z.string().trim().min(1).max(255).nullable().default(null),
    debt: TransactionWithDebtInputSchema,
  })
  .superRefine((val, ctx) => {
    validateTransactionDomainRules(
      {
        type: val.type,
        status: val.status,
        account_from_id: val.account_from_id,
        account_to_id: null,
      },
      ctx
    );
    if (val.debt.manual_repaid_minor > val.amount_minor) {
      ctx.addIssue({
        code: "custom",
        message: "manual_repaid_minor cannot exceed amount_minor",
        path: ["debt", "manual_repaid_minor"],
      });
    }
  })
  .openapi("TransactionWithDebtCreateRequest");
export type TransactionWithDebtCreateRequest = z.infer<
  typeof TransactionWithDebtCreateRequestSchema
>;

export const TransactionWithDebtResponseSchema = z
  .object({
    debt: DebtSchema,
    transaction: TransactionSchema,
    idempotent_replay: z.boolean().default(false),
  })
  .openapi("TransactionWithDebtResponse");
export type TransactionWithDebtResponse = z.infer<typeof TransactionWithDebtResponseSchema>;

export const TransactionBulkUpdateSchema = z
  .object({
    action: z.literal("update"),
    ids: z.array(z.uuid()).min(1).max(200),
    category_id: z.uuid().nullable().optional(),
    account_from_id: z.uuid().optional(),
    status: TransactionStatusSchema.optional(),
  })
  .refine(
    (v) =>
      v.category_id !== undefined || v.account_from_id !== undefined || v.status !== undefined,
    { message: "At least one update field (category_id, account_from_id, status) is required" }
  );

export const TransactionBulkDeleteSchema = z.object({
  action: z.literal("delete"),
  ids: z.array(z.uuid()).min(1).max(200),
});

export const TransactionBulkRestoreSchema = z.object({
  action: z.literal("restore"),
  ids: z.array(z.uuid()).min(1).max(200),
});

export const TransactionBulkRequestSchema = z
  .discriminatedUnion("action", [
    TransactionBulkUpdateSchema,
    TransactionBulkDeleteSchema,
    TransactionBulkRestoreSchema,
  ])
  .openapi("TransactionBulkRequest");
export type TransactionBulkRequest = z.infer<typeof TransactionBulkRequestSchema>;

export const TransactionBulkResponseSchema = z
  .object({
    updated_count: z.int().nonnegative(),
    deleted_count: z.int().nonnegative(),
    restored_count: z.int().nonnegative(),
    affected_ids: z.array(z.uuid()),
    skipped_ids: z.array(z.uuid()),
  })
  .openapi("TransactionBulkResponse");
export type TransactionBulkResponse = z.infer<typeof TransactionBulkResponseSchema>;
