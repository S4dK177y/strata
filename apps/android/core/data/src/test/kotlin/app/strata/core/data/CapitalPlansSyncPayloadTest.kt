package app.strata.core.data

import app.strata.core.database.AccountEntity
import app.strata.core.database.CategoryEntity
import app.strata.core.database.DebtEntity
import app.strata.core.database.GoalEntity
import app.strata.core.database.GoalTransferEntity
import app.strata.core.database.RecurringPaymentEntity
import app.strata.core.database.RecurringPaymentMarkEntity
import app.strata.core.database.SavingsRuleEntity
import app.strata.core.network.NetworkModule
import app.strata.core.network.SyncMutationDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapitalPlansSyncPayloadTest {
    private val wireJson = NetworkModule.provideJson()

    @Test
    fun accountPayloadIncludesCreditFieldsWithExplicitNulls() {
        val acc =
            AccountEntity(
                id = "a1",
                userId = "u1",
                name = "Credit",
                type = "credit",
                currency = "RUB",
                initialBalanceMinor = 0L,
                creditLimitMinor = 10_000_000L,
                bankName = null,
                last4Digits = null,
                isActive = true,
                isDefault = false,
                creditPaymentDueDay = 25,
                creditGraceEndDate = null,
                creditMinPaymentMinor = 500_000L,
                sortOrder = 0,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val parsed = wireJson.parseToJsonElement(encodeAccountPayload(acc)).jsonObject
        assertEquals("25", parsed["credit_payment_due_day"].toString())
        assertEquals(JsonNull, parsed["credit_grace_end_date"])
        assertEquals("500000", parsed["credit_min_payment_minor"].toString())
        assertEquals(JsonNull, parsed["bank_name"])
        assertEquals(JsonNull, parsed["last4_digits"])
    }

    @Test
    fun savingsRulePayloadIncludesAutoAccrualFieldsAndExplicitNulls() {
        val rule =
            SavingsRuleEntity(
                id = "sr1",
                userId = "u1",
                accountId = "a1",
                accrualType = "daily_balance",
                baseRate = 0.14,
                promoRate = 0.21,
                promoEndDate = "2027-02-01",
                capitalization = true,
                minBalanceOverrideMinor = null,
                autoAccrual = true,
                payoutDay = 15,
                autoAccrualMode = "draft",
                payoutAccountId = null,
                lastAccruedPeriod = null,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val parsed = wireJson.parseToJsonElement(encodeSavingsRulePayload(rule)).jsonObject
        assertEquals("true", parsed["auto_accrual"].toString())
        assertEquals("15", parsed["payout_day"].toString())
        assertEquals("\"draft\"", parsed["auto_accrual_mode"].toString())
        assertEquals(JsonNull, parsed["min_balance_override_minor"])
        assertEquals(JsonNull, parsed["payout_account_id"])
        assertEquals(JsonNull, parsed["last_accrued_period"])
    }

    @Test
    fun categoryGoalRecurringAndDebtPayloadsEncodeExplicitNulls() {
        val cat =
            CategoryEntity(
                id = "c1",
                userId = "u1",
                name = "Food",
                kind = "expense",
                isPassive = false,
                monthlyLimitMinor = null,
                icon = "utensils",
                color = null,
                hint = null,
                sortOrder = 0,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val catObj = wireJson.parseToJsonElement(encodeCategoryPayload(cat)).jsonObject
        assertEquals(JsonNull, catObj["monthly_limit_minor"])
        assertEquals(JsonNull, catObj["color"])
        assertEquals(JsonNull, catObj["hint"])

        val goal =
            GoalEntity(
                id = "g1",
                userId = "u1",
                name = "Trip",
                priority = "high",
                targetAmountMinor = 5_000_000L,
                initialAmountMinor = 100_000L,
                monthlyPlanMinor = 500_000L,
                storageAccountId = null,
                isArchived = false,
                sortOrder = 0,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val goalObj = wireJson.parseToJsonElement(encodeGoalPayload(goal)).jsonObject
        assertEquals(JsonNull, goalObj["storage_account_id"])

        val transfer =
            GoalTransferEntity(
                id = "gt1",
                userId = "u1",
                fromGoalId = "g1",
                toGoalId = "g2",
                amountMinor = 50_000L,
                occurredAt = "2026-12-28T10:00:00Z",
                comment = "Rebalance",
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val gtObj = wireJson.parseToJsonElement(encodeGoalTransferPayload(transfer)).jsonObject
        assertEquals("\"g1\"", gtObj["from_goal_id"].toString())
        assertEquals("\"g2\"", gtObj["to_goal_id"].toString())

        val rec =
            RecurringPaymentEntity(
                id = "r1",
                userId = "u1",
                name = "Internet",
                categoryId = null,
                accountId = null,
                amountMinor = 80_000L,
                dayOfMonth = 10,
                cadence = "monthly",
                matchKeyword = null,
                isActive = true,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val recObj = wireJson.parseToJsonElement(encodeRecurringPaymentPayload(rec)).jsonObject
        assertEquals(JsonNull, recObj["category_id"])
        assertEquals(JsonNull, recObj["account_id"])
        assertEquals(JsonNull, recObj["match_keyword"])

        val mark =
            RecurringPaymentMarkEntity(
                id = "m1",
                userId = "u1",
                recurringPaymentId = "r1",
                periodKey = "2026-12",
                markedAt = "2026-12-28T10:00:00Z",
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val markObj = wireJson.parseToJsonElement(encodeRecurringPaymentMarkPayload(mark)).jsonObject
        assertEquals("\"2026-12\"", markObj["period_key"].toString())

        val debt =
            DebtEntity(
                id = "d1",
                userId = "u1",
                direction = "lent",
                counterparty = "Alex",
                amountMinor = 100_000L,
                manualRepaidMinor = 0L,
                openedAt = "2026-12-01",
                dueDate = null,
                comment = "",
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                deletedAt = null
            )
        val debtObj = wireJson.parseToJsonElement(encodeDebtPayload(debt)).jsonObject
        assertEquals(JsonNull, debtObj["due_date"])

        val deleteDto =
            SyncMutationDto(
                entity = "savings_rules",
                operation = "delete",
                id = "sr1",
                updatedAt = "2026-12-28T11:00:00Z",
                payload = null
            )
        val deleteWire = wireJson.encodeToString(deleteDto)
        assertFalse(deleteWire.contains("\"payload\""))
        assertTrue(deleteWire.contains("\"operation\":\"delete\""))
    }
}
