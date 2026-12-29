"use client";

import { useState } from "react";
import { Check, Tag, Trash2, Wallet, X } from "lucide-react";
import type { Account, Category } from "@strata/api-contract";
import { Button } from "@/components/ui/button";
import { ConfirmDialog, ModalDialog } from "@/components/ui/dialog";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useI18n } from "@/lib/i18n/client";

interface OperationsBulkBarProps {
  selectedCount: number;
  hasDraftSelected: boolean;
  categories: Category[];
  accounts: Account[];
  busy: boolean;
  onApplyCategory: (categoryId: string | null) => Promise<void>;
  onApplyAccount: (accountId: string) => Promise<void>;
  onConfirmDrafts: () => Promise<void>;
  onDeleteSelected: () => Promise<void>;
  onClearSelection: () => void;
}

export function OperationsBulkBar({
  selectedCount,
  hasDraftSelected,
  categories,
  accounts,
  busy,
  onApplyCategory,
  onApplyAccount,
  onConfirmDrafts,
  onDeleteSelected,
  onClearSelection,
}: OperationsBulkBarProps) {
  const { t } = useI18n();
  const [catOpen, setCatOpen] = useState(false);
  const [accOpen, setAccOpen] = useState(false);
  const [delOpen, setDelOpen] = useState(false);
  const [pickedCat, setPickedCat] = useState("__none__");
  const [pickedAcc, setPickedAcc] = useState(accounts[0]?.id ?? "");

  if (selectedCount <= 0) return null;

  const activeCategories = categories.filter((c) => !c.deleted_at);
  const activeAccounts = accounts.filter((a) => !a.deleted_at && a.is_active);

  return (
    <>
      <div
        role="region"
        aria-label={t.transactions.bulk.selectedCount.replace("{count}", String(selectedCount))}
        className="strata-frosted fixed inset-x-3 bottom-24 z-30 mx-auto flex max-w-2xl flex-wrap items-center justify-between gap-2 rounded-2xl border border-[var(--strata-border-strong)] p-2.5 shadow-xl lg:bottom-6"
      >
        <div className="flex items-center gap-2 pl-1.5">
          <span className="text-xs font-bold text-[var(--strata-text-primary)]">
            {t.transactions.bulk.selectedCount.replace("{count}", String(selectedCount))}
          </span>
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          <Button
            type="button"
            variant="secondary"
            size="sm"
            disabled={busy}
            onClick={() => {
              setPickedCat("__none__");
              setCatOpen(true);
            }}
            className="h-9 px-2.5 text-xs"
          >
            <Tag className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            <span>{t.transactions.bulk.changeCategory}</span>
          </Button>

          <Button
            type="button"
            variant="secondary"
            size="sm"
            disabled={busy || activeAccounts.length === 0}
            onClick={() => {
              setPickedAcc(activeAccounts[0]?.id ?? "");
              setAccOpen(true);
            }}
            className="h-9 px-2.5 text-xs"
          >
            <Wallet className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            <span>{t.transactions.bulk.changeAccount}</span>
          </Button>

          {hasDraftSelected ? (
            <Button
              type="button"
              variant="secondary"
              size="sm"
              disabled={busy}
              onClick={() => void onConfirmDrafts()}
              className="h-9 px-2.5 text-xs"
            >
              <Check className="h-3.5 w-3.5" strokeWidth={2} aria-hidden="true" />
              <span>{t.transactions.bulk.confirmDrafts}</span>
            </Button>
          ) : null}

          <Button
            type="button"
            variant="secondary"
            size="sm"
            disabled={busy}
            onClick={() => setDelOpen(true)}
            className="h-9 px-2.5 text-xs text-[var(--strata-money-expense)]"
          >
            <Trash2 className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
            <span>{t.transactions.bulk.deleteSelected}</span>
          </Button>

          <Button
            type="button"
            variant="ghost"
            size="icon"
            disabled={busy}
            onClick={onClearSelection}
            aria-label={t.transactions.bulk.cancel}
            className="h-9 w-9"
          >
            <X className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
          </Button>
        </div>
      </div>

      <ModalDialog
        open={catOpen}
        onOpenChange={setCatOpen}
        title={t.transactions.bulk.categoryModalTitle}
        maxWidthClassName="sm:max-w-sm"
      >
        <div className="space-y-4">
          <Select value={pickedCat} onValueChange={setPickedCat}>
            <SelectTrigger className="bg-[var(--strata-bg-elevated)]">
              <SelectValue placeholder={t.transactions.noCategory} />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="__none__">{t.transactions.noCategory}</SelectItem>
              {activeCategories.map((cat) => (
                <SelectItem key={cat.id} value={cat.id}>
                  {cat.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          <div className="flex items-center justify-end gap-2">
            <Button
              type="button"
              variant="secondary"
              onClick={() => setCatOpen(false)}
              disabled={busy}
            >
              {t.transactions.bulk.cancel}
            </Button>
            <Button
              type="button"
              disabled={busy}
              onClick={() => {
                void onApplyCategory(pickedCat === "__none__" ? null : pickedCat).then(() =>
                  setCatOpen(false)
                );
              }}
            >
              {t.transactions.bulk.apply}
            </Button>
          </div>
        </div>
      </ModalDialog>

      <ModalDialog
        open={accOpen}
        onOpenChange={setAccOpen}
        title={t.transactions.bulk.accountModalTitle}
        maxWidthClassName="sm:max-w-sm"
      >
        <div className="space-y-4">
          <Select value={pickedAcc} onValueChange={setPickedAcc}>
            <SelectTrigger className="bg-[var(--strata-bg-elevated)]">
              <SelectValue placeholder={t.transactions.accountFromLabel} />
            </SelectTrigger>
            <SelectContent>
              {activeAccounts.map((acc) => (
                <SelectItem key={acc.id} value={acc.id}>
                  {acc.name} ({acc.currency})
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          <div className="flex items-center justify-end gap-2">
            <Button
              type="button"
              variant="secondary"
              onClick={() => setAccOpen(false)}
              disabled={busy}
            >
              {t.transactions.bulk.cancel}
            </Button>
            <Button
              type="button"
              disabled={busy || !pickedAcc}
              onClick={() => {
                if (!pickedAcc) return;
                void onApplyAccount(pickedAcc).then(() => setAccOpen(false));
              }}
            >
              {t.transactions.bulk.apply}
            </Button>
          </div>
        </div>
      </ModalDialog>

      <ConfirmDialog
        open={delOpen}
        onOpenChange={setDelOpen}
        title={t.transactions.bulk.deleteConfirmTitle.replace("{count}", String(selectedCount))}
        description={t.transactions.bulk.deleteConfirmBody}
        confirmLabel={t.transactions.bulk.deleteSelected}
        cancelLabel={t.transactions.bulk.cancel}
        busy={busy}
        onConfirm={() => {
          void onDeleteSelected().then(() => setDelOpen(false));
        }}
      />
    </>
  );
}
