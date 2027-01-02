package com.erumi.nativeapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.erumi.nativeapp.core.common.Constants

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM(Constants.THEME_MODE_SYSTEM, "System"),
    LIGHT(Constants.THEME_MODE_LIGHT, "Light"),
    DARK(Constants.THEME_MODE_DARK, "Dark");

    companion object {
        fun fromKey(raw: String?): ThemeMode = when (raw?.trim()?.lowercase(java.util.Locale.US)) {
            Constants.THEME_MODE_SYSTEM -> SYSTEM
            Constants.THEME_MODE_LIGHT -> LIGHT
            Constants.THEME_MODE_DARK -> DARK
            else -> DARK
        }
    }
}

enum class AppThemePreset(
    val id: String,
    val displayName: String,
    val description: String
) {
    MONOCHROME(
        id = Constants.THEME_MONOCHROME,
        displayName = "Monochrome",
        description = "Pure black & white minimalism"
    ),
    MIDNIGHT_TEAL(
        id = Constants.THEME_MIDNIGHT_TEAL,
        displayName = "Midnight Teal",
        description = "Deep charcoal with teal accents"
    ),
    ARCTIC_LIGHT(
        id = Constants.THEME_ARCTIC_LIGHT,
        displayName = "Arctic Light",
        description = "Crisp slate & subtle blue"
    ),
    GRAPHITE(
        id = Constants.THEME_GRAPHITE,
        displayName = "Graphite",
        description = "Neutral silver & muted orange"
    ),
    EMERALD(
        id = Constants.THEME_EMERALD,
        displayName = "Emerald",
        description = "Forest dark with emerald tone"
    ),
    CRIMSON(
        id = Constants.THEME_CRIMSON,
        displayName = "Crimson",
        description = "Obsidian with refined crimson"
    );

    companion object {
        fun fromKey(raw: String?): AppThemePreset {
            val normalized = raw?.trim()?.lowercase(java.util.Locale.US).orEmpty()
            return when (normalized) {
                "monochrome", "oled black" -> MONOCHROME
                "midnight teal", "dark cinema" -> MIDNIGHT_TEAL
                "arctic light", "arctic" -> ARCTIC_LIGHT
                "graphite" -> GRAPHITE
                "emerald" -> EMERALD
                "crimson" -> CRIMSON
                else -> MIDNIGHT_TEAL
            }
        }
    }
}

@Immutable
data class ErumiColorPalette(
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val cardBg: Color,
    val primary: Color,
    val primaryHover: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val primaryDark: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val muted: Color,
    val border: Color,
    val hairline: Color,
    val success: Color,
    val gold: Color,
    val error: Color,
    val onError: Color,
    val scrim: Color,
    val isLight: Boolean
)

// --- 1. Monochrome ---
val MonochromeDarkPalette = ErumiColorPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0A),
    elevatedSurface = Color(0xFF121212),
    cardBg = Color(0xFF191919),
    primary = Color(0xFFFFFFFF),
    primaryHover = Color(0xFFE5E5E5),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFFD4D4D4),
    onSecondary = Color(0xFF0A0A0A),
    primaryDark = Color(0xFF262626),
    primaryText = Color(0xFFFFFFFF),
    secondaryText = Color(0xFFA3A3A3),
    muted = Color(0xFF7D7D7D),
    border = Color(0xFF2A2A2A),
    hairline = Color(0xFF1F1F1F),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

val MonochromeLightPalette = ErumiColorPalette(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFAFAFA),
    elevatedSurface = Color(0xFFF3F3F3),
    cardBg = Color(0xFFECECEC),
    primary = Color(0xFF0A0A0A),
    primaryHover = Color(0xFF262626),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF404040),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFE5E5E5),
    primaryText = Color(0xFF0A0A0A),
    secondaryText = Color(0xFF525252),
    muted = Color(0xFF6B6B6B),
    border = Color(0xFFD9D9D9),
    hairline = Color(0xFFE6E6E6),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = true
)

// --- 2. Midnight Teal (refined default) ---
val MidnightTealDarkPalette = ErumiColorPalette(
    background = Color(0xFF0B0F12),
    surface = Color(0xFF10161B),
    elevatedSurface = Color(0xFF161F26),
    cardBg = Color(0xFF1C2730),
    primary = Color(0xFF14B8A6),
    primaryHover = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF04211E),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF052420),
    primaryDark = Color(0xFF0F766E),
    primaryText = Color(0xFFF1F6F8),
    secondaryText = Color(0xFF9CB0BC),
    muted = Color(0xFF748A98),
    border = Color(0xFF24323D),
    hairline = Color(0xFF1C2730),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

val MidnightTealLightPalette = ErumiColorPalette(
    background = Color(0xFFF6FAFA),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFECF3F3),
    cardBg = Color(0xFFE4EEEE),
    primary = Color(0xFF0F766E),
    primaryHover = Color(0xFF115E59),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFCCFBF1),
    primaryText = Color(0xFF0D1B1E),
    secondaryText = Color(0xFF445C62),
    muted = Color(0xFF5C757B),
    border = Color(0xFFCBDCDB),
    hairline = Color(0xFFDEEAEA),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF071112),
    isLight = true
)

// --- 3. Arctic Light ---
val ArcticLightPalette = ErumiColorPalette(
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFF1F5F9),
    cardBg = Color(0xFFE8EEF5),
    primary = Color(0xFF2563EB),
    primaryHover = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF3B82F6),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFDBEAFE),
    primaryText = Color(0xFF0F172A),
    secondaryText = Color(0xFF475569),
    muted = Color(0xFF64748B),
    border = Color(0xFFCBD5E1),
    hairline = Color(0xFFE2E8F0),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF0B1220),
    isLight = true
)

val ArcticDarkPalette = ErumiColorPalette(
    background = Color(0xFF0B1120),
    surface = Color(0xFF11192C),
    elevatedSurface = Color(0xFF17223A),
    cardBg = Color(0xFF1E2B47),
    primary = Color(0xFF60A5FA),
    primaryHover = Color(0xFF93C5FD),
    onPrimary = Color(0xFF081326),
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF081326),
    primaryDark = Color(0xFF1E3A8A),
    primaryText = Color(0xFFF1F5F9),
    secondaryText = Color(0xFF94A3B8),
    muted = Color(0xFF6E819B),
    border = Color(0xFF283755),
    hairline = Color(0xFF1E2A42),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

// --- 4. Graphite ---
val GraphiteDarkPalette = ErumiColorPalette(
    background = Color(0xFF111214),
    surface = Color(0xFF17191D),
    elevatedSurface = Color(0xFF1E2127),
    cardBg = Color(0xFF252931),
    primary = Color(0xFFE88A3E),
    primaryHover = Color(0xFFF1A361),
    onPrimary = Color(0xFF1C0E03),
    secondary = Color(0xFFF0B47E),
    onSecondary = Color(0xFF1C0E03),
    primaryDark = Color(0xFF7C3A0B),
    primaryText = Color(0xFFECEEF1),
    secondaryText = Color(0xFFA0A6B0),
    muted = Color(0xFF777E89),
    border = Color(0xFF313640),
    hairline = Color(0xFF262A32),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

val GraphiteLightPalette = ErumiColorPalette(
    background = Color(0xFFF7F7F8),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFF0F1F3),
    cardBg = Color(0xFFE6E8EC),
    primary = Color(0xFFB45309),
    primaryHover = Color(0xFF92400E),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFC26415),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFFFEDD5),
    primaryText = Color(0xFF181A1F),
    secondaryText = Color(0xFF525760),
    muted = Color(0xFF696F78),
    border = Color(0xFFD1D5DB),
    hairline = Color(0xFFE4E6EA),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF0C0D0F),
    isLight = true
)

// --- 5. Emerald ---
val EmeraldDarkPalette = ErumiColorPalette(
    background = Color(0xFF07110D),
    surface = Color(0xFF0C1813),
    elevatedSurface = Color(0xFF12231C),
    cardBg = Color(0xFF182E25),
    primary = Color(0xFF10B981),
    primaryHover = Color(0xFF34D399),
    onPrimary = Color(0xFF032116),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF032116),
    primaryDark = Color(0xFF065F46),
    primaryText = Color(0xFFECFDF5),
    secondaryText = Color(0xFF97B8A9),
    muted = Color(0xFF6D8E7F),
    border = Color(0xFF213B30),
    hairline = Color(0xFF192E25),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

val EmeraldLightPalette = ErumiColorPalette(
    background = Color(0xFFF5FAF7),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFECF4F0),
    cardBg = Color(0xFFE1EDE7),
    primary = Color(0xFF047857),
    primaryHover = Color(0xFF065F46),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF059669),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFD1FAE5),
    primaryText = Color(0xFF0D2018),
    secondaryText = Color(0xFF3E5F50),
    muted = Color(0xFF567668),
    border = Color(0xFFC5DACF),
    hairline = Color(0xFFDBEBE3),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF06110C),
    isLight = true
)

// --- 6. Crimson ---
val CrimsonDarkPalette = ErumiColorPalette(
    background = Color(0xFF0E0A0B),
    surface = Color(0xFF151012),
    elevatedSurface = Color(0xFF1E1618),
    cardBg = Color(0xFF271C1F),
    primary = Color(0xFFF43F5E),
    primaryHover = Color(0xFFFB7185),
    onPrimary = Color(0xFF1F0308),
    secondary = Color(0xFFFDA4AF),
    onSecondary = Color(0xFF1F0308),
    primaryDark = Color(0xFF881337),
    primaryText = Color(0xFFFAF6F7),
    secondaryText = Color(0xFFBCAFB2),
    muted = Color(0xFF8F8184),
    border = Color(0xFF34272A),
    hairline = Color(0xFF271D20),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
    isLight = false
)

val CrimsonLightPalette = ErumiColorPalette(
    background = Color(0xFFFCF9FA),
    surface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFF5EEF0),
    cardBg = Color(0xFFECE2E5),
    primary = Color(0xFFBE123C),
    primaryHover = Color(0xFF9F1239),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFE11D48),
    onSecondary = Color(0xFFFFFFFF),
    primaryDark = Color(0xFFFFE4E6),
    primaryText = Color(0xFF1B1013),
    secondaryText = Color(0xFF5E4B50),
    muted = Color(0xFF786368),
    border = Color(0xFFDBCBD0),
    hairline = Color(0xFFEBE0E3),
    success = Color(0xFF15803D),
    gold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    scrim = Color(0xFF14080B),
    isLight = true
)

// Backwards-compatible aliases
val DarkCinemaPalette = MidnightTealDarkPalette
val OledBlackPalette = MonochromeDarkPalette

fun resolvePalette(preset: AppThemePreset, isDark: Boolean): ErumiColorPalette = when (preset) {
    AppThemePreset.MONOCHROME -> if (isDark) MonochromeDarkPalette else MonochromeLightPalette
    AppThemePreset.MIDNIGHT_TEAL -> if (isDark) MidnightTealDarkPalette else MidnightTealLightPalette
    AppThemePreset.ARCTIC_LIGHT -> if (isDark) ArcticDarkPalette else ArcticLightPalette
    AppThemePreset.GRAPHITE -> if (isDark) GraphiteDarkPalette else GraphiteLightPalette
    AppThemePreset.EMERALD -> if (isDark) EmeraldDarkPalette else EmeraldLightPalette
    AppThemePreset.CRIMSON -> if (isDark) CrimsonDarkPalette else CrimsonLightPalette
}

fun resolveIsDark(mode: ThemeMode, systemIsDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemIsDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

object ErumiColorsHolder {
    var current by mutableStateOf(MidnightTealDarkPalette)
}

val LocalErumiColors = staticCompositionLocalOf { MidnightTealDarkPalette }

// Reactive global tokens backed by active theme palette
val BgMain: Color get() = ErumiColorsHolder.current.background
val BgSurface: Color get() = ErumiColorsHolder.current.surface
val BgSurfaceElevated: Color get() = ErumiColorsHolder.current.elevatedSurface
val BgCard: Color get() = ErumiColorsHolder.current.cardBg

val TealPrimary: Color get() = ErumiColorsHolder.current.primary
val TealHover: Color get() = ErumiColorsHolder.current.primaryHover
val TealLight: Color get() = ErumiColorsHolder.current.secondary
val TealDark: Color get() = ErumiColorsHolder.current.primaryDark

val TextPrimary: Color get() = ErumiColorsHolder.current.primaryText
val TextSecondary: Color get() = ErumiColorsHolder.current.secondaryText
val TextDim: Color get() = ErumiColorsHolder.current.muted

val BorderSubtle: Color get() = ErumiColorsHolder.current.border
val SuccessGreen: Color get() = ErumiColorsHolder.current.success
val WarningAmber: Color get() = ErumiColorsHolder.current.gold
val DangerRed: Color get() = ErumiColorsHolder.current.error

// Semantic aliases
val ErumiBackground: Color get() = ErumiColorsHolder.current.background
val ErumiSurface: Color get() = ErumiColorsHolder.current.surface
val ErumiElevatedSurface: Color get() = ErumiColorsHolder.current.elevatedSurface
val ErumiCardBg: Color get() = ErumiColorsHolder.current.cardBg
val ErumiPrimary: Color get() = ErumiColorsHolder.current.primary
val ErumiOnPrimary: Color get() = ErumiColorsHolder.current.onPrimary
val ErumiSecondary: Color get() = ErumiColorsHolder.current.secondary
val ErumiOnSecondary: Color get() = ErumiColorsHolder.current.onSecondary
val ErumiPrimaryText: Color get() = ErumiColorsHolder.current.primaryText
val ErumiSecondaryText: Color get() = ErumiColorsHolder.current.secondaryText
val ErumiMuted: Color get() = ErumiColorsHolder.current.muted
val ErumiBorder: Color get() = ErumiColorsHolder.current.border
val ErumiHairline: Color get() = ErumiColorsHolder.current.hairline
val ErumiSuccess: Color get() = ErumiColorsHolder.current.success
val ErumiGold: Color get() = ErumiColorsHolder.current.gold
val ErumiError: Color get() = ErumiColorsHolder.current.error
val ErumiOnError: Color get() = ErumiColorsHolder.current.onError
val ErumiScrim: Color get() = ErumiColorsHolder.current.scrim
val ErumiIsLight: Boolean get() = ErumiColorsHolder.current.isLight
