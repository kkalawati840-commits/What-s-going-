package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.GuiPreferences
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCipherGui

@Composable
fun AppearanceStudioScreen(
    gui: GuiPreferences,
    onUpdateGui: (GuiPreferences) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val activeStyle = LocalCipherGui.current

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("appearance_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Appearance Studio", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Preview Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, activeStyle.subtleDivider, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                            Text("LIVE CHAT PREVIEW", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = activeStyle.bubbleRadius,
                                topEnd = activeStyle.bubbleRadius,
                                bottomEnd = activeStyle.bubbleRadius,
                                bottomStart = 4.dp
                            ),
                            color = activeStyle.incomingBubbleColor
                        ) {
                            Text(
                                "Hey! Are messages encrypted on low signal?",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = activeStyle.bubbleRadius,
                                    topEnd = activeStyle.bubbleRadius,
                                    bottomStart = activeStyle.bubbleRadius,
                                    bottomEnd = 4.dp
                                ),
                                color = activeStyle.outgoingBubbleColor
                            ) {
                                Text(
                                    "100% ECDH + AES-256-GCM & queued offline 🔒",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = activeStyle.outgoingBubbleText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Theme Mode
            item {
                SectionCard("Theme Mode") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (id, label) ->
                            FilterChip(
                                selected = gui.themeMode == id,
                                onClick = { onUpdateGui(gui.copy(themeMode = id)) },
                                label = { Text(label) }
                            )
                        }
                    }
                    ToggleLine("AMOLED True Black", "Saves battery on OLED displays in dark mode", gui.amoledBlack) {
                        onUpdateGui(gui.copy(amoledBlack = it))
                    }
                }
            }

            // Accent Palettes
            item {
                SectionCard("Accent Color") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = gui.accentPalette == palette.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { onUpdateGui(gui.copy(accentPalette = palette.id)) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(if (activeStyle.isDark) palette.primaryDark else palette.primaryLight)
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onPrimary)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(palette.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Bubble Radius & Font Scale
            item {
                SectionCard("Geometry & Typography") {
                    Text("Bubble Corner Radius: ${gui.bubbleRadiusDp} dp", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = gui.bubbleRadiusDp.toFloat(),
                        onValueChange = { onUpdateGui(gui.copy(bubbleRadiusDp = it.toLong())) },
                        valueRange = 4f..28f
                    )
                    Text(
                        "Message Font Scale: ${String.format("%.2fx", gui.fontScale)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = gui.fontScale.toFloat(),
                        onValueChange = { onUpdateGui(gui.copy(fontScale = it.toDouble())) },
                        valueRange = 0.85f..1.30f
                    )
                    ToggleLine("Compact Density", "Fit more chats & messages on screen", gui.compactMode) {
                        onUpdateGui(gui.copy(compactMode = it))
                    }
                }
            }

            // Wallpaper & Badges
            item {
                SectionCard("Chat Wallpaper & Indicators") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("TOPO" to "Topographic", "DOTS" to "Dot Grid", "SOLID" to "Minimal").forEach { (id, label) ->
                            FilterChip(
                                selected = gui.wallpaperStyle == id,
                                onClick = { onUpdateGui(gui.copy(wallpaperStyle = id)) },
                                label = { Text(label) }
                            )
                        }
                    }
                    ToggleLine("Show E2EE Badges", "Display lock indicators in headers", gui.showSafetyBadges) {
                        onUpdateGui(gui.copy(showSafetyBadges = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleLine(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
