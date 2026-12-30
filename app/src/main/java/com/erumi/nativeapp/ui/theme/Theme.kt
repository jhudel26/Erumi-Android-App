package com.erumi.nativeapp.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.erumi.nativeapp.core.common.Constants

private fun buildColorScheme(palette: ErumiColorPalette): ColorScheme = darkColorScheme(
    primary = palette.primary,
    onPrimary = palette.background,
    primaryContainer = palette.primaryDark,
    onPrimaryContainer = palette.primaryText,
    secondary = palette.secondary,
    onSecondary = palette.background,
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
    onError = palette.primaryText
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ErumiTheme(
    appTheme: String = Constants.DEFAULT_APP_THEME,
    content: @Composable () -> Unit
) {
    val palette = if (appTheme.equals(Constants.THEME_OLED_BLACK, ignoreCase = true)) {
        OledBlackPalette
    } else {
        DarkCinemaPalette
    }

    val colorScheme = buildColorScheme(palette)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            if (ErumiColorsHolder.current != palette) {
                ErumiColorsHolder.current = palette
            }
            val activity = view.context.findActivity() ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    CompositionLocalProvider(LocalErumiColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
