package app.strata.core.finance

import kotlin.math.max
import kotlin.math.min

data class DebtLedgerRow(
    val debtId: String,
    val direction: DebtDirection,
    val counterparty: String,
    val amountMinor: Long,
    val manualRepaidMinor: Long,
    val repaidFromTransactionsMinor: Long,
    val repaidTotalMinor: Long,
    val remainingMinor: Long,
    val progress: Double,
    val status: String,
    val openedAt: String,
    val dueDate: String?,
    val comment: String,
    val daysUntilDue: Int?,
    val isOverdue: Boolean,
    val repaymentTransactionIds: List<String>,
    val isFromTransaction: Boolean,
    val sourceTransactionId: String?
)

data class DebtsLedgerSummary(
    val rows: List<DebtLedgerRow>,
    val totalLentRemainingMinor: Long,
    val totalBorrowedRemainingMinor: Long,
    val netDebtBalanceMinor: Long,
    val openCount: Int,
    val closedCount: Int,
    val overdueCount: Int,
    val dueSoonCount: Int
)

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `debts.ts`.
 */
object DebtsEngine {
    private data class InternalEntry(
        val debt: FinanceDebt,
        val isFromTransaction: Boolean,
        val sourceTransactionId: String?,
        val idx: Int
    )

    fun computeDebtsLedger(
        debts: List<FinanceDebt>,
        transactions: List<FinanceTransaction>,
        asOfDate: String? = null
    ): DebtsLedgerSummary {
        val activeTxs = transactions.filter { BalancesEngine.isConfirmedActiveTx(it) }
        val explicitDebts = debts.filter { it.deletedAt == null }
        val entries = collectEntries(explicitDebts, activeTxs)
        val activeDebts = entries.sortedWith(compareBy({ it.debt.openedAt }, { it.idx }))

        val repaidMap = activeDebts.associate { it.debt.id to 0L }.toMutableMap()
        val matchedTxIdsMap = activeDebts.associate { it.debt.id to mutableListOf<String>() }

        applyExactLinks(activeDebts, activeTxs, repaidMap, matchedTxIdsMap)
        applyFifoKeywordMatches(activeDebts, activeTxs, repaidMap, matchedTxIdsMap)

        var totalLentRemainingMinor = 0L
        var totalBorrowedRemainingMinor = 0L
        var openCount = 0
        var closedCount = 0
        var overdueCount = 0
        var dueSoonCount = 0

        val rows =
            activeDebts.map { entry ->
                val debt = entry.debt
                val cappedManual = min(debt.amountMinor, max(0L, debt.manualRepaidMinor))
                val repaidFromTxs = min(max(0L, debt.amountMinor - cappedManual), repaidMap[debt.id] ?: 0L)
                val repaidTotal = min(debt.amountMinor, cappedManual + repaidFromTxs)
                val remaining = max(0L, debt.amountMinor - repaidTotal)
                val progress = if (debt.amountMinor <= 0L) 0.0 else min(1.0, repaidTotal.toDouble() / debt.amountMinor)
                val status = if (remaining <= 0L) "closed" else "open"
                val daysUntilDue =
                    if (status == "open" && debt.dueDate != null && asOfDate != null) {
                        SavingsEngine.diffCalendarDays(debt.dueDate, asOfDate)
                    } else {
                        null
                    }
                val isOverdue = status == "open" && daysUntilDue != null && daysUntilDue < 0

                if (status == "closed") {
                    closedCount++
                } else {
                    openCount++
                    if (isOverdue) {
                        overdueCount++
                    } else if (daysUntilDue != null && daysUntilDue <= 7) {
                        dueSoonCount++
                    }
                }

                if (debt.direction == DebtDirection.LENT) {
                    totalLentRemainingMinor += remaining
                } else {
                    totalBorrowedRemainingMinor += remaining
                }

                DebtLedgerRow(
                    debtId = debt.id,
                    direction = debt.direction,
                    counterparty = debt.counterparty,
                    amountMinor = debt.amountMinor,
                    manualRepaidMinor = cappedManual,
                    repaidFromTransactionsMinor = repaidFromTxs,
                    repaidTotalMinor = repaidTotal,
                    remainingMinor = remaining,
                    progress = progress,
                    status = status,
                    openedAt = debt.openedAt,
                    dueDate = debt.dueDate,
                    comment = debt.comment,
                    daysUntilDue = daysUntilDue,
                    isOverdue = isOverdue,
                    repaymentTransactionIds = matchedTxIdsMap[debt.id].orEmpty().toList(),
                    isFromTransaction = entry.isFromTransaction,
                    sourceTransactionId = entry.sourceTransactionId
                )
            }

        return DebtsLedgerSummary(
            rows = rows,
            totalLentRemainingMinor = totalLentRemainingMinor,
            totalBorrowedRemainingMinor = totalBorrowedRemainingMinor,
            netDebtBalanceMinor = totalLentRemainingMinor - totalBorrowedRemainingMinor,
            openCount = openCount,
            closedCount = closedCount,
            overdueCount = overdueCount,
            dueSoonCount = dueSoonCount
        )
    }

    private fun collectEntries(
        explicitDebts: List<FinanceDebt>,
        activeTxs: List<FinanceTransaction>
    ): List<InternalEntry> {
        val entries =
            explicitDebts
                .mapIndexed { idx, d -> InternalEntry(d, false, null, idx) }
                .toMutableList()
        val matchedExplicitIds = mutableSetOf<String>()
        var nextIdx = entries.size

        for (tx in activeTxs) {
            if (tx.debtId != null) continue
            if (tx.type != TransactionType.DEBT_GIVEN && tx.type != TransactionType.DEBT_BORROWED) continue

            val direction = if (tx.type == TransactionType.DEBT_GIVEN) DebtDirection.LENT else DebtDirection.BORROWED
            val txDate = tx.occurredAt.take(10)
            val txCommentLower = tx.comment.trim().lowercase()

            val duplicate =
                explicitDebts.firstOrNull { d ->
                    d.id !in matchedExplicitIds &&
                        d.direction == direction &&
                        d.openedAt.take(10) == txDate &&
                        d.amountMinor == tx.amountMinor &&
                        d.counterparty.trim().lowercase().let { cp ->
                            cp.isNotEmpty() &&
                                txCommentLower.isNotEmpty() &&
                                (txCommentLower.contains(cp) || cp.contains(txCommentLower))
                        }
                }
            if (duplicate != null) {
                matchedExplicitIds.add(duplicate.id)
                continue
            }

            entries.add(
                InternalEntry(
                    debt =
                    FinanceDebt(
                        id = "tx:${tx.id}",
                        direction = direction,
                        counterparty = tx.comment.trim(),
                        amountMinor = tx.amountMinor,
                        manualRepaidMinor = 0L,
                        openedAt = txDate,
                        dueDate = null,
                        comment = tx.comment
                    ),
                    isFromTransaction = true,
                    sourceTransactionId = tx.id,
                    idx = nextIdx++
                )
            )
        }
        return entries
    }

    private fun applyExactLinks(
        activeDebts: List<InternalEntry>,
        activeTxs: List<FinanceTransaction>,
        repaidMap: MutableMap<String, Long>,
        matchedTxIdsMap: Map<String, MutableList<String>>
    ) {
        val byId = activeDebts.associate { it.debt.id to it.debt }
        for (tx in activeTxs) {
            val targetId = tx.debtId ?: continue
            val target = byId[targetId] ?: continue
            val expected =
                if (target.direction == DebtDirection.LENT) {
                    TransactionType.DEBT_RECEIVED_BACK
                } else {
                    TransactionType.DEBT_PAID_BACK
                }
            if (tx.type != expected) continue
            repaidMap[target.id] = (repaidMap[target.id] ?: 0L) + tx.amountMinor
            matchedTxIdsMap[target.id]?.add(tx.id)
        }
    }

    private fun applyFifoKeywordMatches(
        activeDebts: List<InternalEntry>,
        activeTxs: List<FinanceTransaction>,
        repaidMap: MutableMap<String, Long>,
        matchedTxIdsMap: Map<String, MutableList<String>>
    ) {
        val directions = listOf(DebtDirection.LENT, DebtDirection.BORROWED)
        for (direction in directions) {
            val expectedType =
                if (direction == DebtDirection.LENT) {
                    TransactionType.DEBT_RECEIVED_BACK
                } else {
                    TransactionType.DEBT_PAID_BACK
                }
            val poolTxs =
                activeTxs
                    .filter { it.debtId == null && it.type == expectedType }
                    .sortedBy { it.occurredAt }

            for (tx in poolTxs) {
                var remainingTxAmount = tx.amountMinor
                val commentLower = tx.comment.lowercase()

                for (entry in activeDebts) {
                    if (remainingTxAmount <= 0L) break
                    val debt = entry.debt
                    if (debt.direction != direction) continue
                    val needle = debt.counterparty.trim().lowercase()
                    if (needle.isEmpty() || !commentLower.contains(needle)) continue

                    val alreadyRepaid = (repaidMap[debt.id] ?: 0L) + debt.manualRepaidMinor
                    val capacity = max(0L, debt.amountMinor - alreadyRepaid)
                    if (capacity <= 0L) continue

                    val applied = min(capacity, remainingTxAmount)
                    repaidMap[debt.id] = (repaidMap[debt.id] ?: 0L) + applied
                    val ids = matchedTxIdsMap[debt.id]
                    if (ids != null && tx.id !in ids) ids.add(tx.id)
                    remainingTxAmount -= applied
                }
            }
        }
    }
}
