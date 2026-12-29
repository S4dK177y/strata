-- Strata v1.7.0: Receipt Multi-Category Splits (`transaction_splits`)
-- Strictly additive migration (Rule 12). Preserves all existing rows and enforces
-- owner-scoped RLS plus active-session/MFA RESTRICTIVE policy (Privacy by Design).

CREATE TABLE IF NOT EXISTS public.transaction_splits (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  transaction_id UUID NOT NULL REFERENCES public.transactions(id) ON DELETE CASCADE,
  category_id UUID REFERENCES public.categories(id) ON DELETE SET NULL,
  amount_minor BIGINT NOT NULL CHECK (amount_minor > 0),
  comment TEXT NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now()),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc', now()),
  deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_transaction_splits_user_updated
  ON public.transaction_splits (user_id, updated_at);

CREATE INDEX IF NOT EXISTS idx_transaction_splits_tx_active
  ON public.transaction_splits (transaction_id)
  WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_transaction_splits_category_id
  ON public.transaction_splits (category_id)
  WHERE category_id IS NOT NULL;

DROP TRIGGER IF EXISTS set_transaction_splits_updated_at ON public.transaction_splits;
CREATE TRIGGER set_transaction_splits_updated_at
  BEFORE UPDATE ON public.transaction_splits
  FOR EACH ROW
  EXECUTE FUNCTION public.set_updated_at();

ALTER TABLE public.transaction_splits ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS transaction_splits_select_own ON public.transaction_splits;
CREATE POLICY transaction_splits_select_own
  ON public.transaction_splits
  FOR SELECT
  TO authenticated
  USING ((SELECT auth.uid()) = user_id);

DROP POLICY IF EXISTS transaction_splits_insert_own ON public.transaction_splits;
CREATE POLICY transaction_splits_insert_own
  ON public.transaction_splits
  FOR INSERT
  TO authenticated
  WITH CHECK ((SELECT auth.uid()) = user_id);

DROP POLICY IF EXISTS transaction_splits_update_own ON public.transaction_splits;
CREATE POLICY transaction_splits_update_own
  ON public.transaction_splits
  FOR UPDATE
  TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);

DROP POLICY IF EXISTS transaction_splits_delete_own ON public.transaction_splits;
CREATE POLICY transaction_splits_delete_own
  ON public.transaction_splits
  FOR DELETE
  TO authenticated
  USING ((SELECT auth.uid()) = user_id);

DROP POLICY IF EXISTS transaction_splits_require_session_and_mfa ON public.transaction_splits;
CREATE POLICY transaction_splits_require_session_and_mfa
  ON public.transaction_splits
  AS RESTRICTIVE
  FOR ALL
  TO authenticated
  USING ((SELECT private.is_session_mfa_allowed()))
  WITH CHECK ((SELECT private.is_session_mfa_allowed()));
