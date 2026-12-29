"use client";

import { Plus, Split, Trash2 } from "lucide-react";
import { evaluateAmountExpression } from "@strata/finance-core";
import type { Category } from "@strata/api-contract";
import { AmountText } from "@/components/ui/amount-text";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useI18n } from "@/lib/i18n/client";
import { cn, minorToEditableInput } from "@/lib/utils";

export interface SplitDraftRow {
  key: string;
  categoryId: string;
  amountExpr: string;
  comment: string;
}

export function createSplitDraftRow(
  seed?: Partial<Omit<SplitDraftRow, "key">>
): SplitDraftRow {
  return {
    key:
      typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
        ? crypto.randomUUID()
        : `sp-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    categoryId: seed?.categoryId ?? "",
    amountExpr: seed?.amountExpr ?? "",
    comment: seed?.comment ?? "",
  };
}

export function computeSplitRowsSummary(
  rows: SplitDraftRow[],
  totalMinor: number | null
): {
  parsedRows: Array<{ row: SplitDraftRow; amountMinor: number | null }>;
  sumMinor: number;
  allRowsValid: boolean;
  remainderMinor: number | null;
  matched: boolean;
} {
  const parsedRows = rows.map((row) => ({
    row,
    amountMinor: evaluateAmountExpression(row.amountExpr),
  }));
  const allRowsValid =
    rows.length >= 2 &&
    rows.length <= 20 &&
    parsedRows.every((r) => r.amountMinor !== null && r.amountMinor > 0);
  const sumMinor = parsedRows.reduce(
    (acc, r) => acc + (r.amountMinor !== null && r.amountMinor > 0 ? r.amountMinor : 0),
    0
  );
  const remainderMinor = totalMinor !== null ? totalMinor - sumMinor : null;
  const matched =
    allRowsValid && totalMinor !== null && totalMinor > 0 && sumMinor === totalMinor;
  return { parsedRows, sumMinor, allRowsValid, remainderMinor, matched };
}

interface ReceiptSplitEditorProps {
  enabled: boolean;
  onToggle: () => void;
  rows: SplitDraftRow[];
  onChangeRows: (next: SplitDraftRow[]) => void;
  categories: Category[];
  totalMinor: number | null;
  currency: string;
}

export function ReceiptSplitEditor({
  enabled,
  onToggle,
  rows,
  onChangeRows,
  categories,
  totalMinor,
  currency,
}: ReceiptSplitEditorProps) {
  const { t } = useI18n();
  const summary = computeSplitRowsSummary(rows, totalMinor);

  function updateRow(key: string, patch: Partial<Omit<SplitDraftRow, "key">>) {
    onChangeRows(rows.map((r) => (r.key === key ? { ...r, ...patch } : r)));
  }

  function removeRow(key: string) {
    if (rows.length <= 2) return;
    onChangeRows(rows.filter((r) => r.key !== key));
  }

  function addRow() {
    if (rows.length >= 20) return;
    const rem = summary.remainderMinor;
    onChangeRows([
      ...rows,
      createSplitDraftRow({
        amountExpr: rem !== null && rem > 0 ? minorToEditableInput(rem) : "",
      }),
    ]);
  }

  function fillRemainder() {
    if (rows.length === 0 || summary.remainderMinor === null || summary.remainderMinor <= 0) {
      return;
    }
    const lastIdx = rows.length - 1;
    const lastRow = rows[lastIdx]!;
    const currentLast = evaluateAmountExpression(lastRow.amountExpr) ?? 0;
    const nextVal = currentLast + summary.remainderMinor;
    updateRow(lastRow.key, { amountExpr: minorToEditableInput(nextVal) });
  }

  if (!enabled) {
    return (
      <div className="flex items-center justify-end px-3.5 py-2">
        <button
          type="button"
          onClick={onToggle}
          className="inline-flex min-h-9 cursor-pointer items-center gap-1.5 rounded-full border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] px-3 text-xs font-medium text-[var(--strata-text-secondary)] transition hover:border-[var(--strata-accent-brand)] hover:text-[var(--strata-text-primary)]"
        >
          <Split className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
          <span>{t.transactions.split.toggleOn}</span>
        </button>
      </div>
    );
  }

  return (
    <div className="space-y-2.5 px-3.5 py-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-[var(--strata-text-primary)]">
          <Split
            className="h-3.5 w-3.5 text-[var(--strata-text-muted)]"
            strokeWidth={1.75}
            aria-hidden="true"
          />
          {t.transactions.split.title} ({rows.length})
        </span>

        <button
          type="button"
          onClick={onToggle}
          className="cursor-pointer text-xs font-medium text-[var(--strata-text-muted)] hover:text-[var(--strata-text-primary)]"
        >
          {t.transactions.split.toggleOff}
        </button>
      </div>

      <div className="space-y-2">
        {rows.map((row, idx) => (
          <div
            key={row.key}
            className="space-y-2 rounded-2xl border border-[var(--strata-border-subtle)] bg-[var(--strata-bg-surface)] p-2.5"
          >
            <div className="flex items-center gap-2">
              <div className="min-w-0 flex-1">
                <Select
                  value={row.categoryId || "__none__"}
                  onValueChange={(val) =>
                    updateRow(row.key, { categoryId: val === "__none__" ? "" : val })
                  }
                >
                  <SelectTrigger
                    aria-label={`${t.transactions.categoryLabel} ${idx + 1}`}
                    className="h-9 bg-[var(--strata-bg-elevated)] text-xs"
                  >
                    <SelectValue placeholder={t.transactions.noCategory} />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="__none__">{t.transactions.noCategory}</SelectItem>
                    {categories.map((cat) => (
                      <SelectItem key={cat.id} value={cat.id}>
                        {cat.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <Input
                type="text"
                inputMode="decimal"
                value={row.amountExpr}
                onChange={(e) => updateRow(row.key, { amountExpr: e.target.value })}
                placeholder="0.00"
                aria-label={`${t.transactions.split.amountPlaceholder} ${idx + 1}`}
                className="h-9 w-28 shrink-0 bg-[var(--strata-bg-elevated)] text-right text-xs font-semibold tabular-nums"
              />

              {rows.length > 2 ? (
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  onClick={() => removeRow(row.key)}
                  aria-label={t.transactions.split.removeRow}
                  className="h-9 w-9 shrink-0 text-[var(--strata-text-muted)] hover:text-[var(--strata-money-expense)]"
                >
                  <Trash2 className="h-3.5 w-3.5" strokeWidth={1.75} aria-hidden="true" />
                </Button>
              ) : null}
            </div>

            <Input
              type="text"
              value={row.comment}
              onChange={(e) => updateRow(row.key, { comment: e.target.value })}
              placeholder={t.transactions.split.notePlaceholder}
              maxLength={500}
              className="h-8 bg-[var(--strata-bg-elevated)] text-xs"
            />
          </div>
        ))}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 pt-0.5">
        <div className="flex flex-wrap items-center gap-2">
          {rows.length < 20 ? (
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={addRow}
              className="h-8 px-2.5 text-xs"
            >
              <Plus className="h-3.5 w-3.5" strokeWidth={2} aria-hidden="true" />
              {t.transactions.split.addRow}
            </Button>
          ) : null}

          {summary.remainderMinor !== null && summary.remainderMinor > 0 ? (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={fillRemainder}
              className="h-8 px-2.5 text-xs"
            >
              {t.transactions.split.fillRemainder}
            </Button>
          ) : null}
        </div>

        <div
          className={cn(
            "text-xs font-semibold",
            summary.matched
              ? "text-[var(--strata-money-income)]"
              : summary.remainderMinor !== null && summary.remainderMinor < 0
                ? "text-[var(--strata-money-expense)]"
                : "text-[var(--strata-radar-warn)]"
          )}
        >
          {summary.matched ? (
            t.transactions.split.matched
          ) : summary.remainderMinor !== null && summary.remainderMinor < 0 ? (
            <>
              {t.transactions.split.overBy}{" "}
              <AmountText minor={Math.abs(summary.remainderMinor)} currency={currency} />
            </>
          ) : summary.remainderMinor !== null ? (
            <>
              {t.transactions.split.remaining}{" "}
              <AmountText minor={summary.remainderMinor} currency={currency} />
            </>
          ) : (
            t.transactions.split.enterTotal
          )}
        </div>
      </div>
    </div>
  );
}
