package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val UltronShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun UltronTheme(
    accentColor: Color = UltronCrimson,
    content: @Composable () -> Unit
) {
    val secondaryAccent = UltronAccentPresets
        .firstOrNull { it.color == accentColor }
        ?.secondary ?: UltronOrangeRed

    val colorScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = accentColor.copy(alpha = 0.18f),
        onPrimaryContainer = UltronTextPrimary,
        secondary = secondaryAccent,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = secondaryAccent.copy(alpha = 0.16f),
        onSecondaryContainer = UltronTextPrimary,
        tertiary = UltronAmber,
        onTertiary = UltronVoid,
        background = UltronVoid,
        onBackground = UltronTextPrimary,
        surface = UltronSurface,
        onSurface = UltronTextPrimary,
        surfaceVariant = UltronSurfaceElevated,
        onSurfaceVariant = UltronTextSecondary,
        surfaceContainer = UltronSurfaceElevated,
        surfaceContainerHigh = UltronSurfaceCard,
        outline = accentColor.copy(alpha = 0.35f),
        outlineVariant = UltronBorder,
        error = Color(0xFFFF4D6A),
        onError = Color(0xFFFFFFFF)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = UltronTypography,
        shapes = UltronShapes,
        content = content
    )
}
