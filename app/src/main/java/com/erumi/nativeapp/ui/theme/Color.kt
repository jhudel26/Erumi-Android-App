package com.erumi.nativeapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ErumiColorPalette(
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val cardBg: Color,
    val primary: Color,
    val primaryHover: Color,
    val secondary: Color,
    val primaryDark: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val muted: Color,
    val border: Color,
    val hairline: Color,
    val success: Color,
    val gold: Color,
    val error: Color
)

// Obsidian Editorial Cinema Teal (refined default)
val DarkCinemaPalette = ErumiColorPalette(
    background = Color(0xFF070B0F),
    surface = Color(0xFF0D131A),
    elevatedSurface = Color(0xFF141D26),
    cardBg = Color(0xFF1A2430),
    primary = Color(0xFF14B8A6),
    primaryHover = Color(0xFF2DD4BF),
    secondary = Color(0xFF5EEAD4),
    primaryDark = Color(0xFF0F766E),
    primaryText = Color(0xFFF4F8FB),
    secondaryText = Color(0xFF9FB2C2),
    muted = Color(0xFF708699),
    border = Color(0xFF212D3A),
    hairline = Color(0xFF1B2632),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFEF4444)
)

// True AMOLED Pure Black preset
val OledBlackPalette = ErumiColorPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF07090C),
    elevatedSurface = Color(0xFF0F141A),
    cardBg = Color(0xFF151C24),
    primary = Color(0xFF14B8A6),
    primaryHover = Color(0xFF2DD4BF),
    secondary = Color(0xFF5EEAD4),
    primaryDark = Color(0xFF0F766E),
    primaryText = Color(0xFFF5F9FC),
    secondaryText = Color(0xFF9EB1C1),
    muted = Color(0xFF708596),
    border = Color(0xFF1C2530),
    hairline = Color(0xFF151D26),
    success = Color(0xFF22C55E),
    gold = Color(0xFFF59E0B),
    error = Color(0xFFEF4444)
)

object ErumiColorsHolder {
    var current by mutableStateOf(DarkCinemaPalette)
}

val LocalErumiColors = staticCompositionLocalOf { DarkCinemaPalette }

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
val ErumiSecondary: Color get() = ErumiColorsHolder.current.secondary
val ErumiPrimaryText: Color get() = ErumiColorsHolder.current.primaryText
val ErumiSecondaryText: Color get() = ErumiColorsHolder.current.secondaryText
val ErumiMuted: Color get() = ErumiColorsHolder.current.muted
val ErumiBorder: Color get() = ErumiColorsHolder.current.border
val ErumiHairline: Color get() = ErumiColorsHolder.current.hairline
val ErumiSuccess: Color get() = ErumiColorsHolder.current.success
val ErumiGold: Color get() = ErumiColorsHolder.current.gold
val ErumiError: Color get() = ErumiColorsHolder.current.error
