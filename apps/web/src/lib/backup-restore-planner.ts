import {
  SYNC_ENTITY_ORDER,
  type BackupConflictStrategy,
  type BackupEntitySummary,
  type ExportJsonResponse,
  type ExportProfileSnapshot,
  type ImportBackupResponse,
  type SyncEntityName,
} from "@strata/api-contract";

export const MAX_BACKUP_RECORDS = 25000;

type GenericRow = Record<string, unknown> & {
  id: string;
  user_id?: string;
  created_at?: string;
  updated_at?: string;
  deleted_at?: string | null;
};

export type ExistingBackupSnapshot = {
  profile: ExportProfileSnapshot | null;
} & Record<SyncEntityName, GenericRow[]>;

export interface BackupRestoreRpcPayload {
  clear_existing_default: boolean;
  incoming_default_account_id: string | null;
  profile: Partial<ExportProfileSnapshot> | null;
  accounts: GenericRow[];
  savings_rules: GenericRow[];
  categories: GenericRow[];
  goals: GenericRow[];
  debts: GenericRow[];
  recurring_payments: GenericRow[];
  goal_transfers: GenericRow[];
  recurring_payment_marks: GenericRow[];
  transactions: GenericRow[];
  transaction_splits: GenericRow[];
}

export interface BackupRestorePlan {
  preview: ImportBackupResponse;
  rpcPayload: BackupRestoreRpcPayload;
}

const IGNORED_DIFF_KEYS = new Set(["user_id", "created_at", "updated_at"]);

function emptyEntitySummary(inBackup = 0): BackupEntitySummary {
  return {
    in_backup: inBackup,
    to_create: 0,
    to_update: 0,
    unchanged: 0,
    conflicts_skipped: 0,
    duplicates_skipped: 0,
  };
}

function stableStringify(value: unknown): string {
  if (value === null || value === undefined) return "null";
  if (typeof value === "number") {
    return Number.isFinite(value) ? String(value) : "null";
  }
  if (typeof value === "boolean" || typeof value === "string") {
    return JSON.stringify(value);
  }
  if (Array.isArray(value)) {
    return `[${value.map((item) => stableStringify(item)).join(",")}]`;
  }
  if (typeof value === "object") {
    const entries = Object.entries(value as Record<string, unknown>)
      .filter(([, v]) => v !== undefined)
      .sort(([a], [b]) => a.localeCompare(b));
    return `{${entries.map(([k, v]) => `${JSON.stringify(k)}:${stableStringify(v)}`).join(",")}}`;
  }
  return JSON.stringify(String(value));
}

function normalizeDateField(val: unknown): unknown {
  if (typeof val !== "string" || val.length === 0) return val ?? null;
  const ms = Date.parse(val);
  if (!Number.isNaN(ms) && val.includes("T")) {
    return new Date(ms).toISOString();
  }
  return val;
}

function normalizeForDiff(entity: SyncEntityName, row: Record<string, unknown>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(row)) {
    if (IGNORED_DIFF_KEYS.has(key)) continue;
    if (key === "deleted_at" || key === "occurred_at" || key === "marked_at") {
      out[key] = normalizeDateField(value);
    } else if (entity === "savings_rules" && (key === "base_rate" || key === "promo_rate")) {
      out[key] = Number(value ?? 0);
    } else {
      out[key] = value === undefined ? null : value;
    }
  }
  return out;
}

function rowsMatch(
  entity: SyncEntityName,
  incoming: Record<string, unknown>,
  existing: Record<string, unknown>
): boolean {
  const a = normalizeForDiff(entity, incoming);
  const b = normalizeForDiff(entity, existing);
  const keys = new Set([...Object.keys(a), ...Object.keys(b)]);
  for (const k of keys) {
    if (stableStringify(a[k] ?? null) !== stableStringify(b[k] ?? null)) {
      return false;
    }
  }
  return true;
}

function isIncomingNewer(incomingUpdatedAt: unknown, existingUpdatedAt: unknown): boolean {
  const inMs = typeof incomingUpdatedAt === "string" ? Date.parse(incomingUpdatedAt) : NaN;
  const exMs = typeof existingUpdatedAt === "string" ? Date.parse(existingUpdatedAt) : NaN;
  if (Number.isNaN(inMs)) return false;
  if (Number.isNaN(exMs)) return true;
  return inMs > exMs;
}

function decideExistingRowAction(
  entity: SyncEntityName,
  incoming: GenericRow,
  existing: GenericRow,
  strategy: BackupConflictStrategy
): "unchanged" | "to_update" | "conflicts_skipped" {
  if (rowsMatch(entity, incoming, existing)) return "unchanged";
  if (strategy === "overwrite_existing") return "to_update";
  if (strategy === "prefer_newer") {
    return isIncomingNewer(incoming.updated_at, existing.updated_at)
      ? "to_update"
      : "conflicts_skipped";
  }
  return "conflicts_skipped";
}

function pushUniqueWarning(warnings: string[], seen: Set<string>, msg: string) {
  if (warnings.length >= 25 || seen.has(msg)) return;
  seen.add(msg);
  warnings.push(msg);
}

function pushUniqueError(errors: string[], seen: Set<string>, msg: string) {
  if (errors.length >= 25 || seen.has(msg)) return;
  seen.add(msg);
  errors.push(msg);
}

function getBackupRows(backup: ExportJsonResponse, entity: SyncEntityName): GenericRow[] {
  return ((backup[entity] ?? []) as unknown) as GenericRow[];
}

function sanitizeOptionalFk(
  row: GenericRow,
  field: string,
  validIds: Set<string>,
  entity: SyncEntityName,
  warnings: string[],
  seenWarnings: Set<string>
): void {
  const val = row[field];
  if (typeof val === "string" && val.length > 0 && !validIds.has(val)) {
    row[field] = null;
    pushUniqueWarning(
      warnings,
      seenWarnings,
      `Missing ${field} reference in ${entity} row ${row.id}; cleared to null.`
    );
  }
}

export function planStrataBackupRestore(params: {
  backup: ExportJsonResponse;
  existing: ExistingBackupSnapshot;
  userId: string;
  conflictStrategy: BackupConflictStrategy;
  restoreProfile: boolean;
}): BackupRestorePlan {
  const { backup, existing, userId, conflictStrategy, restoreProfile } = params;
  const warnings: string[] = [];
  const errors: string[] = [];
  const seenWarnings = new Set<string>();
  const seenErrors = new Set<string>();

  const entitiesSummary = Object.fromEntries(
    SYNC_ENTITY_ORDER.map((e) => [e, emptyEntitySummary(getBackupRows(backup, e).length)])
  ) as Record<SyncEntityName, BackupEntitySummary>;

  const rpcPayload: BackupRestoreRpcPayload = {
    clear_existing_default: false,
    incoming_default_account_id: null,
    profile: null,
    accounts: [],
    savings_rules: [],
    categories: [],
    goals: [],
    debts: [],
    recurring_payments: [],
    goal_transfers: [],
    recurring_payment_marks: [],
    transactions: [],
    transaction_splits: [],
  };

  let totalInBackup = 0;
  for (const entity of SYNC_ENTITY_ORDER) {
    totalInBackup += getBackupRows(backup, entity).length;
  }

  if (totalInBackup > MAX_BACKUP_RECORDS) {
    pushUniqueError(
      errors,
      seenErrors,
      `Backup contains ${totalInBackup} records, exceeding maximum limit of ${MAX_BACKUP_RECORDS}.`
    );
  }

  // Known ID maps from existing DB
  const existingById = new Map<SyncEntityName, Map<string, GenericRow>>();
  const knownIds = new Map<SyncEntityName, Set<string>>();
  for (const entity of SYNC_ENTITY_ORDER) {
    const map = new Map<string, GenericRow>();
    const ids = new Set<string>();
    for (const row of existing[entity] ?? []) {
      map.set(row.id, row);
      ids.add(row.id);
    }
    existingById.set(entity, map);
    knownIds.set(entity, ids);
  }

  // Secondary unique-key trackers (seeded from existing DB)
  const existingActiveDefaultAccount = (existing.accounts ?? []).find(
    (a) => a.is_default === true && !a.deleted_at
  );
  let activeDefaultAccountId: string | null = existingActiveDefaultAccount?.id ?? null;

  const savingsRuleAccountToId = new Map<string, string>();
  for (const sr of existing.savings_rules ?? []) {
    if (typeof sr.account_id === "string") {
      savingsRuleAccountToId.set(sr.account_id, sr.id);
    }
  }

  const activeMarkKeyToId = new Map<string, string>();
  for (const m of existing.recurring_payment_marks ?? []) {
    if (!m.deleted_at && typeof m.recurring_payment_id === "string" && typeof m.period_key === "string") {
      activeMarkKeyToId.set(`${m.recurring_payment_id}:${m.period_key}`, m.id);
    }
  }

  const activeTxHashToId = new Map<string, string>();
  for (const tx of existing.transactions ?? []) {
    if (!tx.deleted_at && typeof tx.external_hash === "string" && tx.external_hash.length > 0) {
      activeTxHashToId.set(tx.external_hash, tx.id);
    }
  }

  const skippedTxIds = new Set<string>();

  // Pre-validate split totals for transactions in backup that have active splits
  const backupSplitsByTx = new Map<string, GenericRow[]>();
  for (const sp of getBackupRows(backup, "transaction_splits")) {
    if (sp.deleted_at) continue;
    const txId = String(sp.transaction_id ?? "");
    const list = backupSplitsByTx.get(txId) ?? [];
    list.push(sp);
    backupSplitsByTx.set(txId, list);
  }
  const backupTxById = new Map<string, GenericRow>();
  for (const tx of getBackupRows(backup, "transactions")) {
    backupTxById.set(tx.id, tx);
  }
  for (const [txId, activeSplits] of backupSplitsByTx.entries()) {
    const parentTx = backupTxById.get(txId) ?? existingById.get("transactions")?.get(txId);
    if (!parentTx) continue; // Caught as missing required FK below
    if (activeSplits.length < 2) {
      pushUniqueError(
        errors,
        seenErrors,
        `Transaction ${txId} has only ${activeSplits.length} active split row (minimum 2 required).`
      );
      continue;
    }
    const splitSum = activeSplits.reduce((acc, s) => acc + Math.trunc(Number(s.amount_minor ?? 0)), 0);
    const parentAmount = Math.trunc(Number(parentTx.amount_minor ?? 0));
    if (splitSum !== parentAmount) {
      pushUniqueError(
        errors,
        seenErrors,
        `Split total (${splitSum}) does not match transaction ${txId} amount (${parentAmount}).`
      );
    }
  }

  // Track duplicates inside the backup payload itself
  const seenInBackupByEntity = new Map<SyncEntityName, Set<string>>();
  for (const entity of SYNC_ENTITY_ORDER) {
    seenInBackupByEntity.set(entity, new Set<string>());
  }

  for (const entity of SYNC_ENTITY_ORDER) {
    const summary = entitiesSummary[entity];
    const exMap = existingById.get(entity)!;
    const validIds = knownIds.get(entity)!;
    const seenBackupIds = seenInBackupByEntity.get(entity)!;

    for (const rawRow of getBackupRows(backup, entity)) {
      if (seenBackupIds.has(rawRow.id)) {
        summary.duplicates_skipped += 1;
        pushUniqueWarning(warnings, seenWarnings, `Duplicate ID ${rawRow.id} in ${entity} skipped.`);
        continue;
      }
      seenBackupIds.add(rawRow.id);

      const candidate: GenericRow = { ...rawRow, user_id: userId };

      // Check secondary unique keys BEFORE accepting create/update
      const exRow = exMap.get(candidate.id);
      if (entity === "transactions" && !candidate.deleted_at) {
        const extHash =
          typeof candidate.external_hash === "string" && candidate.external_hash.length > 0
            ? candidate.external_hash
            : null;
        if (extHash) {
          const ownerId = activeTxHashToId.get(extHash);
          if (ownerId && ownerId !== candidate.id) {
            summary.duplicates_skipped += 1;
            skippedTxIds.add(candidate.id);
            pushUniqueWarning(
              warnings,
              seenWarnings,
              `Transaction ${candidate.id} skipped (duplicate external_hash).`
            );
            continue;
          }
        }
      }

      if (entity === "savings_rules") {
        const accId = typeof candidate.account_id === "string" ? candidate.account_id : "";
        const ownerRuleId = savingsRuleAccountToId.get(accId);
        if (ownerRuleId && ownerRuleId !== candidate.id) {
          summary.conflicts_skipped += 1;
          pushUniqueWarning(
            warnings,
            seenWarnings,
            `Savings rule for account ${accId} skipped (another rule already exists).`
          );
          continue;
        }
      }

      if (entity === "recurring_payment_marks" && !candidate.deleted_at) {
        const key = `${String(candidate.recurring_payment_id ?? "")}:${String(candidate.period_key ?? "")}`;
        const ownerMarkId = activeMarkKeyToId.get(key);
        if (ownerMarkId && ownerMarkId !== candidate.id) {
          summary.duplicates_skipped += 1;
          pushUniqueWarning(
            warnings,
            seenWarnings,
            `Recurring mark ${key} skipped (already exists with another ID).`
          );
          continue;
        }
      }

      // Skip child splits belonging to a duplicate-skipped transaction
      if (entity === "transaction_splits" && skippedTxIds.has(String(candidate.transaction_id ?? ""))) {
        summary.duplicates_skipped += 1;
        continue;
      }

      // Decide action against existing row with same ID
      let action: "to_create" | "to_update" | "unchanged" | "conflicts_skipped";
      if (exRow) {
        action = decideExistingRowAction(entity, candidate, exRow, conflictStrategy);
      } else {
        action = "to_create";
      }

      if (action === "unchanged" || action === "conflicts_skipped") {
        summary[action] += 1;
        continue;
      }

      // FK integrity checks & optional FK cleanup ONLY for rows we are going to write
      let rowBlocked = false;
      const accountIds = knownIds.get("accounts")!;
      const categoryIds = knownIds.get("categories")!;
      const goalIds = knownIds.get("goals")!;
      const debtIds = knownIds.get("debts")!;
      const recurringIds = knownIds.get("recurring_payments")!;
      const txIds = knownIds.get("transactions")!;

      switch (entity) {
        case "accounts": {
          if (candidate.is_default === true && !candidate.deleted_at) {
            if (activeDefaultAccountId && activeDefaultAccountId !== candidate.id) {
              if (conflictStrategy === "overwrite_existing") {
                rpcPayload.clear_existing_default = true;
                rpcPayload.incoming_default_account_id = candidate.id;
                activeDefaultAccountId = candidate.id;
              } else {
                candidate.is_default = false;
                pushUniqueWarning(
                  warnings,
                  seenWarnings,
                  `Primary card flag cleared on account "${String(candidate.name ?? candidate.id)}" to preserve existing default account.`
                );
              }
            } else {
              activeDefaultAccountId = candidate.id;
            }
          }
          break;
        }
        case "savings_rules": {
          if (!accountIds.has(String(candidate.account_id ?? ""))) {
            pushUniqueError(
              errors,
              seenErrors,
              `Savings rule ${candidate.id} references missing account ${String(candidate.account_id)}.`
            );
            rowBlocked = true;
          }
          sanitizeOptionalFk(candidate, "payout_account_id", accountIds, entity, warnings, seenWarnings);
          break;
        }
        case "goals": {
          sanitizeOptionalFk(candidate, "storage_account_id", accountIds, entity, warnings, seenWarnings);
          break;
        }
        case "recurring_payments": {
          sanitizeOptionalFk(candidate, "account_id", accountIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "category_id", categoryIds, entity, warnings, seenWarnings);
          break;
        }
        case "goal_transfers": {
          if (!goalIds.has(String(candidate.from_goal_id ?? "")) || !goalIds.has(String(candidate.to_goal_id ?? ""))) {
            pushUniqueError(
              errors,
              seenErrors,
              `Goal transfer ${candidate.id} references missing goal(s).`
            );
            rowBlocked = true;
          }
          break;
        }
        case "recurring_payment_marks": {
          if (!recurringIds.has(String(candidate.recurring_payment_id ?? ""))) {
            pushUniqueError(
              errors,
              seenErrors,
              `Recurring payment mark ${candidate.id} references missing recurring payment.`
            );
            rowBlocked = true;
          }
          break;
        }
        case "transactions": {
          sanitizeOptionalFk(candidate, "category_id", categoryIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "account_from_id", accountIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "account_to_id", accountIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "goal_id", goalIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "debt_id", debtIds, entity, warnings, seenWarnings);
          sanitizeOptionalFk(candidate, "recurring_payment_id", recurringIds, entity, warnings, seenWarnings);

          if (
            candidate.status === "confirmed" &&
            candidate.type === "transfer" &&
            (!candidate.account_from_id ||
              !candidate.account_to_id ||
              candidate.account_from_id === candidate.account_to_id)
          ) {
            pushUniqueError(
              errors,
              seenErrors,
              `Confirmed transfer ${candidate.id} requires two distinct valid accounts.`
            );
            rowBlocked = true;
          }
          break;
        }
        case "transaction_splits": {
          if (!txIds.has(String(candidate.transaction_id ?? ""))) {
            pushUniqueError(
              errors,
              seenErrors,
              `Split ${candidate.id} references missing transaction ${String(candidate.transaction_id)}.`
            );
            rowBlocked = true;
          }
          sanitizeOptionalFk(candidate, "category_id", categoryIds, entity, warnings, seenWarnings);
          break;
        }
        default:
          break;
      }

      if (rowBlocked) continue;

      summary[action] += 1;
      rpcPayload[entity].push(candidate);
      validIds.add(candidate.id);

      if (entity === "transactions" && !candidate.deleted_at && typeof candidate.external_hash === "string" && candidate.external_hash.length > 0) {
        activeTxHashToId.set(candidate.external_hash, candidate.id);
      }
      if (entity === "savings_rules" && typeof candidate.account_id === "string") {
        savingsRuleAccountToId.set(candidate.account_id, candidate.id);
      }
      if (
        entity === "recurring_payment_marks" &&
        !candidate.deleted_at &&
        typeof candidate.recurring_payment_id === "string" &&
        typeof candidate.period_key === "string"
      ) {
        activeMarkKeyToId.set(`${candidate.recurring_payment_id}:${candidate.period_key}`, candidate.id);
      }
    }
  }

  // Optional non-privileged profile restore
  let profileWillUpdate = false;
  if (restoreProfile) {
    const incomingProfile = backup.profile;
    const currentProfile = existing.profile;
    const profileDiffers =
      !currentProfile ||
      currentProfile.display_name !== incomingProfile.display_name ||
      currentProfile.locale !== incomingProfile.locale ||
      currentProfile.base_currency !== incomingProfile.base_currency ||
      currentProfile.theme !== incomingProfile.theme ||
      currentProfile.accent !== incomingProfile.accent ||
      currentProfile.privacy_blur_default !== incomingProfile.privacy_blur_default ||
      stableStringify(currentProfile.wrapped_settings) !== stableStringify(incomingProfile.wrapped_settings);

    if (profileDiffers) {
      profileWillUpdate = true;
      rpcPayload.profile = {
        display_name: incomingProfile.display_name,
        locale: incomingProfile.locale,
        base_currency: incomingProfile.base_currency,
        theme: incomingProfile.theme,
        accent: incomingProfile.accent,
        privacy_blur_default: incomingProfile.privacy_blur_default,
        wrapped_settings: incomingProfile.wrapped_settings,
      };
    }
  }

  let toCreate = 0;
  let toUpdate = 0;
  let unchanged = 0;
  let conflictsSkipped = 0;
  let duplicatesSkipped = 0;
  for (const entity of SYNC_ENTITY_ORDER) {
    const s = entitiesSummary[entity];
    toCreate += s.to_create;
    toUpdate += s.to_update;
    unchanged += s.unchanged;
    conflictsSkipped += s.conflicts_skipped;
    duplicatesSkipped += s.duplicates_skipped;
  }

  return {
    preview: {
      dry_run: true,
      conflict_strategy: conflictStrategy,
      schema_version: "1.0",
      exported_at: backup.exported_at,
      can_apply: errors.length === 0,
      applied: false,
      summary: {
        total_in_backup: totalInBackup,
        to_create: toCreate,
        to_update: toUpdate,
        unchanged,
        conflicts_skipped: conflictsSkipped,
        duplicates_skipped: duplicatesSkipped,
        profile_will_update: profileWillUpdate,
      },
      entities: entitiesSummary,
      warnings,
      errors,
    },
    rpcPayload,
  };
}
