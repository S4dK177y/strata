import { createRoute } from "@hono/zod-openapi";
import {
  EntityIdParamSchema,
  ErrorResponseSchema,
  StoriesFeedResponseSchema,
  StoryViewResponseSchema,
  type StoryFeedItem,
  type StorySlide,
} from "@strata/api-contract";
import { evaluateFeatureFlag, isWithinScheduleWindow } from "@/lib/feature-flags";
import { createRequireAuth, requireInviteGate } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

const listStoriesRoute = createRoute({
  method: "get",
  path: "/stories",
  tags: ["Stories"],
  summary: "List visible stories feed with slides and caller view status",
  security: AUTH_SECURITY,
  responses: {
    200: {
      description: "Stories feed (empty with enabled=false when feature flag is off)",
      content: { "application/json": { schema: StoriesFeedResponseSchema } },
    },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Invite or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to load stories", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const markStoryViewedRoute = createRoute({
  method: "post",
  path: "/stories/{id}/view",
  tags: ["Stories"],
  summary: "Mark a visible story as viewed by the current user",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
  },
  responses: {
    200: {
      description: "Story view recorded",
      content: { "application/json": { schema: StoryViewResponseSchema } },
    },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Invite or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Story not found or not visible", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to record story view", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

export function createStoriesRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/stories", requireAuth, requireInviteGate);
  router.use("/stories/*", requireAuth, requireInviteGate);

  router.openapi(listStoriesRoute, async (c) => {
    const auth = c.get("auth")!;
    const gate = c.get("profileGate")!;
    const isAdmin = gate.role === "admin";
    const nowMs = Date.now();

    const { data: flag, error: flagErr } = await auth.supabase
      .from("feature_flags")
      .select("key, enabled, starts_at, ends_at, admin_preview")
      .eq("key", "stories_feed")
      .maybeSingle();

    if (flagErr) {
      return c.json({ error: "FEATURE_FLAG_LOAD_FAILED", message: flagErr.message }, 500);
    }

    const flagEval = evaluateFeatureFlag(flag, isAdmin, nowMs);
    if (!flagEval.active) {
      return c.json({ enabled: false, stories: [] }, 200);
    }

    const [storiesRes, slidesRes, viewsRes] = await Promise.all([
      auth.supabase
        .from("stories")
        .select("*")
        .is("deleted_at", null)
        .order("sort_order", { ascending: true })
        .order("created_at", { ascending: false }),
      auth.supabase
        .from("story_slides")
        .select("*")
        .order("slide_order", { ascending: true })
        .order("created_at", { ascending: true }),
      auth.supabase
        .from("story_views")
        .select("story_id, viewed_at")
        .eq("user_id", auth.userId),
    ]);

    if (storiesRes.error || slidesRes.error || viewsRes.error) {
      const msg =
        storiesRes.error?.message ??
        slidesRes.error?.message ??
        viewsRes.error?.message ??
        "Failed to load stories";
      return c.json({ error: "STORIES_LOAD_FAILED", message: msg }, 500);
    }

    const slidesByStory = new Map<string, StorySlide[]>();
    for (const slide of slidesRes.data ?? []) {
      const arr = slidesByStory.get(slide.story_id) ?? [];
      arr.push(slide as StorySlide);
      slidesByStory.set(slide.story_id, arr);
    }

    const viewedMap = new Map<string, string>();
    for (const view of viewsRes.data ?? []) {
      viewedMap.set(view.story_id, view.viewed_at);
    }

    const items: StoryFeedItem[] = [];
    for (const story of storiesRes.data ?? []) {
      const slides = slidesByStory.get(story.id) ?? [];
      if (slides.length === 0) continue;

      const publishedAndLive =
        story.is_published && isWithinScheduleWindow(story.starts_at, story.ends_at, nowMs);
      const previewVisible = !publishedAndLive && isAdmin && story.admin_preview;

      if (!publishedAndLive && !previewVisible) continue;

      const viewedAt = viewedMap.get(story.id) ?? null;
      items.push({
        id: story.id,
        slug: story.slug,
        title_ru: story.title_ru,
        title_en: story.title_en,
        cover_image_url: story.cover_image_url,
        badge_ru: story.badge_ru,
        badge_en: story.badge_en,
        is_published: story.is_published,
        admin_preview: story.admin_preview,
        starts_at: story.starts_at,
        ends_at: story.ends_at,
        sort_order: story.sort_order,
        created_by: story.created_by,
        created_at: story.created_at,
        updated_at: story.updated_at,
        deleted_at: story.deleted_at,
        slides,
        is_viewed: viewedAt !== null,
        viewed_at: viewedAt,
        is_admin_preview: previewVisible || flagEval.isAdminPreview,
      });
    }

    // Unviewed first, preserving sort_order within each group
    items.sort((a, b) => {
      if (a.is_viewed !== b.is_viewed) return a.is_viewed ? 1 : -1;
      if (a.sort_order !== b.sort_order) return a.sort_order - b.sort_order;
      return Date.parse(b.created_at) - Date.parse(a.created_at);
    });

    return c.json({ enabled: true, stories: items }, 200);
  });

  router.openapi(markStoryViewedRoute, async (c) => {
    const auth = c.get("auth")!;
    const gate = c.get("profileGate")!;
    const isAdmin = gate.role === "admin";
    const { id } = c.req.valid("param");
    const nowMs = Date.now();

    const { data: flag, error: flagErr } = await auth.supabase
      .from("feature_flags")
      .select("key, enabled, starts_at, ends_at, admin_preview")
      .eq("key", "stories_feed")
      .maybeSingle();

    if (flagErr) {
      return c.json({ error: "FEATURE_FLAG_LOAD_FAILED", message: flagErr.message }, 500);
    }

    if (!evaluateFeatureFlag(flag, isAdmin, nowMs).active) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    const { data: story, error: storyErr } = await auth.supabase
      .from("stories")
      .select("id, is_published, admin_preview, starts_at, ends_at, deleted_at")
      .eq("id", id)
      .is("deleted_at", null)
      .maybeSingle();

    if (storyErr) {
      return c.json({ error: "STORY_LOOKUP_FAILED", message: storyErr.message }, 500);
    }

    if (!story) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    const publishedAndLive =
      story.is_published && isWithinScheduleWindow(story.starts_at, story.ends_at, nowMs);
    const previewVisible = !publishedAndLive && isAdmin && story.admin_preview;
    if (!publishedAndLive && !previewVisible) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    const viewedAt = new Date().toISOString();
    const { data: upserted, error: upsertErr } = await auth.supabase
      .from("story_views")
      .upsert(
        {
          story_id: id,
          user_id: auth.userId,
          viewed_at: viewedAt,
        },
        { onConflict: "story_id,user_id" }
      )
      .select("story_id, viewed_at")
      .single();

    if (upsertErr) {
      return c.json({ error: "STORY_VIEW_SAVE_FAILED", message: upsertErr.message }, 500);
    }

    return c.json({ story_id: upserted.story_id, viewed_at: upserted.viewed_at }, 200);
  });

  return router;
}
