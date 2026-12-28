package com.example.data

import com.example.crypto.LinkoCrypto
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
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

    suspend fun openOrCreateDirectChat(me: UserProfile, peer: LookupResult): Result<Conversation> {
        val convId = directConversationId(me.uid, peer.uid)
        val path = "conversations/$convId"
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("conversations").document(convId)
            val snap = ref.get().await()
            if (snap.exists()) {
                core.addContactUid(me, peer.uid)
                val existing = snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }

            val payload = mapOf(
                "type" to "direct",
                "memberUids" to listOf(uid, peer.uid).distinct().sorted(),
                "adminUids" to emptyList<String>(),
                "title" to "",
                "description" to "",
                "accentColor" to peer.avatarColor,
                "lastPreview" to "🔒 End-to-end encrypted",
                "lastSenderUid" to uid,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUids" to emptyList<String>(),
                "memberNames" to mapOf(uid to me.displayName, peer.uid to peer.displayName),
                "memberHandles" to mapOf(uid to me.handle, peer.uid to peer.handle),
                "memberColors" to mapOf(uid to me.avatarColor, peer.uid to peer.avatarColor),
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
                    memberUids = listOf(uid, peer.uid).distinct().sorted(),
                    accentColor = peer.avatarColor,
                    lastPreview = "🔒 End-to-end encrypted",
                    lastSenderUid = uid,
                    lastMessageType = "system",
                    memberNames = mapOf(uid to me.displayName, peer.uid to peer.displayName),
                    memberHandles = mapOf(uid to me.handle, peer.uid to peer.handle),
                    memberColors = mapOf(uid to me.avatarColor, peer.uid to peer.avatarColor),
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
        extraMembers: List<LookupResult>
    ): Result<Conversation> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("conversations").document()
            val memberUids = (listOf(uid) + extraMembers.map { it.uid }).distinct().take(50)
            val names = mutableMapOf(uid to me.displayName)
            val handles = mutableMapOf(uid to me.handle)
            val colors = mutableMapOf(uid to me.avatarColor)
            extraMembers.forEach { m ->
                names[m.uid] = m.displayName
                handles[m.uid] = m.handle
                colors[m.uid] = m.avatarColor
            }

            val cleanName = name.trim().take(60)
            val cleanDesc = description.trim().take(200)
            val payload = mapOf(
                "type" to "group",
                "memberUids" to memberUids,
                "adminUids" to listOf(uid),
                "title" to cleanName,
                "description" to cleanDesc,
                "accentColor" to accentColor,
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
            )
            ref.set(payload).await()
            Result.success(
                Conversation(
                    id = ref.id,
                    type = "group",
                    memberUids = memberUids,
                    adminUids = listOf(uid),
                    title = cleanName,
                    description = cleanDesc,
                    accentColor = accentColor,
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
        accentColor: String
    ): Result<Unit> {
        return try {
            core.requireUserId()
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "title" to name.trim().take(60),
                    "description" to description.trim().take(200),
                    "accentColor" to accentColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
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
        replyToStatusId: String? = null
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
                "reactions" to emptyMap<String, List<String>>(),
                "readByUids" to listOf(uid),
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

    suspend fun markMessagesRead(convId: String, messages: List<ChatMessage>, uid: String) {
        val unread = messages.filter { it.senderUid != uid && !it.readByUids.contains(uid) }.takeLast(20)
        if (unread.isEmpty()) return
        try {
            val batch = db.batch()
            unread.forEach { m ->
                batch.update(
                    db.collection("conversations").document(convId).collection("messages").document(m.id),
                    "readByUids",
                    (m.readByUids + uid).distinct().take(50)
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
            core.requireUserId()
            db.collection("conversations").document(convId)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "conversations/$convId/messages/$messageId")
            Result.failure(e)
        }
    }

    // --- 24-Hour Statuses ---
    suspend fun postStatus(
        me: UserProfile,
        statusType: String,
        text: String,
        bgColor: String,
        media: CompressedMedia? = null
    ): Result<Unit> {
        return try {
            val uid = core.requireUserId()
            val ref = db.collection("statuses").document()
            val viewers = (listOf(uid) + me.contactUids).distinct().take(200)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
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
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            core.requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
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
}
