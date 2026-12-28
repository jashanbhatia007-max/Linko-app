package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calls.LinkoCallService
import com.example.crypto.LinkoCrypto
import com.example.data.ChatMessage
import com.example.data.CompressedMedia
import com.example.data.Conversation
import com.example.data.IncomingCall
import com.example.data.LinkoChatRepository
import com.example.data.LinkoPreferences
import com.example.data.LinkoRepository
import com.example.data.LookupResult
import com.example.data.RecoveryKeyDoc
import com.example.data.StatusUpdate
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LinkoViewModel(
    val uid: String,
    val coreRepo: LinkoRepository,
    val chatRepo: LinkoChatRepository,
    val prefs: LinkoPreferences,
    private val appContext: Context
) : ViewModel() {

    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private val _profileLoaded = MutableStateFlow(false)
    val profileLoaded: StateFlow<Boolean> = _profileLoaded.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _statuses = MutableStateFlow<List<StatusUpdate>>(emptyList())
    val statuses: StateFlow<List<StatusUpdate>> = _statuses.asStateFlow()

    private val _calls = MutableStateFlow<List<IncomingCall>>(emptyList())
    val calls: StateFlow<List<IncomingCall>> = _calls.asStateFlow()

    private val _activeMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val activeMessages: StateFlow<List<ChatMessage>> = _activeMessages.asStateFlow()

    private val _decryptedMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val decryptedMap: StateFlow<Map<String, String>> = _decryptedMap.asStateFlow()

    private val _decryptedCaptions = MutableStateFlow<Map<String, String>>(emptyMap())
    val decryptedCaptions: StateFlow<Map<String, String>> = _decryptedCaptions.asStateFlow()

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _activeCall = MutableStateFlow<IncomingCall?>(null)
    val activeCall: StateFlow<IncomingCall?> = _activeCall.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _errorState = MutableStateFlow<String?>(null)
    val errorState: StateFlow<String?> = _errorState.asStateFlow()

    private val _lookupResult = MutableStateFlow<LookupResult?>(null)
    val lookupResult: StateFlow<LookupResult?> = _lookupResult.asStateFlow()

    private val _lookupBusy = MutableStateFlow(false)
    val lookupBusy: StateFlow<Boolean> = _lookupBusy.asStateFlow()

    private val _lookupError = MutableStateFlow<String?>(null)
    val lookupError: StateFlow<String?> = _lookupError.asStateFlow()

    val hasBackupKey: StateFlow<Boolean> = prefs.hasBackupKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val backupKeyHint: StateFlow<String> = prefs.backupKeyHint
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val dismissedMissedCallId: StateFlow<String> = prefs.dismissedMissedCallId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private var messageJob: Job? = null
    private var timeoutJob: Job? = null
    private var lastRingingCallId: String? = null

    init {
        startObservers()
    }

    private fun startObservers() {
        viewModelScope.launch {
            coreRepo.observeMyProfile(uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                    _profileLoaded.value = true
                    _errorState.value = fsErr?.message ?: "Failed to load profile."
                }
                .collect { p ->
                    _profile.value = p
                    _profileLoaded.value = true
                    if (p != null) {
                        viewModelScope.launch { coreRepo.publishCurrentPublicKey() }
                    }
                }
        }

        viewModelScope.launch {
            chatRepo.observeConversations(uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                    _errorState.value = fsErr?.message ?: "Failed to load chats."
                }
                .collect { list -> _conversations.value = list }
        }

        viewModelScope.launch {
            chatRepo.observeStatuses(uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                }
                .collect { list -> _statuses.value = list }
        }

        viewModelScope.launch {
            chatRepo.observeCalls(uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                }
                .collect { list ->
                    _calls.value = list
                    handleIncomingCallsUpdate(list)
                }
        }
    }

    private fun handleIncomingCallsUpdate(list: List<IncomingCall>) {
        val current = _activeCall.value
        if (current != null) {
            val updated = list.firstOrNull { it.id == current.id }
            if (updated != null) {
                _activeCall.value = updated
                if (updated.status in listOf("declined", "missed", "ended")) {
                    LinkoCallService.stop(appContext)
                    timeoutJob?.cancel()
                }
            }
        } else {
            val incoming = list.firstOrNull {
                it.calleeUid == uid && it.status == "ringing" && it.id != lastRingingCallId
            }
            if (incoming != null) {
                lastRingingCallId = incoming.id
                _activeCall.value = incoming
                LinkoCallService.showIncoming(
                    appContext,
                    incoming.id,
                    incoming.callerName,
                    incoming.callType == "video"
                )
            }
        }
    }

    fun showToast(msg: String) {
        _snackbarMessage.value = msg
    }

    fun consumeToast() {
        _snackbarMessage.value = null
    }

    fun openConversation(convId: String?) {
        _selectedConversationId.value = convId
        messageJob?.cancel()
        _activeMessages.value = emptyList()
        _decryptedMap.value = emptyMap()
        _decryptedCaptions.value = emptyMap()
        if (convId == null) return

        messageJob = viewModelScope.launch {
            chatRepo.observeMessages(convId, uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                    _snackbarMessage.value = fsErr?.message ?: "Unable to load messages."
                }
                .collect { list ->
                    _activeMessages.value = list
                    decryptMessages(convId, list)
                    val me = _profile.value
                    if (me != null && me.readReceiptsEnabled) {
                        viewModelScope.launch { chatRepo.markMessagesRead(convId, list, uid) }
                    }
                }
        }
    }

    private suspend fun decryptMessages(convId: String, list: List<ChatMessage>) {
        val conv = _conversations.value.firstOrNull { it.id == convId }
        val peerKey = if (conv != null && conv.type == "direct") {
            coreRepo.getSharedAesKey(conv.peerUid(uid))
        } else null

        val nextBody = mutableMapOf<String, String>()
        val nextCaps = mutableMapOf<String, String>()
        for (msg in list) {
            if (msg.encrypted && LinkoCrypto.isEncryptedEnvelope(msg.ciphertext)) {
                val plain = if (peerKey != null) LinkoCrypto.decryptMessage(msg.ciphertext, peerKey) else null
                nextBody[msg.id] = plain ?: "🔒 Encrypted message (key unavailable)"
            } else {
                nextBody[msg.id] = msg.ciphertext
            }
            val cap = msg.caption
            if (!cap.isNullOrBlank()) {
                if (msg.encrypted && LinkoCrypto.isEncryptedEnvelope(cap)) {
                    nextCaps[msg.id] = (if (peerKey != null) LinkoCrypto.decryptMessage(cap, peerKey) else null)
                        ?: "🔒 Encrypted caption"
                } else {
                    nextCaps[msg.id] = cap
                }
            }
        }
        _decryptedMap.value = nextBody
        _decryptedCaptions.value = nextCaps
    }

    // --- Profile & Onboarding ---
    fun claimProfile(
        handle: String,
        displayName: String,
        bio: String,
        avatarColor: String,
        avatarBase64: String?,
        onDone: (Result<UserProfile>) -> Unit
    ) {
        viewModelScope.launch {
            val res = coreRepo.createOrClaimProfile(handle, displayName, bio, avatarColor, avatarBase64)
            res.onSuccess { _profile.value = it }
            onDone(res)
        }
    }

    fun updateProfile(
        displayName: String? = null,
        bio: String? = null,
        avatarColor: String? = null,
        avatarBase64: String? = _profile.value?.avatarBase64,
        removeAvatar: Boolean = false,
        readReceiptsEnabled: Boolean? = null,
        typingIndicatorsEnabled: Boolean? = null,
        defaultTtl: Int? = null
    ) {
        val current = _profile.value ?: return
        viewModelScope.launch {
            val res = coreRepo.updateProfile(
                current = current,
                displayName = displayName,
                bio = bio,
                avatarColor = avatarColor,
                avatarBase64 = avatarBase64,
                removeAvatar = removeAvatar,
                readReceiptsEnabled = readReceiptsEnabled,
                typingIndicatorsEnabled = typingIndicatorsEnabled,
                defaultTtl = defaultTtl
            )
            res.onSuccess { _snackbarMessage.value = "Saved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save" }
        }
    }

    fun renameHandle(newHandle: String, onDone: (Result<String>) -> Unit) {
        val current = _profile.value ?: return
        viewModelScope.launch {
            val res = coreRepo.renameHandle(current, newHandle)
            res.onSuccess { _snackbarMessage.value = "Handle updated to @$it" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not rename handle" }
            onDone(res)
        }
    }

    // --- Find & QR ---
    fun lookupUser(query: String) {
        _lookupBusy.value = true
        _lookupError.value = null
        _lookupResult.value = null
        viewModelScope.launch {
            val res = coreRepo.lookupByQuery(query)
            _lookupBusy.value = false
            res.onSuccess { found ->
                if (found == null) _lookupError.value = "No LINKO identity matches \"$query\"."
                else _lookupResult.value = found
            }.onFailure { err ->
                _lookupError.value = err.localizedMessage ?: "Lookup failed."
            }
        }
    }

    fun clearLookup() {
        _lookupResult.value = null
        _lookupError.value = null
        _lookupBusy.value = false
    }

    fun startChatWith(peer: LookupResult, onOpened: (Conversation) -> Unit) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            val res = chatRepo.openOrCreateDirectChat(me, peer)
            res.onSuccess { conv ->
                openConversation(conv.id)
                onOpened(conv)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not open chat."
            }
        }
    }

    // --- Messaging & Groups ---
    fun sendTextMessage(conv: Conversation, text: String, replyToStatusId: String? = null) {
        val me = _profile.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            chatRepo.sendMessage(conv, me, "text", text.trim(), replyToStatusId = replyToStatusId)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to send message." }
        }
    }

    fun sendMediaMessage(conv: Conversation, type: String, media: CompressedMedia, caption: String?) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.sendMessage(conv, me, type, media.fileName, media = media, caption = caption)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to send $type." }
        }
    }

    fun forwardMessage(targetConv: Conversation, messageText: String, originalType: String, media: CompressedMedia?) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.sendMessage(targetConv, me, originalType, messageText, media = media, forwarded = true)
                .onSuccess { _snackbarMessage.value = "Message forwarded" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Forward failed." }
        }
    }

    fun toggleReaction(convId: String, msg: ChatMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleReaction(convId, msg, emoji) }
    }

    fun deleteMessage(convId: String, messageId: String) {
        viewModelScope.launch {
            chatRepo.deleteMessage(convId, messageId)
                .onSuccess { _snackbarMessage.value = "Message deleted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete message." }
        }
    }

    fun deleteConversation(convId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            chatRepo.deleteConversation(convId)
                .onSuccess {
                    if (_selectedConversationId.value == convId) openConversation(null)
                    _snackbarMessage.value = "Conversation deleted"
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete chat." }
        }
    }

    fun setTyping(conv: Conversation, isTyping: Boolean) {
        val enabled = _profile.value?.typingIndicatorsEnabled ?: true
        viewModelScope.launch { chatRepo.setTyping(conv, isTyping, enabled) }
    }

    fun createGroup(name: String, desc: String, color: String, members: List<LookupResult>, onCreated: (Conversation) -> Unit) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.createGroupChat(me, name, desc, color, members)
                .onSuccess { conv ->
                    openConversation(conv.id)
                    onCreated(conv)
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create group." }
        }
    }

    fun updateGroupInfo(convId: String, name: String, desc: String, color: String) {
        viewModelScope.launch {
            chatRepo.updateGroupInfo(convId, name, desc, color)
                .onSuccess { _snackbarMessage.value = "Group updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update group." }
        }
    }

    fun addGroupMember(conv: Conversation, query: String) {
        viewModelScope.launch {
            val lookup = coreRepo.lookupByQuery(query).getOrNull()
            if (lookup == null) {
                _snackbarMessage.value = "User not found."
                return@launch
            }
            chatRepo.addGroupMember(conv, lookup)
                .onSuccess { _snackbarMessage.value = "Added ${lookup.displayName}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to add member." }
        }
    }

    fun removeGroupMember(conv: Conversation, memberUid: String, leave: Boolean = false) {
        viewModelScope.launch {
            chatRepo.removeGroupMember(conv, memberUid)
                .onSuccess {
                    if (leave) openConversation(null)
                    _snackbarMessage.value = if (leave) "Left group" else "Member removed"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    // --- Statuses ---
    fun postStatus(type: String, text: String, bgColor: String, media: CompressedMedia?, onDone: () -> Unit = {}) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.postStatus(me, type, text, bgColor, media)
                .onSuccess {
                    _snackbarMessage.value = "Status published · expires in 24h"
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not post status." }
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            chatRepo.deleteStatus(statusId)
                .onSuccess { _snackbarMessage.value = "Status deleted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun replyToStatus(status: StatusUpdate, messageText: String) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            val peer = LookupResult(
                uid = status.authorUid,
                handle = status.authorHandle,
                linkoId = "",
                displayName = status.authorName,
                avatarColor = status.authorColor
            )
            val convRes = chatRepo.openOrCreateDirectChat(me, peer)
            convRes.onSuccess { conv ->
                chatRepo.sendMessage(conv, me, "text", messageText, replyToStatusId = status.id)
                    .onSuccess { _snackbarMessage.value = "Sent encrypted reply to ${status.authorName}" }
            }
        }
    }

    // --- Voice & Video Calls (with 45s missed call timeout) ---
    fun startCall(conv: Conversation, callType: String) {
        val me = _profile.value ?: return
        if (conv.type != "direct") return
        val peerUid = conv.peerUid(uid)
        val peerName = conv.displayTitle(uid)
        val peerHandle = conv.memberHandles[peerUid].orEmpty()
        val peerColor = conv.displayColor(uid)

        viewModelScope.launch {
            val res = chatRepo.createCall(me, peerUid, peerName, peerHandle, peerColor, conv.id, callType)
            res.onSuccess { call ->
                _activeCall.value = call
                LinkoCallService.showActive(appContext, peerName, callType == "video")
                startMissedCallTimeout(call, conv, me)
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not start call."
            }
        }
    }

    private fun startMissedCallTimeout(call: IncomingCall, conv: Conversation, me: UserProfile) {
        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(45_000L)
            val current = _activeCall.value
            if (current != null && current.id == call.id && current.status == "ringing") {
                chatRepo.updateCallStatus(call.id, "missed")
                val msgType = if (call.callType == "video") "missed_video" else "missed_voice"
                val label = if (call.callType == "video") "Missed video call" else "Missed voice call"
                chatRepo.sendMessage(conv, me, msgType, label)
                LinkoCallService.stop(appContext)
            }
        }
    }

    fun answerCall(call: IncomingCall) {
        viewModelScope.launch {
            chatRepo.updateCallStatus(call.id, "accepted")
            LinkoCallService.showActive(appContext, call.callerName, call.callType == "video")
        }
    }

    fun declineCall(call: IncomingCall) {
        viewModelScope.launch {
            timeoutJob?.cancel()
            chatRepo.updateCallStatus(call.id, "declined")
            LinkoCallService.stop(appContext)
            _activeCall.value = null
        }
    }

    fun endCall(call: IncomingCall) {
        viewModelScope.launch {
            timeoutJob?.cancel()
            chatRepo.updateCallStatus(call.id, "ended")
            LinkoCallService.stop(appContext)
            _activeCall.value = null
        }
    }

    fun dismissActiveCallOverlay() {
        LinkoCallService.stop(appContext)
        _activeCall.value = null
    }

    fun dismissMissedCallBanner(callId: String) {
        viewModelScope.launch { prefs.setDismissedMissedCallId(callId) }
    }

    // --- Backup Key & Recovery ---
    fun generateBackupKey(onReady: (Result<String>) -> Unit) {
        val current = _profile.value ?: return
        viewModelScope.launch {
            val res = coreRepo.registerSecretBackupKey(current)
            res.onSuccess { key ->
                val hint = "${key.take(10)}••••-${key.takeLast(4)}"
                prefs.saveBackupKeyHint(hint)
                _snackbarMessage.value = "Secret backup key generated"
            }
            onReady(res)
        }
    }

    fun lookupRecovery(rawKey: String, onDone: (Result<RecoveryKeyDoc?>) -> Unit) {
        viewModelScope.launch {
            onDone(coreRepo.lookupRecoveryProfile(rawKey))
        }
    }

    fun restoreRecoveryProfile(
        rawKey: String,
        target: RecoveryKeyDoc,
        encryptedBackupContent: String?,
        onDone: (Result<UserProfile>) -> Unit
    ) {
        viewModelScope.launch {
            val res = coreRepo.restoreProfileFromRecoveryKey(rawKey, target, encryptedBackupContent)
            res.onSuccess { restored ->
                _profile.value = restored
                val hint = "${LinkoCrypto.normalizeBackupKey(rawKey).take(10)}••••-${rawKey.takeLast(4)}"
                prefs.saveBackupKeyHint(hint)
            }
            onDone(res)
        }
    }

    fun deleteAccount(onDone: (Result<Unit>) -> Unit) {
        val p = _profile.value ?: return
        viewModelScope.launch {
            val res = coreRepo.deleteAccountCompletely(p)
            res.onSuccess { prefs.clearAll() }
            onDone(res)
        }
    }

    override fun onCleared() {
        messageJob?.cancel()
        timeoutJob?.cancel()
        LinkoCallService.stop(appContext)
        super.onCleared()
    }
}
