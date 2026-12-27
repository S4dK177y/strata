import { notFound, redirect } from "next/navigation";
import {
  AdminTelemetrySchema,
  type AdminTelemetry,
  type FeatureFlag,
  type InviteCode,
  type StorySlide,
} from "@strata/api-contract";
import { AdminClient } from "@/components/admin/admin-client";
import type { AdminStoryItem } from "@/components/admin/admin-stories-section";
import { getServerSessionGate } from "@/lib/auth/session-gate";

export const dynamic = "force-dynamic";

export default async function AdminPage() {
  const gate = await getServerSessionGate();

  if (gate.status !== "ready") {
    redirect("/login");
  }

  // Hide existence of admin UI route from authenticated non-admins
  if (gate.profile.role !== "admin") {
    notFound();
  }

  const [telemetryRes, invitesRes, flagsRes, storiesRes, slidesRes] = await Promise.all([
    gate.supabase.rpc("get_admin_telemetry"),
    gate.supabase
      .from("invite_codes")
      .select("*")
      .order("created_at", { ascending: false }),
    gate.supabase
      .from("feature_flags")
      .select("*")
      .order("key", { ascending: true }),
    gate.supabase
      .from("stories")
      .select("*")
      .is("deleted_at", null)
      .order("sort_order", { ascending: true })
      .order("created_at", { ascending: false }),
    gate.supabase
      .from("story_slides")
      .select("*")
      .order("slide_order", { ascending: true })
      .order("created_at", { ascending: true }),
  ]);

  const parsedTelemetry = AdminTelemetrySchema.safeParse(telemetryRes.data);
  const initialTelemetry: AdminTelemetry | null = parsedTelemetry.success
    ? parsedTelemetry.data
    : null;
  const initialNowMs = initialTelemetry ? Date.parse(initialTelemetry.generated_at) : 0;
  const initialInvites = (invitesRes.data ?? []) as InviteCode[];
  const initialFlags: FeatureFlag[] = (flagsRes.data ?? []).map((row) => ({
    key: row.key,
    enabled: row.enabled,
    starts_at: row.starts_at,
    ends_at: row.ends_at,
    admin_preview: row.admin_preview,
    config:
      row.config && typeof row.config === "object" && !Array.isArray(row.config)
        ? (row.config as Record<string, unknown>)
        : {},
    updated_at: row.updated_at,
  }));

  const slidesByStory = new Map<string, StorySlide[]>();
  for (const slide of slidesRes.data ?? []) {
    const arr = slidesByStory.get(slide.story_id) ?? [];
    arr.push(slide as StorySlide);
    slidesByStory.set(slide.story_id, arr);
  }
  const initialStories: AdminStoryItem[] = (storiesRes.data ?? []).map((story) => ({
    ...story,
    slides: slidesByStory.get(story.id) ?? [],
  }));

  return (
    <div className="strata-page-enter">
      <AdminClient
        initialTelemetry={initialTelemetry}
        initialInvites={initialInvites}
        initialFlags={initialFlags}
        initialStories={initialStories}
        initialNowMs={initialNowMs}
      />
    </div>
  );
}
