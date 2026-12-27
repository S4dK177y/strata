import { createRoute } from "@hono/zod-openapi";
import {
  ErrorResponseSchema,
  WrappedQuerySchema,
  WrappedResponseSchema,
  type Account,
  type Category,
  type Debt,
} from "@strata/api-contract";
import { evaluateFeatureFlag, resolveWrappedDefaultYear } from "@/lib/feature-flags";
import { buildWrappedResponse, loadAllUserTransactions } from "@/lib/wrapped-server";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

const getWrappedRoute = createRoute({
  method: "get",
  path: "/wrapped",
  tags: ["Analytics"],
  summary: "Compute seasonal Yearly Wrapped report from @strata/finance-core",
  security: AUTH_SECURITY,
  request: {
    query: WrappedQuerySchema,
  },
  responses: {
    200: {
      description: "Computed Yearly Wrapped report",
      content: { "application/json": { schema: WrappedResponseSchema } },
    },
    400: { description: "Validation error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Wrapped disabled or invite/MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to compute wrapped report", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

export function createWrappedRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/wrapped", requireAuth, requireInviteGate);

  router.openapi(getWrappedRoute, async (c) => {
    const auth = c.get("auth")!;
    const gate = c.get("profileGate")!;
    const query = c.req.valid("query");
    const isAdmin = gate.role === "admin";

    const { data: flag, error: flagErr } = await auth.supabase
      .from("feature_flags")
      .select("key, enabled, starts_at, ends_at, admin_preview, config")
      .eq("key", "wrapped_2026")
      .maybeSingle();

    if (flagErr) {
      return c.json({ error: "FEATURE_FLAG_LOAD_FAILED", message: flagErr.message }, 500);
    }

    const flagConfig =
      flag?.config && typeof flag.config === "object" && !Array.isArray(flag.config)
        ? (flag.config as Record<string, unknown>)
        : {};
    const flagEval = evaluateFeatureFlag(
      flag ? { ...flag, config: flagConfig } : null,
      isAdmin
    );

    if (!flagEval.active) {
      return c.json(
        {
          error: "WRAPPED_DISABLED",
          message: "Yearly Wrapped is currently unavailable",
        },
        403
      );
    }

    const year = query.year ?? resolveWrappedDefaultYear(flag ? { ...flag, config: flagConfig } : null);

    const [profileRes, accountsRes, categoriesRes, debtsRes, txRes] = await Promise.all([
      auth.supabase
        .from("profiles")
        .select("base_currency, wrapped_settings")
        .eq("id", auth.userId)
        .maybeSingle(),
      auth.supabase
        .from("accounts")
        .select("*")
        .eq("user_id", auth.userId)
        .is("deleted_at", null)
        .order("sort_order", { ascending: true }),
      auth.supabase
        .from("categories")
        .select("*")
        .eq("user_id", auth.userId)
        .is("deleted_at", null),
      auth.supabase
        .from("debts")
        .select("*")
        .eq("user_id", auth.userId)
        .is("deleted_at", null),
      loadAllUserTransactions(auth.supabase, auth.userId),
    ]);

    if (profileRes.error || accountsRes.error || categoriesRes.error || debtsRes.error || txRes.error) {
      const msg =
        profileRes.error?.message ??
        accountsRes.error?.message ??
        categoriesRes.error?.message ??
        debtsRes.error?.message ??
        txRes.error ??
        "Failed to load data";
      return c.json({ error: "WRAPPED_LOAD_FAILED", message: msg }, 500);
    }

    const response = buildWrappedResponse({
      year,
      currency: profileRes.data?.base_currency ?? "RUB",
      isAdminPreview: flagEval.isAdminPreview,
      rawSettings: profileRes.data?.wrapped_settings,
      accounts: (accountsRes.data ?? []) as Account[],
      categories: (categoriesRes.data ?? []) as Category[],
      transactions: txRes.data,
      debts: (debtsRes.data ?? []) as Debt[],
    });

    return c.json(response, 200);
  });

  return router;
}
