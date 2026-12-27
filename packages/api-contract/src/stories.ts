import { IsoDateTimeSchema, z } from "./common";
import { StorySchema, StorySlideSchema } from "./entities";

export const StoryAccentTokenSchema = z
  .enum([
    "emerald",
    "ocean",
    "amethyst",
    "sunset",
    "graphite",
    "income",
    "expense",
    "goal",
  ])
  .openapi("StoryAccentToken");
export type StoryAccentToken = z.infer<typeof StoryAccentTokenSchema>;

export const SafeMediaUrlSchema = z
  .string()
  .trim()
  .max(2048)
  .refine(
    (value) => {
      try {
        const parsed = new URL(value);
        return parsed.protocol === "https:";
      } catch {
        return false;
      }
    },
    { message: "Media URL must be a valid https:// URL" }
  )
  .openapi({ example: "https://example.supabase.co/storage/v1/object/public/stories-media/cover.webp" });

export const SafeCtaHrefSchema = z
  .string()
  .trim()
  .max(512)
  .refine(
    (value) => {
      if (value.startsWith("/")) {
        return !value.startsWith("//");
      }
      try {
        const parsed = new URL(value);
        return parsed.protocol === "https:";
      } catch {
        return false;
      }
    },
    { message: "CTA link must be a relative path (/...) or https:// URL" }
  )
  .openapi({ example: "/wrapped" });

export const StorySlideInputSchema = z
  .object({
    slide_order: z.int().nonnegative().optional(),
    title_ru: z.string().trim().min(1).max(160),
    title_en: z.string().trim().min(1).max(160),
    body_ru: z.string().trim().max(1000).default(""),
    body_en: z.string().trim().max(1000).default(""),
    media_url: SafeMediaUrlSchema.nullable().optional(),
    cta_label_ru: z.string().trim().max(80).nullable().optional(),
    cta_label_en: z.string().trim().max(80).nullable().optional(),
    cta_href: SafeCtaHrefSchema.nullable().optional(),
    accent_token: StoryAccentTokenSchema.nullable().optional(),
  })
  .openapi("StorySlideInput");
export type StorySlideInput = z.infer<typeof StorySlideInputSchema>;

export const StoryFeedItemSchema = StorySchema.extend({
  slides: z.array(StorySlideSchema),
  is_viewed: z.boolean(),
  viewed_at: IsoDateTimeSchema.nullable(),
  is_admin_preview: z.boolean().default(false),
}).openapi("StoryFeedItem");
export type StoryFeedItem = z.infer<typeof StoryFeedItemSchema>;

export const StoriesFeedResponseSchema = z
  .object({
    enabled: z.boolean(),
    stories: z.array(StoryFeedItemSchema),
  })
  .openapi("StoriesFeedResponse");
export type StoriesFeedResponse = z.infer<typeof StoriesFeedResponseSchema>;

export const StoryViewResponseSchema = z
  .object({
    story_id: z.uuid(),
    viewed_at: IsoDateTimeSchema,
  })
  .openapi("StoryViewResponse");
export type StoryViewResponse = z.infer<typeof StoryViewResponseSchema>;

export const AdminStoriesListResponseSchema = z
  .object({
    stories: z.array(StorySchema.extend({ slides: z.array(StorySlideSchema) })),
  })
  .openapi("AdminStoriesListResponse");
export type AdminStoriesListResponse = z.infer<typeof AdminStoriesListResponseSchema>;

export const StoryResponseSchema = z
  .object({
    story: StorySchema.extend({ slides: z.array(StorySlideSchema) }),
  })
  .openapi("StoryResponse");
export type StoryResponse = z.infer<typeof StoryResponseSchema>;

export const StorySlugSchema = z
  .string()
  .trim()
  .min(2)
  .max(80)
  .regex(/^[a-z0-9]+(?:-[a-z0-9]+)*$/, "Slug may only contain lowercase letters, digits, and single hyphens")
  .openapi({ example: "wrapped-2026-promo" });

export const CreateStoryRequestSchema = z
  .object({
    slug: StorySlugSchema,
    title_ru: z.string().trim().min(1).max(120),
    title_en: z.string().trim().min(1).max(120),
    cover_image_url: SafeMediaUrlSchema.nullable().optional(),
    badge_ru: z.string().trim().max(40).nullable().optional(),
    badge_en: z.string().trim().max(40).nullable().optional(),
    is_published: z.boolean().default(false),
    admin_preview: z.boolean().default(false),
    starts_at: IsoDateTimeSchema.nullable().optional(),
    ends_at: IsoDateTimeSchema.nullable().optional(),
    sort_order: z.int().default(0),
    slides: z.array(StorySlideInputSchema).max(20).optional(),
  })
  .refine(
    (v) => {
      if (!v.starts_at || !v.ends_at) return true;
      return Date.parse(v.starts_at) <= Date.parse(v.ends_at);
    },
    { message: "starts_at must be earlier than or equal to ends_at", path: ["ends_at"] }
  )
  .openapi("CreateStoryRequest");
export type CreateStoryRequest = z.infer<typeof CreateStoryRequestSchema>;

export const UpdateStoryRequestSchema = z
  .object({
    slug: StorySlugSchema.optional(),
    title_ru: z.string().trim().min(1).max(120).optional(),
    title_en: z.string().trim().min(1).max(120).optional(),
    cover_image_url: SafeMediaUrlSchema.nullable().optional(),
    badge_ru: z.string().trim().max(40).nullable().optional(),
    badge_en: z.string().trim().max(40).nullable().optional(),
    is_published: z.boolean().optional(),
    admin_preview: z.boolean().optional(),
    starts_at: IsoDateTimeSchema.nullable().optional(),
    ends_at: IsoDateTimeSchema.nullable().optional(),
    sort_order: z.int().optional(),
  })
  .refine((v) => Object.keys(v).length > 0, {
    message: "At least one field must be provided",
  })
  .refine(
    (v) => {
      if (!v.starts_at || !v.ends_at) return true;
      return Date.parse(v.starts_at) <= Date.parse(v.ends_at);
    },
    { message: "starts_at must be earlier than or equal to ends_at", path: ["ends_at"] }
  )
  .openapi("UpdateStoryRequest");
export type UpdateStoryRequest = z.infer<typeof UpdateStoryRequestSchema>;

export const DeletedStoryResponseSchema = z
  .object({
    id: z.uuid(),
    deleted_at: IsoDateTimeSchema,
  })
  .openapi("DeletedStoryResponse");
export type DeletedStoryResponse = z.infer<typeof DeletedStoryResponseSchema>;

export const StorySlideIdParamSchema = z.object({
  id: z.uuid().openapi({
    param: { name: "id", in: "path" },
  }),
  slideId: z.uuid().openapi({
    param: { name: "slideId", in: "path" },
  }),
});

export const CreateStorySlideRequestSchema = StorySlideInputSchema.openapi(
  "CreateStorySlideRequest"
);
export type CreateStorySlideRequest = z.infer<typeof CreateStorySlideRequestSchema>;

export const UpdateStorySlideRequestSchema = z
  .object({
    slide_order: z.int().nonnegative().optional(),
    title_ru: z.string().trim().min(1).max(160).optional(),
    title_en: z.string().trim().min(1).max(160).optional(),
    body_ru: z.string().trim().max(1000).optional(),
    body_en: z.string().trim().max(1000).optional(),
    media_url: SafeMediaUrlSchema.nullable().optional(),
    cta_label_ru: z.string().trim().max(80).nullable().optional(),
    cta_label_en: z.string().trim().max(80).nullable().optional(),
    cta_href: SafeCtaHrefSchema.nullable().optional(),
    accent_token: StoryAccentTokenSchema.nullable().optional(),
  })
  .refine((v) => Object.keys(v).length > 0, {
    message: "At least one field must be provided",
  })
  .openapi("UpdateStorySlideRequest");
export type UpdateStorySlideRequest = z.infer<typeof UpdateStorySlideRequestSchema>;

export const ReorderStorySlidesRequestSchema = z
  .object({
    ordered_ids: z.array(z.uuid()).min(1).max(50),
  })
  .openapi("ReorderStorySlidesRequest");
export type ReorderStorySlidesRequest = z.infer<typeof ReorderStorySlidesRequestSchema>;

export const StorySlideResponseSchema = z
  .object({
    slide: StorySlideSchema,
  })
  .openapi("StorySlideResponse");
export type StorySlideResponse = z.infer<typeof StorySlideResponseSchema>;

export const StorySlidesListResponseSchema = z
  .object({
    slides: z.array(StorySlideSchema),
  })
  .openapi("StorySlidesListResponse");
export type StorySlidesListResponse = z.infer<typeof StorySlidesListResponseSchema>;

export const DeletedStorySlideResponseSchema = z
  .object({
    id: z.uuid(),
    deleted: z.literal(true),
  })
  .openapi("DeletedStorySlideResponse");
export type DeletedStorySlideResponse = z.infer<typeof DeletedStorySlideResponseSchema>;

export const AdminStoryMediaUploadResponseSchema = z
  .object({
    url: SafeMediaUrlSchema,
    path: z.string().min(1),
    content_type: z.string().min(1),
    size_bytes: z.int().positive(),
  })
  .openapi("AdminStoryMediaUploadResponse");
export type AdminStoryMediaUploadResponse = z.infer<typeof AdminStoryMediaUploadResponseSchema>;
