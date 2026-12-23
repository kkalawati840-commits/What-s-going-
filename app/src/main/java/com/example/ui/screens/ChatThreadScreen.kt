package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.DecryptedChat
import com.example.data.model.DecryptedMessage
import com.example.data.model.NetworkStatus
import com.example.data.model.UiState
import com.example.data.util.PlaybackState
import com.example.ui.components.CipherAvatar
import com.example.ui.components.ConnectivityBanner
import com.example.ui.components.ReactionPickerBar
import com.example.ui.components.SafetyNumberCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCipherGui
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(
    chatItem: DecryptedChat,
    messagesState: UiState<List<DecryptedMessage>>,
    networkStatus: NetworkStatus,
    safetyNumber: String,
    isRecording: Boolean,
    recordingDurationSec: Int,
    liveWaveform: List<Int>,
    playbackState: PlaybackState,
    isBlocked: Boolean,
    onBack: () -> Unit,
    onSendText: (String, DecryptedMessage?) -> Unit,
    onStartRecord: () -> Unit,
    onCancelRecord: () -> Unit,
    onStopSendRecord: (DecryptedMessage?) -> Unit,
    onTogglePlayback: (DecryptedMessage) -> Unit,
    onToggleReaction: (DecryptedMessage, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onMarkRead: (List<DecryptedMessage>) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onPlaceCall: (Boolean) -> Unit,
    onSetDisappearing: (Long) -> Unit,
    onToggleBlock: () -> Unit,
    onCopiedToast: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val gui = LocalCipherGui.current
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DecryptedMessage?>(null) }
    var actionTarget by remember { mutableStateOf<DecryptedMessage?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecord()
    }

    LaunchedEffect(messagesState) {
        if (messagesState is UiState.Success) {
            onMarkRead(messagesState.data)
            if (messagesState.data.isNotEmpty()) {
                listState.animateScrollToItem(messagesState.data.lastIndex)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Wallpaper layer (GUI customizable)
        when (gui.wallpaperStyle) {
            "TOPO" -> Image(
                painter = painterResource(
                    if (gui.isDark) R.drawable.img_wallpaper_dark else R.drawable.img_wallpaper_light
                ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (gui.amoledBlack) 0.25f else 0.72f,
                modifier = Modifier.fillMaxSize()
            )
            "DOTS" -> {
                val dotColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 44f
                    var y = 20f
                    while (y < size.height) {
                        var x = 20f
                        while (x < size.width) {
                            drawCircle(dotColor, radius = 2.2f, center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    CipherAvatar(chatItem.peerName, chatItem.peerAvatarColor, size = 40.dp, showOnlineDot = true)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = chatItem.peerName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (chatItem.peerIsTyping) {
                                Text("typing...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(11.dp))
                                Text(
                                    text = buildString {
                                        append("E2EE")
                                        if (chatItem.chat.disappearingHours > 0) {
                                            append(" · ${formatHoursLabel(chatItem.chat.disappearingHours)}")
                                        }
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onPlaceCall(false) }, modifier = Modifier.testTag("start_voice_call")) {
                        Icon(Icons.Default.Call, contentDescription = "Voice call")
                    }
                    IconButton(onClick = { onPlaceCall(true) }, modifier = Modifier.testTag("start_video_call")) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video call")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("chat_menu_button")) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Verify Safety Number") },
                                leadingIcon = { Icon(Icons.Default.Lock, null) },
                                onClick = { menuOpen = false; showSafetyDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Disappearing Messages") },
                                leadingIcon = { Icon(Icons.Default.Timer, null) },
                                onClick = { menuOpen = false; showTimerDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBlocked) "Unblock User" else "Block User") },
                                onClick = { menuOpen = false; onToggleBlock() }
                            )
                        }
                    }
                }
            }

            ConnectivityBanner(status = networkStatus)

            // Messages list
            Box(modifier = Modifier.weight(1f)) {
                when (messagesState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(messagesState.message, color = StatusDanger)
                    }
                    is UiState.Success -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(if (gui.compactMode) 4.dp else 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                            Text(
                                                "Messages & voice notes are end-to-end encrypted",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            items(messagesState.data, key = { it.message.id }) { dm ->
                                MessageBubbleRow(
                                    dm = dm,
                                    playbackState = playbackState,
                                    onPlayToggle = { onTogglePlayback(dm) },
                                    onLongPress = { actionTarget = dm }
                                )
                            }
                        }
                    }
                }
            }

            // Reply preview bar
            AnimatedVisibility(visible = replyTarget != null) {
                replyTarget?.let { rt ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(34.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (rt.isMine) "Replying to yourself" else "Replying to ${chatItem.peerName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    rt.plaintext,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel reply")
                            }
                        }
                    }
                }
            }

            // Input bar or active Voice Note Recorder bar
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (isRecording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onCancelRecord, modifier = Modifier.testTag("cancel_voice_button")) {
                            Icon(Icons.Default.Delete, contentDescription = "Discard recording", tint = StatusDanger)
                        }
                        Text(
                            text = String.format(Locale.US, "%d:%02d", recordingDurationSec / 60, recordingDurationSec % 60),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusDanger
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val bars = liveWaveform.takeLast(24).ifEmpty { List(12) { 18 } }
                            bars.forEach { amp ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((4 + (amp * 0.22f)).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                onStopSendRecord(replyTarget)
                                replyTarget = null
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_voice_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Send voice note", tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextField(
                            value = draft,
                            onValueChange = {
                                draft = it
                                onTypingChanged(it.isNotBlank())
                            },
                            placeholder = { Text("Encrypted message...") },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input")
                        )
                        if (draft.isBlank()) {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onStartRecord()
                                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .testTag("record_voice_button")
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Record voice note", tint = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val text = draft
                                    draft = ""
                                    onTypingChanged(false)
                                    onSendText(text, replyTarget)
                                    replyTarget = null
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("send_message_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send encrypted message",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Reaction & Message Action Dialog
    actionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text("Message Actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReactionPickerBar { emoji ->
                        onToggleReaction(target, emoji)
                        actionTarget = null
                    }
                    Text(
                        text = "Algo: ${target.message.encryptionAlgo}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { replyTarget = target; actionTarget = null }) {
                            Text("Reply")
                        }
                        if (target.isMine) {
                            TextButton(onClick = { onDeleteMessage(target.message.id); actionTarget = null }) {
                                Text("Delete", color = StatusDanger)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTarget = null }) { Text("Close") }
            }
        )
    }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            text = {
                SafetyNumberCard(
                    title = "Safety Number with ${chatItem.peerName}",
                    fingerprint = safetyNumber,
                    onCopied = onCopiedToast
                )
            },
            confirmButton = {
                TextButton(onClick = { showSafetyDialog = false }) { Text("Done") }
            }
        )
    }

    if (showTimerDialog) {
        val options = listOf(0L to "Off", 24L to "24 hours", 168L to "7 days", 720L to "30 days")
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            title = { Text("Disappearing Messages") },
            text = {
                Column {
                    options.forEach { (hours, label) ->
                        TextButton(
                            onClick = { onSetDisappearing(hours); showTimerDialog = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (chatItem.chat.disappearingHours == hours) "✓  $label" else label,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimerDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    dm: DecryptedMessage,
    playbackState: PlaybackState,
    onPlayToggle: () -> Unit,
    onLongPress: () -> Unit
) {
    val gui = LocalCipherGui.current
    val r = gui.bubbleRadius
    val bubbleShape = if (dm.isMine) {
        RoundedCornerShape(topStart = r, topEnd = r, bottomStart = r, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = r, topEnd = r, bottomEnd = r, bottomStart = 4.dp)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (dm.isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = bubbleShape,
            color = if (dm.isMine) gui.outgoingBubbleColor else gui.incomingBubbleColor,
            tonalElevation = if (dm.isMine) 0.dp else 1.dp,
            modifier = Modifier
                .widthIn(max = 292.dp)
                .border(
                    width = 0.7.dp,
                    color = if (dm.isMine) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else gui.subtleDivider.copy(alpha = 0.55f),
                    shape = bubbleShape
                )
                .clip(bubbleShape)
                .combinedClickable(onClick = onLongPress, onLongClick = onLongPress)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (dm.replyPreviewText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.25f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(20.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = dm.replyPreviewText,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (dm.message.messageType == "VOICE") {
                    val isPlayingThis = playbackState.messageId == dm.message.id && playbackState.isPlaying
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.widthIn(min = 185.dp)
                    ) {
                        IconButton(
                            onClick = onPlayToggle,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play voice note",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val waves = dm.message.voiceWaveform.ifEmpty {
                                    listOf(22L, 48L, 70L, 40L, 85L, 55L, 30L, 62L, 44L, 28L, 58L, 36L)
                                }.take(22)
                                waves.forEachIndexed { idx, amp ->
                                    val played = isPlayingThis && idx.toFloat() / waves.size <= playbackState.progress
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height((4 + (amp * 0.16f)).dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(
                                                if (played) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            )
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%d:%02d · Encrypted Audio",
                                    dm.message.voiceDurationSec / 60,
                                    dm.message.voiceDurationSec % 60
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = dm.plaintext,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (dm.isMine) gui.outgoingBubbleText else MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = formatBubbleTime(dm.message.createdAt),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                    if (dm.isMine) {
                        val (icon, tint, desc) = when {
                            dm.isPendingWrite -> Triple(Icons.Default.Schedule, StatusInfo, "Queued offline")
                            dm.message.deliveryStatus == "READ" -> Triple(Icons.Default.DoneAll, StatusSuccess, "Read")
                            dm.message.deliveryStatus == "DELIVERED" -> Triple(Icons.Default.DoneAll, MaterialTheme.colorScheme.onSurfaceVariant, "Delivered")
                            else -> Triple(Icons.Default.Check, MaterialTheme.colorScheme.onSurfaceVariant, "Sent")
                        }
                        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Reaction pills (emotions)
        if (dm.message.reactions.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                dm.message.reactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        tonalElevation = 2.dp
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatBubbleTime(ts: Timestamp?): String {
    if (ts == null) return "sending"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(ts.toDate())
}

private fun formatHoursLabel(hours: Long): String = when (hours) {
    24L -> "24h"
    168L -> "7d"
    720L -> "30d"
    else -> "${hours}h"
}
