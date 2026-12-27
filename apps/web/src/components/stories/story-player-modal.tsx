"use client";

import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type TouchEvent,
} from "react";
import { createPortal } from "react-dom";
import Link from "next/link";
import {
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Pause,
  Play,
  X,
} from "lucide-react";
import type { StorySlide } from "@strata/api-contract";
import { useI18n } from "@/lib/i18n/client";
import { cn } from "@/lib/utils";

export interface PlayableStory {
  id: string;
  title_ru: string;
  title_en: string;
  badge_ru: string | null;
  badge_en: string | null;
  cover_image_url: string | null;
  is_admin_preview?: boolean;
  slides: StorySlide[];
}

interface StoryPlayerModalProps {
  open: boolean;
  stories: PlayableStory[];
  initialStoryIndex: number;
  previewMode?: boolean;
  onClose: () => void;
  onStoryViewed?: (storyId: string) => void;
}

const SLIDE_DURATION_MS = 6000;

function getAccentGradientStyle(token: string | null | undefined): string {
  switch (token) {
    case "ocean":
      return "radial-gradient(circle at 20% 15%, color-mix(in srgb, var(--strata-accent-secondary) 42%, transparent), transparent 62%), radial-gradient(circle at 80% 85%, color-mix(in srgb, var(--strata-accent-brand) 28%, transparent), transparent 60%)";
    case "amethyst":
      return "radial-gradient(circle at 25% 15%, color-mix(in srgb, var(--strata-goal-envelope) 42%, transparent), transparent 62%), radial-gradient(circle at 85% 80%, color-mix(in srgb, var(--strata-accent-secondary) 24%, transparent), transparent 60%)";
    case "sunset":
      return "radial-gradient(circle at 20% 20%, color-mix(in srgb, var(--strata-radar-warn) 40%, transparent), transparent 62%), radial-gradient(circle at 80% 85%, color-mix(in srgb, var(--strata-money-expense) 26%, transparent), transparent 60%)";
    case "income":
      return "radial-gradient(circle at 25% 20%, color-mix(in srgb, var(--strata-money-income) 38%, transparent), transparent 62%), radial-gradient(circle at 80% 80%, color-mix(in srgb, var(--strata-accent-brand) 25%, transparent), transparent 60%)";
    case "expense":
      return "radial-gradient(circle at 20% 20%, color-mix(in srgb, var(--strata-money-expense) 35%, transparent), transparent 62%), radial-gradient(circle at 80% 85%, color-mix(in srgb, var(--strata-radar-warn) 22%, transparent), transparent 60%)";
    case "goal":
      return "radial-gradient(circle at 30% 20%, color-mix(in srgb, var(--strata-goal-envelope) 40%, transparent), transparent 62%), radial-gradient(circle at 75% 85%, color-mix(in srgb, var(--strata-accent-brand) 24%, transparent), transparent 60%)";
    case "graphite":
      return "radial-gradient(circle at 25% 15%, color-mix(in srgb, var(--strata-text-secondary) 22%, transparent), transparent 62%), radial-gradient(circle at 80% 85%, color-mix(in srgb, var(--strata-border-strong) 30%, transparent), transparent 60%)";
    case "emerald":
    default:
      return "radial-gradient(circle at 20% 15%, color-mix(in srgb, var(--strata-accent-brand) 40%, transparent), transparent 62%), radial-gradient(circle at 80% 85%, color-mix(in srgb, var(--strata-accent-secondary) 28%, transparent), transparent 60%)";
  }
}

export function StoryPlayerModal(props: StoryPlayerModalProps) {
  if (!props.open || props.stories.length === 0 || typeof document === "undefined") {
    return null;
  }
  const activeKey = `${props.initialStoryIndex}-${props.stories[props.initialStoryIndex]?.id ?? "0"}-${props.previewMode ? "p" : "u"}`;
  return <StoryPlayerModalInner key={activeKey} {...props} />;
}

function subscribeReducedMotion(cb: () => void) {
  const mq = window.matchMedia("(prefers-reduced-motion: reduce)");
  mq.addEventListener("change", cb);
  return () => mq.removeEventListener("change", cb);
}

function getReducedMotionSnapshot() {
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

function StoryPlayerModalInner({
  open,
  stories,
  initialStoryIndex,
  previewMode = false,
  onClose,
  onStoryViewed,
}: StoryPlayerModalProps) {
  const { locale, t } = useI18n();
  const [storyIndex, setStoryIndex] = useState(() =>
    Math.max(0, Math.min(initialStoryIndex, stories.length - 1))
  );
  const [slideIndex, setSlideIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const [progress, setProgress] = useState(0);
  const [failedMedia, setFailedMedia] = useState<Record<string, boolean>>({});
  const reducedMotion = useSyncExternalStore(
    subscribeReducedMotion,
    getReducedMotionSnapshot,
    () => false
  );

  const viewedIdsRef = useRef<Set<string>>(new Set());
  const progressRef = useRef(0);
  const touchStartRef = useRef<{ x: number; y: number; time: number } | null>(null);
  const closeBtnRef = useRef<HTMLButtonElement>(null);

  const currentStory = stories[storyIndex] ?? null;
  const currentSlides = useMemo(
    () => (currentStory ? [...currentStory.slides].sort((a, b) => a.slide_order - b.slide_order) : []),
    [currentStory]
  );
  const currentSlide = currentSlides[slideIndex] ?? null;

  // Lock body scroll and focus close button while modal is open
  useEffect(() => {
    if (!open) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    closeBtnRef.current?.focus();
    return () => {
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);

  // Mark viewed whenever active story changes
  useEffect(() => {
    if (!open || previewMode || !currentStory) return;
    if (viewedIdsRef.current.has(currentStory.id)) return;
    viewedIdsRef.current.add(currentStory.id);
    onStoryViewed?.(currentStory.id);
  }, [open, previewMode, currentStory, onStoryViewed]);

  const goNext = useCallback(() => {
    if (!currentStory) return;
    progressRef.current = 0;
    if (slideIndex < currentSlides.length - 1) {
      setSlideIndex((i) => i + 1);
      setProgress(0);
      return;
    }
    if (storyIndex < stories.length - 1) {
      setStoryIndex((s) => s + 1);
      setSlideIndex(0);
      setProgress(0);
      return;
    }
    onClose();
  }, [currentStory, slideIndex, currentSlides.length, storyIndex, stories.length, onClose]);

  const goPrev = useCallback(() => {
    if (slideIndex > 0) {
      progressRef.current = 0;
      setSlideIndex((i) => i - 1);
      setProgress(0);
      return;
    }
    if (storyIndex > 0) {
      progressRef.current = 0;
      const prevStory = stories[storyIndex - 1];
      const prevSlidesCount = prevStory?.slides.length ?? 1;
      setStoryIndex((s) => s - 1);
      setSlideIndex(Math.max(0, prevSlidesCount - 1));
      setProgress(0);
    }
  }, [slideIndex, storyIndex, stories]);

  // Auto-advance progress timer without side effects inside state updater
  useEffect(() => {
    if (!open || paused || reducedMotion || !currentSlide) return;
    const stepMs = 50;
    let advanced = false;
    const id = window.setInterval(() => {
      const next = progressRef.current + (stepMs / SLIDE_DURATION_MS) * 100;
      if (next >= 100) {
        if (!advanced) {
          advanced = true;
          progressRef.current = 100;
          setProgress(100);
          goNext();
        }
        return;
      }
      progressRef.current = next;
      setProgress(next);
    }, stepMs);
    return () => window.clearInterval(id);
  }, [open, paused, reducedMotion, currentSlide, goNext]);

  // Keyboard navigation
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        onClose();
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
  }, [open, onClose, goNext, goPrev]);

  function handleTouchStart(e: TouchEvent<HTMLDivElement>) {
    const touch = e.touches[0];
    if (!touch) return;
    touchStartRef.current = { x: touch.clientX, y: touch.clientY, time: Date.now() };
    setPaused(true);
  }

  function handleTouchEnd(e: TouchEvent<HTMLDivElement>) {
    setPaused(false);
    const start = touchStartRef.current;
    touchStartRef.current = null;
    const touch = e.changedTouches[0];
    if (!start || !touch) return;

    const dx = touch.clientX - start.x;
    const dy = touch.clientY - start.y;
    const absX = Math.abs(dx);
    const absY = Math.abs(dy);

    if (dy > 90 && absY > absX * 1.4) {
      onClose();
      return;
    }

    if (absX > 60 && absX > absY * 1.3) {
      if (dx < 0 && storyIndex < stories.length - 1) {
        progressRef.current = 0;
        setStoryIndex((s) => s + 1);
        setSlideIndex(0);
        setProgress(0);
      } else if (dx > 0 && storyIndex > 0) {
        progressRef.current = 0;
        setStoryIndex((s) => s - 1);
        setSlideIndex(0);
        setProgress(0);
      } else if (dx < 0) {
        onClose();
      }
    }
  }

  if (!open || !currentStory || !currentSlide || typeof document === "undefined") {
    return null;
  }

  const storyTitle = locale === "en" ? currentStory.title_en : currentStory.title_ru;
  const storyBadge = locale === "en" ? currentStory.badge_en : currentStory.badge_ru;
  const slideTitle = locale === "en" ? currentSlide.title_en : currentSlide.title_ru;
  const slideBody = locale === "en" ? currentSlide.body_en : currentSlide.body_ru;
  const ctaLabel = locale === "en" ? currentSlide.cta_label_en : currentSlide.cta_label_ru;
  const ctaHref = currentSlide.cta_href;
  const mediaUrl = currentSlide.media_url && !failedMedia[currentSlide.id] ? currentSlide.media_url : null;
  const isExternalCta = Boolean(ctaHref && ctaHref.startsWith("https://"));

  return createPortal(
    <div
      role="dialog"
      aria-modal="true"
      aria-label={storyTitle}
      className="fixed inset-0 z-[120] flex items-center justify-center bg-[var(--strata-bg-canvas)]/95 p-0 backdrop-blur-xl sm:p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        className="relative flex h-full w-full max-w-[440px] flex-col overflow-hidden bg-[var(--strata-bg-surface)] shadow-2xl sm:h-[min(86vh,780px)] sm:rounded-[32px] sm:border sm:border-[var(--strata-border-strong)]"
        style={{ backgroundImage: getAccentGradientStyle(currentSlide.accent_token) }}
        onTouchStart={handleTouchStart}
        onTouchEnd={handleTouchEnd}
      >
        {/* Background Media with readable scrim */}
        {mediaUrl ? (
          <>
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img
              src={mediaUrl}
              alt={slideTitle}
              onError={() => setFailedMedia((prev) => ({ ...prev, [currentSlide.id]: true }))}
              className="pointer-events-none absolute inset-0 h-full w-full object-cover"
            />
            <div
              className="pointer-events-none absolute inset-0"
              style={{
                background:
                  "linear-gradient(180deg, rgba(7,8,11,0.68) 0%, rgba(7,8,11,0.22) 38%, rgba(7,8,11,0.88) 100%)",
              }}
            />
          </>
        ) : null}

        {/* Top Header & Progress Segments */}
        <div className="relative z-20 space-y-3 px-4 pt-4 pb-2">
          <div className="flex items-center gap-1.5">
            {currentSlides.map((slide, idx) => {
              const widthPct = idx < slideIndex ? 100 : idx === slideIndex ? progress : 0;
              return (
                <div
                  key={slide.id}
                  className={cn(
                    "h-1 flex-1 overflow-hidden rounded-full",
                    mediaUrl ? "bg-white/25" : "bg-[var(--strata-text-primary)]/15"
                  )}
                >
                  <div
                    className={cn(
                      "h-full rounded-full transition-[width] duration-75 ease-linear",
                      mediaUrl ? "bg-white" : "bg-[var(--strata-accent-brand)]"
                    )}
                    style={{ width: `${Math.min(100, Math.max(0, widthPct))}%` }}
                  />
                </div>
              );
            })}
          </div>

          <div className="flex items-center justify-between gap-2">
            <div className="flex min-w-0 items-center gap-2.5">
              <div
                className={cn(
                  "flex h-9 w-9 shrink-0 items-center justify-center overflow-hidden rounded-full border",
                  mediaUrl
                    ? "border-white/30 bg-white/15 text-white"
                    : "border-[var(--strata-border-strong)] bg-[var(--strata-bg-elevated)] text-[var(--strata-text-primary)]"
                )}
              >
                {currentStory.cover_image_url ? (
                  /* eslint-disable-next-line @next/next/no-img-element */
                  <img
                    src={currentStory.cover_image_url}
                    alt=""
                    className="h-full w-full object-cover"
                  />
                ) : (
                  <span className="text-xs font-bold">
                    {storyTitle.slice(0, 1).toUpperCase()}
                  </span>
                )}
              </div>
              <div className="min-w-0">
                <div className="flex items-center gap-1.5">
                  <span
                    className={cn(
                      "truncate text-sm font-semibold",
                      mediaUrl ? "text-white" : "text-[var(--strata-text-primary)]"
                    )}
                  >
                    {storyTitle}
                  </span>
                  {currentStory.is_admin_preview || previewMode ? (
                    <span className="shrink-0 rounded-full bg-[var(--strata-radar-warn)]/20 px-2 py-0.5 text-[10px] font-semibold text-[var(--strata-radar-warn)]">
                      {t.stories.previewBadge}
                    </span>
                  ) : null}
                </div>
                {storyBadge ? (
                  <div
                    className={cn(
                      "truncate text-[11px]",
                      mediaUrl ? "text-white/75" : "text-[var(--strata-text-secondary)]"
                    )}
                  >
                    {storyBadge}
                  </div>
                ) : null}
              </div>
            </div>

            <div className="flex shrink-0 items-center gap-1">
              <button
                type="button"
                onClick={() => setPaused((p) => !p)}
                aria-label={paused ? t.stories.play : t.stories.pause}
                className={cn(
                  "flex h-11 w-11 cursor-pointer items-center justify-center rounded-full transition",
                  mediaUrl
                    ? "text-white hover:bg-white/15"
                    : "text-[var(--strata-text-primary)] hover:bg-[var(--strata-bg-elevated)]"
                )}
              >
                {paused ? (
                  <Play className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                ) : (
                  <Pause className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                )}
              </button>
              <button
                ref={closeBtnRef}
                type="button"
                onClick={onClose}
                aria-label={t.common.close}
                className={cn(
                  "flex h-11 w-11 cursor-pointer items-center justify-center rounded-full transition",
                  mediaUrl
                    ? "text-white hover:bg-white/15"
                    : "text-[var(--strata-text-primary)] hover:bg-[var(--strata-bg-elevated)]"
                )}
              >
                <X className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </button>
            </div>
          </div>
        </div>

        {/* Tap zones (Left 30% prev, Right 70% next) */}
        <div className="relative z-10 flex flex-1 flex-col justify-end p-5 pb-7 sm:p-6 sm:pb-8">
          <div className="absolute inset-0 z-0 flex">
            <button
              type="button"
              aria-label={t.stories.previousSlide}
              onClick={goPrev}
              className="h-full w-[30%] cursor-pointer focus-visible:outline-none"
            />
            <button
              type="button"
              aria-label={t.stories.nextSlide}
              onClick={goNext}
              className="h-full w-[70%] cursor-pointer focus-visible:outline-none"
            />
          </div>

          <div className="pointer-events-none relative z-10 space-y-3">
            <h2
              className={cn(
                "text-2xl leading-tight font-extrabold tracking-tight sm:text-[28px]",
                mediaUrl ? "text-white" : "text-[var(--strata-text-primary)]"
              )}
            >
              {slideTitle}
            </h2>
            {slideBody ? (
              <p
                className={cn(
                  "text-sm leading-relaxed whitespace-pre-line sm:text-[15px]",
                  mediaUrl ? "text-white/90" : "text-[var(--strata-text-secondary)]"
                )}
              >
                {slideBody}
              </p>
            ) : null}

            {ctaHref && ctaLabel ? (
              <div className="pointer-events-auto pt-2">
                {isExternalCta ? (
                  <a
                    href={ctaHref}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full bg-[var(--strata-accent-brand)] px-5 text-sm font-semibold text-[var(--strata-bg-canvas)] transition hover:opacity-95"
                  >
                    <span>{ctaLabel}</span>
                    <ArrowUpRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  </a>
                ) : (
                  <Link
                    href={ctaHref}
                    onClick={onClose}
                    className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full bg-[var(--strata-accent-brand)] px-5 text-sm font-semibold text-[var(--strata-bg-canvas)] transition hover:opacity-95"
                  >
                    <span>{ctaLabel}</span>
                    <ArrowUpRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  </Link>
                )}
              </div>
            ) : null}
          </div>
        </div>

        {/* Desktop side chevrons */}
        <div className="pointer-events-none absolute inset-x-2 top-1/2 z-20 hidden -translate-y-1/2 items-center justify-between sm:flex">
          <button
            type="button"
            onClick={goPrev}
            disabled={storyIndex === 0 && slideIndex === 0}
            aria-label={t.stories.previousSlide}
            className="pointer-events-auto flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/80 text-[var(--strata-text-primary)] backdrop-blur-md transition disabled:opacity-30"
          >
            <ChevronLeft className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={goNext}
            aria-label={t.stories.nextSlide}
            className="pointer-events-auto flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)]/80 text-[var(--strata-text-primary)] backdrop-blur-md transition"
          >
            <ChevronRight className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
          </button>
        </div>
      </div>
    </div>,
    document.body
  );
}
