package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LinkoExtendedColors(
    val canvas: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHigher: Color,
    val border: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val dotMatrix: Color,
    val bubbleOutgoing: Color,
    val bubbleOutgoingText: Color,
    val bubbleIncoming: Color,
    val bubbleIncomingText: Color,
    val isDark: Boolean
)

val LocalLinkoColors = staticCompositionLocalOf {
    LinkoExtendedColors(
        canvas = DarkCanvas,
        surface = DarkSurface,
        surfaceHigh = DarkSurfaceHigh,
        surfaceHigher = DarkSurfaceHigher,
        border = DarkBorder,
        borderSubtle = DarkBorderSubtle,
        textPrimary = DarkTextPrimary,
        textSecondary = DarkTextSecondary,
        textTertiary = DarkTextTertiary,
        accent = LinkoRed,
        accentSoft = LinkoRedSoft,
        dotMatrix = Color(0xFF2E2E36),
        bubbleOutgoing = Color(0xFFFAFAFA),
        bubbleOutgoingText = Color(0xFF09090B),
        bubbleIncoming = DarkSurface,
        bubbleIncomingText = DarkTextPrimary,
        isDark = true
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = LinkoRed,
    onPrimary = Color.White,
    primaryContainer = LinkoRedMuted,
    onPrimaryContainer = Color.White,
    secondary = DarkTextPrimary,
    onSecondary = DarkCanvas,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = SignalGreen,
    onTertiary = Color.Black,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorderSubtle,
    error = LinkoRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = LinkoRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEE2E2),
    onPrimaryContainer = Color(0xFF7F1D1D),
    secondary = LightTextPrimary,
    onSecondary = LightCanvas,
    secondaryContainer = LightSurfaceHigh,
    onSecondaryContainer = LightTextPrimary,
    tertiary = SignalGreen,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorderSubtle,
    error = LinkoRed,
    onError = Color.White
)

val LinkoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LinkoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val extended = if (darkTheme) {
        LinkoExtendedColors(
            canvas = DarkCanvas,
            surface = DarkSurface,
            surfaceHigh = DarkSurfaceHigh,
            surfaceHigher = DarkSurfaceHigher,
            border = DarkBorder,
            borderSubtle = DarkBorderSubtle,
            textPrimary = DarkTextPrimary,
            textSecondary = DarkTextSecondary,
            textTertiary = DarkTextTertiary,
            accent = LinkoRed,
            accentSoft = LinkoRedSoft,
            dotMatrix = Color(0xFF2B2B33),
            bubbleOutgoing = Color(0xFFFAFAFA),
            bubbleOutgoingText = Color(0xFF09090B),
            bubbleIncoming = DarkSurface,
            bubbleIncomingText = DarkTextPrimary,
            isDark = true
        )
    } else {
        LinkoExtendedColors(
            canvas = LightCanvas,
            surface = LightSurface,
            surfaceHigh = LightSurfaceHigh,
            surfaceHigher = LightSurfaceHigher,
            border = LightBorder,
            borderSubtle = LightBorderSubtle,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textTertiary = LightTextTertiary,
            accent = LinkoRed,
            accentSoft = Color(0x1AEF4444),
            dotMatrix = Color(0xFFD4D4D8),
            bubbleOutgoing = Color(0xFF09090B),
            bubbleOutgoingText = Color(0xFFFAFAFA),
            bubbleIncoming = LightSurface,
            bubbleIncomingText = LightTextPrimary,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalLinkoColors provides extended) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = LinkoTypography,
            shapes = LinkoShapes,
            content = content
        )
    }
}

object LinkoThemeTokens {
    val colors: LinkoExtendedColors
        @Composable get() = LocalLinkoColors.current
}
