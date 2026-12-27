import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, Award } from "lucide-react";
import type { Account, Category, Debt } from "@strata/api-contract";
import { WrappedClient } from "@/components/wrapped/wrapped-client";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { getServerSessionGate } from "@/lib/auth/session-gate";
import {
  evaluateFeatureFlag,
  resolveWrappedDefaultYear,
} from "@/lib/feature-flags";
import ruMessages from "@/messages/ru.json";
import enMessages from "@/messages/en.json";
import {
  buildWrappedResponse,
  loadAllUserTransactions,
} from "@/lib/wrapped-server";

export const dynamic = "force-dynamic";

export default async function WrappedPage({
  searchParams,
}: {
  searchParams: Promise<{ year?: string }>;
}) {
  const gate = await getServerSessionGate();

  if (gate.status === "session_revoked") redirect("/login?reason=session_revoked");
  if (gate.status === "needs_mfa") redirect("/mfa-verify?next=/wrapped");
  if (gate.status !== "ready") redirect("/login");

  const t = gate.profile.locale === "en" ? enMessages : ruMessages;
  const isAdmin = gate.profile.role === "admin";
  const params = await searchParams;

  const { data: flag } = await gate.supabase
    .from("feature_flags")
    .select("key, enabled, starts_at, ends_at, admin_preview, config")
    .eq("key", "wrapped_2026")
    .maybeSingle();

  const flagConfig =
    flag?.config && typeof flag.config === "object" && !Array.isArray(flag.config)
      ? (flag.config as Record<string, unknown>)
      : {};
  const flagEval = evaluateFeatureFlag(
    flag ? { ...flag, config: flagConfig } : null,
    isAdmin
  );

  if (!flagEval.active) {
    return (
      <div className="strata-page-enter mx-auto max-w-lg py-8">
        <Card className="space-y-4 p-6 text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--strata-bg-elevated)] text-[var(--strata-text-muted)]">
            <Award className="h-6 w-6" strokeWidth={1.75} aria-hidden="true" />
          </div>
          <div className="space-y-1.5">
            <h1 className="text-xl font-bold text-[var(--strata-text-primary)]">
              {t.wrapped.unavailableTitle}
            </h1>
            <p className="text-sm text-[var(--strata-text-muted)]">
              {t.wrapped.unavailableSubtitle}
            </p>
          </div>
          <Button asChild variant="secondary" className="w-full sm:w-auto">
            <Link href="/">
              <ArrowLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
              {t.common.back}
            </Link>
          </Button>
        </Card>
      </div>
    );
  }

  const parsedYear = params.year ? Number.parseInt(params.year, 10) : NaN;
  const year =
    Number.isInteger(parsedYear) && parsedYear >= 2000 && parsedYear <= 2100
      ? parsedYear
      : resolveWrappedDefaultYear(flag ? { ...flag, config: flagConfig } : null);

  const [accountsRes, categoriesRes, debtsRes, txRes] = await Promise.all([
    gate.supabase
      .from("accounts")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("sort_order", { ascending: true }),
    gate.supabase
      .from("categories")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    gate.supabase
      .from("debts")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
    loadAllUserTransactions(gate.supabase, gate.profile.id),
  ]);

  const initialData = buildWrappedResponse({
    year,
    currency: gate.profile.base_currency,
    isAdminPreview: flagEval.isAdminPreview,
    rawSettings: gate.profile.wrapped_settings,
    accounts: (accountsRes.data ?? []) as Account[],
    categories: (categoriesRes.data ?? []) as Category[],
    transactions: txRes.data,
    debts: (debtsRes.data ?? []) as Debt[],
  });

  return (
    <div className="strata-page-enter">
      <WrappedClient initialData={initialData} />
    </div>
  );
}
