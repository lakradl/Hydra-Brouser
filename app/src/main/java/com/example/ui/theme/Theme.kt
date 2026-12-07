package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

@Immutable
data class HydraExtendedColors(
    val isDark: Boolean,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val incognitoBar: Color,
    val incognitoOnBar: Color
)

private val HydraLightColorScheme = lightColorScheme(
    primary = HydraLightTokens.Primary,
    onPrimary = HydraLightTokens.OnPrimary,
    primaryContainer = HydraLightTokens.PrimaryContainer,
    onPrimaryContainer = HydraLightTokens.OnPrimaryContainer,
    secondary = HydraLightTokens.Secondary,
    onSecondary = HydraLightTokens.OnSecondary,
    secondaryContainer = HydraLightTokens.SecondaryContainer,
    onSecondaryContainer = HydraLightTokens.OnSecondaryContainer,
    tertiary = HydraLightTokens.Tertiary,
    onTertiary = HydraLightTokens.OnTertiary,
    tertiaryContainer = HydraLightTokens.TertiaryContainer,
    onTertiaryContainer = HydraLightTokens.OnTertiaryContainer,
    background = HydraLightTokens.Background,
    onBackground = HydraLightTokens.OnBackground,
    surface = HydraLightTokens.Surface,
    onSurface = HydraLightTokens.OnSurface,
    surfaceVariant = HydraLightTokens.SurfaceVariant,
    onSurfaceVariant = HydraLightTokens.OnSurfaceVariant,
    surfaceContainerLow = HydraLightTokens.SurfaceContainerLow,
    surfaceContainer = HydraLightTokens.SurfaceContainer,
    surfaceContainerHigh = HydraLightTokens.SurfaceContainerHigh,
    surfaceContainerHighest = HydraLightTokens.SurfaceContainerHighest,
    outline = HydraLightTokens.Outline,
    outlineVariant = HydraLightTokens.OutlineVariant,
    error = HydraLightTokens.Error,
    onError = HydraLightTokens.OnError,
    errorContainer = HydraLightTokens.ErrorContainer,
    onErrorContainer = HydraLightTokens.OnErrorContainer
)

private val HydraDarkColorScheme = darkColorScheme(
    primary = HydraDarkTokens.Primary,
    onPrimary = HydraDarkTokens.OnPrimary,
    primaryContainer = HydraDarkTokens.PrimaryContainer,
    onPrimaryContainer = HydraDarkTokens.OnPrimaryContainer,
    secondary = HydraDarkTokens.Secondary,
    onSecondary = HydraDarkTokens.OnSecondary,
    secondaryContainer = HydraDarkTokens.SecondaryContainer,
    onSecondaryContainer = HydraDarkTokens.OnSecondaryContainer,
    tertiary = HydraDarkTokens.Tertiary,
    onTertiary = HydraDarkTokens.OnTertiary,
    tertiaryContainer = HydraDarkTokens.TertiaryContainer,
    onTertiaryContainer = HydraDarkTokens.OnTertiaryContainer,
    background = HydraDarkTokens.Background,
    onBackground = HydraDarkTokens.OnBackground,
    surface = HydraDarkTokens.Surface,
    onSurface = HydraDarkTokens.OnSurface,
    surfaceVariant = HydraDarkTokens.SurfaceVariant,
    onSurfaceVariant = HydraDarkTokens.OnSurfaceVariant,
    surfaceContainerLow = HydraDarkTokens.SurfaceContainerLow,
    surfaceContainer = HydraDarkTokens.SurfaceContainer,
    surfaceContainerHigh = HydraDarkTokens.SurfaceContainerHigh,
    surfaceContainerHighest = HydraDarkTokens.SurfaceContainerHighest,
    outline = HydraDarkTokens.Outline,
    outlineVariant = HydraDarkTokens.OutlineVariant,
    error = HydraDarkTokens.Error,
    onError = HydraDarkTokens.OnError,
    errorContainer = HydraDarkTokens.ErrorContainer,
    onErrorContainer = HydraDarkTokens.OnErrorContainer
)

private val LightExtendedColors = HydraExtendedColors(
    isDark = false,
    success = HydraLightTokens.Success,
    successContainer = HydraLightTokens.SuccessContainer,
    onSuccessContainer = HydraLightTokens.OnSuccessContainer,
    warning = HydraLightTokens.Warning,
    warningContainer = HydraLightTokens.WarningContainer,
    onWarningContainer = HydraLightTokens.OnWarningContainer,
    incognitoBar = HydraLightTokens.IncognitoBar,
    incognitoOnBar = HydraLightTokens.IncognitoOnBar
)

private val DarkExtendedColors = HydraExtendedColors(
    isDark = true,
    success = HydraDarkTokens.Success,
    successContainer = HydraDarkTokens.SuccessContainer,
    onSuccessContainer = HydraDarkTokens.OnSuccessContainer,
    warning = HydraDarkTokens.Warning,
    warningContainer = HydraDarkTokens.WarningContainer,
    onWarningContainer = HydraDarkTokens.OnWarningContainer,
    incognitoBar = HydraDarkTokens.IncognitoBar,
    incognitoOnBar = HydraDarkTokens.IncognitoOnBar
)

val LocalHydraExtendedColors = staticCompositionLocalOf { LightExtendedColors }

object HydraTheme {
    val extendedColors: HydraExtendedColors
        @Composable
        get() = LocalHydraExtendedColors.current
}

@Composable
fun HydraBrowserTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) HydraDarkColorScheme else HydraLightColorScheme
    val extended = if (useDarkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDarkTheme
            insetsController.isAppearanceLightNavigationBars = !useDarkTheme
        }
    }

    CompositionLocalProvider(LocalHydraExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HydraTypography,
            content = content
        )
    }
}
