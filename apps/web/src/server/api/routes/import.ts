import { createRoute, OpenAPIHono } from "@hono/zod-openapi";
import {
  ErrorResponseSchema,
  ImportBackupRequestSchema,
  ImportBackupResponseSchema,
  SYNC_ENTITY_ORDER,
  type SyncEntityName,
} from "@strata/api-contract";
import { PROFILE_SELECT_COLUMNS, serializeProfileRow } from "@/lib/auth/profile-serializer";
import {
  planStrataBackupRestore,
  type ExistingBackupSnapshot,
} from "@/lib/backup-restore-planner";
import type { Json } from "@/lib/supabase/database.types";
import { serializeTransactionSplitRow } from "@/lib/transaction-splits-server";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import type { ApiDependencies, ApiEnv } from "../types";

const AUTH_SECURITY: Array<Record<string, string[]>> = [{ bearerAuth: [] }, { cookieAuth: [] }];

const importJsonRoute = createRoute({
  method: "post",
  path: "/import/json",
  tags: ["Export"],
  summary: "Dry-run preview or transactional restore from a Strata JSON v1.0 backup",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: {
        "application/json": {
          schema: ImportBackupRequestSchema,
        },
      },
    },
  },
  responses: {
    200: {
      description: "Preview summary or applied restore summary",
      content: {
        "application/json": {
          schema: ImportBackupResponseSchema,
        },
      },
    },
    400: {
      description: "Validation or backup integrity error",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    403: {
      description: "Invite or MFA required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    409: {
      description: "Unique constraint conflict while applying backup",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Backup restore failed",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

async function fetchAllRowsForUser(
  supabase: NonNullable<ApiEnv["Variables"]["auth"]>["supabase"],
  table: SyncEntityName,
  userId: string
): Promise<{ rows: Array<Record<string, unknown> & { id: string }>; error: string | null }> {
  const { data, error } = await (
    supabase as unknown as {
      from: (t: string) => {
        select: (cols: string) => {
          eq: (col: string, val: string) => Promise<{
            data: Array<Record<string, unknown> & { id: string }> | null;
            error: { message: string } | null;
          }>;
        };
      };
    }
  )
    .from(table)
    .select("*")
    .eq("user_id", userId);

  if (error) {
    return { rows: [], error: error.message };
  }
  return { rows: data ?? [], error: null };
}

export function createImportRouter(deps: ApiDependencies) {
  const router = new OpenAPIHono<ApiEnv>();
  const requireAuth = createRequireAuth(deps);

  router.use("/import/*", requireAuth, requireInviteGate);

  router.openapi(importJsonRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");

    const [profileRes, ...tableResults] = await Promise.all([
      auth.supabase
        .from("profiles")
        .select(PROFILE_SELECT_COLUMNS)
        .eq("id", auth.userId)
        .maybeSingle(),
      ...SYNC_ENTITY_ORDER.map((table) => fetchAllRowsForUser(auth.supabase, table, auth.userId)),
    ]);

    const firstError =
      profileRes.error?.message ?? tableResults.find((r) => r.error !== null)?.error ?? null;
    if (firstError) {
      return c.json({ error: "IMPORT_LOAD_FAILED", message: firstError }, 500);
    }

    const serializedProfile = profileRes.data ? serializeProfileRow(profileRes.data) : null;
    const existing: ExistingBackupSnapshot = {
      profile: serializedProfile
        ? {
            display_name: serializedProfile.display_name,
            locale: serializedProfile.locale,
            base_currency: serializedProfile.base_currency,
            theme: serializedProfile.theme,
            accent: serializedProfile.accent,
            privacy_blur_default: serializedProfile.privacy_blur_default,
            wrapped_settings: serializedProfile.wrapped_settings,
          }
        : null,
      accounts: [],
      savings_rules: [],
      categories: [],
      goals: [],
      debts: [],
      recurring_payments: [],
      goal_transfers: [],
      recurring_payment_marks: [],
      transactions: [],
      transaction_splits: [],
    };

    SYNC_ENTITY_ORDER.forEach((table, idx) => {
      const rows = tableResults[idx]?.rows ?? [];
      if (table === "transaction_splits") {
        existing.transaction_splits = rows.map((row) =>
          (serializeTransactionSplitRow(row as never) as unknown) as Record<string, unknown> & {
            id: string;
          }
        );
      } else {
        existing[table] = rows;
      }
    });

    const plan = planStrataBackupRestore({
      backup: body.backup,
      existing,
      userId: auth.userId,
      conflictStrategy: body.conflict_strategy,
      restoreProfile: body.restore_profile,
    });

    if (body.dry_run) {
      return c.json(plan.preview, 200);
    }

    if (!plan.preview.can_apply) {
      return c.json(
        {
          error: "BACKUP_VALIDATION_ERROR",
          message: plan.preview.errors[0] ?? "Backup validation failed",
          details: plan.preview.errors,
        },
        400
      );
    }

    const hasMutations =
      plan.preview.summary.to_create > 0 ||
      plan.preview.summary.to_update > 0 ||
      plan.preview.summary.profile_will_update;

    if (!hasMutations) {
      return c.json(
        {
          ...plan.preview,
          dry_run: false,
          applied: true,
        },
        200
      );
    }

    const { error: rpcError } = await auth.supabase.rpc("apply_strata_backup_v1", {
      p_payload: (plan.rpcPayload as unknown) as Json,
    });

    if (rpcError) {
      const code = (rpcError as { code?: string }).code ?? "";
      if (code === "23505") {
        return c.json(
          {
            error: "BACKUP_CONFLICT",
            message: "Backup restore conflicted with an existing unique record.",
          },
          409
        );
      }
      if (code === "22023" || code === "23503" || code === "23514") {
        return c.json(
          {
            error: "BACKUP_VALIDATION_ERROR",
            message: "Backup contains invalid references or constraint violations.",
          },
          400
        );
      }
      if (code === "42501") {
        return c.json(
          {
            error: "FORBIDDEN",
            message: "Not authorized to apply backup restore.",
          },
          403
        );
      }
      return c.json(
        {
          error: "IMPORT_FAILED",
          message: "Failed to apply backup restore.",
        },
        500
      );
    }

    return c.json(
      {
        ...plan.preview,
        dry_run: false,
        applied: true,
      },
      200
    );
  });

  return router;
}
