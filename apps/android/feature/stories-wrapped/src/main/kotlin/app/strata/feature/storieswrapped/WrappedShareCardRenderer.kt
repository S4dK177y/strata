package app.strata.feature.storieswrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import app.strata.core.designsystem.MoneyFormatter
import app.strata.core.finance.DisciplineRankKey
import app.strata.core.finance.FinancialTitleKey
import app.strata.core.finance.YearlyWrappedReport
import app.strata.core.model.AccentPalette
import app.strata.core.model.AppLocale
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Generates a 1080×1920 shareable PNG poster for Yearly Wrapped.
 * When [privacyBlur] is enabled, monetary regions are drawn into an offscreen bitmap,
 * irreversibly downscaled 12× and upscaled back (destructive pixel blur) with frosted bars,
 * guaranteeing original numbers cannot be recovered from the exported PNG.
 */
object WrappedShareCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    fun renderToPng(
        context: Context,
        report: YearlyWrappedReport,
        currency: String,
        accent: AccentPalette,
        locale: AppLocale,
        privacyBlur: Boolean
    ): File {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val accentKey =
            StrataAccentKey.entries.firstOrNull { it.wireName == accent.wireName } ?: StrataAccentKey.EMERALD
        val accentHex = StrataTokens.accent(accentKey, darkTheme = true)
        val darkHex = StrataTokens.dark

        // Deep aurora gradient background
        val bgPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader =
                    LinearGradient(
                        0f,
                        0f,
                        WIDTH.toFloat(),
                        HEIGHT.toFloat(),
                        intArrayOf(
                            darkHex.bgCanvas.toInt(),
                            accentHex.auroraHeroSurface.toInt(),
                            accentHex.heroGradientStops.firstOrNull()?.toInt() ?: accentHex.accentBrand.toInt(),
                            darkHex.bgCanvas.toInt()
                        ),
                        floatArrayOf(0f, 0.35f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
            }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        val primaryText = Color.WHITE
        val mutedText = Color.argb(200, 235, 240, 248)
        val brandColor = accentHex.accentNeon.toInt()

        val brandPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = brandColor
                textSize = 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        val yearPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 148f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        val headingPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 62f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        val labelPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedText
                textSize = 36f
            }
        val valuePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryText
                textSize = 68f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

        val padX = 88f
        canvas.drawText("STRATA · WRAPPED", padX, 160f, brandPaint)
        canvas.drawText("${report.year}", padX, 340f, yearPaint)

        val titleStr = localizeTitle(report.titleKey, locale)
        val rankStr = localizeRank(report.disciplineRankKey, locale)
        canvas.drawText(titleStr, padX, 440f, headingPaint)
        canvas.drawText(rankStr, padX, 505f, labelPaint)

        val cardBg =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(72, 16, 20, 28)
            }
        val cardBorder =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(80, 255, 255, 255)
            }

        fun drawMetricCard(top: Float, label: String, value: String, sensitive: Boolean) {
            val rect = RectF(padX, top, WIDTH - padX, top + 200f)
            canvas.drawRoundRect(rect, 38f, 38f, cardBg)
            canvas.drawRoundRect(rect, 38f, 38f, cardBorder)
            canvas.drawText(label, padX + 46f, top + 72f, labelPaint)
            if (sensitive && privacyBlur) {
                drawIrreversiblyBlurredValue(canvas, padX + 46f, top + 150f, value, valuePaint)
            } else {
                canvas.drawText(value, padX + 46f, top + 150f, valuePaint)
            }
        }

        val isRu = locale == AppLocale.RU
        drawMetricCard(
            top = 590f,
            label = if (isRu) "Доход за год" else "Yearly income",
            value = MoneyFormatter.formatMinor(report.totalIncomeMinor, currency, locale),
            sensitive = true
        )
        drawMetricCard(
            top = 825f,
            label = if (isRu) "Чистые расходы" else "Net expenses",
            value = MoneyFormatter.formatMinor(report.netExpenseMinor, currency, locale),
            sensitive = true
        )
        drawMetricCard(
            top = 1060f,
            label = if (isRu) "Норма сбережений" else "Savings rate",
            value = "${(report.savingsRate * 100.0).roundToInt()}%",
            sensitive = false
        )
        drawMetricCard(
            top = 1295f,
            label = if (isRu) "Пассивный доход" else "Passive income",
            value = MoneyFormatter.formatMinor(report.passiveIncomeMinor, currency, locale),
            sensitive = true
        )

        val topCatLine =
            if (report.topCategories.isNotEmpty()) {
                val names = report.topCategories.take(3).joinToString(" · ") { it.categoryName }
                if (isRu) "Топ категорий: $names" else "Top categories: $names"
            } else if (isRu) {
                "Записано операций: ${report.transactionCount}"
            } else {
                "Transactions: ${report.transactionCount}"
            }
        canvas.drawText(topCatLine.take(44), padX, 1610f, labelPaint)

        val footerNote =
            if (privacyBlur) {
                if (isRu) "Privacy Blur · суммы необратимо скрыты" else "Privacy Blur · amounts irreversibly masked"
            } else {
                if (isRu) "Сгенерировано в Strata" else "Generated with Strata"
            }
        canvas.drawText(footerNote, padX, 1790f, labelPaint)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val suffix = if (privacyBlur) "-private" else ""
        val outFile = File(dir, "strata-wrapped-${report.year}$suffix.png")
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        bitmap.recycle()
        return outFile
    }

    private fun drawIrreversiblyBlurredValue(target: Canvas, x: Float, baselineY: Float, value: String, paint: Paint) {
        val w = (paint.measureText(value) + 48f).toInt().coerceIn(220, 720)
        val h = 92
        val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)
        val maskedPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(140, 220, 230, 245)
            }
        rawCanvas.drawRoundRect(RectF(0f, 16f, w.toFloat(), 76f), 28f, 28f, maskedPaint)
        // Destructive 12× downscale + upscale produces irreversible smooth blur
        val tiny = Bitmap.createScaledBitmap(raw, (w / 12).coerceAtLeast(8), (h / 12).coerceAtLeast(4), true)
        val blurred = Bitmap.createScaledBitmap(tiny, w, h, true)
        target.drawBitmap(blurred, x - 6f, baselineY - 68f, null)
        raw.recycle()
        tiny.recycle()
        blurred.recycle()
    }

    fun localizeTitle(key: FinancialTitleKey, locale: AppLocale): String = if (locale == AppLocale.RU) {
        when (key) {
            FinancialTitleKey.STARTER -> "Новичок учёта"
            FinancialTitleKey.LIVE_ONCE -> "Живём один раз"
            FinancialTitleKey.ON_THE_EDGE -> "На грани"
            FinancialTitleKey.BUILDER -> "Строитель капитала"
            FinancialTitleKey.MONEY_MASTER -> "Мастер денег"
            FinancialTitleKey.FINANCIAL_NINJA -> "Финансовый ниндзя"
        }
    } else {
        when (key) {
            FinancialTitleKey.STARTER -> "Starter"
            FinancialTitleKey.LIVE_ONCE -> "Live Once"
            FinancialTitleKey.ON_THE_EDGE -> "On the Edge"
            FinancialTitleKey.BUILDER -> "Wealth Builder"
            FinancialTitleKey.MONEY_MASTER -> "Money Master"
            FinancialTitleKey.FINANCIAL_NINJA -> "Financial Ninja"
        }
    }

    fun localizeRank(key: DisciplineRankKey, locale: AppLocale): String = if (locale == AppLocale.RU) {
        when (key) {
            DisciplineRankKey.OBSERVER -> "Ранг: Наблюдатель"
            DisciplineRankKey.APPRENTICE -> "Ранг: Ученик"
            DisciplineRankKey.TRACKER -> "Ранг: Трекер"
            DisciplineRankKey.LEGEND -> "Ранг: Легенда дисциплины"
        }
    } else {
        when (key) {
            DisciplineRankKey.OBSERVER -> "Rank: Observer"
            DisciplineRankKey.APPRENTICE -> "Rank: Apprentice"
            DisciplineRankKey.TRACKER -> "Rank: Tracker"
            DisciplineRankKey.LEGEND -> "Rank: Discipline Legend"
        }
    }
}
