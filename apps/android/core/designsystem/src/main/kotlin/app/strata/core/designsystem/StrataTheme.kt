package app.strata.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.strata.core.model.AccentPalette
import app.strata.core.model.ThemeMode
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens

@Immutable
data class StrataColors(
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val bgGlass: Color,
    val frostedBg: Color,
    val frostedBorder: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val borderGlow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textOnAccent: Color,
    val accentBrand: Color,
    val accentSecondary: Color,
    val accentNeon: Color,
    val moneyIncome: Color,
    val moneyExpense: Color,
    val moneyCompensation: Color,
    val radarOk: Color,
    val radarWarn: Color,
    val radarExpired: Color,
    val debtLent: Color,
    val debtBorrowed: Color,
    val goalEnvelope: Color,
    val storyRingStart: Color,
    val storyRingMid: Color,
    val storyRingEnd: Color,
    val auroraA: Color,
    val auroraB: Color,
    val auroraC: Color,
    val auroraHeroSurface: Color,
    val heroGradientStops: List<Color>
)

fun strataColorsFor(darkTheme: Boolean, accent: AccentPalette): StrataColors {
    val palette = StrataTokens.palette(darkTheme)
    val accentKey = accent.toTokenKey()
    val accentTokens = StrataTokens.accent(accentKey, darkTheme)
    return StrataColors(
        isDark = darkTheme,
        bgCanvas = Color(palette.bgCanvas),
        bgSurface = Color(palette.bgSurface),
        bgElevated = Color(palette.bgElevated),
        bgGlass = Color(palette.bgGlass),
        frostedBg = Color(palette.frostedBg),
        frostedBorder = Color(palette.frostedBorder),
        borderSubtle = Color(palette.borderSubtle),
        borderStrong = Color(palette.borderStrong),
        borderGlow = Color(accentTokens.borderGlow),
        textPrimary = Color(palette.textPrimary),
        textSecondary = Color(palette.textSecondary),
        textMuted = Color(palette.textMuted),
        textOnAccent = Color(accentTokens.textOnAccent),
        accentBrand = Color(accentTokens.accentBrand),
        accentSecondary = Color(accentTokens.accentSecondary),
        accentNeon = Color(accentTokens.accentNeon),
        moneyIncome = Color(palette.moneyIncome),
        moneyExpense = Color(palette.moneyExpense),
        moneyCompensation = Color(palette.moneyCompensation),
        radarOk = Color(palette.radarOk),
        radarWarn = Color(palette.radarWarn),
        radarExpired = Color(palette.radarExpired),
        debtLent = Color(palette.debtLent),
        debtBorrowed = Color(palette.debtBorrowed),
        goalEnvelope = Color(palette.goalEnvelope),
        storyRingStart = Color(palette.storyRingStart),
        storyRingMid = Color(palette.storyRingMid),
        storyRingEnd = Color(palette.storyRingEnd),
        auroraA = Color(accentTokens.auroraA),
        auroraB = Color(accentTokens.auroraB),
        auroraC = Color(accentTokens.auroraC),
        auroraHeroSurface = Color(accentTokens.auroraHeroSurface),
        heroGradientStops = accentTokens.heroGradientStops.map { Color(it) }
    )
}

fun AccentPalette.toTokenKey(): StrataAccentKey = StrataAccentKey.fromWireName(wireName)

val LocalStrataColors = staticCompositionLocalOf { strataColorsFor(darkTheme = true, accent = AccentPalette.EMERALD) }
val LocalPrivacyBlur = staticCompositionLocalOf { false }

private val StrataTypography =
    Typography(
        displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
    )

object StrataTheme {
    val colors: StrataColors
        @Composable get() = LocalStrataColors.current

    val privacyBlur: Boolean
        @Composable get() = LocalPrivacyBlur.current
}

@Composable
fun StrataTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentPalette = AccentPalette.EMERALD,
    privacyBlur: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme =
        when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    val strataColors = strataColorsFor(darkTheme = darkTheme, accent = accent)
    val materialScheme =
        if (darkTheme) {
            darkColorScheme(
                primary = strataColors.accentBrand,
                onPrimary = strataColors.textOnAccent,
                secondary = strataColors.accentSecondary,
                background = strataColors.bgCanvas,
                onBackground = strataColors.textPrimary,
                surface = strataColors.bgSurface,
                onSurface = strataColors.textPrimary,
                surfaceVariant = strataColors.bgElevated,
                onSurfaceVariant = strataColors.textSecondary,
                outline = strataColors.borderStrong,
                outlineVariant = strataColors.borderSubtle,
                error = strataColors.moneyExpense
            )
        } else {
            lightColorScheme(
                primary = strataColors.accentBrand,
                onPrimary = strataColors.textOnAccent,
                secondary = strataColors.accentSecondary,
                background = strataColors.bgCanvas,
                onBackground = strataColors.textPrimary,
                surface = strataColors.bgSurface,
                onSurface = strataColors.textPrimary,
                surfaceVariant = strataColors.bgElevated,
                onSurfaceVariant = strataColors.textSecondary,
                outline = strataColors.borderStrong,
                outlineVariant = strataColors.borderSubtle,
                error = strataColors.moneyExpense
            )
        }

    CompositionLocalProvider(
        LocalStrataColors provides strataColors,
        LocalPrivacyBlur provides privacyBlur
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = StrataTypography,
            content = content
        )
    }
}
