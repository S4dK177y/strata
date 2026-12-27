import { createRoute } from "@hono/zod-openapi";
import {
  DeletedEntityResponseSchema,
  EntityIdParamSchema,
  ErrorResponseSchema,
  SavingsAccrualRunRequestSchema,
  SavingsAccrualRunResponseSchema,
  SavingsRuleCreateRequestSchema,
  SavingsRuleResponseSchema,
  SavingsRulesListResponseSchema,
  SavingsRuleUpdateRequestSchema,
  type SavingsRule,
  type Transaction,
} from "@strata/api-contract";
import {
  buildSavingsAccrualExternalHash,
  computeAccruedInterestForPeriod,
  getDaysInMonth,
  getDueSavingsAccrualPeriod,
  getPreviousPeriodKey,
} from "@strata/finance-core";
import { toCoreAccount, toCoreSavingsRule, toCoreTransaction } from "@/lib/finance-mappers";
import type { Database } from "@/lib/supabase/database.types";
import type { AppSupabaseClient } from "@/lib/supabase/server";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

type SavingsRuleRow = Database["public"]["Tables"]["savings_rules"]["Row"];
type TransactionRow = Database["public"]["Tables"]["transactions"]["Row"];

const ELIGIBLE_SAVINGS_ACCOUNT_TYPES = new Set(["savings", "deposit", "debit"]);

function serializeSavingsRuleRow(row: SavingsRuleRow): SavingsRule {
  return {
    id: row.id,
    user_id: row.user_id,
    account_id: row.account_id,
    accrual_type: row.accrual_type as SavingsRule["accrual_type"],
    base_rate: Number(row.base_rate),
    promo_rate: Number(row.promo_rate),
    promo_end_date: row.promo_end_date,
    capitalization: row.capitalization,
    min_balance_override_minor: row.min_balance_override_minor,
    auto_accrual: row.auto_accrual,
    payout_day: row.payout_day,
    auto_accrual_mode: row.auto_accrual_mode as SavingsRule["auto_accrual_mode"],
    payout_account_id: row.payout_account_id,
    last_accrued_period: row.last_accrued_period,
    created_at: row.created_at,
    updated_at: row.updated_at,
    deleted_at: row.deleted_at,
  };
}

function serializeTxRow(row: TransactionRow): Transaction {
  return {
    id: row.id,
    user_id: row.user_id,
    occurred_at: row.occurred_at,
    type: row.type as Transaction["type"],
    amount_minor: row.amount_minor,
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

function getTodayYmd(): string {
  const now = new Date();
  return `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, "0")}-${String(
    now.getUTCDate()
  ).padStart(2, "0")}`;
}

function computeInitialLastAccruedPeriod(payoutDay: number, asOfDate: string): string {
  const [yStr, mStr, dStr] = asOfDate.slice(0, 10).split("-");
  const year = Number(yStr ?? 1970);
  const month = Number(mStr ?? 1);
  const day = Number(dStr ?? 1);
  const clampedPayout = Math.max(1, Math.min(Math.trunc(payoutDay), getDaysInMonth(year, month)));
  const prevPeriod = getPreviousPeriodKey(year, month);
  if (day >= clampedPayout) {
    return prevPeriod;
  }
  const [pyStr, pmStr] = prevPeriod.split("-");
  return getPreviousPeriodKey(Number(pyStr ?? year), Number(pmStr ?? month));
}

function buildAccrualOccurredAt(periodKey: string, payoutDay: number): string {
  const [yStr, mStr] = periodKey.split("-");
  const year = Number(yStr ?? 1970);
  const month = Number(mStr ?? 1);
  const nextYear = month === 12 ? year + 1 : year;
  const nextMonth = month === 12 ? 1 : month + 1;
  const clampedDay = Math.max(
    1,
    Math.min(Math.trunc(payoutDay), getDaysInMonth(nextYear, nextMonth))
  );
  const candidate = new Date(Date.UTC(nextYear, nextMonth - 1, clampedDay, 9, 0, 0, 0));
  const now = new Date();
  return (candidate.getTime() > now.getTime() ? now : candidate).toISOString();
}

async function loadAllConfirmedTransactions(
  supabase: AppSupabaseClient,
  userId: string
): Promise<TransactionRow[]> {
  const rows: TransactionRow[] = [];
  const pageSize = 1000;
  for (let page = 0; page < 20; page += 1) {
    const start = page * pageSize;
    const { data, error } = await supabase
      .from("transactions")
      .select("*")
      .eq("user_id", userId)
      .eq("status", "confirmed")
      .is("deleted_at", null)
      .order("occurred_at", { ascending: true })
      .range(start, start + pageSize - 1);
    if (error || !data || data.length === 0) break;
    rows.push(...data);
    if (data.length < pageSize) break;
  }
  return rows;
}

const listSavingsRulesRoute = createRoute({
  method: "get",
  path: "/savings-rules",
  tags: ["Savings Rules"],
  summary: "List user's non-deleted savings interest rules",
  security: AUTH_SECURITY,
  responses: {
    200: {
      description: "List of savings rules",
      content: { "application/json": { schema: SavingsRulesListResponseSchema } },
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
      description: "Failed to load savings rules",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const createSavingsRuleRoute = createRoute({
  method: "post",
  path: "/savings-rules",
  tags: ["Savings Rules"],
  summary: "Create or restore a savings interest rule for an account",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: true,
      content: { "application/json": { schema: SavingsRuleCreateRequestSchema } },
    },
  },
  responses: {
    201: {
      description: "Savings rule created",
      content: { "application/json": { schema: SavingsRuleResponseSchema } },
    },
    400: {
      description: "Validation or account reference error",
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
      description: "Active rule already exists for this account",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to create savings rule",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const updateSavingsRuleRoute = createRoute({
  method: "patch",
  path: "/savings-rules/{id}",
  tags: ["Savings Rules"],
  summary: "Update an existing savings interest rule",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: {
      required: true,
      content: { "application/json": { schema: SavingsRuleUpdateRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Savings rule updated",
      content: { "application/json": { schema: SavingsRuleResponseSchema } },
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
      description: "Savings rule not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to update savings rule",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const runSavingsAccrualRoute = createRoute({
  method: "post",
  path: "/savings-rules/accrue",
  tags: ["Savings Rules"],
  summary: "Idempotently calculate and post due monthly savings interest accruals",
  security: AUTH_SECURITY,
  request: {
    body: {
      required: false,
      content: { "application/json": { schema: SavingsAccrualRunRequestSchema } },
    },
  },
  responses: {
    200: {
      description: "Accrual execution summary",
      content: { "application/json": { schema: SavingsAccrualRunResponseSchema } },
    },
    400: {
      description: "Invalid period or request",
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
      description: "Savings rule not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to run savings accrual",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

const deleteSavingsRuleRoute = createRoute({
  method: "delete",
  path: "/savings-rules/{id}",
  tags: ["Savings Rules"],
  summary: "Soft-delete a savings interest rule",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
  },
  responses: {
    200: {
      description: "Savings rule soft-deleted",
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
      description: "Savings rule not found",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    500: {
      description: "Failed to delete savings rule",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

export function createSavingsRulesRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/savings-rules", requireAuth, requireInviteGate);
  router.use("/savings-rules/*", requireAuth, requireInviteGate);

  router.openapi(listSavingsRulesRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { data, error } = await auth.supabase
      .from("savings_rules")
      .select("*")
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .order("created_at", { ascending: true });

    if (error) {
      return c.json({ error: "SAVINGS_RULES_LOAD_FAILED", message: error.message }, 500);
    }

    return c.json({ savings_rules: (data ?? []).map(serializeSavingsRuleRow) }, 200);
  });

  router.openapi(createSavingsRuleRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json");

    const { data: account, error: accErr } = await auth.supabase
      .from("accounts")
      .select("id, type")
      .eq("id", body.account_id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .maybeSingle();

    if (accErr || !account) {
      return c.json(
        { error: "INVALID_REFERENCE", message: "Referenced account_id was not found" },
        400
      );
    }

    if (!ELIGIBLE_SAVINGS_ACCOUNT_TYPES.has(account.type)) {
      return c.json(
        {
          error: "INVALID_ACCOUNT_TYPE",
          message: "Savings rules are only supported for savings, deposit, or debit accounts",
        },
        400
      );
    }

    // Check existing row without deleted_at filter because account_id has a table-level UNIQUE constraint
    const { data: existing, error: existingErr } = await auth.supabase
      .from("savings_rules")
      .select("*")
      .eq("user_id", auth.userId)
      .eq("account_id", body.account_id)
      .maybeSingle();

    if (existingErr) {
      return c.json({ error: "SAVINGS_RULE_CREATE_FAILED", message: existingErr.message }, 500);
    }

    const normalizedMinBalance =
      body.accrual_type === "min_balance" ? body.min_balance_override_minor : null;
    const normalizedPromoEnd = body.promo_rate > 0 ? body.promo_end_date : null;

    if (body.payout_account_id) {
      const { data: payoutAcc, error: payoutErr } = await auth.supabase
        .from("accounts")
        .select("id")
        .eq("id", body.payout_account_id)
        .eq("user_id", auth.userId)
        .is("deleted_at", null)
        .maybeSingle();
      if (payoutErr || !payoutAcc) {
        return c.json(
          { error: "INVALID_REFERENCE", message: "Referenced payout_account_id was not found" },
          400
        );
      }
    }

    const initialLastAccrued = body.auto_accrual
      ? computeInitialLastAccruedPeriod(body.payout_day, getTodayYmd())
      : null;

    if (existing) {
      if (existing.deleted_at === null) {
        return c.json(
          {
            error: "SAVINGS_RULE_EXISTS",
            message: "A savings rule already exists for this account",
          },
          409
        );
      }

      const { data: revived, error: reviveErr } = await auth.supabase
        .from("savings_rules")
        .update({
          deleted_at: null,
          accrual_type: body.accrual_type,
          base_rate: body.base_rate,
          promo_rate: body.promo_rate,
          promo_end_date: normalizedPromoEnd,
          capitalization: body.capitalization,
          min_balance_override_minor: normalizedMinBalance,
          auto_accrual: body.auto_accrual,
          payout_day: body.payout_day,
          auto_accrual_mode: body.auto_accrual_mode,
          payout_account_id: body.payout_account_id,
          last_accrued_period: body.auto_accrual
            ? existing.last_accrued_period ?? initialLastAccrued
            : existing.last_accrued_period,
        })
        .eq("id", existing.id)
        .eq("user_id", auth.userId)
        .select("*")
        .single();

      if (reviveErr || !revived) {
        return c.json(
          {
            error: "SAVINGS_RULE_CREATE_FAILED",
            message: reviveErr?.message ?? "Failed to restore savings rule",
          },
          500
        );
      }

      return c.json({ savings_rule: serializeSavingsRuleRow(revived) }, 201);
    }

    const insertRow: Database["public"]["Tables"]["savings_rules"]["Insert"] = {
      user_id: auth.userId,
      account_id: body.account_id,
      accrual_type: body.accrual_type,
      base_rate: body.base_rate,
      promo_rate: body.promo_rate,
      promo_end_date: normalizedPromoEnd,
      capitalization: body.capitalization,
      min_balance_override_minor: normalizedMinBalance,
      auto_accrual: body.auto_accrual,
      payout_day: body.payout_day,
      auto_accrual_mode: body.auto_accrual_mode,
      payout_account_id: body.payout_account_id,
      last_accrued_period: initialLastAccrued,
    };

    const { data, error } = await auth.supabase
      .from("savings_rules")
      .insert(insertRow)
      .select("*")
      .single();

    if (error || !data) {
      return c.json(
        { error: "SAVINGS_RULE_CREATE_FAILED", message: error?.message ?? "Insert failed" },
        500
      );
    }

    return c.json({ savings_rule: serializeSavingsRuleRow(data) }, 201);
  });

  router.openapi(updateSavingsRuleRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const body = c.req.valid("json");

    const { data: current, error: currentErr } = await auth.supabase
      .from("savings_rules")
      .select("*")
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .maybeSingle();

    if (currentErr) {
      return c.json({ error: "SAVINGS_RULE_UPDATE_FAILED", message: currentErr.message }, 500);
    }
    if (!current) {
      return c.json({ error: "SAVINGS_RULE_NOT_FOUND", message: "Savings rule not found" }, 404);
    }

    const nextAccrualType = body.accrual_type ?? current.accrual_type;
    const nextPromoRate = body.promo_rate ?? Number(current.promo_rate);
    const nextPromoEndDate =
      body.promo_end_date !== undefined ? body.promo_end_date : current.promo_end_date;

    if (nextPromoRate > 0 && !nextPromoEndDate) {
      return c.json(
        {
          error: "VALIDATION_ERROR",
          message: "promo_end_date is required when promo_rate > 0",
        },
        400
      );
    }

    const patch: Database["public"]["Tables"]["savings_rules"]["Update"] = {};
    if (body.accrual_type !== undefined) patch.accrual_type = body.accrual_type;
    if (body.base_rate !== undefined) patch.base_rate = body.base_rate;
    if (body.promo_rate !== undefined) patch.promo_rate = body.promo_rate;
    if (body.promo_end_date !== undefined) {
      patch.promo_end_date = nextPromoRate > 0 ? body.promo_end_date : null;
    } else if (body.promo_rate !== undefined && body.promo_rate === 0) {
      patch.promo_end_date = null;
    }
    if (body.capitalization !== undefined) patch.capitalization = body.capitalization;
    if (nextAccrualType === "daily_balance") {
      patch.min_balance_override_minor = null;
    } else if (body.min_balance_override_minor !== undefined) {
      patch.min_balance_override_minor = body.min_balance_override_minor;
    }
    if (body.payout_account_id !== undefined) {
      if (body.payout_account_id) {
        const { data: payoutAcc, error: payoutErr } = await auth.supabase
          .from("accounts")
          .select("id")
          .eq("id", body.payout_account_id)
          .eq("user_id", auth.userId)
          .is("deleted_at", null)
          .maybeSingle();
        if (payoutErr || !payoutAcc) {
          return c.json(
            { error: "INVALID_REFERENCE", message: "Referenced payout_account_id was not found" },
            400
          );
        }
      }
      patch.payout_account_id = body.payout_account_id;
    }
    if (body.payout_day !== undefined) patch.payout_day = body.payout_day;
    if (body.auto_accrual_mode !== undefined) patch.auto_accrual_mode = body.auto_accrual_mode;
    if (body.auto_accrual !== undefined) {
      patch.auto_accrual = body.auto_accrual;
      if (body.auto_accrual && !current.auto_accrual && !current.last_accrued_period) {
        patch.last_accrued_period = computeInitialLastAccruedPeriod(
          body.payout_day ?? current.payout_day,
          getTodayYmd()
        );
      }
    }

    const { data, error } = await auth.supabase
      .from("savings_rules")
      .update(patch)
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("*")
      .maybeSingle();

    if (error) {
      return c.json({ error: "SAVINGS_RULE_UPDATE_FAILED", message: error.message }, 500);
    }
    if (!data) {
      return c.json({ error: "SAVINGS_RULE_NOT_FOUND", message: "Savings rule not found" }, 404);
    }

    return c.json({ savings_rule: serializeSavingsRuleRow(data) }, 200);
  });

  router.openapi(runSavingsAccrualRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const body = c.req.valid("json") ?? {};
    const asOfDate = body.as_of_date ?? getTodayYmd();
    const [asOfYearStr, asOfMonthStr] = asOfDate.slice(0, 10).split("-");
    const asOfYear = Number(asOfYearStr ?? 1970);
    const asOfMonth = Number(asOfMonthStr ?? 1);
    const currentPeriodKey = `${asOfYear}-${String(asOfMonth).padStart(2, "0")}`;

    if (body.period_key && body.period_key >= currentPeriodKey) {
      return c.json(
        {
          error: "INVALID_PERIOD",
          message: "Interest accrual can only run for completed past months",
        },
        400
      );
    }

    let rulesQuery = auth.supabase
      .from("savings_rules")
      .select("*")
      .eq("user_id", auth.userId)
      .is("deleted_at", null);

    if (body.rule_id) {
      rulesQuery = rulesQuery.eq("id", body.rule_id);
    }

    const [rulesRes, accountsRes, categoriesRes, profileRes, txRows] = await Promise.all([
      rulesQuery,
      auth.supabase
        .from("accounts")
        .select("*")
        .eq("user_id", auth.userId)
        .is("deleted_at", null),
      auth.supabase
        .from("categories")
        .select("id, name, kind, is_passive")
        .eq("user_id", auth.userId)
        .eq("kind", "income")
        .eq("is_passive", true)
        .is("deleted_at", null),
      auth.supabase.from("profiles").select("locale").eq("id", auth.userId).maybeSingle(),
      loadAllConfirmedTransactions(auth.supabase, auth.userId),
    ]);

    if (rulesRes.error || accountsRes.error || categoriesRes.error) {
      return c.json(
        {
          error: "ACCRUAL_LOAD_FAILED",
          message:
            rulesRes.error?.message ??
            accountsRes.error?.message ??
            categoriesRes.error?.message ??
            "Failed to load data",
        },
        500
      );
    }

    const rules = (rulesRes.data ?? []).map(serializeSavingsRuleRow);
    if (body.rule_id && rules.length === 0) {
      return c.json({ error: "SAVINGS_RULE_NOT_FOUND", message: "Savings rule not found" }, 404);
    }

    const accounts = accountsRes.data ?? [];
    const accountMap = new Map(accounts.map((a) => [a.id, a]));
    const coreTxs = txRows.map((r) => toCoreTransaction(serializeTxRow(r)));
    const passiveCats = categoriesRes.data ?? [];
    const interestCat =
      passiveCats.find((cat) => {
        const lower = cat.name.toLowerCase();
        return (
          lower.includes("процент") ||
          lower.includes("вклад") ||
          lower.includes("interest")
        );
      }) ?? passiveCats[0] ?? null;
    const isEnglish = profileRes.data?.locale === "en";

    const created: Transaction[] = [];
    let skippedCount = 0;
    let evaluatedCount = 0;

    for (const rule of rules) {
      const account = accountMap.get(rule.account_id);
      if (!account || !account.is_active) {
        skippedCount += 1;
        continue;
      }

      const targetPeriod = body.rule_id
        ? (body.period_key ?? getPreviousPeriodKey(asOfYear, asOfMonth))
        : getDueSavingsAccrualPeriod(toCoreSavingsRule(rule), asOfDate);

      if (!targetPeriod) {
        skippedCount += 1;
        continue;
      }

      evaluatedCount += 1;
      const result = computeAccruedInterestForPeriod({
        account: toCoreAccount({
          ...account,
          type: account.type as Parameters<typeof toCoreAccount>[0]["type"],
        }),
        rule: toCoreSavingsRule(rule),
        transactions: coreTxs,
        periodKey: targetPeriod,
      });

      const nextLastAccrued =
        !rule.last_accrued_period || targetPeriod > rule.last_accrued_period
          ? targetPeriod
          : rule.last_accrued_period;

      if (result.interestMinor <= 0) {
        skippedCount += 1;
        if (nextLastAccrued !== rule.last_accrued_period) {
          await auth.supabase
            .from("savings_rules")
            .update({ last_accrued_period: nextLastAccrued })
            .eq("id", rule.id)
            .eq("user_id", auth.userId);
        }
        continue;
      }

      const externalHash = buildSavingsAccrualExternalHash(rule.id, targetPeriod);
      const { data: existingTx } = await auth.supabase
        .from("transactions")
        .select("id")
        .eq("user_id", auth.userId)
        .eq("external_hash", externalHash)
        .is("deleted_at", null)
        .maybeSingle();

      if (existingTx) {
        skippedCount += 1;
        if (nextLastAccrued !== rule.last_accrued_period) {
          await auth.supabase
            .from("savings_rules")
            .update({ last_accrued_period: nextLastAccrued })
            .eq("id", rule.id)
            .eq("user_id", auth.userId);
        }
        continue;
      }

      const payoutTarget =
        !rule.capitalization &&
        rule.payout_account_id &&
        accountMap.get(rule.payout_account_id)?.is_active
          ? rule.payout_account_id
          : rule.account_id;

      const comment = isEnglish
        ? `Interest for ${targetPeriod} · ${account.name}`
        : `Проценты за ${targetPeriod} · ${account.name}`;

      const { data: inserted, error: insertErr } = await auth.supabase
        .from("transactions")
        .insert({
          user_id: auth.userId,
          occurred_at: buildAccrualOccurredAt(targetPeriod, rule.payout_day),
          type: "passive_income",
          amount_minor: result.interestMinor,
          category_id: interestCat?.id ?? null,
          account_from_id: payoutTarget,
          account_to_id: null,
          comment,
          status: rule.auto_accrual_mode,
          source: "web",
          external_hash: externalHash,
        })
        .select("*")
        .single();

      if (insertErr) {
        if ((insertErr as { code?: string }).code === "23505") {
          skippedCount += 1;
        } else {
          return c.json({ error: "ACCRUAL_INSERT_FAILED", message: insertErr.message }, 500);
        }
      } else if (inserted) {
        created.push(serializeTxRow(inserted));
      }

      if (nextLastAccrued !== rule.last_accrued_period) {
        await auth.supabase
          .from("savings_rules")
          .update({ last_accrued_period: nextLastAccrued })
          .eq("id", rule.id)
          .eq("user_id", auth.userId);
      }
    }

    return c.json(
      {
        created,
        skipped_count: skippedCount,
        evaluated_count: evaluatedCount,
      },
      200
    );
  });

  router.openapi(deleteSavingsRuleRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const { id } = c.req.valid("param");
    const deletedAt = new Date().toISOString();

    const { data, error } = await auth.supabase
      .from("savings_rules")
      .update({ deleted_at: deletedAt })
      .eq("id", id)
      .eq("user_id", auth.userId)
      .is("deleted_at", null)
      .select("id, deleted_at")
      .maybeSingle();

    if (error) {
      return c.json({ error: "SAVINGS_RULE_DELETE_FAILED", message: error.message }, 500);
    }
    if (!data || !data.deleted_at) {
      return c.json({ error: "SAVINGS_RULE_NOT_FOUND", message: "Savings rule not found" }, 404);
    }

    return c.json({ id: data.id, deleted_at: data.deleted_at }, 200);
  });

  return router;
}
