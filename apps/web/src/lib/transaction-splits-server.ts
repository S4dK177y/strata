import type { Transaction, TransactionSplit } from "@strata/api-contract";
import type { Database } from "@/lib/supabase/database.types";
import type { AppSupabaseClient } from "@/lib/supabase/server";

export type TransactionSplitRow = Database["public"]["Tables"]["transaction_splits"]["Row"];

const ID_CHUNK_SIZE = 200;

export function serializeTransactionSplitRow(row: TransactionSplitRow): TransactionSplit {
  return {
    id: row.id,
    user_id: row.user_id,
    transaction_id: row.transaction_id,
    category_id: row.category_id,
    amount_minor: Number(row.amount_minor),
    comment: row.comment,
    created_at: row.created_at,
    updated_at: row.updated_at,
    deleted_at: row.deleted_at,
  };
}

export async function attachSplitsToTransactions(
  supabase: AppSupabaseClient,
  userId: string,
  transactions: Transaction[]
): Promise<Transaction[]> {
  if (transactions.length === 0) return transactions;

  const byTxId = new Map<string, TransactionSplit[]>();
  const txIds = transactions.map((tx) => tx.id);

  if (txIds.length > ID_CHUNK_SIZE) {
    const { data, error } = await supabase
      .from("transaction_splits")
      .select("*")
      .eq("user_id", userId)
      .is("deleted_at", null)
      .order("created_at", { ascending: true })
      .order("id", { ascending: true });

    if (error || !data) return transactions;
    for (const row of data) {
      const split = serializeTransactionSplitRow(row);
      const list = byTxId.get(split.transaction_id);
      if (list) list.push(split);
      else byTxId.set(split.transaction_id, [split]);
    }
  } else {
    const { data, error } = await supabase
      .from("transaction_splits")
      .select("*")
      .eq("user_id", userId)
      .in("transaction_id", txIds)
      .is("deleted_at", null)
      .order("created_at", { ascending: true })
      .order("id", { ascending: true });

    if (error || !data) return transactions;
    for (const row of data) {
      const split = serializeTransactionSplitRow(row);
      const list = byTxId.get(split.transaction_id);
      if (list) list.push(split);
      else byTxId.set(split.transaction_id, [split]);
    }
  }

  return transactions.map((tx) => {
    const splits = byTxId.get(tx.id);
    return splits && splits.length > 0 ? { ...tx, splits } : tx;
  });
}

export async function findSplitTxIdsByCategory(
  supabase: AppSupabaseClient,
  userId: string,
  categoryId: string
): Promise<string[]> {
  const { data, error } = await supabase
    .from("transaction_splits")
    .select("transaction_id")
    .eq("user_id", userId)
    .eq("category_id", categoryId)
    .is("deleted_at", null);

  if (error || !data) return [];
  return Array.from(new Set(data.map((r) => r.transaction_id)));
}

export async function findSplitTxIdsBySearch(
  supabase: AppSupabaseClient,
  userId: string,
  escapedIlikePattern: string
): Promise<string[]> {
  const { data, error } = await supabase
    .from("transaction_splits")
    .select("transaction_id")
    .eq("user_id", userId)
    .is("deleted_at", null)
    .ilike("comment", `%${escapedIlikePattern}%`);

  if (error || !data) return [];
  return Array.from(new Set(data.map((r) => r.transaction_id)));
}
