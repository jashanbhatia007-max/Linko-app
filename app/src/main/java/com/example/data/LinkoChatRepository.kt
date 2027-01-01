package com.example.data

import android.content.Context
import android.util.Base64
import com.example.crypto.LinkoCrypto
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Date

class LinkoChatRepository(
    private val core: LinkoRepository
) {
    private val db: FirebaseFirestore get() = core.db

    fun directConversationId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "dm_${sorted[0]}_${sorted[1]}".take(120)
    }

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (core.currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, uid: String): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (core.currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeStatuses(uid: String): Flow<List<StatusUpdate>> = flow {
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("viewerIds", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (core.currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCalls(uid: String): Flow<List<IncomingCall>> = flow {
        val path = "incomingCalls"
        emitAll(
            db.collection("incomingCalls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IncomingCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (core.currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    private fun safeHexColor(color: String?): String =
        color?.takeIf { it.matches(Regex("^#[0-9a-fA-F]{6,8}$")) } ?: "#EF4444"

    suspend fun openOrCreateDirectChat(me: UserProfile, peer: LookupResult): Result<Conversation> {
        val convId = directConversationId(me.uid, peer.uid)
        val path = "conversations/$convId"
        return try {
            val uid = core.requireUserId()
            if (peer.uid.isBlank() || peer.uid == uid) {
                return Result.failure(IllegalArgumentException("Cannot start a chat with yourself."))
            }
            val ref = db.collection("conversations").document(convId)
            val snap = ref.get().await()
            if (snap.exists()) {
                core.addContactUid(me, peer.uid)
                val existing = snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    return Result.success(existing.copy(id = existing.id.ifBlank { convId }))
                }
            }

            val peerColor = safeHexColor(peer.avatarColor)
            val myColor = safeHexColor(me.avatarColor)
            val members = listOf(uid, peer.uid).distinct().sorted()
            val payload = mapOf(
                "type" to "direct",
                "memberUids" to members,
                "adminUids" to emptyList<String>(),
                "title" to "",
                "description" to "",
                "accentColor" to peerColor,
                "lastPreview" to "🔒 End-to-end encrypted",
                "lastSenderUid" to uid,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUids" to emptyList<String>(),
                "memberNames" to mapOf(uid to me.displayName, peer.uid to peer.displayName),
                "memberHandles" to mapOf(uid to me.handle, peer.uid to peer.handle),
                "memberColors" to mapOf(uid to myColor, peer.uid to peerColor),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            core.addContactUid(me, peer.uid)

            Result.success(
                Conversation(
                    id = convId,
                    type = "direct",
                    memberUids = members,
                    accentColor = peerColor,
                    lastPreview = "🔒 End-to-end encrypted",
                    lastSenderUid = uid,
                    lastMessageType = "system",
                    memberNames = mapOf(uid to me.displayName, peer.uid to peer.displayName),
                    memberHandles = mapOf(uid to me.handle, peer.uid to peer.handle),
                    memberColors = mapOf(uid to myColor, peer.uid to peerColor),
                    createdBy = uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        me: UserProfile,
        name: String,
        description: String,
        accentColor: String,
        extraMembers: List<LookupResult>,
        avatarBase64: String? = null
    ): Result<Conversation> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("conversations").document()
            val memberUids = (listOf(uid) + extraMembers.map { it.uid }).distinct().take(50)
            val safeAccent = safeHexColor(accentColor)
            val names = mutableMapOf(uid to me.displayName)
            val handles = mutableMapOf(uid to me.handle)
            val colors = mutableMapOf(uid to safeHexColor(me.avatarColor))
            extraMembers.forEach { m ->
                names[m.uid] = m.displayName
                handles[m.uid] = m.handle
                colors[m.uid] = safeHexColor(m.avatarColor)
            }

            val cleanName = name.trim().take(60)
            val cleanDesc = description.trim().take(200)
            val cleanAvatar = avatarBase64?.takeIf { it.isNotBlank() && it.length <= 750_000 }
            val payload = mutableMapOf<String, Any?>(
                "type" to "group",
                "memberUids" to memberUids,
                "adminUids" to listOf(uid),
                "title" to cleanName,
                "description" to cleanDesc,
                "accentColor" to safeAccent,
                "avatarBase64" to cleanAvatar,
                "lastPreview" to "Group created",
                "lastSenderUid" to uid,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUids" to emptyList<String>(),
                "memberNames" to names,
                "memberHandles" to handles,
                "memberColors" to colors,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(
                Conversation(
                    id = ref.id,
                    type = "group",
                    memberUids = memberUids,
                    adminUids = listOf(uid),
                    title = cleanName,
                    description = cleanDesc,
                    accentColor = safeAccent,
                    avatarBase64 = cleanAvatar,
                    lastPreview = "Group created",
                    lastSenderUid = uid,
                    lastMessageType = "system",
                    memberNames = names,
                    memberHandles = handles,
                    memberColors = colors,
                    createdBy = uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(
        conversationId: String,
        name: String,
        description: String,
        accentColor: String,
        avatarBase64: String? = null,
        removeAvatar: Boolean = false
    ): Result<Unit> {
        return try {
            core.requireUserId()
            val updates = mutableMapOf<String, Any>(
                "title" to name.trim().take(60),
                "description" to description.trim().take(200),
                "accentColor" to safeHexColor(accentColor),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (removeAvatar) {
                updates["avatarBase64"] = FieldValue.delete()
            } else if (!avatarBase64.isNullOrBlank() && avatarBase64.length <= 750_000) {
                updates["avatarBase64"] = avatarBase64
            }
            db.collection("conversations").document(conversationId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun addGroupMember(conv: Conversation, member: LookupResult): Result<Unit> {
        return try {
            core.requireUserId()
            if (conv.memberUids.contains(member.uid)) return Result.success(Unit)
            val newUids = (conv.memberUids + member.uid).distinct().take(50)
            val newNames = conv.memberNames + (member.uid to member.displayName)
            val newHandles = conv.memberHandles + (member.uid to member.handle)
            val newColors = conv.memberColors + (member.uid to member.avatarColor)
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "memberUids" to newUids,
                    "memberNames" to newNames,
                    "memberHandles" to newHandles,
                    "memberColors" to newColors,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(conv: Conversation, targetUid: String): Result<Unit> {
        return try {
            core.requireUserId()
            val newUids = conv.memberUids.filter { it != targetUid }
            if (newUids.isEmpty()) {
                return deleteConversation(conv.id)
            }
            val newAdmins = conv.adminUids.filter { it != targetUid }.ifEmpty { listOf(newUids.first()) }
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "memberUids" to newUids,
                    "adminUids" to newAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val msgs = db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val batch = db.batch()
            msgs.documents.forEach { batch.delete(it.reference) }
            batch.delete(db.collection("conversations").document(conversationId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$conversationId")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conv: Conversation,
        me: UserProfile,
        messageType: String,
        plainText: String,
        media: CompressedMedia? = null,
        caption: String? = null,
        forwarded: Boolean = false,
        replyToStatusId: String? = null,
        replyToMessageId: String? = null,
        replyToSenderName: String? = null,
        replyToPreview: String? = null,
        expiresAt: Timestamp? = null
    ): Result<Unit> {
        val convRef = db.collection("conversations").document(conv.id)
        val msgRef = convRef.collection("messages").document()
        return try {
            val uid = core.requireUserId()
            val isDirect = conv.type == "direct"
            val sharedKey = if (isDirect) core.getSharedAesKey(conv.peerUid(uid)) else null

            val shouldEncrypt = isDirect && sharedKey != null &&
                messageType !in listOf("missed_voice", "missed_video", "system")

            val storedCiphertext = if (shouldEncrypt && sharedKey != null) {
                LinkoCrypto.encryptMessage(plainText, sharedKey)
            } else {
                plainText.take(12_000)
            }
            val storedCaption = if (!caption.isNullOrBlank()) {
                if (shouldEncrypt && sharedKey != null) LinkoCrypto.encryptMessage(caption, sharedKey)
                else caption.take(4000)
            } else null

            val genericPreview = if (isDirect) {
                when (messageType) {
                    "image" -> "🔒 Encrypted Photo"
                    "video" -> "🔒 Encrypted Video"
                    "file" -> "🔒 Encrypted File"
                    "voice" -> "🔒 Encrypted Voice Note"
                    "missed_voice" -> "Missed voice call"
                    "missed_video" -> "Missed video call"
                    else -> "🔒 Encrypted message"
                }
            } else {
                when (messageType) {
                    "image" -> "Photo"
                    "video" -> "Video"
                    "file" -> media?.fileName ?: "File"
                    "voice" -> "Voice note"
                    "missed_voice" -> "Missed voice call"
                    "missed_video" -> "Missed video call"
                    else -> plainText.take(100)
                }
            }

            val computedExpiresAt = expiresAt ?: if (conv.disappearingHours > 0) {
                Timestamp(Date(System.currentTimeMillis() + conv.disappearingHours * 3_600_000L))
            } else null

            val payload = mutableMapOf<String, Any?>(
                "senderUid" to uid,
                "senderName" to me.displayName,
                "memberUids" to conv.memberUids,
                "messageType" to messageType,
                "encrypted" to shouldEncrypt,
                "ciphertext" to storedCiphertext,
                "mediaBase64" to media?.base64,
                "mediaMime" to media?.mimeType,
                "mediaName" to media?.fileName,
                "mediaSizeBytes" to media?.sizeBytes,
                "caption" to storedCaption,
                "ttl" to me.defaultTtl.let { if (it in listOf(3, 5, 8)) it else 5 },
                "hopCount" to 0,
                "transport" to "cloud",
                "forwarded" to forwarded,
                "replyToStatusId" to replyToStatusId,
                "replyToMessageId" to replyToMessageId?.take(128),
                "replyToSenderName" to replyToSenderName?.take(50),
                "replyToPreview" to replyToPreview?.take(160),
                "reactions" to emptyMap<String, List<String>>(),
                "deliveredByUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "expiresAt" to computedExpiresAt,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                convRef,
                mapOf(
                    "lastPreview" to genericPreview,
                    "lastSenderUid" to uid,
                    "lastMessageType" to messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to conv.typingUids.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(convId: String, msg: ChatMessage, emoji: String): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val currentList = msg.reactions[emoji] ?: emptyList()
            val nextList = if (currentList.contains(uid)) currentList - uid else (currentList + uid).distinct()
            val nextMap = msg.reactions.toMutableMap().apply {
                if (nextList.isEmpty()) remove(emoji) else put(emoji, nextList)
            }
            db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .update("reactions", nextMap)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId/messages/${msg.id}")
            Result.failure(e)
        }
    }

    suspend fun markMessagesDelivered(convId: String, messages: List<ChatMessage>, uid: String) {
        val undelivered = messages.filter {
            it.senderUid != uid && !it.deliveredByUids.contains(uid)
        }.takeLast(25)
        if (undelivered.isEmpty()) return
        try {
            val batch = db.batch()
            undelivered.forEach { m ->
                batch.update(
                    db.collection("conversations").document(convId).collection("messages").document(m.id),
                    "deliveredByUids",
                    (m.deliveredByUids + uid).distinct().take(50)
                )
            }
            batch.commit().await()
        } catch (_: Exception) {
        }
    }

    suspend fun editMessage(
        convId: String,
        conv: Conversation,
        msg: ChatMessage,
        newPlainText: String
    ): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val isDirect = conv.type == "direct"
            val sharedKey = if (isDirect && msg.encrypted) core.getSharedAesKey(conv.peerUid(uid)) else null
            val storedCiphertext = if (msg.encrypted && sharedKey != null) {
                LinkoCrypto.encryptMessage(newPlainText.trim().take(12_000), sharedKey)
            } else {
                newPlainText.trim().take(12_000)
            }
            db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .update(
                    mapOf(
                        "ciphertext" to storedCiphertext,
                        "edited" to true
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId/messages/${msg.id}")
            Result.failure(e)
        }
    }

    suspend fun unsendMessage(convId: String, msg: ChatMessage): Result<Unit> {
        return try {
            core.requireUserId()
            db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .update(
                    mapOf(
                        "ciphertext" to "This message was deleted",
                        "caption" to FieldValue.delete(),
                        "deleted" to true,
                        "messageType" to "text"
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId/messages/${msg.id}")
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(convId: String, msg: ChatMessage): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val next = if (msg.starredByUids.contains(uid)) {
                msg.starredByUids - uid
            } else {
                (msg.starredByUids + uid).distinct().take(50)
            }
            db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .update("starredByUids", next)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId/messages/${msg.id}")
            Result.failure(e)
        }
    }

    suspend fun sendPoll(
        conv: Conversation,
        me: UserProfile,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val convRef = db.collection("conversations").document(conv.id)
        val msgRef = convRef.collection("messages").document()
        return try {
            val uid = core.requireUserId()
            val cleanQ = question.trim().take(200)
            val cleanOpts = options.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(6)
            require(cleanQ.isNotEmpty() && cleanOpts.size >= 2) { "Poll needs a question and at least 2 options." }
            val expiresAt = if (conv.disappearingHours > 0) {
                Timestamp(Date(System.currentTimeMillis() + conv.disappearingHours * 3_600_000L))
            } else null
            val payload = mutableMapOf<String, Any?>(
                "senderUid" to uid,
                "senderName" to me.displayName,
                "memberUids" to conv.memberUids,
                "messageType" to "poll",
                "encrypted" to false,
                "ciphertext" to cleanQ,
                "pollQuestion" to cleanQ,
                "pollOptions" to cleanOpts,
                "pollVotes" to emptyMap<String, List<String>>(),
                "ttl" to me.defaultTtl.let { if (it in listOf(3, 5, 8)) it else 5 },
                "hopCount" to 0,
                "transport" to "cloud",
                "forwarded" to false,
                "reactions" to emptyMap<String, List<String>>(),
                "deliveredByUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                convRef,
                mapOf(
                    "lastPreview" to "📊 Poll: ${cleanQ.take(60)}",
                    "lastSenderUid" to uid,
                    "lastMessageType" to "poll",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to conv.typingUids.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun votePoll(convId: String, msg: ChatMessage, optionIndex: Int): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val key = optionIndex.toString()
            val nextVotes = mutableMapOf<String, List<String>>()
            msg.pollVotes.forEach { (k, voters) ->
                val filtered = voters.filter { it != uid }
                if (filtered.isNotEmpty()) nextVotes[k] = filtered
            }
            val alreadyVotedThis = msg.pollVotes[key]?.contains(uid) == true
            if (!alreadyVotedThis) {
                nextVotes[key] = ((nextVotes[key] ?: emptyList()) + uid).distinct().take(50)
            }
            db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .update("pollVotes", nextVotes)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId/messages/${msg.id}")
            Result.failure(e)
        }
    }

    suspend fun pinMessage(convId: String, messageId: String?, preview: String?): Result<Unit> {
        return try {
            core.requireUserId()
            val updates = if (messageId.isNullOrBlank()) {
                mapOf(
                    "pinnedMessageId" to FieldValue.delete(),
                    "pinnedMessagePreview" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "pinnedMessageId" to messageId.take(128),
                    "pinnedMessagePreview" to (preview ?: "Pinned message").take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("conversations").document(convId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun toggleConvFlag(conv: Conversation, fieldName: String, uid: String): Result<Unit> {
        return try {
            core.requireUserId()
            val current = when (fieldName) {
                "pinnedByUids" -> conv.pinnedByUids
                "mutedByUids" -> conv.mutedByUids
                "hiddenByUids" -> conv.hiddenByUids
                else -> emptyList()
            }
            val next = if (current.contains(uid)) current - uid else (current + uid).distinct().take(50)
            db.collection("conversations").document(conv.id)
                .update(mapOf(fieldName to next, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}")
            Result.failure(e)
        }
    }

    suspend fun setDisappearingHours(convId: String, hours: Int): Result<Unit> {
        return try {
            core.requireUserId()
            val valid = if (hours in listOf(0, 24, 168)) hours else 0
            db.collection("conversations").document(convId)
                .update(mapOf("disappearingHours" to valid, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun setGroupAdminsOnly(convId: String, adminsOnly: Boolean): Result<Unit> {
        return try {
            core.requireUserId()
            db.collection("conversations").document(convId)
                .update(mapOf("adminsOnly" to adminsOnly, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun createOrGetGroupInvite(conv: Conversation): Result<String> {
        return try {
            val uid = core.requireUserId()
            val existing = conv.inviteCode?.takeIf { it.matches(Regex("^LNK-GRP-[A-Z0-9]{4,8}$")) }
            if (existing != null) return Result.success(existing)
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val suffix = (1..6).map { alphabet.random() }.joinToString("")
            val code = "LNK-GRP-$suffix"
            val batch = db.batch()
            batch.set(
                db.collection("groupInvites").document(code),
                mapOf(
                    "code" to code,
                    "conversationId" to conv.id,
                    "title" to conv.title.take(60),
                    "accentColor" to safeHexColor(conv.accentColor),
                    "createdBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("conversations").document(conv.id),
                mapOf("inviteCode" to code, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "groupInvites")
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInvite(rawCode: String, me: UserProfile): Result<String> {
        val code = rawCode.trim().uppercase()
        return try {
            val uid = core.requireUserId()
            require(code.matches(Regex("^LNK-GRP-[A-Z0-9]{4,8}$"))) {
                "Enter a valid invite code (e.g. LNK-GRP-ABC123)."
            }
            val inviteSnap = db.collection("groupInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No group found for code $code."))
            }
            val convId = inviteSnap.getString("conversationId").orEmpty()
            if (convId.isBlank()) return Result.failure(IllegalStateException("Invalid invite link."))
            val convRef = db.collection("conversations").document(convId)
            convRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "memberNames.$uid" to me.displayName,
                    "memberHandles.$uid" to me.handle,
                    "memberColors.$uid" to safeHexColor(me.avatarColor),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groupInvites/$code")
            Result.failure(e)
        }
    }

    suspend fun fetchStarredMessagesForConv(
        conv: Conversation,
        uid: String
    ): List<StarredMessageItem> {
        return try {
            val snap = db.collection("conversations").document(conv.id).collection("messages")
                .whereArrayContains("memberUids", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .get()
                .await()
            val msgs = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.starredByUids.contains(uid) && !it.deleted && !it.isExpired() }
            if (msgs.isEmpty()) return emptyList()
            val peerKey = if (conv.type == "direct") core.getSharedAesKey(conv.peerUid(uid)) else null
            msgs.map { msg ->
                val text = if (msg.encrypted && LinkoCrypto.isEncryptedEnvelope(msg.ciphertext)) {
                    (if (peerKey != null) LinkoCrypto.decryptMessage(msg.ciphertext, peerKey) else null)
                        ?: "🔒 Encrypted message"
                } else msg.ciphertext
                StarredMessageItem(
                    conversationId = conv.id,
                    conversationTitle = conv.displayTitle(uid),
                    message = msg,
                    decryptedText = text
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun markRecentMessagesDelivered(convId: String, uid: String): Int {
        return try {
            val snap = db.collection("conversations").document(convId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .await()
            val msgs = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            markMessagesDelivered(convId, msgs, uid)
            msgs.count { it.senderUid != uid && !it.readByUids.contains(uid) && !it.deleted && !it.isExpired() }
        } catch (_: Exception) {
            0
        }
    }

    suspend fun fetchLatestIncomingPreview(conv: Conversation, uid: String): String? {
        return try {
            val snap = db.collection("conversations").document(conv.id).collection("messages")
                .whereArrayContains("memberUids", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .get()
                .await()
            val latest = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull { it.senderUid != uid && !it.deleted && !it.isExpired() && it.messageType != "system" }
                ?: return null
            val peerKey = if (conv.type == "direct") core.getSharedAesKey(conv.peerUid(uid)) else null
            fun decryptMaybe(raw: String?): String? {
                if (raw.isNullOrBlank()) return null
                return if (latest.encrypted && LinkoCrypto.isEncryptedEnvelope(raw)) {
                    peerKey?.let { LinkoCrypto.decryptMessage(raw, it) }
                } else raw
            }
            val bodyText = when (latest.messageType) {
                "image" -> decryptMaybe(latest.caption)?.let { "Photo: $it" } ?: "Sent a photo"
                "video" -> decryptMaybe(latest.caption)?.let { "Video: $it" } ?: "Sent a video"
                "voice" -> "Sent a voice message"
                "file" -> latest.mediaName?.takeIf { it.isNotBlank() }?.let { "File: $it" } ?: "Sent a file"
                "poll" -> latest.pollQuestion?.takeIf { it.isNotBlank() }?.let { "Poll: $it" } ?: "New poll"
                "missed_voice" -> "Missed voice call"
                "missed_video" -> "Missed video call"
                else -> decryptMaybe(latest.ciphertext) ?: "New message"
            }
            val clean = bodyText.trim().take(160)
            if (clean.isBlank()) null
            else if (conv.type == "group" && latest.senderName.isNotBlank()) "${latest.senderName}: $clean"
            else clean
        } catch (_: Exception) {
            null
        }
    }

    suspend fun markMessagesRead(convId: String, messages: List<ChatMessage>, uid: String) {
        val unread = messages.filter {
            it.senderUid != uid && (!it.readByUids.contains(uid) || !it.deliveredByUids.contains(uid))
        }.takeLast(25)
        if (unread.isEmpty()) return
        try {
            val batch = db.batch()
            unread.forEach { m ->
                batch.update(
                    db.collection("conversations").document(convId).collection("messages").document(m.id),
                    mapOf(
                        "deliveredByUids" to (m.deliveredByUids + uid).distinct().take(50),
                        "readByUids" to (m.readByUids + uid).distinct().take(50)
                    )
                )
            }
            batch.commit().await()
        } catch (_: Exception) {
        }
    }

    suspend fun setTyping(conv: Conversation, isTyping: Boolean, enabled: Boolean) {
        if (!enabled) return
        try {
            val uid = core.requireUserId()
            val next = if (isTyping) (conv.typingUids + uid).distinct().take(20)
            else conv.typingUids.filter { it != uid }
            if (next == conv.typingUids) return
            db.collection("conversations").document(conv.id).update(
                mapOf("typingUids" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun deleteMessage(convId: String, messageId: String): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val msgRef = db.collection("conversations").document(convId)
                .collection("messages").document(messageId)
            try {
                val chunks = msgRef.collection("chunks")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                if (!chunks.isEmpty) {
                    val b = db.batch()
                    chunks.documents.forEach { b.delete(it.reference) }
                    b.commit().await()
                }
            } catch (_: Exception) {
            }
            msgRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$convId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun sendChunkedMediaMessage(
        context: Context,
        conv: Conversation,
        me: UserProfile,
        messageType: String,
        meta: UriMediaMeta,
        caption: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val convRef = db.collection("conversations").document(conv.id)
        val msgRef = convRef.collection("messages").document()
        val uploadedRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        return try {
            val uid = core.requireUserId()
            if (meta.sizeBytes > MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                return Result.failure(
                    IllegalArgumentException(
                        "File is ${MediaUtils.formatBytes(meta.sizeBytes)} — max upload size is ${MediaUtils.formatBytes(MediaUtils.MAX_CHUNKED_MEDIA_BYTES)}."
                    )
                )
            }

            val totalEstimate = meta.sizeBytes.coerceAtLeast(1L)
            val isDirect = conv.type == "direct"
            val sharedKey = if (isDirect) core.getSharedAesKey(conv.peerUid(uid)) else null
            val shouldEncrypt = isDirect && sharedKey != null

            val chunksBase64 = withContext(Dispatchers.IO) {
                val out = mutableListOf<Pair<Int, String>>()
                var totalRead = 0L
                val stream = context.contentResolver.openInputStream(meta.uri)
                    ?: throw IllegalStateException("Could not open selected $messageType.")
                stream.use { input ->
                    val buffer = ByteArray(MediaUtils.CHUNK_RAW_BYTES)
                    var index = 0
                    while (true) {
                        var filled = 0
                        while (filled < buffer.size) {
                            val r = input.read(buffer, filled, buffer.size - filled)
                            if (r == -1) break
                            filled += r
                        }
                        if (filled <= 0) break
                        totalRead += filled
                        if (totalRead > MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                            throw IllegalArgumentException(
                                "File exceeds maximum ${MediaUtils.formatBytes(MediaUtils.MAX_CHUNKED_MEDIA_BYTES)} limit."
                            )
                        }
                        out.add(index to Base64.encodeToString(buffer, 0, filled, Base64.NO_WRAP))
                        index++
                    }
                }
                Triple(out, totalRead, if (out.size == 1 && totalRead <= MediaUtils.INLINE_MAX_BYTES) out[0].second else null)
            }

            val (chunkList, totalBytes, inlineData) = chunksBase64
            if (chunkList.isEmpty()) {
                return Result.failure(IllegalArgumentException("Selected $messageType is empty."))
            }

            if (inlineData == null) {
                val totalChunks = chunkList.size.coerceAtLeast(1)
                for ((idx, b64) in chunkList) {
                    val cRef = msgRef.collection("chunks").document("c_$idx")
                    cRef.set(
                        mapOf(
                            "senderUid" to uid,
                            "memberUids" to conv.memberUids,
                            "index" to idx,
                            "data" to b64,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    uploadedRefs.add(cRef)
                    onProgress(((idx + 1).toFloat() / totalChunks.toFloat()).coerceIn(0f, 0.96f))
                }
            } else {
                onProgress(0.85f)
            }

            val storedCiphertext = if (shouldEncrypt && sharedKey != null) {
                LinkoCrypto.encryptMessage(meta.fileName, sharedKey)
            } else {
                meta.fileName.take(120)
            }
            val storedCaption = if (!caption.isNullOrBlank()) {
                if (shouldEncrypt && sharedKey != null) LinkoCrypto.encryptMessage(caption, sharedKey)
                else caption.take(4000)
            } else null

            val genericPreview = if (isDirect) {
                if (messageType == "video") "🔒 Encrypted Video" else "🔒 Encrypted File"
            } else {
                if (messageType == "video") "Video" else meta.fileName.take(100)
            }

            val computedExpiresAt = if (conv.disappearingHours > 0) {
                Timestamp(Date(System.currentTimeMillis() + conv.disappearingHours * 3_600_000L))
            } else null

            val payload = mutableMapOf<String, Any?>(
                "senderUid" to uid,
                "senderName" to me.displayName,
                "memberUids" to conv.memberUids,
                "messageType" to messageType,
                "encrypted" to shouldEncrypt,
                "ciphertext" to storedCiphertext,
                "mediaBase64" to inlineData,
                "mediaChunkCount" to if (inlineData == null) chunkList.size else null,
                "mediaMime" to meta.mimeType.take(80),
                "mediaName" to meta.fileName.take(120),
                "mediaSizeBytes" to totalBytes.toInt().coerceAtLeast(0),
                "caption" to storedCaption,
                "ttl" to me.defaultTtl.let { if (it in listOf(3, 5, 8)) it else 5 },
                "hopCount" to 0,
                "transport" to "cloud",
                "forwarded" to false,
                "reactions" to emptyMap<String, List<String>>(),
                "deliveredByUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "expiresAt" to computedExpiresAt,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                convRef,
                mapOf(
                    "lastPreview" to genericPreview,
                    "lastSenderUid" to uid,
                    "lastMessageType" to messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to conv.typingUids.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            uploadedRefs.forEach { runCatching { it.delete() } }
            throw e
        } catch (e: Exception) {
            uploadedRefs.forEach { runCatching { it.delete() } }
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchMessageMediaFile(
        context: Context,
        convId: String,
        msg: ChatMessage,
        uid: String,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        return try {
            val safeName = (msg.mediaName ?: "attachment").replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(context.cacheDir, "media_msg_${msg.id}_$safeName")
            if (target.exists() && target.length() > 0L) return Result.success(target)

            val inline = msg.mediaBase64
            if (!inline.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    val bytes = Base64.decode(inline, Base64.DEFAULT)
                    target.writeBytes(bytes)
                }
                return Result.success(target)
            }

            val expected = (msg.mediaChunkCount ?: 0).coerceAtLeast(1)
            val snap = db.collection("conversations").document(convId)
                .collection("messages").document(msg.id)
                .collection("chunks")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val sorted = snap.documents.sortedBy { it.getLong("index") ?: 0L }
            if (sorted.isEmpty()) return Result.failure(IllegalStateException("Media chunks not found."))

            withContext(Dispatchers.IO) {
                FileOutputStream(target).use { fos ->
                    sorted.forEachIndexed { i, doc ->
                        val b64 = doc.getString("data").orEmpty()
                        if (b64.isNotEmpty()) {
                            fos.write(Base64.decode(b64, Base64.DEFAULT))
                        }
                        onProgress(((i + 1).toFloat() / expected.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            Result.success(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "conversations/$convId/messages/${msg.id}/chunks")
            Result.failure(e)
        }
    }

    // --- 24-Hour Statuses ---
    suspend fun postStatus(
        me: UserProfile,
        statusType: String,
        text: String,
        bgColor: String,
        media: CompressedMedia? = null,
        customViewerIds: List<String>? = null,
        musicTitle: String = "",
        musicBase64: String? = null,
        musicMimeType: String = "audio/mp4",
        musicDurationMs: Int = 0
    ): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("statuses").document()
            val baseViewers = customViewerIds ?: me.contactUids
            val viewers = (listOf(uid) + baseViewers).distinct().take(200)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            val hasMusic = !musicBase64.isNullOrBlank() && musicBase64.length in 100..700_000
            val cleanMusicTitle = musicTitle.trim().take(80)
            val safeDuration = musicDurationMs.coerceIn(1000, 35_000)

            val payload = mutableMapOf<String, Any?>(
                "authorUid" to uid,
                "authorName" to me.displayName,
                "authorHandle" to me.handle,
                "authorColor" to me.avatarColor,
                "viewerIds" to viewers,
                "statusType" to statusType,
                "text" to text.trim().take(400),
                "bgColor" to bgColor,
                "mediaBase64" to media?.base64,
                "mediaMime" to media?.mimeType,
                "mediaName" to media?.fileName?.take(120),
                "mediaSizeBytes" to media?.sizeBytes,
                "hasMusic" to if (hasMusic) true else null,
                "musicTitle" to if (hasMusic) cleanMusicTitle else null,
                "musicDurationMs" to if (hasMusic) safeDuration else null,
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt
            ).filterValues { it != null }
            ref.set(payload).await()

            if (hasMusic) {
                ref.collection("audio").document("clip").set(
                    mapOf(
                        "authorUid" to uid,
                        "viewerIds" to viewers,
                        "title" to cleanMusicTitle,
                        "audioBase64" to musicBase64!!,
                        "mimeType" to musicMimeType.take(40),
                        "durationMs" to safeDuration,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun postChunkedStatusVideo(
        context: Context,
        me: UserProfile,
        text: String,
        bgColor: String,
        meta: UriMediaMeta,
        customViewerIds: List<String>? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val ref = db.collection("statuses").document()
        val uploadedRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        return try {
            val uid = core.requireUserId()
            if (meta.sizeBytes > MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                return Result.failure(
                    IllegalArgumentException(
                        "Video is ${MediaUtils.formatBytes(meta.sizeBytes)} — max upload size is ${MediaUtils.formatBytes(MediaUtils.MAX_CHUNKED_MEDIA_BYTES)}."
                    )
                )
            }

            val viewers = (listOf(uid) + (customViewerIds ?: me.contactUids)).distinct().take(200)
            val (chunkList, totalBytes, inlineData) = withContext(Dispatchers.IO) {
                val out = mutableListOf<Pair<Int, String>>()
                var totalRead = 0L
                val stream = context.contentResolver.openInputStream(meta.uri)
                    ?: throw IllegalStateException("Could not open selected video.")
                stream.use { input ->
                    val buffer = ByteArray(MediaUtils.CHUNK_RAW_BYTES)
                    var index = 0
                    while (true) {
                        var filled = 0
                        while (filled < buffer.size) {
                            val r = input.read(buffer, filled, buffer.size - filled)
                            if (r == -1) break
                            filled += r
                        }
                        if (filled <= 0) break
                        totalRead += filled
                        if (totalRead > MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                            throw IllegalArgumentException(
                                "Video exceeds maximum ${MediaUtils.formatBytes(MediaUtils.MAX_CHUNKED_MEDIA_BYTES)} limit."
                            )
                        }
                        out.add(index to Base64.encodeToString(buffer, 0, filled, Base64.NO_WRAP))
                        index++
                    }
                }
                Triple(out, totalRead, if (out.size == 1 && totalRead <= MediaUtils.INLINE_MAX_BYTES) out[0].second else null)
            }

            if (chunkList.isEmpty()) {
                return Result.failure(IllegalArgumentException("Selected video is empty."))
            }

            if (inlineData == null) {
                val totalChunks = chunkList.size.coerceAtLeast(1)
                for ((idx, b64) in chunkList) {
                    val cRef = ref.collection("chunks").document("c_$idx")
                    cRef.set(
                        mapOf(
                            "authorUid" to uid,
                            "viewerIds" to viewers,
                            "index" to idx,
                            "data" to b64,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    uploadedRefs.add(cRef)
                    onProgress(((idx + 1).toFloat() / totalChunks.toFloat()).coerceIn(0f, 0.96f))
                }
            } else {
                onProgress(0.85f)
            }

            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            val payload = mutableMapOf<String, Any?>(
                "authorUid" to uid,
                "authorName" to me.displayName,
                "authorHandle" to me.handle,
                "authorColor" to me.avatarColor,
                "viewerIds" to viewers,
                "statusType" to "video",
                "text" to text.trim().take(400),
                "bgColor" to bgColor,
                "mediaBase64" to inlineData,
                "mediaChunkCount" to if (inlineData == null) chunkList.size else null,
                "mediaMime" to meta.mimeType.take(80),
                "mediaName" to meta.fileName.take(120),
                "mediaSizeBytes" to totalBytes.toInt().coerceAtLeast(0),
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt
            ).filterValues { it != null }
            ref.set(payload).await()
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            uploadedRefs.forEach { runCatching { it.delete() } }
            throw e
        } catch (e: Exception) {
            uploadedRefs.forEach { runCatching { it.delete() } }
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun fetchStatusVideoFile(
        context: Context,
        status: StatusUpdate,
        uid: String
    ): Result<File> {
        return try {
            val safeName = (status.mediaName ?: "status.mp4").replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(context.cacheDir, "media_status_${status.id}_$safeName")
            if (target.exists() && target.length() > 0L) return Result.success(target)

            val inline = status.mediaBase64
            if (!inline.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    target.writeBytes(Base64.decode(inline, Base64.DEFAULT))
                }
                return Result.success(target)
            }

            val snap = db.collection("statuses").document(status.id)
                .collection("chunks")
                .whereArrayContains("viewerIds", uid)
                .get()
                .await()
            val sorted = snap.documents.sortedBy { it.getLong("index") ?: 0L }
            if (sorted.isEmpty()) return Result.failure(IllegalStateException("Status video chunks not found."))

            withContext(Dispatchers.IO) {
                FileOutputStream(target).use { fos ->
                    sorted.forEach { doc ->
                        val b64 = doc.getString("data").orEmpty()
                        if (b64.isNotEmpty()) fos.write(Base64.decode(b64, Base64.DEFAULT))
                    }
                }
            }
            Result.success(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "statuses/${status.id}/chunks")
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("statuses").document(statusId)
            try {
                val chunks = ref.collection("chunks")
                    .whereArrayContains("viewerIds", uid)
                    .get()
                    .await()
                if (!chunks.isEmpty) {
                    val b = db.batch()
                    chunks.documents.forEach { b.delete(it.reference) }
                    b.commit().await()
                }
            } catch (_: Exception) {
            }
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun fetchStatusAudioFile(context: Context, status: StatusUpdate): File? {
        if (!status.hasMusic) return null
        return try {
            core.requireUserId()
            val target = File(context.cacheDir, "status_audio_${status.id}.m4a")
            if (target.exists() && target.length() > 256L) return target
            val snap = db.collection("statuses").document(status.id)
                .collection("audio").document("clip")
                .get()
                .await()
            val b64 = snap.getString("audioBase64").orEmpty()
            if (b64.length < 100) return null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            withContext(Dispatchers.IO) { target.writeBytes(bytes) }
            target
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun recordStatusView(status: StatusUpdate, viewer: UserProfile, reactionEmoji: String? = null) {
        if (status.authorUid == viewer.uid) return
        try {
            val payload = mutableMapOf<String, Any>(
                "authorUid" to status.authorUid,
                "viewerUid" to viewer.uid,
                "viewerName" to viewer.displayName.take(50),
                "viewerHandle" to viewer.handle.take(30),
                "viewerColor" to safeHexColor(viewer.avatarColor),
                "viewedAt" to FieldValue.serverTimestamp()
            )
            if (!reactionEmoji.isNullOrBlank()) {
                payload["reactionEmoji"] = reactionEmoji.take(16)
            }
            db.collection("statuses").document(status.id)
                .collection("views").document(viewer.uid)
                .set(payload, com.google.firebase.firestore.SetOptions.merge())
                .await()
        } catch (_: Exception) {
        }
    }

    fun observeStatusViews(statusId: String, authorUid: String): Flow<List<StatusViewDoc>> = flow {
        emitAll(
            db.collection("statuses").document(statusId)
                .collection("views")
                .whereEqualTo("authorUid", authorUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StatusViewDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.viewedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    // --- Call Signaling ---
    suspend fun createCall(
        me: UserProfile,
        peerUid: String,
        peerName: String,
        peerHandle: String,
        peerColor: String,
        conversationId: String,
        callType: String,
        offerSdp: String? = null
    ): Result<IncomingCall> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("incomingCalls").document()
            val payload = mutableMapOf<String, Any?>(
                "callerUid" to uid,
                "callerName" to me.displayName,
                "callerHandle" to me.handle,
                "callerColor" to me.avatarColor,
                "calleeUid" to peerUid,
                "calleeName" to peerName,
                "calleeHandle" to peerHandle,
                "calleeColor" to peerColor,
                "memberUids" to listOf(uid, peerUid).distinct(),
                "callType" to callType,
                "status" to "ringing",
                "conversationId" to conversationId,
                "offerSdp" to offerSdp,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(
                IncomingCall(
                    id = ref.id,
                    callerUid = uid,
                    callerName = me.displayName,
                    callerHandle = me.handle,
                    callerColor = me.avatarColor,
                    calleeUid = peerUid,
                    calleeName = peerName,
                    calleeHandle = peerHandle,
                    calleeColor = peerColor,
                    memberUids = listOf(uid, peerUid).distinct(),
                    callType = callType,
                    status = "ringing",
                    conversationId = conversationId,
                    offerSdp = offerSdp
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "incomingCalls")
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String, offerSdp: String? = null, answerSdp: String? = null): Result<Unit> {
        return try {
            core.requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (offerSdp != null) updates["offerSdp"] = offerSdp
            if (answerSdp != null) updates["answerSdp"] = answerSdp
            db.collection("incomingCalls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "incomingCalls/$callId")
            Result.failure(e)
        }
    }

    suspend fun sendIceCandidate(callId: String, memberUids: List<String>, sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        try {
            val uid = core.requireUserId()
            db.collection("incomingCalls").document(callId).collection("candidates").document().set(
                mapOf(
                    "senderUid" to uid,
                    "memberUids" to memberUids.take(2),
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 10),
                    "candidate" to candidate.take(2048),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateDoc>> = flow {
        emitAll(
            db.collection("incomingCalls").document(callId).collection("candidates")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(IceCandidateDoc::class.java) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    suspend fun sendCallReaction(callId: String, emoji: String) {
        try {
            val uid = core.requireUserId()
            db.collection("incomingCalls").document(callId).update(
                mapOf(
                    "lastReactionEmoji" to emoji.take(16),
                    "lastReactionBy" to uid,
                    "lastReactionAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun updateVideoUpgradeState(callId: String, state: String, newCallType: String? = null) {
        try {
            core.requireUserId()
            val updates = mutableMapOf<String, Any>(
                "videoUpgradeState" to state,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newCallType != null) updates["callType"] = newCallType
            db.collection("incomingCalls").document(callId).update(updates).await()
        } catch (_: Exception) {
        }
    }

    // --- Group Audio & Video Calling Rooms (/groupCalls/{roomId}) ---
    fun observeGroupCallRoom(roomId: String): Flow<GroupCallRoom?> = flow {
        emitAll(
            db.collection("groupCalls").document(roomId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(GroupCallRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    suspend fun startOrJoinGroupCall(
        conversation: Conversation,
        me: UserProfile,
        callType: String
    ): Result<GroupCallRoom> {
        return try {
            val uid = core.requireUserId()
            val roomId = "grp_${conversation.id}"
            val ref = db.collection("groupCalls").document(roomId)
            val snap = ref.get().await()
            val myMeta = mapOf(
                "name" to me.displayName.take(40),
                "color" to safeHexColor(me.avatarColor),
                "muted" to false,
                "camOn" to (callType == "video")
            )
            val members = (conversation.memberUids + uid).distinct().take(50)
            if (!snap.exists() || snap.getString("status") == "ended") {
                val payload = mapOf(
                    "conversationId" to conversation.id,
                    "memberUids" to members,
                    "participantUids" to listOf(uid),
                    "participantMeta" to mapOf(uid to myMeta),
                    "callType" to callType,
                    "status" to "active",
                    "hostUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(
                    GroupCallRoom(
                        id = roomId,
                        conversationId = conversation.id,
                        memberUids = members,
                        participantUids = listOf(uid),
                        participantMeta = mapOf(uid to myMeta),
                        callType = callType,
                        status = "active",
                        hostUid = uid
                    )
                )
            } else {
                val current = snap.toObject(GroupCallRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.failure(IllegalStateException("Could not read room."))
                val participants = (current.participantUids + uid).distinct()
                if (participants.size > 6) {
                    return Result.failure(IllegalStateException("Room is full (6/6 participants)."))
                }
                val newMeta = current.participantMeta.toMutableMap().apply { put(uid, myMeta) }
                val effectiveType = if (callType == "video") "video" else current.callType
                ref.update(
                    mapOf(
                        "memberUids" to members,
                        "participantUids" to participants,
                        "participantMeta" to newMeta,
                        "callType" to effectiveType,
                        "status" to "active",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(current.copy(memberUids = members, participantUids = participants, participantMeta = newMeta, callType = effectiveType))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "groupCalls/${conversation.id}")
            Result.failure(e)
        }
    }

    suspend fun leaveGroupCall(roomId: String, myUid: String) {
        try {
            val ref = db.collection("groupCalls").document(roomId)
            val snap = ref.get().await()
            if (!snap.exists()) return
            val current = snap.toObject(GroupCallRoom::class.java) ?: return
            val remaining = current.participantUids.filter { it != myUid }
            val meta = current.participantMeta.toMutableMap().apply { remove(myUid) }
            val updates = mutableMapOf<String, Any>(
                "participantUids" to remaining,
                "participantMeta" to meta,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (remaining.isEmpty()) {
                updates["status"] = "ended"
            } else if (current.hostUid == myUid) {
                updates["hostUid"] = remaining.first()
            }
            ref.update(updates).await()
        } catch (_: Exception) {
        }
    }

    suspend fun updateGroupParticipantMeta(roomId: String, myUid: String, name: String, color: String, muted: Boolean, camOn: Boolean) {
        try {
            val ref = db.collection("groupCalls").document(roomId)
            ref.update(
                mapOf(
                    "participantMeta.$myUid" to mapOf(
                        "name" to name.take(40),
                        "color" to safeHexColor(color),
                        "muted" to muted,
                        "camOn" to camOn
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun sendGroupCallReaction(roomId: String, emoji: String) {
        try {
            val uid = core.requireUserId()
            db.collection("groupCalls").document(roomId).update(
                mapOf(
                    "lastReactionEmoji" to emoji.take(16),
                    "lastReactionBy" to uid,
                    "lastReactionAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun sendGroupSignal(roomId: String, toUid: String, memberUids: List<String>, signalType: String, payload: String) {
        try {
            val uid = core.requireUserId()
            db.collection("groupCalls").document(roomId).collection("signals").document().set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to toUid,
                    "memberUids" to memberUids.distinct().take(50),
                    "signalType" to signalType,
                    "payload" to payload.take(24_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    fun observeGroupSignals(roomId: String, myUid: String): Flow<List<GroupCallSignal>> = flow {
        emitAll(
            db.collection("groupCalls").document(roomId).collection("signals")
                .whereArrayContains("memberUids", myUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GroupCallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.toUid == myUid }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        )
    }

    suspend fun deleteGroupSignal(roomId: String, signalId: String) {
        try {
            db.collection("groupCalls").document(roomId).collection("signals").document(signalId).delete().await()
        } catch (_: Exception) {
        }
    }
}
