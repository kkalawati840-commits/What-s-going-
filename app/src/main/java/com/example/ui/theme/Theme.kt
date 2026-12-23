package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class CipherGuiConfig(
    val themeMode: String = "DARK",
    val amoledBlack: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.EMERALD,
    val bubbleRadiusDp: Int = 18,
    val fontScale: Float = 1.0f,
    val compactMode: Boolean = false,
    val wallpaperStyle: String = "TOPO",
    val showSafetyBadges: Boolean = true,
    val isDark: Boolean = true,
    val incomingBubbleColor: Color = ObsidianSurfaceHigh,
    val outgoingBubbleColor: Color = AccentPalette.EMERALD.containerDark,
    val outgoingBubbleText: Color = Color(0xFFF0FDF4),
    val subtleDivider: Color = ObsidianBorder,
    val bubbleRadius: Dp = 18.dp
)

val LocalCipherGui = staticCompositionLocalOf { CipherGuiConfig() }

private fun buildDarkScheme(accent: AccentPalette, amoled: Boolean) = darkColorScheme(
    primary = accent.primaryDark,
    onPrimary = Color(0xFF031A12),
    primaryContainer = accent.containerDark,
    onPrimaryContainer = Color(0xFFEFFFF7),
    secondary = accent.primaryDark.copy(alpha = 0.85f),
    onSecondary = Color(0xFF041A13),
    secondaryContainer = if (amoled) Color(0xFF141817) else ObsidianSurfaceHigh,
    onSecondaryContainer = Color(0xFFE2ECE8),
    tertiary = StatusInfo,
    onTertiary = Color(0xFF001E2E),
    background = if (amoled) ObsidianVoid else ObsidianBg,
    onBackground = Color(0xFFF1F7F4),
    surface = if (amoled) Color(0xFF050707) else ObsidianSurface,
    onSurface = Color(0xFFF1F7F4),
    surfaceVariant = if (amoled) Color(0xFF111514) else ObsidianSurfaceHigh,
    onSurfaceVariant = Color(0xFF9EB5AD),
    surfaceContainerLowest = if (amoled) ObsidianVoid else Color(0xFF060E0C),
    surfaceContainerLow = if (amoled) Color(0xFF080A0A) else ObsidianSurface,
    surfaceContainer = if (amoled) Color(0xFF0E1211) else Color(0xFF12221E),
    surfaceContainerHigh = if (amoled) Color(0xFF151A19) else ObsidianSurfaceHigh,
    surfaceContainerHighest = if (amoled) Color(0xFF1C2221) else Color(0xFF1D332E),
    outline = if (amoled) Color(0xFF232C2A) else ObsidianBorder,
    outlineVariant = if (amoled) Color(0xFF181F1E) else Color(0xFF172B26),
    error = StatusDanger,
    onError = Color.White
)

private fun buildLightScheme(accent: AccentPalette) = lightColorScheme(
    primary = accent.primaryLight,
    onPrimary = Color.White,
    primaryContainer = accent.containerLight,
    onPrimaryContainer = Color(0xFF052E20),
    secondary = accent.primaryLight.copy(alpha = 0.85f),
    onSecondary = Color.White,
    secondaryContainer = AlabasterSurfaceHigh,
    onSecondaryContainer = Color(0xFF142922),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = Color(0xFF0E1F1A),
    surface = AlabasterSurface,
    onSurface = Color(0xFF0E1F1A),
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = Color(0xFF516B62),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FBF9),
    surfaceContainer = Color(0xFFEFF5F2),
    surfaceContainerHigh = AlabasterSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDCE8E1),
    outline = AlabasterBorder,
    outlineVariant = Color(0xFFE3ECE7),
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun CipherChatTheme(
    themeMode: String = "DARK",
    amoledBlack: Boolean = false,
    accentPaletteId: String = "EMERALD",
    bubbleRadiusDp: Int = 18,
    fontScale: Float = 1.0f,
    compactMode: Boolean = false,
    wallpaperStyle: String = "TOPO",
    showSafetyBadges: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode.uppercase()) {
        "LIGHT" -> false
        "DARK" -> true
        else -> systemDark
    }
    val accent = AccentPalette.fromId(accentPaletteId)
    val colorScheme = if (useDark) buildDarkScheme(accent, amoledBlack) else buildLightScheme(accent)
    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )
    val guiConfig = CipherGuiConfig(
        themeMode = themeMode,
        amoledBlack = amoledBlack,
        accentPalette = accent,
        bubbleRadiusDp = bubbleRadiusDp.coerceIn(4, 28),
        fontScale = fontScale.coerceIn(0.85f, 1.35f),
        compactMode = compactMode,
        wallpaperStyle = wallpaperStyle,
        showSafetyBadges = showSafetyBadges,
        isDark = useDark,
        incomingBubbleColor = if (useDark) {
            if (amoledBlack) Color(0xFF141817) else ObsidianSurfaceHigh
        } else {
            Color.White
        },
        outgoingBubbleColor = if (useDark) accent.containerDark else accent.containerLight,
        outgoingBubbleText = if (useDark) Color(0xFFF3FFF9) else Color(0xFF062C1E),
        subtleDivider = if (useDark) {
            if (amoledBlack) Color(0xFF1C2322) else ObsidianBorder
        } else {
            AlabasterBorder
        },
        bubbleRadius = bubbleRadiusDp.coerceIn(4, 28).dp
    )

    CompositionLocalProvider(LocalCipherGui provides guiConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildCipherTypography(fontScale),
            shapes = shapes,
            content = content
        )
    }
}
