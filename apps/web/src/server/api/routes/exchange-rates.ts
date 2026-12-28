import { createRoute, OpenAPIHono } from "@hono/zod-openapi";
import {
  ErrorResponseSchema,
  EXCHANGE_RATE_SCALE,
  ExchangeRatesQuerySchema,
  ExchangeRatesResponseSchema,
} from "@strata/api-contract";
import { createRequireAuth } from "../middleware/auth";
import type { ApiDependencies, ApiEnv, FetchExchangeRatesResult } from "../types";

const AUTH_SECURITY: Array<Record<string, string[]>> = [{ bearerAuth: [] }, { cookieAuth: [] }];

export const SUPPORTED_EXCHANGE_CURRENCIES = ["RUB", "USD", "EUR", "KZT", "TRY", "GBP"] as const;
const CACHE_TTL_MS = 6 * 60 * 60 * 1000;
const FETCH_TIMEOUT_MS = 7_000;

interface CacheEntry {
  data: FetchExchangeRatesResult;
  expiresAt: number;
}

const rateCache = new Map<string, CacheEntry>();

function toPositiveMicro(value: number): number | null {
  if (!Number.isFinite(value) || value <= 0) return null;
  const scaled = Math.round(value * EXCHANGE_RATE_SCALE);
  return scaled > 0 && Number.isSafeInteger(scaled) ? scaled : null;
}

async function fetchJsonWithTimeout(url: string): Promise<unknown> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), FETCH_TIMEOUT_MS);
  try {
    const res = await fetch(url, {
      signal: controller.signal,
      headers: { Accept: "application/json" },
      cache: "no-store",
    });
    if (!res.ok) {
      throw new Error(`HTTP ${res.status} from ${url}`);
    }
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function fetchFromOpenErApi(base: string): Promise<FetchExchangeRatesResult> {
  const payload = (await fetchJsonWithTimeout(
    `https://open.er-api.com/v6/latest/${encodeURIComponent(base)}`
  )) as { result?: string; rates?: Record<string, number> };

  if (payload?.result !== "success" || !payload.rates || typeof payload.rates !== "object") {
    throw new Error("Invalid open.er-api response");
  }

  const ratesMicro: Record<string, number> = { [base]: EXCHANGE_RATE_SCALE };
  for (const code of SUPPORTED_EXCHANGE_CURRENCIES) {
    if (code === base) continue;
    const perBase = payload.rates[code];
    if (typeof perBase === "number" && Number.isFinite(perBase) && perBase > 0) {
      const micro = toPositiveMicro(1 / perBase);
      if (micro !== null) ratesMicro[code] = micro;
    }
  }

  if (Object.keys(ratesMicro).length < 2) {
    throw new Error("open.er-api returned insufficient currencies");
  }

  return {
    base_currency: base,
    rates_micro: ratesMicro,
    updated_at: new Date().toISOString(),
    source: "open_er_api",
  };
}

async function fetchFromCbrDaily(base: string): Promise<FetchExchangeRatesResult> {
  const payload = (await fetchJsonWithTimeout("https://www.cbr-xml-daily.ru/daily_json.js")) as {
    Valute?: Record<string, { Value?: number; Nominal?: number }>;
  };
  const valute = payload?.Valute;
  if (!valute || typeof valute !== "object") {
    throw new Error("Invalid cbr-xml-daily response");
  }

  const rubPerUnit: Record<string, number> = { RUB: 1 };
  for (const code of SUPPORTED_EXCHANGE_CURRENCIES) {
    if (code === "RUB") continue;
    const item = valute[code];
    if (
      item &&
      typeof item.Value === "number" &&
      typeof item.Nominal === "number" &&
      item.Value > 0 &&
      item.Nominal > 0
    ) {
      rubPerUnit[code] = item.Value / item.Nominal;
    }
  }

  const baseInRub = rubPerUnit[base];
  if (!baseInRub || baseInRub <= 0) {
    throw new Error(`CBR daily feed missing base currency ${base}`);
  }

  const ratesMicro: Record<string, number> = { [base]: EXCHANGE_RATE_SCALE };
  for (const code of SUPPORTED_EXCHANGE_CURRENCIES) {
    if (code === base) continue;
    const unitInRub = rubPerUnit[code];
    if (unitInRub && unitInRub > 0) {
      const micro = toPositiveMicro(unitInRub / baseInRub);
      if (micro !== null) ratesMicro[code] = micro;
    }
  }

  if (Object.keys(ratesMicro).length < 2) {
    throw new Error("cbr-xml-daily returned insufficient currencies");
  }

  return {
    base_currency: base,
    rates_micro: ratesMicro,
    updated_at: new Date().toISOString(),
    source: "cbr_daily",
  };
}

async function defaultFetchExchangeRates(base: string): Promise<FetchExchangeRatesResult> {
  const now = Date.now();
  const cached = rateCache.get(base);
  if (cached && cached.expiresAt > now) {
    return {
      ...cached.data,
      source: "cache",
    };
  }

  let result: FetchExchangeRatesResult;
  try {
    result = await fetchFromOpenErApi(base);
  } catch {
    result = await fetchFromCbrDaily(base);
  }

  rateCache.set(base, { data: result, expiresAt: now + CACHE_TTL_MS });
  return result;
}

const getExchangeRatesRoute = createRoute({
  method: "get",
  path: "/exchange-rates",
  tags: ["Currencies"],
  summary: "Fetch latest market exchange rates (cached 6h, scaled by 1_000_000)",
  security: AUTH_SECURITY,
  request: {
    query: ExchangeRatesQuerySchema,
  },
  responses: {
    200: {
      description: "Latest exchange rates in integer micro-units per 1 unit of foreign currency",
      content: { "application/json": { schema: ExchangeRatesResponseSchema } },
    },
    401: {
      description: "Authentication required",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
    502: {
      description: "All upstream exchange-rate providers failed",
      content: { "application/json": { schema: ErrorResponseSchema } },
    },
  },
});

export function createExchangeRatesRouter(deps: ApiDependencies) {
  const router = new OpenAPIHono<ApiEnv>();
  const requireAuth = createRequireAuth(deps);
  const fetcher = deps.fetchExchangeRates ?? defaultFetchExchangeRates;

  router.use("/exchange-rates", requireAuth);

  router.openapi(getExchangeRatesRoute, async (c) => {
    const auth = c.get("auth");
    if (!auth) {
      return c.json({ error: "UNAUTHORIZED", message: "Authentication required" }, 401);
    }

    const query = c.req.valid("query");
    let base = query.base;
    if (!base) {
      const { data: profileRow } = await auth.supabase
        .from("profiles")
        .select("base_currency")
        .eq("id", auth.userId)
        .maybeSingle();
      base = (profileRow?.base_currency ?? "RUB").toUpperCase();
    }

    try {
      const result = await fetcher(base);
      return c.json(
        {
          base_currency: result.base_currency,
          rates_micro: result.rates_micro,
          updated_at: result.updated_at,
          source: result.source,
        },
        200
      );
    } catch (err) {
      return c.json(
        {
          error: "EXCHANGE_RATES_UNAVAILABLE",
          message:
            err instanceof Error ? err.message : "Failed to fetch live exchange rates",
        },
        502
      );
    }
  });

  return router;
}
