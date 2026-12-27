"use client";

import {
  useCallback,
  useEffect,
  useRef,
  useState,
  useSyncExternalStore,
  type TouchEvent,
} from "react";
import { useRouter } from "next/navigation";
import {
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
  Pause,
  Play,
  RotateCcw,
  ShieldCheck,
  SlidersHorizontal,
  TrendingUp,
  Tv,
  Utensils,
  X,
} from "lucide-react";
import { toast } from "sonner";
import type { WrappedResponse, WrappedSettings } from "@strata/api-contract";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { AmountText } from "@/components/ui/amount-text";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
const SLIDE_DURATION_MS = 7000;

const SLIDE_GRADIENTS: readonly string[] = [
  "radial-gradient(circle at 18% 12%, color-mix(in srgb, var(--strata-accent-brand) 42%, transparent), transparent 62%), radial-gradient(circle at 86% 88%, color-mix(in srgb, var(--strata-accent-secondary) 32%, transparent), transparent 60%)",
  "radial-gradient(circle at 22% 16%, color-mix(in srgb, var(--strata-accent-secondary) 40%, transparent), transparent 62%), radial-gradient(circle at 82% 84%, color-mix(in srgb, var(--strata-goal-envelope) 28%, transparent), transparent 60%)",
  "radial-gradient(circle at 78% 16%, color-mix(in srgb, var(--strata-radar-warn) 34%, transparent), transparent 60%), radial-gradient(circle at 18% 84%, color-mix(in srgb, var(--strata-accent-brand) 28%, transparent), transparent 60%)",
  "radial-gradient(circle at 20% 20%, color-mix(in srgb, var(--strata-money-expense) 34%, transparent), transparent 60%), radial-gradient(circle at 82% 82%, color-mix(in srgb, var(--strata-radar-warn) 26%, transparent), transparent 62%)",
  "radial-gradient(circle at 24% 16%, color-mix(in srgb, var(--strata-money-income) 38%, transparent), transparent 62%), radial-gradient(circle at 80% 82%, color-mix(in srgb, var(--strata-accent-brand) 30%, transparent), transparent 60%)",
  "radial-gradient(circle at 80% 18%, color-mix(in srgb, var(--strata-goal-envelope) 38%, transparent), transparent 62%), radial-gradient(circle at 18% 82%, color-mix(in srgb, var(--strata-accent-secondary) 28%, transparent), transparent 60%)",
  "radial-gradient(circle at 20% 16%, color-mix(in srgb, var(--strata-accent-secondary) 38%, transparent), transparent 62%), radial-gradient(circle at 84% 86%, color-mix(in srgb, var(--strata-accent-brand) 32%, transparent), transparent 60%)",
  "radial-gradient(circle at 22% 18%, color-mix(in srgb, var(--strata-debt-lent) 34%, transparent), transparent 60%), radial-gradient(circle at 82% 82%, color-mix(in srgb, var(--strata-debt-borrowed) 30%, transparent), transparent 60%)",
  "radial-gradient(circle at 20% 14%, color-mix(in srgb, var(--strata-story-ring-start) 40%, transparent), transparent 60%), radial-gradient(circle at 84% 86%, color-mix(in srgb, var(--strata-story-ring-end) 36%, transparent), transparent 60%)",
];

function subscribeReducedMotion(cb: () => void) {
  const mq = window.matchMedia("(prefers-reduced-motion: reduce)");
  mq.addEventListener("change", cb);
  return () => mq.removeEventListener("change", cb);
}

function getReducedMotionSnapshot() {
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

interface WrappedClientProps {
  initialData: WrappedResponse;
}

export function WrappedClient({ initialData }: WrappedClientProps) {
  const router = useRouter();
  const { locale, t } = useI18n();
  const { privacyBlur, togglePrivacyBlur } = usePrivacy();

  const [data, setData] = useSyncedState<WrappedResponse>(initialData);
  const [slideIdx, setSlideIdx] = useState(0);
  const [paused, setPaused] = useState(false);
  const [holding, setHolding] = useState(false);
  const [progress, setProgress] = useState(0);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [sharing, setSharing] = useState(false);
  const [loadingYear, setLoadingYear] = useState(false);
  const [yearMenuOpen, setYearMenuOpen] = useState(false);

  const reducedMotion = useSyncExternalStore(
    subscribeReducedMotion,
    getReducedMotionSnapshot,
    () => false
  );

  const progressRef = useRef(0);
  const touchStartRef = useRef<{ x: number; y: number } | null>(null);
  const closeBtnRef = useRef<HTMLButtonElement>(null);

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

  const isLastSlide = slideIdx === TOTAL_SLIDES - 1;
  const isEmptyYear = report.transactionCount === 0;
  const savingsPct = Math.round(report.savingsRate * 100);
  const maxCatSpent = report.topCategories[0]?.netSpentMinor ?? 1;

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

  const closeToHome = useCallback(() => {
    router.push("/");
  }, [router]);

  const selectSlide = useCallback((idx: number) => {
    const clamped = Math.max(0, Math.min(TOTAL_SLIDES - 1, idx));
    progressRef.current = 0;
    setProgress(0);
    setSlideIdx(clamped);
  }, []);

  const goNext = useCallback(() => {
    if (slideIdx >= TOTAL_SLIDES - 1) return;
    progressRef.current = 0;
    setProgress(0);
    setSlideIdx((prev) => Math.min(TOTAL_SLIDES - 1, prev + 1));
  }, [slideIdx]);

  const goPrev = useCallback(() => {
    if (slideIdx <= 0) {
      progressRef.current = 0;
      setProgress(0);
      return;
    }
    progressRef.current = 0;
    setProgress(0);
    setSlideIdx((prev) => Math.max(0, prev - 1));
  }, [slideIdx]);

  // Lock body scroll while fullscreen Wrapped Stories player is mounted
  useEffect(() => {
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    closeBtnRef.current?.focus();
    return () => {
      document.body.style.overflow = prevOverflow;
    };
  }, []);

  // Auto-advance Stories progress timer (stops cleanly on final Share slide)
  useEffect(() => {
    if (paused || holding || settingsOpen || yearMenuOpen || reducedMotion || isLastSlide) {
      return;
    }
    const stepMs = 50;
    let advanced = false;
    const id = window.setInterval(() => {
      const next = progressRef.current + (stepMs / SLIDE_DURATION_MS) * 100;
      if (next >= 100) {
        if (!advanced) {
          advanced = true;
          progressRef.current = 0;
          setProgress(0);
          setSlideIdx((prev) => Math.min(TOTAL_SLIDES - 1, prev + 1));
        }
        return;
      }
      progressRef.current = next;
      setProgress(next);
    }, stepMs);
    return () => window.clearInterval(id);
  }, [paused, holding, settingsOpen, yearMenuOpen, reducedMotion, isLastSlide, slideIdx]);

  // Keyboard navigation: ArrowLeft, ArrowRight, Space, Escape
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (
        e.defaultPrevented ||
        settingsOpen ||
        yearMenuOpen ||
        document.querySelector("dialog[open]") ||
        document.querySelector("[role='listbox']")
      ) {
        return;
      }
      if (e.key === "Escape") {
        e.preventDefault();
        closeToHome();
      } else if (e.key === "ArrowRight") {
        e.preventDefault();
        goNext();
      } else if (e.key === "ArrowLeft") {
        e.preventDefault();
        goPrev();
      } else if (e.key === " ") {
        e.preventDefault();
        setPaused((p) => !p);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [settingsOpen, yearMenuOpen, closeToHome, goNext, goPrev]);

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
        progressRef.current = 0;
        setProgress(0);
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
    setHolding(true);
  }

  function onTouchEnd(e: TouchEvent<HTMLDivElement>) {
    setHolding(false);
    const start = touchStartRef.current;
    touchStartRef.current = null;
    const touch = e.changedTouches[0];
    if (!start || !touch) return;

    const dx = touch.clientX - start.x;
    const dy = touch.clientY - start.y;
    const absX = Math.abs(dx);
    const absY = Math.abs(dy);

    if (dy > 90 && absY > absX * 1.4) {
      closeToHome();
      return;
    }

    if (absX > 55 && absX > absY * 1.3) {
      if (dx < 0) goNext();
      else goPrev();
    }
  }

  const activeGradient = SLIDE_GRADIENTS[slideIdx] ?? SLIDE_GRADIENTS[0];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={t.wrapped.pageTitle.replace("{year}", String(data.year))}
      className="fixed inset-0 z-[110] flex items-center justify-center bg-[var(--strata-bg-canvas)]/95 p-0 backdrop-blur-xl sm:p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget && !settingsOpen && !yearMenuOpen) {
          closeToHome();
        }
      }}
    >
      {/* Desktop outer prev chevron */}
      <button
        type="button"
        onClick={goPrev}
        disabled={slideIdx === 0}
        aria-label={t.stories.previousSlide}
        className="mr-4 hidden h-12 w-12 shrink-0 cursor-pointer items-center justify-center rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/80 text-[var(--strata-text-primary)] backdrop-blur-md transition hover:border-[var(--strata-border-strong)] disabled:opacity-30 sm:flex"
      >
        <ChevronLeft className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
      </button>

      {/* 9:16 Vertical Stories Frame */}
      <div
        className="relative flex h-dvh w-full max-w-[440px] flex-col overflow-hidden bg-[var(--strata-bg-surface)] sm:h-[min(90vh,820px)] sm:rounded-[32px] sm:border sm:border-[var(--strata-border-strong)] sm:shadow-2xl"
        style={{ backgroundImage: activeGradient }}
        onTouchStart={onTouchStart}
        onTouchEnd={onTouchEnd}
        onPointerDown={(e) => {
          const target = e.target as HTMLElement;
          if (!target.closest("button, a, input, [role='combobox'], [role='tab']")) {
            setHolding(true);
          }
        }}
        onPointerUp={() => setHolding(false)}
        onPointerCancel={() => setHolding(false)}
        onPointerLeave={() => setHolding(false)}
      >
        {/* Top Stories Progress Segments + Floating Controls */}
        <div className="relative z-20 space-y-2.5 px-4 pt-4 pb-2">
          <div
            className="flex items-center gap-1"
            role="tablist"
            aria-label={t.wrapped.slidesAria}
          >
            {Array.from({ length: TOTAL_SLIDES }).map((_, idx) => {
              const fillPct =
                idx < slideIdx
                  ? 100
                  : idx === slideIdx
                    ? isLastSlide
                      ? 100
                      : progress
                    : 0;
              return (
                <button
                  key={idx}
                  type="button"
                  role="tab"
                  aria-selected={idx === slideIdx}
                  aria-label={`${idx + 1} / ${TOTAL_SLIDES}`}
                  onClick={() => selectSlide(idx)}
                  className="flex h-5 flex-1 cursor-pointer items-center focus-visible:outline-none"
                >
                  <span className="block h-1 w-full overflow-hidden rounded-full bg-[var(--strata-text-primary)]/18">
                    <span
                      className="block h-full rounded-full bg-[var(--strata-accent-brand)] transition-[width] duration-75 ease-linear"
                      style={{ width: `${Math.min(100, Math.max(0, fillPct))}%` }}
                    />
                  </span>
                </button>
              );
            })}
          </div>

          <div className="flex items-center justify-between gap-1.5">
            <div className="flex min-w-0 items-center gap-1.5">
              <h1 className="sr-only">
                {t.wrapped.pageTitle.replace("{year}", String(data.year))}
              </h1>
              <div className="w-[82px] shrink-0">
                <Select
                  value={String(data.year)}
                  onValueChange={(v) => void refreshYear(Number.parseInt(v, 10))}
                  onOpenChange={setYearMenuOpen}
                  disabled={loadingYear}
                >
                  <SelectTrigger
                    aria-label={t.wrapped.pageTitle.replace("{year}", String(data.year))}
                    className="h-9 rounded-full border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/70 px-3 text-xs font-bold backdrop-blur-md"
                  >
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent className="z-[130]">
                    {data.available_years.map((y) => (
                      <SelectItem key={y} value={String(y)}>
                        {y}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
              {data.is_admin_preview ? (
                <Badge tone="warn" className="shrink-0 px-2 py-0.5 text-[10px]">
                  {t.stories.previewBadge}
                </Badge>
              ) : (
                <span className="truncate text-[11px] font-semibold text-[var(--strata-text-secondary)]">
                  {slideIdx + 1} / {TOTAL_SLIDES}
                </span>
              )}
            </div>

            <div className="flex shrink-0 items-center gap-0.5">
              <button
                type="button"
                onClick={() => setPaused((p) => !p)}
                aria-label={paused ? t.stories.play : t.stories.pause}
                className="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-bg-surface)]/70"
              >
                {paused ? (
                  <Play className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                ) : (
                  <Pause className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                )}
              </button>
              <button
                type="button"
                onClick={togglePrivacyBlur}
                aria-label={t.privacy.label}
                aria-pressed={privacyBlur}
                className="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-bg-surface)]/70"
              >
                {privacyBlur ? (
                  <EyeOff className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                ) : (
                  <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                )}
              </button>
              <button
                type="button"
                onClick={() => setSettingsOpen(true)}
                aria-label={t.wrapped.settings.openAria}
                title={t.wrapped.settings.openAria}
                className="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-bg-surface)]/70"
              >
                <SlidersHorizontal className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
              </button>
              <button
                ref={closeBtnRef}
                type="button"
                onClick={closeToHome}
                aria-label={t.common.close}
                className="flex h-10 w-10 cursor-pointer items-center justify-center rounded-full text-[var(--strata-text-primary)] transition hover:bg-[var(--strata-bg-surface)]/70"
              >
                <X className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </button>
            </div>
          </div>
        </div>

        {/* Interactive Slide Stage with Left 25% / Right 75% tap zones */}
        <div className="relative flex flex-1 flex-col overflow-hidden">
          <div className="absolute inset-0 z-0 flex">
            <button
              type="button"
              tabIndex={-1}
              aria-label={t.stories.previousSlide}
              onClick={goPrev}
              className="h-full w-[25%] cursor-pointer focus-visible:outline-none"
            />
            <button
              type="button"
              tabIndex={-1}
              aria-label={t.stories.nextSlide}
              onClick={goNext}
              className="h-full w-[75%] cursor-pointer focus-visible:outline-none"
            />
          </div>

          <div className="strata-scroll pointer-events-none relative z-10 flex flex-1 flex-col justify-center overflow-y-auto px-5 py-4 pb-8">
            <div className="sr-only">
              {slideIdx + 1} / {TOTAL_SLIDES}
            </div>

            {slideIdx === 0 ? (
              <div className="space-y-5">
                <div className="space-y-2 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <Award className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.overviewTag}
                  </div>
                  <h2 className="text-3xl leading-tight font-extrabold tracking-tight text-[var(--strata-text-primary)] sm:text-[34px]">
                    {titleLabel}
                  </h2>
                  <p className="text-sm leading-relaxed text-[var(--strata-text-secondary)]">
                    {isEmptyYear ? t.wrapped.emptyYearHint : titleDesc}
                  </p>
                </div>

                <div className="grid grid-cols-2 gap-2.5">
                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.income}
                    </div>
                    <div className="mt-1 text-lg font-extrabold text-[var(--strata-money-income)]">
                      <AmountText minor={report.totalIncomeMinor} currency={currency} />
                    </div>
                  </div>
                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.expense}
                    </div>
                    <div className="mt-1 text-lg font-extrabold text-[var(--strata-money-expense)]">
                      <AmountText minor={report.netExpenseMinor} currency={currency} />
                    </div>
                  </div>
                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.netBalance}
                    </div>
                    <div className="mt-1 text-lg font-extrabold text-[var(--strata-text-primary)]">
                      <AmountText minor={report.netBalanceMinor} currency={currency} showSign />
                    </div>
                  </div>
                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.savingsRate}
                    </div>
                    <div className="mt-1 text-lg font-extrabold text-[var(--strata-accent-brand)]">
                      {savingsPct}%
                    </div>
                    <div className="text-[10px] text-[var(--strata-text-muted)]">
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
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <BarChart3 className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.topCategoriesTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.topCategoriesHeading}
                  </h2>
                </div>

                {report.topCategories.length === 0 ? (
                  <p className="strata-frosted rounded-2xl p-6 text-center text-sm text-[var(--strata-text-muted)]">
                    {t.wrapped.emptyCategories}
                  </p>
                ) : (
                  <div className="space-y-2.5">
                    {report.topCategories.map((cat, idx) => {
                      const widthPct = Math.max(
                        6,
                        Math.round((cat.netSpentMinor / Math.max(1, maxCatSpent)) * 100)
                      );
                      const sharePct = Math.round(cat.shareOfTotalExpense * 100);
                      return (
                        <div key={cat.categoryId} className="strata-frosted space-y-1.5 rounded-2xl p-3">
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
                            <span className="w-9 text-right text-[11px] font-medium text-[var(--strata-text-muted)]">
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
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <Calendar className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.calendarTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.calendarHeading}
                  </h2>
                </div>

                <div className="grid grid-cols-2 gap-2.5">
                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] text-[var(--strata-text-secondary)]">
                      {t.wrapped.records.mostProfitable}
                    </div>
                    <div className="mt-1 text-base font-bold capitalize text-[var(--strata-text-primary)]">
                      {report.mostProfitableMonth
                        ? formatMonth(report.mostProfitableMonth.month)
                        : "—"}
                    </div>
                    {report.mostProfitableMonth ? (
                      <div className="mt-0.5 text-xs font-semibold text-[var(--strata-money-income)]">
                        <AmountText
                          minor={report.mostProfitableMonth.incomeMinor}
                          currency={currency}
                        />
                      </div>
                    ) : null}
                  </div>

                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] text-[var(--strata-text-secondary)]">
                      {t.wrapped.records.highestSpend}
                    </div>
                    <div className="mt-1 text-base font-bold capitalize text-[var(--strata-text-primary)]">
                      {report.highestSpendMonth
                        ? formatMonth(report.highestSpendMonth.month)
                        : "—"}
                    </div>
                    {report.highestSpendMonth ? (
                      <div className="mt-0.5 text-xs font-semibold text-[var(--strata-money-expense)]">
                        <AmountText
                          minor={report.highestSpendMonth.netExpenseMinor}
                          currency={currency}
                        />
                      </div>
                    ) : null}
                  </div>

                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] text-[var(--strata-text-secondary)]">
                      {t.wrapped.records.mostFrugal}
                    </div>
                    <div className="mt-1 text-base font-bold capitalize text-[var(--strata-text-primary)]">
                      {report.mostFrugalMonth
                        ? formatMonth(report.mostFrugalMonth.month)
                        : "—"}
                    </div>
                    {report.mostFrugalMonth ? (
                      <div className="mt-0.5 text-xs font-semibold text-[var(--strata-text-secondary)]">
                        <AmountText
                          minor={report.mostFrugalMonth.netExpenseMinor}
                          currency={currency}
                        />
                      </div>
                    ) : null}
                  </div>

                  <div className="strata-frosted rounded-2xl p-3.5">
                    <div className="text-[11px] text-[var(--strata-text-secondary)]">
                      {t.wrapped.records.bestBalance}
                    </div>
                    <div className="mt-1 text-base font-bold capitalize text-[var(--strata-text-primary)]">
                      {report.bestBalanceMonth
                        ? formatMonth(report.bestBalanceMonth.month)
                        : "—"}
                    </div>
                    {report.bestBalanceMonth ? (
                      <div className="mt-0.5 text-xs font-semibold text-[var(--strata-accent-brand)]">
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
              <div className="space-y-4">
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <Clock className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.topPurchaseTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.topPurchaseHeading}
                  </h2>
                </div>

                {!report.topPurchase ? (
                  <p className="strata-frosted rounded-2xl p-6 text-center text-sm text-[var(--strata-text-muted)]">
                    {t.wrapped.emptyCategories}
                  </p>
                ) : (
                  <div className="strata-frosted space-y-4 rounded-3xl p-5 text-center">
                    <div className="text-4xl font-extrabold text-[var(--strata-money-expense)]">
                      <AmountText minor={report.topPurchase.amountMinor} currency={currency} />
                    </div>
                    <div className="space-y-1 text-sm text-[var(--strata-text-secondary)]">
                      <div className="font-semibold text-[var(--strata-text-primary)]">
                        {report.topPurchase.comment || report.topPurchase.categoryName}
                      </div>
                      <div className="text-xs">
                        {report.topPurchase.categoryName} · {report.topPurchase.accountName} ·{" "}
                        {report.topPurchase.dateStr}
                      </div>
                    </div>
                    {report.topPurchase.workHoursCost !== null ? (
                      <div className="rounded-2xl bg-[var(--strata-bg-surface)]/75 p-4">
                        <div className="text-xs text-[var(--strata-text-muted)]">
                          {t.wrapped.labels.workHoursCost}
                        </div>
                        <div className="mt-1 text-3xl font-extrabold text-[var(--strata-accent-brand)]">
                          {report.topPurchase.workHoursCost} {t.wrapped.labels.hoursUnit}
                        </div>
                        <div className="mt-0.5 text-[11px] text-[var(--strata-text-muted)]">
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
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <TrendingUp className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.passiveTitle}
                  </div>
                  <h2 className="text-4xl font-extrabold text-[var(--strata-money-income)]">
                    <AmountText minor={report.passiveIncomeMinor} currency={currency} />
                  </h2>
                  <p className="text-sm text-[var(--strata-text-secondary)]">
                    {t.wrapped.slides.passiveSubtitle}
                  </p>
                </div>

                <div className="space-y-2.5">
                  <div className="strata-frosted flex items-center justify-between gap-3 rounded-2xl p-4">
                    <div className="flex items-center gap-3">
                      <Coffee
                        className="h-5 w-5 shrink-0 text-[var(--strata-text-secondary)]"
                        strokeWidth={1.75}
                        aria-hidden="true"
                      />
                      <span className="text-sm text-[var(--strata-text-secondary)]">
                        {t.wrapped.passiveEquivalents.coffees}
                      </span>
                    </div>
                    <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                      {report.freeCoffeesCount}
                    </div>
                  </div>
                  <div className="strata-frosted flex items-center justify-between gap-3 rounded-2xl p-4">
                    <div className="flex items-center gap-3">
                      <Utensils
                        className="h-5 w-5 shrink-0 text-[var(--strata-text-secondary)]"
                        strokeWidth={1.75}
                        aria-hidden="true"
                      />
                      <span className="text-sm text-[var(--strata-text-secondary)]">
                        {t.wrapped.passiveEquivalents.shawarmas}
                      </span>
                    </div>
                    <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                      {report.freeShawarmasCount}
                    </div>
                  </div>
                  <div className="strata-frosted flex items-center justify-between gap-3 rounded-2xl p-4">
                    <div className="flex items-center gap-3">
                      <Tv
                        className="h-5 w-5 shrink-0 text-[var(--strata-text-secondary)]"
                        strokeWidth={1.75}
                        aria-hidden="true"
                      />
                      <span className="text-sm text-[var(--strata-text-secondary)]">
                        {t.wrapped.passiveEquivalents.subscriptions}
                      </span>
                    </div>
                    <div className="strata-money text-2xl font-extrabold text-[var(--strata-text-primary)]">
                      {report.freeSubscriptionMonths}
                    </div>
                  </div>
                </div>
              </div>
            ) : null}

            {slideIdx === 5 ? (
              <div className="space-y-4">
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <CreditCard className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.disciplineTitle}
                  </div>
                  <h2 className="text-3xl font-extrabold text-[var(--strata-text-primary)]">
                    {disciplineLabel}
                  </h2>
                  <p className="text-sm text-[var(--strata-text-secondary)]">
                    {t.wrapped.labels.txCount.replace(
                      "{count}",
                      String(report.transactionCount)
                    )}
                  </p>
                </div>

                <div className="space-y-2.5">
                  <div className="strata-frosted rounded-2xl p-4">
                    <div className="text-[11px] text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.favoriteCard}
                    </div>
                    <div className="mt-0.5 truncate text-lg font-bold text-[var(--strata-text-primary)]">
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
                  <div className="grid grid-cols-2 gap-2.5">
                    <div className="strata-frosted rounded-2xl p-4">
                      <div className="text-[11px] text-[var(--strata-text-secondary)]">
                        {t.wrapped.labels.avgCheck}
                      </div>
                      <div className="mt-1 text-lg font-extrabold text-[var(--strata-text-primary)]">
                        <AmountText minor={report.avgExpenseCheckMinor} currency={currency} />
                      </div>
                    </div>
                    <div className="strata-frosted rounded-2xl p-4">
                      <div className="text-[11px] text-[var(--strata-text-secondary)]">
                        {t.wrapped.labels.costPerDay}
                      </div>
                      <div className="mt-1 text-lg font-extrabold text-[var(--strata-text-primary)]">
                        <AmountText minor={report.costPerDayMinor} currency={currency} />
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            ) : null}

            {slideIdx === 6 ? (
              <div className="space-y-4">
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <ShieldCheck className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.hygieneTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.hygieneHeading}
                  </h2>
                </div>

                <div className="space-y-3">
                  <div className="strata-frosted space-y-1.5 rounded-2xl p-5">
                    <div className="text-xs font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.antiFake}
                    </div>
                    <div className="text-3xl font-extrabold text-[var(--strata-accent-brand)]">
                      <AmountText minor={report.antiFakeFilteredMinor} currency={currency} />
                    </div>
                    <p className="text-xs leading-relaxed text-[var(--strata-text-muted)]">
                      {t.wrapped.labels.antiFakeHint}
                    </p>
                  </div>

                  <div className="strata-frosted space-y-1.5 rounded-2xl p-5">
                    <div className="text-xs font-medium text-[var(--strata-text-secondary)]">
                      {t.wrapped.labels.autonomy}
                    </div>
                    <div className="strata-money text-3xl font-extrabold text-[var(--strata-accent-secondary)]">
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
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <Handshake className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.debtsTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.debtsHeading}
                  </h2>
                </div>

                <div className="space-y-3">
                  <div className="strata-frosted space-y-1.5 rounded-2xl p-4">
                    <div className="text-xs font-semibold text-[var(--strata-debt-lent)]">
                      {t.wrapped.debts.lentTitle}
                    </div>
                    <div className="text-2xl font-extrabold text-[var(--strata-text-primary)]">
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
                      <div className="border-t border-[var(--strata-border-subtle)] pt-1.5 text-xs text-[var(--strata-text-secondary)]">
                        {t.wrapped.debts.biggestBorrower}:{" "}
                        <strong className="text-[var(--strata-text-primary)]">
                          {report.lentHallOfFame.biggestBorrower.counterparty}
                        </strong>
                      </div>
                    ) : null}
                    {report.lentHallOfFame.totalLentMinor === 0 ? (
                      <p className="text-xs text-[var(--strata-text-muted)]">
                        {t.wrapped.debts.emptyLent}
                      </p>
                    ) : null}
                  </div>

                  <div className="strata-frosted space-y-1.5 rounded-2xl p-4">
                    <div className="text-xs font-semibold text-[var(--strata-debt-borrowed)]">
                      {t.wrapped.debts.borrowedTitle}
                    </div>
                    <div className="text-2xl font-extrabold text-[var(--strata-text-primary)]">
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
                      <div className="border-t border-[var(--strata-border-subtle)] pt-1.5 text-xs text-[var(--strata-text-secondary)]">
                        {t.wrapped.debts.biggestCreditor}:{" "}
                        <strong className="text-[var(--strata-text-primary)]">
                          {report.borrowedHallOfFame.biggestCreditor.counterparty}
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
              <div className="space-y-4">
                <div className="space-y-1.5 text-center">
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-[var(--strata-bg-surface)]/65 px-3 py-1 text-[11px] font-semibold tracking-wider text-[var(--strata-accent-brand)] uppercase backdrop-blur-md">
                    <Download className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                    {t.wrapped.slides.shareTitle}
                  </div>
                  <h2 className="text-2xl leading-tight font-extrabold text-[var(--strata-text-primary)]">
                    {t.wrapped.slides.shareHeading}
                  </h2>
                  <p className="text-xs leading-relaxed text-[var(--strata-text-secondary)]">
                    {privacyBlur
                      ? t.wrapped.share.privacyActiveHint
                      : t.wrapped.share.privacyOffHint}
                  </p>
                </div>

                <div className="strata-frosted space-y-3 rounded-3xl border border-[var(--strata-border-strong)] p-5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-bold text-[var(--strata-text-primary)]">
                      Strata · {data.year}
                    </span>
                    <Badge tone="brand">{titleLabel}</Badge>
                  </div>
                  <div className="grid grid-cols-2 gap-3 text-sm">
                    <div>
                      <div className="text-[11px] text-[var(--strata-text-muted)]">
                        {t.wrapped.labels.income}
                      </div>
                      <div className="font-bold text-[var(--strata-money-income)]">
                        <AmountText minor={report.totalIncomeMinor} currency={currency} />
                      </div>
                    </div>
                    <div>
                      <div className="text-[11px] text-[var(--strata-text-muted)]">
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
                </div>

                <div className="pointer-events-auto relative z-20 space-y-2 pt-1">
                  <Button
                    type="button"
                    onClick={() => void handleShareCard()}
                    disabled={sharing}
                    className="w-full"
                  >
                    <Download className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                    {sharing ? t.common.saving : t.wrapped.share.exportButton}
                  </Button>
                  <div className="grid grid-cols-2 gap-2">
                    <Button
                      type="button"
                      variant="secondary"
                      onClick={togglePrivacyBlur}
                      className="w-full"
                    >
                      {privacyBlur ? (
                        <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      ) : (
                        <EyeOff className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      )}
                      {privacyBlur ? t.wrapped.share.showAmounts : t.wrapped.share.blurAmounts}
                    </Button>
                    <Button
                      type="button"
                      variant="secondary"
                      onClick={() => selectSlide(0)}
                      className="w-full"
                    >
                      <RotateCcw className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      {t.wrapped.restart}
                    </Button>
                  </div>
                </div>
              </div>
            ) : null}
          </div>
        </div>
      </div>

      {/* Desktop outer next chevron */}
      <button
        type="button"
        onClick={goNext}
        disabled={isLastSlide}
        aria-label={t.stories.nextSlide}
        className="ml-4 hidden h-12 w-12 shrink-0 cursor-pointer items-center justify-center rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/80 text-[var(--strata-text-primary)] backdrop-blur-md transition hover:border-[var(--strata-border-strong)] disabled:opacity-30 sm:flex"
      >
        <ChevronRight className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
      </button>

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
