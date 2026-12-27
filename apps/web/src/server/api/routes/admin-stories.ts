import { randomUUID } from "node:crypto";
import { createRoute } from "@hono/zod-openapi";
import {
  AdminStoriesListResponseSchema,
  AdminStoryMediaUploadResponseSchema,
  CreateStoryRequestSchema,
  CreateStorySlideRequestSchema,
  DeletedStoryResponseSchema,
  DeletedStorySlideResponseSchema,
  EntityIdParamSchema,
  ErrorResponseSchema,
  ReorderStorySlidesRequestSchema,
  StoryResponseSchema,
  StorySlideIdParamSchema,
  StorySlideResponseSchema,
  StorySlidesListResponseSchema,
  UpdateStoryRequestSchema,
  UpdateStorySlideRequestSchema,
  type StorySlide,
} from "@strata/api-contract";
import { createRequireAuth, requireAdmin, requireMfaVerified } from "../middleware/auth";
import { AUTH_SECURITY, createSubRouter } from "../router";
import type { ApiDependencies } from "../types";

const MAX_MEDIA_BYTES = 5 * 1024 * 1024;
const ALLOWED_MIME_EXT: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/avif": "avif",
};

function matchesImageMagicBytes(bytes: Uint8Array, mime: string): boolean {
  if (bytes.length < 12) return false;
  if (mime === "image/jpeg") {
    return bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
  }
  if (mime === "image/png") {
    return (
      bytes[0] === 0x89 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x4e &&
      bytes[3] === 0x47 &&
      bytes[4] === 0x0d &&
      bytes[5] === 0x0a &&
      bytes[6] === 0x1a &&
      bytes[7] === 0x0a
    );
  }
  if (mime === "image/webp") {
    return (
      bytes[0] === 0x52 &&
      bytes[1] === 0x49 &&
      bytes[2] === 0x46 &&
      bytes[3] === 0x46 &&
      bytes[8] === 0x57 &&
      bytes[9] === 0x45 &&
      bytes[10] === 0x42 &&
      bytes[11] === 0x50
    );
  }
  if (mime === "image/avif") {
    // ISO BMFF: bytes 4..7 == "ftyp", bytes 8..11 == "avif" or "avis" or "mif1"
    const box = String.fromCharCode(bytes[4]!, bytes[5]!, bytes[6]!, bytes[7]!);
    const brand = String.fromCharCode(bytes[8]!, bytes[9]!, bytes[10]!, bytes[11]!);
    return box === "ftyp" && (brand === "avif" || brand === "avis" || brand === "mif1");
  }
  return false;
}

const listAdminStoriesRoute = createRoute({
  method: "get",
  path: "/admin/stories",
  tags: ["Admin"],
  summary: "List all non-deleted stories and their slides (admin only, zero story_views access)",
  security: AUTH_SECURITY,
  responses: {
    200: { description: "Stories list", content: { "application/json": { schema: AdminStoriesListResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to load stories", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const createStoryRoute = createRoute({
  method: "post",
  path: "/admin/stories",
  tags: ["Admin"],
  summary: "Create a story with optional initial slides",
  security: AUTH_SECURITY,
  request: {
    body: { required: true, content: { "application/json": { schema: CreateStoryRequestSchema } } },
  },
  responses: {
    201: { description: "Story created", content: { "application/json": { schema: StoryResponseSchema } } },
    400: { description: "Validation error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    409: { description: "Duplicate slug", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to create story", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const updateStoryRoute = createRoute({
  method: "patch",
  path: "/admin/stories/{id}",
  tags: ["Admin"],
  summary: "Update story metadata, schedule, or publish/preview flags",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: { required: true, content: { "application/json": { schema: UpdateStoryRequestSchema } } },
  },
  responses: {
    200: { description: "Story updated", content: { "application/json": { schema: StoryResponseSchema } } },
    400: { description: "Validation or schedule error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Story not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    409: { description: "Duplicate slug", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to update story", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const deleteStoryRoute = createRoute({
  method: "delete",
  path: "/admin/stories/{id}",
  tags: ["Admin"],
  summary: "Soft-delete a story",
  security: AUTH_SECURITY,
  request: { params: EntityIdParamSchema },
  responses: {
    200: { description: "Story deleted", content: { "application/json": { schema: DeletedStoryResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Story not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to delete story", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const createSlideRoute = createRoute({
  method: "post",
  path: "/admin/stories/{id}/slides",
  tags: ["Admin"],
  summary: "Add a slide to a story",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: { required: true, content: { "application/json": { schema: CreateStorySlideRequestSchema } } },
  },
  responses: {
    201: { description: "Slide created", content: { "application/json": { schema: StorySlideResponseSchema } } },
    400: { description: "Validation error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Story not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to create slide", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const updateSlideRoute = createRoute({
  method: "patch",
  path: "/admin/stories/{id}/slides/{slideId}",
  tags: ["Admin"],
  summary: "Update a story slide",
  security: AUTH_SECURITY,
  request: {
    params: StorySlideIdParamSchema,
    body: { required: true, content: { "application/json": { schema: UpdateStorySlideRequestSchema } } },
  },
  responses: {
    200: { description: "Slide updated", content: { "application/json": { schema: StorySlideResponseSchema } } },
    400: { description: "Validation error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Slide not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to update slide", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const deleteSlideRoute = createRoute({
  method: "delete",
  path: "/admin/stories/{id}/slides/{slideId}",
  tags: ["Admin"],
  summary: "Delete a story slide",
  security: AUTH_SECURITY,
  request: { params: StorySlideIdParamSchema },
  responses: {
    200: { description: "Slide deleted", content: { "application/json": { schema: DeletedStorySlideResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Slide not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to delete slide", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const reorderSlidesRoute = createRoute({
  method: "post",
  path: "/admin/stories/{id}/slides/reorder",
  tags: ["Admin"],
  summary: "Reorder slides inside a story",
  security: AUTH_SECURITY,
  request: {
    params: EntityIdParamSchema,
    body: { required: true, content: { "application/json": { schema: ReorderStorySlidesRequestSchema } } },
  },
  responses: {
    200: { description: "Reordered slides", content: { "application/json": { schema: StorySlidesListResponseSchema } } },
    400: { description: "Validation error", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    404: { description: "Story not found", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Failed to reorder slides", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

const uploadMediaRoute = createRoute({
  method: "post",
  path: "/admin/stories/media",
  tags: ["Admin"],
  summary: "Upload a cover or slide image to the public stories-media bucket",
  security: AUTH_SECURITY,
  responses: {
    201: { description: "Uploaded media metadata", content: { "application/json": { schema: AdminStoryMediaUploadResponseSchema } } },
    400: { description: "Invalid media file", content: { "application/json": { schema: ErrorResponseSchema } } },
    401: { description: "Authentication required", content: { "application/json": { schema: ErrorResponseSchema } } },
    403: { description: "Admin or MFA required", content: { "application/json": { schema: ErrorResponseSchema } } },
    500: { description: "Upload failed", content: { "application/json": { schema: ErrorResponseSchema } } },
  },
});

export function createAdminStoriesRouter(deps: ApiDependencies) {
  const router = createSubRouter();
  const requireAuth = createRequireAuth(deps);

  router.use("/admin/stories", requireAuth, requireMfaVerified, requireAdmin);
  router.use("/admin/stories/*", requireAuth, requireMfaVerified, requireAdmin);

  // Register static media upload path before dynamic /:id routes
  router.openapi(uploadMediaRoute, async (c) => {
    const auth = c.get("auth")!;
    let formData: FormData;
    try {
      formData = await c.req.raw.formData();
    } catch {
      return c.json(
        { error: "INVALID_MEDIA_FILE", message: "Expected multipart/form-data upload" },
        400
      );
    }

    const entry = formData.get("file");
    if (!(entry instanceof File)) {
      return c.json(
        { error: "INVALID_MEDIA_FILE", message: "Missing file field" },
        400
      );
    }

    const contentType = entry.type.trim().toLowerCase();
    const ext = ALLOWED_MIME_EXT[contentType];
    if (!ext) {
      return c.json(
        {
          error: "INVALID_MEDIA_FILE",
          message: "Allowed image types: JPEG, PNG, WebP, AVIF",
        },
        400
      );
    }

    if (entry.size <= 0 || entry.size > MAX_MEDIA_BYTES) {
      return c.json(
        {
          error: "INVALID_MEDIA_FILE",
          message: "File must be between 1 byte and 5 MB",
        },
        400
      );
    }

    const buffer = new Uint8Array(await entry.arrayBuffer());
    if (!matchesImageMagicBytes(buffer, contentType)) {
      return c.json(
        {
          error: "INVALID_MEDIA_FILE",
          message: "File signature does not match declared image MIME type",
        },
        400
      );
    }

    const now = new Date();
    const folder = `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, "0")}`;
    const path = `${folder}/${randomUUID()}.${ext}`;

    const { error: uploadErr } = await auth.supabase.storage
      .from("stories-media")
      .upload(path, buffer, {
        contentType,
        upsert: false,
        cacheControl: "31536000",
      });

    if (uploadErr) {
      return c.json({ error: "MEDIA_UPLOAD_FAILED", message: uploadErr.message }, 500);
    }

    const { data: publicUrlData } = auth.supabase.storage
      .from("stories-media")
      .getPublicUrl(path);

    return c.json(
      {
        url: publicUrlData.publicUrl,
        path,
        content_type: contentType,
        size_bytes: entry.size,
      },
      201
    );
  });

  router.openapi(listAdminStoriesRoute, async (c) => {
    const auth = c.get("auth")!;
    const [storiesRes, slidesRes] = await Promise.all([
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
    ]);

    if (storiesRes.error || slidesRes.error) {
      return c.json(
        {
          error: "STORIES_LOAD_FAILED",
          message: storiesRes.error?.message ?? slidesRes.error?.message ?? "Failed to load stories",
        },
        500
      );
    }

    const slidesByStory = new Map<string, StorySlide[]>();
    for (const slide of slidesRes.data ?? []) {
      const list = slidesByStory.get(slide.story_id) ?? [];
      list.push(slide as StorySlide);
      slidesByStory.set(slide.story_id, list);
    }

    return c.json(
      {
        stories: (storiesRes.data ?? []).map((story) => ({
          ...story,
          slides: slidesByStory.get(story.id) ?? [],
        })),
      },
      200
    );
  });

  router.openapi(createStoryRoute, async (c) => {
    const auth = c.get("auth")!;
    const body = c.req.valid("json");

    const { data: story, error } = await auth.supabase
      .from("stories")
      .insert({
        slug: body.slug,
        title_ru: body.title_ru,
        title_en: body.title_en,
        cover_image_url: body.cover_image_url ?? null,
        badge_ru: body.badge_ru ?? null,
        badge_en: body.badge_en ?? null,
        is_published: body.is_published,
        admin_preview: body.admin_preview,
        starts_at: body.starts_at ?? null,
        ends_at: body.ends_at ?? null,
        sort_order: body.sort_order,
        created_by: auth.userId,
      })
      .select("*")
      .single();

    if (error) {
      if (error.code === "23505") {
        return c.json({ error: "STORY_SLUG_EXISTS", message: "A story with this slug already exists" }, 409);
      }
      return c.json({ error: "STORY_CREATE_FAILED", message: error.message }, 500);
    }

    let insertedSlides: StorySlide[] = [];
    if (body.slides && body.slides.length > 0) {
      const rows = body.slides.map((s, idx) => ({
        story_id: story.id,
        slide_order: s.slide_order ?? idx,
        title_ru: s.title_ru,
        title_en: s.title_en,
        body_ru: s.body_ru ?? "",
        body_en: s.body_en ?? "",
        media_url: s.media_url ?? null,
        cta_label_ru: s.cta_label_ru ?? null,
        cta_label_en: s.cta_label_en ?? null,
        cta_href: s.cta_href ?? null,
        accent_token: s.accent_token ?? null,
      }));
      const { data: slideRows, error: slideErr } = await auth.supabase
        .from("story_slides")
        .insert(rows)
        .select("*")
        .order("slide_order", { ascending: true });

      if (slideErr) {
        return c.json({ error: "SLIDE_CREATE_FAILED", message: slideErr.message }, 500);
      }
      insertedSlides = (slideRows ?? []) as StorySlide[];
    }

    return c.json({ story: { ...story, slides: insertedSlides } }, 201);
  });

  router.openapi(updateStoryRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id } = c.req.valid("param");
    const body = c.req.valid("json");

    const { data: existing, error: fetchErr } = await auth.supabase
      .from("stories")
      .select("id, starts_at, ends_at")
      .eq("id", id)
      .is("deleted_at", null)
      .maybeSingle();

    if (fetchErr) {
      return c.json({ error: "STORY_LOOKUP_FAILED", message: fetchErr.message }, 500);
    }
    if (!existing) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    const nextStarts = body.starts_at !== undefined ? body.starts_at : existing.starts_at;
    const nextEnds = body.ends_at !== undefined ? body.ends_at : existing.ends_at;
    if (nextStarts && nextEnds && Date.parse(nextStarts) > Date.parse(nextEnds)) {
      return c.json(
        { error: "INVALID_SCHEDULE", message: "starts_at must be earlier than or equal to ends_at" },
        400
      );
    }

    const { data: updated, error: updateErr } = await auth.supabase
      .from("stories")
      .update(body)
      .eq("id", id)
      .is("deleted_at", null)
      .select("*")
      .single();

    if (updateErr) {
      if (updateErr.code === "23505") {
        return c.json({ error: "STORY_SLUG_EXISTS", message: "A story with this slug already exists" }, 409);
      }
      return c.json({ error: "STORY_UPDATE_FAILED", message: updateErr.message }, 500);
    }

    const { data: slides } = await auth.supabase
      .from("story_slides")
      .select("*")
      .eq("story_id", id)
      .order("slide_order", { ascending: true })
      .order("created_at", { ascending: true });

    return c.json({ story: { ...updated, slides: (slides ?? []) as StorySlide[] } }, 200);
  });

  router.openapi(deleteStoryRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id } = c.req.valid("param");
    const deletedAt = new Date().toISOString();

    const { data: deleted, error } = await auth.supabase
      .from("stories")
      .update({
        deleted_at: deletedAt,
        is_published: false,
        admin_preview: false,
      })
      .eq("id", id)
      .is("deleted_at", null)
      .select("id, deleted_at")
      .maybeSingle();

    if (error) {
      return c.json({ error: "STORY_DELETE_FAILED", message: error.message }, 500);
    }
    if (!deleted || !deleted.deleted_at) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    return c.json({ id: deleted.id, deleted_at: deleted.deleted_at }, 200);
  });

  router.openapi(createSlideRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id } = c.req.valid("param");
    const body = c.req.valid("json");

    const { data: story } = await auth.supabase
      .from("stories")
      .select("id")
      .eq("id", id)
      .is("deleted_at", null)
      .maybeSingle();

    if (!story) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    let nextOrder = body.slide_order;
    if (nextOrder === undefined) {
      const { data: existingSlides } = await auth.supabase
        .from("story_slides")
        .select("slide_order")
        .eq("story_id", id)
        .order("slide_order", { ascending: false })
        .limit(1);
      nextOrder = existingSlides?.[0] ? existingSlides[0].slide_order + 1 : 0;
    }

    const { data: slide, error } = await auth.supabase
      .from("story_slides")
      .insert({
        story_id: id,
        slide_order: nextOrder,
        title_ru: body.title_ru,
        title_en: body.title_en,
        body_ru: body.body_ru ?? "",
        body_en: body.body_en ?? "",
        media_url: body.media_url ?? null,
        cta_label_ru: body.cta_label_ru ?? null,
        cta_label_en: body.cta_label_en ?? null,
        cta_href: body.cta_href ?? null,
        accent_token: body.accent_token ?? null,
      })
      .select("*")
      .single();

    if (error) {
      return c.json({ error: "SLIDE_CREATE_FAILED", message: error.message }, 500);
    }

    return c.json({ slide: slide as StorySlide }, 201);
  });

  router.openapi(updateSlideRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id, slideId } = c.req.valid("param");
    const body = c.req.valid("json");

    const { data: updated, error } = await auth.supabase
      .from("story_slides")
      .update(body)
      .eq("id", slideId)
      .eq("story_id", id)
      .select("*")
      .maybeSingle();

    if (error) {
      return c.json({ error: "SLIDE_UPDATE_FAILED", message: error.message }, 500);
    }
    if (!updated) {
      return c.json({ error: "SLIDE_NOT_FOUND", message: "Slide not found" }, 404);
    }

    return c.json({ slide: updated as StorySlide }, 200);
  });

  router.openapi(deleteSlideRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id, slideId } = c.req.valid("param");

    const { data: deleted, error } = await auth.supabase
      .from("story_slides")
      .delete()
      .eq("id", slideId)
      .eq("story_id", id)
      .select("id")
      .maybeSingle();

    if (error) {
      return c.json({ error: "SLIDE_DELETE_FAILED", message: error.message }, 500);
    }
    if (!deleted) {
      return c.json({ error: "SLIDE_NOT_FOUND", message: "Slide not found" }, 404);
    }

    return c.json({ id: deleted.id, deleted: true as const }, 200);
  });

  router.openapi(reorderSlidesRoute, async (c) => {
    const auth = c.get("auth")!;
    const { id } = c.req.valid("param");
    const { ordered_ids } = c.req.valid("json");

    const { data: story } = await auth.supabase
      .from("stories")
      .select("id")
      .eq("id", id)
      .is("deleted_at", null)
      .maybeSingle();

    if (!story) {
      return c.json({ error: "STORY_NOT_FOUND", message: "Story not found" }, 404);
    }

    const { data: existingSlides, error: fetchErr } = await auth.supabase
      .from("story_slides")
      .select("id, slide_order")
      .eq("story_id", id)
      .order("slide_order", { ascending: true });

    if (fetchErr) {
      return c.json({ error: "SLIDES_LOAD_FAILED", message: fetchErr.message }, 500);
    }

    const existingIds = new Set((existingSlides ?? []).map((s) => s.id));
    const orderedUnique: string[] = [];
    const seen = new Set<string>();
    for (const slideId of ordered_ids) {
      if (existingIds.has(slideId) && !seen.has(slideId)) {
        seen.add(slideId);
        orderedUnique.push(slideId);
      }
    }
    for (const slide of existingSlides ?? []) {
      if (!seen.has(slide.id)) {
        orderedUnique.push(slide.id);
      }
    }

    for (let idx = 0; idx < orderedUnique.length; idx += 1) {
      const slideId = orderedUnique[idx];
      if (!slideId) continue;
      const { error: updErr } = await auth.supabase
        .from("story_slides")
        .update({ slide_order: idx })
        .eq("id", slideId)
        .eq("story_id", id);
      if (updErr) {
        return c.json({ error: "SLIDE_REORDER_FAILED", message: updErr.message }, 500);
      }
    }

    const { data: refreshed, error: refErr } = await auth.supabase
      .from("story_slides")
      .select("*")
      .eq("story_id", id)
      .order("slide_order", { ascending: true })
      .order("created_at", { ascending: true });

    if (refErr) {
      return c.json({ error: "SLIDES_LOAD_FAILED", message: refErr.message }, 500);
    }

    return c.json({ slides: (refreshed ?? []) as StorySlide[] }, 200);
  });

  return router;
}
