package ru.electrocalc.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/* Вспомогательные оттенки объявлены ДО схем, которые на них ссыляются:
   в Kotlin top-level val инициализируются сверху вниз. */
private val VoltLight = Color(0xFF4A97D6)      // осветлённый вольт для тёмной темы
private val SuccessDark = Color(0xFF2FBF71)    // зелёный успеха для тёмной темы
private val VoltContainerLight = Volt.copy(alpha = 0.12f)
private val VoltContainerDark = Volt.copy(alpha = 0.22f)
private val CopperContainerLight = CopperLight.copy(alpha = 0.16f)
private val CopperContainerDark = CopperPrimary.copy(alpha = 0.28f)

private val LightColors = lightColorScheme(
    primary = CopperPrimary,
    onPrimary = LightSurface,
    primaryContainer = CopperContainerLight,
    onPrimaryContainer = LightInk,
    secondary = Volt,
    onSecondary = LightSurface,
    secondaryContainer = VoltContainerLight,
    onSecondaryContainer = LightInk,
    tertiary = Teal,
    onTertiary = LightSurface,
    tertiaryContainer = Teal.copy(alpha = 0.12f),
    onTertiaryContainer = LightInk,
    background = LightBg,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurface2,
    onSurfaceVariant = LightInk2,
    surfaceTint = CopperPrimary,
    outline = LightLine,
    outlineVariant = LightLine,
    error = Hot,
    onError = LightSurface,
    errorContainer = Hot.copy(alpha = 0.12f),
    onErrorContainer = Hot,
)

private val DarkColors = darkColorScheme(
    primary = CopperLight,
    onPrimary = DarkSurface,
    primaryContainer = CopperContainerDark,
    onPrimaryContainer = DarkInk,
    secondary = VoltLight,
    onSecondary = DarkSurface,
    secondaryContainer = VoltContainerDark,
    onSecondaryContainer = DarkInk,
    tertiary = SuccessDark,
    onTertiary = DarkSurface,
    tertiaryContainer = SuccessDark.copy(alpha = 0.18f),
    onTertiaryContainer = DarkInk,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurface2,
    onSurfaceVariant = DarkInk2,
    surfaceTint = CopperLight,
    outline = DarkLine,
    outlineVariant = DarkLine,
    error = Color(0xFFE07568),
    onError = DarkSurface,
    errorContainer = Color(0xFFE07568).copy(alpha = 0.18f),
    onErrorContainer = Color(0xFFE07568),
)

@Composable
fun ElectroCalcTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}