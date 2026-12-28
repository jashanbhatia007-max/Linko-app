package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// LINKO Signature Palette — Nothing OS meets Apple Minimalist
val LinkoRed = Color(0xFFEF4444)
val LinkoRedMuted = Color(0xFF7F1D1D)
val LinkoRedSoft = Color(0x26EF4444)

// Dark Canvas & Surfaces (default)
val DarkCanvas = Color(0xFF09090B)
val DarkSurface = Color(0xFF141418)
val DarkSurfaceHigh = Color(0xFF1C1C22)
val DarkSurfaceHigher = Color(0xFF24242C)
val DarkBorder = Color(0xFF27272A)
val DarkBorderSubtle = Color(0xFF1F1F24)
val DarkTextPrimary = Color(0xFFFAFAFA)
val DarkTextSecondary = Color(0xFFA1A1AA)
val DarkTextTertiary = Color(0xFF71717A)

// Light Canvas & Surfaces (toggleable)
val LightCanvas = Color(0xFFFAFAFA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceHigh = Color(0xFFF4F4F5)
val LightSurfaceHigher = Color(0xFFE4E4E7)
val LightBorder = Color(0xFFE4E4E7)
val LightBorderSubtle = Color(0xFFF0F0F3)
val LightTextPrimary = Color(0xFF09090B)
val LightTextSecondary = Color(0xFF52525B)
val LightTextTertiary = Color(0xFF71717A)

// Semantic
val SignalGreen = Color(0xFF22C55E)
val SignalAmber = Color(0xFFF59E0B)
val SignalBlue = Color(0xFF3B82F6)
val SignalViolet = Color(0xFF8B5CF6)
val SignalCyan = Color(0xFF06B6D4)

val LinkoAvatarColors = listOf(
    "#EF4444",
    "#F97316",
    "#EAB308",
    "#22C55E",
    "#06B6D4",
    "#3B82F6",
    "#8B5CF6",
    "#EC4899",
    "#52525B"
)

val LinkoStatusBgColors = listOf(
    "#09090B",
    "#18181B",
    "#7F1D1D",
    "#991B1B",
    "#1E3A8A",
    "#14532D",
    "#4C1D95",
    "#831843"
)

fun parseHexColor(hex: String?, fallback: Color = LinkoRed): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex.trim()))
    } catch (_: Exception) {
        fallback
    }
}
