package app.strata.feature.widgets

import android.content.Context
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.toExchangeRatesConfig
import app.strata.core.data.toFinance
import app.strata.core.database.StrataDatabase
import app.strata.core.finance.BalancesEngine
import app.strata.core.finance.CurrencyConverter
import app.strata.core.finance.DebtsEngine
import app.strata.core.finance.RecurringEngine
import app.strata.core.finance.SafeToSpendCreditMode
import app.strata.core.finance.TransactionStatus
import app.strata.core.model.AccentPalette
import app.strata.core.network.WrappedSettingsDto
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import kotlinx.serialization.json.Json

data class WidgetSnapshot(
    val signedIn: Boolean = false,
    val baseCurrency: String = "RUB",
    val netWorthMinor: Long = 0L,
    val safeToSpendMinor: Long = 0L,
    val creditLimitMinor: Long = 0L,
    val creditAvailableMinor: Long = 0L,
    val creditDebtMinor: Long = 0L,
    val hasCreditCards: Boolean = false,
    val draftsCount: Int = 0,
    val privacyBlur: Boolean = false,
    val accent: AccentPalette = AccentPalette.EMERALD
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun database(): StrataDatabase

    fun preferencesStore(): UpdatePreferencesStore

    fun json(): Json
}

object WidgetSnapshotProvider {
    suspend fun load(context: Context): WidgetSnapshot {
        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val db = entryPoint.database()
        val prefs = entryPoint.preferencesStore().snapshot()
        val profile = db.cachedProfileDao().get()
            ?: return WidgetSnapshot(
                signedIn = false,
                privacyBlur = prefs.privacyBlur,
                accent = prefs.accentPalette
            )

        val accounts = db.accountDao().getActive().map { it.toFinance() }
        val transactions = db.transactionDao().getActive().map { it.toFinance() }
        val recurringPayments = db.recurringPaymentDao().getActive().map { it.toFinance() }
        val recurringMarks = db.recurringPaymentMarkDao().getActive().map { it.toFinance() }
        val debts = db.debtDao().getActive().map { it.toFinance() }

        val today = LocalDate.now()
        val asOfDate = today.toString()

        val creditMode =
            runCatching {
                val parsed =
                    entryPoint.json().decodeFromString<WrappedSettingsDto>(profile.wrappedSettingsJson)
                SafeToSpendCreditMode.fromWireName(parsed.safeToSpendCreditMode)
            }.getOrDefault(SafeToSpendCreditMode.EXCLUDE_CREDIT)

        val balances = BalancesEngine.computeAllAccountBalances(accounts, transactions)
        val convAccounts =
            CurrencyConverter.convertAccountBalancesToBase(
                accounts = accounts,
                nativeBalances = balances,
                baseCurrency = profile.baseCurrency,
                config = profile.toExchangeRatesConfig()
            )
        val creditSummary =
            BalancesEngine.computeCreditCardSummary(
                convAccounts.convertedAccounts,
                convAccounts.convertedBalances,
                asOfDate
            )
        val recurringSummary =
            RecurringEngine.evaluateRecurringPayments(
                payments = recurringPayments,
                marks = recurringMarks,
                transactions = transactions,
                year = today.year,
                month = today.monthValue,
                asOfDate = asOfDate
            )
        val debtSummary = DebtsEngine.computeDebtsLedger(
            debts = debts,
            transactions = transactions,
            asOfDate = asOfDate
        )

        val netWorth =
            BalancesEngine.computeNetWorth(
                convAccounts.convertedAccounts,
                convAccounts.convertedBalances,
                debtSummary.totalBorrowedRemainingMinor
            )
        val safeToSpend =
            BalancesEngine.computeSafeToSpend(
                accounts = convAccounts.convertedAccounts,
                balances = convAccounts.convertedBalances,
                unpaidActiveRecurringMinor = recurringSummary.unpaidActiveRecurringMinor,
                creditMode = creditMode
            )
        val draftsCount = transactions.count { it.status == TransactionStatus.DRAFT }

        return WidgetSnapshot(
            signedIn = true,
            baseCurrency = profile.baseCurrency,
            netWorthMinor = netWorth,
            safeToSpendMinor = safeToSpend,
            creditLimitMinor = creditSummary.totalLimitMinor,
            creditAvailableMinor = creditSummary.totalAvailableMinor,
            creditDebtMinor = creditSummary.totalDebtMinor,
            hasCreditCards = creditSummary.hasCreditCards,
            draftsCount = draftsCount,
            privacyBlur = prefs.privacyBlur,
            accent = prefs.accentPalette
        )
    }
}
