import { describe, expect, it } from "vitest";
import {
  AccentPaletteSchema,
  AccountCreateRequestSchema,
  AccountReorderRequestSchema,
  ActiveSessionSchema,
  AdminTelemetryResponseSchema,
  CategoryCreateRequestSchema,
  CreateInviteCodeRequestSchema,
  DebtCreateRequestSchema,
  DebtUpdateRequestSchema,
  DeleteAccountRequestSchema,
  ExportCsvQuerySchema,
  ExportJsonResponseSchema,
  ExchangeRatesResponseSchema,
  ExchangeRatesSettingsSchema,
  GoalCreateRequestSchema,
  GoalTransferCreateRequestSchema,
  GoalUpdateRequestSchema,
  HealthResponseSchema,
  InviteCodeSchema,
  MeResponseSchema,
  OnboardingCompleteRequestSchema,
  ProfileUpdateRequestSchema,
  RecurringPaymentCreateRequestSchema,
  RecurringPaymentMarkRequestSchema,
  RedeemInviteRequestSchema,
  SavingsAccrualRunRequestSchema,
  SavingsRuleCreateRequestSchema,
  SavingsRuleUpdateRequestSchema,
  SessionListResponseSchema,
  SyncPullResponseSchema,
  SyncPushRequestSchema,
  TransactionCreateRequestSchema,
  TransactionSourceSchema,
  TransactionTypeSchema,
  TransactionsListQuerySchema,
  UpdateFeatureFlagRequestSchema,
  UpdateInviteCodeRequestSchema,
  VerifyPasswordRequestSchema,
} from "../src/index";

const UUID_1 = "11111111-1111-4111-8111-111111111111";
const UUID_2 = "22222222-2222-4222-8222-222222222222";
const UUID_3 = "33333333-3333-4333-8333-333333333333";

describe("@strata/api-contract", () => {
  it("supports all 11 transaction types and excludes CSV/XLSX import sources", () => {
    expect(TransactionTypeSchema.options).toHaveLength(11);
    expect(TransactionSourceSchema.options).toEqual(["web", "android", "android_push"]);
    expect(TransactionSourceSchema.safeParse("import_csv").success).toBe(false);
    expect(TransactionSourceSchema.safeParse("import_xlsx").success).toBe(false);
  });

  it("validates HealthResponseSchema with optional db status", () => {
    const parsed = HealthResponseSchema.parse({
      status: "ok",
      app: "strata",
      version: "0.1.0",
      timestamp: "2026-11-26T04:30:00+00:00",
      db: "ok",
    });

    expect(parsed.db).toBe("ok");
  });

  it("enforces strictly positive integer minor units on transactions in SyncPushRequestSchema", () => {
    const valid = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transactions",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-11-26T04:30:00Z",
          payload: {
            occurred_at: "2026-11-26T04:29:00Z",
            type: "expense",
            amount_minor: 15000,
            account_from_id: UUID_2,
            source: "web",
          },
        },
        {
          entity: "accounts",
          operation: "delete",
          id: UUID_3,
          updated_at: "2026-11-26T04:31:00Z",
        },
      ],
    });
    expect(valid.success).toBe(true);

    const zeroAmount = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transactions",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-11-26T04:30:00Z",
          payload: {
            occurred_at: "2026-11-26T04:29:00Z",
            type: "expense",
            amount_minor: 0,
          },
        },
      ],
    });
    expect(zeroAmount.success).toBe(false);

    const floatAmount = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transactions",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-11-26T04:30:00Z",
          payload: {
            occurred_at: "2026-11-26T04:29:00Z",
            type: "expense",
            amount_minor: 150.5,
          },
        },
      ],
    });
    expect(floatAmount.success).toBe(false);
  });

  it("rejects confirmed transfers with identical or missing accounts", () => {
    const sameAccount = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transactions",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-11-26T04:30:00Z",
          payload: {
            occurred_at: "2026-11-26T04:29:00Z",
            type: "transfer",
            amount_minor: 50000,
            account_from_id: UUID_2,
            account_to_id: UUID_2,
            status: "confirmed",
          },
        },
      ],
    });
    expect(sameAccount.success).toBe(false);

    const draftTransferWithoutAccounts = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "transactions",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-11-26T04:30:00Z",
          payload: {
            occurred_at: "2026-11-26T04:29:00Z",
            type: "transfer",
            amount_minor: 50000,
            status: "draft",
            source: "android_push",
          },
        },
      ],
    });
    expect(draftTransferWithoutAccounts.success).toBe(true);
  });

  it("validates SyncPullResponseSchema bundle shape", () => {
    const parsed = SyncPullResponseSchema.parse({
      server_time: "2026-11-26T04:30:00Z",
      since: null,
      has_more: false,
      changes: {
        accounts: [],
        savings_rules: [],
        categories: [],
        goals: [],
        goal_transfers: [],
        recurring_payments: [],
        recurring_payment_marks: [],
        debts: [],
        transactions: [],
      },
    });
    expect(parsed.has_more).toBe(false);
  });

  it("validates ProfileUpdateRequestSchema, RedeemInviteRequestSchema, and OnboardingCompleteRequestSchema", () => {
    expect(ProfileUpdateRequestSchema.safeParse({}).success).toBe(false);
    expect(
      ProfileUpdateRequestSchema.safeParse({
        theme: "dark",
        locale: "en",
        privacy_blur_default: true,
      }).success
    ).toBe(true);

    expect(RedeemInviteRequestSchema.safeParse({ code: " ab " }).success).toBe(false);
    const inviteParsed = RedeemInviteRequestSchema.parse({ code: "  STRATA-2026  " });
    expect(inviteParsed.code).toBe("STRATA-2026");

    const onboardingValid = OnboardingCompleteRequestSchema.safeParse({
      display_name: "Alex",
      locale: "ru",
      base_currency: "RUB",
      theme: "system",
      privacy_blur_default: false,
      accounts: [
        {
          name: "Main Debit",
          type: "debit",
          currency: "RUB",
          initial_balance_minor: 500000,
        },
      ],
      categories: [
        {
          name: "Groceries",
          kind: "expense",
          is_passive: false,
        },
      ],
    });
    expect(onboardingValid.success).toBe(true);

    const onboardingFloat = OnboardingCompleteRequestSchema.safeParse({
      locale: "en",
      base_currency: "USD",
      theme: "dark",
      accounts: [
        {
          name: "Checking",
          type: "debit",
          currency: "USD",
          initial_balance_minor: 12.34,
        },
      ],
    });
    expect(onboardingFloat.success).toBe(false);
  });

  it("validates PR 4 Account, Category, and Transaction CRUD schemas & domain invariants", () => {
    expect(
      AccountCreateRequestSchema.safeParse({
        name: "Credit Card",
        type: "credit",
        currency: "RUB",
        initial_balance_minor: -1500000,
        credit_limit_minor: 10000000,
      }).success
    ).toBe(true);

    expect(
      CategoryCreateRequestSchema.safeParse({
        name: "Invalid Expense",
        kind: "expense",
        is_passive: true,
      }).success
    ).toBe(false);

    expect(
      CategoryCreateRequestSchema.safeParse({
        name: "Cashback",
        kind: "income",
        is_passive: true,
      }).success
    ).toBe(true);

    expect(
      TransactionCreateRequestSchema.safeParse({
        occurred_at: "2026-11-26T12:00:00.000Z",
        type: "expense",
        amount_minor: 50000,
        account_from_id: null,
        status: "confirmed",
      }).success
    ).toBe(false);

    expect(
      TransactionCreateRequestSchema.safeParse({
        occurred_at: "2026-11-26T12:00:00.000Z",
        type: "expense",
        amount_minor: 50000,
        account_from_id: null,
        status: "draft",
      }).success
    ).toBe(true);

    expect(
      TransactionCreateRequestSchema.safeParse({
        occurred_at: "2026-11-26T12:00:00.000Z",
        type: "expense",
        amount_minor: 50000,
        account_from_id: UUID_1,
        account_to_id: UUID_2,
        status: "confirmed",
      }).success
    ).toBe(false);

    expect(
      TransactionCreateRequestSchema.safeParse({
        occurred_at: "2026-11-26T12:00:00.000Z",
        type: "transfer",
        amount_minor: 50000,
        account_from_id: UUID_1,
        account_to_id: UUID_1,
        status: "confirmed",
      }).success
    ).toBe(false);

    expect(
      TransactionCreateRequestSchema.safeParse({
        occurred_at: "2026-11-26T12:00:00.000Z",
        type: "transfer",
        amount_minor: 50000,
        account_from_id: UUID_1,
        account_to_id: UUID_2,
        status: "confirmed",
      }).success
    ).toBe(true);
  });

  it("validates PR 5 security schemas (sessions, account deletion, MeResponse defaults)", () => {
    const session = ActiveSessionSchema.parse({
      id: UUID_1,
      is_current: true,
      device_type: "desktop",
      device_label: "Chrome · Linux",
      browser: "Chrome 131",
      os: "Linux",
      ip: "203.0.113.42",
      aal: "aal2",
      created_at: "2026-11-26T10:00:00.000Z",
      last_active_at: "2026-11-26T12:00:00.000Z",
      not_after: null,
    });
    expect(session.is_current).toBe(true);

    const sessionList = SessionListResponseSchema.parse({
      sessions: [session],
      current_session_id: UUID_1,
    });
    expect(sessionList.sessions).toHaveLength(1);

    expect(
      DeleteAccountRequestSchema.safeParse({ password: "" }).success
    ).toBe(false);
    expect(
      DeleteAccountRequestSchema.safeParse({ password: "my-secret-password" }).success
    ).toBe(true);
    expect(
      DeleteAccountRequestSchema.safeParse({
        password: "my-secret-password",
        totp_code: " 123456 ",
      }).success
    ).toBe(true);
    expect(
      DeleteAccountRequestSchema.safeParse({
        password: "my-secret-password",
        totp_code: "12ab56",
      }).success
    ).toBe(false);

    const me = MeResponseSchema.parse({
      profile: {
        id: UUID_1,
        role: "user",
        display_name: "Alex",
        locale: "ru",
        base_currency: "RUB",
        theme: "dark",
        privacy_blur_default: false,
        onboarding_completed: true,
        invite_redeemed_at: "2026-11-26T10:00:00.000Z",
        wrapped_settings: {},
        created_at: "2026-11-26T10:00:00.000Z",
        updated_at: "2026-11-26T10:00:00.000Z",
      },
      email: "alex@example.com",
      invite_required: false,
    });
    expect(me.aal).toBe("aal1");
    expect(me.mfa_enabled).toBe(false);
    expect(me.mfa_required).toBe(false);
    expect(me.profile.accent).toBe("emerald");

    expect(AccentPaletteSchema.options).toEqual([
      "emerald",
      "ocean",
      "amethyst",
      "sunset",
      "graphite",
    ]);
    expect(ProfileUpdateRequestSchema.safeParse({ accent: "ocean" }).success).toBe(true);
    expect(ProfileUpdateRequestSchema.safeParse({ accent: "neon-pink" }).success).toBe(false);
    expect(VerifyPasswordRequestSchema.safeParse({ password: "secret" }).success).toBe(true);
    expect(VerifyPasswordRequestSchema.safeParse({ password: "" }).success).toBe(false);
  });

  it("validates PR 6 tour, export, and admin schemas", () => {
    expect(
      ProfileUpdateRequestSchema.safeParse({
        tour_completed_at: "2026-11-26T20:00:00.000Z",
      }).success
    ).toBe(true);
    expect(
      ProfileUpdateRequestSchema.safeParse({
        tour_completed_at: null,
      }).success
    ).toBe(true);

    expect(
      ProfileUpdateRequestSchema.safeParse({
        dashboard_layout: ["accounts", "recent_operations", "analytics_kpis"],
      }).success
    ).toBe(true);

    expect(
      CreateInviteCodeRequestSchema.parse({
        max_uses: null,
        note: "Unlimited invite",
      })
    ).toMatchObject({
      max_uses: null,
      note: "Unlimited invite",
      is_active: true,
    });

    expect(
      CreateInviteCodeRequestSchema.parse({
        max_uses: 5,
        note: "Beta testers",
      })
    ).toMatchObject({
      max_uses: 5,
      note: "Beta testers",
      is_active: true,
    });
    expect(
      CreateInviteCodeRequestSchema.safeParse({
        code: "bad space!",
      }).success
    ).toBe(false);

    expect(UpdateInviteCodeRequestSchema.safeParse({}).success).toBe(false);
    expect(UpdateInviteCodeRequestSchema.safeParse({ is_active: false }).success).toBe(true);

    expect(UpdateFeatureFlagRequestSchema.safeParse({}).success).toBe(false);
    expect(
      UpdateFeatureFlagRequestSchema.safeParse({ enabled: true, admin_preview: false }).success
    ).toBe(true);

    const invite = InviteCodeSchema.parse({
      id: UUID_1,
      code: "STRATA-BETA-2026",
      max_uses: 10,
      used_count: 2,
      expires_at: null,
      note: null,
      is_active: true,
      created_by: UUID_2,
      created_at: "2026-11-26T10:00:00.000Z",
      updated_at: "2026-11-26T10:00:00.000Z",
    });
    expect(invite.code).toBe("STRATA-BETA-2026");

    const telemetry = AdminTelemetryResponseSchema.parse({
      telemetry: {
        total_users: 10,
        onboarded_users: 8,
        invited_users: 9,
        total_accounts: 24,
        total_transactions: 120,
        transactions_last_30d: 45,
        total_goals: 5,
        total_debts: 2,
        active_invites: 3,
        story_views_total: 12,
        generated_at: "2026-11-26T10:00:00.000Z",
      },
    });
    expect(telemetry.telemetry.total_users).toBe(10);

    expect(
      ExportCsvQuerySchema.safeParse({
        type: "expense",
        status: "confirmed",
        account_id: UUID_1,
      }).success
    ).toBe(true);

    const exportJson = ExportJsonResponseSchema.parse({
      schema_version: "1.0",
      exported_at: "2026-11-26T10:00:00.000Z",
      profile: {
        display_name: "Alex",
        locale: "ru",
        base_currency: "RUB",
        theme: "dark",
        accent: "emerald",
        privacy_blur_default: false,
        wrapped_settings: {},
      },
      accounts: [],
      savings_rules: [],
      categories: [],
      goals: [],
      goal_transfers: [],
      recurring_payments: [],
      recurring_payment_marks: [],
      debts: [],
      transactions: [],
    });
    expect(exportJson.schema_version).toBe("1.0");
  });

  it("validates PR 7 savings rules & recurring payments schemas", () => {
    expect(
      SavingsRuleCreateRequestSchema.safeParse({
        account_id: UUID_1,
        accrual_type: "daily_balance",
        base_rate: 0.1,
        promo_rate: 0.16,
        promo_end_date: null,
      }).success
    ).toBe(false);

    expect(
      SavingsRuleCreateRequestSchema.safeParse({
        account_id: UUID_1,
        accrual_type: "min_balance",
        base_rate: 0.1,
        promo_rate: 0.16,
        promo_end_date: "2026-12-31",
        capitalization: true,
        min_balance_override_minor: 500000,
      }).success
    ).toBe(true);

    expect(SavingsRuleUpdateRequestSchema.safeParse({}).success).toBe(false);
    expect(SavingsRuleUpdateRequestSchema.safeParse({ base_rate: 0.12 }).success).toBe(true);

    expect(
      RecurringPaymentCreateRequestSchema.safeParse({
        name: "Internet",
        amount_minor: 75000,
        day_of_month: 28,
        cadence: "monthly",
        match_keyword: "Rostelecom",
      }).success
    ).toBe(true);

    expect(
      RecurringPaymentCreateRequestSchema.safeParse({
        name: "Invalid Day",
        amount_minor: 75000,
        day_of_month: 32,
      }).success
    ).toBe(false);

    expect(
      RecurringPaymentMarkRequestSchema.safeParse({ period_key: "2026-11" }).success
    ).toBe(true);
    expect(
      RecurringPaymentMarkRequestSchema.safeParse({ period_key: "2026-13-01" }).success
    ).toBe(false);
  });

  it("validates PR 8 goals, goal transfers, and debts schemas", () => {
    expect(
      GoalCreateRequestSchema.safeParse({
        name: "Emergency Fund",
        priority: "high",
        target_amount_minor: 10000000,
        initial_amount_minor: 500000,
        monthly_plan_minor: 1500000,
        storage_account_id: UUID_1,
      }).success
    ).toBe(true);

    expect(
      GoalCreateRequestSchema.safeParse({
        name: "Zero target",
        target_amount_minor: 0,
      }).success
    ).toBe(false);

    expect(GoalUpdateRequestSchema.safeParse({}).success).toBe(false);
    expect(GoalUpdateRequestSchema.safeParse({ is_archived: true }).success).toBe(true);

    expect(
      GoalTransferCreateRequestSchema.safeParse({
        from_goal_id: UUID_1,
        to_goal_id: UUID_1,
        amount_minor: 10000,
      }).success
    ).toBe(false);

    expect(
      GoalTransferCreateRequestSchema.safeParse({
        from_goal_id: UUID_1,
        to_goal_id: UUID_2,
        amount_minor: 10000,
        comment: "Rebalance",
      }).success
    ).toBe(true);

    expect(
      DebtCreateRequestSchema.safeParse({
        direction: "lent",
        counterparty: "Alex",
        amount_minor: 50000,
        manual_repaid_minor: 60000,
        opened_at: "2026-11-26",
      }).success
    ).toBe(false);

    expect(
      DebtCreateRequestSchema.safeParse({
        direction: "borrowed",
        counterparty: "Mom",
        amount_minor: 1000000,
        manual_repaid_minor: 200000,
        opened_at: "2026-11-26",
        due_date: "2026-12-31",
        comment: "Car repair",
      }).success
    ).toBe(true);

    expect(DebtUpdateRequestSchema.safeParse({}).success).toBe(false);
    expect(
      DebtUpdateRequestSchema.safeParse({
        amount_minor: 50000,
        manual_repaid_minor: 60000,
      }).success
    ).toBe(false);

    expect(
      TransactionsListQuerySchema.safeParse({
        goal_id: UUID_1,
        debt_id: UUID_2,
      }).success
    ).toBe(true);
  });

  it("validates PR 8.5 account reorder, primary/credit fields, Safe-to-Spend mode, and savings auto-accrual", () => {
    expect(AccountReorderRequestSchema.safeParse({ ordered_ids: [] }).success).toBe(false);
    expect(
      AccountReorderRequestSchema.safeParse({ ordered_ids: [UUID_1, UUID_2] }).success
    ).toBe(true);

    expect(
      AccountCreateRequestSchema.safeParse({
        name: "Credit Card",
        type: "credit",
        credit_limit_minor: 5000000,
        credit_payment_due_day: 25,
        credit_grace_end_date: "2027-01-15",
        credit_min_payment_minor: 250000,
        is_default: true,
      }).success
    ).toBe(true);

    expect(
      AccountCreateRequestSchema.safeParse({
        name: "Bad Due Day",
        type: "credit",
        credit_payment_due_day: 32,
      }).success
    ).toBe(false);

    expect(
      ProfileUpdateRequestSchema.safeParse({
        wrapped_settings: { safeToSpendCreditMode: "deduct_min_payment" },
      }).success
    ).toBe(true);

    expect(
      ProfileUpdateRequestSchema.safeParse({
        wrapped_settings: { safeToSpendCreditMode: "invalid_mode" },
      }).success
    ).toBe(false);

    expect(
      SavingsRuleCreateRequestSchema.safeParse({
        account_id: UUID_1,
        base_rate: 0.12,
        auto_accrual: true,
        payout_day: 31,
        auto_accrual_mode: "confirmed",
        payout_account_id: UUID_2,
      }).success
    ).toBe(true);

    expect(
      SavingsAccrualRunRequestSchema.safeParse({
        rule_id: UUID_1,
        period_key: "2026-11",
      }).success
    ).toBe(true);

    expect(
      SavingsAccrualRunRequestSchema.safeParse({
        period_key: "2026-13",
      }).success
    ).toBe(false);
  });

  it("supports PR 8.5 fields and next_since in PR 10.0 sync schemas", () => {
    const pushDefaulted = SyncPushRequestSchema.parse({
      mutations: [
        {
          entity: "accounts",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-12-27T10:00:00Z",
          payload: {
            name: "Main Debit",
            type: "debit",
          },
        },
        {
          entity: "savings_rules",
          operation: "upsert",
          id: UUID_2,
          updated_at: "2026-12-27T10:00:00Z",
          payload: {
            account_id: UUID_1,
            base_rate: 0.14,
          },
        },
      ],
    });
    expect(pushDefaulted.mutations[0]?.operation).toBe("upsert");
    if (pushDefaulted.mutations[0]?.operation === "upsert" && pushDefaulted.mutations[0].entity === "accounts") {
      expect(pushDefaulted.mutations[0].payload.is_default).toBe(false);
      expect(pushDefaulted.mutations[0].payload.credit_payment_due_day).toBeNull();
      expect(pushDefaulted.mutations[0].payload.credit_grace_end_date).toBeNull();
      expect(pushDefaulted.mutations[0].payload.credit_min_payment_minor).toBeNull();
    }
    if (
      pushDefaulted.mutations[1]?.operation === "upsert" &&
      pushDefaulted.mutations[1].entity === "savings_rules"
    ) {
      expect(pushDefaulted.mutations[1].payload.auto_accrual).toBe(false);
      expect(pushDefaulted.mutations[1].payload.payout_day).toBe(1);
      expect(pushDefaulted.mutations[1].payload.auto_accrual_mode).toBe("draft");
      expect(pushDefaulted.mutations[1].payload.payout_account_id).toBeNull();
      expect(pushDefaulted.mutations[1].payload.last_accrued_period).toBeNull();
    }

    const pushExplicit = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "accounts",
          operation: "upsert",
          id: UUID_1,
          updated_at: "2026-12-27T10:00:00Z",
          payload: {
            name: "Credit Card",
            type: "credit",
            credit_limit_minor: 5000000,
            is_default: true,
            credit_payment_due_day: 25,
            credit_grace_end_date: "2027-02-15",
            credit_min_payment_minor: 150000,
          },
        },
        {
          entity: "savings_rules",
          operation: "upsert",
          id: UUID_2,
          updated_at: "2026-12-27T10:00:00Z",
          payload: {
            account_id: UUID_1,
            base_rate: 0.14,
            promo_rate: 0.2,
            promo_end_date: "2027-03-01",
            auto_accrual: true,
            payout_day: 28,
            auto_accrual_mode: "confirmed",
            payout_account_id: UUID_3,
            last_accrued_period: "2026-11",
          },
        },
      ],
    });
    expect(pushExplicit.success).toBe(true);

    const badPeriod = SyncPushRequestSchema.safeParse({
      mutations: [
        {
          entity: "savings_rules",
          operation: "upsert",
          id: UUID_2,
          updated_at: "2026-12-27T10:00:00Z",
          payload: {
            account_id: UUID_1,
            last_accrued_period: "2026-13",
          },
        },
      ],
    });
    expect(badPeriod.success).toBe(false);

    const pullParsed = SyncPullResponseSchema.parse({
      server_time: "2026-12-27T12:00:00.000Z",
      since: "2026-12-27T10:00:00.000Z",
      next_since: "2026-12-27T11:00:00.000Z",
      has_more: true,
      changes: {
        accounts: [],
        savings_rules: [],
        categories: [],
        goals: [],
        goal_transfers: [],
        recurring_payments: [],
        recurring_payment_marks: [],
        debts: [],
        transactions: [],
      },
    });
    expect(pullParsed.next_since).toBe("2026-12-27T11:00:00.000Z");
  });

  it("validates atomic TransactionWithDebtCreateRequestSchema invariants", async () => {
    const { TransactionWithDebtCreateRequestSchema } = await import("../src");

    const lent = TransactionWithDebtCreateRequestSchema.safeParse({
      transaction_id: UUID_1,
      debt_id: UUID_2,
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "debt_given",
      amount_minor: 50000,
      account_from_id: UUID_3,
      comment: "Заём другу",
      status: "confirmed",
      source: "web",
      debt: {
        counterparty: "Алексей",
        opened_at: "2026-12-28",
        due_date: "2027-01-15",
        manual_repaid_minor: 0,
        comment: "",
      },
    });
    expect(lent.success).toBe(true);

    const borrowedMinimal = TransactionWithDebtCreateRequestSchema.safeParse({
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "debt_borrowed",
      amount_minor: 120000,
      account_from_id: UUID_3,
      debt: {
        counterparty: "Ирина",
      },
    });
    expect(borrowedMinimal.success).toBe(true);

    const nonDebtType = TransactionWithDebtCreateRequestSchema.safeParse({
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "expense",
      amount_minor: 5000,
      account_from_id: UUID_3,
      debt: { counterparty: "Test" },
    });
    expect(nonDebtType.success).toBe(false);

    const emptyCounterparty = TransactionWithDebtCreateRequestSchema.safeParse({
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "debt_given",
      amount_minor: 5000,
      account_from_id: UUID_3,
      debt: { counterparty: "   " },
    });
    expect(emptyCounterparty.success).toBe(false);

    const manualTooHigh = TransactionWithDebtCreateRequestSchema.safeParse({
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "debt_given",
      amount_minor: 5000,
      account_from_id: UUID_3,
      debt: { counterparty: "Test", manual_repaid_minor: 5001 },
    });
    expect(manualTooHigh.success).toBe(false);

    const missingAccountConfirmed = TransactionWithDebtCreateRequestSchema.safeParse({
      occurred_at: "2026-12-28T10:00:00.000Z",
      type: "debt_given",
      amount_minor: 5000,
      status: "confirmed",
      account_from_id: null,
      debt: { counterparty: "Test" },
    });
    expect(missingAccountConfirmed.success).toBe(false);
  });

  it("validates exchange rates settings and response schemas", () => {
    const parsedSettings = ExchangeRatesSettingsSchema.safeParse({
      baseCurrency: "RUB",
      ratesMicro: { USD: 92500000, EUR: 100000000 },
      manualOverridesMicro: { USD: 90000000 },
      updatedAt: "2026-12-28T10:00:00.000Z",
      source: "open_er_api",
    });
    expect(parsedSettings.success).toBe(true);

    const invalidZeroRate = ExchangeRatesSettingsSchema.safeParse({
      baseCurrency: "RUB",
      ratesMicro: { USD: 0 },
    });
    expect(invalidZeroRate.success).toBe(false);

    const parsedResp = ExchangeRatesResponseSchema.safeParse({
      base_currency: "USD",
      rates_micro: { USD: 1000000, RUB: 92500000 },
      updated_at: "2026-12-28T10:00:00.000Z",
      source: "cache",
    });
    expect(parsedResp.success).toBe(true);
  });
});
