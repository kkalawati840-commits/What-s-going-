package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class DirectoryProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val avatarColor: String = "#10B981",
    val publicKey: String = "",
    val safetyFingerprint: String = "",
    val presenceStatus: String = "ONLINE",
    val hideLastSeen: Boolean = false,
    val phoneHash: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateUserInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val phoneVerified: Boolean = false,
    val readReceipts: Boolean = true,
    val showLastSeen: Boolean = true,
    val typingIndicators: Boolean = true,
    val screenshotBlock: Boolean = false,
    val appLockEnabled: Boolean = false,
    val disappearingHours: Long = 0L,
    val pushAlertsEnabled: Boolean = true,
    val hideNotificationPreview: Boolean = false,
    val lowDataMode: Boolean = false,
    val blockedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GuiPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = "DARK",
    val amoledBlack: Boolean = false,
    val accentPalette: String = "EMERALD",
    val bubbleRadiusDp: Long = 18L,
    val fontScale: Double = 1.0,
    val compactMode: Boolean = false,
    val wallpaperStyle: String = "TOPO",
    val showSafetyBadges: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val participantUids: List<String> = emptyList(),
    val fromName: String = "",
    val fromHandle: String = "",
    val fromAvatarColor: String = "#10B981",
    val toName: String = "",
    val toHandle: String = "",
    val toAvatarColor: String = "#3B82F6",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberHandles: Map<String, String> = emptyMap(),
    val memberAvatarColors: Map<String, String> = emptyMap(),
    val memberPublicKeys: Map<String, String> = emptyMap(),
    val lastMessageCiphertext: String = "",
    val lastMessageIv: String = "",
    val lastMessageType: String = "TEXT",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val typingUids: List<String> = emptyList(),
    val disappearingHours: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Message(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "TEXT",
    val ciphertext: String = "",
    val iv: String = "",
    val encryptionAlgo: String = "ECDH-P256+AES-256-GCM",
    val voiceDurationSec: Long = 0L,
    val voiceWaveform: List<Long> = emptyList(),
    val voiceAudioBase64: String = "",
    val replyToMessageId: String = "",
    val replyPreviewCiphertext: String = "",
    val replyPreviewIv: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val deliveryStatus: String = "SENT",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val memberUids: List<String> = emptyList(),
    val callerName: String = "",
    val callerAvatarColor: String = "#10B981",
    val calleeName: String = "",
    val calleeAvatarColor: String = "#3B82F6",
    val callType: String = "VOICE",
    val status: String = "RINGING",
    val durationSec: Long = 0L,
    val encrypted: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DecryptedChat(
    val chat: Chat,
    val peerUid: String,
    val peerName: String,
    val peerHandle: String,
    val peerAvatarColor: String,
    val peerPublicKey: String,
    val previewText: String,
    val unreadCount: Int,
    val peerIsTyping: Boolean,
    val isPendingWrite: Boolean
)

data class DecryptedMessage(
    val message: Message,
    val plaintext: String,
    val replyPreviewText: String,
    val isMine: Boolean,
    val isPendingWrite: Boolean
)

data class ContactMatch(
    val contactName: String,
    val profile: DirectoryProfile
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class NetworkStatus { ONLINE, LOW_BANDWIDTH, OFFLINE }

sealed interface AppRoute {
    data object MainTabs : AppRoute
    data class ChatThread(val chatId: String) : AppRoute
    data class ActiveCall(val callId: String) : AppRoute
    data object AppearanceStudio : AppRoute
    data object PrivacySecurity : AppRoute
    data object ProfileEdit : AppRoute
}

enum class MainTab(val label: String) {
    CHATS("Chats"),
    CALLS("Calls"),
    CONTACTS("Contacts"),
    SETTINGS("Settings")
}
