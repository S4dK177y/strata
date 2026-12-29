"use client";

import { useId, useMemo, useSyncExternalStore } from "react";
import {
  AlertTriangle,
  CalendarClock,
  CreditCard,
  Repeat,
  Sparkles,
  TrendingDown,
  TrendingUp,
} from "lucide-react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import type {
  CashflowForecastEvent,
  CashflowForecastEventKind,
  CashflowForecastHorizon,
  CashflowForecastResult,
} from "@strata/finance-core";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { AmountText } from "@/components/ui/amount-text";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { useI18n } from "@/lib/i18n/client";
import { cn } from "@/lib/utils";

interface CashflowForecastSectionProps {
  forecast: CashflowForecastResult;
  horizonDays: CashflowForecastHorizon;
  onChangeHorizon: (horizon: CashflowForecastHorizon) => void;
  baseCurrency: string;
}

interface ForecastChartDatum {
  date: string;
  label: string;
  balanceMinor: number;
  deltaMinor: number;
  eventsCount: number;
}

const emptySubscribe = () => () => {};

function useIsMounted(): boolean {
  return useSyncExternalStore(
    emptySubscribe,
    () => true,
    () => false
  );
}

function formatShortDate(isoDate: string, locale: "ru" | "en"): string {
  const [y, m, d] = isoDate.slice(0, 10).split("-").map(Number);
  const dt = new Date(Date.UTC(y ?? 1970, (m ?? 1) - 1, d ?? 1));
  return new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
    day: "numeric",
    month: "short",
    timeZone: "UTC",
  }).format(dt);
}

function formatCompactMinor(minor: number, locale: "ru" | "en", privacyBlur: boolean): string {
  if (privacyBlur) return "•••";
  const major = Math.trunc(minor / 100);
  if (major === 0) return "0";
  return new Intl.NumberFormat(locale === "ru" ? "ru-RU" : "en-US", {
    notation: "compact",
    maximumFractionDigits: 1,
  }).format(major);
}

interface TooltipPayloadProps {
  active?: boolean;
  payload?: ReadonlyArray<{ payload?: ForecastChartDatum }>;
  baseCurrency: string;
  locale: "ru" | "en";
  balanceLabel: string;
  deltaLabel: string;
}

function ForecastTooltipContent({
  active,
  payload,
  baseCurrency,
  locale,
  balanceLabel,
  deltaLabel,
}: TooltipPayloadProps) {
  if (!active || !payload || payload.length === 0) return null;
  const datum = payload[0]?.payload;
  if (!datum) return null;

  return (
    <div className="strata-frosted min-w-44 space-y-1.5 rounded-2xl p-3 text-xs shadow-lg">
      <div className="font-bold text-[var(--strata-text-primary)]">
        {formatShortDate(datum.date, locale)}
      </div>
      <div className="flex items-center justify-between gap-4">
        <span className="text-[var(--strata-text-secondary)]">{balanceLabel}</span>
        <AmountText
          minor={datum.balanceMinor}
          currency={baseCurrency}
          className={cn(
            "font-bold",
            datum.balanceMinor < 0
              ? "text-[var(--strata-money-expense)]"
              : "text-[var(--strata-text-primary)]"
          )}
        />
      </div>
      {datum.deltaMinor !== 0 ? (
        <div className="flex items-center justify-between gap-4">
          <span className="text-[var(--strata-text-secondary)]">{deltaLabel}</span>
          <AmountText
            minor={datum.deltaMinor}
            currency={baseCurrency}
            showSign
            className={cn(
              "font-semibold",
              datum.deltaMinor > 0
                ? "text-[var(--strata-money-income)]"
                : "text-[var(--strata-money-expense)]"
            )}
          />
        </div>
      ) : null}
    </div>
  );
}

function EventKindIcon({ kind }: { kind: CashflowForecastEventKind }) {
  if (kind === "savings_interest") {
    return (
      <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-[color-mix(in_srgb,var(--strata-money-income)_14%,transparent)] text-[var(--strata-money-income)]">
        <Sparkles className="h-4 w-4" aria-hidden="true" />
      </span>
    );
  }
  if (kind === "credit_payment") {
    return (
      <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-[color-mix(in_srgb,var(--strata-radar-warn)_16%,transparent)] text-[var(--strata-radar-warn)]">
        <CreditCard className="h-4 w-4" aria-hidden="true" />
      </span>
    );
  }
  return (
    <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-[color-mix(in_srgb,var(--strata-accent-primary)_14%,transparent)] text-[var(--strata-accent-primary)]">
      <Repeat className="h-4 w-4" aria-hidden="true" />
    </span>
  );
}

export function CashflowForecastSection({
  forecast,
  horizonDays,
  onChangeHorizon,
  baseCurrency,
}: CashflowForecastSectionProps) {
  const { t, locale } = useI18n();
  const { privacyBlur } = usePrivacy();
  const mounted = useIsMounted();
  const gradId = useId().replace(/:/g, "");

  const chartData = useMemo<ForecastChartDatum[]>(
    () =>
      forecast.points.map((pt) => ({
        date: pt.date,
        label: formatShortDate(pt.date, locale),
        balanceMinor: pt.balanceMinor,
        deltaMinor: pt.deltaMinor,
        eventsCount: pt.events.length,
      })),
    [forecast.points, locale]
  );

  const kindLabel = (ev: CashflowForecastEvent) => {
    if (ev.kind === "savings_interest") return t.plans.forecast.kindSavings;
    if (ev.kind === "credit_payment") return t.plans.forecast.kindCredit;
    return t.plans.forecast.kindRecurring;
  };

  const strokeColor = forecast.hasCashGap
    ? "var(--strata-money-expense)"
    : "var(--strata-accent-primary)";

  const tickInterval = horizonDays === 30 ? 5 : 14;

  return (
    <div className="space-y-4">
      {/* Horizon Header Card */}
      <Card className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between sm:p-5">
        <div className="min-w-0 space-y-1">
          <div className="flex items-center gap-2">
            <CalendarClock
              className="h-4 w-4 shrink-0 text-[var(--strata-accent-primary)]"
              aria-hidden="true"
            />
            <h2 className="text-base font-bold text-[var(--strata-text-primary)]">
              {t.plans.forecast.title}
            </h2>
          </div>
          <p className="text-xs text-[var(--strata-text-secondary)]">
            {t.plans.forecast.subtitle}
          </p>
        </div>

        <div
          role="group"
          aria-label={t.plans.forecast.horizonLabel}
          className="inline-flex shrink-0 items-center gap-1 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] p-1"
        >
          {([30, 90] as const).map((h) => {
            const active = horizonDays === h;
            return (
              <button
                key={h}
                type="button"
                data-testid={`forecast-horizon-${h}`}
                aria-pressed={active}
                onClick={() => onChangeHorizon(h)}
                className={cn(
                  "rounded-xl px-3 py-1.5 text-xs font-semibold transition",
                  active
                    ? "bg-[var(--strata-accent-primary)] text-[var(--strata-text-on-accent)] shadow-sm"
                    : "text-[var(--strata-text-secondary)] hover:text-[var(--strata-text-primary)]"
                )}
              >
                {t.plans.forecast.daysChip.replace("{days}", String(h))}
              </button>
            );
          })}
        </div>
      </Card>

      {/* Cash Gap Warning */}
      {forecast.hasCashGap && forecast.firstCashGapDate ? (
        <div
          role="status"
          data-testid="forecast-cash-gap-alert"
          className="flex items-start gap-3 rounded-2xl border border-[color-mix(in_srgb,var(--strata-money-expense)_40%,transparent)] bg-[color-mix(in_srgb,var(--strata-money-expense)_10%,transparent)] p-3.5 text-sm"
        >
          <AlertTriangle
            className="mt-0.5 h-5 w-5 shrink-0 text-[var(--strata-money-expense)]"
            aria-hidden="true"
          />
          <div className="min-w-0 space-y-0.5">
            <div className="font-bold text-[var(--strata-money-expense)]">
              {t.plans.forecast.cashGapTitle}
            </div>
            <p className="text-xs leading-relaxed text-[var(--strata-text-primary)]">
              {t.plans.forecast.cashGapBody
                .replace("{date}", formatShortDate(forecast.firstCashGapDate, locale))
                .replace("{minDate}", formatShortDate(forecast.minBalanceDate, locale))}{" "}
              <AmountText
                minor={-forecast.cashGapShortfallMinor}
                currency={baseCurrency}
                className="font-bold text-[var(--strata-money-expense)]"
              />
            </p>
          </div>
        </div>
      ) : null}

      {/* Missing FX notice */}
      {forecast.missingCurrencies.length > 0 ? (
        <div className="flex items-center gap-2 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] px-3.5 py-2.5 text-xs text-[var(--strata-text-secondary)]">
          <AlertTriangle
            className="h-4 w-4 shrink-0 text-[var(--strata-radar-warn)]"
            aria-hidden="true"
          />
          <span>
            {t.plans.forecast.missingFxWarning.replace(
              "{currencies}",
              forecast.missingCurrencies.join(", ")
            )}
          </span>
        </div>
      ) : null}

      {/* 4 KPI tiles */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Card className="space-y-1 p-3.5 sm:p-4">
          <div className="text-[11px] font-semibold uppercase tracking-wide text-[var(--strata-text-secondary)]">
            {t.plans.forecast.kpiStart}
          </div>
          <div className="text-base font-extrabold text-[var(--strata-text-primary)] sm:text-lg">
            <AmountText minor={forecast.startingLiquidMinor} currency={baseCurrency} />
          </div>
        </Card>

        <Card className="space-y-1 p-3.5 sm:p-4">
          <div className="text-[11px] font-semibold uppercase tracking-wide text-[var(--strata-text-secondary)]">
            {t.plans.forecast.kpiEnd}
          </div>
          <div
            className={cn(
              "text-base font-extrabold sm:text-lg",
              forecast.endingLiquidMinor < 0
                ? "text-[var(--strata-money-expense)]"
                : "text-[var(--strata-text-primary)]"
            )}
          >
            <AmountText minor={forecast.endingLiquidMinor} currency={baseCurrency} />
          </div>
        </Card>

        <Card className="space-y-1 p-3.5 sm:p-4">
          <div className="flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wide text-[var(--strata-text-secondary)]">
            <TrendingUp
              className="h-3.5 w-3.5 text-[var(--strata-money-income)]"
              aria-hidden="true"
            />
            <span className="truncate">{t.plans.forecast.kpiInflow}</span>
          </div>
          <div className="text-base font-extrabold text-[var(--strata-money-income)] sm:text-lg">
            <AmountText minor={forecast.totalInflowMinor} currency={baseCurrency} showSign />
          </div>
        </Card>

        <Card className="space-y-1 p-3.5 sm:p-4">
          <div className="flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wide text-[var(--strata-text-secondary)]">
            <TrendingDown
              className="h-3.5 w-3.5 text-[var(--strata-money-expense)]"
              aria-hidden="true"
            />
            <span className="truncate">{t.plans.forecast.kpiOutflow}</span>
          </div>
          <div className="text-base font-extrabold text-[var(--strata-money-expense)] sm:text-lg">
            <AmountText
              minor={forecast.totalOutflowMinor > 0 ? -forecast.totalOutflowMinor : 0}
              currency={baseCurrency}
            />
          </div>
        </Card>
      </div>

      {/* Liquid Balance Projection Chart */}
      <Card className="space-y-3 p-4 sm:p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-bold text-[var(--strata-text-primary)]">
              {t.plans.forecast.chartTitle}
            </h3>
            <p className="text-xs text-[var(--strata-text-secondary)]">
              {t.plans.forecast.minBalanceLine.replace(
                "{date}",
                formatShortDate(forecast.minBalanceDate, locale)
              )}{" "}
              <AmountText
                minor={forecast.minBalanceMinor}
                currency={baseCurrency}
                className={cn(
                  "font-semibold",
                  forecast.minBalanceMinor < 0
                    ? "text-[var(--strata-money-expense)]"
                    : "text-[var(--strata-text-primary)]"
                )}
              />
            </p>
          </div>
          <Badge tone={forecast.hasCashGap ? "danger" : "ok"}>
            {forecast.hasCashGap ? t.plans.forecast.statusGap : t.plans.forecast.statusSafe}
          </Badge>
        </div>

        <div className="h-60 w-full min-w-0 sm:h-72">
          {mounted ? (
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={chartData} margin={{ top: 10, right: 8, left: 0, bottom: 0 }}>
                <defs>
                  <linearGradient id={`forecastGrad-${gradId}`} x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={strokeColor} stopOpacity={0.32} />
                    <stop offset="95%" stopColor={strokeColor} stopOpacity={0.02} />
                  </linearGradient>
                </defs>
                <CartesianGrid
                  stroke="var(--strata-border-subtle)"
                  strokeDasharray="3 3"
                  vertical={false}
                />
                <XAxis
                  dataKey="label"
                  interval={tickInterval}
                  tick={{ fill: "var(--strata-text-secondary)", fontSize: 11 }}
                  axisLine={false}
                  tickLine={false}
                />
                <YAxis
                  width={54}
                  tickFormatter={(val: number) => formatCompactMinor(val, locale, privacyBlur)}
                  tick={{ fill: "var(--strata-text-secondary)", fontSize: 11 }}
                  axisLine={false}
                  tickLine={false}
                />
                <ReferenceLine
                  y={0}
                  stroke="var(--strata-money-expense)"
                  strokeDasharray="4 4"
                  strokeOpacity={forecast.hasCashGap ? 0.9 : 0.35}
                />
                <Tooltip
                  content={
                    <ForecastTooltipContent
                      baseCurrency={baseCurrency}
                      locale={locale}
                      balanceLabel={t.plans.forecast.tooltipBalance}
                      deltaLabel={t.plans.forecast.tooltipDelta}
                    />
                  }
                />
                <Area
                  type="monotone"
                  dataKey="balanceMinor"
                  stroke={strokeColor}
                  strokeWidth={2.5}
                  fill={`url(#forecastGrad-${gradId})`}
                  isAnimationActive={false}
                />
              </AreaChart>
            </ResponsiveContainer>
          ) : (
            <div className="strata-skeleton h-full w-full rounded-2xl bg-[var(--strata-bg-elevated)]" />
          )}
        </div>
      </Card>

      {/* Upcoming Forecast Events */}
      <Card className="space-y-3 p-4 sm:p-5">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-sm font-bold text-[var(--strata-text-primary)]">
            {t.plans.forecast.eventsTitle}
          </h3>
          <span className="strata-mono text-xs font-semibold text-[var(--strata-text-secondary)]">
            {forecast.events.length}
          </span>
        </div>

        {forecast.events.length === 0 ? (
          <p className="rounded-2xl border border-dashed border-[var(--strata-border-subtle)] px-4 py-8 text-center text-sm text-[var(--strata-text-secondary)]">
            {t.plans.forecast.empty}
          </p>
        ) : (
          <ul className="divide-y divide-[var(--strata-border-subtle)]">
            {forecast.events.map((ev) => (
              <li key={ev.id} className="flex items-center gap-3 py-2.5 first:pt-0 last:pb-0">
                <EventKindIcon kind={ev.kind} />
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span className="truncate text-sm font-semibold text-[var(--strata-text-primary)]">
                      {ev.title}
                    </span>
                    <Badge tone="default" className="text-[10px]">
                      {kindLabel(ev)}
                    </Badge>
                    {ev.isPartial ? (
                      <Badge tone="warn" className="text-[10px]">
                        {t.plans.forecast.partialBadge}
                      </Badge>
                    ) : null}
                  </div>
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {formatShortDate(ev.date, locale)}
                  </div>
                </div>
                <AmountText
                  minor={ev.amountMinor}
                  currency={baseCurrency}
                  showSign
                  className={cn(
                    "shrink-0 text-sm font-bold",
                    ev.amountMinor >= 0
                      ? "text-[var(--strata-money-income)]"
                      : "text-[var(--strata-money-expense)]"
                  )}
                />
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}
