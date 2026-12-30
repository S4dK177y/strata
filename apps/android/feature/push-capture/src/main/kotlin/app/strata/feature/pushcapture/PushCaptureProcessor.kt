package app.strata.feature.pushcapture

import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.toFinance
import app.strata.core.database.StrataDatabase
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.finance.TransactionType
import app.strata.core.model.AppLocale
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class PushProcessResult(
    val status: InspectorEntryStatus?,
    val createdTxId: String? = null,
    val parsed: ParsedBankTransaction? = null,
    val accountName: String? = null,
    val categoryName: String? = null
)

@Singleton
class PushCaptureProcessor
@Inject
constructor(
    private val database: StrataDatabase,
    private val financeRepository: FinanceLocalRepository,
    private val updatePreferencesStore: UpdatePreferencesStore,
    private val pushPreferencesStore: PushCapturePreferencesStore,
    private val inspectorBuffer: PushInspectorBuffer,
    private val notifier: PushCaptureNotifier
) {
    suspend fun processIncomingNotification(
        packageName: String,
        title: String,
        text: String,
        timestampMs: Long = System.currentTimeMillis(),
        forceSource: BankSource? = null,
        fromManualTester: Boolean = false
    ): PushProcessResult {
        val cleanTitle = title.trim()
        val cleanText = text.trim()

        // Hard OTP barrier BEFORE touching inspector, DB, or notifications.
        if (OtpFilter.isOtp(cleanTitle, cleanText)) {
            return PushProcessResult(status = null)
        }

        val settings = pushPreferencesStore.snapshot()
        if (!fromManualTester && !settings.autoCaptureEnabled) {
            return PushProcessResult(status = null)
        }

        val detectedBank =
            forceSource
                ?: resolveBankSource(
                    packageName = packageName,
                    title = cleanTitle,
                    text = cleanText,
                    customPackages = settings.customPackages,
                    customRules = settings.customRules
                )

        if (detectedBank == null) {
            // Only record candidate bank packages — never log arbitrary personal chat apps.
            if (fromManualTester || BankSource.isLikelyBankPackage(packageName)) {
                inspectorBuffer.record(
                    InspectedNotification(
                        timestampMs = timestampMs,
                        packageName = packageName,
                        title = cleanTitle,
                        text = cleanText,
                        detectedBank = null,
                        status = InspectorEntryStatus.UNRECOGNIZED_BANK_PACKAGE
                    )
                )
                return PushProcessResult(status = InspectorEntryStatus.UNRECOGNIZED_BANK_PACKAGE)
            }
            return PushProcessResult(status = null)
        }

        val profile = database.cachedProfileDao().get()
        val defaultCurrency = profile?.baseCurrency ?: "RUB"

        return when (
            val outcome =
                BankNotificationParser.parse(
                    bank = detectedBank,
                    title = cleanTitle,
                    text = cleanText,
                    occurredAtMs = timestampMs,
                    defaultCurrency = defaultCurrency,
                    customRules = settings.customRules,
                    packageName = packageName
                )
        ) {
            ParseOutcome.SkippedOtp -> PushProcessResult(status = null)

            ParseOutcome.SkippedDeclined -> {
                inspectorBuffer.record(
                    InspectedNotification(
                        timestampMs = timestampMs,
                        packageName = packageName,
                        title = cleanTitle,
                        text = cleanText,
                        detectedBank = detectedBank,
                        status = InspectorEntryStatus.DECLINED
                    )
                )
                PushProcessResult(status = InspectorEntryStatus.DECLINED)
            }

            ParseOutcome.SkippedNonTransaction -> {
                inspectorBuffer.record(
                    InspectedNotification(
                        timestampMs = timestampMs,
                        packageName = packageName,
                        title = cleanTitle,
                        text = cleanText,
                        detectedBank = detectedBank,
                        status = InspectorEntryStatus.IGNORED_NON_TX
                    )
                )
                PushProcessResult(status = InspectorEntryStatus.IGNORED_NON_TX)
            }

            is ParseOutcome.Parsed -> persistParsedTransaction(
                packageName = packageName,
                title = cleanTitle,
                text = cleanText,
                parsed = outcome.transaction,
                userId = profile?.id,
                notifyOnDraft = settings.notifyOnDraft
            )
        }
    }

    private suspend fun persistParsedTransaction(
        packageName: String,
        title: String,
        text: String,
        parsed: ParsedBankTransaction,
        userId: String?,
        notifyOnDraft: Boolean
    ): PushProcessResult {
        val summary = formatSummary(parsed)
        if (userId.isNullOrBlank()) {
            inspectorBuffer.record(
                InspectedNotification(
                    timestampMs = parsed.occurredAtMs,
                    packageName = packageName,
                    title = title,
                    text = text,
                    detectedBank = parsed.bank,
                    status = InspectorEntryStatus.IGNORED_NON_TX,
                    parsedSummary = summary,
                    externalHash = parsed.externalHash
                )
            )
            return PushProcessResult(status = InspectorEntryStatus.IGNORED_NON_TX, parsed = parsed)
        }

        if (financeRepository.existsByExternalHash(parsed.externalHash)) {
            inspectorBuffer.record(
                InspectedNotification(
                    timestampMs = parsed.occurredAtMs,
                    packageName = packageName,
                    title = title,
                    text = text,
                    detectedBank = parsed.bank,
                    status = InspectorEntryStatus.DUPLICATE,
                    parsedSummary = summary,
                    externalHash = parsed.externalHash
                )
            )
            return PushProcessResult(status = InspectorEntryStatus.DUPLICATE, parsed = parsed)
        }

        val accountEntities = database.accountDao().getActive()
        val matchableAccounts =
            accountEntities.map { ent ->
                MatchableAccount(
                    account = ent.toFinance(),
                    bankName = ent.bankName,
                    last4Digits = ent.last4Digits,
                    currency = ent.currency
                )
            }
        val categoryEntities = database.categoryDao().getActive()
        val categories = categoryEntities.map { it.toFinance() }
        val categoryHints = categoryEntities.associate { it.id to it.hint }
        val recentTxs = database.transactionDao().getActive().take(250).map { it.toFinance() }

        val matchedAccount =
            AccountCategoryMatcher.matchAccount(
                bank = parsed.bank,
                last4 = parsed.last4,
                currency = parsed.currency,
                accounts = matchableAccounts
            )
        val merchantRules = pushPreferencesStore.snapshot().merchantRules
        val matchedCategoryId =
            AccountCategoryMatcher.matchCategoryId(
                type = parsed.type,
                merchant = parsed.merchant,
                categories = categories,
                recentTransactions = recentTxs,
                categoryHints = categoryHints,
                merchantRules = merchantRules,
                rawText = "$title $text"
            )
        val matchedCategoryName = categories.firstOrNull { it.id == matchedCategoryId }?.name

        val comment = buildComment(parsed)
        val occurredAtIso = Instant.ofEpochMilli(parsed.occurredAtMs).toString()

        val txId =
            financeRepository.createPushDraftOffline(
                userId = userId,
                occurredAt = occurredAtIso,
                type = parsed.type,
                amountMinor = parsed.amountMinor,
                accountFromId = matchedAccount?.account?.id,
                categoryId = matchedCategoryId,
                comment = comment,
                externalHash = parsed.externalHash
            )

        if (txId == null) {
            inspectorBuffer.record(
                InspectedNotification(
                    timestampMs = parsed.occurredAtMs,
                    packageName = packageName,
                    title = title,
                    text = text,
                    detectedBank = parsed.bank,
                    status = InspectorEntryStatus.DUPLICATE,
                    parsedSummary = summary,
                    externalHash = parsed.externalHash
                )
            )
            return PushProcessResult(status = InspectorEntryStatus.DUPLICATE, parsed = parsed)
        }

        inspectorBuffer.record(
            InspectedNotification(
                timestampMs = parsed.occurredAtMs,
                packageName = packageName,
                title = title,
                text = text,
                detectedBank = parsed.bank,
                status = InspectorEntryStatus.PARSED_DRAFT,
                parsedSummary = summary,
                externalHash = parsed.externalHash,
                createdTxId = txId
            )
        )

        if (notifyOnDraft) {
            val privacyBlur = updatePreferencesStore.snapshot().privacyBlur
            val accountLabel =
                matchedAccount?.let { item ->
                    val last4Label = item.last4Digits?.takeIf { it.isNotBlank() }?.let { " ••$it" }.orEmpty()
                    "${item.account.name}$last4Label"
                }
            notifier.showDraftNotification(
                txId = txId,
                bank = parsed.bank,
                type = parsed.type,
                amountMinor = parsed.amountMinor,
                currency = parsed.currency,
                merchant = parsed.merchant,
                accountLabel = accountLabel,
                categoryName = matchedCategoryName,
                privacyBlur = privacyBlur
            )
        }

        return PushProcessResult(
            status = InspectorEntryStatus.PARSED_DRAFT,
            createdTxId = txId,
            parsed = parsed,
            accountName = matchedAccount?.account?.name,
            categoryName = matchedCategoryName
        )
    }

    private fun resolveBankSource(
        packageName: String,
        title: String,
        text: String,
        customPackages: Set<String>,
        customRules: List<CustomPushRule>
    ): BankSource? {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        val matchedRule = CustomRuleEngine.findMatchingRule(customRules, pkg, title, text)
        if (matchedRule != null) {
            return matchedRule.resolvedBank()
                ?: BankSource.detectFromPackage(pkg, customPackages)
                ?: BankSource.detectHeuristicFromText("$title $text")
                ?: BankSource.GENERIC
        }
        if (pkg in BankSource.SMS_PACKAGES) {
            BankSource.detectFromSmsSender(title, text)?.let { return it }
            return if (BankNotificationParser.looksLikeGenericBankSms(title, text)) BankSource.GENERIC else null
        }
        BankSource.detectFromPackage(pkg, customPackages)?.let { return it }
        if (customPackages.any { it.equals(pkg, ignoreCase = true) }) {
            return BankSource.detectHeuristicFromText("$title $text") ?: BankSource.GENERIC
        }
        if (BankSource.isLikelyBankPackage(pkg) && BankNotificationParser.looksLikeGenericBankSms(title, text)) {
            return BankSource.GENERIC
        }
        return null
    }

    private fun buildComment(parsed: ParsedBankTransaction): String {
        if (parsed.merchant.isNotBlank()) return parsed.merchant
        val isRu = Locale.getDefault().language.startsWith("ru")
        return if (isRu) parsed.bank.displayNameRu else parsed.bank.displayNameEn
    }

    private fun formatSummary(parsed: ParsedBankTransaction): String {
        val sign =
            when (parsed.type) {
                TransactionType.EXPENSE -> "−"
                TransactionType.INCOME, TransactionType.PASSIVE_INCOME -> "+"
                else -> ""
            }
        val appLocale = if (Locale.getDefault().language.startsWith("ru")) AppLocale.RU else AppLocale.EN
        val formatted =
            MoneyFormatter.formatMinor(parsed.amountMinor, parsed.currency, appLocale, showSign = false)
        return buildList {
            add("$sign$formatted")
            if (parsed.merchant.isNotBlank()) add(parsed.merchant)
            parsed.last4?.let { add("••$it") }
        }.joinToString(" · ")
    }
}
