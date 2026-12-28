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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
    val mediaMime: String? = null,
    val mediaName: String? = null,
    val mediaSizeBytes: Int? = null,
    val caption: String? = null,
    val ttl: Int = 5,
    val hopCount: Int = 0,
    val transport: String = "cloud",
    val forwarded: Boolean = false,
    val replyToStatusId: String? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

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
    val mediaMime: String? = null,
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
