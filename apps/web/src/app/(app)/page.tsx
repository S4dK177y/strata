import { redirect } from "next/navigation";
import type {
  Account,
  Category,
  Debt,
  RecurringPayment,
  RecurringPaymentMark,
  SavingsRule,
  StoryFeedItem,
  StorySlide,
  Transaction,
} from "@strata/api-contract";
import { OverviewClient } from "@/components/dashboard/overview-client";
import { getServerSessionGate } from "@/lib/auth/session-gate";
import {
  evaluateFeatureFlag,
  isWithinScheduleWindow,
  resolveWrappedDefaultYear,
} from "@/lib/feature-flags";
import { attachSplitsToTransactions } from "@/lib/transaction-splits-server";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  const gate = await getServerSessionGate();

  if (gate.status !== "ready") {
    redirect("/login");
  }

  const now = new Date();
  const currentYear = now.getFullYear();
  const currentMonth = now.getMonth() + 1;
  const asOfDate = `${currentYear}-${String(currentMonth).padStart(2, "0")}-${String(
    now.getDate()
  ).padStart(2, "0")}`;

  const nowMs = now.getTime();
  const isAdmin = gate.profile.role === "admin";

  const [
    accountsRes,
    categoriesRes,
    debtsRes,
    txRes,
    rulesRes,
    recurringRes,
    marksRes,
    flagsRes,
    storiesRes,
    slidesRes,
    viewsRes,
  ] = await Promise.all([
    gate.supabase
      .from("accounts")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("sort_order", { ascending: true })
      .order("created_at", { ascending: true }),
    gate.supabase
      .from("categories")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("kind", { ascending: true })
      .order("sort_order", { ascending: true }),
    gate.supabase
      .from("debts")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    gate.supabase
      .from("transactions")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("occurred_at", { ascending: false })
      .order("created_at", { ascending: false }),
    gate.supabase
      .from("savings_rules")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    gate.supabase
      .from("recurring_payments")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    gate.supabase
      .from("recurring_payment_marks")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    gate.supabase
      .from("feature_flags")
      .select("key, enabled, starts_at, ends_at, admin_preview, config"),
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
    gate.supabase
      .from("story_views")
      .select("story_id, viewed_at")
      .eq("user_id", gate.profile.id),
  ]);

  const accounts = (accountsRes.data ?? []) as Account[];
  const categories = (categoriesRes.data ?? []) as Category[];
  const debts = (debtsRes.data ?? []) as Debt[];
  const rawTransactions = (txRes.data ?? []) as Transaction[];
  const transactions = await attachSplitsToTransactions(
    gate.supabase,
    gate.profile.id,
    rawTransactions
  );
  const savingsRules = ((rulesRes.data ?? []) as SavingsRule[]).map((r) => ({
    ...r,
    base_rate: Number(r.base_rate),
    promo_rate: Number(r.promo_rate),
  }));
  const recurringPayments = (recurringRes.data ?? []) as RecurringPayment[];
  const recurringMarks = (marksRes.data ?? []) as RecurringPaymentMark[];

  const flagsMap = new Map(
    (flagsRes.data ?? []).map((f) => [
      f.key,
      {
        ...f,
        config:
          f.config && typeof f.config === "object" && !Array.isArray(f.config)
            ? (f.config as Record<string, unknown>)
            : {},
      },
    ])
  );
  const storiesFlagEval = evaluateFeatureFlag(flagsMap.get("stories_feed"), isAdmin, nowMs);
  const wrappedFlag = flagsMap.get("wrapped_2026");
  const wrappedFlagEval = evaluateFeatureFlag(wrappedFlag, isAdmin, nowMs);
  const wrappedEntry = {
    active: wrappedFlagEval.active,
    year: resolveWrappedDefaultYear(wrappedFlag, currentYear),
    isAdminPreview: wrappedFlagEval.isAdminPreview,
  };

  let initialStories: StoryFeedItem[] = [];
  if (storiesFlagEval.active) {
    const slidesByStory = new Map<string, StorySlide[]>();
    for (const slide of slidesRes.data ?? []) {
      const list = slidesByStory.get(slide.story_id) ?? [];
      list.push(slide as StorySlide);
      slidesByStory.set(slide.story_id, list);
    }
    const viewedMap = new Map<string, string>();
    for (const view of viewsRes.data ?? []) {
      viewedMap.set(view.story_id, view.viewed_at);
    }
    initialStories = (storiesRes.data ?? [])
      .map((story) => {
        const slides = slidesByStory.get(story.id) ?? [];
        if (slides.length === 0) return null;
        const publishedAndLive =
          story.is_published && isWithinScheduleWindow(story.starts_at, story.ends_at, nowMs);
        const previewVisible = !publishedAndLive && isAdmin && story.admin_preview;
        if (!publishedAndLive && !previewVisible) return null;
        const viewedAt = viewedMap.get(story.id) ?? null;
        return {
          ...story,
          slides,
          is_viewed: viewedAt !== null,
          viewed_at: viewedAt,
          is_admin_preview: previewVisible || storiesFlagEval.isAdminPreview,
        } satisfies StoryFeedItem;
      })
      .filter((s): s is StoryFeedItem => s !== null)
      .sort((a, b) => {
        if (a.is_viewed !== b.is_viewed) return a.is_viewed ? 1 : -1;
        if (a.sort_order !== b.sort_order) return a.sort_order - b.sort_order;
        return Date.parse(b.created_at) - Date.parse(a.created_at);
      });
  }

  return (
    <div className="strata-page-enter">
      <OverviewClient
        profile={gate.profile}
        accounts={accounts}
        categories={categories}
        transactions={transactions}
        debts={debts}
        savingsRules={savingsRules}
        recurringPayments={recurringPayments}
        recurringMarks={recurringMarks}
        initialStories={initialStories}
        wrappedEntry={wrappedEntry}
        currentYear={currentYear}
        currentMonth={currentMonth}
        asOfDate={asOfDate}
      />
    </div>
  );
}
