"use client";

import { useCallback, useEffect, useRef, useState, type TouchEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft,
  Award,
  BarChart3,
  Calendar,
  ChevronLeft,
  ChevronRight,
  Clock,
  Coffee,
  CreditCard,
  Download,
  Eye,
  EyeOff,
  Handshake,
  ShieldCheck,
  SlidersHorizontal,
  TrendingUp,
  Tv,
  Utensils,
} from "lucide-react";
import { toast } from "sonner";
import type { WrappedResponse, WrappedSettings } from "@strata/api-contract";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { AmountText } from "@/components/ui/amount-text";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";
import { useSyncedState } from "@/lib/use-synced-state";
import { cn } from "@/lib/utils";
import {
  renderWrappedShareCardBlob,
  shareOrDownloadPng,
} from "@/lib/wrapped-share-card";
import { WrappedSettingsDialog } from "./wrapped-settings-dialog";

const TOTAL_SLIDES = 9;

interface WrappedClientProps {
  initialData: WrappedResponse;
}

export function WrappedClient({ initialData }: WrappedClientProps) {
  const router = useRouter();
  const { locale, t } = useI18n();
  const { privacyBlur, togglePrivacyBlur } = usePrivacy();

  const [data, setData] = useSyncedState<WrappedResponse>(initialData);
  const [slideIdx, setSlideIdx] = useState(0);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [sharing, setSharing] = useState(false);
  const [loadingYear, setLoadingYear] = useState(false);
  const touchStartRef = useRef<{ x: number; y: number } | null>(null);

  const { report, currency } = data;
  const titleLabel =
    t.wrapped.titles[report.titleKey as keyof typeof t.wrapped.titles] ??
    report.titleKey;
  const titleDesc =
    t.wrapped.titleDescs[report.titleKey as keyof typeof t.wrapped.titleDescs] ?? "";
  const disciplineLabel =
    t.wrapped.disciplineRanks[
      report.disciplineRankKey as keyof typeof t.wrapped.disciplineRanks
    ] ?? report.disciplineRankKey;

  const formatMonth = useCallback(
    (month: number) => {
      try {
        return new Intl.DateTimeFormat(locale === "ru" ? "ru-RU" : "en-US", {
          month: "long",
        }).format(new Date(Date.UTC(report.year, month - 1, 1)));
      } catch {
        return String(month);
      }
    },
    [locale, report.year]
  );

  const goNext = useCallback(() => {
    setSlideIdx((prev) => Math.min(TOTAL_SLIDES - 1, prev + 1));
  }, []);

  const goPrev = useCallback(() => {
    setSlideIdx((prev) => Math.max(0, prev - 1));
  }, []);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (settingsOpen) return;
      if (e.key === "ArrowRight") {
        e.preventDefault();
        goNext();
      } else if (e.key === "ArrowLeft") {
        e.preventDefault();
        goPrev();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [goNext, goPrev, settingsOpen]);

  async function refreshYear(year: number, resetSlide = true) {
    setLoadingYear(true);
    try {
      const res = await apiFetch(`/api/v1/wrapped?year=${year}`);
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      const next = (await res.json()) as WrappedResponse;
      setData(next);
      if (resetSlide) {
        setSlideIdx(0);
        router.replace(`/wrapped?year=${year}`);
      }
    } finally {
      setLoadingYear(false);
    }
  }

  async function handleSettingsSaved(patch: Partial<WrappedSettings>) {
    setData((prev) => ({
      ...prev,
      settings: { ...prev.settings, ...patch },
    }));
    await refreshYear(data.year, false);
  }

  async function handleShareCard() {
    setSharing(true);
    try {
      const blob = await renderWrappedShareCardBlob({
        report,
        currency,
        locale,
        privacyBlur,
        labels: {
          brandSubtitle: t.wrapped.share.brandSubtitle,
          titleLabel: t.wrapped.share.titleLabel,
          titleValue: titleLabel,
          incomeLabel: t.wrapped.labels.income,
          expenseLabel: t.wrapped.labels.expense,
          savingsRateLabel: t.wrapped.labels.savingsRate,
          topCategoryLabel: t.wrapped.share.topCategoryLabel,
          passiveLabel: t.wrapped.share.passiveLabel,
          coffeesUnit: t.wrapped.share.coffeesUnit,
          disciplineLabel: t.wrapped.share.disciplineLabel,
          disciplineValue: disciplineLabel,
          autonomyLabel: t.wrapped.share.autonomyLabel,
          autonomyMonthsUnit: t.wrapped.labels.monthsUnit,
          redactedHint: t.wrapped.share.redactedHint,
          footer: t.wrapped.share.footer,
        },
      });
      const mode = await shareOrDownloadPng(
        blob,
        `strata-wrapped-${report.year}.png`,
        `Strata Wrapped ${report.year}`,
        t.wrapped.share.shareText.replace("{year}", String(report.year))
      );
      toast.success(
        mode === "shared"
          ? t.wrapped.share.sharedToast
          : t.wrapped.share.downloadedToast
      );
    } catch {
      toast.error(t.wrapped.share.errorToast);
    } finally {
      setSharing(false);
    }
  }

  function onTouchStart(e: TouchEvent<HTMLDivElement>) {
    const touch = e.touches[0];
    if (!touch) return;
    touchStartRef.current = { x: touch.clientX, y: touch.clientY };
  }

  function onTouchEnd(e: TouchEvent<HTMLDivElement>) {
    const start = touchStartRef.current;
    touchStartRef.current = null;
    const touch = e.changedTouches[0];
    if (!start || !touch) return;
    const dx = touch.clientX - start.x;
    const dy = touch.clientY - start.y;
    if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy) * 1.4) {
      if (dx < 0) goNext();
      else goPrev();
    }
  }

  const savingsPct = Math.round(report.savingsRate * 100);
  const maxCatSpent = report.topCategories[0]?.netSpentMinor ?? 1;

  const isEmptyYear = report.transactionCount === 0;

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      {/* Top Toolbar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex min-w-0 items-center gap-2.5">
          <Button asChild variant="secondary" size="icon" className="h-10 w-10 shrink-0 rounded-full">
            <Link href="/" aria-label={t.common.back}>
              <ArrowLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Link>
          </Button>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="truncate text-xl font-bold tracking-tight text-[var(--strata-text-primary)] sm:text-2xl">
                {t.wrapped.pageTitle.replace("{year}", String(data.year))}
              </h1>
              {data.is_admin_preview ? (
                <Badge tone="warn">{t.stories.previewBadge}</Badge>
              ) : null}
            </div>
            <p className="text-xs leading-snug text-[var(--strata-text-muted)]">
              {t.wrapped.pageSubtitle}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="w-[104px]">
            <Select
              value={String(data.year)}
              onValueChange={(v) => void refreshYear(Number.parseInt(v, 10))}
              disabled={loadingYear}
            >
              <SelectTrigger className="h-10 rounded-full">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {data.available_years.map((y) => (
                  <SelectItem key={y} value={String(y)}>
                    {y}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <Button
            type="button"
            variant="secondary"
            size="icon"
            onClick={togglePrivacyBlur}
            aria-label={t.privacy.label}
            aria-pressed={privacyBlur}
            className="h-10 w-10 rounded-full"
          >
            {privacyBlur ? (
              <EyeOff className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            ) : (
              <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            )}
          </Button>
          <Button
            type="button"
            variant="secondary"
            size="icon"
            onClick={() => setSettingsOpen(true)}
            aria-label={t.wrapped.settings.openAria}
            title={t.wrapped.settings.openAria}
            className="h-10 w-10 rounded-full"
          >
            <SlidersHorizontal className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
          </Button>
        </div>
      </div>

      {/* Progress Segments */}
      <div className="flex items-center gap-1.5" role="tablist" aria-label={t.wrapped.slidesAria}>
        {Array.from({ length: TOTAL_SLIDES }).map((_, idx) => (
          <button
            key={idx}
            type="button"
            role="tab"
            aria-selected={idx === slideIdx}
            aria-label={`${idx + 1} / ${TOTAL_SLIDES}`}
            onClick={() => setSlideIdx(idx)}
            className="flex h-6 flex-1 cursor-pointer items-center focus-visible:outline-none"
          >
            <span
              className={cn(
                "block h-1.5 w-full rounded-full transition-all duration-200",
                idx <= slideIdx
                  ? "bg-[var(--strata-accent-brand)]"
                  : "bg-[var(--strata-border-subtle)]"
              )}
            />
          </button>
        ))}
      </div>

      {/* Main Slide Card */}
      <div
        onTouchStart={onTouchStart}
        onTouchEnd={onTouchEnd}
        className="strata-aurora-hero relative flex min-h-[420px] flex-col justify-between rounded-[32px] p-5 sm:min-h-[460px] sm:p-8"
      >
        <div className="space-y-5">
          <div className="flex items-center justify-between text-xs font-semibold text-[var(--strata-text-muted)]">
            <span>
              {slideIdx + 1} / {TOTAL_SLIDES}
            </span>
            <span>{data.year}</span>
          </div>

          {slideIdx === 0 ? (
            <div className="space-y-5">
              <div className="space-y-2">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <Award className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.overviewTag}
                </div>
                <h2 className="text-3xl font-extrabold tracking-tight text-[var(--strata-text-primary)] sm:text-4xl">
                  {titleLabel}
                </h2>
                <p className="text-sm text-[var(--strata-text-secondary)]">
                  {isEmptyYear ? t.wrapped.emptyYearHint : titleDesc}
                </p>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.income}
                  </div>
                  <div className="mt-1 text-xl font-bold text-[var(--strata-money-income)] sm:text-2xl">
                    <AmountText minor={report.totalIncomeMinor} currency={currency} />
                  </div>
                </div>
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.expense}
                  </div>
                  <div className="mt-1 text-xl font-bold text-[var(--strata-money-expense)] sm:text-2xl">
                    <AmountText minor={report.netExpenseMinor} currency={currency} />
                  </div>
                </div>
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.netBalance}
                  </div>
                  <div className="mt-1 text-xl font-bold text-[var(--strata-text-primary)] sm:text-2xl">
                    <AmountText minor={report.netBalanceMinor} currency={currency} showSign />
                  </div>
                </div>
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.savingsRate}
                  </div>
                  <div className="mt-1 text-xl font-bold text-[var(--strata-accent-brand)] sm:text-2xl">
                    {savingsPct}%
                  </div>
                  <div className="text-[11px] text-[var(--strata-text-muted)]">
                    {t.wrapped.labels.positiveMonths.replace(
                      "{count}",
                      String(report.positiveMonthsCount)
                    )}
                  </div>
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 1 ? (
            <div className="space-y-4">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <BarChart3 className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.topCategoriesTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.topCategoriesHeading}
                </h2>
              </div>

              {report.topCategories.length === 0 ? (
                <p className="rounded-2xl bg-[var(--strata-bg-elevated)] p-6 text-center text-sm text-[var(--strata-text-muted)]">
                  {t.wrapped.emptyCategories}
                </p>
              ) : (
                <div className="space-y-3">
                  {report.topCategories.map((cat, idx) => {
                    const widthPct = Math.max(
                      6,
                      Math.round((cat.netSpentMinor / Math.max(1, maxCatSpent)) * 100)
                    );
                    const sharePct = Math.round(cat.shareOfTotalExpense * 100);
                    return (
                      <div key={cat.categoryId} className="strata-frosted space-y-1.5 rounded-2xl p-3.5">
                        <div className="flex items-center justify-between gap-2 text-sm">
                          <span className="truncate font-semibold text-[var(--strata-text-primary)]">
                            {idx + 1}. {cat.categoryName}
                          </span>
                          <span className="shrink-0 font-bold text-[var(--strata-text-primary)]">
                            <AmountText minor={cat.netSpentMinor} currency={currency} />
                          </span>
                        </div>
                        <div className="flex items-center gap-2">
                          <div className="h-2 flex-1 overflow-hidden rounded-full bg-[var(--strata-bg-elevated)]">
                            <div
                              className="h-full rounded-full bg-[var(--strata-accent-brand)]"
                              style={{ width: `${widthPct}%` }}
                            />
                          </div>
                          <span className="w-10 text-right text-[11px] font-medium text-[var(--strata-text-muted)]">
                            {sharePct}%
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          ) : null}

          {slideIdx === 2 ? (
            <div className="space-y-4">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <Calendar className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.calendarTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.calendarHeading}
                </h2>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.records.mostProfitable}
                  </div>
                  <div className="mt-1 text-lg font-bold capitalize text-[var(--strata-text-primary)]">
                    {report.mostProfitableMonth
                      ? formatMonth(report.mostProfitableMonth.month)
                      : "—"}
                  </div>
                  {report.mostProfitableMonth ? (
                    <div className="text-sm font-semibold text-[var(--strata-money-income)]">
                      <AmountText
                        minor={report.mostProfitableMonth.incomeMinor}
                        currency={currency}
                      />
                    </div>
                  ) : null}
                </div>

                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.records.highestSpend}
                  </div>
                  <div className="mt-1 text-lg font-bold capitalize text-[var(--strata-text-primary)]">
                    {report.highestSpendMonth
                      ? formatMonth(report.highestSpendMonth.month)
                      : "—"}
                  </div>
                  {report.highestSpendMonth ? (
                    <div className="text-sm font-semibold text-[var(--strata-money-expense)]">
                      <AmountText
                        minor={report.highestSpendMonth.netExpenseMinor}
                        currency={currency}
                      />
                    </div>
                  ) : null}
                </div>

                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.records.mostFrugal}
                  </div>
                  <div className="mt-1 text-lg font-bold capitalize text-[var(--strata-text-primary)]">
                    {report.mostFrugalMonth
                      ? formatMonth(report.mostFrugalMonth.month)
                      : "—"}
                  </div>
                  {report.mostFrugalMonth ? (
                    <div className="text-sm font-semibold text-[var(--strata-text-secondary)]">
                      <AmountText
                        minor={report.mostFrugalMonth.netExpenseMinor}
                        currency={currency}
                      />
                    </div>
                  ) : null}
                </div>

                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.records.bestBalance}
                  </div>
                  <div className="mt-1 text-lg font-bold capitalize text-[var(--strata-text-primary)]">
                    {report.bestBalanceMonth
                      ? formatMonth(report.bestBalanceMonth.month)
                      : "—"}
                  </div>
                  {report.bestBalanceMonth ? (
                    <div className="text-sm font-semibold text-[var(--strata-accent-brand)]">
                      <AmountText
                        minor={report.bestBalanceMonth.netBalanceMinor}
                        currency={currency}
                        showSign
                      />
                    </div>
                  ) : null}
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 3 ? (
            <div className="space-y-5">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <Clock className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.topPurchaseTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.topPurchaseHeading}
                </h2>
              </div>

              {!report.topPurchase ? (
                <p className="rounded-2xl bg-[var(--strata-bg-elevated)] p-6 text-center text-sm text-[var(--strata-text-muted)]">
                  {t.wrapped.emptyCategories}
                </p>
              ) : (
                <div className="strata-frosted space-y-4 rounded-3xl p-5 sm:p-6">
                  <div className="text-3xl font-extrabold text-[var(--strata-money-expense)] sm:text-4xl">
                    <AmountText minor={report.topPurchase.amountMinor} currency={currency} />
                  </div>
                  <div className="space-y-1 text-sm text-[var(--strata-text-secondary)]">
                    <div className="font-semibold text-[var(--strata-text-primary)]">
                      {report.topPurchase.comment || report.topPurchase.categoryName}
                    </div>
                    <div>
                      {report.topPurchase.categoryName} · {report.topPurchase.accountName} ·{" "}
                      {report.topPurchase.dateStr}
                    </div>
                  </div>
                  {report.topPurchase.workHoursCost !== null ? (
                    <div className="rounded-2xl bg-[var(--strata-bg-elevated)] p-4">
                      <div className="text-xs text-[var(--strata-text-muted)]">
                        {t.wrapped.labels.workHoursCost}
                      </div>
                      <div className="mt-1 text-2xl font-extrabold text-[var(--strata-accent-brand)]">
                        {report.topPurchase.workHoursCost} {t.wrapped.labels.hoursUnit}
                      </div>
                      <div className="text-[11px] text-[var(--strata-text-muted)]">
                        {t.wrapped.labels.workHoursFormula.replace(
                          "{hours}",
                          String(data.settings.workHoursPerMonth)
                        )}
                      </div>
                    </div>
                  ) : null}
                </div>
              )}
            </div>
          ) : null}

          {slideIdx === 4 ? (
            <div className="space-y-5">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <TrendingUp className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.passiveTitle}
                </div>
                <h2 className="text-3xl font-extrabold text-[var(--strata-money-income)] sm:text-4xl">
                  <AmountText minor={report.passiveIncomeMinor} currency={currency} />
                </h2>
                <p className="text-sm text-[var(--strata-text-secondary)]">
                  {t.wrapped.slides.passiveSubtitle}
                </p>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div className="strata-frosted flex flex-col gap-2 rounded-2xl p-4">
                  <Coffee
                    className="h-5 w-5 text-[var(--strata-text-secondary)]"
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                    {report.freeCoffeesCount}
                  </div>
                  <div className="text-xs text-[var(--strata-text-muted)]">
                    {t.wrapped.passiveEquivalents.coffees}
                  </div>
                </div>
                <div className="strata-frosted flex flex-col gap-2 rounded-2xl p-4">
                  <Utensils
                    className="h-5 w-5 text-[var(--strata-text-secondary)]"
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                    {report.freeShawarmasCount}
                  </div>
                  <div className="text-xs text-[var(--strata-text-muted)]">
                    {t.wrapped.passiveEquivalents.shawarmas}
                  </div>
                </div>
                <div className="strata-frosted flex flex-col gap-2 rounded-2xl p-4">
                  <Tv
                    className="h-5 w-5 text-[var(--strata-text-secondary)]"
                    strokeWidth={1.75}
                    aria-hidden="true"
                  />
                  <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                    {report.freeSubscriptionMonths}
                  </div>
                  <div className="text-xs text-[var(--strata-text-muted)]">
                    {t.wrapped.passiveEquivalents.subscriptions}
                  </div>
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 5 ? (
            <div className="space-y-4">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <CreditCard className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.disciplineTitle}
                </div>
                <h2 className="text-3xl font-extrabold text-[var(--strata-text-primary)] sm:text-4xl">
                  {disciplineLabel}
                </h2>
                <p className="text-sm text-[var(--strata-text-secondary)]">
                  {t.wrapped.labels.txCount.replace(
                    "{count}",
                    String(report.transactionCount)
                  )}
                </p>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.favoriteCard}
                  </div>
                  <div className="mt-1 truncate text-base font-bold text-[var(--strata-text-primary)]">
                    {report.favoriteCard?.accountName ?? "—"}
                  </div>
                  {report.favoriteCard ? (
                    <div className="text-xs text-[var(--strata-text-muted)]">
                      {t.wrapped.labels.expenseCount.replace(
                        "{count}",
                        String(report.favoriteCard.expenseCount)
                      )}
                    </div>
                  ) : null}
                </div>
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.avgCheck}
                  </div>
                  <div className="mt-1 text-lg font-bold text-[var(--strata-text-primary)]">
                    <AmountText minor={report.avgExpenseCheckMinor} currency={currency} />
                  </div>
                </div>
                <div className="strata-frosted rounded-2xl p-4">
                  <div className="text-xs text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.costPerDay}
                  </div>
                  <div className="mt-1 text-lg font-bold text-[var(--strata-text-primary)]">
                    <AmountText minor={report.costPerDayMinor} currency={currency} />
                  </div>
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 6 ? (
            <div className="space-y-4">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <ShieldCheck className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.hygieneTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.hygieneHeading}
                </h2>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div className="strata-frosted space-y-2 rounded-2xl p-5">
                  <div className="text-xs font-medium text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.antiFake}
                  </div>
                  <div className="text-2xl font-extrabold text-[var(--strata-accent-brand)] sm:text-3xl">
                    <AmountText minor={report.antiFakeFilteredMinor} currency={currency} />
                  </div>
                  <p className="text-xs leading-relaxed text-[var(--strata-text-muted)]">
                    {t.wrapped.labels.antiFakeHint}
                  </p>
                </div>

                <div className="strata-frosted space-y-2 rounded-2xl p-5">
                  <div className="text-xs font-medium text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.autonomy}
                  </div>
                  <div className="strata-money text-2xl font-extrabold text-[var(--strata-accent-secondary)] sm:text-3xl">
                    {report.autonomyMonths !== null
                      ? `${report.autonomyMonths} ${t.wrapped.labels.monthsUnit}`
                      : "—"}
                  </div>
                  <p className="text-xs leading-relaxed text-[var(--strata-text-muted)]">
                    {t.wrapped.labels.autonomyHint}
                  </p>
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 7 ? (
            <div className="space-y-4">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <Handshake className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.debtsTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.debtsHeading}
                </h2>
              </div>

              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div className="strata-frosted space-y-2 rounded-2xl p-4">
                  <div className="text-xs font-semibold text-[var(--strata-debt-lent)]">
                    {t.wrapped.debts.lentTitle}
                  </div>
                  <div className="text-xl font-bold text-[var(--strata-text-primary)]">
                    <AmountText
                      minor={report.lentHallOfFame.totalLentMinor}
                      currency={currency}
                    />
                  </div>
                  <div className="text-xs text-[var(--strata-text-muted)]">
                    {t.wrapped.debts.returnRate.replace(
                      "{pct}",
                      String(Math.round(report.lentHallOfFame.returnRate * 100))
                    )}
                  </div>
                  {report.lentHallOfFame.biggestBorrower ? (
                    <div className="border-t border-[var(--strata-border-subtle)] pt-2 text-xs text-[var(--strata-text-secondary)]">
                      {t.wrapped.debts.biggestBorrower}:{" "}
                      <strong className="text-[var(--strata-text-primary)]">
                        {report.lentHallOfFame.biggestBorrower.counterparty}
                      </strong>
                    </div>
                  ) : null}
                  {report.lentHallOfFame.mostFrequentBorrower ? (
                    <div className="text-xs text-[var(--strata-text-secondary)]">
                      {t.wrapped.debts.mostFrequentBorrower}:{" "}
                      <strong className="text-[var(--strata-text-primary)]">
                        {report.lentHallOfFame.mostFrequentBorrower.counterparty}
                      </strong>
                    </div>
                  ) : null}
                  {report.lentHallOfFame.totalLentMinor === 0 ? (
                    <p className="text-xs text-[var(--strata-text-muted)]">
                      {t.wrapped.debts.emptyLent}
                    </p>
                  ) : null}
                </div>

                <div className="strata-frosted space-y-2 rounded-2xl p-4">
                  <div className="text-xs font-semibold text-[var(--strata-debt-borrowed)]">
                    {t.wrapped.debts.borrowedTitle}
                  </div>
                  <div className="text-xl font-bold text-[var(--strata-text-primary)]">
                    <AmountText
                      minor={report.borrowedHallOfFame.totalBorrowedMinor}
                      currency={currency}
                    />
                  </div>
                  <div className="text-xs text-[var(--strata-text-muted)]">
                    {t.wrapped.debts.repayRate.replace(
                      "{pct}",
                      String(Math.round(report.borrowedHallOfFame.repayRate * 100))
                    )}
                  </div>
                  {report.borrowedHallOfFame.biggestCreditor ? (
                    <div className="border-t border-[var(--strata-border-subtle)] pt-2 text-xs text-[var(--strata-text-secondary)]">
                      {t.wrapped.debts.biggestCreditor}:{" "}
                      <strong className="text-[var(--strata-text-primary)]">
                        {report.borrowedHallOfFame.biggestCreditor.counterparty}
                      </strong>
                    </div>
                  ) : null}
                  {report.borrowedHallOfFame.mainSavior ? (
                    <div className="text-xs text-[var(--strata-text-secondary)]">
                      {t.wrapped.debts.mainSavior}:{" "}
                      <strong className="text-[var(--strata-text-primary)]">
                        {report.borrowedHallOfFame.mainSavior.counterparty}
                      </strong>
                    </div>
                  ) : null}
                  {report.borrowedHallOfFame.totalBorrowedMinor === 0 ? (
                    <p className="text-xs text-[var(--strata-text-muted)]">
                      {t.wrapped.debts.emptyBorrowed}
                    </p>
                  ) : null}
                </div>
              </div>
            </div>
          ) : null}

          {slideIdx === 8 ? (
            <div className="space-y-5">
              <div className="space-y-1">
                <div className="flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase">
                  <Download className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {t.wrapped.slides.shareTitle}
                </div>
                <h2 className="text-2xl font-extrabold text-[var(--strata-text-primary)] sm:text-3xl">
                  {t.wrapped.slides.shareHeading}
                </h2>
                <p className="text-sm text-[var(--strata-text-secondary)]">
                  {privacyBlur
                    ? t.wrapped.share.privacyActiveHint
                    : t.wrapped.share.privacyOffHint}
                </p>
              </div>

              <Card className="space-y-3 border-[var(--strata-border-strong)] bg-[var(--strata-bg-surface)]/80 p-5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-bold text-[var(--strata-text-primary)]">
                    Strata · {data.year}
                  </span>
                  <Badge tone="brand">{titleLabel}</Badge>
                </div>
                <div className="grid grid-cols-2 gap-3 text-sm">
                  <div>
                    <div className="text-xs text-[var(--strata-text-muted)]">
                      {t.wrapped.labels.income}
                    </div>
                    <div className="font-bold text-[var(--strata-money-income)]">
                      <AmountText minor={report.totalIncomeMinor} currency={currency} />
                    </div>
                  </div>
                  <div>
                    <div className="text-xs text-[var(--strata-text-muted)]">
                      {t.wrapped.labels.expense}
                    </div>
                    <div className="font-bold text-[var(--strata-money-expense)]">
                      <AmountText minor={report.netExpenseMinor} currency={currency} />
                    </div>
                  </div>
                </div>
                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--strata-border-subtle)] pt-3 text-xs text-[var(--strata-text-secondary)]">
                  <span>{disciplineLabel}</span>
                  <span>
                    {t.wrapped.labels.savingsRate}: {savingsPct}%
                  </span>
                </div>
              </Card>

              <div className="flex flex-col gap-2 sm:flex-row">
                <Button
                  type="button"
                  onClick={() => void handleShareCard()}
                  disabled={sharing}
                  className="flex-1"
                >
                  <Download className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  {sharing ? t.common.saving : t.wrapped.share.exportButton}
                </Button>
                <Button
                  type="button"
                  variant="secondary"
                  onClick={togglePrivacyBlur}
                >
                  {privacyBlur ? (
                    <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  ) : (
                    <EyeOff className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  )}
                  {privacyBlur ? t.wrapped.share.showAmounts : t.wrapped.share.blurAmounts}
                </Button>
              </div>
            </div>
          ) : null}
        </div>

        {/* Footer Controls */}
        <div className="mt-6 flex items-center justify-between gap-3 border-t border-[var(--strata-border-subtle)] pt-4">
          <Button
            type="button"
            variant="secondary"
            onClick={goPrev}
            disabled={slideIdx === 0}
          >
            <ChevronLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            {t.common.back}
          </Button>
          {slideIdx < TOTAL_SLIDES - 1 ? (
            <Button type="button" onClick={goNext}>
              {t.wrapped.nextSlide}
              <ChevronRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Button>
          ) : (
            <Button type="button" variant="secondary" onClick={() => setSlideIdx(0)}>
              {t.wrapped.restart}
            </Button>
          )}
        </div>
      </div>

      <WrappedSettingsDialog
        open={settingsOpen}
        onOpenChange={setSettingsOpen}
        settings={data.settings}
        currency={currency}
        onSaved={(patch) => void handleSettingsSaved(patch)}
      />
    </div>
  );
}
