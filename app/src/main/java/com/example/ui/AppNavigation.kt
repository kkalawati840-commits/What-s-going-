package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.crypto.CryptoManager
import com.example.data.firebase.ChatRepository
import com.example.data.local.LocalAppearanceState
import com.example.data.local.LocalPrefsStore
import com.example.data.model.AppRoute
import com.example.data.model.MainTab
import com.example.data.model.UiState
import com.example.data.util.NetworkMonitor
import com.example.data.util.NotificationHelper
import com.example.data.util.VoiceAudioManager
import com.example.ui.auth.performSignOut
import com.example.ui.components.CallIncomingOverlay
import com.example.ui.components.PinLockScreen
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AppearanceStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsTabScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.ContactsTabScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ProfileEditScreen
import com.example.ui.screens.SettingsTabScreen
import com.example.ui.theme.CipherChatTheme
import com.example.ui.viewmodel.ChatAppViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

@Composable
fun CipherChatRoot(
    onScreenshotBlockChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val localPrefs = remember(context) { LocalPrefsStore(context) }
    val localAppearance by localPrefs.state.collectAsStateWithLifecycle(initialValue = LocalAppearanceState())

    LaunchedEffect(localAppearance.screenshotBlock) {
        onScreenshotBlockChanged(localAppearance.screenshotBlock)
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    var unlockedThisSession by remember { mutableStateOf(false) }

    CipherChatTheme(
        themeMode = localAppearance.themeMode,
        amoledBlack = localAppearance.amoledBlack,
        accentPaletteId = localAppearance.accentPalette,
        bubbleRadiusDp = localAppearance.bubbleRadiusDp,
        fontScale = localAppearance.fontScale,
        compactMode = localAppearance.compactMode,
        wallpaperStyle = localAppearance.wallpaperStyle,
        showSafetyBadges = localAppearance.showSafetyBadges
    ) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        } else if (localAppearance.appLockEnabled && localAppearance.hasPin && !unlockedThisSession) {
            PinLockScreen(
                onPinComplete = { localPrefs.verifyPin(it) },
                onUnlocked = { unlockedThisSession = true }
            )
        } else {
            key(user.uid) {
                AuthenticatedApp(
                    user = user,
                    localPrefs = localPrefs
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    user: FirebaseUser,
    localPrefs: LocalPrefsStore
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: ChatAppViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                ChatAppViewModel(
                    repository = ChatRepository(app),
                    crypto = CryptoManager(app),
                    localPrefs = localPrefs,
                    voiceManager = VoiceAudioManager(app),
                    networkMonitor = NetworkMonitor(app),
                    notificationHelper = NotificationHelper(app),
                    currentUser = user
                )
            }
        }
    )

    val activeRoute by vm.activeRoute.collectAsStateWithLifecycle()
    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val networkStatus by vm.networkStatus.collectAsStateWithLifecycle()
    val myProfile by vm.myProfile.collectAsStateWithLifecycle()
    val privateInfo by vm.privateInfo.collectAsStateWithLifecycle()
    val guiPrefs by vm.guiPreferences.collectAsStateWithLifecycle()
    val chatsState by vm.chatsState.collectAsStateWithLifecycle()
    val messagesState by vm.activeMessagesState.collectAsStateWithLifecycle()
    val requestsState by vm.friendRequestsState.collectAsStateWithLifecycle()
    val callsState by vm.callsState.collectAsStateWithLifecycle()
    val searchResult by vm.searchResult.collectAsStateWithLifecycle()
    val isSearching by vm.isSearching.collectAsStateWithLifecycle()
    val syncedContacts by vm.syncedContacts.collectAsStateWithLifecycle()
    val isSyncingContacts by vm.isSyncingContacts.collectAsStateWithLifecycle()
    val isRecording by vm.isRecording.collectAsStateWithLifecycle()
    val recDuration by vm.recordingDurationSec.collectAsStateWithLifecycle()
    val liveWaveform by vm.liveWaveform.collectAsStateWithLifecycle()
    val playbackState by vm.playbackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.toastEvents.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val totalUnread = remember(chatsState) {
        (chatsState as? UiState.Success)?.data?.sumOf { it.unreadCount } ?: 0
    }
    val pendingRequestCount = remember(requestsState, user.uid) {
        (requestsState as? UiState.Success)?.data?.count { it.toUid == user.uid && it.status == "PENDING" } ?: 0
    }
    val ringingCall = remember(callsState, user.uid) {
        (callsState as? UiState.Success)?.data?.firstOrNull {
            it.status == "RINGING" && it.calleeId == user.uid
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val route = activeRoute) {
            is AppRoute.ChatThread -> {
                val chatItem = (chatsState as? UiState.Success)?.data?.firstOrNull { it.chat.id == route.chatId }
                if (chatItem != null) {
                    ChatThreadScreen(
                        chatItem = chatItem,
                        messagesState = messagesState,
                        networkStatus = networkStatus,
                        safetyNumber = vm.getConversationSafetyNumber(chatItem.peerPublicKey),
                        isRecording = isRecording,
                        recordingDurationSec = recDuration,
                        liveWaveform = liveWaveform,
                        playbackState = playbackState,
                        isBlocked = privateInfo?.blockedUids?.contains(chatItem.peerUid) == true,
                        onBack = { vm.navigateBack() },
                        onSendText = { txt, reply -> vm.sendTextMessage(chatItem, txt, reply) },
                        onStartRecord = { vm.startVoiceRecording() },
                        onCancelRecord = { vm.cancelVoiceRecording() },
                        onStopSendRecord = { reply -> vm.stopAndSendVoiceNote(chatItem, reply) },
                        onTogglePlayback = { dm -> vm.toggleVoicePlayback(chatItem, dm) },
                        onToggleReaction = { dm, emoji -> vm.toggleReaction(chatItem.chat.id, dm, emoji) },
                        onDeleteMessage = { msgId -> vm.deleteMessage(chatItem.chat.id, msgId) },
                        onMarkRead = { msgs -> vm.markChatRead(chatItem, msgs) },
                        onTypingChanged = { typing -> vm.notifyTyping(chatItem, typing) },
                        onPlaceCall = { isVideo -> vm.startCall(chatItem.peerUid, chatItem.peerName, chatItem.peerAvatarColor, isVideo) },
                        onSetDisappearing = { h -> vm.updateDisappearingTimer(chatItem.chat.id, h) },
                        onToggleBlock = { vm.toggleBlockUser(chatItem.peerUid) },
                        onCopiedToast = { vm.emitToast("Safety number copied") }
                    )
                } else {
                    LaunchedEffect(Unit) { vm.navigateBack() }
                }
            }
            is AppRoute.ActiveCall -> {
                val call = (callsState as? UiState.Success)?.data?.firstOrNull { it.id == route.callId }
                ActiveCallScreen(
                    currentUid = user.uid,
                    call = call,
                    onEndCall = { sec -> vm.endCall(route.callId, sec) },
                    onToggleVideo = { sec, toVideo -> vm.toggleCallVideo(route.callId, sec, toVideo) }
                )
            }
            AppRoute.AppearanceStudio -> AppearanceStudioScreen(
                gui = guiPrefs,
                onUpdateGui = { vm.saveGui(it) },
                onBack = { vm.navigateBack() }
            )
            AppRoute.PrivacySecurity -> PrivacySecurityScreen(
                profile = myProfile,
                privateInfo = privateInfo,
                onUpdatePrivacy = { vm.updatePrivacy(it) },
                onSetAppLock = { enabled, pin -> vm.setAppLock(enabled, pin) },
                onCopiedToast = { vm.emitToast("Identity fingerprint copied") },
                onBack = { vm.navigateBack() }
            )
            AppRoute.ProfileEdit -> ProfileEditScreen(
                profile = myProfile,
                privateInfo = privateInfo,
                onSave = { name, handle, bio, color, phone -> vm.updateProfile(name, handle, bio, color, phone) },
                onBack = { vm.navigateBack() }
            )
            AppRoute.MainTabs -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp
                    val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                        Box(modifier = contentMod) {
                            when (activeTab) {
                                MainTab.CHATS -> ChatsTabScreen(
                                    chatsState = chatsState,
                                    networkStatus = networkStatus,
                                    blockedUids = privateInfo?.blockedUids.orEmpty(),
                                    onChatClick = { vm.openChat(it) },
                                    onNewChatClick = { vm.selectTab(MainTab.CONTACTS) }
                                )
                                MainTab.CALLS -> CallsTabScreen(
                                    currentUid = user.uid,
                                    callsState = callsState,
                                    onPlaceCall = { peerUid, peerName, color, isVideo ->
                                        vm.startCall(peerUid, peerName, color, isVideo)
                                    }
                                )
                                MainTab.CONTACTS -> ContactsTabScreen(
                                    currentUid = user.uid,
                                    myProfile = myProfile,
                                    requestsState = requestsState,
                                    searchResult = searchResult,
                                    isSearching = isSearching,
                                    syncedContacts = syncedContacts,
                                    isSyncingContacts = isSyncingContacts,
                                    onSearchHandle = { vm.searchByHandle(it) },
                                    onSendRequest = { vm.sendFriendRequest(it) },
                                    onRespondRequest = { req, acc -> vm.respondToRequest(req, acc) },
                                    onCancelRequest = { vm.cancelRequest(it) },
                                    onSyncContacts = { vm.syncDeviceContacts(context) }
                                )
                                MainTab.SETTINGS -> SettingsTabScreen(
                                    profile = myProfile,
                                    privateInfo = privateInfo,
                                    onEditProfile = { vm.openRoute(AppRoute.ProfileEdit) },
                                    onOpenAppearance = { vm.openRoute(AppRoute.AppearanceStudio) },
                                    onOpenPrivacy = { vm.openRoute(AppRoute.PrivacySecurity) },
                                    onSignOut = { performSignOut(credentialManager, scope) }
                                )
                            }
                        }
                    }

                    if (useRail) {
                        Row(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                            NavigationRail {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { vm.selectTab(tab) },
                                        icon = { TabIcon(tab, selected, totalUnread, pendingRequestCount) },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                            tabContent(Modifier.weight(1f).fillMaxSize())
                        }
                    } else {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets.navigationBars,
                            bottomBar = {
                                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = activeTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { vm.selectTab(tab) },
                                            icon = { TabIcon(tab, selected, totalUnread, pendingRequestCount) },
                                            label = { Text(tab.label) }
                                        )
                                    }
                                }
                            }
                        ) { padding ->
                            tabContent(Modifier.fillMaxSize().statusBarsPadding().padding(padding))
                        }
                    }
                }
            }
        }

        // Floating Snackbar on sub-screens
        if (activeRoute != AppRoute.MainTabs) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp)
            )
        }

        // Real-time Incoming Call Banner overlay
        if (ringingCall != null && activeRoute !is AppRoute.ActiveCall) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            ) {
                CallIncomingOverlay(
                    call = ringingCall,
                    onAccept = { vm.acceptIncomingCall(ringingCall.id) },
                    onDecline = { vm.declineIncomingCall(ringingCall.id) }
                )
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean, unreadChats: Int, pendingRequests: Int) {
    val icon = when (tab) {
        MainTab.CHATS -> if (selected) Icons.Default.ChatBubble else Icons.Outlined.ChatBubbleOutline
        MainTab.CALLS -> if (selected) Icons.Default.Call else Icons.Outlined.Call
        MainTab.CONTACTS -> if (selected) Icons.Default.People else Icons.Outlined.PeopleOutline
        MainTab.SETTINGS -> if (selected) Icons.Default.Settings else Icons.Outlined.Settings
    }
    val badgeCount = when (tab) {
        MainTab.CHATS -> unreadChats
        MainTab.CONTACTS -> pendingRequests
        else -> 0
    }
    if (badgeCount > 0) {
        BadgedBox(badge = { Badge { Text(if (badgeCount > 9) "9+" else badgeCount.toString()) } }) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
