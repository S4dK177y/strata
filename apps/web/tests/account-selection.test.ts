import { describe, expect, it } from "vitest";
import type { Account } from "@strata/api-contract";
import {
  pickDefaultAccount,
  pickDefaultAccountId,
  sortAccountsForSelector,
} from "../src/lib/account-selection";

function makeAccount(overrides: Partial<Account> & Pick<Account, "id" | "name" | "type">): Account {
  return {
    user_id: "00000000-0000-4000-8000-000000000001",
    currency: "RUB",
    initial_balance_minor: 0,
    credit_limit_minor: 0,
    credit_payment_due_day: null,
    credit_grace_end_date: null,
    credit_min_payment_minor: null,
    bank_name: null,
    last4_digits: null,
    is_active: true,
    is_default: false,
    sort_order: 0,
    created_at: "2026-01-01T00:00:00.000Z",
    updated_at: "2026-01-01T00:00:00.000Z",
    deleted_at: null,
    ...overrides,
  };
}

describe("account-selection", () => {
  it("picks debit over credit when neither is_default even if credit has sort_order = 0", () => {
    const credit = makeAccount({ id: "credit-1", name: "Credit", type: "credit", sort_order: 0 });
    const debit = makeAccount({ id: "debit-1", name: "Debit", type: "debit", sort_order: 1 });

    expect(pickDefaultAccountId([credit, debit])).toBe("debit-1");
  });

  it("picks cash before credit/savings/deposit when there is no debit account", () => {
    const credit = makeAccount({ id: "credit-1", name: "Credit", type: "credit", sort_order: 0 });
    const savings = makeAccount({ id: "sav-1", name: "Savings", type: "savings", sort_order: 1 });
    const cash = makeAccount({ id: "cash-1", name: "Cash", type: "cash", sort_order: 5 });

    expect(pickDefaultAccountId([credit, savings, cash])).toBe("cash-1");
  });

  it("falls back to credit/savings/deposit in type and sort_order when no debit or cash exists", () => {
    const deposit = makeAccount({ id: "dep-1", name: "Deposit", type: "deposit", sort_order: 0 });
    const savings = makeAccount({ id: "sav-1", name: "Savings", type: "savings", sort_order: 1 });
    const credit = makeAccount({ id: "credit-1", name: "Credit", type: "credit", sort_order: 2 });

    expect(pickDefaultAccountId([deposit, savings, credit])).toBe("credit-1");
    expect(pickDefaultAccountId([deposit, savings])).toBe("sav-1");
  });

  it("always prefers active is_default account over debit and cash", () => {
    const debit = makeAccount({ id: "debit-1", name: "Debit", type: "debit", sort_order: 0 });
    const creditDefault = makeAccount({
      id: "credit-1",
      name: "Credit Primary",
      type: "credit",
      sort_order: 5,
      is_default: true,
    });

    expect(pickDefaultAccountId([debit, creditDefault])).toBe("credit-1");
  });

  it("ignores inactive or soft-deleted is_default accounts", () => {
    const deletedDefault = makeAccount({
      id: "debit-del",
      name: "Deleted Primary",
      type: "debit",
      is_default: true,
      deleted_at: "2026-02-01T00:00:00.000Z",
    });
    const archivedDefault = makeAccount({
      id: "debit-arch",
      name: "Archived Primary",
      type: "debit",
      is_default: true,
      is_active: false,
    });
    const cash = makeAccount({ id: "cash-1", name: "Cash", type: "cash", sort_order: 2 });

    expect(pickDefaultAccount([deletedDefault, archivedDefault, cash])?.id).toBe("cash-1");
    expect(pickDefaultAccount([deletedDefault, archivedDefault])).toBeNull();
  });

  it("sortAccountsForSelector places is_default first, then sort_order ASC, then created_at ASC", () => {
    const a1 = makeAccount({
      id: "a1",
      name: "Later Debit",
      type: "debit",
      sort_order: 2,
      created_at: "2026-01-01T00:00:00.000Z",
    });
    const a2 = makeAccount({
      id: "a2",
      name: "First Credit",
      type: "credit",
      sort_order: 0,
      created_at: "2026-01-02T00:00:00.000Z",
    });
    const a3 = makeAccount({
      id: "a3",
      name: "Primary Card",
      type: "debit",
      sort_order: 10,
      is_default: true,
      created_at: "2026-01-03T00:00:00.000Z",
    });
    const a4 = makeAccount({
      id: "a4",
      name: "Earlier Credit",
      type: "credit",
      sort_order: 0,
      created_at: "2026-01-01T00:00:00.000Z",
    });

    expect(sortAccountsForSelector([a1, a2, a3, a4]).map((a) => a.id)).toEqual([
      "a3",
      "a4",
      "a2",
      "a1",
    ]);
  });
});
