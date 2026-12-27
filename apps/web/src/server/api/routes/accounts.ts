import { createRoute } from "@hono/zod-openapi";
import {
  AccountCreateRequestSchema,
  AccountReorderRequestSchema,
  AccountReorderResponseSchema,
  AccountResponseSchema,
  AccountsListQuerySchema,
  AccountsListResponseSchema,
  AccountUpdateRequestSchema,
  DeletedEntityResponseSchema,
  EntityIdParamSchema,
  ErrorResponseSchema,
  type Account,
} from "@strata/api-contract";
import type { Database } from "@/lib/supabase/database.types";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

type AccountRow = Database["public"]["Tables"]["accounts"]["Row"];

function serializeAccountRow(row: AccountRow): Account {
  return {
    id: row.id,
    user_id: row.user_id,
    name: row.name,
    type: row.type as Account["type"],
    currency: row.currency,
    initial_balance_minor: row.initial_balance_minor,
    credit_limit_minor: row.credit_limit_minor,
    bank_name: row.bank_name,
    last4_digits: row.last4_digits,
    is_active: row.is_active,
    is_default: row.is_default,
    credit_payment_due_day: row.credit_payment_due_day,
    credit_grace_end_date: row.credit_grace_end_date,
    credit_min_payment_minor: row.credit_min_payment_minor,
    sort_order: row.sort_order,
    created_at: row.created_at,
    updated_at: row.updated_at,
    deleted_at: row.deleted_at,
  };
}

const listAccountsRoute = createRoute({
  method: "get",
  path: "/accounts",
  tags: ["Accounts"],
  summary: "List user's non-deleted financial accounts",
  security: AUTH_SECURITY,
  request: {
    query: AccountsListQuerySchema,
  },
  responses: {
    200: {
      description: "List of accounts ordered by sort_order",
      content: { "application/json": { schema: AccountsListResponseSchema } },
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
      description: "Failed to load accounts",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const createAccountRoute = createRoute({
  method: "post",
  path: "/accounts",
  tags: ["Accounts"],
  summary: "Create a new financial account",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: AccountCreateRequestSchema } },
    },
  },
  responses: {
    201: {
      description: "Account created",
      content: { "application/json": { schema: AccountResponseSchema } },
    },
    400: {
      description: "Validation error",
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
      description: "Failed to create account",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const updateAccountRoute = createRoute({
  method: "patch",
  path: "/accounts/{id}",
  tags: ["Accounts"],
  summary: "Update an existing account",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: {
      required: true,
      content: { "application/json": { schema: AccountUpdateRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Account updated",
      content: { "application/json": { schema: AccountResponseSchema } },
    },
    400: {
      description: "Validation error",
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
      description: "Account not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to update account",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const reorderAccountsRoute = createRoute({
  method: "post",
  path: "/accounts/reorder",
  tags: ["Accounts"],
  summary: "Batch-update display order (sort_order) for user's accounts",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: AccountReorderRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Reordered accounts list",
      content: { "application/json": { schema: AccountReorderResponseSchema } },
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
      description: "Failed to reorder accounts",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const deleteAccountRoute = createRoute({
  method: "delete",
  path: "/accounts/{id}",
  tags: ["Accounts"],
  summary: "Soft-delete an account (preserves sync tombstone & historical transactions)",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
  },
  responses: {
    200: {
      description: "Account soft-deleted",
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
      description: "Account not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to delete account",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

export function createAccountsRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/accounts", requireAuth, requireInviteGate);
  router.use("/accounts/*", requireAuth, requireInviteGate);

  router.openapi(listAccountsRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { active_only } = c.req.valid("query");
    let query = auth.supabase
      .from("accounts")
      .select("*")
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .order("sort_order", { ascending: true })
      .order("created_at", { ascending: true });

    if (active_only === "true") {
      query = query.eq("is_active", true);
    }

    const { data, error } = await query;
    if (error) {
      return c.json({ error: "ACCOUNTS_LOAD_FAILED", message: error.message }, 500);
    }

    return c.json({ accounts: (data ?? []).map(serializeAccountRow) }, 200);
  });

  router.openapi(reorderAccountsRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { ordered_ids } = c.req.valid("json");
    const uniqueIds = Array.from(new Set(ordered_ids));

    const { data: ownedRows, error: ownedErr } = await auth.supabase
      .from("accounts")
      .select("id")
      .eq("user_id", auth.userId)
      .is("deleted_at", null);

    if (ownedErr) {
      return c.json({ error: "ACCOUNTS_LOAD_FAILED", message: ownedErr.message }, 500);
    }

    const ownedSet = new Set((ownedRows ?? []).map((r) => r.id));
    for (const accId of uniqueIds) {
      if (!ownedSet.has(accId)) {
        return c.json(
          { error: "INVALID_REFERENCE", message: `Account ${accId} was not found` },
          400
        );
      }
    }

    const updates = uniqueIds.map((accId, index) =>
      auth.supabase
        .from("accounts")
        .update({ sort_order: index })
        .eq("id", accId)
        .eq("user_id", auth.userId)
        .is("deleted_at", null)
    );

    const results = await Promise.all(updates);
    const failed = results.find((res) => res.error);
    if (failed?.error) {
      return c.json({ error: "ACCOUNT_REORDER_FAILED", message: failed.error.message }, 500);
    }

    const { data: refreshed, error: refreshErr } = await auth.supabase
      .from("accounts")
      .select("*")
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .order("sort_order", { ascending: true })
      .order("created_at", { ascending: true });

    if (refreshErr) {
      return c.json({ error: "ACCOUNTS_LOAD_FAILED", message: refreshErr.message }, 500);
    }

    return c.json({ accounts: (refreshed ?? []).map(serializeAccountRow) }, 200);
  });

  router.openapi(createAccountRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");
    let sortOrder = body.sort_order;
    if (sortOrder === undefined) {
      const { data: existing } = await auth.supabase
        .from("accounts")
        .select("sort_order")
        .eq("user_id", auth.userId)
        .is("deleted_at", null);

      const maxOrder = (existing ?? []).reduce(
        (max, row) => Math.max(max, row.sort_order ?? 0),
        -1
      );
      sortOrder = maxOrder + 1;
    }

    const shouldBeDefault = Boolean(body.is_default && body.is_active);
    if (shouldBeDefault) {
      const { error: clearErr } = await auth.supabase
        .from("accounts")
        .update({ is_default: false })
        .eq("user_id", auth.userId)
        .eq("is_default", true)
        .is("deleted_at", null);

      if (clearErr) {
        return c.json({ error: "ACCOUNT_CREATE_FAILED", message: clearErr.message }, 500);
      }
    }

    const isCredit = body.type === "credit";
    const insertRow: Database["public"]["Tables"]["accounts"]["Insert"] = {
      user_id: auth.userId,
      name: body.name,
      type: body.type,
      currency: body.currency,
      initial_balance_minor: body.initial_balance_minor,
      credit_limit_minor: isCredit ? body.credit_limit_minor : 0,
      credit_payment_due_day: isCredit ? (body.credit_payment_due_day ?? null) : null,
      credit_grace_end_date: isCredit ? (body.credit_grace_end_date ?? null) : null,
      credit_min_payment_minor: isCredit ? (body.credit_min_payment_minor ?? null) : null,
      bank_name: body.bank_name ? body.bank_name : null,
      last4_digits: body.last4_digits ? body.last4_digits : null,
      is_active: body.is_active,
      is_default: shouldBeDefault,
      sort_order: sortOrder,
    };

    const { data, error } = await auth.supabase
      .from("accounts")
      .insert(insertRow)
      .select("*")
      .single();

    if (error || !data) {
      return c.json(
        { error: "ACCOUNT_CREATE_FAILED", message: error?.message ?? "Insert failed" },
        500
      );
    }

    return c.json({ account: serializeAccountRow(data) }, 201);
  });

  router.openapi(updateAccountRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const body = c.req.valid("json");

    if (body.is_default === true && body.is_active !== false) {
      const { error: clearErr } = await auth.supabase
        .from("accounts")
        .update({ is_default: false })
        .eq("user_id", auth.userId)
        .eq("is_default", true)
        .neq("id", id)
        .is("deleted_at", null);

      if (clearErr) {
        return c.json({ error: "ACCOUNT_UPDATE_FAILED", message: clearErr.message }, 500);
      }
    }

    const patch: Database["public"]["Tables"]["accounts"]["Update"] = {};
    if (body.name !== undefined) patch.name = body.name;
    if (body.type !== undefined) patch.type = body.type;
    if (body.currency !== undefined) patch.currency = body.currency;
    if (body.initial_balance_minor !== undefined) {
      patch.initial_balance_minor = body.initial_balance_minor;
    }
    if (body.credit_limit_minor !== undefined) {
      patch.credit_limit_minor = body.credit_limit_minor;
    }
    if (body.type !== undefined && body.type !== "credit") {
      patch.credit_limit_minor = 0;
      patch.credit_payment_due_day = null;
      patch.credit_grace_end_date = null;
      patch.credit_min_payment_minor = null;
    } else {
      if (body.credit_payment_due_day !== undefined) {
        patch.credit_payment_due_day = body.credit_payment_due_day;
      }
      if (body.credit_grace_end_date !== undefined) {
        patch.credit_grace_end_date = body.credit_grace_end_date;
      }
      if (body.credit_min_payment_minor !== undefined) {
        patch.credit_min_payment_minor = body.credit_min_payment_minor;
      }
    }
    if (body.bank_name !== undefined) patch.bank_name = body.bank_name ? body.bank_name : null;
    if (body.last4_digits !== undefined) {
      patch.last4_digits = body.last4_digits ? body.last4_digits : null;
    }
    if (body.is_active !== undefined) {
      patch.is_active = body.is_active;
      if (!body.is_active) patch.is_default = false;
    }
    if (body.is_default !== undefined && body.is_active !== false) {
      patch.is_default = body.is_default;
    }
    if (body.sort_order !== undefined) patch.sort_order = body.sort_order;

    const { data, error } = await auth.supabase
      .from("accounts")
      .update(patch)
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("*")
      .maybeSingle();

    if (error) {
      return c.json({ error: "ACCOUNT_UPDATE_FAILED", message: error.message }, 500);
    }

    if (!data) {
      return c.json({ error: "ACCOUNT_NOT_FOUND", message: "Account not found" }, 404);
    }

    return c.json({ account: serializeAccountRow(data) }, 200);
  });

  router.openapi(deleteAccountRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const deletedAt = new Date().toISOString();

    const { data, error } = await auth.supabase
      .from("accounts")
      .update({ deleted_at: deletedAt, is_active: false, is_default: false })
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("id, deleted_at")
      .maybeSingle();

    if (error) {
      return c.json({ error: "ACCOUNT_DELETE_FAILED", message: error.message }, 500);
    }

    if (!data || !data.deleted_at) {
      return c.json({ error: "ACCOUNT_NOT_FOUND", message: "Account not found" }, 404);
    }

    return c.json({ id: data.id, deleted_at: data.deleted_at }, 200);
  });

  return router;
}
