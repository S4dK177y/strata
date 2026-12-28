"use client";

import { useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowRight, Award, Compass, Palette, Shield, User } from "lucide-react";
import { toast } from "sonner";
import type {
  AalLevel,
  AccentPalette,
  Profile,
  SafeToSpendCreditMode,
  Theme,
} from "@strata/api-contract";
import { apiFetch } from "@/lib/client-fetch";
import { SUPPORTED_CURRENCIES } from "@/components/onboarding/starter-templates";
import { usePrivacy } from "@/components/providers/privacy-provider";
import { ActiveSessionsCard } from "@/components/settings/active-sessions-card";
import { ChangeEmailDialog } from "@/components/settings/change-email-dialog";
import { DangerZoneCard } from "@/components/settings/danger-zone-card";
import { DataExportCard } from "@/components/settings/data-export-card";
import { ExchangeRatesCard } from "@/components/settings/exchange-rates-card";
import { TotpSecurityCard } from "@/components/settings/totp-security-card";
import { AccentSwitcher } from "@/components/ui/accent-switcher";
import { Button } from "@/components/ui/button";
import { Card, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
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
import { ThemeSwitcher } from "@/components/ui/theme-switcher";
import { useI18n } from "@/lib/i18n/client";

export function SettingsClient({
  profile,
  email,
  initialMfaEnabled = false,
  initialAal = "aal1",
  emailUpdated = false,
  wrappedActive = false,
  wrappedYear = 2026,
}: {
  profile: Profile;
  email: string | null;
  initialMfaEnabled?: boolean;
  initialAal?: AalLevel;
  emailUpdated?: boolean;
  wrappedActive?: boolean;
  wrappedYear?: number;
}) {
  const router = useRouter();
  const { locale, setLocale, t } = useI18n();
  const { setPrivacyBlur } = usePrivacy();

  const [displayName, setDisplayName] = useState(profile.display_name);
  const [baseCurrency, setBaseCurrency] = useState(profile.base_currency);
  const [themeValue, setThemeValue] = useState<Theme>(profile.theme);
  const [accentValue, setAccentValue] = useState<AccentPalette>(profile.accent);
  const [privacyDefault, setPrivacyDefault] = useState(profile.privacy_blur_default);
  const [creditMode, setCreditMode] = useState<SafeToSpendCreditMode>(
    profile.wrapped_settings?.safeToSpendCreditMode ?? "exclude_credit"
  );
  const [coffeePriceInput, setCoffeePriceInput] = useState(
    String(Math.round((profile.wrapped_settings?.coffeePriceMinor ?? 30000) / 100))
  );
  const [shawarmaPriceInput, setShawarmaPriceInput] = useState(
    String(Math.round((profile.wrapped_settings?.shawarmaPriceMinor ?? 35000) / 100))
  );
  const [subscriptionInput, setSubscriptionInput] = useState(
    String(Math.round((profile.wrapped_settings?.subscriptionAvgMinor ?? 39900) / 100))
  );
  const [workHoursInput, setWorkHoursInput] = useState(
    String(profile.wrapped_settings?.workHoursPerMonth ?? 168)
  );
  const [savingWrapped, setSavingWrapped] = useState(false);
  const [mfaEnabled, setMfaEnabled] = useState(initialMfaEnabled);
  const [changeEmailOpen, setChangeEmailOpen] = useState(false);
  const [pendingEmail, setPendingEmail] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (emailUpdated) {
      toast.success(t.settings.emailChange.updatedToast);
      router.replace("/settings");
    }
  }, [emailUpdated, router, t.settings.emailChange.updatedToast]);

  async function handleSave(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setSaving(true);
    try {
      const res = await apiFetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          display_name: displayName.trim(),
          base_currency: baseCurrency,
          locale,
          theme: themeValue,
          accent: accentValue,
          privacy_blur_default: privacyDefault,
          wrapped_settings: { safeToSpendCreditMode: creditMode },
        }),
      });

      if (!res.ok) {
        if (res.status === 401) {
          router.push("/login?reason=session_revoked");
          router.refresh();
          return;
        }
        toast.error(t.errors.generic);
        return;
      }

      toast.success(t.settings.profileSaved);
      router.refresh();
    } catch {
      toast.error(t.errors.generic);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-[var(--strata-text-primary)]">
          {t.settings.title}
        </h1>
        <p className="text-sm text-[var(--strata-text-muted)]">{t.settings.subtitle}</p>
      </div>

      <form onSubmit={handleSave} className="space-y-5">
        <Card className="space-y-5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-lg">
              <User
                className="h-4 w-4 text-[var(--strata-text-muted)]"
                strokeWidth={1.75}
                aria-hidden="true"
              />
              {t.settings.profileSection}
            </CardTitle>
          </CardHeader>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="settings-email">{t.settings.emailReadOnly}</Label>
              <div className="flex items-center gap-2">
                <Input
                  id="settings-email"
                  type="email"
                  value={email ?? ""}
                  disabled
                  className="min-w-0 flex-1"
                />
                <Button
                  type="button"
                  variant="secondary"
                  size="md"
                  onClick={() => setChangeEmailOpen(true)}
                >
                  {t.settings.emailChange.button}
                </Button>
              </div>
              {pendingEmail ? (
                <p className="text-xs text-[var(--strata-text-muted)]">
                  {t.settings.emailChange.pendingNotice.replace("{email}", pendingEmail)}
                </p>
              ) : null}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="settings-name">{t.onboarding.displayNameLabel}</Label>
              <Input
                id="settings-name"
                type="text"
                autoComplete="name"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                placeholder={t.onboarding.displayNamePlaceholder}
              />
            </div>

            <div className="space-y-1.5 sm:col-span-2">
              <Label>{t.onboarding.currencyLabel}</Label>
              <Select value={baseCurrency} onValueChange={setBaseCurrency}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {SUPPORTED_CURRENCIES.map((cur) => (
                    <SelectItem key={cur.code} value={cur.code}>
                      {locale === "en" ? cur.labelEn : cur.labelRu}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>
        </Card>

        <Card className="space-y-5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-lg">
              <Palette
                className="h-4 w-4 text-[var(--strata-text-muted)]"
                strokeWidth={1.75}
                aria-hidden="true"
              />
              {t.settings.preferencesSection}
            </CardTitle>
          </CardHeader>

          <div className="space-y-2">
            <Label>{t.locale.label}</Label>
            <Select
              value={locale}
              onValueChange={(val) =>
                setLocale(val === "en" ? "en" : "ru", { syncServer: true })
              }
            >
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="ru">{t.locale.ru}</SelectItem>
                <SelectItem value="en">{t.locale.en}</SelectItem>
              </SelectContent>
            </Select>
          </div>

          <div className="space-y-2">
            <Label>{t.theme.label}</Label>
            <ThemeSwitcher
              variant="segmented"
              syncServer
              value={themeValue}
              onChange={setThemeValue}
            />
          </div>

          <div className="space-y-2">
            <Label>{t.accent.label}</Label>
            <AccentSwitcher
              syncServer
              value={accentValue}
              onChange={setAccentValue}
            />
          </div>

          <div className="space-y-2">
            <Label>{t.settings.safeToSpendCreditLabel}</Label>
            <Select
              value={creditMode}
              onValueChange={(val) => {
                const next = val as SafeToSpendCreditMode;
                setCreditMode(next);
                void apiFetch("/api/v1/me", {
                  method: "PATCH",
                  headers: { "Content-Type": "application/json" },
                  body: JSON.stringify({
                    wrapped_settings: { safeToSpendCreditMode: next },
                  }),
                }).then((res) => {
                  if (res.ok) router.refresh();
                });
              }}
            >
              <SelectTrigger>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="exclude_credit">
                  {t.settings.safeToSpendCreditModes.exclude_credit}
                </SelectItem>
                <SelectItem value="deduct_min_payment">
                  {t.settings.safeToSpendCreditModes.deduct_min_payment}
                </SelectItem>
                <SelectItem value="deduct_full_debt">
                  {t.settings.safeToSpendCreditModes.deduct_full_debt}
                </SelectItem>
              </SelectContent>
            </Select>
            <p className="text-xs text-[var(--strata-text-muted)]">
              {t.settings.safeToSpendCreditHint}
            </p>
          </div>

          <div className="flex items-center justify-between gap-4 rounded-2xl bg-[var(--strata-bg-elevated)] p-4">
            <div className="space-y-0.5">
              <Label htmlFor="settings-privacy" className="text-sm font-semibold">
                {t.onboarding.privacyDefaultLabel}
              </Label>
              <p className="text-xs text-[var(--strata-text-muted)]">
                {t.onboarding.privacyDefaultHint}
              </p>
            </div>
            <Switch
              id="settings-privacy"
              checked={privacyDefault}
              onCheckedChange={(checked) => {
                setPrivacyDefault(checked);
                setPrivacyBlur(checked);
              }}
            />
          </div>

          <Button type="submit" disabled={saving} className="w-full">
            {saving ? t.common.saving : t.settings.saveProfile}
          </Button>
        </Card>
      </form>

      <ExchangeRatesCard
        key={`${baseCurrency}:${profile.wrapped_settings?.exchangeRates?.updatedAt ?? ""}:${JSON.stringify(profile.wrapped_settings?.exchangeRates?.manualOverridesMicro ?? {})}`}
        baseCurrency={baseCurrency}
        initialRates={profile.wrapped_settings?.exchangeRates}
      />

      <DataExportCard />

      <Card className="space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0 flex-1 space-y-1">
            <div className="flex items-center gap-2 text-base font-bold text-[var(--strata-text-primary)]">
              <Award
                className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
                strokeWidth={1.75}
                aria-hidden="true"
              />
              {t.wrapped.settings.title}
            </div>
            <CardDescription>{t.wrapped.settings.subtitle}</CardDescription>
          </div>
          {wrappedActive ? (
            <Button asChild variant="secondary" className="w-full shrink-0 sm:w-auto">
              <Link href={`/wrapped?year=${wrappedYear}`}>
                {t.wrapped.entryTitle}
                <ArrowRight className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
              </Link>
            </Button>
          ) : null}
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div className="space-y-1">
            <Label htmlFor="settings-w-coffee">
              {t.wrapped.settings.coffeeLabel} ({baseCurrency})
            </Label>
            <Input
              id="settings-w-coffee"
              type="number"
              min={1}
              step="any"
              value={coffeePriceInput}
              onChange={(e) => setCoffeePriceInput(e.target.value)}
            />
          </div>
          <div className="space-y-1">
            <Label htmlFor="settings-w-shawarma">
              {t.wrapped.settings.shawarmaLabel} ({baseCurrency})
            </Label>
            <Input
              id="settings-w-shawarma"
              type="number"
              min={1}
              step="any"
              value={shawarmaPriceInput}
              onChange={(e) => setShawarmaPriceInput(e.target.value)}
            />
          </div>
          <div className="space-y-1">
            <Label htmlFor="settings-w-sub">
              {t.wrapped.settings.subscriptionLabel} ({baseCurrency})
            </Label>
            <Input
              id="settings-w-sub"
              type="number"
              min={1}
              step="any"
              value={subscriptionInput}
              onChange={(e) => setSubscriptionInput(e.target.value)}
            />
          </div>
          <div className="space-y-1">
            <Label htmlFor="settings-w-hours">{t.wrapped.settings.workHoursLabel}</Label>
            <Input
              id="settings-w-hours"
              type="number"
              min={1}
              max={744}
              value={workHoursInput}
              onChange={(e) => setWorkHoursInput(e.target.value)}
            />
          </div>
        </div>

        <Button
          type="button"
          variant="secondary"
          disabled={savingWrapped}
          className="w-full sm:w-auto"
          onClick={async () => {
            const c = Number.parseFloat(coffeePriceInput.replace(",", "."));
            const s = Number.parseFloat(shawarmaPriceInput.replace(",", "."));
            const subVal = Number.parseFloat(subscriptionInput.replace(",", "."));
            const h = Number.parseInt(workHoursInput, 10);
            if (!Number.isFinite(c) || c <= 0 || !Number.isFinite(s) || s <= 0 || !Number.isFinite(subVal) || subVal <= 0 || !Number.isInteger(h) || h <= 0) {
              toast.error(t.wrapped.settings.invalidError);
              return;
            }
            setSavingWrapped(true);
            try {
              const res = await apiFetch("/api/v1/me", {
                method: "PATCH",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                  wrapped_settings: {
                    coffeePriceMinor: Math.round(c * 100),
                    shawarmaPriceMinor: Math.round(s * 100),
                    subscriptionAvgMinor: Math.round(subVal * 100),
                    workHoursPerMonth: h,
                  },
                }),
              });
              if (!res.ok) {
                toast.error(t.errors.generic);
                return;
              }
              toast.success(t.wrapped.settings.savedToast);
              router.refresh();
            } finally {
              setSavingWrapped(false);
            }
          }}
        >
          {savingWrapped ? t.common.saving : t.wrapped.settings.saveButton}
        </Button>
      </Card>

      <Card className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0 flex-1 space-y-1">
          <div className="flex items-center gap-2 text-base font-bold text-[var(--strata-text-primary)]">
            <Compass
              className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
              strokeWidth={1.75}
              aria-hidden="true"
            />
            {t.tour.settingsTitle}
          </div>
          <CardDescription>{t.tour.settingsSubtitle}</CardDescription>
        </div>
        <Button
          type="button"
          variant="secondary"
          className="w-full shrink-0 sm:w-auto"
          onClick={() => router.push("/?tour=1")}
        >
          {t.tour.replayButton}
        </Button>
      </Card>

      {profile.role === "admin" ? (
        <Card className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0 flex-1 space-y-1">
            <div className="flex items-center gap-2 text-base font-bold text-[var(--strata-text-primary)]">
              <Shield
                className="h-4 w-4 shrink-0 text-[var(--strata-accent-brand)]"
                strokeWidth={1.75}
                aria-hidden="true"
              />
              {t.admin.title}
            </div>
            <CardDescription>{t.admin.subtitle}</CardDescription>
          </div>
          <Button asChild variant="secondary" className="w-full shrink-0 sm:w-auto">
            <Link href="/admin">
              {t.admin.openConsole}
              <ArrowRight className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            </Link>
          </Button>
        </Card>
      ) : null}

      <TotpSecurityCard
        initialMfaEnabled={initialMfaEnabled}
        initialAal={initialAal}
        onMfaChanged={setMfaEnabled}
      />

      <ActiveSessionsCard email={email} />

      <DangerZoneCard mfaEnabled={mfaEnabled} />

      <ChangeEmailDialog
        open={changeEmailOpen}
        onOpenChange={setChangeEmailOpen}
        currentEmail={email}
        mfaEnabled={mfaEnabled}
        onPendingEmailChange={setPendingEmail}
      />
    </div>
  );
}
