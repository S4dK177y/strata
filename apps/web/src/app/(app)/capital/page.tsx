import { redirect } from "next/navigation";
import type { Account, Category, SavingsRule, Transaction } from "@strata/api-contract";
import { CapitalClient } from "@/components/capital/capital-client";
import { getServerSessionGate } from "@/lib/auth/session-gate";
import { attachSplitsToTransactions } from "@/lib/transaction-splits-server";

export const dynamic = "force-dynamic";

export default async function CapitalPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const gate = await getServerSessionGate();

  if (gate.status !== "ready") {
    redirect("/login");
  }

  const resolvedParams = await searchParams;
  const initialTab =
    resolvedParams.tab === "categories" ? "categories" : "accounts";

  const now = new Date();
  const currentYear = now.getFullYear();
  const currentMonth = now.getMonth() + 1;
  const asOfDate = `${currentYear}-${String(currentMonth).padStart(2, "0")}-${String(
    now.getDate()
  ).padStart(2, "0")}`;
  const promoWarningDays =
    typeof gate.profile.wrapped_settings?.promoWarningDays === "number"
      ? gate.profile.wrapped_settings.promoWarningDays
      : 14;

  const [accountsRes, categoriesRes, txRes, rulesRes] = await Promise.all([
    gate.supabase
      .from("accounts")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("sort_order", { ascending: true })
      .order("created_at", { ascending: true }),
    gate.supabase
      .from("categories")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null)
      .order("kind", { ascending: true })
      .order("sort_order", { ascending: true }),
    gate.supabase
      .from("transactions")
      .select("*")
      .eq("user_id", gate.profile.id)
      .eq("status", "confirmed")
      .is("deleted_at", null),
    gate.supabase
      .from("savings_rules")
      .select("*")
      .eq("user_id", gate.profile.id)
      .is("deleted_at", null),
  ]);

  const accounts = (accountsRes.data ?? []) as Account[];
  const categories = (categoriesRes.data ?? []) as Category[];
  const rawTransactions = (txRes.data ?? []) as Transaction[];
  const transactions = await attachSplitsToTransactions(
    gate.supabase,
    gate.profile.id,
    rawTransactions
  );
  const savingsRules = ((rulesRes.data ?? []) as SavingsRule[]).map((r) => ({
    ...r,
    base_rate: Number(r.base_rate),
    promo_rate: Number(r.promo_rate),
  }));

  return (
    <div className="strata-page-enter">
      <CapitalClient
        baseCurrency={gate.profile.base_currency}
        exchangeRates={gate.profile.wrapped_settings?.exchangeRates ?? null}
        initialTab={initialTab}
        initialAccounts={accounts}
        initialCategories={categories}
        initialTransactions={transactions}
        initialSavingsRules={savingsRules}
        promoWarningDays={promoWarningDays}
        asOfDate={asOfDate}
        currentYear={currentYear}
        currentMonth={currentMonth}
      />
    </div>
  );
}
