"use client";

import { useCallback, useState } from "react";
import Link from "next/link";
import { Award, Layers } from "lucide-react";
import type { StoryFeedItem } from "@strata/api-contract";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";
import { cn } from "@/lib/utils";
import { StoryPlayerModal } from "./story-player-modal";

export interface WrappedEntryBanner {
  active: boolean;
  year: number;
  isAdminPreview: boolean;
}

interface StoriesStripProps {
  stories: StoryFeedItem[];
  wrappedEntry: WrappedEntryBanner;
  onStoryViewed?: (storyId: string) => void;
}

export function StoriesStrip({
  stories,
  wrappedEntry,
  onStoryViewed,
}: StoriesStripProps) {
  const { locale, t } = useI18n();
  const [playerOpen, setPlayerOpen] = useState(false);
  const [initialIndex, setInitialIndex] = useState(0);

  const handleViewed = useCallback(
    (storyId: string) => {
      onStoryViewed?.(storyId);
      void apiFetch(`/api/v1/stories/${storyId}/view`, {
        method: "POST",
        keepalive: true,
      }).catch(() => {
        // Non-fatal; will retry on next open
      });
    },
    [onStoryViewed]
  );

  if (stories.length === 0 && !wrappedEntry.active) {
    return null;
  }

  return (
    <>
      <section
        aria-label={t.stories.stripAriaLabel}
        className="strata-scroll -mx-1 flex items-stretch gap-2.5 overflow-x-auto px-1 pb-1"
      >
        {wrappedEntry.active ? (
          <Link
            href={`/wrapped?year=${wrappedEntry.year}`}
            className="strata-frosted group relative flex min-h-[84px] w-[132px] shrink-0 flex-col justify-between overflow-hidden rounded-2xl border border-[var(--strata-border-strong)] p-3 transition hover:scale-[1.01] sm:w-[152px]"
            style={{
              backgroundImage:
                "linear-gradient(135deg, color-mix(in srgb, var(--strata-story-ring-start) 22%, var(--strata-bg-surface)), color-mix(in srgb, var(--strata-story-ring-end) 18%, var(--strata-bg-surface)))",
            }}
          >
            <div className="flex items-center justify-between gap-1">
              <Award
                className="h-4 w-4 shrink-0 text-[var(--strata-accent-brand)]"
                strokeWidth={1.75}
                aria-hidden="true"
              />
              {wrappedEntry.isAdminPreview ? (
                <span className="rounded-full bg-[var(--strata-radar-warn)]/20 px-1.5 py-0.5 text-[9px] font-semibold text-[var(--strata-radar-warn)]">
                  {t.stories.previewBadge}
                </span>
              ) : (
                <span className="rounded-full bg-[var(--strata-accent-brand)]/15 px-1.5 py-0.5 text-[9px] font-semibold text-[var(--strata-accent-brand)]">
                  {wrappedEntry.year}
                </span>
              )}
            </div>
            <div className="min-w-0">
              <div className="truncate text-xs font-bold text-[var(--strata-text-primary)]">
                {t.wrapped.entryTitle}
              </div>
              <div className="truncate text-[10px] text-[var(--strata-text-secondary)]">
                {t.wrapped.entrySubtitle.replace("{year}", String(wrappedEntry.year))}
              </div>
            </div>
          </Link>
        ) : null}

        {stories.map((story, idx) => {
          const title = locale === "en" ? story.title_en : story.title_ru;
          const badge = locale === "en" ? story.badge_en : story.badge_ru;
          const unviewed = !story.is_viewed;

          return (
            <button
              key={story.id}
              type="button"
              onClick={() => {
                setInitialIndex(idx);
                setPlayerOpen(true);
              }}
              data-story-viewed={story.is_viewed ? "true" : "false"}
              className="group flex w-[84px] shrink-0 cursor-pointer flex-col items-center gap-1.5 rounded-2xl p-1 text-center transition hover:opacity-95 focus-visible:outline-none sm:w-[92px]"
            >
              <span
                className={cn(
                  "relative flex h-16 w-16 items-center justify-center rounded-full p-[2.5px] transition",
                  unviewed ? "" : "bg-[var(--strata-border-strong)] opacity-75"
                )}
                style={
                  unviewed
                    ? {
                        backgroundImage:
                          "linear-gradient(135deg, var(--strata-story-ring-start), var(--strata-story-ring-mid), var(--strata-story-ring-end))",
                      }
                    : undefined
                }
              >
                <span className="flex h-full w-full items-center justify-center overflow-hidden rounded-full border-2 border-[var(--strata-bg-canvas)] bg-[var(--strata-bg-elevated)]">
                  {story.cover_image_url ? (
                    /* eslint-disable-next-line @next/next/no-img-element */
                    <img
                      src={story.cover_image_url}
                      alt=""
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <Layers
                      className="h-5 w-5 text-[var(--strata-text-secondary)]"
                      strokeWidth={1.75}
                      aria-hidden="true"
                    />
                  )}
                </span>
                {story.is_admin_preview ? (
                  <span className="absolute -bottom-1 rounded-full bg-[var(--strata-radar-warn)] px-1.5 py-0.5 text-[9px] font-bold text-[var(--strata-bg-canvas)]">
                    {t.stories.previewShort}
                  </span>
                ) : badge ? (
                  <span className="absolute -bottom-1 max-w-[76px] truncate rounded-full bg-[var(--strata-bg-surface)] px-1.5 py-0.5 text-[9px] font-semibold text-[var(--strata-text-primary)] ring-1 ring-[var(--strata-border-strong)]">
                    {badge}
                  </span>
                ) : null}
              </span>
              <span
                className={cn(
                  "line-clamp-2 w-full text-[11px] leading-tight",
                  unviewed
                    ? "font-semibold text-[var(--strata-text-primary)]"
                    : "font-medium text-[var(--strata-text-muted)]"
                )}
              >
                {title}
              </span>
            </button>
          );
        })}
      </section>

      <StoryPlayerModal
        open={playerOpen}
        stories={stories}
        initialStoryIndex={initialIndex}
        onClose={() => setPlayerOpen(false)}
        onStoryViewed={handleViewed}
      />
    </>
  );
}
