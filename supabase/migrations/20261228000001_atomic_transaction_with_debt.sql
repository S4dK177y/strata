-- Strata v1.1.0: Atomic Transaction + Debt Creation RPC
-- Strictly additive, SECURITY INVOKER (preserves all RLS / session / MFA policies).

CREATE OR REPLACE FUNCTION public.create_transaction_with_debt(
  p_occurred_at TIMESTAMPTZ,
  p_type TEXT,
  p_amount_minor BIGINT,
  p_account_from_id UUID DEFAULT NULL,
  p_category_id UUID DEFAULT NULL,
  p_goal_id UUID DEFAULT NULL,
  p_recurring_payment_id UUID DEFAULT NULL,
  p_comment TEXT DEFAULT '',
  p_status TEXT DEFAULT 'confirmed',
  p_source TEXT DEFAULT 'web',
  p_external_hash TEXT DEFAULT NULL,
  p_debt_counterparty TEXT DEFAULT NULL,
  p_debt_opened_at DATE DEFAULT NULL,
  p_debt_due_date DATE DEFAULT NULL,
  p_debt_manual_repaid_minor BIGINT DEFAULT 0,
  p_debt_comment TEXT DEFAULT NULL,
  p_debt_id UUID DEFAULT NULL,
  p_transaction_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
VOLATILE
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID := (SELECT auth.uid());
  v_direction TEXT;
  v_counterparty TEXT;
  v_opened_at DATE;
  v_tx_comment TEXT;
  v_debt_comment TEXT;
  v_external_hash TEXT;
  v_debt_id UUID;
  v_tx_id UUID;
  v_existing_tx public.transactions;
  v_existing_debt public.debts;
  v_debt public.debts;
  v_tx public.transactions;
BEGIN
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED' USING ERRCODE = '42501';
  END IF;

  IF p_type IS NULL OR p_type NOT IN ('debt_given', 'debt_borrowed') THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:type must be debt_given or debt_borrowed' USING ERRCODE = '22023';
  END IF;

  IF p_amount_minor IS NULL OR p_amount_minor <= 0 THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:amount_minor must be positive' USING ERRCODE = '22023';
  END IF;

  IF p_status IS NULL OR p_status NOT IN ('confirmed', 'draft') THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:invalid status' USING ERRCODE = '22023';
  END IF;

  IF p_source IS NULL OR p_source NOT IN ('web', 'android', 'android_push') THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:invalid source' USING ERRCODE = '22023';
  END IF;

  IF p_status = 'confirmed' AND p_account_from_id IS NULL THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:confirmed transactions require account_from_id' USING ERRCODE = '22023';
  END IF;

  v_counterparty := trim(COALESCE(p_debt_counterparty, ''));
  IF v_counterparty = '' OR char_length(v_counterparty) > 120 THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:debt counterparty must be 1..120 characters' USING ERRCODE = '22023';
  END IF;

  IF p_debt_manual_repaid_minor IS NULL
     OR p_debt_manual_repaid_minor < 0
     OR p_debt_manual_repaid_minor > p_amount_minor THEN
    RAISE EXCEPTION 'VALIDATION_ERROR:manual_repaid_minor must be between 0 and amount_minor' USING ERRCODE = '22023';
  END IF;

  v_direction := CASE WHEN p_type = 'debt_given' THEN 'lent' ELSE 'borrowed' END;
  v_opened_at := COALESCE(p_debt_opened_at, (p_occurred_at AT TIME ZONE 'UTC')::date);
  v_tx_comment := trim(COALESCE(p_comment, ''));
  v_debt_comment := trim(COALESCE(p_debt_comment, v_tx_comment, ''));
  v_external_hash := NULLIF(trim(COALESCE(p_external_hash, '')), '');

  -- Serialize concurrent retries for the same client transaction UUID.
  IF p_transaction_id IS NOT NULL THEN
    PERFORM pg_catalog.pg_advisory_xact_lock(
      pg_catalog.hashtextextended(v_user_id::text || ':tx_with_debt:' || p_transaction_id::text, 0)
    );
  END IF;

  -- Idempotent replay check when both client UUIDs are provided.
  IF p_transaction_id IS NOT NULL AND p_debt_id IS NOT NULL THEN
    SELECT *
    INTO v_existing_tx
    FROM public.transactions
    WHERE id = p_transaction_id
      AND user_id = v_user_id
      AND deleted_at IS NULL;

    SELECT *
    INTO v_existing_debt
    FROM public.debts
    WHERE id = p_debt_id
      AND user_id = v_user_id
      AND deleted_at IS NULL;

    IF v_existing_tx.id IS NOT NULL AND v_existing_debt.id IS NOT NULL THEN
      IF v_existing_tx.debt_id = v_existing_debt.id
         AND v_existing_tx.type = p_type
         AND v_existing_tx.amount_minor = p_amount_minor
         AND v_existing_debt.direction = v_direction
         AND v_existing_debt.counterparty = v_counterparty THEN
        RETURN jsonb_build_object(
          'debt', to_jsonb(v_existing_debt),
          'transaction', to_jsonb(v_existing_tx),
          'created', false
        );
      ELSE
        RAISE EXCEPTION 'IDEMPOTENCY_CONFLICT' USING ERRCODE = '23505';
      END IF;
    END IF;
  END IF;

  -- Verify active owned FK references before inserting anything.
  IF p_account_from_id IS NOT NULL AND NOT EXISTS (
    SELECT 1
    FROM public.accounts
    WHERE id = p_account_from_id
      AND user_id = v_user_id
      AND deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'INVALID_REFERENCE:account_from_id' USING ERRCODE = 'P0002';
  END IF;

  IF p_category_id IS NOT NULL AND NOT EXISTS (
    SELECT 1
    FROM public.categories
    WHERE id = p_category_id
      AND user_id = v_user_id
      AND deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'INVALID_REFERENCE:category_id' USING ERRCODE = 'P0002';
  END IF;

  IF p_goal_id IS NOT NULL AND NOT EXISTS (
    SELECT 1
    FROM public.goals
    WHERE id = p_goal_id
      AND user_id = v_user_id
      AND deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'INVALID_REFERENCE:goal_id' USING ERRCODE = 'P0002';
  END IF;

  IF p_recurring_payment_id IS NOT NULL AND NOT EXISTS (
    SELECT 1
    FROM public.recurring_payments
    WHERE id = p_recurring_payment_id
      AND user_id = v_user_id
      AND deleted_at IS NULL
  ) THEN
    RAISE EXCEPTION 'INVALID_REFERENCE:recurring_payment_id' USING ERRCODE = 'P0002';
  END IF;

  v_debt_id := COALESCE(p_debt_id, gen_random_uuid());
  v_tx_id := COALESCE(p_transaction_id, gen_random_uuid());

  INSERT INTO public.debts (
    id,
    user_id,
    direction,
    counterparty,
    amount_minor,
    manual_repaid_minor,
    opened_at,
    due_date,
    comment
  )
  VALUES (
    v_debt_id,
    v_user_id,
    v_direction,
    v_counterparty,
    p_amount_minor,
    p_debt_manual_repaid_minor,
    v_opened_at,
    p_debt_due_date,
    v_debt_comment
  )
  RETURNING * INTO v_debt;

  INSERT INTO public.transactions (
    id,
    user_id,
    occurred_at,
    type,
    amount_minor,
    category_id,
    account_from_id,
    account_to_id,
    goal_id,
    debt_id,
    recurring_payment_id,
    comment,
    status,
    source,
    external_hash
  )
  VALUES (
    v_tx_id,
    v_user_id,
    p_occurred_at,
    p_type,
    p_amount_minor,
    p_category_id,
    p_account_from_id,
    NULL,
    p_goal_id,
    v_debt.id,
    p_recurring_payment_id,
    v_tx_comment,
    p_status,
    p_source,
    v_external_hash
  )
  RETURNING * INTO v_tx;

  RETURN jsonb_build_object(
    'debt', to_jsonb(v_debt),
    'transaction', to_jsonb(v_tx),
    'created', true
  );
END;
$$;

REVOKE ALL ON FUNCTION public.create_transaction_with_debt(
  TIMESTAMPTZ, TEXT, BIGINT, UUID, UUID, UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT, DATE, DATE, BIGINT, TEXT, UUID, UUID
) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.create_transaction_with_debt(
  TIMESTAMPTZ, TEXT, BIGINT, UUID, UUID, UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT, DATE, DATE, BIGINT, TEXT, UUID, UUID
) TO authenticated;
