package app.strata.core.data

import app.strata.core.database.PendingMutationEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class DeltaSyncOrderTest {
    @Test
    fun sortsPendingMutationsInStrictForeignKeyOrder() {
        val mutations =
            listOf(
                PendingMutationEntity("tx-1", "transactions", "tx-1", "upsert", "{}", "2026-12-27T10:00:00Z", 1L),
                PendingMutationEntity(
                    "rpm-1",
                    "recurring_payment_marks",
                    "rpm-1",
                    "upsert",
                    "{}",
                    "2026-12-27T10:00:01Z",
                    2L
                ),
                PendingMutationEntity("gt-1", "goal_transfers", "gt-1", "upsert", "{}", "2026-12-27T10:00:02Z", 3L),
                PendingMutationEntity(
                    "rec-1",
                    "recurring_payments",
                    "rec-1",
                    "upsert",
                    "{}",
                    "2026-12-27T10:00:03Z",
                    4L
                ),
                PendingMutationEntity("debt-1", "debts", "debt-1", "upsert", "{}", "2026-12-27T10:00:04Z", 5L),
                PendingMutationEntity("goal-1", "goals", "goal-1", "upsert", "{}", "2026-12-27T10:00:05Z", 6L),
                PendingMutationEntity("cat-1", "categories", "cat-1", "upsert", "{}", "2026-12-27T10:00:06Z", 7L),
                PendingMutationEntity("sr-1", "savings_rules", "sr-1", "upsert", "{}", "2026-12-27T10:00:07Z", 8L),
                PendingMutationEntity("acc-1", "accounts", "acc-1", "upsert", "{}", "2026-12-27T10:00:08Z", 9L),
                PendingMutationEntity(
                    "sp-1",
                    "transaction_splits",
                    "sp-1",
                    "upsert",
                    "{}",
                    "2026-12-27T10:00:09Z",
                    0L
                )
            )
        val sorted = sortMutationsForPush(mutations)
        assertEquals(
            listOf(
                "accounts",
                "savings_rules",
                "categories",
                "goals",
                "debts",
                "recurring_payments",
                "goal_transfers",
                "recurring_payment_marks",
                "transactions",
                "transaction_splits"
            ),
            sorted.map { it.entity }
        )
    }
}
