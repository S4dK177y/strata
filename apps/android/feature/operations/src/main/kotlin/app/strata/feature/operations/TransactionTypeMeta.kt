package app.strata.feature.operations

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.strata.core.designsystem.StrataColors
import app.strata.core.designsystem.iconForCategory as dsIconForCategory
import app.strata.core.finance.TransactionType

enum class CategoryFilterMode { EXPENSE, INCOME_ACTIVE, INCOME_PASSIVE, NONE }

enum class AccountDirection { OUT, IN, TRANSFER }

data class TransactionTypeUiMeta(
    val type: TransactionType,
    val isPrimary: Boolean,
    @param:StringRes val labelRes: Int,
    val sign: String,
    val accountDirection: AccountDirection,
    val categoryFilter: CategoryFilterMode
)

val PRIMARY_TYPES: List<TransactionType> =
    listOf(
        TransactionType.EXPENSE,
        TransactionType.INCOME,
        TransactionType.TRANSFER
    )

val EXTENDED_TYPES: List<TransactionType> =
    listOf(
        TransactionType.COMPENSATION,
        TransactionType.PASSIVE_INCOME,
        TransactionType.TRANSIT_IN,
        TransactionType.TRANSIT_OUT,
        TransactionType.DEBT_GIVEN,
        TransactionType.DEBT_RECEIVED_BACK,
        TransactionType.DEBT_BORROWED,
        TransactionType.DEBT_PAID_BACK
    )

val ALL_TYPES: List<TransactionType> = PRIMARY_TYPES + EXTENDED_TYPES

fun transactionTypeMeta(type: TransactionType): TransactionTypeUiMeta = when (type) {
    TransactionType.EXPENSE -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_expense,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.EXPENSE
    )
    TransactionType.INCOME -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_income,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.INCOME_ACTIVE
    )
    TransactionType.TRANSFER -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_transfer,
        sign = "",
        accountDirection = AccountDirection.TRANSFER,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.COMPENSATION -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_compensation,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.EXPENSE
    )
    TransactionType.PASSIVE_INCOME -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_passive_income,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.INCOME_PASSIVE
    )
    TransactionType.TRANSIT_IN -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_transit_in,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.TRANSIT_OUT -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_transit_out,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_GIVEN -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_given,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_RECEIVED_BACK -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_received_back,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_BORROWED -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_borrowed,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_PAID_BACK -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_paid_back,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
}

fun colorForTransactionType(type: TransactionType, colors: StrataColors): Color = when (type) {
    TransactionType.EXPENSE -> colors.moneyExpense
    TransactionType.INCOME,
    TransactionType.PASSIVE_INCOME -> colors.moneyIncome
    TransactionType.COMPENSATION -> colors.moneyCompensation
    TransactionType.TRANSFER -> colors.textPrimary
    TransactionType.TRANSIT_IN,
    TransactionType.TRANSIT_OUT -> colors.textSecondary
    TransactionType.DEBT_GIVEN,
    TransactionType.DEBT_RECEIVED_BACK -> colors.debtLent
    TransactionType.DEBT_BORROWED,
    TransactionType.DEBT_PAID_BACK -> colors.debtBorrowed
}

fun iconForTransactionType(type: TransactionType): ImageVector = when (type) {
    TransactionType.EXPENSE -> Icons.AutoMirrored.Rounded.TrendingDown
    TransactionType.INCOME -> Icons.AutoMirrored.Rounded.TrendingUp
    TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
    TransactionType.COMPENSATION -> Icons.Rounded.Replay
    TransactionType.PASSIVE_INCOME -> Icons.Rounded.Percent
    TransactionType.TRANSIT_IN,
    TransactionType.DEBT_BORROWED -> Icons.Rounded.ArrowDownward
    TransactionType.TRANSIT_OUT,
    TransactionType.DEBT_PAID_BACK -> Icons.Rounded.ArrowUpward
    TransactionType.DEBT_GIVEN -> Icons.Rounded.Handshake
    TransactionType.DEBT_RECEIVED_BACK -> Icons.AutoMirrored.Rounded.Undo
}

fun iconForCategory(iconKey: String?, categoryName: String?): ImageVector = dsIconForCategory(iconKey, categoryName)
