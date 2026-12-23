package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.crypto.CryptoManager
import com.example.data.firebase.ChatRepository
import com.example.data.local.LocalPrefsStore
import com.example.data.model.AppRoute
import com.example.data.model.CallRecord
import com.example.data.model.ContactMatch
import com.example.data.model.DecryptedChat
import com.example.data.model.DecryptedMessage
import com.example.data.model.DirectoryProfile
import com.example.data.model.FriendRequest
import com.example.data.model.GuiPreferences
import com.example.data.model.MainTab
import com.example.data.model.NetworkStatus
import com.example.data.model.PrivateUserInfo
import com.example.data.model.UiState
import com.example.data.util.ContactSyncHelper
import com.example.data.util.NetworkMonitor
import com.example.data.util.NotificationHelper
import com.example.data.util.PlaybackState
import com.example.data.util.VoiceAudioManager
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatAppViewModel(
    private val repository: ChatRepository,
    private val crypto: CryptoManager,
    private val localPrefs: LocalPrefsStore,
    private val voiceManager: VoiceAudioManager,
    private val networkMonitor: NetworkMonitor,
    private val notificationHelper: NotificationHelper,
    val currentUser: FirebaseUser
) : ViewModel() {

    val uid: String = currentUser.uid

    private val _activeRoute = MutableStateFlow<AppRoute>(AppRoute.MainTabs)
    val activeRoute: StateFlow<AppRoute> = _activeRoute.asStateFlow()

    private val _activeTab = MutableStateFlow(MainTab.CHATS)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _searchResult = MutableStateFlow<DirectoryProfile?>(null)
    val searchResult: StateFlow<DirectoryProfile?> = _searchResult.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _syncedContacts = MutableStateFlow<List<ContactMatch>>(emptyList())
    val syncedContacts: StateFlow<List<ContactMatch>> = _syncedContacts.asStateFlow()

    private val _isSyncingContacts = MutableStateFlow(false)
    val isSyncingContacts: StateFlow<Boolean> = _isSyncingContacts.asStateFlow()

    private val _isBootstrapping = MutableStateFlow(true)
    val isBootstrapping: StateFlow<Boolean> = _isBootstrapping.asStateFlow()

    private val seenIncomingCallIds = mutableSetOf<String>()
    private val seenRequestIds = mutableSetOf<String>()
    private val lastNotifiedChatMsgId = mutableMapOf<String, String>()
    private var typingDebounceJob: Job? = null

    val isRecording: StateFlow<Boolean> = voiceManager.isRecording
    val recordingDurationSec: StateFlow<Int> = voiceManager.recordingDurationSec
    val liveWaveform: StateFlow<List<Int>> = voiceManager.liveWaveform
    val playbackState: StateFlow<PlaybackState> = voiceManager.playback

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NetworkStatus.ONLINE)

    val myProfile: StateFlow<DirectoryProfile?> = repository.observeMyDirectory(uid)
        .catch { err -> rethrowPureCancellation(err); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val privateInfo: StateFlow<PrivateUserInfo?> = repository.observePrivateInfo(uid)
        .catch { err -> rethrowPureCancellation(err); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val guiPreferences: StateFlow<GuiPreferences> = repository.observeGuiPreferences(uid)
        .map { it ?: GuiPreferences(userId = uid) }
        .catch { err -> rethrowPureCancellation(err); emit(GuiPreferences(userId = uid)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GuiPreferences(userId = uid))

    val chatsState: StateFlow<UiState<List<DecryptedChat>>> = repository.observeChats(uid)
        .map<_, UiState<List<DecryptedChat>>> { wrappedList ->
            val decrypted = wrappedList.map { w ->
                val chat = w.value
                val peerUid = chat.memberUids.firstOrNull { it != uid }.orEmpty()
                val peerName = chat.memberNames[peerUid] ?: "Cipher User"
                val peerHandle = chat.memberHandles[peerUid].orEmpty()
                val peerColor = chat.memberAvatarColors[peerUid] ?: "#10B981"
                val peerKey = chat.memberPublicKeys[peerUid].orEmpty()
                val unread = (chat.unreadCounts[uid] ?: 0L).toInt()
                val preview = when (chat.lastMessageType) {
                    "VOICE" -> "🎤 Voice note"
                    "CALL_LOG" -> "📞 Call update"
                    "SYSTEM" -> "End-to-end encrypted chat ready"
                    else -> if (chat.lastMessageCiphertext.isNotBlank()) {
                        crypto.decryptText(uid, peerKey, chat.lastMessageCiphertext, chat.lastMessageIv, "ECDH-P256+AES-256-GCM")
                    } else {
                        "Tap to send an encrypted message"
                    }
                }
                DecryptedChat(
                    chat = chat,
                    peerUid = peerUid,
                    peerName = peerName,
                    peerHandle = peerHandle,
                    peerAvatarColor = peerColor,
                    peerPublicKey = peerKey,
                    previewText = preview,
                    unreadCount = unread,
                    peerIsTyping = chat.typingUids.contains(peerUid),
                    isPendingWrite = w.hasPendingWrites
                )
            }
            UiState.Success(decrypted)
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Unable to load chats"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendRequestsState: StateFlow<UiState<List<FriendRequest>>> = repository.observeFriendRequests(uid)
        .map<List<FriendRequest>, UiState<List<FriendRequest>>> { list ->
            UiState.Success(list)
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Unable to load friend requests"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val callsState: StateFlow<UiState<List<CallRecord>>> = repository.observeCalls(uid)
        .map<List<CallRecord>, UiState<List<CallRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).localizedMessage ?: "Unable to load calls"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeChatId: StateFlow<String?> = _activeRoute
        .map { if (it is AppRoute.ChatThread) it.chatId else null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeMessagesState: StateFlow<UiState<List<DecryptedMessage>>> = activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf<UiState<List<DecryptedMessage>>>(UiState.Success(emptyList()))
            } else {
                combine(
                    repository.observeMessages(uid, chatId),
                    chatsState
                ) { wrappedMsgs, cState ->
                    val chat = (cState as? UiState.Success)?.data?.firstOrNull { it.chat.id == chatId }
                    val peerKey = chat?.peerPublicKey.orEmpty()
                    val decrypted = wrappedMsgs.map { w ->
                        val msg = w.value
                        val plain = crypto.decryptText(uid, peerKey, msg.ciphertext, msg.iv, msg.encryptionAlgo)
                        val replyPlain = if (msg.replyPreviewCiphertext.isNotBlank()) {
                            crypto.decryptText(uid, peerKey, msg.replyPreviewCiphertext, msg.replyPreviewIv, msg.encryptionAlgo)
                        } else ""
                        DecryptedMessage(
                            message = msg,
                            plaintext = plain,
                            replyPreviewText = replyPlain,
                            isMine = msg.senderId == uid,
                            isPendingWrite = w.hasPendingWrites
                        )
                    }
                    UiState.Success(decrypted) as UiState<List<DecryptedMessage>>
                }.catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).localizedMessage ?: "Unable to load messages"))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            val result = repository.ensureUserInitialized(currentUser, crypto)
            result.onFailure {
                _toastEvents.tryEmit(it.localizedMessage ?: "Account setup failed")
            }
            _isBootstrapping.value = false
        }

        // Sync GUI preferences to DataStore cache for instant startup styling
        viewModelScope.launch {
            guiPreferences.collect { gui ->
                localPrefs.saveAppearance(
                    themeMode = gui.themeMode,
                    amoledBlack = gui.amoledBlack,
                    accentPalette = gui.accentPalette,
                    bubbleRadiusDp = gui.bubbleRadiusDp.toInt(),
                    fontScale = gui.fontScale.toFloat(),
                    compactMode = gui.compactMode,
                    wallpaperStyle = gui.wallpaperStyle,
                    showSafetyBadges = gui.showSafetyBadges
                )
            }
        }

        // Sync screenshot block setting locally
        viewModelScope.launch {
            privateInfo.collect { info ->
                if (info != null) {
                    localPrefs.saveScreenshotBlock(info.screenshotBlock)
                }
            }
        }

        // Incoming message local notifications
        viewModelScope.launch {
            chatsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val priv = privateInfo.value
                if (priv?.pushAlertsEnabled == false) return@collect
                val currentOpenChat = (activeRoute.value as? AppRoute.ChatThread)?.chatId
                state.data.forEach { item ->
                    val key = "${item.chat.lastMessageAt?.seconds}_${item.chat.lastMessageSenderId}"
                    val prev = lastNotifiedChatMsgId[item.chat.id]
                    if (prev != null && prev != key && item.unreadCount > 0 &&
                        item.chat.lastMessageSenderId != uid &&
                        currentOpenChat != item.chat.id &&
                        priv?.blockedUids?.contains(item.peerUid) != true
                    ) {
                        notificationHelper.showMessageAlert(
                            senderName = item.peerName,
                            preview = item.previewText,
                            hidePreview = priv?.hideNotificationPreview == true
                        )
                    }
                    lastNotifiedChatMsgId[item.chat.id] = key
                }
            }
        }

        // Incoming call alerts
        viewModelScope.launch {
            callsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val ringing = state.data.firstOrNull { it.status == "RINGING" && it.calleeId == uid }
                if (ringing != null && seenIncomingCallIds.add(ringing.id)) {
                    notificationHelper.showIncomingCallAlert(ringing.callerName, ringing.callType == "VIDEO")
                }
            }
        }

        // Friend request alerts
        viewModelScope.launch {
            friendRequestsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val incoming = state.data.filter { it.toUid == uid && it.status == "PENDING" }
                incoming.forEach { req ->
                    if (seenRequestIds.size > 0 && seenRequestIds.add(req.id)) {
                        notificationHelper.showFriendRequestAlert(req.fromName, req.fromHandle)
                    } else {
                        seenRequestIds.add(req.id)
                    }
                }
            }
        }
    }

    // --- NAVIGATION ---
    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
    }

    fun openChat(chatId: String) {
        _activeRoute.value = AppRoute.ChatThread(chatId)
    }

    fun openRoute(route: AppRoute) {
        _activeRoute.value = route
    }

    fun navigateBack() {
        voiceManager.stopPlayback()
        voiceManager.stopRecordingAndDiscard()
        _activeRoute.value = AppRoute.MainTabs
    }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    // --- SAFETY NUMBER ---
    fun getConversationSafetyNumber(peerPublicKey: String): String {
        val myPub = crypto.getOrCreateIdentity(uid).publicKeyBase64
        return crypto.computeConversationSafetyNumber(myPub, peerPublicKey)
    }

    // --- MESSAGING ---
    fun sendTextMessage(chatItem: DecryptedChat, text: String, replyTo: DecryptedMessage? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val result = repository.sendEncryptedMessage(
                chat = chatItem.chat,
                peerUid = chatItem.peerUid,
                peerPublicKey = chatItem.peerPublicKey,
                crypto = crypto,
                messageType = "TEXT",
                textContent = trimmed,
                replyToId = replyTo?.message?.id,
                replyPreviewPlaintext = replyTo?.plaintext
            )
            result.onFailure {
                _toastEvents.tryEmit("Queued locally — will sync when online")
            }
        }
    }

    fun startVoiceRecording() {
        val lowData = privateInfo.value?.lowDataMode == true || networkStatus.value == NetworkStatus.LOW_BANDWIDTH
        val started = voiceManager.startRecording(viewModelScope, lowData)
        if (!started) {
            _toastEvents.tryEmit("Unable to start microphone recording")
        }
    }

    fun cancelVoiceRecording() {
        voiceManager.stopRecordingAndDiscard()
    }

    fun stopAndSendVoiceNote(chatItem: DecryptedChat, replyTo: DecryptedMessage? = null) {
        val note = voiceManager.stopAndBuildNote()
        if (note == null) {
            _toastEvents.tryEmit("Recording too short")
            return
        }
        viewModelScope.launch {
            val result = repository.sendEncryptedMessage(
                chat = chatItem.chat,
                peerUid = chatItem.peerUid,
                peerPublicKey = chatItem.peerPublicKey,
                crypto = crypto,
                messageType = "VOICE",
                textContent = "Voice note (${note.durationSec}s)",
                voiceDurationSec = note.durationSec,
                voiceWaveform = note.waveform,
                voiceAudioBytes = note.bytes,
                replyToId = replyTo?.message?.id,
                replyPreviewPlaintext = replyTo?.plaintext
            )
            result.onFailure {
                _toastEvents.tryEmit("Voice note failed to send")
            }
        }
    }

    fun toggleVoicePlayback(chatItem: DecryptedChat, decrypted: DecryptedMessage) {
        val packed = decrypted.message.voiceAudioBase64
        if (packed.isBlank()) {
            _toastEvents.tryEmit("Audio payload unavailable")
            return
        }
        val audioBytes = crypto.decryptBytes(uid, chatItem.peerPublicKey, packed)
        if (audioBytes == null) {
            _toastEvents.tryEmit("Unable to decrypt voice note")
            return
        }
        voiceManager.togglePlayback(viewModelScope, decrypted.message.id, audioBytes)
    }

    fun toggleReaction(chatId: String, decrypted: DecryptedMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, decrypted.message, emoji)
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(chatId, messageId).onSuccess {
                _toastEvents.tryEmit("Message deleted")
            }
        }
    }

    fun markChatRead(chatItem: DecryptedChat, messages: List<DecryptedMessage>) {
        val sendReceipt = privateInfo.value?.readReceipts ?: true
        val unread = messages.map { it.message }.filter { it.senderId != uid && it.deliveryStatus != "READ" }
        if (unread.isEmpty() && chatItem.unreadCount == 0) return
        viewModelScope.launch {
            repository.markMessagesRead(chatItem.chat, unread, sendReceipt)
        }
    }

    fun notifyTyping(chatItem: DecryptedChat, isTyping: Boolean) {
        if (privateInfo.value?.typingIndicators == false || privateInfo.value?.lowDataMode == true) return
        typingDebounceJob?.cancel()
        typingDebounceJob = viewModelScope.launch {
            repository.setTyping(chatItem.chat, isTyping)
            if (isTyping) {
                delay(3500L)
                repository.setTyping(chatItem.chat, false)
            }
        }
    }

    fun updateDisappearingTimer(chatId: String, hours: Long) {
        viewModelScope.launch {
            repository.updateChatDisappearing(chatId, hours).onSuccess {
                val label = when (hours) {
                    24L -> "24 hours"
                    168L -> "7 days"
                    720L -> "30 days"
                    else -> "Off"
                }
                _toastEvents.tryEmit("Disappearing messages: $label")
            }
        }
    }

    // --- CONTACTS & FRIEND REQUESTS ---
    fun searchByHandle(rawHandle: String) {
        viewModelScope.launch {
            _isSearching.value = true
            _searchResult.value = null
            repository.findProfileByHandle(rawHandle)
                .onSuccess { profile ->
                    _searchResult.value = profile
                    if (profile == null) _toastEvents.tryEmit("No user found for @${rawHandle.trim().removePrefix("@")}")
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Search failed") }
            _isSearching.value = false
        }
    }

    fun clearSearchResult() {
        _searchResult.value = null
    }

    fun syncDeviceContacts(context: Context) {
        viewModelScope.launch {
            _isSyncingContacts.value = true
            val hashed = ContactSyncHelper.readHashedContacts(context)
            val matches = mutableListOf<ContactMatch>()
            hashed.forEach { contact ->
                val found = repository.findProfileByPhoneHash(contact.phoneHash).getOrNull()
                if (found != null && found.userId != uid) {
                    matches.add(ContactMatch(contact.displayName, found))
                }
            }
            _syncedContacts.value = matches
            _isSyncingContacts.value = false
            if (matches.isEmpty()) {
                _toastEvents.tryEmit("Scanned ${hashed.size} contacts (hashed locally). No matches yet.")
            } else {
                _toastEvents.tryEmit("Found ${matches.size} contact(s) on CipherChat!")
            }
        }
    }

    fun sendFriendRequest(peer: DirectoryProfile) {
        val me = myProfile.value ?: return
        viewModelScope.launch {
            repository.sendFriendRequest(me, peer)
                .onSuccess { _toastEvents.tryEmit("Request sent to @${peer.handle}") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not send request") }
        }
    }

    fun respondToRequest(request: FriendRequest, accept: Boolean) {
        val me = myProfile.value ?: return
        viewModelScope.launch {
            repository.respondToFriendRequest(request, accept, me)
                .onSuccess { chatId ->
                    if (accept && chatId != null) {
                        _toastEvents.tryEmit("Connected with ${request.fromName}")
                        openChat(chatId)
                    } else {
                        _toastEvents.tryEmit("Request declined")
                    }
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Action failed") }
        }
    }

    fun cancelRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelFriendRequest(requestId).onSuccess {
                _toastEvents.tryEmit("Request cancelled")
            }
        }
    }

    // --- CALL SIGNALING ---
    fun startCall(peerUid: String, peerName: String, peerAvatarColor: String, isVideo: Boolean) {
        val me = myProfile.value ?: return
        viewModelScope.launch {
            val peer = repository.getPeerProfile(peerUid).getOrNull()
                ?: DirectoryProfile(
                    userId = peerUid,
                    displayName = peerName,
                    avatarColor = peerAvatarColor
                )
            repository.startCall(me, peer, isVideo)
                .onSuccess { callId -> openRoute(AppRoute.ActiveCall(callId)) }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not place call") }
        }
    }

    fun acceptIncomingCall(callId: String) {
        viewModelScope.launch {
            repository.updateCall(callId, "ACCEPTED")
            openRoute(AppRoute.ActiveCall(callId))
        }
    }

    fun declineIncomingCall(callId: String) {
        viewModelScope.launch {
            repository.updateCall(callId, "DECLINED")
        }
    }

    fun endCall(callId: String, durationSec: Long) {
        viewModelScope.launch {
            repository.updateCall(callId, "ENDED", durationSec = durationSec)
            if (activeRoute.value is AppRoute.ActiveCall) {
                navigateBack()
            }
        }
    }

    fun toggleCallVideo(callId: String, durationSec: Long, toVideo: Boolean) {
        viewModelScope.launch {
            repository.updateCall(callId, "ACCEPTED", durationSec, if (toVideo) "VIDEO" else "VOICE")
        }
    }

    // --- PROFILE, PRIVACY & GUI ---
    fun updateProfile(displayName: String, handle: String, bio: String, avatarColor: String, phone: String?) {
        val me = myProfile.value ?: return
        viewModelScope.launch {
            repository.updateProfile(me, displayName, handle, bio, avatarColor, phone)
                .onSuccess {
                    _toastEvents.tryEmit("Profile saved securely")
                    navigateBack()
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to save profile") }
        }
    }

    fun updatePrivacy(fields: Map<String, Any>) {
        viewModelScope.launch {
            repository.updatePrivacyFields(uid, fields)
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not save privacy setting") }
        }
    }

    fun toggleBlockUser(peerUid: String) {
        val current = privateInfo.value?.blockedUids.orEmpty()
        val updated = if (current.contains(peerUid)) current - peerUid else current + peerUid
        updatePrivacy(mapOf("blockedUids" to updated))
        _toastEvents.tryEmit(if (updated.contains(peerUid)) "User blocked" else "User unblocked")
    }

    fun saveGui(next: GuiPreferences) {
        viewModelScope.launch {
            localPrefs.saveAppearance(
                themeMode = next.themeMode,
                amoledBlack = next.amoledBlack,
                accentPalette = next.accentPalette,
                bubbleRadiusDp = next.bubbleRadiusDp.toInt(),
                fontScale = next.fontScale.toFloat(),
                compactMode = next.compactMode,
                wallpaperStyle = next.wallpaperStyle,
                showSafetyBadges = next.showSafetyBadges
            )
            repository.saveGuiPreferences(uid, next)
        }
    }

    fun setAppLock(enabled: Boolean, pin: String? = null) {
        viewModelScope.launch {
            localPrefs.saveAppLock(enabled, pin)
            updatePrivacy(mapOf("appLockEnabled" to enabled))
            _toastEvents.tryEmit(if (enabled) "App Lock enabled" else "App Lock disabled")
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun rethrowPureCancellation(error: Throwable) {
        if (unwrapFirestoreError(error) == null && error is CancellationException) throw error
    }
}
