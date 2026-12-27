// Auto-generated from tokens.json by scripts/build-tokens.mjs. Do not edit manually.
package app.strata.design.tokens

/**
 * Full semantic color palette (ARGB 0xAARRGGBBL) for Light and Dark modes.
 */
data class StrataPaletteHex(
    val bgCanvas: Long,
    val bgSurface: Long,
    val bgElevated: Long,
    val bgGlass: Long,
    val surfaceQr: Long,
    val borderSubtle: Long,
    val borderStrong: Long,
    val borderGlow: Long,
    val textPrimary: Long,
    val textSecondary: Long,
    val textMuted: Long,
    val textOnAccent: Long,
    val accentBrand: Long,
    val accentSecondary: Long,
    val accentNeon: Long,
    val moneyIncome: Long,
    val moneyExpense: Long,
    val moneyCompensation: Long,
    val radarOk: Long,
    val radarWarn: Long,
    val radarExpired: Long,
    val debtLent: Long,
    val debtBorrowed: Long,
    val goalEnvelope: Long,
    val storyRingStart: Long,
    val storyRingMid: Long,
    val storyRingEnd: Long,
    val frostedBg: Long,
    val frostedBorder: Long
)

/**
 * Accent override tokens (aurora, hero gradient stops, flash veil, and brand accents).
 */
data class StrataAccentHex(
    val swatch: Long,
    val accentBrand: Long,
    val accentSecondary: Long,
    val accentNeon: Long,
    val textOnAccent: Long,
    val borderGlow: Long,
    val auroraA: Long,
    val auroraB: Long,
    val auroraC: Long,
    val auroraCurtainA: Long,
    val auroraCurtainA2: Long,
    val auroraCurtainB: Long,
    val auroraCurtainB2: Long,
    val auroraCurtainC: Long,
    val auroraCurtainC2: Long,
    val auroraHeroSurface: Long,
    val flashVeilMid: Long,
    val flashBloomMid: Long,
    val flashBloomOuter: Long,
    val heroGradientStops: List<Long>
)

/**
 * All 5 supported Strata accent palettes matching web `profiles.accent`.
 */
enum class StrataAccentKey(val wireName: String, val swatch: Long) {
    EMERALD("emerald", 0xFF10B981L),
    OCEAN("ocean", 0xFF0EA5E9L),
    AMETHYST("amethyst", 0xFF8B5CF6L),
    SUNSET("sunset", 0xFFF59E0BL),
    GRAPHITE("graphite", 0xFF64748BL);

    fun light(): StrataAccentHex = when (this) {
        EMERALD ->
            StrataAccentHex(
                swatch = 0xFF10B981L,
                accentBrand = 0xFF059669L,
                accentSecondary = 0xFF0891B2L,
                accentNeon = 0xFF10B981L,
                textOnAccent = 0xFFFFFFFFL,
                borderGlow = 0x40059669L,
                auroraA = 0x3810B981L,
                auroraB = 0x2E06B6D4L,
                auroraC = 0x1F6366F1L,
                auroraCurtainA = 0x6B10B981L,
                auroraCurtainA2 = 0x5706B6D4L,
                auroraCurtainB = 0x5C06B6D4L,
                auroraCurtainB2 = 0x476366F1L,
                auroraCurtainC = 0x6110B981L,
                auroraCurtainC2 = 0x47A7F3D0L,
                auroraHeroSurface = 0xFFFFFFFFL,
                flashVeilMid = 0xE0ECFDF5L,
                flashBloomMid = 0xD6A7F3D0L,
                flashBloomOuter = 0x6B22D3EEL,
                heroGradientStops = listOf(
                    0xFF047857L,
                    0xFF0D9488L,
                    0xFF0284C7L
                )
            )
        OCEAN ->
            StrataAccentHex(
                swatch = 0xFF0EA5E9L,
                accentBrand = 0xFF0284C7L,
                accentSecondary = 0xFF4F46E5L,
                accentNeon = 0xFF0EA5E9L,
                textOnAccent = 0xFFFFFFFFL,
                borderGlow = 0x400284C7L,
                auroraA = 0x380EA5E9L,
                auroraB = 0x2E3B82F6L,
                auroraC = 0x246366F1L,
                auroraCurtainA = 0x6B0EA5E9L,
                auroraCurtainA2 = 0x573B82F6L,
                auroraCurtainB = 0x5C3B82F6L,
                auroraCurtainB2 = 0x4D6366F1L,
                auroraCurtainC = 0x6138BDF8L,
                auroraCurtainC2 = 0x4DBFDBFEL,
                auroraHeroSurface = 0xFFFFFFFFL,
                flashVeilMid = 0xE6E0F2FEL,
                flashBloomMid = 0xD17DD3FCL,
                flashBloomOuter = 0x6B6366F1L,
                heroGradientStops = listOf(
                    0xFF0369A1L,
                    0xFF2563EBL,
                    0xFF4F46E5L
                )
            )
        AMETHYST ->
            StrataAccentHex(
                swatch = 0xFF8B5CF6L,
                accentBrand = 0xFF7C3AEDL,
                accentSecondary = 0xFFC026D3L,
                accentNeon = 0xFF8B5CF6L,
                textOnAccent = 0xFFFFFFFFL,
                borderGlow = 0x407C3AEDL,
                auroraA = 0x388B5CF6L,
                auroraB = 0x29C026D3L,
                auroraC = 0x246366F1L,
                auroraCurtainA = 0x6B8B5CF6L,
                auroraCurtainA2 = 0x52C026D3L,
                auroraCurtainB = 0x5CA855F7L,
                auroraCurtainB2 = 0x476366F1L,
                auroraCurtainC = 0x5C8B5CF6L,
                auroraCurtainC2 = 0x4DE9D5FFL,
                auroraHeroSurface = 0xFFFFFFFFL,
                flashVeilMid = 0xE6F3E8FFL,
                flashBloomMid = 0xD1D8B4FEL,
                flashBloomOuter = 0x66D946EFL,
                heroGradientStops = listOf(
                    0xFF5B21B6L,
                    0xFF7C3AEDL,
                    0xFFA21CAFL
                )
            )
        SUNSET ->
            StrataAccentHex(
                swatch = 0xFFF59E0BL,
                accentBrand = 0xFFB45309L,
                accentSecondary = 0xFFD97706L,
                accentNeon = 0xFFF59E0BL,
                textOnAccent = 0xFFFFFFFFL,
                borderGlow = 0x42D97706L,
                auroraA = 0x33F59E0BL,
                auroraB = 0x26D97706L,
                auroraC = 0x1CB45309L,
                auroraCurtainA = 0x61F59E0BL,
                auroraCurtainA2 = 0x4DFBBF24L,
                auroraCurtainB = 0x52D97706L,
                auroraCurtainB2 = 0x3DB45309L,
                auroraCurtainC = 0x57F59E0BL,
                auroraCurtainC2 = 0x52FDE68AL,
                auroraHeroSurface = 0xFFFFFFFFL,
                flashVeilMid = 0xE6FEF3C7L,
                flashBloomMid = 0xD6FDE68AL,
                flashBloomOuter = 0x6BF59E0BL,
                heroGradientStops = listOf(
                    0xFF78350FL,
                    0xFFB45309L,
                    0xFFD97706L
                )
            )
        GRAPHITE ->
            StrataAccentHex(
                swatch = 0xFF64748BL,
                accentBrand = 0xFF1F2937L,
                accentSecondary = 0xFF475569L,
                accentNeon = 0xFF334155L,
                textOnAccent = 0xFFFFFFFFL,
                borderGlow = 0x40475569L,
                auroraA = 0x2E64748BL,
                auroraB = 0x2994A3B8L,
                auroraC = 0x1F475569L,
                auroraCurtainA = 0x5764748BL,
                auroraCurtainA2 = 0x4794A3B8L,
                auroraCurtainB = 0x4D94A3B8L,
                auroraCurtainB2 = 0x3D475569L,
                auroraCurtainC = 0x5264748BL,
                auroraCurtainC2 = 0x47CBD5E1L,
                auroraHeroSurface = 0xFFFFFFFFL,
                flashVeilMid = 0xE6F1F5F9L,
                flashBloomMid = 0xD6CBD5E1L,
                flashBloomOuter = 0x6694A3B8L,
                heroGradientStops = listOf(
                    0xFF0F172AL,
                    0xFF1E293BL,
                    0xFF334155L
                )
            )
    }

    fun dark(): StrataAccentHex = when (this) {
        EMERALD ->
            StrataAccentHex(
                swatch = 0xFF10B981L,
                accentBrand = 0xFF10B981L,
                accentSecondary = 0xFF22D3EEL,
                accentNeon = 0xFF34D399L,
                textOnAccent = 0xFF04130DL,
                borderGlow = 0x4D10B981L,
                auroraA = 0x5734D399L,
                auroraB = 0x470EA5E9L,
                auroraC = 0x3810B981L,
                auroraCurtainA = 0xB810B981L,
                auroraCurtainA2 = 0x8F22D3EEL,
                auroraCurtainB = 0x9E22D3EEL,
                auroraCurtainB2 = 0x856366F1L,
                auroraCurtainC = 0xA810B981L,
                auroraCurtainC2 = 0x6BA7F3D0L,
                auroraHeroSurface = 0xFF0E1416L,
                flashVeilMid = 0x94A7F3D0L,
                flashBloomMid = 0xD6A7F3D0L,
                flashBloomOuter = 0x6B22D3EEL,
                heroGradientStops = listOf(
                    0x4734D399L,
                    0x330EA5E9L,
                    0xF516171AL
                )
            )
        OCEAN ->
            StrataAccentHex(
                swatch = 0xFF0EA5E9L,
                accentBrand = 0xFF38BDF8L,
                accentSecondary = 0xFF818CF8L,
                accentNeon = 0xFF0EA5E9L,
                textOnAccent = 0xFF04131EL,
                borderGlow = 0x4D38BDF8L,
                auroraA = 0x5238BDF8L,
                auroraB = 0x473B82F6L,
                auroraC = 0x3D6366F1L,
                auroraCurtainA = 0xB30EA5E9L,
                auroraCurtainA2 = 0x8F3B82F6L,
                auroraCurtainB = 0x9E3B82F6L,
                auroraCurtainB2 = 0x856366F1L,
                auroraCurtainC = 0xA338BDF8L,
                auroraCurtainC2 = 0x66A5B4FCL,
                auroraHeroSurface = 0xFF0D131CL,
                flashVeilMid = 0x8FBAE6FDL,
                flashBloomMid = 0xD67DD3FCL,
                flashBloomOuter = 0x6B818CF8L,
                heroGradientStops = listOf(
                    0x4738BDF8L,
                    0x386366F1L,
                    0xF516171AL
                )
            )
        AMETHYST ->
            StrataAccentHex(
                swatch = 0xFF8B5CF6L,
                accentBrand = 0xFFA78BFAL,
                accentSecondary = 0xFFE879F9L,
                accentNeon = 0xFF8B5CF6L,
                textOnAccent = 0xFF120B24L,
                borderGlow = 0x4DA78BFAL,
                auroraA = 0x52A78BFAL,
                auroraB = 0x3DD946EFL,
                auroraC = 0x3D6366F1L,
                auroraCurtainA = 0xB38B5CF6L,
                auroraCurtainA2 = 0x80D946EFL,
                auroraCurtainB = 0x9EA855F7L,
                auroraCurtainB2 = 0x806366F1L,
                auroraCurtainC = 0x9EA78BFAL,
                auroraCurtainC2 = 0x61E9D5FFL,
                auroraHeroSurface = 0xFF14111BL,
                flashVeilMid = 0x8FDDD6FEL,
                flashBloomMid = 0xD1D8B4FEL,
                flashBloomOuter = 0x6BE879F9L,
                heroGradientStops = listOf(
                    0x47A78BFAL,
                    0x2ED946EFL,
                    0xF516171AL
                )
            )
        SUNSET ->
            StrataAccentHex(
                swatch = 0xFFF59E0BL,
                accentBrand = 0xFFFBBF24L,
                accentSecondary = 0xFFF59E0BL,
                accentNeon = 0xFFFCD34DL,
                textOnAccent = 0xFF1C1202L,
                borderGlow = 0x4DFBBF24L,
                auroraA = 0x42F59E0BL,
                auroraB = 0x33D97706L,
                auroraC = 0x2E92400EL,
                auroraCurtainA = 0x9EF59E0BL,
                auroraCurtainA2 = 0x70FBBF24L,
                auroraCurtainB = 0x8AD97706L,
                auroraCurtainB2 = 0x6692400EL,
                auroraCurtainC = 0x8FFBBF24L,
                auroraCurtainC2 = 0x57FDE68AL,
                auroraHeroSurface = 0xFF16130DL,
                flashVeilMid = 0x8AFDE68AL,
                flashBloomMid = 0xD6FDE68AL,
                flashBloomOuter = 0x6BF59E0BL,
                heroGradientStops = listOf(
                    0x3DF59E0BL,
                    0x29B45309L,
                    0xF516171AL
                )
            )
        GRAPHITE ->
            StrataAccentHex(
                swatch = 0xFF64748BL,
                accentBrand = 0xFFE2E8F0L,
                accentSecondary = 0xFF94A3B8L,
                accentNeon = 0xFFCBD5E1L,
                textOnAccent = 0xFF0B0C0EL,
                borderGlow = 0x40E2E8F0L,
                auroraA = 0x3D94A3B8L,
                auroraB = 0x3864748BL,
                auroraC = 0x2E475569L,
                auroraCurtainA = 0x8094A3B8L,
                auroraCurtainA2 = 0x6B64748BL,
                auroraCurtainB = 0x7564748BL,
                auroraCurtainB2 = 0x61475569L,
                auroraCurtainC = 0x7A94A3B8L,
                auroraCurtainC2 = 0x4DE2E8F0L,
                auroraHeroSurface = 0xFF121316L,
                flashVeilMid = 0x85CBD5E1L,
                flashBloomMid = 0xD1E2E8F0L,
                flashBloomOuter = 0x6194A3B8L,
                heroGradientStops = listOf(
                    0x3894A3B8L,
                    0x2E475569L,
                    0xF516171AL
                )
            )
    }

    companion object {
        fun fromWireName(value: String?): StrataAccentKey = entries.firstOrNull { it.wireName == value } ?: EMERALD
    }
}

object StrataLightHex {
    const val BG_CANVAS: Long = 0xFFEEF1F6L
    const val BG_SURFACE: Long = 0xFFFFFFFFL
    const val BG_ELEVATED: Long = 0xFFEEF1F5L
    const val BG_GLASS: Long = 0xC7FFFFFFL
    const val SURFACE_QR: Long = 0xFFFFFFFFL
    const val BORDER_SUBTLE: Long = 0xFFE5E7EBL
    const val BORDER_STRONG: Long = 0xFFCBD5E1L
    const val BORDER_GLOW: Long = 0x40059669L
    const val TEXT_PRIMARY: Long = 0xFF0F1419L
    const val TEXT_SECONDARY: Long = 0xFF374151L
    const val TEXT_MUTED: Long = 0xFF6B7280L
    const val TEXT_ON_ACCENT: Long = 0xFFFFFFFFL
    const val ACCENT_BRAND: Long = 0xFF059669L
    const val ACCENT_SECONDARY: Long = 0xFF0891B2L
    const val ACCENT_NEON: Long = 0xFF10B981L
    const val MONEY_INCOME: Long = 0xFF059669L
    const val MONEY_EXPENSE: Long = 0xFFE11D48L
    const val MONEY_COMPENSATION: Long = 0xFF0284C7L
    const val RADAR_OK: Long = 0xFF10B981L
    const val RADAR_WARN: Long = 0xFFD97706L
    const val RADAR_EXPIRED: Long = 0xFFE11D48L
    const val DEBT_LENT: Long = 0xFF0284C7L
    const val DEBT_BORROWED: Long = 0xFFEA580CL
    const val GOAL_ENVELOPE: Long = 0xFF7C3AEDL
    const val STORY_RING_START: Long = 0xFF10B981L
    const val STORY_RING_MID: Long = 0xFF06B6D4L
    const val STORY_RING_END: Long = 0xFF4F46E5L
    const val FROSTED_BG: Long = 0xD1FFFFFFL
    const val FROSTED_BORDER: Long = 0x140F1419L

    fun toPalette(): StrataPaletteHex = StrataPaletteHex(
        bgCanvas = BG_CANVAS,
        bgSurface = BG_SURFACE,
        bgElevated = BG_ELEVATED,
        bgGlass = BG_GLASS,
        surfaceQr = SURFACE_QR,
        borderSubtle = BORDER_SUBTLE,
        borderStrong = BORDER_STRONG,
        borderGlow = BORDER_GLOW,
        textPrimary = TEXT_PRIMARY,
        textSecondary = TEXT_SECONDARY,
        textMuted = TEXT_MUTED,
        textOnAccent = TEXT_ON_ACCENT,
        accentBrand = ACCENT_BRAND,
        accentSecondary = ACCENT_SECONDARY,
        accentNeon = ACCENT_NEON,
        moneyIncome = MONEY_INCOME,
        moneyExpense = MONEY_EXPENSE,
        moneyCompensation = MONEY_COMPENSATION,
        radarOk = RADAR_OK,
        radarWarn = RADAR_WARN,
        radarExpired = RADAR_EXPIRED,
        debtLent = DEBT_LENT,
        debtBorrowed = DEBT_BORROWED,
        goalEnvelope = GOAL_ENVELOPE,
        storyRingStart = STORY_RING_START,
        storyRingMid = STORY_RING_MID,
        storyRingEnd = STORY_RING_END,
        frostedBg = FROSTED_BG,
        frostedBorder = FROSTED_BORDER
    )
}

object StrataDarkHex {
    const val BG_CANVAS: Long = 0xFF07080BL
    const val BG_SURFACE: Long = 0xFF16171AL
    const val BG_ELEVATED: Long = 0xFF212328L
    const val BG_GLASS: Long = 0x14FFFFFFL
    const val SURFACE_QR: Long = 0xFFFFFFFFL
    const val BORDER_SUBTLE: Long = 0x12FFFFFFL
    const val BORDER_STRONG: Long = 0x24FFFFFFL
    const val BORDER_GLOW: Long = 0x4D10B981L
    const val TEXT_PRIMARY: Long = 0xFFF4F5F6L
    const val TEXT_SECONDARY: Long = 0xFFC5C8CEL
    const val TEXT_MUTED: Long = 0xFF8A8F98L
    const val TEXT_ON_ACCENT: Long = 0xFF04130DL
    const val ACCENT_BRAND: Long = 0xFF10B981L
    const val ACCENT_SECONDARY: Long = 0xFF22D3EEL
    const val ACCENT_NEON: Long = 0xFF34D399L
    const val MONEY_INCOME: Long = 0xFF34D399L
    const val MONEY_EXPENSE: Long = 0xFFFB7185L
    const val MONEY_COMPENSATION: Long = 0xFF38BDF8L
    const val RADAR_OK: Long = 0xFF34D399L
    const val RADAR_WARN: Long = 0xFFFBBF24L
    const val RADAR_EXPIRED: Long = 0xFFFB7185L
    const val DEBT_LENT: Long = 0xFF38BDF8L
    const val DEBT_BORROWED: Long = 0xFFFB923CL
    const val GOAL_ENVELOPE: Long = 0xFFA78BFAL
    const val STORY_RING_START: Long = 0xFF10B981L
    const val STORY_RING_MID: Long = 0xFF22D3EEL
    const val STORY_RING_END: Long = 0xFF6366F1L
    const val FROSTED_BG: Long = 0xB80B0E12L
    const val FROSTED_BORDER: Long = 0x24FFFFFFL

    fun toPalette(): StrataPaletteHex = StrataPaletteHex(
        bgCanvas = BG_CANVAS,
        bgSurface = BG_SURFACE,
        bgElevated = BG_ELEVATED,
        bgGlass = BG_GLASS,
        surfaceQr = SURFACE_QR,
        borderSubtle = BORDER_SUBTLE,
        borderStrong = BORDER_STRONG,
        borderGlow = BORDER_GLOW,
        textPrimary = TEXT_PRIMARY,
        textSecondary = TEXT_SECONDARY,
        textMuted = TEXT_MUTED,
        textOnAccent = TEXT_ON_ACCENT,
        accentBrand = ACCENT_BRAND,
        accentSecondary = ACCENT_SECONDARY,
        accentNeon = ACCENT_NEON,
        moneyIncome = MONEY_INCOME,
        moneyExpense = MONEY_EXPENSE,
        moneyCompensation = MONEY_COMPENSATION,
        radarOk = RADAR_OK,
        radarWarn = RADAR_WARN,
        radarExpired = RADAR_EXPIRED,
        debtLent = DEBT_LENT,
        debtBorrowed = DEBT_BORROWED,
        goalEnvelope = GOAL_ENVELOPE,
        storyRingStart = STORY_RING_START,
        storyRingMid = STORY_RING_MID,
        storyRingEnd = STORY_RING_END,
        frostedBg = FROSTED_BG,
        frostedBorder = FROSTED_BORDER
    )
}

/**
 * Corner radii in density-independent pixels (dp).
 */
object StrataRadiiDp {
    const val CARD: Int = 24
    const val HERO: Int = 28
    const val PILL: Int = 9999
}

/**
 * Unified entry point for Strata design tokens.
 */
object StrataTokens {
    val light: StrataPaletteHex = StrataLightHex.toPalette()
    val dark: StrataPaletteHex = StrataDarkHex.toPalette()
    val accents: List<StrataAccentKey> = StrataAccentKey.entries

    fun palette(darkTheme: Boolean): StrataPaletteHex = if (darkTheme) dark else light

    fun accent(key: StrataAccentKey, darkTheme: Boolean): StrataAccentHex = if (darkTheme) key.dark() else key.light()
}
