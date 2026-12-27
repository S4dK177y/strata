import type { Account, AccountType } from "@strata/api-contract";

const ACCOUNT_TYPE_DEFAULT_PRIORITY: Record<AccountType, number> = {
  debit: 0,
  cash: 1,
  credit: 2,
  savings: 3,
  deposit: 4,
};

function compareSortOrderAndCreatedAt(a: Account, b: Account): number {
  if (a.sort_order !== b.sort_order) {
    return a.sort_order - b.sort_order;
  }
  const aTime = Date.parse(a.created_at);
  const bTime = Date.parse(b.created_at);
  if (!Number.isNaN(aTime) && !Number.isNaN(bTime) && aTime !== bTime) {
    return aTime - bTime;
  }
  return a.id.localeCompare(b.id);
}

/**
 * Strictly orders accounts for dropdown selectors:
 * 1) Primary card (`is_default === true`) first
 * 2) Then `sort_order ASC`
 * 3) Then `created_at ASC`
 */
export function sortAccountsForSelector(accounts: Account[]): Account[] {
  return [...accounts].sort((a, b) => {
    if (a.is_default !== b.is_default) {
      return a.is_default ? -1 : 1;
    }
    return compareSortOrderAndCreatedAt(a, b);
  });
}

/**
 * Smart default account selection priority:
 * 1) Active account with `is_default === true`
 * 2) First active `debit` account by `sort_order ASC, created_at ASC`
 * 3) First active `cash` account by `sort_order ASC, created_at ASC`
 * 4) First active `credit` / `savings` / `deposit` account by `sort_order ASC, created_at ASC`
 */
export function pickDefaultAccount(accounts: Account[]): Account | null {
  const active = accounts.filter((a) => !a.deleted_at && a.is_active);
  if (active.length === 0) return null;

  const explicitDefault = active
    .filter((a) => a.is_default)
    .sort(compareSortOrderAndCreatedAt)[0];
  if (explicitDefault) return explicitDefault;

  return [...active].sort((a, b) => {
    const typeDiff =
      ACCOUNT_TYPE_DEFAULT_PRIORITY[a.type] - ACCOUNT_TYPE_DEFAULT_PRIORITY[b.type];
    if (typeDiff !== 0) return typeDiff;
    return compareSortOrderAndCreatedAt(a, b);
  })[0] ?? null;
}

export function pickDefaultAccountId(accounts: Account[]): string {
  return pickDefaultAccount(accounts)?.id ?? "";
}
