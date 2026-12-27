"use client";

import { useRef, useState, type ChangeEvent, type FormEvent } from "react";
import {
  ArrowDown,
  ArrowUp,
  Eye,
  ImagePlus,
  Layers,
  Pencil,
  Plus,
  Trash2,
  Upload,
} from "lucide-react";
import { toast } from "sonner";
import type {
  Story,
  StoryAccentToken,
  StorySlide,
} from "@strata/api-contract";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { ModalDialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Switch } from "@/components/ui/switch";
import { StoryPlayerModal } from "@/components/stories/story-player-modal";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";

export type AdminStoryItem = Story & { slides: StorySlide[] };

const ACCENT_TOKENS: StoryAccentToken[] = [
  "emerald",
  "ocean",
  "amethyst",
  "sunset",
  "graphite",
  "income",
  "expense",
  "goal",
];

function isoToLocalInput(iso: string | null): string {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function localInputToIso(val: string): string | null {
  const trimmed = val.trim();
  if (!trimmed) return null;
  const d = new Date(trimmed);
  if (Number.isNaN(d.getTime())) return null;
  return d.toISOString();
}

interface AdminStoriesSectionProps {
  initialStories: AdminStoryItem[];
}

export function AdminStoriesSection({ initialStories }: AdminStoriesSectionProps) {
  const { locale, t } = useI18n();
  const [stories, setStories] = useState<AdminStoryItem[]>(initialStories);
  const [busyId, setBusyId] = useState<string | null>(null);

  // Story dialog state
  const [storyDialogOpen, setStoryDialogOpen] = useState(false);
  const [editingStory, setEditingStory] = useState<AdminStoryItem | null>(null);
  const [slug, setSlug] = useState("");
  const [titleRu, setTitleRu] = useState("");
  const [titleEn, setTitleEn] = useState("");
  const [badgeRu, setBadgeRu] = useState("");
  const [badgeEn, setBadgeEn] = useState("");
  const [coverUrl, setCoverUrl] = useState("");
  const [sortOrder, setSortOrder] = useState("0");
  const [isPublished, setIsPublished] = useState(false);
  const [adminPreview, setAdminPreview] = useState(true);
  const [startsAt, setStartsAt] = useState("");
  const [endsAt, setEndsAt] = useState("");
  const [savingStory, setSavingStory] = useState(false);
  const [uploadingCover, setUploadingCover] = useState(false);
  const coverInputRef = useRef<HTMLInputElement>(null);

  // Delete story confirm
  const [storyToDelete, setStoryToDelete] = useState<AdminStoryItem | null>(null);

  // Slide dialog state
  const [slideStoryId, setSlideStoryId] = useState<string | null>(null);
  const [editingSlide, setEditingSlide] = useState<StorySlide | null>(null);
  const [slideTitleRu, setSlideTitleRu] = useState("");
  const [slideTitleEn, setSlideTitleEn] = useState("");
  const [slideBodyRu, setSlideBodyRu] = useState("");
  const [slideBodyEn, setSlideBodyEn] = useState("");
  const [slideMediaUrl, setSlideMediaUrl] = useState("");
  const [slideCtaLabelRu, setSlideCtaLabelRu] = useState("");
  const [slideCtaLabelEn, setSlideCtaLabelEn] = useState("");
  const [slideCtaHref, setSlideCtaHref] = useState("");
  const [slideAccent, setSlideAccent] = useState<StoryAccentToken>("emerald");
  const [savingSlide, setSavingSlide] = useState(false);
  const [uploadingSlideMedia, setUploadingSlideMedia] = useState(false);
  const slideMediaInputRef = useRef<HTMLInputElement>(null);

  // Live preview modal
  const [previewStory, setPreviewStory] = useState<AdminStoryItem | null>(null);

  function openCreateStory() {
    setEditingStory(null);
    setSlug("");
    setTitleRu("");
    setTitleEn("");
    setBadgeRu("");
    setBadgeEn("");
    setCoverUrl("");
    setSortOrder(String(stories.length));
    setIsPublished(false);
    setAdminPreview(true);
    setStartsAt("");
    setEndsAt("");
    setStoryDialogOpen(true);
  }

  function openEditStory(story: AdminStoryItem) {
    setEditingStory(story);
    setSlug(story.slug);
    setTitleRu(story.title_ru);
    setTitleEn(story.title_en);
    setBadgeRu(story.badge_ru ?? "");
    setBadgeEn(story.badge_en ?? "");
    setCoverUrl(story.cover_image_url ?? "");
    setSortOrder(String(story.sort_order));
    setIsPublished(story.is_published);
    setAdminPreview(story.admin_preview);
    setStartsAt(isoToLocalInput(story.starts_at));
    setEndsAt(isoToLocalInput(story.ends_at));
    setStoryDialogOpen(true);
  }

  function openCreateSlide(storyId: string) {
    setSlideStoryId(storyId);
    setEditingSlide(null);
    setSlideTitleRu("");
    setSlideTitleEn("");
    setSlideBodyRu("");
    setSlideBodyEn("");
    setSlideMediaUrl("");
    setSlideCtaLabelRu("");
    setSlideCtaLabelEn("");
    setSlideCtaHref("");
    setSlideAccent("emerald");
  }

  function openEditSlide(storyId: string, slide: StorySlide) {
    setSlideStoryId(storyId);
    setEditingSlide(slide);
    setSlideTitleRu(slide.title_ru);
    setSlideTitleEn(slide.title_en);
    setSlideBodyRu(slide.body_ru);
    setSlideBodyEn(slide.body_en);
    setSlideMediaUrl(slide.media_url ?? "");
    setSlideCtaLabelRu(slide.cta_label_ru ?? "");
    setSlideCtaLabelEn(slide.cta_label_en ?? "");
    setSlideCtaHref(slide.cta_href ?? "");
    const accent = ACCENT_TOKENS.includes(slide.accent_token as StoryAccentToken)
      ? (slide.accent_token as StoryAccentToken)
      : "emerald";
    setSlideAccent(accent);
  }

  async function uploadImageFile(file: File): Promise<string | null> {
    if (file.size > 5 * 1024 * 1024) {
      toast.error(t.admin.stories.uploadTooLarge);
      return null;
    }
    const formData = new FormData();
    formData.append("file", file);
    const res = await apiFetch("/api/v1/admin/stories/media", {
      method: "POST",
      body: formData,
    });
    if (!res.ok) {
      toast.error(t.admin.stories.uploadError);
      return null;
    }
    const json = (await res.json()) as { url: string };
    toast.success(t.admin.stories.uploadSuccess);
    return json.url;
  }

  async function handleCoverUpload(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    setUploadingCover(true);
    try {
      const url = await uploadImageFile(file);
      if (url) setCoverUrl(url);
    } finally {
      setUploadingCover(false);
    }
  }

  async function handleSlideMediaUpload(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    setUploadingSlideMedia(true);
    try {
      const url = await uploadImageFile(file);
      if (url) setSlideMediaUrl(url);
    } finally {
      setUploadingSlideMedia(false);
    }
  }

  async function handleSaveStory(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const startsIso = localInputToIso(startsAt);
    const endsIso = localInputToIso(endsAt);
    if (startsIso && endsIso && Date.parse(startsIso) > Date.parse(endsIso)) {
      toast.error(t.admin.stories.invalidSchedule);
      return;
    }

    const parsedOrder = Number.parseInt(sortOrder, 10);
    const payload = {
      slug: slug.trim().toLowerCase(),
      title_ru: titleRu.trim(),
      title_en: titleEn.trim(),
      badge_ru: badgeRu.trim() || null,
      badge_en: badgeEn.trim() || null,
      cover_image_url: coverUrl.trim() || null,
      sort_order: Number.isInteger(parsedOrder) ? parsedOrder : 0,
      is_published: isPublished,
      admin_preview: adminPreview,
      starts_at: startsIso,
      ends_at: endsIso,
    };

    setSavingStory(true);
    try {
      const res = await apiFetch(
        editingStory
          ? `/api/v1/admin/stories/${editingStory.id}`
          : "/api/v1/admin/stories",
        {
          method: editingStory ? "PATCH" : "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        }
      );

      if (res.status === 409) {
        toast.error(t.admin.stories.duplicateSlug);
        return;
      }
      if (!res.ok) {
        const err = (await res.json().catch(() => null)) as { message?: string } | null;
        toast.error(err?.message ?? t.errors.generic);
        return;
      }

      const json = (await res.json()) as { story: AdminStoryItem };
      setStories((prev) => {
        const next = editingStory
          ? prev.map((s) => (s.id === json.story.id ? json.story : s))
          : [...prev, json.story];
        return next.sort((a, b) => a.sort_order - b.sort_order);
      });
      setStoryDialogOpen(false);
      toast.success(editingStory ? t.admin.stories.updatedToast : t.admin.stories.createdToast);
    } finally {
      setSavingStory(false);
    }
  }

  async function handleToggleStoryFlag(
    story: AdminStoryItem,
    field: "is_published" | "admin_preview",
    value: boolean
  ) {
    setBusyId(story.id);
    try {
      const res = await apiFetch(`/api/v1/admin/stories/${story.id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ [field]: value }),
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      const json = (await res.json()) as { story: AdminStoryItem };
      setStories((prev) => prev.map((s) => (s.id === story.id ? json.story : s)));
      toast.success(t.admin.stories.updatedToast);
    } finally {
      setBusyId(null);
    }
  }

  async function handleDeleteStory(story: AdminStoryItem) {
    setBusyId(story.id);
    try {
      const res = await apiFetch(`/api/v1/admin/stories/${story.id}`, {
        method: "DELETE",
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      setStories((prev) => prev.filter((s) => s.id !== story.id));
      setStoryToDelete(null);
      toast.success(t.admin.stories.deletedToast);
    } finally {
      setBusyId(null);
    }
  }

  async function handleSaveSlide(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!slideStoryId) return;

    const payload = {
      title_ru: slideTitleRu.trim(),
      title_en: slideTitleEn.trim(),
      body_ru: slideBodyRu.trim(),
      body_en: slideBodyEn.trim(),
      media_url: slideMediaUrl.trim() || null,
      cta_label_ru: slideCtaLabelRu.trim() || null,
      cta_label_en: slideCtaLabelEn.trim() || null,
      cta_href: slideCtaHref.trim() || null,
      accent_token: slideAccent,
    };

    setSavingSlide(true);
    try {
      const url = editingSlide
        ? `/api/v1/admin/stories/${slideStoryId}/slides/${editingSlide.id}`
        : `/api/v1/admin/stories/${slideStoryId}/slides`;
      const res = await apiFetch(url, {
        method: editingSlide ? "PATCH" : "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      if (!res.ok) {
        const err = (await res.json().catch(() => null)) as { message?: string } | null;
        toast.error(err?.message ?? t.errors.generic);
        return;
      }
      const json = (await res.json()) as { slide: StorySlide };
      setStories((prev) =>
        prev.map((story) => {
          if (story.id !== slideStoryId) return story;
          const nextSlides = editingSlide
            ? story.slides.map((sl) => (sl.id === json.slide.id ? json.slide : sl))
            : [...story.slides, json.slide];
          return {
            ...story,
            slides: nextSlides.sort((a, b) => a.slide_order - b.slide_order),
          };
        })
      );
      setSlideStoryId(null);
      toast.success(editingSlide ? t.admin.stories.slideUpdatedToast : t.admin.stories.slideCreatedToast);
    } finally {
      setSavingSlide(false);
    }
  }

  async function handleDeleteSlide(storyId: string, slideId: string) {
    setBusyId(slideId);
    try {
      const res = await apiFetch(`/api/v1/admin/stories/${storyId}/slides/${slideId}`, {
        method: "DELETE",
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      setStories((prev) =>
        prev.map((story) =>
          story.id === storyId
            ? { ...story, slides: story.slides.filter((sl) => sl.id !== slideId) }
            : story
        )
      );
      toast.success(t.admin.stories.slideDeletedToast);
    } finally {
      setBusyId(null);
    }
  }

  async function handleMoveSlide(story: AdminStoryItem, index: number, delta: -1 | 1) {
    const targetIdx = index + delta;
    if (targetIdx < 0 || targetIdx >= story.slides.length) return;
    const ordered = [...story.slides];
    const [moved] = ordered.splice(index, 1);
    if (!moved) return;
    ordered.splice(targetIdx, 0, moved);

    setBusyId(story.id);
    try {
      const res = await apiFetch(`/api/v1/admin/stories/${story.id}/slides/reorder`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ ordered_ids: ordered.map((s) => s.id) }),
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      const json = (await res.json()) as { slides: StorySlide[] };
      setStories((prev) =>
        prev.map((s) => (s.id === story.id ? { ...s, slides: json.slides } : s))
      );
    } finally {
      setBusyId(null);
    }
  }

  return (
    <Card className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <CardHeader className="min-w-0 flex-1 space-y-1 p-0">
          <CardTitle className="flex items-center gap-2 text-lg">
            <Layers
              className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
              strokeWidth={1.75}
              aria-hidden="true"
            />
            {t.admin.stories.title}
          </CardTitle>
          <CardDescription>{t.admin.stories.subtitle}</CardDescription>
        </CardHeader>
        <Button type="button" size="sm" onClick={openCreateStory} className="w-full shrink-0 sm:w-auto">
          <Plus className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
          {t.admin.stories.createButton}
        </Button>
      </div>

      {stories.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-[var(--strata-border-subtle)] p-6 text-center text-sm text-[var(--strata-text-muted)]">
          {t.admin.stories.empty}
        </div>
      ) : (
        <div className="space-y-3">
          {stories.map((story) => {
            const title = locale === "en" ? story.title_en : story.title_ru;
            const badge = locale === "en" ? story.badge_en : story.badge_ru;
            const busy = busyId === story.id;
            return (
              <div
                key={story.id}
                data-story-slug={story.slug}
                className="space-y-3 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] p-3.5 sm:p-4"
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="flex min-w-0 items-start gap-3">
                    <div className="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-xl border border-[var(--strata-border-strong)] bg-[var(--strata-bg-surface)]">
                      {story.cover_image_url ? (
                        /* eslint-disable-next-line @next/next/no-img-element */
                        <img
                          src={story.cover_image_url}
                          alt=""
                          className="h-full w-full object-cover"
                        />
                      ) : (
                        <Layers
                          className="h-5 w-5 text-[var(--strata-text-muted)]"
                          strokeWidth={1.75}
                          aria-hidden="true"
                        />
                      )}
                    </div>
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="truncate font-semibold text-[var(--strata-text-primary)]">
                          {title}
                        </span>
                        <Badge tone="default">/{story.slug}</Badge>
                        {badge ? <Badge tone="brand">{badge}</Badge> : null}
                        {story.slides.length === 0 ? (
                          <Badge tone="warn">{t.admin.stories.noSlidesBadge}</Badge>
                        ) : (
                          <Badge tone="default">
                            {t.admin.stories.slidesCount.replace("{count}", String(story.slides.length))}
                          </Badge>
                        )}
                      </div>
                      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-[var(--strata-text-muted)]">
                        <span>#{story.sort_order}</span>
                        {story.starts_at ? (
                          <span>{t.admin.stories.startsLabel}: {isoToLocalInput(story.starts_at).replace("T", " ")}</span>
                        ) : null}
                        {story.ends_at ? (
                          <span>{t.admin.stories.endsLabel}: {isoToLocalInput(story.ends_at).replace("T", " ")}</span>
                        ) : null}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-1.5 sm:shrink-0 sm:flex-nowrap sm:gap-2">
                    <div className="flex items-center gap-1.5 rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] px-2.5 py-1">
                      <span className="text-[11px] whitespace-nowrap text-[var(--strata-text-secondary)]">
                        {t.admin.stories.publishedLabel}
                      </span>
                      <Switch
                        checked={story.is_published}
                        disabled={busy}
                        onCheckedChange={(checked) =>
                          void handleToggleStoryFlag(story, "is_published", checked)
                        }
                        aria-label={t.admin.stories.publishedLabel}
                      />
                    </div>
                    <div className="flex items-center gap-1.5 rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] px-2.5 py-1">
                      <span className="text-[11px] whitespace-nowrap text-[var(--strata-text-secondary)]">
                        {t.admin.stories.previewLabel}
                      </span>
                      <Switch
                        checked={story.admin_preview}
                        disabled={busy}
                        onCheckedChange={(checked) =>
                          void handleToggleStoryFlag(story, "admin_preview", checked)
                        }
                        aria-label={t.admin.stories.previewLabel}
                      />
                    </div>
                    <div className="flex shrink-0 items-center gap-1.5">
                      <Button
                        type="button"
                        variant="secondary"
                        size="icon"
                        disabled={story.slides.length === 0}
                        onClick={() => setPreviewStory(story)}
                        aria-label={t.admin.stories.previewAction}
                        title={t.admin.stories.previewAction}
                        className="h-9 w-9"
                      >
                        <Eye className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      </Button>
                      <Button
                        type="button"
                        variant="secondary"
                        size="icon"
                        onClick={() => openEditStory(story)}
                        aria-label={t.common.edit}
                        title={t.common.edit}
                        className="h-9 w-9"
                      >
                        <Pencil className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon"
                        disabled={busy}
                        onClick={() => setStoryToDelete(story)}
                        aria-label={t.common.delete}
                        className="h-9 w-9 text-[var(--strata-money-expense)]"
                      >
                        <Trash2 className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      </Button>
                    </div>
                  </div>
                </div>

                {/* Slides list */}
                <div className="space-y-2 border-t border-[var(--strata-border-subtle)] pt-3">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-[var(--strata-text-secondary)]">
                      {t.admin.stories.slidesHeading}
                    </span>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      onClick={() => openCreateSlide(story.id)}
                    >
                      <Plus className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                      {t.admin.stories.addSlideButton}
                    </Button>
                  </div>

                  {story.slides.length === 0 ? (
                    <p className="text-xs text-[var(--strata-text-muted)]">
                      {t.admin.stories.emptySlidesHint}
                    </p>
                  ) : (
                    <div className="space-y-1.5">
                      {story.slides.map((slide, idx) => (
                        <div
                          key={slide.id}
                          className="flex flex-col gap-2 rounded-xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] px-3 py-2.5 sm:flex-row sm:items-center sm:justify-between sm:py-2"
                        >
                          <div className="flex min-w-0 flex-1 items-start gap-2.5 sm:items-center">
                            <span className="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[var(--strata-bg-elevated)] text-[11px] font-bold text-[var(--strata-text-secondary)] sm:mt-0">
                              {idx + 1}
                            </span>
                            <div className="min-w-0 flex-1">
                              <div className="break-words text-sm font-medium text-[var(--strata-text-primary)]">
                                {locale === "en" ? slide.title_en : slide.title_ru}
                              </div>
                              <div className="break-words text-[11px] text-[var(--strata-text-muted)]">
                                {slide.accent_token ?? "emerald"}
                                {slide.media_url ? ` · ${t.admin.stories.hasMediaLabel}` : ""}
                                {slide.cta_href ? ` · ${slide.cta_href}` : ""}
                              </div>
                            </div>
                          </div>

                          <div className="flex shrink-0 items-center justify-end gap-1 border-t border-[var(--strata-border-subtle)] pt-1.5 sm:border-t-0 sm:pt-0">
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              disabled={idx === 0 || busy}
                              onClick={() => void handleMoveSlide(story, idx, -1)}
                              aria-label={t.admin.stories.moveSlideUp}
                              className="h-8 w-8"
                            >
                              <ArrowUp className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                            </Button>
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              disabled={idx === story.slides.length - 1 || busy}
                              onClick={() => void handleMoveSlide(story, idx, 1)}
                              aria-label={t.admin.stories.moveSlideDown}
                              className="h-8 w-8"
                            >
                              <ArrowDown className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                            </Button>
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              onClick={() => openEditSlide(story.id, slide)}
                              aria-label={t.common.edit}
                              className="h-8 w-8"
                            >
                              <Pencil className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                            </Button>
                            <Button
                              type="button"
                              variant="ghost"
                              size="icon"
                              disabled={busyId === slide.id}
                              onClick={() => void handleDeleteSlide(story.id, slide.id)}
                              aria-label={t.common.delete}
                              className="h-8 w-8 text-[var(--strata-money-expense)]"
                            >
                              <Trash2 className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                            </Button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Create / Edit Story Modal */}
      <ModalDialog
        open={storyDialogOpen}
        onOpenChange={setStoryDialogOpen}
        title={editingStory ? t.admin.stories.editStoryTitle : t.admin.stories.createStoryTitle}
      >
        <form onSubmit={handleSaveStory} className="space-y-3.5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <Label htmlFor="story-slug">{t.admin.stories.slugLabel}</Label>
              <Input
                id="story-slug"
                value={slug}
                onChange={(e) => setSlug(e.target.value)}
                placeholder="wrapped-2026"
                required
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-order">{t.admin.stories.sortOrderLabel}</Label>
              <Input
                id="story-order"
                type="number"
                value={sortOrder}
                onChange={(e) => setSortOrder(e.target.value)}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-title-ru">{t.admin.stories.titleRuLabel}</Label>
              <Input id="story-title-ru" value={titleRu} onChange={(e) => setTitleRu(e.target.value)} required />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-title-en">{t.admin.stories.titleEnLabel}</Label>
              <Input id="story-title-en" value={titleEn} onChange={(e) => setTitleEn(e.target.value)} required />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-badge-ru">{t.admin.stories.badgeRuLabel}</Label>
              <Input id="story-badge-ru" value={badgeRu} onChange={(e) => setBadgeRu(e.target.value)} />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-badge-en">{t.admin.stories.badgeEnLabel}</Label>
              <Input id="story-badge-en" value={badgeEn} onChange={(e) => setBadgeEn(e.target.value)} />
            </div>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="story-cover-url">{t.admin.stories.coverUrlLabel}</Label>
            <div className="flex gap-2">
              <Input
                id="story-cover-url"
                type="url"
                value={coverUrl}
                onChange={(e) => setCoverUrl(e.target.value)}
                placeholder="https://..."
                className="min-w-0 flex-1"
              />
              <input
                ref={coverInputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp,image/avif"
                className="hidden"
                onChange={(e) => void handleCoverUpload(e)}
              />
              <Button
                type="button"
                variant="secondary"
                disabled={uploadingCover}
                onClick={() => coverInputRef.current?.click()}
              >
                <Upload className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                {uploadingCover ? t.common.saving : t.admin.stories.uploadButton}
              </Button>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <Label htmlFor="story-starts">{t.admin.stories.startsLabel}</Label>
              <Input
                id="story-starts"
                type="datetime-local"
                value={startsAt}
                onChange={(e) => setStartsAt(e.target.value)}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="story-ends">{t.admin.stories.endsLabel}</Label>
              <Input
                id="story-ends"
                type="datetime-local"
                value={endsAt}
                onChange={(e) => setEndsAt(e.target.value)}
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            <div className="flex items-center justify-between gap-2 rounded-2xl bg-[var(--strata-bg-elevated)] p-3">
              <Label htmlFor="story-pub" className="text-xs font-semibold">
                {t.admin.stories.publishedLabel}
              </Label>
              <Switch id="story-pub" checked={isPublished} onCheckedChange={setIsPublished} />
            </div>
            <div className="flex items-center justify-between gap-2 rounded-2xl bg-[var(--strata-bg-elevated)] p-3">
              <Label htmlFor="story-prev" className="text-xs font-semibold">
                {t.admin.stories.previewLabel}
              </Label>
              <Switch id="story-prev" checked={adminPreview} onCheckedChange={setAdminPreview} />
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setStoryDialogOpen(false)}>
              {t.common.cancel}
            </Button>
            <Button type="submit" disabled={savingStory}>
              {savingStory ? t.common.saving : t.common.save}
            </Button>
          </div>
        </form>
      </ModalDialog>

      {/* Create / Edit Slide Modal */}
      <ModalDialog
        open={slideStoryId !== null}
        onOpenChange={(open) => {
          if (!open) setSlideStoryId(null);
        }}
        title={editingSlide ? t.admin.stories.editSlideTitle : t.admin.stories.createSlideTitle}
      >
        <form onSubmit={handleSaveSlide} className="space-y-3.5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <Label htmlFor="slide-title-ru">{t.admin.stories.titleRuLabel}</Label>
              <Input id="slide-title-ru" value={slideTitleRu} onChange={(e) => setSlideTitleRu(e.target.value)} required />
            </div>
            <div className="space-y-1">
              <Label htmlFor="slide-title-en">{t.admin.stories.titleEnLabel}</Label>
              <Input id="slide-title-en" value={slideTitleEn} onChange={(e) => setSlideTitleEn(e.target.value)} required />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <Label htmlFor="slide-body-ru">{t.admin.stories.bodyRuLabel}</Label>
              <textarea
                id="slide-body-ru"
                rows={3}
                value={slideBodyRu}
                onChange={(e) => setSlideBodyRu(e.target.value)}
                className="w-full rounded-xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] px-3 py-2 text-sm text-[var(--strata-text-primary)]"
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="slide-body-en">{t.admin.stories.bodyEnLabel}</Label>
              <textarea
                id="slide-body-en"
                rows={3}
                value={slideBodyEn}
                onChange={(e) => setSlideBodyEn(e.target.value)}
                className="w-full rounded-xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] px-3 py-2 text-sm text-[var(--strata-text-primary)]"
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="slide-media-url">{t.admin.stories.mediaUrlLabel}</Label>
            <div className="flex gap-2">
              <Input
                id="slide-media-url"
                type="url"
                value={slideMediaUrl}
                onChange={(e) => setSlideMediaUrl(e.target.value)}
                placeholder="https://..."
                className="min-w-0 flex-1"
              />
              <input
                ref={slideMediaInputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp,image/avif"
                className="hidden"
                onChange={(e) => void handleSlideMediaUpload(e)}
              />
              <Button
                type="button"
                variant="secondary"
                disabled={uploadingSlideMedia}
                onClick={() => slideMediaInputRef.current?.click()}
              >
                <ImagePlus className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                {uploadingSlideMedia ? t.common.saving : t.admin.stories.uploadButton}
              </Button>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <Label>{t.admin.stories.accentLabel}</Label>
              <Select value={slideAccent} onValueChange={(v) => setSlideAccent(v as StoryAccentToken)}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {ACCENT_TOKENS.map((tok) => (
                    <SelectItem key={tok} value={tok}>
                      {tok}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label htmlFor="slide-cta-href">{t.admin.stories.ctaHrefLabel}</Label>
              <Input
                id="slide-cta-href"
                value={slideCtaHref}
                onChange={(e) => setSlideCtaHref(e.target.value)}
                placeholder="/wrapped"
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="slide-cta-ru">{t.admin.stories.ctaLabelRu}</Label>
              <Input id="slide-cta-ru" value={slideCtaLabelRu} onChange={(e) => setSlideCtaLabelRu(e.target.value)} />
            </div>
            <div className="space-y-1">
              <Label htmlFor="slide-cta-en">{t.admin.stories.ctaLabelEn}</Label>
              <Input id="slide-cta-en" value={slideCtaLabelEn} onChange={(e) => setSlideCtaLabelEn(e.target.value)} />
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setSlideStoryId(null)}>
              {t.common.cancel}
            </Button>
            <Button type="submit" disabled={savingSlide}>
              {savingSlide ? t.common.saving : t.common.save}
            </Button>
          </div>
        </form>
      </ModalDialog>

      {/* Delete Story Confirm */}
      <ModalDialog
        open={Boolean(storyToDelete)}
        onOpenChange={(open) => {
          if (!open) setStoryToDelete(null);
        }}
        title={t.admin.stories.deleteStoryTitle}
        description={
          storyToDelete
            ? t.admin.stories.deleteStoryBody.replace(
                "{title}",
                locale === "en" ? storyToDelete.title_en : storyToDelete.title_ru
              )
            : undefined
        }
      >
        <div className="flex justify-end gap-2 pt-2">
          <Button type="button" variant="secondary" onClick={() => setStoryToDelete(null)}>
            {t.common.cancel}
          </Button>
          <Button
            type="button"
            variant="destructive"
            disabled={!storyToDelete || busyId === storyToDelete.id}
            onClick={() => {
              if (storyToDelete) void handleDeleteStory(storyToDelete);
            }}
          >
            {t.common.delete}
          </Button>
        </div>
      </ModalDialog>

      {/* Preview Modal */}
      <StoryPlayerModal
        open={Boolean(previewStory)}
        stories={previewStory ? [previewStory] : []}
        initialStoryIndex={0}
        previewMode
        onClose={() => setPreviewStory(null)}
      />
    </Card>
  );
}
