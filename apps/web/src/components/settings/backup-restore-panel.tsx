"use client";

import { useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { AlertTriangle, CheckCircle2, RotateCcw, Upload } from "lucide-react";
import { toast } from "sonner";
import {
  SYNC_ENTITY_ORDER,
  type BackupConflictStrategy,
  type ImportBackupResponse,
} from "@strata/api-contract";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { apiFetch } from "@/lib/client-fetch";
import { useI18n } from "@/lib/i18n/client";

const MAX_FILE_BYTES = 10 * 1024 * 1024;

export function BackupRestorePanel() {
  const { t } = useI18n();
  const router = useRouter();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [fileName, setFileName] = useState<string | null>(null);
  const [parsedBackup, setParsedBackup] = useState<Record<string, unknown> | null>(null);
  const [strategy, setStrategy] = useState<BackupConflictStrategy>("skip_existing");
  const [restoreProfile, setRestoreProfile] = useState(false);
  const [preview, setPreview] = useState<ImportBackupResponse | null>(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [applying, setApplying] = useState(false);
  const [errorText, setErrorText] = useState<string | null>(null);

  async function runPreview(
    backupObj: Record<string, unknown>,
    nextStrategy: BackupConflictStrategy,
    nextRestoreProfile: boolean
  ) {
    setPreviewLoading(true);
    setErrorText(null);
    try {
      const res = await apiFetch("/api/v1/import/json", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          backup: backupObj,
          conflict_strategy: nextStrategy,
          restore_profile: nextRestoreProfile,
          dry_run: true,
        }),
      });
      const json = (await res.json().catch(() => null)) as
        | ImportBackupResponse
        | { message?: string }
        | null;
      if (!res.ok || !json || !("summary" in json)) {
        setPreview(null);
        setErrorText(
          (json && "message" in json && json.message) || t.export.restore.invalidFile
        );
        return;
      }
      setPreview(json);
    } catch {
      setPreview(null);
      setErrorText(t.errors.generic);
    } finally {
      setPreviewLoading(false);
    }
  }

  async function handleFileChange(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_FILE_BYTES) {
      setErrorText(t.export.restore.fileTooLarge);
      setPreview(null);
      setParsedBackup(null);
      e.target.value = "";
      return;
    }
    try {
      const text = await file.text();
      const obj = JSON.parse(text) as unknown;
      if (
        !obj ||
        typeof obj !== "object" ||
        Array.isArray(obj) ||
        (obj as { schema_version?: unknown }).schema_version !== "1.0"
      ) {
        setErrorText(t.export.restore.invalidFile);
        setPreview(null);
        setParsedBackup(null);
        setFileName(file.name);
        e.target.value = "";
        return;
      }
      setFileName(file.name);
      setParsedBackup(obj as Record<string, unknown>);
      await runPreview(obj as Record<string, unknown>, strategy, restoreProfile);
    } catch {
      setErrorText(t.export.restore.invalidFile);
      setPreview(null);
      setParsedBackup(null);
      setFileName(file.name);
    } finally {
      e.target.value = "";
    }
  }

  async function handleStrategyChange(next: BackupConflictStrategy) {
    setStrategy(next);
    if (parsedBackup) {
      await runPreview(parsedBackup, next, restoreProfile);
    }
  }

  async function handleRestoreProfileToggle(next: boolean) {
    setRestoreProfile(next);
    if (parsedBackup) {
      await runPreview(parsedBackup, strategy, next);
    }
  }

  async function handleApplyRestore() {
    if (!parsedBackup || !preview?.can_apply) return;
    setApplying(true);
    setErrorText(null);
    try {
      const res = await apiFetch("/api/v1/import/json", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          backup: parsedBackup,
          conflict_strategy: strategy,
          restore_profile: restoreProfile,
          dry_run: false,
        }),
      });
      const json = (await res.json().catch(() => null)) as
        | ImportBackupResponse
        | { message?: string }
        | null;
      if (!res.ok || !json || !("summary" in json)) {
        setErrorText((json && "message" in json && json.message) || t.errors.generic);
        return;
      }
      toast.success(
        t.export.restore.successToast
          .replace("{created}", String(json.summary.to_create))
          .replace("{updated}", String(json.summary.to_update))
      );
      setParsedBackup(null);
      setPreview(null);
      setFileName(null);
      router.refresh();
    } catch {
      setErrorText(t.errors.generic);
    } finally {
      setApplying(false);
    }
  }

  function handleReset() {
    setParsedBackup(null);
    setPreview(null);
    setFileName(null);
    setErrorText(null);
  }

  const hasChanges =
    preview !== null &&
    (preview.summary.to_create > 0 ||
      preview.summary.to_update > 0 ||
      preview.summary.profile_will_update);

  return (
    <div className="space-y-3 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-elevated)] p-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0 space-y-1">
          <div className="flex items-center gap-2 text-sm font-semibold text-[var(--strata-text-primary)]">
            <RotateCcw
              className="h-4 w-4 shrink-0 text-[var(--strata-text-muted)]"
              strokeWidth={1.75}
              aria-hidden="true"
            />
            {t.export.restore.title}
          </div>
          <p className="text-xs text-[var(--strata-text-muted)]">{t.export.restore.description}</p>
        </div>

        <div className="shrink-0">
          <input
            ref={fileInputRef}
            type="file"
            accept="application/json,.json"
            onChange={(e) => void handleFileChange(e)}
            className="hidden"
            data-testid="backup-restore-input"
          />
          <Button
            type="button"
            variant="secondary"
            size="sm"
            disabled={previewLoading || applying}
            onClick={() => fileInputRef.current?.click()}
            className="w-full sm:w-auto"
          >
            <Upload className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            {parsedBackup ? t.export.restore.changeFile : t.export.restore.selectFile}
          </Button>
        </div>
      </div>

      <p className="text-[11px] text-[var(--strata-text-muted)]">{t.export.restore.hint}</p>

      {errorText ? (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-xl border border-[var(--strata-money-expense)]/40 bg-[var(--strata-money-expense)]/10 p-3 text-xs text-[var(--strata-money-expense)]"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
          <span className="min-w-0 break-words">{errorText}</span>
        </div>
      ) : null}

      {parsedBackup ? (
        <div className="space-y-3 border-t border-[var(--strata-border-subtle)] pt-3">
          {fileName ? (
            <div className="truncate text-xs font-medium text-[var(--strata-text-secondary)]">
              {fileName}
            </div>
          ) : null}

          <div className="space-y-2">
            <div className="text-xs font-medium text-[var(--strata-text-secondary)]">
              {t.export.restore.strategyLabel}
            </div>
            <div className="flex flex-wrap gap-1.5">
              {(
                [
                  ["skip_existing", t.export.restore.strategySkip],
                  ["prefer_newer", t.export.restore.strategyNewer],
                  ["overwrite_existing", t.export.restore.strategyOverwrite],
                ] as const
              ).map(([value, label]) => (
                <button
                  key={value}
                  type="button"
                  disabled={previewLoading || applying}
                  onClick={() => void handleStrategyChange(value)}
                  className={
                    strategy === value
                      ? "rounded-full border border-[var(--strata-accent-brand)] bg-[var(--strata-accent-brand)] px-3 py-1.5 text-xs font-semibold text-[var(--strata-text-on-accent)] transition"
                      : "rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] px-3 py-1.5 text-xs font-medium text-[var(--strata-text-secondary)] transition hover:border-[var(--strata-border-strong)]"
                  }
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="flex items-center justify-between gap-3 rounded-xl bg-[var(--strata-bg-surface)] px-3 py-2.5">
            <span className="text-xs text-[var(--strata-text-secondary)]">
              {t.export.restore.restoreProfile}
            </span>
            <Switch
              checked={restoreProfile}
              disabled={previewLoading || applying}
              onCheckedChange={(v) => void handleRestoreProfileToggle(v)}
            />
          </div>

          {previewLoading ? (
            <div className="py-2 text-xs text-[var(--strata-text-muted)]">
              {t.export.restore.previewLoading}
            </div>
          ) : preview ? (
            <div className="space-y-3" data-testid="backup-restore-preview">
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                <div className="rounded-xl bg-[var(--strata-bg-surface)] p-2.5 text-center">
                  <div className="text-[11px] text-[var(--strata-text-muted)]">
                    {t.export.restore.statNew}
                  </div>
                  <div className="strata-money text-base font-bold text-[var(--strata-money-income)]">
                    {preview.summary.to_create}
                  </div>
                </div>
                <div className="rounded-xl bg-[var(--strata-bg-surface)] p-2.5 text-center">
                  <div className="text-[11px] text-[var(--strata-text-muted)]">
                    {t.export.restore.statUpdate}
                  </div>
                  <div className="strata-money text-base font-bold text-[var(--strata-accent-brand)]">
                    {preview.summary.to_update}
                  </div>
                </div>
                <div className="rounded-xl bg-[var(--strata-bg-surface)] p-2.5 text-center">
                  <div className="text-[11px] text-[var(--strata-text-muted)]">
                    {t.export.restore.statUnchanged}
                  </div>
                  <div className="strata-money text-base font-bold text-[var(--strata-text-secondary)]">
                    {preview.summary.unchanged}
                  </div>
                </div>
                <div className="rounded-xl bg-[var(--strata-bg-surface)] p-2.5 text-center">
                  <div className="text-[11px] text-[var(--strata-text-muted)]">
                    {t.export.restore.statSkipped}
                  </div>
                  <div className="strata-money text-base font-bold text-[var(--strata-radar-warn)]">
                    {preview.summary.conflicts_skipped + preview.summary.duplicates_skipped}
                  </div>
                </div>
              </div>

              {preview.summary.profile_will_update ? (
                <div className="flex items-center gap-2 text-xs text-[var(--strata-accent-brand)]">
                  <CheckCircle2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span>{t.export.restore.profileWillUpdate}</span>
                </div>
              ) : null}

              <div className="flex flex-wrap gap-1.5">
                {SYNC_ENTITY_ORDER.map((entity) => {
                  const row = preview.entities[entity];
                  if (!row || row.in_backup === 0) return null;
                  return (
                    <Badge key={entity} tone="default" className="gap-1 text-[11px]">
                      <span>{t.export.restore.entities[entity]}:</span>
                      <span className="strata-money font-semibold">{row.in_backup}</span>
                    </Badge>
                  );
                })}
              </div>

              {preview.warnings.length > 0 ? (
                <div className="space-y-1 rounded-xl border border-[var(--strata-radar-warn)]/40 bg-[var(--strata-radar-warn)]/10 p-3 text-xs text-[var(--strata-text-primary)]">
                  <div className="font-semibold">{t.export.restore.warningsTitle}</div>
                  <ul className="list-disc space-y-0.5 pl-4 text-[11px] text-[var(--strata-text-secondary)]">
                    {preview.warnings.slice(0, 5).map((w, i) => (
                      <li key={i} className="break-words">
                        {w}
                      </li>
                    ))}
                  </ul>
                </div>
              ) : null}

              {preview.errors.length > 0 ? (
                <div className="space-y-1 rounded-xl border border-[var(--strata-money-expense)]/40 bg-[var(--strata-money-expense)]/10 p-3 text-xs text-[var(--strata-money-expense)]">
                  <div className="font-semibold">{t.export.restore.errorsTitle}</div>
                  <ul className="list-disc space-y-0.5 pl-4 text-[11px]">
                    {preview.errors.slice(0, 5).map((err, i) => (
                      <li key={i} className="break-words">
                        {err}
                      </li>
                    ))}
                  </ul>
                </div>
              ) : null}

              {!hasChanges && preview.can_apply ? (
                <p className="text-xs text-[var(--strata-text-muted)]">
                  {t.export.restore.nothingToApply}
                </p>
              ) : null}

              <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={applying}
                  onClick={handleReset}
                >
                  {t.export.restore.cancel}
                </Button>
                <Button
                  type="button"
                  variant="primary"
                  size="sm"
                  disabled={!preview.can_apply || !hasChanges || applying}
                  onClick={() => void handleApplyRestore()}
                >
                  <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                  {applying ? t.export.restore.applying : t.export.restore.applyButton}
                </Button>
              </div>
            </div>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
