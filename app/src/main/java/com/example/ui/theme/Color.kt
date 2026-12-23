package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep Obsidian & Emerald Signal base palette
val ObsidianVoid = Color(0xFF000000)
val ObsidianBg = Color(0xFF081210)
val ObsidianSurface = Color(0xFF0F1D1A)
val ObsidianSurfaceHigh = Color(0xFF162824)
val ObsidianBorder = Color(0xFF1F3832)

val AlabasterBg = Color(0xFFF3F7F5)
val AlabasterSurface = Color(0xFFFFFFFF)
val AlabasterSurfaceHigh = Color(0xFFE6EFEA)
val AlabasterBorder = Color(0xFFD2E0D8)

// Accent Palettes for Extreme GUI Customization
enum class AccentPalette(
    val id: String,
    val label: String,
    val primaryDark: Color,
    val primaryLight: Color,
    val containerDark: Color,
    val containerLight: Color,
    val hex: String
) {
    EMERALD(
        id = "EMERALD",
        label = "Emerald",
        primaryDark = Color(0xFF10D98F),
        primaryLight = Color(0xFF059669),
        containerDark = Color(0xFF0B3B2B),
        containerLight = Color(0xFFD1FAE5),
        hex = "#10D98F"
    ),
    COBALT(
        id = "COBALT",
        label = "Cobalt",
        primaryDark = Color(0xFF60A5FA),
        primaryLight = Color(0xFF2563EB),
        containerDark = Color(0xFF132C52),
        containerLight = Color(0xFFDBEAFE),
        hex = "#3B82F6"
    ),
    AMBER(
        id = "AMBER",
        label = "Amber",
        primaryDark = Color(0xFFFBBF24),
        primaryLight = Color(0xFFD97706),
        containerDark = Color(0xFF3F2B08),
        containerLight = Color(0xFFFEF3C7),
        hex = "#F59E0B"
    ),
    VIOLET(
        id = "VIOLET",
        label = "Violet",
        primaryDark = Color(0xFFA78BFA),
        primaryLight = Color(0xFF7C3AED),
        containerDark = Color(0xFF2A1C4E),
        containerLight = Color(0xFFEDE9FE),
        hex = "#8B5CF6"
    ),
    ROSE(
        id = "ROSE",
        label = "Rose",
        primaryDark = Color(0xFFFB7185),
        primaryLight = Color(0xFFE11D48),
        containerDark = Color(0xFF471622),
        containerLight = Color(0xFFFFE4E6),
        hex = "#F43F5E"
    );

    companion object {
        fun fromId(raw: String): AccentPalette =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: EMERALD
    }
}

val AvatarPaletteHex = listOf(
    "#10B981", "#3B82F6", "#8B5CF6", "#F59E0B",
    "#F43F5E", "#06B6D4", "#14B8A6", "#6366F1"
)

val StatusDanger = Color(0xFFEF4444)
val StatusWarning = Color(0xFFF59E0B)
val StatusSuccess = Color(0xFF10B981)
val StatusInfo = Color(0xFF38BDF8)
