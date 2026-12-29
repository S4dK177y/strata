import { OpenAPIHono } from "@hono/zod-openapi";
import { createPublicSupabaseClient, resolveRequestAuth } from "@/lib/supabase/server";
import { createServiceRoleSupabaseClient } from "@/lib/supabase/service";
import { createAccountsRouter } from "./routes/accounts";
import { createAdminRouter } from "./routes/admin";
import { createAdminStoriesRouter } from "./routes/admin-stories";
import { createCategoriesRouter } from "./routes/categories";
import { createDebtsRouter } from "./routes/debts";
import { createExchangeRatesRouter } from "./routes/exchange-rates";
import { createExportRouter } from "./routes/export";
import { createFeatureFlagsRouter } from "./routes/feature-flags";
import { createGoalsRouter } from "./routes/goals";
import { createHealthRouter } from "./routes/health";
import { createImportRouter } from "./routes/import";
import { createInvitesRouter } from "./routes/invites";
import { createMeRouter } from "./routes/me";
import { createOnboardingRouter } from "./routes/onboarding";
import { createRecurringPaymentsRouter } from "./routes/recurring-payments";
import { createSavingsRulesRouter } from "./routes/savings-rules";
import { createSecurityRouter } from "./routes/security";
import { createStoriesRouter } from "./routes/stories";
import { createSyncRouter } from "./routes/sync";
import { createTransactionsRouter } from "./routes/transactions";
import { createWrappedRouter } from "./routes/wrapped";
import type { ApiDependencies, ApiEnv } from "./types";

const defaultDeps: ApiDependencies = {
  resolveAuth: resolveRequestAuth,
  getPublicClient: createPublicSupabaseClient,
  getServiceClient: createServiceRoleSupabaseClient,
};

export function createApiApp(deps: ApiDependencies = defaultDeps) {
  const app = new OpenAPIHono<ApiEnv>({
    defaultHook: (result, c) => {
      if (!result.success) {
        return c.json(
          {
            error: "VALIDATION_ERROR",
            message: "Request validation failed",
            details: result.error.issues,
          },
          400
        );
      }
      return undefined;
    },
  }).basePath("/api/v1");

  app.openAPIRegistry.registerComponent("securitySchemes", "bearerAuth", {
    type: "http",
    scheme: "bearer",
    bearerFormat: "JWT",
    description: "Supabase access token JWT for native Android & API clients",
  });

  app.openAPIRegistry.registerComponent("securitySchemes", "cookieAuth", {
    type: "apiKey",
    in: "cookie",
    name: "sb-access-token",
    description: "Supabase SSR session cookie for Web PWA",
  });

  app.use("*", async (c, next) => {
    await next();
    c.header("Cache-Control", "no-store, no-cache, must-revalidate");
  });

  app.onError((err, c) => {
    const maybeStatus = (err as { status?: number }).status;
    if (typeof maybeStatus === "number" && maybeStatus >= 400 && maybeStatus < 500) {
      return c.json(
        {
          error: "BAD_REQUEST",
          message: err.message || "Invalid request",
        },
        maybeStatus as 400 | 401 | 403 | 404 | 409 | 422
      );
    }
    console.error(`[strata-api] unhandled error on ${c.req.method} ${c.req.path}:`, err);
    return c.json(
      {
        error: "INTERNAL_ERROR",
        message: "Internal server error",
      },
      500
    );
  });

  app.notFound((c) => {
    return c.json(
      {
        error: "NOT_FOUND",
        message: `Route ${c.req.method} ${c.req.path} not found`,
      },
      404
    );
  });

  app.route("/", createHealthRouter(deps));
  app.route("/", createFeatureFlagsRouter(deps));
  app.route("/", createMeRouter(deps));
  app.route("/", createSecurityRouter(deps));
  app.route("/", createInvitesRouter(deps));
  app.route("/", createOnboardingRouter(deps));
  app.route("/", createAccountsRouter(deps));
  app.route("/", createCategoriesRouter(deps));
  app.route("/", createTransactionsRouter(deps));
  app.route("/", createSavingsRulesRouter(deps));
  app.route("/", createRecurringPaymentsRouter(deps));
  app.route("/", createGoalsRouter(deps));
  app.route("/", createDebtsRouter(deps));
  app.route("/", createSyncRouter(deps));
  app.route("/", createExchangeRatesRouter(deps));
  app.route("/", createExportRouter(deps));
  app.route("/", createImportRouter(deps));
  app.route("/", createStoriesRouter(deps));
  app.route("/", createWrappedRouter(deps));
  app.route("/", createAdminRouter(deps));
  app.route("/", createAdminStoriesRouter(deps));

  app.doc31("/openapi.json", {
    openapi: "3.1.0",
    info: {
      title: "Strata REST API",
      version: "0.1.0",
      description:
        "Privacy-first personal finance API shared by Strata Web PWA and native Android client. All money amounts use integer minor units (*_minor).",
    },
    servers: [{ url: "/", description: "Current host" }],
  });

  return app;
}

export const apiApp = createApiApp();
