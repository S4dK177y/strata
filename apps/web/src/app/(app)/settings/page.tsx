import { redirect } from "next/navigation";
import { SettingsClient } from "@/components/settings/settings-client";
import { getServerSessionGate } from "@/lib/auth/session-gate";
import {
  evaluateFeatureFlag,
  resolveWrappedDefaultYear,
} from "@/lib/feature-flags";

export const dynamic = "force-dynamic";

export default async function SettingsPage({
  searchParams,
}: {
  searchParams: Promise<{ email_updated?: string }>;
}) {
  const gate = await getServerSessionGate();

  if (gate.status === "session_revoked") {
    redirect("/login?reason=session_revoked");
  }
  if (gate.status === "needs_mfa") {
    redirect("/mfa-verify?next=/settings");
  }
  if (gate.status !== "ready") {
    redirect("/login");
  }

  const params = await searchParams;
  const { data: wrappedFlag } = await gate.supabase
    .from("feature_flags")
    .select("key, enabled, starts_at, ends_at, admin_preview, config")
    .eq("key", "wrapped_2026")
    .maybeSingle();

  const normalizedFlag = wrappedFlag
    ? {
        ...wrappedFlag,
        config:
          wrappedFlag.config &&
          typeof wrappedFlag.config === "object" &&
          !Array.isArray(wrappedFlag.config)
            ? (wrappedFlag.config as Record<string, unknown>)
            : {},
      }
    : null;
  const wrappedEval = evaluateFeatureFlag(normalizedFlag, gate.profile.role === "admin");

  return (
    <div className="strata-page-enter">
      <SettingsClient
        profile={gate.profile}
        email={gate.email}
        initialMfaEnabled={gate.mfaEnabled}
        initialAal={gate.aal}
        emailUpdated={params.email_updated === "1"}
        wrappedActive={wrappedEval.active}
        wrappedYear={resolveWrappedDefaultYear(normalizedFlag)}
      />
    </div>
  );
}
