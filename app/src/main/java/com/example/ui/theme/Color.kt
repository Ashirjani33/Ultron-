package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val UltronVoid = Color(0xFF07080C)
val UltronSurface = Color(0xFF0D0F15)
val UltronSurfaceElevated = Color(0xFF131722)
val UltronSurfaceCard = Color(0xFF181D2B)
val UltronBorder = Color(0xFF28202B)

val UltronCrimson = Color(0xFFFF1F43)
val UltronCrimsonDim = Color(0xFF991328)
val UltronOrangeRed = Color(0xFFFF5533)
val UltronAmber = Color(0xFFFFAA22)
val UltronEmerald = Color(0xFF00FF88)
val UltronCyan = Color(0xFF00D4FF)
val UltronViolet = Color(0xFFB84DFF)

val UltronTextPrimary = Color(0xFFF0F4FC)
val UltronTextSecondary = Color(0xFF9AA5BE)
val UltronTextMuted = Color(0xFF67728C)

data class AccentPaletteOption(
    val name: String,
    val hex: String,
    val color: Color,
    val secondary: Color
)

val UltronAccentPresets = listOf(
    AccentPaletteOption("Crimson Core", "#FF1F43", UltronCrimson, UltronOrangeRed),
    AccentPaletteOption("Arc Cyan", "#00D4FF", UltronCyan, Color(0xFF3388FF)),
    AccentPaletteOption("Matrix Emerald", "#00FF88", UltronEmerald, Color(0xFF00CCAA)),
    AccentPaletteOption("Solar Amber", "#FFAA22", UltronAmber, Color(0xFFFF6622)),
    AccentPaletteOption("Quantum Violet", "#B84DFF", UltronViolet, Color(0xFFFF33AA))
)

fun parseAccentColor(hex: String): Color {
    return try {
        val cleaned = hex.removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> UltronCrimson
        }
    } catch (_: Exception) {
        UltronCrimson
    }
}
