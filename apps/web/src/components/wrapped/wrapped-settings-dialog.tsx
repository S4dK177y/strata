"use client";

import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import type { WrappedSettings } from "@strata/api-contract";
import { Button } from "@/components/ui/button";
import { ModalDialog } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";

interface WrappedSettingsDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  settings: WrappedSettings;
  currency: string;
  onSaved: (next: Partial<WrappedSettings>) => void;
}

export function WrappedSettingsDialog({
  open,
  onOpenChange,
  settings,
  currency,
  onSaved,
}: WrappedSettingsDialogProps) {
  const { t } = useI18n();
  const formKey = `${settings.coffeePriceMinor}-${settings.shawarmaPriceMinor}-${settings.subscriptionAvgMinor}-${settings.workHoursPerMonth}`;

  return (
    <ModalDialog
      open={open}
      onOpenChange={onOpenChange}
      title={t.wrapped.settings.title}
      description={t.wrapped.settings.subtitle}
    >
      {open ? (
        <WrappedSettingsForm
          key={formKey}
          settings={settings}
          currency={currency}
          onClose={() => onOpenChange(false)}
          onSaved={onSaved}
        />
      ) : null}
    </ModalDialog>
  );
}

function WrappedSettingsForm({
  settings,
  currency,
  onClose,
  onSaved,
}: {
  settings: WrappedSettings;
  currency: string;
  onClose: () => void;
  onSaved: (next: Partial<WrappedSettings>) => void;
}) {
  const { t } = useI18n();
  const [coffee, setCoffee] = useState(String(Math.round(settings.coffeePriceMinor / 100)));
  const [shawarma, setShawarma] = useState(String(Math.round(settings.shawarmaPriceMinor / 100)));
  const [sub, setSub] = useState(String(Math.round(settings.subscriptionAvgMinor / 100)));
  const [hours, setHours] = useState(String(settings.workHoursPerMonth));
  const [saving, setSaving] = useState(false);

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const c = Number.parseFloat(coffee.replace(",", "."));
    const s = Number.parseFloat(shawarma.replace(",", "."));
    const subVal = Number.parseFloat(sub.replace(",", "."));
    const h = Number.parseInt(hours, 10);

    if (
      !Number.isFinite(c) ||
      c <= 0 ||
      !Number.isFinite(s) ||
      s <= 0 ||
      !Number.isFinite(subVal) ||
      subVal <= 0 ||
      !Number.isInteger(h) ||
      h <= 0
    ) {
      toast.error(t.wrapped.settings.invalidError);
      return;
    }

    const patch: Partial<WrappedSettings> = {
      coffeePriceMinor: Math.round(c * 100),
      shawarmaPriceMinor: Math.round(s * 100),
      subscriptionAvgMinor: Math.round(subVal * 100),
      workHoursPerMonth: h,
    };

    setSaving(true);
    try {
      const res = await apiFetch("/api/v1/me", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ wrapped_settings: patch }),
      });
      if (!res.ok) {
        toast.error(t.errors.generic);
        return;
      }
      toast.success(t.wrapped.settings.savedToast);
      onSaved(patch);
      onClose();
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <div className="space-y-1">
          <Label htmlFor="w-coffee">
            {t.wrapped.settings.coffeeLabel} ({currency})
          </Label>
          <Input
            id="w-coffee"
            type="number"
            min={1}
            step="any"
            value={coffee}
            onChange={(e) => setCoffee(e.target.value)}
            required
          />
        </div>
        <div className="space-y-1">
          <Label htmlFor="w-shawarma">
            {t.wrapped.settings.shawarmaLabel} ({currency})
          </Label>
          <Input
            id="w-shawarma"
            type="number"
            min={1}
            step="any"
            value={shawarma}
            onChange={(e) => setShawarma(e.target.value)}
            required
          />
        </div>
        <div className="space-y-1">
          <Label htmlFor="w-sub">
            {t.wrapped.settings.subscriptionLabel} ({currency})
          </Label>
          <Input
            id="w-sub"
            type="number"
            min={1}
            step="any"
            value={sub}
            onChange={(e) => setSub(e.target.value)}
            required
          />
        </div>
        <div className="space-y-1">
          <Label htmlFor="w-hours">{t.wrapped.settings.workHoursLabel}</Label>
          <Input
            id="w-hours"
            type="number"
            min={1}
            max={744}
            value={hours}
            onChange={(e) => setHours(e.target.value)}
            required
          />
        </div>
      </div>

      <div className="flex justify-end gap-2 pt-2">
        <Button type="button" variant="secondary" onClick={onClose}>
          {t.common.cancel}
        </Button>
        <Button type="submit" disabled={saving}>
          {saving ? t.common.saving : t.common.save}
        </Button>
      </div>
    </form>
  );
}
