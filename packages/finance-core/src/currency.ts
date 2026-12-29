import type { Account, ExchangeRatesConfig, Transaction } from "./types";

export const EXCHANGE_RATE_SCALE = 1_000_000;
const SCALE_BIGINT = BigInt(EXCHANGE_RATE_SCALE);

export interface ConvertedAmountResult {
  amountMinor: number;
  missingRate: boolean;
  rateMicro: number | null;
}

export interface ConvertedBalancesResult {
  convertedBalances: Record<string, number>;
  convertedAccounts: Account[];
  missingAccountIds: string[];
  missingCurrencies: string[];
}

export interface ConvertedTransactionsResult {
  convertedTransactions: Transaction[];
  missingTransactionIds: string[];
  missingCurrencies: string[];
}

export interface CurrencyConversionOptions {
  baseCurrency: string;
  exchangeRates?: ExchangeRatesConfig | null;
}

function normalizeCurrency(code: string | null | undefined, fallback = "RUB"): string {
  const cleaned = (code ?? "").trim().toUpperCase();
  return cleaned.length > 0 ? cleaned : fallback;
}

/**
 * Exact floor((2*n + d) / (2*d)) integer rounding for d > 0.
 * Matches JavaScript Math.round(x) = Math.floor(x + 0.5) for all positive & negative integers:
 * +2.5 -> +3, -2.5 -> -2, -0.5 -> 0, -0.6 -> -1.
 */
export function roundDivJs(numerator: bigint, denominator: bigint): bigint {
  if (denominator <= 0n) {
    throw new RangeError("denominator must be strictly positive");
  }
  const num2 = numerator * 2n + denominator;
  const den2 = denominator * 2n;
  let q = num2 / den2;
  const r = num2 % den2;
  if (r < 0n) {
    q -= 1n;
  }
  return q;
}

function getRawRateInConfigBase(
  currency: string,
  config: ExchangeRatesConfig,
): number | null {
  const cur = normalizeCurrency(currency);
  const cfgBase = normalizeCurrency(config.baseCurrency);
  if (cur === cfgBase) return EXCHANGE_RATE_SCALE;

  const manual = config.manualOverridesMicro?.[cur];
  if (typeof manual === "number" && Number.isFinite(manual) && manual > 0) {
    return Math.trunc(manual);
  }
  const auto = config.ratesMicro?.[cur];
  if (typeof auto === "number" && Number.isFinite(auto) && auto > 0) {
    return Math.trunc(auto);
  }
  return null;
}

/**
 * Resolves how many micro-units of `toCurrency` equal 1 unit of `fromCurrency`.
 * Supports automatic cross-rate calculation when `config.baseCurrency !== toCurrency`.
 */
export function resolveEffectiveRateMicro(
  fromCurrency: string,
  toCurrency: string,
  config: ExchangeRatesConfig | null | undefined,
): number | null {
  const from = normalizeCurrency(fromCurrency);
  const to = normalizeCurrency(toCurrency);
  if (from === to) return EXCHANGE_RATE_SCALE;
  if (!config) return null;

  const fromRate = getRawRateInConfigBase(from, config);
  const toRate = getRawRateInConfigBase(to, config);
  if (fromRate === null || toRate === null) return null;

  return Number(roundDivJs(BigInt(fromRate) * SCALE_BIGINT, BigInt(toRate)));
}

/**
 * Converts integer minor units from `fromCurrency` to `toCurrency` using exact BigInt
 * cross-rate division (`roundDivJs(amountMinor * fromRate, toRate)`).
 * Returns `amountMinor: 0, missingRate: true` when no rate is available so callers never
 * silently sum unconverted foreign amounts into base totals.
 */
export function convertMinorAmount(
  amountMinor: number,
  fromCurrency: string,
  toCurrency: string,
  config: ExchangeRatesConfig | null | undefined,
): ConvertedAmountResult {
  const from = normalizeCurrency(fromCurrency);
  const to = normalizeCurrency(toCurrency);
  if (from === to) {
    return {
      amountMinor: Math.trunc(amountMinor),
      missingRate: false,
      rateMicro: EXCHANGE_RATE_SCALE,
    };
  }
  if (!config) {
    return { amountMinor: 0, missingRate: true, rateMicro: null };
  }

  const fromRate = getRawRateInConfigBase(from, config);
  const toRate = getRawRateInConfigBase(to, config);
  if (fromRate === null || toRate === null) {
    return { amountMinor: 0, missingRate: true, rateMicro: null };
  }

  const converted = roundDivJs(BigInt(Math.trunc(amountMinor)) * BigInt(fromRate), BigInt(toRate));
  const rateMicro = Number(roundDivJs(BigInt(fromRate) * SCALE_BIGINT, BigInt(toRate)));
  return {
    amountMinor: Number(converted),
    missingRate: false,
    rateMicro,
  };
}

export function convertAccountBalancesToBase(
  accounts: Account[],
  nativeBalances: Record<string, number>,
  baseCurrency: string,
  config: ExchangeRatesConfig | null | undefined,
): ConvertedBalancesResult {
  const base = normalizeCurrency(baseCurrency);
  const convertedBalances: Record<string, number> = {};
  const missingAccountIds: string[] = [];
  const missingCurrencySet = new Set<string>();

  const convertedAccounts: Account[] = accounts.map((acc) => {
    const accCurrency = normalizeCurrency(acc.currency, base);
    if (acc.deletedAt) {
      return acc;
    }

    const nativeBal = nativeBalances[acc.id] ?? acc.initialBalanceMinor;
    const convBal = convertMinorAmount(nativeBal, accCurrency, base, config);
    convertedBalances[acc.id] = convBal.amountMinor;

    if (convBal.missingRate) {
      if (acc.isActive) {
        missingAccountIds.push(acc.id);
        missingCurrencySet.add(accCurrency);
      }
      return {
        ...acc,
        currency: base,
        initialBalanceMinor: 0,
        creditLimitMinor: 0,
        creditMinPaymentMinor: acc.creditMinPaymentMinor == null ? acc.creditMinPaymentMinor : 0,
      };
    }

    const convInit = convertMinorAmount(acc.initialBalanceMinor, accCurrency, base, config);
    const convLimit = convertMinorAmount(acc.creditLimitMinor, accCurrency, base, config);
    const convMin =
      acc.creditMinPaymentMinor == null
        ? acc.creditMinPaymentMinor
        : convertMinorAmount(acc.creditMinPaymentMinor, accCurrency, base, config).amountMinor;

    return {
      ...acc,
      currency: base,
      initialBalanceMinor: convInit.amountMinor,
      creditLimitMinor: convLimit.amountMinor,
      creditMinPaymentMinor: convMin,
    };
  });

  return {
    convertedBalances,
    convertedAccounts,
    missingAccountIds,
    missingCurrencies: Array.from(missingCurrencySet).sort(),
  };
}

export function convertTransactionsToBase(
  transactions: Transaction[],
  accounts: Account[],
  baseCurrency: string,
  config: ExchangeRatesConfig | null | undefined,
): ConvertedTransactionsResult {
  const base = normalizeCurrency(baseCurrency);
  const accountCurrencyById = new Map<string, string>();
  for (const acc of accounts) {
    accountCurrencyById.set(acc.id, normalizeCurrency(acc.currency, base));
  }

  const missingTransactionIds: string[] = [];
  const missingCurrencySet = new Set<string>();

  const convertedTransactions: Transaction[] = transactions.map((tx) => {
    const srcCurrency = tx.accountFromId
      ? (accountCurrencyById.get(tx.accountFromId) ?? base)
      : base;
    if (srcCurrency === base) {
      return tx;
    }

    const conv = convertMinorAmount(tx.amountMinor, srcCurrency, base, config);
    if (conv.missingRate) {
      if (!tx.deletedAt) {
        missingTransactionIds.push(tx.id);
        missingCurrencySet.add(srcCurrency);
      }
      return {
        ...tx,
        amountMinor: 0,
        ...(tx.splits ? { splits: tx.splits.map((s) => ({ ...s, amountMinor: 0 })) } : {}),
      };
    }
    if (!tx.splits || tx.splits.length === 0) {
      return { ...tx, amountMinor: conv.amountMinor };
    }
    const convertedSplits = tx.splits.map((s) =>
      s.deletedAt
        ? s
        : {
            ...s,
            amountMinor: convertMinorAmount(s.amountMinor, srcCurrency, base, config).amountMinor,
          },
    );
    let activeSum = 0;
    let largestIdx = -1;
    let largestVal = -1;
    for (let i = 0; i < convertedSplits.length; i += 1) {
      const s = convertedSplits[i]!;
      if (s.deletedAt) continue;
      activeSum += s.amountMinor;
      if (s.amountMinor >= largestVal) {
        largestVal = s.amountMinor;
        largestIdx = i;
      }
    }
    const diff = conv.amountMinor - activeSum;
    if (diff !== 0 && largestIdx >= 0) {
      const target = convertedSplits[largestIdx]!;
      convertedSplits[largestIdx] = {
        ...target,
        amountMinor: Math.max(0, target.amountMinor + diff),
      };
    }
    return { ...tx, amountMinor: conv.amountMinor, splits: convertedSplits };
  });

  return {
    convertedTransactions,
    missingTransactionIds,
    missingCurrencies: Array.from(missingCurrencySet).sort(),
  };
}

/**
 * Rebases an existing exchange-rate config to a new base currency so cross-rates and manual
 * overrides remain consistent immediately when the user switches `base_currency` in Settings.
 */
export function rebaseExchangeRates(
  config: ExchangeRatesConfig,
  newBaseCurrency: string,
): ExchangeRatesConfig {
  const oldBase = normalizeCurrency(config.baseCurrency);
  const nextBase = normalizeCurrency(newBaseCurrency);
  if (oldBase === nextBase) {
    return {
      ...config,
      baseCurrency: nextBase,
      ratesMicro: { ...config.ratesMicro },
      manualOverridesMicro: { ...config.manualOverridesMicro },
    };
  }

  const pivotRate = getRawRateInConfigBase(nextBase, config);
  if (pivotRate === null || pivotRate <= 0) {
    return {
      baseCurrency: nextBase,
      ratesMicro: {},
      manualOverridesMicro: {},
      updatedAt: config.updatedAt ?? null,
      source: config.source ?? null,
    };
  }

  const pivotBig = BigInt(pivotRate);
  const currencies = new Set<string>([
    oldBase,
    ...Object.keys(config.ratesMicro ?? {}).map((k) => normalizeCurrency(k)),
    ...Object.keys(config.manualOverridesMicro ?? {}).map((k) => normalizeCurrency(k)),
  ]);
  currencies.delete(nextBase);

  const nextRatesMicro: Record<string, number> = {};
  const nextManualMicro: Record<string, number> = {};

  for (const cur of currencies) {
    const oldAuto = cur === oldBase ? EXCHANGE_RATE_SCALE : config.ratesMicro?.[cur];
    if (typeof oldAuto === "number" && oldAuto > 0) {
      const rebased = Number(roundDivJs(BigInt(Math.trunc(oldAuto)) * SCALE_BIGINT, pivotBig));
      if (rebased > 0) nextRatesMicro[cur] = rebased;
    }

    const oldManual = config.manualOverridesMicro?.[cur];
    if (typeof oldManual === "number" && oldManual > 0) {
      const rebased = Number(roundDivJs(BigInt(Math.trunc(oldManual)) * SCALE_BIGINT, pivotBig));
      if (rebased > 0) nextManualMicro[cur] = rebased;
    }
  }

  return {
    baseCurrency: nextBase,
    ratesMicro: nextRatesMicro,
    manualOverridesMicro: nextManualMicro,
    updatedAt: config.updatedAt ?? null,
    source: config.source ?? null,
  };
}

/**
 * Parses a decimal string (e.g. "92.5", "0,2", "1 234.567891") strictly to integer micro-units
 * without floating-point arithmetic.
 */
export function parseRateToMicro(raw: string): number | null {
  const cleaned = raw.trim().replace(/[\s\u00A0\u202F]+/g, "").replace(",", ".");
  if (!/^\d+(\.\d+)?$/.test(cleaned)) return null;
  const [intPart = "0", fracPart = ""] = cleaned.split(".");
  const paddedFrac = (fracPart + "000000").slice(0, 6);
  const seventhDigit = Number(fracPart[6] ?? "0");
  let micro = BigInt(intPart) * SCALE_BIGINT + BigInt(paddedFrac);
  if (seventhDigit >= 5) {
    micro += 1n;
  }
  if (micro <= 0n || micro > BigInt(Number.MAX_SAFE_INTEGER)) return null;
  return Number(micro);
}

/**
 * Formats integer micro-units into a compact readable decimal string (e.g. 92500000 -> "92.5",
 * 185000 -> "0.185").
 */
export function formatRateFromMicro(rateMicro: number): string {
  const safe = Math.trunc(rateMicro);
  if (safe <= 0) return "0";
  const whole = Math.floor(safe / EXCHANGE_RATE_SCALE);
  const frac = String(safe % EXCHANGE_RATE_SCALE).padStart(6, "0").replace(/0+$/, "");
  if (!frac) return String(whole);
  return `${whole}.${frac}`;
}
