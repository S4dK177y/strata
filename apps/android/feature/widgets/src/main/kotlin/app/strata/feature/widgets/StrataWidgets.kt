package app.strata.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens
import java.util.Locale

private object WidgetColors {
    val bgSurface = ColorProvider(day = Color(StrataTokens.light.bgSurface), night = Color(StrataTokens.dark.bgSurface))
    val bgElevated =
        ColorProvider(day = Color(StrataTokens.light.bgElevated), night = Color(StrataTokens.dark.bgElevated))
    val textPrimary =
        ColorProvider(day = Color(StrataTokens.light.textPrimary), night = Color(StrataTokens.dark.textPrimary))
    val textSecondary =
        ColorProvider(day = Color(StrataTokens.light.textSecondary), night = Color(StrataTokens.dark.textSecondary))
    val textMuted = ColorProvider(day = Color(StrataTokens.light.textMuted), night = Color(StrataTokens.dark.textMuted))
    val income =
        ColorProvider(
            day = Color(StrataTokens.light.moneyIncome),
            night = Color(StrataTokens.dark.moneyIncome)
        )
    val expense =
        ColorProvider(day = Color(StrataTokens.light.moneyExpense), night = Color(StrataTokens.dark.moneyExpense))
    val warn = ColorProvider(day = Color(StrataTokens.light.radarWarn), night = Color(StrataTokens.dark.radarWarn))
    val warnBg =
        ColorProvider(
            day = Color(StrataTokens.light.radarWarn).copy(alpha = 0.16f),
            night = Color(StrataTokens.dark.radarWarn).copy(alpha = 0.22f)
        )

    fun brand(accent: AccentPalette): GlanceColorProvider {
        val key = StrataAccentKey.entries.firstOrNull { it.wireName == accent.wireName } ?: StrataAccentKey.EMERALD
        return ColorProvider(
            day = Color(StrataTokens.accent(key, darkTheme = false).accentBrand),
            night = Color(StrataTokens.accent(key, darkTheme = true).accentBrand)
        )
    }

    fun brandTint(accent: AccentPalette): GlanceColorProvider {
        val key = StrataAccentKey.entries.firstOrNull { it.wireName == accent.wireName } ?: StrataAccentKey.EMERALD
        return ColorProvider(
            day = Color(StrataTokens.accent(key, darkTheme = false).accentBrand).copy(alpha = 0.14f),
            night = Color(StrataTokens.accent(key, darkTheme = true).accentBrand).copy(alpha = 0.2f)
        )
    }
}

private const val MASKED_AMOUNT = "••••••"

class StrataCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotProvider.load(context)
        provideContent {
            CompactWidgetContent(context = context, snapshot = snapshot)
        }
    }
}

class StrataCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrataCompactWidget()
}

class StrataDashboardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotProvider.load(context)
        provideContent {
            DashboardWidgetContent(context = context, snapshot = snapshot)
        }
    }
}

class StrataDashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StrataDashboardWidget()
}

@Composable
private fun CompactWidgetContent(context: Context, snapshot: WidgetSnapshot) {
    val appLocale =
        if (Locale.getDefault().language.startsWith("ru")) AppLocale.RU else AppLocale.EN
    val safeFormatted =
        if (snapshot.privacyBlur) {
            MASKED_AMOUNT
        } else {
            MoneyFormatter.formatMinor(snapshot.safeToSpendMinor, snapshot.baseCurrency, appLocale, showSign = false)
        }
    val brandColor = WidgetColors.brand(snapshot.accent)

    Box(
        modifier =
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(WidgetColors.bgSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier =
                GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(StrataWidgetIntents.openAppIntent(context)))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = context.getString(R.string.widget_safe_to_spend),
                        style = TextStyle(color = WidgetColors.textMuted, fontSize = 11.sp)
                    )
                    if (snapshot.draftsCount > 0) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        DraftsBadgePill(context = context, count = snapshot.draftsCount)
                    }
                }
                Text(
                    text =
                    if (snapshot.signedIn) {
                        safeFormatted
                    } else {
                        context.getString(R.string.widget_sign_in)
                    },
                    style =
                    TextStyle(
                        color = WidgetColors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            // Privacy toggle pill
            Box(
                modifier =
                GlanceModifier
                    .cornerRadius(12.dp)
                    .background(WidgetColors.bgElevated)
                    .clickable(actionRunCallback<ToggleWidgetPrivacyAction>())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (snapshot.privacyBlur) "🙈" else "👁",
                    style = TextStyle(fontSize = 12.sp, color = WidgetColors.textPrimary)
                )
            }

            Spacer(modifier = GlanceModifier.width(5.dp))

            QuickActionButton(
                label = "−",
                textColor = WidgetColors.expense,
                bgColor = WidgetColors.bgElevated,
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "expense"))
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            QuickActionButton(
                label = "+",
                textColor = WidgetColors.income,
                bgColor = WidgetColors.bgElevated,
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "income"))
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            QuickActionButton(
                label = "⇄",
                textColor = brandColor,
                bgColor = WidgetColors.brandTint(snapshot.accent),
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "transfer"))
            )
        }
    }
}

@Composable
private fun DashboardWidgetContent(context: Context, snapshot: WidgetSnapshot) {
    val appLocale =
        if (Locale.getDefault().language.startsWith("ru")) AppLocale.RU else AppLocale.EN
    val netWorthFormatted =
        if (snapshot.privacyBlur) {
            MASKED_AMOUNT
        } else {
            MoneyFormatter.formatMinor(snapshot.netWorthMinor, snapshot.baseCurrency, appLocale, showSign = false)
        }
    val safeFormatted =
        if (snapshot.privacyBlur) {
            MASKED_AMOUNT
        } else {
            MoneyFormatter.formatMinor(snapshot.safeToSpendMinor, snapshot.baseCurrency, appLocale, showSign = false)
        }
    val brandColor = WidgetColors.brand(snapshot.accent)
    val brandTint = WidgetColors.brandTint(snapshot.accent)

    Column(
        modifier =
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(WidgetColors.bgSurface)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Header row: Brand + Drafts badge + Privacy toggle
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Strata",
                style =
                TextStyle(
                    color = brandColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier =
                GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(StrataWidgetIntents.openAppIntent(context)))
            )
            if (snapshot.draftsCount > 0) {
                DraftsBadgePill(context = context, count = snapshot.draftsCount)
                Spacer(modifier = GlanceModifier.width(6.dp))
            }
            Box(
                modifier =
                GlanceModifier
                    .cornerRadius(12.dp)
                    .background(WidgetColors.bgElevated)
                    .clickable(actionRunCallback<ToggleWidgetPrivacyAction>())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text =
                    if (snapshot.privacyBlur) {
                        context.getString(R.string.widget_privacy_on)
                    } else {
                        context.getString(R.string.widget_privacy_off)
                    },
                    style = TextStyle(color = WidgetColors.textSecondary, fontSize = 11.sp)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (!snapshot.signedIn) {
            Box(
                modifier =
                GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .clickable(actionStartActivity(StrataWidgetIntents.openAppIntent(context))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = context.getString(R.string.widget_sign_in_prompt),
                    style = TextStyle(color = WidgetColors.textSecondary, fontSize = 13.sp)
                )
            }
            return@Column
        }

        // KPI Row: Net Worth + Safe-to-Spend
        Row(
            modifier =
            GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(StrataWidgetIntents.openAppIntent(context))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = context.getString(R.string.widget_net_worth),
                    style = TextStyle(color = WidgetColors.textMuted, fontSize = 11.sp)
                )
                Text(
                    text = netWorthFormatted,
                    style =
                    TextStyle(
                        color = WidgetColors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = context.getString(R.string.widget_safe_to_spend),
                    style = TextStyle(color = WidgetColors.textMuted, fontSize = 11.sp)
                )
                Text(
                    text = safeFormatted,
                    style =
                    TextStyle(
                        color = brandColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }

        if (snapshot.hasCreditCards && snapshot.creditLimitMinor > 0L) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            val availText =
                if (snapshot.privacyBlur) {
                    MASKED_AMOUNT
                } else {
                    MoneyFormatter.formatMinor(
                        snapshot.creditAvailableMinor,
                        snapshot.baseCurrency,
                        appLocale,
                        showSign = false
                    )
                }
            val debtText =
                if (snapshot.privacyBlur) {
                    MASKED_AMOUNT
                } else {
                    MoneyFormatter.formatMinor(
                        snapshot.creditDebtMinor,
                        snapshot.baseCurrency,
                        appLocale,
                        showSign = false
                    )
                }
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.widget_credit_avail, availText),
                    style = TextStyle(color = WidgetColors.textSecondary, fontSize = 11.sp),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )
                if (snapshot.creditDebtMinor > 0L) {
                    Text(
                        text = context.getString(R.string.widget_credit_debt, debtText),
                        style = TextStyle(color = WidgetColors.expense, fontSize = 11.sp),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
            val availableRatio =
                (snapshot.creditAvailableMinor.toFloat() / snapshot.creditLimitMinor.toFloat()).coerceIn(0f, 1f)
            androidx.glance.appwidget.LinearProgressIndicator(
                progress = availableRatio,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(99.dp),
                color = brandColor,
                backgroundColor = WidgetColors.bgElevated
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // Quick action row: + Expense / + Income / + Transfer
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WideQuickActionPill(
                label = context.getString(R.string.widget_btn_expense),
                textColor = WidgetColors.expense,
                bgColor = WidgetColors.bgElevated,
                modifier = GlanceModifier.defaultWeight(),
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "expense"))
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            WideQuickActionPill(
                label = context.getString(R.string.widget_btn_income),
                textColor = WidgetColors.income,
                bgColor = WidgetColors.bgElevated,
                modifier = GlanceModifier.defaultWeight(),
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "income"))
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            WideQuickActionPill(
                label = context.getString(R.string.widget_btn_transfer),
                textColor = brandColor,
                bgColor = brandTint,
                modifier = GlanceModifier.defaultWeight(),
                onClick = actionStartActivity(StrataWidgetIntents.quickAddIntent(context, "transfer"))
            )
        }
    }
}

@Composable
private fun DraftsBadgePill(context: Context, count: Int) {
    Box(
        modifier =
        GlanceModifier
            .cornerRadius(99.dp)
            .background(WidgetColors.warnBg)
            .clickable(actionStartActivity(StrataWidgetIntents.openDraftsIntent(context)))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = context.resources.getQuantityString(R.plurals.widget_drafts_badge, count, count),
            style = TextStyle(color = WidgetColors.warn, fontSize = 10.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    textColor: GlanceColorProvider,
    bgColor: GlanceColorProvider,
    onClick: androidx.glance.action.Action
) {
    Box(
        modifier =
        GlanceModifier
            .width(34.dp)
            .height(34.dp)
            .cornerRadius(12.dp)
            .background(bgColor)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun WideQuickActionPill(
    label: String,
    textColor: GlanceColorProvider,
    bgColor: GlanceColorProvider,
    modifier: GlanceModifier,
    onClick: androidx.glance.action.Action
) {
    Box(
        modifier =
        modifier
            .height(34.dp)
            .cornerRadius(12.dp)
            .background(bgColor)
            .clickable(onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}
