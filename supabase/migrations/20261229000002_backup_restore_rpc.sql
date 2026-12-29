-- Strata v1.9.0: Transactional Restore/Import RPC for Strata JSON v1.0 Backups
-- Strictly additive migration (Rule 12). SECURITY INVOKER preserves all RLS,
-- active-session, and MFA RESTRICTIVE policies. Never trusts user_id from input.

CREATE OR REPLACE FUNCTION public.apply_strata_backup_v1(p_payload JSONB)
RETURNS JSONB
LANGUAGE plpgsql
VOLATILE
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID := (SELECT auth.uid());
  v_clear_default BOOLEAN := COALESCE((p_payload->>'clear_existing_default')::boolean, false);
  v_incoming_default_id UUID := NULLIF(p_payload->>'incoming_default_account_id', '')::uuid;
  v_now TIMESTAMPTZ := pg_catalog.now();
  v_accounts_cnt INTEGER := 0;
  v_savings_cnt INTEGER := 0;
  v_categories_cnt INTEGER := 0;
  v_goals_cnt INTEGER := 0;
  v_debts_cnt INTEGER := 0;
  v_recurring_cnt INTEGER := 0;
  v_goal_transfers_cnt INTEGER := 0;
  v_recurring_marks_cnt INTEGER := 0;
  v_tx_cnt INTEGER := 0;
  v_splits_cnt INTEGER := 0;
  v_profile_updated BOOLEAN := false;
  v_profile JSONB;
BEGIN
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED' USING ERRCODE = '42501';
  END IF;

  IF p_payload IS NULL OR pg_catalog.jsonb_typeof(p_payload) <> 'object' THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:payload must be a JSON object' USING ERRCODE = '22023';
  END IF;

  -- Serialize concurrent backup restores for the same user.
  PERFORM pg_catalog.pg_advisory_xact_lock(
    pg_catalog.hashtextextended(v_user_id::text || ':backup_restore', 0)
  );

  -- Safely release existing active default account before upserting replacement.
  IF v_clear_default AND v_incoming_default_id IS NOT NULL THEN
    UPDATE public.accounts
    SET is_default = false,
        updated_at = v_now
    WHERE user_id = v_user_id
      AND is_default = true
      AND deleted_at IS NULL
      AND id <> v_incoming_default_id;
  END IF;

  -- 1) accounts
  INSERT INTO public.accounts (
    id, user_id, name, type, currency, initial_balance_minor, credit_limit_minor,
    bank_name, last4_digits, is_active, is_default,
    credit_payment_due_day, credit_grace_end_date, credit_min_payment_minor,
    sort_order, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.name, r.type, r.currency,
    COALESCE(r.initial_balance_minor, 0),
    COALESCE(r.credit_limit_minor, 0),
    r.bank_name, r.last4_digits,
    COALESCE(r.is_active, true),
    COALESCE(r.is_default, false),
    r.credit_payment_due_day, r.credit_grace_end_date, r.credit_min_payment_minor,
    COALESCE(r.sort_order, 0),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'accounts', '[]'::jsonb)) AS r(
    id UUID,
    name TEXT,
    type TEXT,
    currency TEXT,
    initial_balance_minor BIGINT,
    credit_limit_minor BIGINT,
    bank_name TEXT,
    last4_digits TEXT,
    is_active BOOLEAN,
    is_default BOOLEAN,
    credit_payment_due_day SMALLINT,
    credit_grace_end_date DATE,
    credit_min_payment_minor BIGINT,
    sort_order INTEGER,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    type = EXCLUDED.type,
    currency = EXCLUDED.currency,
    initial_balance_minor = EXCLUDED.initial_balance_minor,
    credit_limit_minor = EXCLUDED.credit_limit_minor,
    bank_name = EXCLUDED.bank_name,
    last4_digits = EXCLUDED.last4_digits,
    is_active = EXCLUDED.is_active,
    is_default = EXCLUDED.is_default,
    credit_payment_due_day = EXCLUDED.credit_payment_due_day,
    credit_grace_end_date = EXCLUDED.credit_grace_end_date,
    credit_min_payment_minor = EXCLUDED.credit_min_payment_minor,
    sort_order = EXCLUDED.sort_order,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.accounts.user_id = v_user_id;
  GET DIAGNOSTICS v_accounts_cnt = ROW_COUNT;

  -- 2) savings_rules
  INSERT INTO public.savings_rules (
    id, user_id, account_id, accrual_type, base_rate, promo_rate, promo_end_date,
    capitalization, min_balance_override_minor, auto_accrual, payout_day,
    auto_accrual_mode, payout_account_id, last_accrued_period,
    created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.account_id,
    COALESCE(r.accrual_type, 'daily_balance'),
    COALESCE(r.base_rate, 0),
    COALESCE(r.promo_rate, 0),
    r.promo_end_date,
    COALESCE(r.capitalization, true),
    r.min_balance_override_minor,
    COALESCE(r.auto_accrual, false),
    COALESCE(r.payout_day, 1),
    COALESCE(r.auto_accrual_mode, 'draft'),
    r.payout_account_id,
    r.last_accrued_period,
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'savings_rules', '[]'::jsonb)) AS r(
    id UUID,
    account_id UUID,
    accrual_type TEXT,
    base_rate NUMERIC(6, 5),
    promo_rate NUMERIC(6, 5),
    promo_end_date DATE,
    capitalization BOOLEAN,
    min_balance_override_minor BIGINT,
    auto_accrual BOOLEAN,
    payout_day SMALLINT,
    auto_accrual_mode TEXT,
    payout_account_id UUID,
    last_accrued_period TEXT,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    account_id = EXCLUDED.account_id,
    accrual_type = EXCLUDED.accrual_type,
    base_rate = EXCLUDED.base_rate,
    promo_rate = EXCLUDED.promo_rate,
    promo_end_date = EXCLUDED.promo_end_date,
    capitalization = EXCLUDED.capitalization,
    min_balance_override_minor = EXCLUDED.min_balance_override_minor,
    auto_accrual = EXCLUDED.auto_accrual,
    payout_day = EXCLUDED.payout_day,
    auto_accrual_mode = EXCLUDED.auto_accrual_mode,
    payout_account_id = EXCLUDED.payout_account_id,
    last_accrued_period = EXCLUDED.last_accrued_period,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.savings_rules.user_id = v_user_id;
  GET DIAGNOSTICS v_savings_cnt = ROW_COUNT;

  -- 3) categories
  INSERT INTO public.categories (
    id, user_id, name, kind, is_passive, monthly_limit_minor,
    icon, color, hint, sort_order, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.name, r.kind,
    COALESCE(r.is_passive, false),
    r.monthly_limit_minor,
    r.icon, r.color, r.hint,
    COALESCE(r.sort_order, 0),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'categories', '[]'::jsonb)) AS r(
    id UUID,
    name TEXT,
    kind TEXT,
    is_passive BOOLEAN,
    monthly_limit_minor BIGINT,
    icon TEXT,
    color TEXT,
    hint TEXT,
    sort_order INTEGER,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    kind = EXCLUDED.kind,
    is_passive = EXCLUDED.is_passive,
    monthly_limit_minor = EXCLUDED.monthly_limit_minor,
    icon = EXCLUDED.icon,
    color = EXCLUDED.color,
    hint = EXCLUDED.hint,
    sort_order = EXCLUDED.sort_order,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.categories.user_id = v_user_id;
  GET DIAGNOSTICS v_categories_cnt = ROW_COUNT;

  -- 4) goals
  INSERT INTO public.goals (
    id, user_id, name, priority, target_amount_minor, initial_amount_minor,
    monthly_plan_minor, storage_account_id, is_archived, sort_order,
    created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.name,
    COALESCE(r.priority, 'medium'),
    r.target_amount_minor,
    COALESCE(r.initial_amount_minor, 0),
    COALESCE(r.monthly_plan_minor, 0),
    r.storage_account_id,
    COALESCE(r.is_archived, false),
    COALESCE(r.sort_order, 0),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'goals', '[]'::jsonb)) AS r(
    id UUID,
    name TEXT,
    priority TEXT,
    target_amount_minor BIGINT,
    initial_amount_minor BIGINT,
    monthly_plan_minor BIGINT,
    storage_account_id UUID,
    is_archived BOOLEAN,
    sort_order INTEGER,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    priority = EXCLUDED.priority,
    target_amount_minor = EXCLUDED.target_amount_minor,
    initial_amount_minor = EXCLUDED.initial_amount_minor,
    monthly_plan_minor = EXCLUDED.monthly_plan_minor,
    storage_account_id = EXCLUDED.storage_account_id,
    is_archived = EXCLUDED.is_archived,
    sort_order = EXCLUDED.sort_order,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.goals.user_id = v_user_id;
  GET DIAGNOSTICS v_goals_cnt = ROW_COUNT;

  -- 5) debts
  INSERT INTO public.debts (
    id, user_id, direction, counterparty, amount_minor, manual_repaid_minor,
    opened_at, due_date, comment, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.direction, r.counterparty, r.amount_minor,
    COALESCE(r.manual_repaid_minor, 0),
    r.opened_at, r.due_date,
    COALESCE(r.comment, ''),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'debts', '[]'::jsonb)) AS r(
    id UUID,
    direction TEXT,
    counterparty TEXT,
    amount_minor BIGINT,
    manual_repaid_minor BIGINT,
    opened_at DATE,
    due_date DATE,
    comment TEXT,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    direction = EXCLUDED.direction,
    counterparty = EXCLUDED.counterparty,
    amount_minor = EXCLUDED.amount_minor,
    manual_repaid_minor = EXCLUDED.manual_repaid_minor,
    opened_at = EXCLUDED.opened_at,
    due_date = EXCLUDED.due_date,
    comment = EXCLUDED.comment,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.debts.user_id = v_user_id;
  GET DIAGNOSTICS v_debts_cnt = ROW_COUNT;

  -- 6) recurring_payments
  INSERT INTO public.recurring_payments (
    id, user_id, name, category_id, account_id, amount_minor, day_of_month,
    cadence, match_keyword, is_active, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.name, r.category_id, r.account_id, r.amount_minor,
    r.day_of_month,
    COALESCE(r.cadence, 'monthly'),
    r.match_keyword,
    COALESCE(r.is_active, true),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'recurring_payments', '[]'::jsonb)) AS r(
    id UUID,
    name TEXT,
    category_id UUID,
    account_id UUID,
    amount_minor BIGINT,
    day_of_month SMALLINT,
    cadence TEXT,
    match_keyword TEXT,
    is_active BOOLEAN,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    category_id = EXCLUDED.category_id,
    account_id = EXCLUDED.account_id,
    amount_minor = EXCLUDED.amount_minor,
    day_of_month = EXCLUDED.day_of_month,
    cadence = EXCLUDED.cadence,
    match_keyword = EXCLUDED.match_keyword,
    is_active = EXCLUDED.is_active,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.recurring_payments.user_id = v_user_id;
  GET DIAGNOSTICS v_recurring_cnt = ROW_COUNT;

  -- 7) goal_transfers
  INSERT INTO public.goal_transfers (
    id, user_id, from_goal_id, to_goal_id, amount_minor, occurred_at,
    comment, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.from_goal_id, r.to_goal_id, r.amount_minor,
    r.occurred_at,
    COALESCE(r.comment, ''),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'goal_transfers', '[]'::jsonb)) AS r(
    id UUID,
    from_goal_id UUID,
    to_goal_id UUID,
    amount_minor BIGINT,
    occurred_at TIMESTAMPTZ,
    comment TEXT,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    from_goal_id = EXCLUDED.from_goal_id,
    to_goal_id = EXCLUDED.to_goal_id,
    amount_minor = EXCLUDED.amount_minor,
    occurred_at = EXCLUDED.occurred_at,
    comment = EXCLUDED.comment,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.goal_transfers.user_id = v_user_id;
  GET DIAGNOSTICS v_goal_transfers_cnt = ROW_COUNT;

  -- 8) recurring_payment_marks
  INSERT INTO public.recurring_payment_marks (
    id, user_id, recurring_payment_id, period_key, marked_at,
    created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.recurring_payment_id, r.period_key,
    COALESCE(r.marked_at, v_now),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'recurring_payment_marks', '[]'::jsonb)) AS r(
    id UUID,
    recurring_payment_id UUID,
    period_key TEXT,
    marked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    recurring_payment_id = EXCLUDED.recurring_payment_id,
    period_key = EXCLUDED.period_key,
    marked_at = EXCLUDED.marked_at,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.recurring_payment_marks.user_id = v_user_id;
  GET DIAGNOSTICS v_recurring_marks_cnt = ROW_COUNT;

  -- 9) transactions
  INSERT INTO public.transactions (
    id, user_id, occurred_at, type, amount_minor,
    category_id, account_from_id, account_to_id, goal_id, debt_id, recurring_payment_id,
    comment, status, source, external_hash, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.occurred_at, r.type, r.amount_minor,
    r.category_id, r.account_from_id, r.account_to_id, r.goal_id, r.debt_id, r.recurring_payment_id,
    COALESCE(r.comment, ''),
    COALESCE(r.status, 'confirmed'),
    COALESCE(r.source, 'web'),
    r.external_hash,
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'transactions', '[]'::jsonb)) AS r(
    id UUID,
    occurred_at TIMESTAMPTZ,
    type TEXT,
    amount_minor BIGINT,
    category_id UUID,
    account_from_id UUID,
    account_to_id UUID,
    goal_id UUID,
    debt_id UUID,
    recurring_payment_id UUID,
    comment TEXT,
    status TEXT,
    source TEXT,
    external_hash TEXT,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    occurred_at = EXCLUDED.occurred_at,
    type = EXCLUDED.type,
    amount_minor = EXCLUDED.amount_minor,
    category_id = EXCLUDED.category_id,
    account_from_id = EXCLUDED.account_from_id,
    account_to_id = EXCLUDED.account_to_id,
    goal_id = EXCLUDED.goal_id,
    debt_id = EXCLUDED.debt_id,
    recurring_payment_id = EXCLUDED.recurring_payment_id,
    comment = EXCLUDED.comment,
    status = EXCLUDED.status,
    source = EXCLUDED.source,
    external_hash = EXCLUDED.external_hash,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.transactions.user_id = v_user_id;
  GET DIAGNOSTICS v_tx_cnt = ROW_COUNT;

  -- 10) transaction_splits
  INSERT INTO public.transaction_splits (
    id, user_id, transaction_id, category_id, amount_minor,
    comment, created_at, updated_at, deleted_at
  )
  SELECT
    r.id, v_user_id, r.transaction_id, r.category_id, r.amount_minor,
    COALESCE(r.comment, ''),
    COALESCE(r.created_at, v_now),
    v_now,
    r.deleted_at
  FROM pg_catalog.jsonb_to_recordset(COALESCE(p_payload->'transaction_splits', '[]'::jsonb)) AS r(
    id UUID,
    transaction_id UUID,
    category_id UUID,
    amount_minor BIGINT,
    comment TEXT,
    created_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ
  )
  ON CONFLICT (id) DO UPDATE SET
    transaction_id = EXCLUDED.transaction_id,
    category_id = EXCLUDED.category_id,
    amount_minor = EXCLUDED.amount_minor,
    comment = EXCLUDED.comment,
    updated_at = v_now,
    deleted_at = EXCLUDED.deleted_at
  WHERE public.transaction_splits.user_id = v_user_id;
  GET DIAGNOSTICS v_splits_cnt = ROW_COUNT;

  -- Optional non-privileged profile preference restore
  v_profile := p_payload->'profile';
  IF v_profile IS NOT NULL AND pg_catalog.jsonb_typeof(v_profile) = 'object' THEN
    UPDATE public.profiles
    SET display_name = COALESCE(v_profile->>'display_name', display_name),
        locale = COALESCE(v_profile->>'locale', locale),
        base_currency = COALESCE(v_profile->>'base_currency', base_currency),
        theme = COALESCE(v_profile->>'theme', theme),
        accent = COALESCE(v_profile->>'accent', accent),
        privacy_blur_default = COALESCE((v_profile->>'privacy_blur_default')::boolean, privacy_blur_default),
        wrapped_settings = COALESCE(v_profile->'wrapped_settings', wrapped_settings),
        updated_at = v_now
    WHERE id = v_user_id;
    v_profile_updated := FOUND;
  END IF;

  RETURN pg_catalog.jsonb_build_object(
    'accounts', v_accounts_cnt,
    'savings_rules', v_savings_cnt,
    'categories', v_categories_cnt,
    'goals', v_goals_cnt,
    'debts', v_debts_cnt,
    'recurring_payments', v_recurring_cnt,
    'goal_transfers', v_goal_transfers_cnt,
    'recurring_payment_marks', v_recurring_marks_cnt,
    'transactions', v_tx_cnt,
    'transaction_splits', v_splits_cnt,
    'profile_updated', v_profile_updated
  );
END;
$$;

REVOKE ALL ON FUNCTION public.apply_strata_backup_v1(JSONB) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.apply_strata_backup_v1(JSONB) TO authenticated;
