package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val handle: String = "",
    val linkoId: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarColor: String = "#EF4444",
    val avatarBase64: String? = null,
    val contactUids: List<String> = emptyList(),
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
    val defaultTtl: Int = 5,
    val fcmToken: String? = null,
    @get:com.google.firebase.firestore.PropertyName("isOnline")
    @field:com.google.firebase.firestore.PropertyName("isOnline")
    val online: Boolean = false,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    val showLastSeen: Boolean = true,
    val blockedUids: List<String> = emptyList(),
    val callerTuneId: String = "classic_ringback",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PeerCallerTune(
    val tuneId: String,
    val title: String,
    val localClipFile: java.io.File? = null
)

@Keep
@IgnoreExtraProperties
data class HandleIndex(
    @DocumentId val id: String = "",
    val uid: String = "",
    val handle: String = "",
    val linkoId: String = "",
    val displayName: String = "",
    val avatarColor: String = "#EF4444",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LinkoIdIndex(
    @DocumentId val id: String = "",
    val uid: String = "",
    val linkoId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val avatarColor: String = "#EF4444",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicKeyDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val kty: String = "EC",
    val crv: String = "P-256",
    val x: String = "",
    val y: String = "",
    val algorithm: String = "ECDH-P256-AES-GCM-256",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RecoveryKeyDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val keyHash: String = "",
    val handle: String = "",
    val linkoId: String = "",
    val displayName: String = "",
    val avatarColor: String = "#EF4444",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = "direct",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val title: String = "",
    val description: String = "",
    val accentColor: String = "#EF4444",
    val avatarBase64: String? = null,
    val pinnedMessageId: String? = null,
    val pinnedMessagePreview: String? = null,
    val disappearingHours: Int = 0,
    val adminsOnly: Boolean = false,
    val inviteCode: String? = null,
    val pinnedByUids: List<String> = emptyList(),
    val mutedByUids: List<String> = emptyList(),
    val hiddenByUids: List<String> = emptyList(),
    val lastPreview: String = "",
    val lastSenderUid: String = "",
    val lastMessageType: String = "text",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberHandles: Map<String, String> = emptyMap(),
    val memberColors: Map<String, String> = emptyMap(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun peerUid(myUid: String): String =
        memberUids.firstOrNull { it != myUid } ?: myUid

    fun displayTitle(myUid: String): String =
        if (type == "group") title.ifBlank { "Untitled Group" }
        else memberNames[peerUid(myUid)]?.ifBlank { null } ?: "LINKO Contact"

    fun displayHandle(myUid: String): String =
        if (type == "group") "${memberUids.size} members"
        else memberHandles[peerUid(myUid)]?.let { if (it.startsWith("@")) it else "@$it" } ?: "@user"

    fun displayColor(myUid: String): String =
        if (type == "group") accentColor
        else memberColors[peerUid(myUid)] ?: accentColor
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "text",
    val encrypted: Boolean = false,
    val ciphertext: String = "",
    val mediaBase64: String? = null,
    val mediaChunkCount: Int? = null,
    val mediaMime: String? = null,
    val mediaName: String? = null,
    val mediaSizeBytes: Int? = null,
    val caption: String? = null,
    val ttl: Int = 5,
    val hopCount: Int = 0,
    val transport: String = "cloud",
    val forwarded: Boolean = false,
    val replyToStatusId: String? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    val pollQuestion: String? = null,
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, List<String>> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val deliveredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return exp <= nowMs
    }
}

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorColor: String = "#EF4444",
    val viewerIds: List<String> = emptyList(),
    val statusType: String = "text",
    val text: String = "",
    val bgColor: String = "#09090B",
    val mediaBase64: String? = null,
    val mediaChunkCount: Int? = null,
    val mediaMime: String? = null,
    val mediaName: String? = null,
    val mediaSizeBytes: Int? = null,
    val hasMusic: Boolean = false,
    val musicTitle: String = "",
    val musicDurationMs: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return exp <= nowMs
    }
}

@Keep
@IgnoreExtraProperties
data class StatusAudioDoc(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val viewerIds: List<String> = emptyList(),
    val title: String = "",
    val audioBase64: String = "",
    val mimeType: String = "audio/mp4",
    val durationMs: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IncomingCall(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerHandle: String = "",
    val callerColor: String = "#EF4444",
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleeHandle: String = "",
    val calleeColor: String = "#EF4444",
    val memberUids: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val conversationId: String = "",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val lastReactionEmoji: String = "",
    val lastReactionBy: String = "",
    @ServerTimestamp val lastReactionAt: Timestamp? = null,
    val videoUpgradeState: String = "none",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupCallRoom(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val memberUids: List<String> = emptyList(),
    val participantUids: List<String> = emptyList(),
    val participantMeta: Map<String, Map<String, Any>> = emptyMap(),
    val callType: String = "voice",
    val status: String = "active",
    val hostUid: String = "",
    val lastReactionEmoji: String = "",
    val lastReactionBy: String = "",
    @ServerTimestamp val lastReactionAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupCallSignal(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val memberUids: List<String> = emptyList(),
    val signalType: String = "offer",
    val payload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val memberUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LookupResult(
    val uid: String,
    val handle: String,
    val linkoId: String,
    val displayName: String,
    val bio: String = "",
    val avatarColor: String = "#EF4444",
    val avatarBase64: String? = null
)

@Keep
@IgnoreExtraProperties
data class StatusViewDoc(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val viewerUid: String = "",
    val viewerName: String = "",
    val viewerHandle: String = "",
    val viewerColor: String = "#EF4444",
    val reactionEmoji: String = "",
    @ServerTimestamp val viewedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupInviteDoc(
    @DocumentId val id: String = "",
    val code: String = "",
    val conversationId: String = "",
    val title: String = "",
    val accentColor: String = "#EF4444",
    val createdBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PeerPresence(
    val online: Boolean = false,
    val lastSeenAt: Timestamp? = null,
    val showLastSeen: Boolean = true
) {
    fun isCurrentlyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!showLastSeen || !online) return false
        val seenMs = lastSeenAt?.toDate()?.time ?: return false
        return (nowMs - seenMs) <= 3 * 60 * 1000L
    }
}

data class StarredMessageItem(
    val conversationId: String,
    val conversationTitle: String,
    val message: ChatMessage,
    val decryptedText: String
)

@Keep
@IgnoreExtraProperties
data class AppUpdateConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val releaseNotes: String = "",
    val downloadUrl: String = "",
    val forceUpdate: Boolean = false,
    val sha256: String = ""
)
