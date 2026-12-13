package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Obsidian & Cyber Space Surface Hierarchy
val VoidBlack = Color(0xFF04070D)
val DeepObsidian = Color(0xFF080E1A)
val HoloPanelDark = Color(0xFF0E1729)
val HoloPanelElevated = Color(0xFF152238)
val HoloBorder = Color(0xFF213555)

// Holographic Theme Palettes (Amber-Cyan matches reference screenshot)
val AmberGold = Color(0xFFFFB300)
val AmberGlow = Color(0xFFFFE082)
val CyberCyan = Color(0xFF00E5FF)
val CyanSoft = Color(0xFF64FFDA)

val CrimsonRed = Color(0xFFFF3D57)
val CrimsonGlow = Color(0xFFFF8A80)
val EmeraldNeon = Color(0xFF00E676)
val ArcticBlue = Color(0xFF40C4FF)

val TextPrimary = Color(0xFFF0F6FF)
val TextSecondary = Color(0xFF94A8C7)
val TextMuted = Color(0xFF5D7292)

val StatusOnline = Color(0xFF00E676)
val StatusOffline = Color(0xFFFFAB00)
val StatusError = Color(0xFFFF5252)

data class HologramPalette(
    val id: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
    val glow: Color,
    val primaryHex: String,
    val secondaryHex: String
)

object UltronPalettes {
    val AmberCyan = HologramPalette(
        id = "AMBER_CYAN",
        label = "Solar Amber & Cyan",
        primary = AmberGold,
        secondary = CyberCyan,
        glow = AmberGlow,
        primaryHex = "#FFB300",
        secondaryHex = "#00E5FF"
    )
    val CrimsonGold = HologramPalette(
        id = "CRIMSON_GOLD",
        label = "Ultron Crimson",
        primary = CrimsonRed,
        secondary = AmberGold,
        glow = CrimsonGlow,
        primaryHex = "#FF3D57",
        secondaryHex = "#FFB300"
    )
    val EmeraldCyber = HologramPalette(
        id = "EMERALD_CYBER",
        label = "Bio-Matrix Emerald",
        primary = EmeraldNeon,
        secondary = CyberCyan,
        glow = CyanSoft,
        primaryHex = "#00E676",
        secondaryHex = "#00E5FF"
    )
    val ArcticBluePalette = HologramPalette(
        id = "ARCTIC_BLUE",
        label = "Stark Arctic Blue",
        primary = ArcticBlue,
        secondary = CyanSoft,
        glow = Color(0xFF80D8FF),
        primaryHex = "#40C4FF",
        secondaryHex = "#64FFDA"
    )

    val all = listOf(AmberCyan, CrimsonGold, EmeraldCyber, ArcticBluePalette)

    fun fromId(id: String): HologramPalette =
        all.firstOrNull { it.id == id } ?: AmberCyan
}
