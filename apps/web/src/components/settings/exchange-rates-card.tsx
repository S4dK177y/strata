"use client";

import { useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { Coins, RefreshCw, RotateCcw } from "lucide-react";
import { toast } from "sonner";
import type { ExchangeRatesSettings } from "@strata/api-contract";
import {
  formatRateFromMicro,
  parseRateToMicro,
  rebaseExchangeRates,
  resolveEffectiveRateMicro,
} from "@strata/finance-core";
import { SUPPORTED_CURRENCIES } from "@/components/onboarding/starter-templates";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";

interface ExchangeRatesCardProps {
  baseCurrency: string;
  initialRates: ExchangeRatesSettings | undefined;
}

export function ExchangeRatesCard({ baseCurrency, initialRates }: ExchangeRatesCardProps) {
  const router = useRouter();
  const { locale, t } = useI18n();

  const normalizedBase = (baseCurrency || "RUB").toUpperCase();

  const effectiveInitial = useMemo<ExchangeRatesSettings>(() => {
    const baseCfg: ExchangeRatesSettings = initialRates ?? {
      baseCurrency: normalizedBase,
      ratesMicro: {},
      manualOverridesMicro: {},
      updatedAt: null,
      source: null,
    };
    if (baseCfg.baseCurrency.toUpperCase() === normalizedBase) {
      return baseCfg;
    }
    const rebased = rebaseExchangeRates(baseCfg, normalizedBase);
    return {
      baseCurrency: rebased.baseCurrency,
      ratesMicro: rebased.ratesMicro,
      manualOverridesMicro: rebased.manualOverridesMicro,
      updatedAt: rebased.updatedAt ?? null,
      source: rebased.source ?? null,
    };
  }, [initialRates, normalizedBase]);

  const [ratesState, setRatesState] = useState<ExchangeRatesSettings>(effectiveInitial);
  const [draftInputs, setDraftInputs] = useState<Record<string, string>>(() => {
    const map: Record<string, string> = {};
    for (const [code, micro] of Object.entries(effectiveInitial.manualOverridesMicro ?? {})) {
      map[code] = formatRateFromMicro(micro);
    }
    return map;
  });
  const [refreshing, setRefreshing] = useState(false);
  const [saving, setSaving] = useState(false);

  const otherCurrencies = useMemo(
    () => SUPPORTED_CURRENCIES.filter((cur) => cur.code !== normalizedBase),
    [normalizedBase]
  );

  async function persistRates(next: ExchangeRatesSettings, successToast: string) {
    const res = await apiFetch("/api/v1/me", {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        wrapped_settings: {
          exchangeRates: next,
        },
      }),
    });
    if (!res.ok) {
      if (res.status === 401) {
        router.push("/login?reason=session_revoked");
        router.refresh();
        return false;
      }
      toast.error(t.errors.generic);
      return false;
    }
    setRatesState(next);
    toast.success(successToast);
    router.refresh();
    return true;
  }

  async function handleRefreshRates() {
    setRefreshing(true);
    try {
      const res = await apiFetch(
        `/api/v1/exchange-rates?base=${encodeURIComponent(normalizedBase)}`
      );
      if (!res.ok) {
        toast.error(t.currency.refreshFailedToast);
        return;
      }
      const data = (await res.json()) as {
        base_currency: string;
        rates_micro: Record<string, number>;
        updated_at: string;
        source: string;
      };
      const next: ExchangeRatesSettings = {
        baseCurrency: data.base_currency,
        ratesMicro: data.rates_micro,
        manualOverridesMicro: { ...ratesState.manualOverridesMicro },
        updatedAt: data.updated_at,
        source: data.source,
      };
      await persistRates(next, t.currency.refreshedToast);
    } catch {
      toast.error(t.currency.refreshFailedToast);
    } finally {
      setRefreshing(false);
    }
  }

  async function handleSaveOverrides() {
    const nextOverrides: Record<string, number> = {};
    for (const cur of otherCurrencies) {
      const raw = (draftInputs[cur.code] ?? "").trim();
      if (!raw) continue;
      const micro = parseRateToMicro(raw);
      if (micro === null) {
        toast.error(`${cur.code}: ${t.currency.invalidRate}`);
        return;
      }
      nextOverrides[cur.code] = micro;
    }

    setSaving(true);
    try {
      const next: ExchangeRatesSettings = {
        ...ratesState,
        baseCurrency: normalizedBase,
        manualOverridesMicro: nextOverrides,
      };
      await persistRates(next, t.currency.savedToast);
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setSaving(false);
    }
  }

  const formattedUpdatedAt = useMemo(() => {
    if (!ratesState.updatedAt) return t.currency.neverUpdated;
    const d = new Date(ratesState.updatedAt);
    if (Number.isNaN(d.getTime())) return t.currency.neverUpdated;
    const formatted = new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
      dateStyle: "short",
      timeStyle: "short",
    }).format(d);
    return t.currency.updatedAt.replace("{time}", formatted);
  }, [ratesState.updatedAt, locale, t.currency.neverUpdated, t.currency.updatedAt]);

  return (
    <Card id="exchange-rates" className="scroll-mt-24 space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <CardHeader className="min-w-0 flex-1 space-y-1 p-0">
          <CardTitle className="flex items-center gap-2 text-lg">
            <Coins
              className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
              strokeWidth={1.75}
              aria-hidden="true"
            />
            {t.currency.cardTitle}
          </CardTitle>
          <CardDescription>
            {t.currency.cardSubtitle.replace("{base}", normalizedBase)}
          </CardDescription>
          <p className="text-xs text-[var(--strata-text-muted)]">{formattedUpdatedAt}</p>
        </CardHeader>

        <Button
          type="button"
          variant="secondary"
          disabled={refreshing || saving}
          onClick={() => void handleRefreshRates()}
          className="w-full shrink-0 sm:w-auto"
        >
          <RefreshCw
            className={refreshing ? "h-4 w-4 animate-spin" : "h-4 w-4"}
            strokeWidth={1.75}
            aria-hidden="true"
          />
          {refreshing ? t.currency.refreshing : t.currency.refreshButton}
        </Button>
      </div>

      <div className="divide-y divide-[var(--strata-border-subtle)] rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)]/60">
        {otherCurrencies.map((cur) => {
          const hasManual =
            typeof ratesState.manualOverridesMicro?.[cur.code] === "number" &&
            ratesState.manualOverridesMicro[cur.code]! > 0;
          const effectiveMicro = resolveEffectiveRateMicro(
            cur.code,
            normalizedBase,
            ratesState
          );
          const effectiveDisplay = effectiveMicro
            ? formatRateFromMicro(effectiveMicro)
            : "—";

          return (
            <div
              key={cur.code}
              className="flex flex-col gap-2.5 px-3.5 py-3 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="min-w-0 space-y-0.5">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="text-sm font-bold text-[var(--strata-text-primary)]">
                    {cur.code}
                  </span>
                  {hasManual ? (
                    <Badge tone="warn">{t.currency.sourceManual}</Badge>
                  ) : effectiveMicro ? (
                    <Badge tone="ok">
                      {t.currency.sourceAuto.replace(
                        "{source}",
                        ratesState.source === "cbr_daily"
                          ? "CBR"
                          : ratesState.source === "cache"
                            ? "cache"
                            : "ER-API"
                      )}
                    </Badge>
                  ) : (
                    <Badge tone="danger">{t.currency.sourceMissing}</Badge>
                  )}
                </div>
                <div className="strata-mono text-xs text-[var(--strata-text-muted)]">
                  {t.currency.pairHint
                    .replace("{code}", cur.code)
                    .replace("{value}", effectiveDisplay)
                    .replace("{base}", normalizedBase)}
                </div>
              </div>

              <div className="flex items-center gap-2 sm:w-48">
                <Input
                  type="text"
                  inputMode="decimal"
                  aria-label={`${cur.code} → ${normalizedBase}`}
                  value={draftInputs[cur.code] ?? ""}
                  onChange={(e) =>
                    setDraftInputs((prev) => ({ ...prev, [cur.code]: e.target.value }))
                  }
                  placeholder={
                    ratesState.ratesMicro?.[cur.code]
                      ? formatRateFromMicro(ratesState.ratesMicro[cur.code]!)
                      : t.currency.overridePlaceholder
                  }
                  className="h-9 min-w-0 flex-1 text-right text-sm"
                />
                {(draftInputs[cur.code] ?? "").trim().length > 0 || hasManual ? (
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    title={t.currency.resetOverride}
                    aria-label={`${t.currency.resetOverride} ${cur.code}`}
                    onClick={() =>
                      setDraftInputs((prev) => {
                        const copy = { ...prev };
                        delete copy[cur.code];
                        return copy;
                      })
                    }
                    className="h-9 w-9 shrink-0 rounded-xl"
                  >
                    <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                  </Button>
                ) : null}
              </div>
            </div>
          );
        })}
      </div>

      <Button
        type="button"
        disabled={saving || refreshing}
        onClick={() => void handleSaveOverrides()}
        className="w-full sm:w-auto"
      >
        {saving ? t.currency.saving : t.currency.saveOverrides}
      </Button>
    </Card>
  );
}
