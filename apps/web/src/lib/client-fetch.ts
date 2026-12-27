import type { Transaction } from "@strata/api-contract";

export function apiFetch(
  input: RequestInfo | URL,
  init?: RequestInit
): Promise<Response> {
  return fetch(input, {
    ...init,
    cache: "no-store",
  });
}

export async function fetchAllConfirmedTransactions(): Promise<Transaction[] | null> {
  const all: Transaction[] = [];
  const limit = 200;

  for (let page = 0; page < 25; page += 1) {
    const offset = page * limit;
    const res = await apiFetch(
      `/api/v1/transactions?status=confirmed&limit=${limit}&offset=${offset}`
    );
    if (!res.ok) {
      return page === 0 ? null : all;
    }
    const json = (await res.json()) as {
      transactions: Transaction[];
      has_more: boolean;
    };
    all.push(...json.transactions);
    if (!json.has_more) break;
  }

  return all;
}

export async function fetchAllTransactions(): Promise<Transaction[] | null> {
  const all: Transaction[] = [];
  const limit = 200;

  for (let page = 0; page < 25; page += 1) {
    const offset = page * limit;
    const res = await apiFetch(`/api/v1/transactions?limit=${limit}&offset=${offset}`);
    if (!res.ok) {
      return page === 0 ? null : all;
    }
    const json = (await res.json()) as {
      transactions: Transaction[];
      has_more: boolean;
    };
    all.push(...json.transactions);
    if (!json.has_more) break;
  }

  return all;
}
