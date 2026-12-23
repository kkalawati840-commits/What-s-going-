package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DirectoryProfile
import com.example.data.model.PrivateUserInfo
import com.example.ui.components.PinLockScreen
import com.example.ui.components.SafetyNumberCard

@Composable
fun PrivacySecurityScreen(
    profile: DirectoryProfile?,
    privateInfo: PrivateUserInfo?,
    onUpdatePrivacy: (Map<String, Any>) -> Unit,
    onSetAppLock: (Boolean, String?) -> Unit,
    onCopiedToast: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var showPinSetup by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdatePrivacy(mapOf("pushAlertsEnabled" to granted))
    }

    if (showPinSetup) {
        PinLockScreen(
            title = "Set 4-Digit App Lock PIN",
            subtitle = "Protects CipherChat locally on this device",
            onPinComplete = { newPin ->
                onSetAppLock(true, newPin)
                true
            },
            onUnlocked = { showPinSetup = false },
            onCancel = { showPinSetup = false }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("privacy_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Privacy & Security", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SafetyNumberCard(
                    title = "Your E2EE Identity Key",
                    fingerprint = profile?.safetyFingerprint.orEmpty(),
                    onCopied = onCopiedToast
                )
            }

            item {
                PrivacySection("Security Shield") {
                    PrivacyToggle(
                        title = "Block Screenshots & Recordings",
                        subtitle = "Enables Android FLAG_SECURE (blanks screenshots & streaming previews)",
                        checked = privateInfo?.screenshotBlock ?: false
                    ) { onUpdatePrivacy(mapOf("screenshotBlock" to it)) }

                    PrivacyToggle(
                        title = "App Lock PIN",
                        subtitle = "Require a 4-digit PIN when opening CipherChat",
                        checked = privateInfo?.appLockEnabled ?: false
                    ) { enabled ->
                        if (enabled) showPinSetup = true
                        else onSetAppLock(false, null)
                    }
                }
            }

            item {
                PrivacySection("Messaging Privacy") {
                    PrivacyToggle(
                        title = "Read Receipts",
                        subtitle = "Share when you have read incoming messages",
                        checked = privateInfo?.readReceipts ?: true
                    ) { onUpdatePrivacy(mapOf("readReceipts" to it)) }

                    PrivacyToggle(
                        title = "Show Last Seen",
                        subtitle = "Allow peers to view your active status",
                        checked = privateInfo?.showLastSeen ?: true
                    ) { onUpdatePrivacy(mapOf("showLastSeen" to it)) }

                    PrivacyToggle(
                        title = "Typing Indicators",
                        subtitle = "Show live typing status inside chats",
                        checked = privateInfo?.typingIndicators ?: true
                    ) { onUpdatePrivacy(mapOf("typingIndicators" to it)) }

                    Text("Default Disappearing Timer", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0L to "Off", 24L to "24h", 168L to "7d", 720L to "30d").forEach { (h, label) ->
                            FilterChip(
                                selected = (privateInfo?.disappearingHours ?: 0L) == h,
                                onClick = { onUpdatePrivacy(mapOf("disappearingHours" to h)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            item {
                PrivacySection("Notifications & Low-Connectivity") {
                    PrivacyToggle(
                        title = "Message & Call Alerts",
                        subtitle = "Show local alerts for incoming encrypted events",
                        checked = privateInfo?.pushAlertsEnabled ?: true
                    ) { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onUpdatePrivacy(mapOf("pushAlertsEnabled" to enabled))
                        }
                    }

                    PrivacyToggle(
                        title = "Hide Notification Previews",
                        subtitle = "Show 'New encrypted message' instead of text",
                        checked = privateInfo?.hideNotificationPreview ?: false
                    ) { onUpdatePrivacy(mapOf("hideNotificationPreview" to it)) }

                    PrivacyToggle(
                        title = "Low-Data Saver Mode",
                        subtitle = "Ultra-low bitrate voice notes & fewer background updates",
                        checked = privateInfo?.lowDataMode ?: false
                    ) { onUpdatePrivacy(mapOf("lowDataMode" to it)) }
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun PrivacyToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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
