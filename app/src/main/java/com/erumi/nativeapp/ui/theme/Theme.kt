package com.erumi.nativeapp.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.erumi.nativeapp.core.common.Constants

private const val THEME_ANIM_MS = 240

private fun buildColorScheme(palette: ErumiColorPalette): ColorScheme {
    return if (palette.isLight) {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryDark,
            onPrimaryContainer = palette.primaryText,
            secondary = palette.secondary,
            onSecondary = palette.onSecondary,
            secondaryContainer = palette.cardBg,
            onSecondaryContainer = palette.primaryText,
            tertiary = palette.gold,
            onTertiary = Color.White,
            background = palette.background,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.elevatedSurface,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.border,
            outlineVariant = palette.hairline,
            error = palette.error,
            onError = palette.onError,
            scrim = palette.scrim
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryDark,
            onPrimaryContainer = palette.primaryText,
            secondary = palette.secondary,
            onSecondary = palette.onSecondary,
            secondaryContainer = palette.cardBg,
            onSecondaryContainer = palette.primaryText,
            tertiary = palette.gold,
            onTertiary = palette.background,
            background = palette.background,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.elevatedSurface,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.border,
            outlineVariant = palette.hairline,
            error = palette.error,
            onError = palette.onError,
            scrim = palette.scrim
        )
    }
}

@Composable
private fun animatePalette(target: ErumiColorPalette): ErumiColorPalette {
    val spec = remember { tween<Color>(durationMillis = THEME_ANIM_MS) }
    val background by animateColorAsState(target.background, spec, label = "themeBg")
    val surface by animateColorAsState(target.surface, spec, label = "themeSurface")
    val elevatedSurface by animateColorAsState(target.elevatedSurface, spec, label = "themeElevated")
    val cardBg by animateColorAsState(target.cardBg, spec, label = "themeCardBg")
    val primary by animateColorAsState(target.primary, spec, label = "themePrimary")
    val primaryHover by animateColorAsState(target.primaryHover, spec, label = "themePrimaryHover")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "themeOnPrimary")
    val secondary by animateColorAsState(target.secondary, spec, label = "themeSecondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "themeOnSecondary")
    val primaryDark by animateColorAsState(target.primaryDark, spec, label = "themePrimaryDark")
    val primaryText by animateColorAsState(target.primaryText, spec, label = "themePrimaryText")
    val secondaryText by animateColorAsState(target.secondaryText, spec, label = "themeSecondaryText")
    val muted by animateColorAsState(target.muted, spec, label = "themeMuted")
    val border by animateColorAsState(target.border, spec, label = "themeBorder")
    val hairline by animateColorAsState(target.hairline, spec, label = "themeHairline")
    val success by animateColorAsState(target.success, spec, label = "themeSuccess")
    val gold by animateColorAsState(target.gold, spec, label = "themeGold")
    val error by animateColorAsState(target.error, spec, label = "themeError")
    val onError by animateColorAsState(target.onError, spec, label = "themeOnError")
    val scrim by animateColorAsState(target.scrim, spec, label = "themeScrim")

    return ErumiColorPalette(
        background = background,
        surface = surface,
        elevatedSurface = elevatedSurface,
        cardBg = cardBg,
        primary = primary,
        primaryHover = primaryHover,
        onPrimary = onPrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        primaryDark = primaryDark,
        primaryText = primaryText,
        secondaryText = secondaryText,
        muted = muted,
        border = border,
        hairline = hairline,
        success = success,
        gold = gold,
        error = error,
        onError = onError,
        scrim = scrim,
        isLight = target.isLight
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ErumiTheme(
    appTheme: String = Constants.DEFAULT_APP_THEME,
    themeMode: String = Constants.DEFAULT_THEME_MODE,
    content: @Composable () -> Unit
) {
    val preset = AppThemePreset.fromKey(appTheme)
    val mode = ThemeMode.fromKey(themeMode)
    val systemIsDark = isSystemInDarkTheme()
    val isDark = resolveIsDark(mode, systemIsDark)
    val targetPalette = resolvePalette(preset, isDark)
    val palette = animatePalette(targetPalette)

    if (ErumiColorsHolder.current != palette) {
        ErumiColorsHolder.current = palette
    }
    val colorScheme = remember(palette) { buildColorScheme(palette) }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity() ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = palette.isLight
            insetsController.isAppearanceLightNavigationBars = palette.isLight
        }
    }

    CompositionLocalProvider(LocalErumiColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ErumiShapes,
            content = content
        )
    }
}
