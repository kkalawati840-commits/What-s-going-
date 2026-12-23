package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.crypto.CryptoManager
import com.example.data.model.CallRecord
import com.example.data.model.Chat
import com.example.data.model.DirectoryProfile
import com.example.data.model.FriendRequest
import com.example.data.model.GuiPreferences
import com.example.data.model.Message
import com.example.data.model.PrivateUserInfo
import com.example.ui.theme.AvatarPaletteHex
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.math.abs

data class PendingWrapped<T>(
    val value: T,
    val hasPendingWrites: Boolean
)

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- ACCOUNT BOOTSTRAP ---
    suspend fun ensureUserInitialized(user: FirebaseUser, crypto: CryptoManager): Result<DirectoryProfile> {
        val uid = user.uid
        return try {
            val identity = crypto.getOrCreateIdentity(uid)
            val dirRef = db.collection("directory").document(uid)
            val existingDir = dirRef.get().await()
            val avatarColor = AvatarPaletteHex[abs(uid.hashCode()) % AvatarPaletteHex.size]

            val profile = if (!existingDir.exists()) {
                val baseHandle = buildSafeHandle(user.email, user.displayName, uid)
                val finalHandle = reserveUniqueHandle(uid, baseHandle)
                val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Cipher User").take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "handle" to finalHandle,
                    "bio" to "Encrypted with CipherChat",
                    "photoUrl" to (user.photoUrl?.toString()?.take(500)),
                    "avatarColor" to avatarColor,
                    "publicKey" to identity.publicKeyBase64,
                    "safetyFingerprint" to identity.safetyFingerprint,
                    "presenceStatus" to "ONLINE",
                    "hideLastSeen" to false,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                dirRef.set(payload).await()
                DirectoryProfile(
                    id = uid,
                    userId = uid,
                    displayName = displayName,
                    handle = finalHandle,
                    bio = "Encrypted with CipherChat",
                    photoUrl = user.photoUrl?.toString().orEmpty(),
                    avatarColor = avatarColor,
                    publicKey = identity.publicKeyBase64,
                    safetyFingerprint = identity.safetyFingerprint,
                    presenceStatus = "ONLINE",
                    hideLastSeen = false
                )
            } else {
                // Keep E2EE key & presence synced without touching createdAt
                dirRef.update(
                    mapOf(
                        "publicKey" to identity.publicKeyBase64,
                        "safetyFingerprint" to identity.safetyFingerprint,
                        "presenceStatus" to "ONLINE",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                existingDir.toObject(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.copy(publicKey = identity.publicKeyBase64, safetyFingerprint = identity.safetyFingerprint)
                    ?: DirectoryProfile(id = uid, userId = uid, publicKey = identity.publicKeyBase64, safetyFingerprint = identity.safetyFingerprint)
            }

            // Ensure private PII doc exists
            val privRef = db.collection("users").document(uid).collection("private").document("info")
            if (!privRef.get().await().exists()) {
                val privPayload = mapOf(
                    "userId" to uid,
                    "email" to (user.email?.take(160)),
                    "phoneVerified" to false,
                    "readReceipts" to true,
                    "showLastSeen" to true,
                    "typingIndicators" to true,
                    "screenshotBlock" to false,
                    "appLockEnabled" to false,
                    "disappearingHours" to 0L,
                    "pushAlertsEnabled" to true,
                    "hideNotificationPreview" to false,
                    "lowDataMode" to false,
                    "blockedUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                privRef.set(privPayload).await()
            }

            // Ensure GUI preferences doc exists
            val guiRef = db.collection("users").document(uid).collection("preferences").document("gui")
            if (!guiRef.get().await().exists()) {
                val guiPayload = mapOf(
                    "userId" to uid,
                    "themeMode" to "DARK",
                    "amoledBlack" to false,
                    "accentPalette" to "EMERALD",
                    "bubbleRadiusDp" to 18L,
                    "fontScale" to 1.0,
                    "compactMode" to false,
                    "wallpaperStyle" to "TOPO",
                    "showSafetyBadges" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                guiRef.set(guiPayload).await()
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "directory/$uid")
            Result.failure(e)
        }
    }

    private suspend fun reserveUniqueHandle(uid: String, base: String): String {
        val cleanBase = base.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(22).ifEmpty { "user" }
        val candidates = listOf(cleanBase) + (1..5).map { "${cleanBase}_${uid.take(4).lowercase()}$it" }
        for (candidate in candidates) {
            val valid = candidate.padEnd(3, 'x').take(30)
            val ref = db.collection("handles").document(valid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                return valid
            }
            if (snap.getString("userId") == uid) return valid
        }
        val fallback = "u_${uid.take(12).lowercase().filter { it.isLetterOrDigit() }}"
        db.collection("handles").document(fallback)
            .set(mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
        return fallback
    }

    // --- OBSERVE STREAMS ---
    fun observeMyDirectory(uid: String): Flow<DirectoryProfile?> = flow {
        val path = "directory/$uid"
        emitAll(
            db.collection("directory").document(uid)
                .snapshots()
                .map { it.toObject(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.GET, path, error); throw error }
        )
    }

    fun observePrivateInfo(uid: String): Flow<PrivateUserInfo?> = flow {
        val path = "users/$uid/private/info"
        emitAll(
            db.collection("users").document(uid).collection("private").document("info")
                .snapshots()
                .map { it.toObject(PrivateUserInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.GET, path, error); throw error }
        )
    }

    fun observeGuiPreferences(uid: String): Flow<GuiPreferences?> = flow {
        val path = "users/$uid/preferences/gui"
        emitAll(
            db.collection("users").document(uid).collection("preferences").document("gui")
                .snapshots()
                .map { it.toObject(GuiPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.GET, path, error); throw error }
        )
    }

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        val path = "friend_requests"
        emitAll(
            db.collection("friend_requests")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.LIST, path, error); throw error }
        )
    }

    fun observeChats(uid: String): Flow<List<PendingWrapped<Chat>>> = flow {
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        val chat = doc.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        chat?.let { PendingWrapped(it, doc.metadata.hasPendingWrites()) }
                    }.sortedByDescending { it.value.lastMessageAt ?: it.value.updatedAt ?: it.value.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.LIST, path, error); throw error }
        )
    }

    fun observeMessages(uid: String, chatId: String): Flow<List<PendingWrapped<Message>>> = flow {
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val nowMs = System.currentTimeMillis()
                    snap.documents.mapNotNull { doc ->
                        val msg = doc.toObject(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (msg != null) {
                            val exp = msg.expiresAt?.toDate()?.time
                            if (exp != null && exp < nowMs) null
                            else PendingWrapped(msg, doc.metadata.hasPendingWrites())
                        } else null
                    }.sortedBy { it.value.createdAt ?: Timestamp(Date(nowMs)) }
                }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.LIST, path, error); throw error }
        )
    }

    fun observeCalls(uid: String): Flow<List<CallRecord>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> logFlowErrorIfActive(uid, OperationType.LIST, path, error); throw error }
        )
    }

    // --- LOOKUPS & CONTACT SYNC ---
    suspend fun findProfileByHandle(rawHandle: String): Result<DirectoryProfile?> {
        val clean = rawHandle.trim().removePrefix("@").lowercase()
        if (!clean.matches(Regex("^[a-z0-9_]{3,30}$"))) {
            return Result.failure(IllegalArgumentException("Handle must be 3–30 lowercase letters, numbers, or underscores."))
        }
        return try {
            requireUserId()
            val lookup = db.collection("handles").document(clean).get().await()
            val targetUid = lookup.getString("userId") ?: return Result.success(null)
            val profile = db.collection("directory").document(targetUid).get().await()
                .toObject(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "handles/$clean")
            Result.failure(e)
        }
    }

    suspend fun findProfileByPhoneHash(phoneHash: String): Result<DirectoryProfile?> {
        return try {
            requireUserId()
            val lookup = db.collection("phone_hashes").document(phoneHash).get().await()
            val targetUid = lookup.getString("userId") ?: return Result.success(null)
            val profile = db.collection("directory").document(targetUid).get().await()
                .toObject(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "phone_hashes/$phoneHash")
            Result.failure(e)
        }
    }

    suspend fun getPeerProfile(peerUid: String): Result<DirectoryProfile?> {
        return try {
            requireUserId()
            val snap = db.collection("directory").document(peerUid).get().await()
            Result.success(snap.toObject(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "directory/$peerUid")
            Result.failure(e)
        }
    }

    // --- FRIEND REQUESTS & CHAT CREATION ---
    suspend fun sendFriendRequest(me: DirectoryProfile, peer: DirectoryProfile): Result<Unit> {
        val reqId = "${me.userId}_${peer.userId}"
        return try {
            val uid = requireUserId()
            check(uid == me.userId)
            require(me.userId != peer.userId) { "You can't send a friend request to yourself." }
            val ref = db.collection("friend_requests").document(reqId)
            val existing = ref.get().await()
            if (existing.exists() && existing.getString("status") == "PENDING") {
                return Result.success(Unit)
            }
            if (existing.exists() && existing.getString("status") != "PENDING") {
                ref.delete().await()
            }
            val payload = mapOf(
                "fromUid" to me.userId,
                "toUid" to peer.userId,
                "participantUids" to listOf(me.userId, peer.userId),
                "fromName" to me.displayName.take(60),
                "fromHandle" to me.handle,
                "fromAvatarColor" to me.avatarColor,
                "toName" to peer.displayName.take(60),
                "toHandle" to peer.handle,
                "toAvatarColor" to peer.avatarColor,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "friend_requests/$reqId")
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(request: FriendRequest, accept: Boolean, myProfile: DirectoryProfile): Result<String?> {
        return try {
            val uid = requireUserId()
            check(uid == request.toUid)
            val reqRef = db.collection("friend_requests").document(request.id)
            reqRef.update(
                mapOf(
                    "status" to if (accept) "ACCEPTED" else "DECLINED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (!accept) return Result.success(null)
            val peer = getPeerProfile(request.fromUid).getOrNull()
                ?: return Result.failure(IllegalStateException("Peer profile unavailable"))
            ensureChatExists(myProfile, peer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friend_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "friend_requests/$requestId")
            Result.failure(e)
        }
    }

    suspend fun ensureChatExists(me: DirectoryProfile, peer: DirectoryProfile): Result<String> {
        val sorted = listOf(me.userId, peer.userId).sorted()
        val chatId = "${sorted[0]}_${sorted[1]}"
        return try {
            requireUserId()
            val ref = db.collection("chats").document(chatId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "memberUids" to sorted,
                    "memberNames" to mapOf(me.userId to me.displayName.take(60), peer.userId to peer.displayName.take(60)),
                    "memberHandles" to mapOf(me.userId to me.handle, peer.userId to peer.handle),
                    "memberAvatarColors" to mapOf(me.userId to me.avatarColor, peer.userId to peer.avatarColor),
                    "memberPublicKeys" to mapOf(me.userId to me.publicKey, peer.userId to peer.publicKey),
                    "lastMessageType" to "SYSTEM",
                    "lastMessageSenderId" to me.userId,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to mapOf(me.userId to 0L, peer.userId to 0L),
                    "typingUids" to emptyList<String>(),
                    "disappearingHours" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                // Keep latest public keys in sync
                ref.update(
                    mapOf(
                        "memberPublicKeys" to mapOf(me.userId to me.publicKey, peer.userId to peer.publicKey),
                        "memberNames" to mapOf(me.userId to me.displayName.take(60), peer.userId to peer.displayName.take(60)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "chats/$chatId")
            Result.failure(e)
        }
    }

    // --- ENCRYPTED MESSAGING (Offline Queue Enabled via Persistent Cache) ---
    suspend fun sendEncryptedMessage(
        chat: Chat,
        peerUid: String,
        peerPublicKey: String,
        crypto: CryptoManager,
        messageType: String,
        textContent: String,
        voiceDurationSec: Int = 0,
        voiceWaveform: List<Int> = emptyList(),
        voiceAudioBytes: ByteArray? = null,
        replyToId: String? = null,
        replyPreviewPlaintext: String? = null
    ): Result<Unit> {
        val chatId = chat.id
        return try {
            val uid = requireUserId()
            val encrypted = crypto.encryptText(uid, peerPublicKey, textContent.take(2000))
            val encryptedVoice = voiceAudioBytes?.let { crypto.encryptBytes(uid, peerPublicKey, it) }
            val encryptedReply = if (!replyPreviewPlaintext.isNullOrBlank()) {
                crypto.encryptText(uid, peerPublicKey, replyPreviewPlaintext.take(160))
            } else null

            val expiresAtTs = if (chat.disappearingHours > 0L) {
                Timestamp(Date(System.currentTimeMillis() + chat.disappearingHours * 3600_000L))
            } else null

            val msgRef = db.collection("chats").document(chatId).collection("messages").document()
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "memberUids" to chat.memberUids,
                "messageType" to messageType,
                "ciphertext" to encrypted.ciphertext,
                "iv" to encrypted.iv,
                "encryptionAlgo" to encrypted.algo,
                "voiceDurationSec" to (if (messageType == "VOICE") voiceDurationSec.coerceIn(0, 180).toLong() else null),
                "voiceWaveform" to (if (messageType == "VOICE") voiceWaveform.take(80).map { it.toLong() } else null),
                "voiceAudioBase64" to encryptedVoice?.first,
                "replyToMessageId" to replyToId,
                "replyPreviewCiphertext" to encryptedReply?.ciphertext,
                "replyPreviewIv" to encryptedReply?.iv,
                "reactions" to emptyMap<String, String>(),
                "deliveryStatus" to "SENT",
                "expiresAt" to expiresAtTs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val newUnread = chat.unreadCounts.toMutableMap()
            newUnread[peerUid] = (newUnread[peerUid] ?: 0L) + 1L
            newUnread[uid] = 0L

            val chatUpdate = mapOf(
                "lastMessageCiphertext" to encrypted.ciphertext,
                "lastMessageIv" to encrypted.iv,
                "lastMessageType" to messageType,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to newUnread,
                "typingUids" to chat.typingUids.filter { it != uid },
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Batch write commits immediately to local persistent queue if offline
            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(db.collection("chats").document(chatId), chatUpdate)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: Message, emoji: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun markMessagesRead(chat: Chat, unreadMessages: List<Message>, sendReadReceipt: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            var hasChanges = false
            val targetStatus = if (sendReadReceipt) "READ" else "DELIVERED"
            unreadMessages.take(25).forEach { msg ->
                if (msg.senderId != uid && msg.deliveryStatus != "READ" && msg.deliveryStatus != targetStatus) {
                    val ref = db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                    batch.update(ref, mapOf("deliveryStatus" to targetStatus, "updatedAt" to FieldValue.serverTimestamp()))
                    hasChanges = true
                }
            }
            if ((chat.unreadCounts[uid] ?: 0L) > 0L) {
                val updated = chat.unreadCounts.toMutableMap()
                updated[uid] = 0L
                batch.update(
                    db.collection("chats").document(chat.id),
                    mapOf("unreadCounts" to updated, "updatedAt" to FieldValue.serverTimestamp())
                )
                hasChanges = true
            }
            if (hasChanges) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun setTyping(chat: Chat, isTyping: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val next = if (isTyping) (chat.typingUids + uid).distinct().take(2) else chat.typingUids.filter { it != uid }
            if (next == chat.typingUids) return Result.success(Unit)
            db.collection("chats").document(chat.id)
                .update(mapOf("typingUids" to next, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateChatDisappearing(chatId: String, hours: Long): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .update(mapOf("disappearingHours" to hours, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    // --- CALL SIGNALING ---
    suspend fun startCall(me: DirectoryProfile, peer: DirectoryProfile, isVideo: Boolean): Result<String> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document()
            val payload = mapOf(
                "callerId" to uid,
                "calleeId" to peer.userId,
                "memberUids" to listOf(uid, peer.userId).sorted(),
                "callerName" to me.displayName.take(60),
                "callerAvatarColor" to me.avatarColor,
                "calleeName" to peer.displayName.take(60),
                "calleeAvatarColor" to peer.avatarColor,
                "callType" to if (isVideo) "VIDEO" else "VOICE",
                "status" to "RINGING",
                "durationSec" to 0L,
                "encrypted" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun updateCall(callId: String, status: String, durationSec: Long = 0L, callType: String? = null): Result<Unit> {
        return try {
            requireUserId()
            val data = mutableMapOf<String, Any>(
                "status" to status,
                "durationSec" to durationSec.coerceIn(0L, 86400L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (callType != null) data["callType"] = callType
            db.collection("calls").document(callId).update(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    // --- PROFILE, PRIVACY & GUI SETTINGS ---
    suspend fun updateProfile(
        me: DirectoryProfile,
        displayName: String,
        newHandle: String,
        bio: String,
        avatarColor: String,
        phoneNumber: String?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanHandle = newHandle.trim().removePrefix("@").lowercase()
            require(cleanHandle.matches(Regex("^[a-z0-9_]{3,30}$"))) {
                "Handle must be 3–30 lowercase letters, numbers, or underscores."
            }
            if (cleanHandle != me.handle) {
                val targetRef = db.collection("handles").document(cleanHandle)
                val snap = targetRef.get().await()
                if (snap.exists() && snap.getString("userId") != uid) {
                    return Result.failure(IllegalArgumentException("@$cleanHandle is already taken."))
                }
                targetRef.set(mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                if (me.handle.isNotBlank()) {
                    runCatching { db.collection("handles").document(me.handle).delete().await() }
                }
            }

            val dirUpdates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(60).ifEmpty { "Cipher User" },
                "handle" to cleanHandle,
                "bio" to bio.trim().take(180),
                "avatarColor" to avatarColor,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val phoneHash = phoneNumber?.let { CryptoManager.hashPhoneSha256(it) }
            if (phoneHash != null) {
                dirUpdates["phoneHash"] = phoneHash
                val hashRef = db.collection("phone_hashes").document(phoneHash)
                if (!hashRef.get().await().exists()) {
                    hashRef.set(mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                }
            }
            db.collection("directory").document(uid).update(dirUpdates).await()

            if (!phoneNumber.isNullOrBlank()) {
                db.collection("users").document(uid).collection("private").document("info")
                    .update(
                        mapOf(
                            "phoneNumber" to phoneNumber.trim().take(24),
                            "phoneVerified" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/${me.userId}")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyFields(uid: String, fields: Map<String, Any>): Result<Unit> {
        return try {
            val myUid = requireUserId()
            check(myUid == uid)
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid).collection("private").document("info")
                .update(payload).await()

            if (fields.containsKey("showLastSeen")) {
                val hide = !(fields["showLastSeen"] as Boolean)
                db.collection("directory").document(uid)
                    .update(mapOf("hideLastSeen" to hide, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/info")
            Result.failure(e)
        }
    }

    suspend fun saveGuiPreferences(uid: String, prefs: GuiPreferences): Result<Unit> {
        return try {
            val myUid = requireUserId()
            check(myUid == uid)
            val ref = db.collection("users").document(uid).collection("preferences").document("gui")
            ref.update(
                mapOf(
                    "themeMode" to prefs.themeMode,
                    "amoledBlack" to prefs.amoledBlack,
                    "accentPalette" to prefs.accentPalette,
                    "bubbleRadiusDp" to prefs.bubbleRadiusDp.coerceIn(4L, 28L),
                    "fontScale" to prefs.fontScale.coerceIn(0.85, 1.35),
                    "compactMode" to prefs.compactMode,
                    "wallpaperStyle" to prefs.wallpaperStyle,
                    "showSafetyBadges" to prefs.showSafetyBadges,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/preferences/gui")
            Result.failure(e)
        }
    }

    private fun logFlowErrorIfActive(uid: String, op: OperationType, path: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) return
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(fsError ?: error, op, path)
        }
    }

    companion object {
        @Volatile
        private var configuredDb: FirebaseFirestore? = null

        private fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            configuredDb?.let { return it }
            synchronized(this) {
                configuredDb?.let { return it }
                val databaseId = context.getString(R.string.firestore_database_id)
                val instance = FirebaseFirestore.getInstance(databaseId)
                runCatching {
                    instance.firestoreSettings = firestoreSettings {
                        setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder().build()
                        )
                    }
                }
                configuredDb = instance
                return instance
            }
        }

        private fun buildSafeHandle(email: String?, displayName: String?, uid: String): String {
            val fromEmail = email?.substringBefore("@")?.lowercase()?.filter { it.isLetterOrDigit() || it == '_' }
            val fromName = displayName?.lowercase()?.replace(" ", "_")?.filter { it.isLetterOrDigit() || it == '_' }
            val raw = listOfNotNull(fromName, fromEmail).firstOrNull { it.length >= 3 } ?: "cipher_${uid.take(5).lowercase()}"
            return raw.take(20).padEnd(3, 'x')
        }
    }
}
