import { describe, expect, it } from "vitest";
import {
  CreateStoryRequestSchema,
  ReorderStorySlidesRequestSchema,
  SafeCtaHrefSchema,
  SafeMediaUrlSchema,
  UpdateStoryRequestSchema,
  WrappedQuerySchema,
} from "../src";

describe("PR 9 API contracts (Stories & Wrapped)", () => {
  it("validates SafeMediaUrlSchema strictly allowing https:// URLs", () => {
    expect(
      SafeMediaUrlSchema.safeParse("https://tsqnmgtbmofemqzdjrih.supabase.co/storage/v1/object/public/stories-media/a.webp").success
    ).toBe(true);
    expect(SafeMediaUrlSchema.safeParse("javascript:alert(1)").success).toBe(false);
    expect(SafeMediaUrlSchema.safeParse("data:image/png;base64,abc").success).toBe(false);
    expect(SafeMediaUrlSchema.safeParse("http://insecure.example/a.png").success).toBe(false);
    expect(SafeMediaUrlSchema.safeParse("/relative/path.png").success).toBe(false);
  });

  it("validates SafeCtaHrefSchema allowing internal / paths or https:// URLs", () => {
    expect(SafeCtaHrefSchema.safeParse("/wrapped").success).toBe(true);
    expect(SafeCtaHrefSchema.safeParse("/plans?tab=goals").success).toBe(true);
    expect(SafeCtaHrefSchema.safeParse("https://example.com/guide").success).toBe(true);
    expect(SafeCtaHrefSchema.safeParse("//evil.example").success).toBe(false);
    expect(SafeCtaHrefSchema.safeParse("javascript:void(0)").success).toBe(false);
    expect(SafeCtaHrefSchema.safeParse("vbscript:msgbox(1)").success).toBe(false);
  });

  it("rejects inverted story schedule windows and invalid slugs", () => {
    expect(
      CreateStoryRequestSchema.safeParse({
        slug: "valid-story-2026",
        title_ru: "Заголовок",
        title_en: "Title",
        starts_at: "2026-12-31T00:00:00.000Z",
        ends_at: "2026-12-01T00:00:00.000Z",
      }).success
    ).toBe(false);

    expect(
      CreateStoryRequestSchema.safeParse({
        slug: "Bad Slug!",
        title_ru: "Заголовок",
        title_en: "Title",
      }).success
    ).toBe(false);

    expect(
      UpdateStoryRequestSchema.safeParse({}).success
    ).toBe(false);
  });

  it("validates ReorderStorySlidesRequestSchema and WrappedQuerySchema", () => {
    expect(ReorderStorySlidesRequestSchema.safeParse({ ordered_ids: [] }).success).toBe(false);
    expect(
      ReorderStorySlidesRequestSchema.safeParse({
        ordered_ids: ["11111111-1111-4111-8111-111111111111"],
      }).success
    ).toBe(true);

    expect(WrappedQuerySchema.parse({ year: "2026" }).year).toBe(2026);
    expect(WrappedQuerySchema.safeParse({ year: "1999" }).success).toBe(false);
    expect(WrappedQuerySchema.safeParse({ year: "2101" }).success).toBe(false);
  });
});
