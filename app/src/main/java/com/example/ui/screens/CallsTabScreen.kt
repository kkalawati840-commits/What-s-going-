package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CallRecord
import com.example.data.model.UiState
import com.example.ui.components.CipherAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCipherGui
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess

@Composable
fun CallsTabScreen(
    currentUid: String,
    callsState: UiState<List<CallRecord>>,
    onPlaceCall: (peerUid: String, peerName: String, peerColor: String, isVideo: Boolean) -> Unit
) {
    val gui = LocalCipherGui.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Calls", style = MaterialTheme.typography.headlineMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                    Text(
                        "Real-time encrypted signaling",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        when (callsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> EmptyStateView(
                icon = Icons.Default.Call,
                title = "Unable to load calls",
                subtitle = callsState.message
            )
            is UiState.Success -> {
                if (callsState.data.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.Call,
                        title = "No calls yet",
                        subtitle = "Start an encrypted voice or video call from any chat conversation."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(callsState.data, key = { it.id }) { call ->
                            val isOutgoing = call.callerId == currentUid
                            val peerUid = if (isOutgoing) call.calleeId else call.callerId
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            val peerColor = if (isOutgoing) call.calleeAvatarColor else call.callerAvatarColor
                            val isMissed = call.status == "MISSED" || call.status == "DECLINED"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CipherAvatar(peerName, peerColor, size = 48.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        peerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isMissed) StatusDanger else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val dirIcon = when {
                                            isMissed -> Icons.AutoMirrored.Filled.CallMissed
                                            isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                            else -> Icons.AutoMirrored.Filled.CallReceived
                                        }
                                        Icon(
                                            dirIcon,
                                            contentDescription = null,
                                            tint = if (isMissed) StatusDanger else StatusSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = buildString {
                                                append(call.status.lowercase().replaceFirstChar { it.uppercase() })
                                                if (call.durationSec > 0) append(" · ${call.durationSec}s")
                                                append(" · ${formatRelativeTime(call.createdAt)}")
                                            },
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onPlaceCall(peerUid, peerName, peerColor, false) },
                                    modifier = Modifier.testTag("callback_voice_${call.id}")
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Voice call", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { onPlaceCall(peerUid, peerName, peerColor, true) },
                                    modifier = Modifier.testTag("callback_video_${call.id}")
                                ) {
                                    Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                                color = gui.subtleDivider.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}
