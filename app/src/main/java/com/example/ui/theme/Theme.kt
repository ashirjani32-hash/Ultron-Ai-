package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalHologramPalette = staticCompositionLocalOf { UltronPalettes.AmberCyan }

val UltronShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun UltronTheme(
    palette: HologramPalette = UltronPalettes.AmberCyan,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = VoidBlack,
        primaryContainer = palette.primary.copy(alpha = 0.18f),
        onPrimaryContainer = palette.glow,
        secondary = palette.secondary,
        onSecondary = VoidBlack,
        secondaryContainer = palette.secondary.copy(alpha = 0.16f),
        onSecondaryContainer = palette.secondary,
        tertiary = CyanSoft,
        onTertiary = VoidBlack,
        background = VoidBlack,
        onBackground = TextPrimary,
        surface = DeepObsidian,
        onSurface = TextPrimary,
        surfaceVariant = HoloPanelDark,
        onSurfaceVariant = TextSecondary,
        surfaceContainer = HoloPanelDark,
        surfaceContainerHigh = HoloPanelElevated,
        outline = HoloBorder,
        outlineVariant = palette.secondary.copy(alpha = 0.35f),
        error = StatusError,
        onError = VoidBlack
    )

    CompositionLocalProvider(LocalHologramPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UltronTypography,
            shapes = UltronShapes,
            content = content
        )
    }
}
