package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.ContactMatch
import com.example.data.model.DirectoryProfile
import com.example.data.model.FriendRequest
import com.example.data.model.UiState
import com.example.ui.components.CipherAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess

@Composable
fun ContactsTabScreen(
    currentUid: String,
    myProfile: DirectoryProfile?,
    requestsState: UiState<List<FriendRequest>>,
    searchResult: DirectoryProfile?,
    isSearching: Boolean,
    syncedContacts: List<ContactMatch>,
    isSyncingContacts: Boolean,
    onSearchHandle: (String) -> Unit,
    onSendRequest: (DirectoryProfile) -> Unit,
    onRespondRequest: (FriendRequest, Boolean) -> Unit,
    onCancelRequest: (String) -> Unit,
    onSyncContacts: () -> Unit
) {
    val context = LocalContext.current
    var handleQuery by remember { mutableStateOf("") }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onSyncContacts()
    }

    val requests = (requestsState as? UiState.Success)?.data.orEmpty()
    val incoming = requests.filter { it.toUid == currentUid && it.status == "PENDING" }
    val outgoing = requests.filter { it.fromUid == currentUid && it.status == "PENDING" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Contacts & Requests", style = MaterialTheme.typography.headlineMedium)
                myProfile?.let {
                    Text(
                        "Your handle: @${it.handle}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Handle Search Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Find friend by @handle", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = handleQuery,
                            onValueChange = { handleQuery = it },
                            placeholder = { Text("e.g. puneet_dhiman") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("handle_search_input")
                        )
                        Button(
                            onClick = { onSearchHandle(handleQuery) },
                            enabled = handleQuery.trim().length >= 3 && !isSearching,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("handle_search_button")
                        ) {
                            if (isSearching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                    }

                    searchResult?.let { peer ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CipherAvatar(peer.displayName, peer.avatarColor, size = 44.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${peer.handle}", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                }
                                if (peer.userId != currentUid) {
                                    FilledTonalButton(onClick = { onSendRequest(peer) }) {
                                        Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add")
                                    }
                                } else {
                                    Text("You", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Privacy-Preserving Contact Sync
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync Device Contacts", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Phone numbers are hashed with SHA-256 on your device before matching.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onSyncContacts()
                            else contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        enabled = !isSyncingContacts,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("sync_contacts_button")
                    ) {
                        if (isSyncingContacts) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else {
                            Icon(Icons.Default.Sync, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }
                }
            }
        }

        if (syncedContacts.isNotEmpty()) {
            item { Text("Synced Matches", style = MaterialTheme.typography.titleSmall) }
            items(syncedContacts, key = { it.profile.userId }) { match ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CipherAvatar(match.profile.displayName, match.profile.avatarColor, size = 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(match.contactName, style = MaterialTheme.typography.titleSmall)
                            Text("@${match.profile.handle}", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        FilledTonalButton(onClick = { onSendRequest(match.profile) }) { Text("Connect") }
                    }
                }
            }
        }

        if (incoming.isNotEmpty()) {
            item { Text("Incoming Requests (${incoming.size})", style = MaterialTheme.typography.titleSmall) }
            items(incoming, key = { it.id }) { req ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CipherAvatar(req.fromName, req.fromAvatarColor, size = 46.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(req.fromName, style = MaterialTheme.typography.titleSmall)
                            Text("@${req.fromHandle}", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { onRespondRequest(req, false) }) {
                            Icon(Icons.Default.Close, contentDescription = "Decline", tint = StatusDanger)
                        }
                        IconButton(onClick = { onRespondRequest(req, true) }) {
                            Icon(Icons.Default.Check, contentDescription = "Accept", tint = StatusSuccess)
                        }
                    }
                }
            }
        }

        if (outgoing.isNotEmpty()) {
            item { Text("Sent Requests (${outgoing.size})", style = MaterialTheme.typography.titleSmall) }
            items(outgoing, key = { it.id }) { req ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CipherAvatar(req.toName, req.toAvatarColor, size = 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(req.toName, style = MaterialTheme.typography.titleSmall)
                            Text("Pending · @${req.toHandle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { onCancelRequest(req.id) },
                            colors = ButtonDefaults.filledTonalButtonColors(contentColor = StatusDanger)
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}
