-- Strata Stage 2.5 (PR 8.5): Strictly additive schema updates
-- 1) Account primary/default card flag & optional credit card payment metadata
-- 2) Savings rules automatic idempotent interest accrual configuration

ALTER TABLE public.accounts
  ADD COLUMN IF NOT EXISTS is_default BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS credit_payment_due_day SMALLINT NULL
    CHECK (credit_payment_due_day IS NULL OR (credit_payment_due_day >= 1 AND credit_payment_due_day <= 31)),
  ADD COLUMN IF NOT EXISTS credit_grace_end_date DATE NULL,
  ADD COLUMN IF NOT EXISTS credit_min_payment_minor BIGINT NULL
    CHECK (credit_min_payment_minor IS NULL OR credit_min_payment_minor >= 0);

-- At most one active primary account per user
CREATE UNIQUE INDEX IF NOT EXISTS uq_accounts_user_default_active
  ON public.accounts (user_id)
  WHERE is_default = true AND deleted_at IS NULL;

ALTER TABLE public.savings_rules
  ADD COLUMN IF NOT EXISTS auto_accrual BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS payout_day SMALLINT NOT NULL DEFAULT 1
    CHECK (payout_day >= 1 AND payout_day <= 31),
  ADD COLUMN IF NOT EXISTS auto_accrual_mode TEXT NOT NULL DEFAULT 'draft'
    CHECK (auto_accrual_mode IN ('draft', 'confirmed')),
  ADD COLUMN IF NOT EXISTS payout_account_id UUID NULL
    REFERENCES public.accounts(id) ON DELETE SET NULL,
  ADD COLUMN IF NOT EXISTS last_accrued_period TEXT NULL
    CHECK (last_accrued_period IS NULL OR last_accrued_period ~ '^\d{4}-\d{2}$');

-- Covering FK index for payout_account_id
CREATE INDEX IF NOT EXISTS idx_savings_rules_payout_account_id
  ON public.savings_rules (payout_account_id)
  WHERE payout_account_id IS NOT NULL;
