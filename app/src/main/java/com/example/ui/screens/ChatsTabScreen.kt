package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DecryptedChat
import com.example.data.model.NetworkStatus
import com.example.data.model.UiState
import com.example.ui.components.CipherAvatar
import com.example.ui.components.ConnectivityBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCipherGui
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChatsTabScreen(
    chatsState: UiState<List<DecryptedChat>>,
    networkStatus: NetworkStatus,
    blockedUids: List<String>,
    onChatClick: (String) -> Unit,
    onNewChatClick: () -> Unit
) {
    val gui = LocalCipherGui.current
    var query by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewChatClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Default.AddComment, contentDescription = "Start new chat")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("CipherChat", style = MaterialTheme.typography.headlineMedium)
                    if (gui.showSafetyBadges) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                "End-to-end encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) query = ""
                    },
                    modifier = Modifier.testTag("toggle_chat_search")
                ) {
                    Icon(
                        if (searchVisible) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Search chats"
                    )
                }
            }

            ConnectivityBanner(status = networkStatus)

            if (searchVisible) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search encrypted chats...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("chat_search_input")
                )
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateView(
                        icon = Icons.Default.ChatBubbleOutline,
                        title = "Couldn't load chats",
                        subtitle = chatsState.message
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(chatsState.data, query, blockedUids) {
                        chatsState.data
                            .filter { !blockedUids.contains(it.peerUid) }
                            .filter {
                                query.isBlank() ||
                                    it.peerName.contains(query, ignoreCase = true) ||
                                    it.peerHandle.contains(query, ignoreCase = true)
                            }
                    }
                    if (filtered.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.ChatBubbleOutline,
                            title = if (query.isNotBlank()) "No matching chats" else "Start your first encrypted chat",
                            subtitle = if (query.isNotBlank()) {
                                "Try a different name or @handle."
                            } else {
                                "Add friends by @handle or sync your hashed contacts to message securely."
                            },
                            actionLabel = if (query.isBlank()) "Find Friends" else null,
                            onAction = onNewChatClick
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.chat.id }) { item ->
                                ChatListRow(
                                    item = item,
                                    compact = gui.compactMode,
                                    onClick = { onChatClick(item.chat.id) }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = if (gui.compactMode) 68.dp else 80.dp, end = 16.dp),
                                    color = gui.subtleDivider.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListRow(
    item: DecryptedChat,
    compact: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 13.dp)
            .testTag("chat_row_${item.chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CipherAvatar(
            name = item.peerName,
            hexColor = item.peerAvatarColor,
            size = if (compact) 42.dp else 52.dp,
            showOnlineDot = true
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.peerName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatRelativeTime(item.chat.lastMessageAt ?: item.chat.updatedAt),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.unreadCount > 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (item.isPendingWrite) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = "Queued offline",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (item.peerIsTyping) "typing..." else item.previewText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (item.peerIsTyping) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = if (item.unreadCount > 99) "99+" else item.unreadCount.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

fun formatRelativeTime(ts: Timestamp?): String {
    if (ts == null) return ""
    val date = ts.toDate()
    val diffMs = System.currentTimeMillis() - date.time
    return when {
        diffMs < 60_000L -> "now"
        diffMs < 86_400_000L -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        diffMs < 7 * 86_400_000L -> SimpleDateFormat("EEE", Locale.getDefault()).format(date)
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}
