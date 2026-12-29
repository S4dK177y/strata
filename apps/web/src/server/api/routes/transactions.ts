import { createRoute } from "@hono/zod-openapi";
import {
  DeletedEntityResponseSchema,
  EntityIdParamSchema,
  ErrorResponseSchema,
  TransactionBulkRequestSchema,
  TransactionBulkResponseSchema,
  TransactionCreateRequestSchema,
  TransactionResponseSchema,
  TransactionsListQuerySchema,
  TransactionsListResponseSchema,
  TransactionStatusSchema,
  TransactionTypeSchema,
  TransactionUpdateRequestSchema,
  TransactionWithDebtCreateRequestSchema,
  TransactionWithDebtResponseSchema,
  validateTransactionDomainRules,
  validateTransactionSplitsDomainRules,
  z,
  type Debt,
  type Transaction,
  type TransactionSplit,
} from "@strata/api-contract";
import type { Database } from "@/lib/supabase/database.types";
import type { AppSupabaseClient } from "@/lib/supabase/server";
import {
  attachSplitsToTransactions,
  findSplitTxIdsByCategory,
  findSplitTxIdsBySearch,
  serializeTransactionSplitRow,
} from "@/lib/transaction-splits-server";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

type TransactionRow = Database["public"]["Tables"]["transactions"]["Row"];
type DebtRow = Database["public"]["Tables"]["debts"]["Row"];

function serializeDebtJsonRow(row: DebtRow): Debt {
  return {
    id: row.id,
    user_id: row.user_id,
    direction: row.direction as Debt["direction"],
    counterparty: row.counterparty,
    amount_minor: Number(row.amount_minor),
    manual_repaid_minor: Number(row.manual_repaid_minor),
    opened_at: row.opened_at,
    due_date: row.due_date,
    comment: row.comment,
    created_at: row.created_at,
    updated_at: row.updated_at,
    deleted_at: row.deleted_at,
  };
}

function serializeTransactionRow(row: TransactionRow): Transaction {
  return {
    id: row.id,
    user_id: row.user_id,
    occurred_at: row.occurred_at,
    type: row.type as Transaction["type"],
    amount_minor: Number(row.amount_minor),
    category_id: row.category_id,
    account_from_id: row.account_from_id,
    account_to_id: row.account_to_id,
    goal_id: row.goal_id,
    debt_id: row.debt_id,
    recurring_payment_id: row.recurring_payment_id,
    comment: row.comment,
    status: row.status as Transaction["status"],
    source: row.source as Transaction["source"],
    external_hash: row.external_hash,
    created_at: row.created_at,
    updated_at: row.updated_at,
    deleted_at: row.deleted_at,
  };
}

const SPLITTABLE_TX_TYPES = new Set<Transaction["type"]>([
  "expense",
  "compensation",
  "income",
  "passive_income",
]);

const MergedTransactionInvariantSchema = z
  .object({
    type: TransactionTypeSchema,
    status: TransactionStatusSchema,
    account_from_id: z.uuid().nullable(),
    account_to_id: z.uuid().nullable(),
    amount_minor: z.int().positive().optional(),
    splits: z.array(z.object({ amount_minor: z.int().positive() })).optional(),
  })
  .superRefine(validateTransactionDomainRules);

async function verifyCategoryIdsOwned(
  supabase: AppSupabaseClient,
  userId: string,
  categoryIds: ReadonlyArray<string | null | undefined>
): Promise<boolean> {
  const unique = Array.from(
    new Set(categoryIds.filter((id): id is string => Boolean(id)))
  );
  if (unique.length === 0) return true;
  const { data, error } = await supabase
    .from("categories")
    .select("id")
    .eq("user_id", userId)
    .in("id", unique)
    .is("deleted_at", null);
  return !error && (data?.length ?? 0) === unique.length;
}

const bulkTransactionsRoute = createRoute({
  method: "post",
  path: "/transactions/bulk",
  tags: ["Transactions"],
  summary: "Bulk update, soft-delete, or restore multiple transactions",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: TransactionBulkRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Bulk operation result",
      content: { "application/json": { schema: TransactionBulkResponseSchema } },
    },
    400: {
      description: "Validation or reference error",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Bulk operation failed",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

async function verifyReferenceExists(
  supabase: AppSupabaseClient,
  table: "accounts" | "categories" | "goals" | "debts" | "recurring_payments",
  id: string,
  userId: string
): Promise<boolean> {
  const { data, error } = await supabase
    .from(table)
    .select("id")
    .eq("id", id)
    .eq("user_id", userId)
    .is("deleted_at", null)
    .maybeSingle();

  return !error && Boolean(data);
}

async function verifyTransactionReferences(
  supabase: AppSupabaseClient,
  userId: string,
  refs: {
    account_from_id?: string | null;
    account_to_id?: string | null;
    category_id?: string | null;
    goal_id?: string | null;
    debt_id?: string | null;
    recurring_payment_id?: string | null;
  }
): Promise<{ ok: true } | { ok: false; field: string }> {
  const checks: Array<{
    field: string;
    table: "accounts" | "categories" | "goals" | "debts" | "recurring_payments";
    id: string | null | undefined;
  }> = [
    { field: "account_from_id", table: "accounts", id: refs.account_from_id },
    { field: "account_to_id", table: "accounts", id: refs.account_to_id },
    { field: "category_id", table: "categories", id: refs.category_id },
    { field: "goal_id", table: "goals", id: refs.goal_id },
    { field: "debt_id", table: "debts", id: refs.debt_id },
    { field: "recurring_payment_id", table: "recurring_payments", id: refs.recurring_payment_id },
  ];

  const activeChecks = checks.filter((item): item is typeof item & { id: string } =>
    Boolean(item.id)
  );
  if (activeChecks.length === 0) {
    return { ok: true };
  }

  const results = await Promise.all(
    activeChecks.map(async (item) => ({
      field: item.field,
      found: await verifyReferenceExists(supabase, item.table, item.id, userId),
    }))
  );

  const missing = results.find((r) => !r.found);
  return missing ? { ok: false, field: missing.field } : { ok: true };
}

function escapeIlikePattern(raw: string): string {
  return raw.replace(/[\\%_]/g, "\\$&");
}

const listTransactionsRoute = createRoute({
  method: "get",
  path: "/transactions",
  tags: ["Transactions"],
  summary: "List and filter transactions across all 11 types",
  security: AUTH_SECURITY,
  request: {
    query: TransactionsListQuerySchema,
  },
  responses: {
    200: {
      description: "Paginated transactions list",
      content: { "application/json": { schema: TransactionsListResponseSchema } },
    },
    400: {
      description: "Invalid query parameters",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to load transactions",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const createTransactionRoute = createRoute({
  method: "post",
  path: "/transactions",
  tags: ["Transactions"],
  summary: "Create a transaction (any of the 11 domain types)",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: TransactionCreateRequestSchema } },
    },
  },
  responses: {
    201: {
      description: "Transaction created",
      content: { "application/json": { schema: TransactionResponseSchema } },
    },
    400: {
      description: "Validation or reference error",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    409: {
      description: "Duplicate external_hash",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to create transaction",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const createTransactionWithDebtRoute = createRoute({
  method: "post",
  path: "/transactions/with-debt",
  tags: ["Transactions", "Debts"],
  summary: "Atomically create a debt entry together with its debt_given or debt_borrowed transaction",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: TransactionWithDebtCreateRequestSchema } },
    },
  },
  responses: {
    201: {
      description: "Debt and transaction created atomically",
      content: { "application/json": { schema: TransactionWithDebtResponseSchema } },
    },
    200: {
      description: "Idempotent replay of an already-created debt and transaction pair",
      content: { "application/json": { schema: TransactionWithDebtResponseSchema } },
    },
    400: {
      description: "Validation or reference error",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required or access denied",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    409: {
      description: "Duplicate external_hash or conflicting client UUID",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to create debt and transaction atomically",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const updateTransactionRoute = createRoute({
  method: "patch",
  path: "/transactions/{id}",
  tags: ["Transactions"],
  summary: "Update an existing transaction or confirm a draft",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: {
      required: true,
      content: { "application/json": { schema: TransactionUpdateRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Transaction updated",
      content: { "application/json": { schema: TransactionResponseSchema } },
    },
    400: {
      description: "Validation or reference error",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    404: {
      description: "Transaction not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to update transaction",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const deleteTransactionRoute = createRoute({
  method: "delete",
  path: "/transactions/{id}",
  tags: ["Transactions"],
  summary: "Soft-delete a transaction",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
  },
  responses: {
    200: {
      description: "Transaction soft-deleted",
      content: { "application/json": { schema: DeletedEntityResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    404: {
      description: "Transaction not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to delete transaction",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

export function createTransactionsRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/transactions", requireAuth, requireInviteGate);
  router.use("/transactions/*", requireAuth, requireInviteGate);

  router.openapi(listTransactionsRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const query = c.req.valid("query");
    let dbQuery = auth.supabase
      .from("transactions")
      .select("*", { count: "exact" })
      .eq("user_id", auth.userId)
      .is("deleted_at", null);

    if (query.from) dbQuery = dbQuery.gte("occurred_at", query.from);
    if (query.to) dbQuery = dbQuery.lte("occurred_at", query.to);
    if (query.type) dbQuery = dbQuery.eq("type", query.type);
    if (query.status) dbQuery = dbQuery.eq("status", query.status);
    if (query.category_id) {
      const splitTxIds = await findSplitTxIdsByCategory(
        auth.supabase,
        auth.userId,
        query.category_id
      );
      if (splitTxIds.length > 0) {
        dbQuery = dbQuery.or(
          `category_id.eq.${query.category_id},id.in.(${splitTxIds.join(",")})`
        );
      } else {
        dbQuery = dbQuery.eq("category_id", query.category_id);
      }
    }
    if (query.goal_id) dbQuery = dbQuery.eq("goal_id", query.goal_id);
    if (query.debt_id) dbQuery = dbQuery.eq("debt_id", query.debt_id);
    if (query.account_id) {
      dbQuery = dbQuery.or(
        `account_from_id.eq.${query.account_id},account_to_id.eq.${query.account_id}`
      );
    }
    if (query.search && query.search.length > 0) {
      const pattern = escapeIlikePattern(query.search);
      const splitTxIds = await findSplitTxIdsBySearch(auth.supabase, auth.userId, pattern);
      if (splitTxIds.length > 0) {
        const quoted = pattern.replace(/,/g, "");
        dbQuery = dbQuery.or(`comment.ilike.%${quoted}%,id.in.(${splitTxIds.join(",")})`);
      } else {
        dbQuery = dbQuery.ilike("comment", `%${pattern}%`);
      }
    }

    const { data, error, count } = await dbQuery
      .order("occurred_at", { ascending: false })
      .order("created_at", { ascending: false })
      .range(query.offset, query.offset + query.limit - 1);

    if (error) {
      return c.json({ error: "TRANSACTIONS_LOAD_FAILED", message: error.message }, 500);
    }

    const rawRows = (data ?? []).map(serializeTransactionRow);
    const rows = await attachSplitsToTransactions(auth.supabase, auth.userId, rawRows);
    const total = count ?? rows.length;
    const hasMore = query.offset + rows.length < total;

    return c.json(
      {
        transactions: rows,
        total,
        has_more: hasMore,
      },
      200
    );
  });

  router.openapi(createTransactionRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");
    const refCheck = await verifyTransactionReferences(auth.supabase, auth.userId, body);
    if (!refCheck.ok) {
      return c.json(
        {
          error: "INVALID_REFERENCE",
          message: `Referenced ${refCheck.field} was not found`,
        },
        400
      );
    }

    const incomingSplits = body.splits && body.splits.length > 0 ? body.splits : null;
    if (incomingSplits) {
      const splitCatsOk = await verifyCategoryIdsOwned(
        auth.supabase,
        auth.userId,
        incomingSplits.map((s) => s.category_id)
      );
      if (!splitCatsOk) {
        return c.json(
          {
            error: "INVALID_REFERENCE",
            message: "One or more split category_id references were not found",
          },
          400
        );
      }
    }

    const insertRow: Database["public"]["Tables"]["transactions"]["Insert"] = {
      user_id: auth.userId,
      occurred_at: body.occurred_at,
      type: body.type,
      amount_minor: body.amount_minor,
      category_id: incomingSplits ? null : body.category_id,
      account_from_id: body.account_from_id,
      account_to_id: body.account_to_id,
      goal_id: body.goal_id,
      debt_id: body.debt_id,
      recurring_payment_id: body.recurring_payment_id,
      comment: body.comment,
      status: body.status,
      source: body.source,
      external_hash: body.external_hash,
    };

    const { data, error } = await auth.supabase
      .from("transactions")
      .insert(insertRow)
      .select("*")
      .single();

    if (error) {
      if ((error as { code?: string }).code === "23505") {
        return c.json(
          {
            error: "DUPLICATE_TRANSACTION",
            message: "A transaction with this external_hash already exists",
          },
          409
        );
      }
      return c.json({ error: "TRANSACTION_CREATE_FAILED", message: error.message }, 500);
    }

    if (!data) {
      return c.json(
        { error: "TRANSACTION_CREATE_FAILED", message: "Failed to insert transaction" },
        500
      );
    }

    let createdSplits: TransactionSplit[] | undefined;
    if (incomingSplits) {
      const splitRows = incomingSplits.map((s) => ({
        ...(s.id ? { id: s.id } : {}),
        user_id: auth.userId,
        transaction_id: data.id,
        category_id: s.category_id,
        amount_minor: s.amount_minor,
        comment: s.comment,
      }));
      const { data: insertedSplits, error: splitError } = await auth.supabase
        .from("transaction_splits")
        .insert(splitRows)
        .select("*");
      if (splitError || !insertedSplits) {
        await auth.supabase
          .from("transactions")
          .delete()
          .eq("id", data.id)
          .eq("user_id", auth.userId);
        return c.json(
          {
            error: "TRANSACTION_SPLITS_CREATE_FAILED",
            message: splitError?.message ?? "Failed to insert transaction splits",
          },
          500
        );
      }
      createdSplits = insertedSplits.map(serializeTransactionSplitRow);
    }

    const serialized = serializeTransactionRow(data);
    return c.json(
      { transaction: createdSplits ? { ...serialized, splits: createdSplits } : serialized },
      201
    );
  });

  router.openapi(bulkTransactionsRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");
    const uniqueIds = Array.from(new Set(body.ids));
    const nowIso = new Date().toISOString();

    if (body.action === "delete") {
      const { data: targets, error: fetchErr } = await auth.supabase
        .from("transactions")
        .select("id")
        .eq("user_id", auth.userId)
        .in("id", uniqueIds)
        .is("deleted_at", null);
      if (fetchErr) {
        return c.json({ error: "BULK_DELETE_FAILED", message: fetchErr.message }, 500);
      }
      const affectedIds = (targets ?? []).map((r) => r.id);
      const affectedSet = new Set(affectedIds);
      const skippedIds = uniqueIds.filter((id) => !affectedSet.has(id));

      if (affectedIds.length > 0) {
        const { error: delTxErr } = await auth.supabase
          .from("transactions")
          .update({ deleted_at: nowIso })
          .eq("user_id", auth.userId)
          .in("id", affectedIds)
          .is("deleted_at", null);
        if (delTxErr) {
          return c.json({ error: "BULK_DELETE_FAILED", message: delTxErr.message }, 500);
        }
        await auth.supabase
          .from("transaction_splits")
          .update({ deleted_at: nowIso })
          .eq("user_id", auth.userId)
          .in("transaction_id", affectedIds)
          .is("deleted_at", null);
      }

      return c.json(
        {
          updated_count: 0,
          deleted_count: affectedIds.length,
          restored_count: 0,
          affected_ids: affectedIds,
          skipped_ids: skippedIds,
        },
        200
      );
    }

    if (body.action === "restore") {
      const { data: targets, error: fetchErr } = await auth.supabase
        .from("transactions")
        .select("id, deleted_at")
        .eq("user_id", auth.userId)
        .in("id", uniqueIds)
        .not("deleted_at", "is", null);
      if (fetchErr) {
        return c.json({ error: "BULK_RESTORE_FAILED", message: fetchErr.message }, 500);
      }
      const affectedIds = (targets ?? []).map((r) => r.id);
      const affectedSet = new Set(affectedIds);
      const skippedIds = uniqueIds.filter((id) => !affectedSet.has(id));

      if (affectedIds.length > 0) {
        const { error: restoreTxErr } = await auth.supabase
          .from("transactions")
          .update({ deleted_at: null })
          .eq("user_id", auth.userId)
          .in("id", affectedIds);
        if (restoreTxErr) {
          return c.json({ error: "BULK_RESTORE_FAILED", message: restoreTxErr.message }, 500);
        }
        for (const t of targets ?? []) {
          if (t.deleted_at) {
            await auth.supabase
              .from("transaction_splits")
              .update({ deleted_at: null })
              .eq("user_id", auth.userId)
              .eq("transaction_id", t.id)
              .eq("deleted_at", t.deleted_at);
          }
        }
      }

      return c.json(
        {
          updated_count: 0,
          deleted_count: 0,
          restored_count: affectedIds.length,
          affected_ids: affectedIds,
          skipped_ids: skippedIds,
        },
        200
      );
    }

    // action === "update"
    const refCheck = await verifyTransactionReferences(auth.supabase, auth.userId, {
      category_id: body.category_id,
      account_from_id: body.account_from_id,
    });
    if (!refCheck.ok) {
      return c.json(
        {
          error: "INVALID_REFERENCE",
          message: `Referenced ${refCheck.field} was not found`,
        },
        400
      );
    }

    const { data: targets, error: fetchErr } = await auth.supabase
      .from("transactions")
      .select("id, type, status, account_from_id, account_to_id")
      .eq("user_id", auth.userId)
      .in("id", uniqueIds)
      .is("deleted_at", null);
    if (fetchErr) {
      return c.json({ error: "BULK_UPDATE_FAILED", message: fetchErr.message }, 500);
    }

    const existingById = new Map((targets ?? []).map((r) => [r.id, r]));
    const validIds: string[] = [];
    const skippedIds: string[] = [];

    for (const id of uniqueIds) {
      const row = existingById.get(id);
      if (!row) {
        skippedIds.push(id);
        continue;
      }
      const nextStatus = body.status ?? (row.status as Transaction["status"]);
      const nextAccountFrom =
        body.account_from_id !== undefined ? body.account_from_id : row.account_from_id;
      const check = MergedTransactionInvariantSchema.safeParse({
        type: row.type,
        status: nextStatus,
        account_from_id: nextAccountFrom,
        account_to_id: row.account_to_id,
      });
      if (!check.success) {
        skippedIds.push(id);
        continue;
      }
      if (
        body.category_id !== undefined &&
        body.category_id !== null &&
        !SPLITTABLE_TX_TYPES.has(row.type as Transaction["type"])
      ) {
        skippedIds.push(id);
        continue;
      }
      validIds.push(id);
    }

    if (validIds.length > 0) {
      const patch: Database["public"]["Tables"]["transactions"]["Update"] = {};
      if (body.category_id !== undefined) patch.category_id = body.category_id;
      if (body.account_from_id !== undefined) patch.account_from_id = body.account_from_id;
      if (body.status !== undefined) patch.status = body.status;

      const { error: updErr } = await auth.supabase
        .from("transactions")
        .update(patch)
        .eq("user_id", auth.userId)
        .in("id", validIds)
        .is("deleted_at", null);
      if (updErr) {
        return c.json({ error: "BULK_UPDATE_FAILED", message: updErr.message }, 500);
      }

      if (body.category_id !== undefined) {
        await auth.supabase
          .from("transaction_splits")
          .update({ deleted_at: nowIso })
          .eq("user_id", auth.userId)
          .in("transaction_id", validIds)
          .is("deleted_at", null);
      }
    }

    return c.json(
      {
        updated_count: validIds.length,
        deleted_count: 0,
        restored_count: 0,
        affected_ids: validIds,
        skipped_ids: skippedIds,
      },
      200
    );
  });

  router.openapi(createTransactionWithDebtRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");
    const { data, error } = await auth.supabase.rpc("create_transaction_with_debt", {
      p_occurred_at: body.occurred_at,
      p_type: body.type,
      p_amount_minor: body.amount_minor,
      p_account_from_id: body.account_from_id ?? undefined,
      p_category_id: body.category_id ?? undefined,
      p_goal_id: body.goal_id ?? undefined,
      p_recurring_payment_id: body.recurring_payment_id ?? undefined,
      p_comment: body.comment,
      p_status: body.status,
      p_source: body.source,
      p_external_hash: body.external_hash ?? undefined,
      p_debt_counterparty: body.debt.counterparty,
      p_debt_opened_at: body.debt.opened_at ?? undefined,
      p_debt_due_date: body.debt.due_date ?? undefined,
      p_debt_manual_repaid_minor: body.debt.manual_repaid_minor,
      p_debt_comment: body.debt.comment ?? body.comment,
      p_debt_id: body.debt_id ?? undefined,
      p_transaction_id: body.transaction_id ?? undefined,
    });

    if (error) {
      const code = (error as { code?: string }).code;
      const msg = error.message ?? "Failed to create debt and transaction";
      if (code === "23505") {
        return c.json(
          {
            error: "DUPLICATE_TRANSACTION",
            message:
              "A transaction or debt with this identifier or external_hash already exists",
          },
          409
        );
      }
      if (code === "P0002" || msg.startsWith("INVALID_REFERENCE:")) {
        const field = msg.includes("INVALID_REFERENCE:")
          ? msg.split("INVALID_REFERENCE:")[1]?.trim() || "reference"
          : "reference";
        return c.json(
          {
            error: "INVALID_REFERENCE",
            message: `Referenced ${field} was not found`,
          },
          400
        );
      }
      if (code === "22023" || code === "23514") {
        return c.json({ error: "VALIDATION_ERROR", message: msg }, 400);
      }
      if (code === "42501") {
        return c.json({ error: "FORBIDDEN", message: "Access denied" }, 403);
      }
      return c.json({ error: "TRANSACTION_WITH_DEBT_CREATE_FAILED", message: msg }, 500);
    }

    const rpcResult = data as {
      debt?: DebtRow;
      transaction?: TransactionRow;
      created?: boolean;
    } | null;

    if (!rpcResult?.debt || !rpcResult?.transaction) {
      return c.json(
        {
          error: "TRANSACTION_WITH_DEBT_CREATE_FAILED",
          message: "Atomic RPC returned an incomplete payload",
        },
        500
      );
    }

    const isCreated = rpcResult.created !== false;
    return c.json(
      {
        debt: serializeDebtJsonRow(rpcResult.debt),
        transaction: serializeTransactionRow(rpcResult.transaction),
        idempotent_replay: !isCreated,
      },
      isCreated ? 201 : 200
    );
  });

  router.openapi(updateTransactionRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const body = c.req.valid("json");

    const { data: existing, error: fetchError } = await auth.supabase
      .from("transactions")
      .select("*")
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .maybeSingle();

    if (fetchError) {
      return c.json({ error: "TRANSACTIONS_LOAD_FAILED", message: fetchError.message }, 500);
    }

    if (!existing) {
      return c.json({ error: "TRANSACTION_NOT_FOUND", message: "Transaction not found" }, 404);
    }

    const nextType = body.type ?? (existing.type as Transaction["type"]);
    const nextStatus = body.status ?? (existing.status as Transaction["status"]);
    const nextAccountFromId =
      body.account_from_id !== undefined ? body.account_from_id : existing.account_from_id;
    const nextAccountToId =
      body.account_to_id !== undefined
        ? body.account_to_id
        : body.type !== undefined && body.type !== "transfer"
          ? null
          : existing.account_to_id;

    const domainCheck = MergedTransactionInvariantSchema.safeParse({
      type: nextType,
      status: nextStatus,
      account_from_id: nextAccountFromId,
      account_to_id: nextAccountToId,
    });

    if (!domainCheck.success) {
      return c.json(
        {
          error: "VALIDATION_ERROR",
          message: "Transaction invariant validation failed",
          details: domainCheck.error.issues,
        },
        400
      );
    }

    const refCheck = await verifyTransactionReferences(auth.supabase, auth.userId, {
      account_from_id: body.account_from_id,
      account_to_id: body.account_to_id,
      category_id: body.category_id,
      goal_id: body.goal_id,
      debt_id: body.debt_id,
      recurring_payment_id: body.recurring_payment_id,
    });

    if (!refCheck.ok) {
      return c.json(
        {
          error: "INVALID_REFERENCE",
          message: `Referenced ${refCheck.field} was not found`,
        },
        400
      );
    }

    const nextAmountMinor =
      body.amount_minor !== undefined ? body.amount_minor : Number(existing.amount_minor);

    const { data: existingSplitRows } = await auth.supabase
      .from("transaction_splits")
      .select("*")
      .eq("user_id", auth.userId)
      .eq("transaction_id", id)
      .is("deleted_at", null);
    const hasExistingSplits = (existingSplitRows?.length ?? 0) > 0;

    if (body.splits === undefined && hasExistingSplits) {
      if (body.amount_minor !== undefined && body.amount_minor !== Number(existing.amount_minor)) {
        return c.json(
          {
            error: "VALIDATION_ERROR",
            message: "Transactions with splits must include updated splits when changing amount_minor",
          },
          400
        );
      }
      if (body.type !== undefined && !SPLITTABLE_TX_TYPES.has(body.type)) {
        return c.json(
          {
            error: "VALIDATION_ERROR",
            message: "Clear splits before changing transaction to a non-splittable type",
          },
          400
        );
      }
    }

    if (body.splits !== undefined && body.splits.length > 0) {
      const splitValidation = z
        .object({
          type: TransactionTypeSchema,
          amount_minor: z.int().positive(),
          splits: z.array(z.object({ amount_minor: z.int().positive() })),
        })
        .superRefine(validateTransactionSplitsDomainRules)
        .safeParse({
          type: nextType,
          amount_minor: nextAmountMinor,
          splits: body.splits,
        });
      if (!splitValidation.success) {
        return c.json(
          {
            error: "VALIDATION_ERROR",
            message: "Transaction split validation failed",
            details: splitValidation.error.issues,
          },
          400
        );
      }
      const splitCatsOk = await verifyCategoryIdsOwned(
        auth.supabase,
        auth.userId,
        body.splits.map((s) => s.category_id)
      );
      if (!splitCatsOk) {
        return c.json(
          {
            error: "INVALID_REFERENCE",
            message: "One or more split category_id references were not found",
          },
          400
        );
      }
    }

    const patch: Database["public"]["Tables"]["transactions"]["Update"] = {};
    if (body.occurred_at !== undefined) patch.occurred_at = body.occurred_at;
    if (body.type !== undefined) patch.type = body.type;
    if (body.amount_minor !== undefined) patch.amount_minor = body.amount_minor;
    if (body.splits !== undefined && body.splits.length > 0) {
      patch.category_id = null;
    } else if (body.category_id !== undefined) {
      patch.category_id = body.category_id;
    }
    if (body.account_from_id !== undefined) patch.account_from_id = body.account_from_id;
    if (body.account_to_id !== undefined || (body.type !== undefined && body.type !== "transfer")) {
      patch.account_to_id = nextAccountToId;
    }
    if (body.goal_id !== undefined) patch.goal_id = body.goal_id;
    if (body.debt_id !== undefined) patch.debt_id = body.debt_id;
    if (body.recurring_payment_id !== undefined) {
      patch.recurring_payment_id = body.recurring_payment_id;
    }
    if (body.comment !== undefined) patch.comment = body.comment;
    if (body.status !== undefined) patch.status = body.status;
    if (body.external_hash !== undefined) patch.external_hash = body.external_hash;

    const { data, error } = await auth.supabase
      .from("transactions")
      .update(patch)
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("*")
      .maybeSingle();

    if (error) {
      return c.json({ error: "TRANSACTION_UPDATE_FAILED", message: error.message }, 500);
    }

    if (!data) {
      return c.json({ error: "TRANSACTION_NOT_FOUND", message: "Transaction not found" }, 404);
    }

    const nowIso = new Date().toISOString();
    let finalSplits: TransactionSplit[] | undefined;

    if (body.splits !== undefined) {
      if (hasExistingSplits) {
        await auth.supabase
          .from("transaction_splits")
          .update({ deleted_at: nowIso })
          .eq("user_id", auth.userId)
          .eq("transaction_id", id)
          .is("deleted_at", null);
      }
      if (body.splits.length > 0) {
        const splitRows = body.splits.map((s) => ({
          user_id: auth.userId,
          transaction_id: id,
          category_id: s.category_id,
          amount_minor: s.amount_minor,
          comment: s.comment,
        }));
        const { data: insertedSplits, error: splitErr } = await auth.supabase
          .from("transaction_splits")
          .insert(splitRows)
          .select("*");
        if (splitErr) {
          return c.json(
            { error: "TRANSACTION_SPLITS_UPDATE_FAILED", message: splitErr.message },
            500
          );
        }
        finalSplits = (insertedSplits ?? []).map(serializeTransactionSplitRow);
      }
    } else if (body.category_id !== undefined && body.category_id !== null && hasExistingSplits) {
      await auth.supabase
        .from("transaction_splits")
        .update({ deleted_at: nowIso })
        .eq("user_id", auth.userId)
        .eq("transaction_id", id)
        .is("deleted_at", null);
    } else if (hasExistingSplits && existingSplitRows) {
      finalSplits = existingSplitRows.map(serializeTransactionSplitRow);
    }

    const serialized = serializeTransactionRow(data);
    return c.json(
      { transaction: finalSplits && finalSplits.length > 0 ? { ...serialized, splits: finalSplits } : serialized },
      200
    );
  });

  router.openapi(deleteTransactionRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const deletedAt = new Date().toISOString();

    const { data, error } = await auth.supabase
      .from("transactions")
      .update({ deleted_at: deletedAt })
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("id, deleted_at")
      .maybeSingle();

    if (error) {
      return c.json({ error: "TRANSACTION_DELETE_FAILED", message: error.message }, 500);
    }

    if (!data || !data.deleted_at) {
      return c.json({ error: "TRANSACTION_NOT_FOUND", message: "Transaction not found" }, 404);
    }

    await auth.supabase
      .from("transaction_splits")
      .update({ deleted_at: data.deleted_at })
      .eq("user_id", auth.userId)
      .eq("transaction_id", id)
      .is("deleted_at", null);

    return c.json({ id: data.id, deleted_at: data.deleted_at }, 200);
  });

  return router;
}
