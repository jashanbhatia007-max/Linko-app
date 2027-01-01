package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calls.LinkoCallService
import com.example.crypto.LinkoCrypto
import com.example.notifications.LinkoBackgroundSyncService
import com.example.notifications.LinkoMessagingService
import com.example.notifications.LinkoNotificationHelper
import com.example.notifications.LinkoNotificationState
import com.example.data.AppUpdateConfig
import com.example.data.ChatMessage
import com.example.data.CompressedMedia
import com.example.data.Conversation
import com.example.data.GroupCallRoom
import com.example.data.GroupCallSignal
import com.example.data.IncomingCall
import com.example.data.LinkoChatRepository
import com.example.data.LinkoPreferences
import com.example.data.LinkoRepository
import com.example.data.LookupResult
import com.example.data.PeerPresence
import com.example.data.RecoveryKeyDoc
import com.example.data.StarredMessageItem
import com.example.data.StatusUpdate
import com.example.data.StatusViewDoc
import com.example.data.UriMediaMeta
import com.example.data.UserProfile
import com.example.schedule.LinkoEvent
import com.example.schedule.LinkoEventCodec
import com.example.schedule.LinkoScheduleAlarm
import com.example.schedule.LinkoScheduleStore
import com.example.schedule.ScheduleTimeUtils
import com.example.schedule.ScheduledMessage
import com.example.R
import com.example.updates.LinkoUpdateManager
import com.example.updates.UpdateDownloadState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import java.security.MessageDigest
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
import kotlinx.coroutines.tasks.await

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

    private val _activeGroupRoom = MutableStateFlow<GroupCallRoom?>(null)
    val activeGroupRoom: StateFlow<GroupCallRoom?> = _activeGroupRoom.asStateFlow()

    private val _observedGroupRoom = MutableStateFlow<GroupCallRoom?>(null)
    val observedGroupRoom: StateFlow<GroupCallRoom?> = _observedGroupRoom.asStateFlow()

    private val _groupSignals = MutableStateFlow<List<GroupCallSignal>>(emptyList())
    val groupSignals: StateFlow<List<GroupCallSignal>> = _groupSignals.asStateFlow()

    private val _smartReplyState = MutableStateFlow<com.example.ai.SmartReplyUiState>(com.example.ai.SmartReplyUiState.Idle)
    val smartReplyState: StateFlow<com.example.ai.SmartReplyUiState> = _smartReplyState.asStateFlow()

    private val _chatSummaryState = MutableStateFlow<com.example.ai.ChatSummaryUiState>(com.example.ai.ChatSummaryUiState.Idle)
    val chatSummaryState: StateFlow<com.example.ai.ChatSummaryUiState> = _chatSummaryState.asStateFlow()

    private var groupRoomJob: Job? = null
    private var observedGroupRoomJob: Job? = null
    private var groupSignalsJob: Job? = null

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

    private val _startingChat = MutableStateFlow(false)
    val startingChat: StateFlow<Boolean> = _startingChat.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Float?>(null)
    val uploadProgress: StateFlow<Float?> = _uploadProgress.asStateFlow()

    val hasBackupKey: StateFlow<Boolean> = prefs.hasBackupKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val backupKeyHint: StateFlow<String> = prefs.backupKeyHint
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val dismissedMissedCallId: StateFlow<String> = prefs.dismissedMissedCallId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val appLockPinHash: StateFlow<String> = prefs.appLockPinHash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val blockScreenshots: StateFlow<Boolean> = prefs.blockScreenshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val pushNotificationsEnabled: StateFlow<Boolean> = prefs.pushNotificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val hideNotificationPreviews: StateFlow<Boolean> = prefs.hideNotificationPreviews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val fcmToken: StateFlow<String> = prefs.fcmToken
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val chatWallpaper: StateFlow<String> = prefs.chatWallpaper
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "default")

    val openedViewOnceIds: StateFlow<Set<String>> = prefs.openedViewOnceIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val contactNicknames: StateFlow<Map<String, String>> = prefs.contactNicknames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val contactNotes: StateFlow<Map<String, String>> = prefs.contactNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val selectedRingtoneId: StateFlow<String> = prefs.selectedRingtoneId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "device_default")

    val customRingtoneUri: StateFlow<String> = prefs.customRingtoneUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val customRingtoneName: StateFlow<String> = prefs.customRingtoneName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val vibrationPresetId: StateFlow<String> = prefs.vibrationPresetId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "standard")

    val fadeInRingtone: StateFlow<Boolean> = prefs.fadeInRingtone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val selectedCallerTuneId: StateFlow<String> = prefs.selectedCallerTuneId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "classic_ringback")

    val customCallerTunePath: StateFlow<String> = prefs.customCallerTunePath
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val customCallerTuneName: StateFlow<String> = prefs.customCallerTuneName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val contactRingtones: StateFlow<Map<String, String>> = prefs.contactRingtones
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val aiHelpersEnabled: StateFlow<Boolean> = prefs.aiHelpersEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val chatWallpaperOverrides: StateFlow<Map<String, String>> = prefs.chatWallpaperOverrides
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val globalWallpaperPhotoPath: StateFlow<String> = prefs.globalWallpaperPhotoPath
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val globalWallpaperDim: StateFlow<Float> = prefs.globalWallpaperDim
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.58f)

    private val drafts = mutableMapOf<String, String>()

    fun getDraft(convId: String): String = drafts[convId].orEmpty()

    fun setDraft(convId: String, text: String) {
        if (text.isEmpty()) drafts.remove(convId) else drafts[convId] = text
    }

    fun clearDraft(convId: String) {
        drafts.remove(convId)
    }

    fun setChatWallpaper(wallpaperId: String) {
        viewModelScope.launch {
            prefs.setChatWallpaper(wallpaperId)
            _snackbarMessage.value = "Chat wallpaper updated"
        }
    }

    fun setChatWallpaperOverride(conversationId: String, presetId: String, photoPath: String = "", dimAlpha: Float = 0.58f) {
        viewModelScope.launch {
            if (presetId.isBlank() && photoPath.isBlank()) {
                prefs.setChatWallpaperOverride(conversationId, "")
            } else {
                prefs.setChatWallpaperOverride(conversationId, "$presetId|$photoPath|$dimAlpha")
            }
            _snackbarMessage.value = "Chat wallpaper saved for this chat"
        }
    }

    fun setGlobalWallpaperPhoto(photoPath: String, dimAlpha: Float) {
        viewModelScope.launch {
            prefs.setGlobalWallpaperPhoto(photoPath, dimAlpha)
            _snackbarMessage.value = "Custom photo wallpaper applied"
        }
    }

    fun setAiHelpersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAiHelpersEnabled(enabled)
            if (!enabled) {
                _smartReplyState.value = com.example.ai.SmartReplyUiState.Idle
                _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Idle
            }
        }
    }

    // --- Smart AI Replies & Chat Summaries ---
    private fun buildTranscriptLines(conv: Conversation, limit: Int): List<com.example.ai.ChatTranscriptLine> {
        val msgs = _activeMessages.value.filter { !it.deleted && it.messageType == "text" }.takeLast(limit)
        val dec = _decryptedMap.value
        return msgs.mapNotNull { m ->
            val text = dec[m.id]?.trim().orEmpty()
            if (text.isBlank()) null
            else {
                val label = if (m.senderUid == uid) "Me" else m.senderName.ifBlank { conv.displayTitle(uid) }
                com.example.ai.ChatTranscriptLine(label, text)
            }
        }
    }

    fun requestSmartReplies(conv: Conversation) {
        if (!aiHelpersEnabled.value) return
        val lines = buildTranscriptLines(conv, 12)
        if (lines.isEmpty()) {
            _smartReplyState.value = com.example.ai.SmartReplyUiState.Error("Need at least one text message.")
            return
        }
        _smartReplyState.value = com.example.ai.SmartReplyUiState.Loading
        viewModelScope.launch {
            com.example.ai.LinkoAiAssistant.suggestReplies(lines, conv.displayTitle(uid))
                .onSuccess { list ->
                    _smartReplyState.value = com.example.ai.SmartReplyUiState.Ready(list)
                }
                .onFailure { err ->
                    _smartReplyState.value = com.example.ai.SmartReplyUiState.Error(
                        err.localizedMessage ?: "Could not generate suggestions."
                    )
                }
        }
    }

    fun clearSmartReplies() {
        _smartReplyState.value = com.example.ai.SmartReplyUiState.Idle
    }

    fun requestChatSummary(conv: Conversation) {
        if (!aiHelpersEnabled.value) return
        val lines = buildTranscriptLines(conv, 45)
        if (lines.isEmpty()) {
            _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Error("No text messages to summarize yet.")
            return
        }
        _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Loading
        viewModelScope.launch {
            com.example.ai.LinkoAiAssistant.summarizeChat(lines, conv.displayTitle(uid))
                .onSuccess { summary ->
                    _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Ready(summary)
                }
                .onFailure { err ->
                    _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Error(
                        err.localizedMessage ?: "Could not summarize this chat."
                    )
                }
        }
    }

    fun clearChatSummary() {
        _chatSummaryState.value = com.example.ai.ChatSummaryUiState.Idle
    }

    // --- Group Audio & Video Calling Rooms ---
    fun observeConversationGroupRoom(conversation: Conversation?) {
        observedGroupRoomJob?.cancel()
        _observedGroupRoom.value = null
        if (conversation == null || conversation.type != "group") return
        val roomId = "grp_${conversation.id}"
        observedGroupRoomJob = viewModelScope.launch {
            chatRepo.observeGroupCallRoom(roomId).collect { room ->
                _observedGroupRoom.value = room?.takeIf { it.status == "active" && it.participantUids.isNotEmpty() }
            }
        }
    }

    fun startOrJoinGroupCall(conversation: Conversation, callType: String) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.startOrJoinGroupCall(conversation, me, callType)
                .onSuccess { room ->
                    _activeGroupRoom.value = room
                    groupRoomJob?.cancel()
                    groupRoomJob = viewModelScope.launch {
                        chatRepo.observeGroupCallRoom(room.id).collect { updated ->
                            if (updated == null || updated.status == "ended") {
                                _activeGroupRoom.value = null
                            } else {
                                _activeGroupRoom.value = updated
                            }
                        }
                    }
                    groupSignalsJob?.cancel()
                    groupSignalsJob = viewModelScope.launch {
                        chatRepo.observeGroupSignals(room.id, uid).collect { sigs ->
                            _groupSignals.value = sigs
                        }
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Could not join room."
                }
        }
    }

    fun leaveGroupCall(roomId: String) {
        groupRoomJob?.cancel()
        groupSignalsJob?.cancel()
        _activeGroupRoom.value = null
        _groupSignals.value = emptyList()
        viewModelScope.launch { chatRepo.leaveGroupCall(roomId, uid) }
    }

    fun updateGroupParticipantMeta(roomId: String, muted: Boolean, camOn: Boolean) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.updateGroupParticipantMeta(roomId, uid, me.displayName, me.avatarColor, muted, camOn)
        }
    }

    fun sendGroupCallReaction(roomId: String, emoji: String) {
        viewModelScope.launch { chatRepo.sendGroupCallReaction(roomId, emoji) }
    }

    fun sendGroupSignal(roomId: String, toUid: String, memberUids: List<String>, signalType: String, payload: String) {
        viewModelScope.launch { chatRepo.sendGroupSignal(roomId, toUid, memberUids, signalType, payload) }
    }

    fun deleteGroupSignal(roomId: String, signalId: String) {
        viewModelScope.launch { chatRepo.deleteGroupSignal(roomId, signalId) }
    }

    fun markViewOnceOpened(messageId: String) {
        viewModelScope.launch {
            prefs.markViewOnceOpened(messageId)
        }
    }

    fun setContactNickname(peerUid: String, nickname: String) {
        viewModelScope.launch {
            prefs.setContactNickname(peerUid, nickname)
        }
    }

    fun setContactNote(peerUid: String, note: String) {
        viewModelScope.launch {
            prefs.setContactNote(peerUid, note)
        }
    }

    private val _pushStatusMessage = MutableStateFlow("Checking push service...")
    val pushStatusMessage: StateFlow<String> = _pushStatusMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateConfig?>(null)
    val availableUpdate: StateFlow<AppUpdateConfig?> = _availableUpdate.asStateFlow()

    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private var initialConversationsLoaded = false
    private var fcmSyncStarted = false
    private var updateCheckStarted = false

    private val _userAvatars = MutableStateFlow<Map<String, String?>>(emptyMap())
    val userAvatars: StateFlow<Map<String, String?>> = _userAvatars.asStateFlow()
    private val avatarFetchedAt = mutableMapOf<String, Long>()
    private val avatarInFlight = mutableSetOf<String>()
    private val lastDeliveredCheck = mutableMapOf<String, Long>()

    private val _unreadCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unreadCounts: StateFlow<Map<String, Int>> = _unreadCounts.asStateFlow()

    private val _peerPresence = MutableStateFlow<Map<String, PeerPresence>>(emptyMap())
    val peerPresence: StateFlow<Map<String, PeerPresence>> = _peerPresence.asStateFlow()

    private val _starredMessages = MutableStateFlow<List<StarredMessageItem>>(emptyList())
    val starredMessages: StateFlow<List<StarredMessageItem>> = _starredMessages.asStateFlow()

    private val _loadingStarred = MutableStateFlow(false)
    val loadingStarred: StateFlow<Boolean> = _loadingStarred.asStateFlow()

    private val _statusViews = MutableStateFlow<List<StatusViewDoc>>(emptyList())
    val statusViews: StateFlow<List<StatusViewDoc>> = _statusViews.asStateFlow()

    private val _events = MutableStateFlow<List<LinkoEvent>>(emptyList())
    val events: StateFlow<List<LinkoEvent>> = _events.asStateFlow()

    private val _scheduledMessages = MutableStateFlow<List<ScheduledMessage>>(emptyList())
    val scheduledMessages: StateFlow<List<ScheduledMessage>> = _scheduledMessages.asStateFlow()

    private var messageJob: Job? = null
    private var statusViewsJob: Job? = null
    private var timeoutJob: Job? = null
    private var presenceHeartbeatJob: Job? = null
    private var schedulerTickerJob: Job? = null
    private val presenceJobs = mutableMapOf<String, Job>()
    private var lastRingingCallId: String? = null
    private var pendingConversation: Conversation? = null

    init {
        startObservers()
        initScheduleAndEvents()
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
                        _userAvatars.value = _userAvatars.value + (uid to p.avatarBase64)
                        avatarFetchedAt[uid] = System.currentTimeMillis()
                        viewModelScope.launch { coreRepo.publishCurrentPublicKey() }
                        if (!fcmSyncStarted) {
                            fcmSyncStarted = true
                            refreshPushToken(silent = true)
                            if (pushNotificationsEnabled.value) {
                                LinkoBackgroundSyncService.start(appContext)
                            }
                        }
                        if (!updateCheckStarted) {
                            updateCheckStarted = true
                            checkForUpdates(manual = false)
                        }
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
                .collect { list ->
                    val pending = pendingConversation
                    val merged = if (pending != null && list.none { it.id == pending.id }) {
                        listOf(pending) + list
                    } else {
                        if (pending != null) pendingConversation = null
                        list
                    }
                    _conversations.value = merged
                    val isInitialLoad = !initialConversationsLoaded
                    val blocked = _profile.value?.blockedUids ?: emptyList()
                    val hidePrev = hideNotificationPreviews.value
                    val pushOn = pushNotificationsEnabled.value
                    merged.forEach { conv ->
                        conv.memberUids.filter { it != uid }.forEach { mUid ->
                            ensureUserAvatar(mUid)
                            ensureObservingPresence(mUid)
                        }
                        if (conv.lastSenderUid.isNotBlank() && conv.lastSenderUid != uid && conv.id != _selectedConversationId.value) {
                            val lastMs = conv.lastMessageAt?.toDate()?.time ?: 0L
                            val prevMs = lastDeliveredCheck[conv.id] ?: -1L
                            if (lastMs > prevMs) {
                                lastDeliveredCheck[conv.id] = lastMs
                                val muted = uid in conv.mutedByUids
                                val senderBlocked = conv.lastSenderUid in blocked
                                val shouldNotify = !isInitialLoad && prevMs >= 0L && pushOn && !muted && !senderBlocked &&
                                    !(LinkoNotificationState.isAppInForeground && LinkoNotificationState.activeConversationId == conv.id)
                                viewModelScope.launch {
                                    val unread = chatRepo.markRecentMessagesDelivered(conv.id, uid)
                                    _unreadCounts.value = _unreadCounts.value + (conv.id to unread)
                                    if (shouldNotify && LinkoNotificationState.markAndCheckMessageNotified(conv.id, lastMs)) {
                                        val title = conv.displayTitle(uid)
                                        val realPreview = if (hidePrev) {
                                            "New message"
                                        } else {
                                            chatRepo.fetchLatestIncomingPreview(conv, uid) ?: conv.lastPreview
                                        }
                                        LinkoNotificationHelper.showMessageNotification(
                                            context = appContext,
                                            conversationId = conv.id,
                                            title = title,
                                            preview = realPreview,
                                            hidePreview = hidePrev
                                        )
                                    }
                                }
                            }
                        } else if (isInitialLoad) {
                            val lastMs = conv.lastMessageAt?.toDate()?.time ?: 0L
                            if (lastMs > (lastDeliveredCheck[conv.id] ?: -1L)) {
                                lastDeliveredCheck[conv.id] = lastMs
                            }
                            LinkoNotificationState.seedMessageTime(conv.id, lastMs)
                        }
                    }
                    initialConversationsLoaded = true
                }
        }

        viewModelScope.launch {
            chatRepo.observeStatuses(uid)
                .catch { e ->
                    val fsErr = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && e is CancellationException) throw e
                }
                .collect { list ->
                    _statuses.value = list
                    list.map { it.authorUid }.distinct().filter { it != uid }.forEach { authorUid ->
                        ensureUserAvatar(authorUid)
                    }
                }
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
                    list.forEach { call ->
                        val peerUid = if (call.callerUid == uid) call.calleeUid else call.callerUid
                        if (peerUid != uid) ensureUserAvatar(peerUid)
                    }
                }
        }
    }

    fun ensureUserAvatar(targetUid: String, forceRefresh: Boolean = false) {
        if (targetUid.isBlank()) return
        if (targetUid == uid) {
            _profile.value?.let { p ->
                _userAvatars.value = _userAvatars.value + (uid to p.avatarBase64)
            }
            return
        }
        val now = System.currentTimeMillis()
        val lastAt = avatarFetchedAt[targetUid] ?: 0L
        if (!forceRefresh && (targetUid in avatarInFlight || (lastAt > 0L && now - lastAt < 60_000L))) {
            return
        }
        avatarInFlight.add(targetUid)
        viewModelScope.launch {
            try {
                val b64 = coreRepo.fetchUserAvatarBase64(targetUid)
                avatarFetchedAt[targetUid] = System.currentTimeMillis()
                _userAvatars.value = _userAvatars.value + (targetUid to b64)
            } finally {
                avatarInFlight.remove(targetUid)
            }
        }
    }

    private fun handleIncomingCallsUpdate(list: List<IncomingCall>) {
        val current = _activeCall.value
        val nowMs = System.currentTimeMillis()
        if (current != null) {
            val updated = list.firstOrNull { it.id == current.id }
            if (updated != null) {
                _activeCall.value = updated
                if (updated.status == "accepted") {
                    LinkoNotificationHelper.cancelIncomingCallPushNotification(appContext, updated.id)
                }
                if (updated.status in listOf("declined", "missed", "ended")) {
                    LinkoCallService.stopIfMatching(appContext, updated.id)
                    timeoutJob?.cancel()
                }
            }
        } else {
            val blocked = _profile.value?.blockedUids ?: emptyList()
            val incoming = list.firstOrNull { call ->
                val createdMs = call.createdAt?.toDate()?.time
                val isFresh = createdMs == null || (nowMs - createdMs) in -10_000L..60_000L
                call.calleeUid == uid &&
                    call.callerUid !in blocked &&
                    call.status == "ringing" &&
                    isFresh &&
                    call.id != lastRingingCallId
            }
            if (incoming != null) {
                lastRingingCallId = incoming.id
                LinkoNotificationState.markAndCheckCallNotified(incoming.id)
                _activeCall.value = incoming
                LinkoCallService.showIncoming(
                    context = appContext,
                    callId = incoming.id,
                    callerName = incoming.callerName,
                    isVideo = incoming.callType == "video",
                    conversationId = incoming.conversationId,
                    callerUid = incoming.callerUid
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

    private fun insertOptimisticConversation(conv: Conversation) {
        pendingConversation = conv
        _conversations.value = listOf(conv) + _conversations.value.filterNot { it.id == conv.id }
    }

    fun openConversation(convId: String?) {
        if (convId != null && convId == _selectedConversationId.value && messageJob?.isActive == true) {
            return
        }
        _selectedConversationId.value = convId
        LinkoNotificationState.activeConversationId = convId
        messageJob?.cancel()
        _activeMessages.value = emptyList()
        _decryptedMap.value = emptyMap()
        _decryptedCaptions.value = emptyMap()
        if (convId == null) {
            pendingConversation = null
            return
        }
        LinkoNotificationHelper.cancelConversationNotification(appContext, convId)
        _unreadCounts.value = _unreadCounts.value - convId
        _conversations.value.firstOrNull { it.id == convId }?.let { conv ->
            if (conv.type == "direct") fetchPeerPresence(conv.peerUid(uid))
        }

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
                    viewModelScope.launch {
                        if (me == null || me.readReceiptsEnabled) {
                            chatRepo.markMessagesRead(convId, list, uid)
                        } else {
                            chatRepo.markMessagesDelivered(convId, list, uid)
                        }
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
        defaultTtl: Int? = null,
        showLastSeen: Boolean? = null,
        blockedUids: List<String>? = null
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
                defaultTtl = defaultTtl,
                showLastSeen = showLastSeen,
                blockedUids = blockedUids
            )
            res.onSuccess {
                _snackbarMessage.value = "Saved"
                if (showLastSeen != null) coreRepo.setPresence(online = true, showLastSeen = showLastSeen)
            }.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save" }
        }
    }

    fun setPresence(online: Boolean) {
        val me = _profile.value ?: return
        viewModelScope.launch { coreRepo.setPresence(online, me.showLastSeen) }
    }

    fun startPresenceHeartbeat() {
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = viewModelScope.launch {
            while (true) {
                val me = _profile.value
                if (me != null) coreRepo.setPresence(true, me.showLastSeen)
                delay(60_000L)
            }
        }
    }

    fun stopPresenceHeartbeat() {
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = null
    }

    fun ensureObservingPresence(targetUid: String) {
        if (targetUid.isBlank() || targetUid == uid) return
        if (presenceJobs[targetUid]?.isActive == true) return
        if (presenceJobs.size >= 40) return
        presenceJobs[targetUid] = viewModelScope.launch {
            coreRepo.observeUserPresence(targetUid)
                .catch { }
                .collect { p ->
                    _peerPresence.value = _peerPresence.value + (targetUid to p)
                }
        }
    }

    fun fetchPeerPresence(targetUid: String) {
        if (targetUid.isBlank() || targetUid == uid) return
        ensureObservingPresence(targetUid)
        viewModelScope.launch {
            coreRepo.fetchUserPresence(targetUid)?.let { p ->
                _peerPresence.value = _peerPresence.value + (targetUid to p)
            }
        }
    }

    fun blockUser(targetUid: String) {
        val me = _profile.value ?: return
        if (targetUid.isBlank() || targetUid == uid) return
        val next = (me.blockedUids + targetUid).distinct()
        updateProfile(blockedUids = next)
        _snackbarMessage.value = "User blocked"
    }

    fun unblockUser(targetUid: String) {
        val me = _profile.value ?: return
        val next = me.blockedUids.filter { it != targetUid }
        updateProfile(blockedUids = next)
        _snackbarMessage.value = "User unblocked"
    }

    fun reportUser(targetUid: String, reason: String) {
        viewModelScope.launch {
            coreRepo.reportUser(targetUid, reason)
                .onSuccess { _snackbarMessage.value = "Report submitted securely" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not submit report" }
        }
    }

    fun setAppLockPin(pin: String) {
        val clean = pin.filter { it.isDigit() }
        if (clean.length != 4) return
        viewModelScope.launch {
            prefs.setAppLockPinHash(hashPin(clean))
            _snackbarMessage.value = "App Lock PIN enabled"
        }
    }

    fun clearAppLockPin() {
        viewModelScope.launch {
            prefs.setAppLockPinHash("")
            _snackbarMessage.value = "App Lock disabled"
        }
    }

    fun verifyAppLockPin(pin: String): Boolean {
        val stored = appLockPinHash.value
        return stored.isNotBlank() && hashPin(pin) == stored
    }

    fun setBlockScreenshots(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBlockScreenshots(enabled)
            _snackbarMessage.value = if (enabled) "Screenshots blocked" else "Screenshots allowed"
        }
    }

    fun setPushNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setPushNotificationsEnabled(enabled)
            if (enabled) {
                LinkoBackgroundSyncService.start(appContext)
                refreshPushToken(silent = true)
            } else {
                LinkoBackgroundSyncService.stop(appContext)
            }
            _snackbarMessage.value = if (enabled) "Free background alerts enabled" else "Background alerts paused"
        }
    }

    fun setHideNotificationPreviews(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setHideNotificationPreviews(enabled)
            _snackbarMessage.value = if (enabled) "Message previews hidden" else "Message previews visible"
        }
    }

    fun setSelectedRingtone(id: String) {
        viewModelScope.launch {
            prefs.setSelectedRingtoneId(id)
            val label = com.example.calls.LinkoToneCatalog.findRingtone(id).title
            _snackbarMessage.value = "Ringtone set: $label"
        }
    }

    fun setCustomRingtone(uri: String, displayName: String) {
        viewModelScope.launch {
            prefs.setCustomRingtone(uri, displayName)
            _snackbarMessage.value = "Custom ringtone set: ${displayName.ifBlank { "Audio file" }}"
        }
    }

    fun setVibrationPreset(id: String) {
        viewModelScope.launch {
            prefs.setVibrationPresetId(id)
            val label = com.example.calls.LinkoToneCatalog.findVibration(id).label
            _snackbarMessage.value = "Vibration: $label"
        }
    }

    fun setFadeInRingtone(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setFadeInRingtone(enabled)
        }
    }

    fun setCallerTune(tuneId: String) {
        viewModelScope.launch {
            prefs.setSelectedCallerTuneId(tuneId)
            val label = com.example.calls.LinkoToneCatalog.findCallerTune(tuneId).title
            val synced = coreRepo.updateCallerTune(tuneId).isSuccess
            _snackbarMessage.value = if (synced) {
                "Caller Tune active: $label"
            } else {
                "Caller Tune saved locally: $label"
            }
        }
    }

    fun setContactRingtone(peerUid: String, ringtoneId: String, peerName: String = "") {
        viewModelScope.launch {
            prefs.setContactRingtone(peerUid, ringtoneId)
            _snackbarMessage.value = if (ringtoneId.isBlank()) {
                "Using default ringtone${if (peerName.isNotBlank()) " for $peerName" else ""}"
            } else {
                val label = com.example.calls.LinkoToneCatalog.findRingtone(ringtoneId).title
                "Ringtone for ${peerName.ifBlank { "contact" }}: $label"
            }
        }
    }

    suspend fun fetchPeerCallerTuneId(peerUid: String): String {
        return coreRepo.fetchUserCallerTuneId(peerUid)
    }

    suspend fun fetchPeerCallerTune(peerUid: String): com.example.data.PeerCallerTune {
        return coreRepo.fetchPeerCallerTune(appContext, peerUid)
    }

    /**
     * Trims [startMs]..[endMs] from [sourceUri] into a compact AAC `.m4a` clip and
     * applies it to Ringtone, Caller Tune (uploaded to Firestore /callerTunes/{uid}),
     * or Both. Returns null on success or a user-facing error message.
     */
    suspend fun applyCustomSongClip(
        sourceUri: android.net.Uri,
        songTitle: String,
        startMs: Long,
        endMs: Long,
        target: com.example.ui.components.ClipTarget
    ): String? {
        val cleanTitle = songTitle.trim().take(64).ifBlank { "Custom Song" }
        val trimRes = com.example.calls.LinkoAudioClipper.trimToCompactM4a(
            context = appContext,
            sourceUri = sourceUri,
            startMs = startMs,
            endMs = endMs,
            outputFileName = "custom_selected_clip.m4a"
        )
        val clip = trimRes.getOrElse { err ->
            return err.localizedMessage ?: "Could not trim this audio file."
        }

        val wantRingtone = target == com.example.ui.components.ClipTarget.RINGTONE ||
            target == com.example.ui.components.ClipTarget.BOTH
        val wantCallerTune = target == com.example.ui.components.ClipTarget.CALLER_TUNE ||
            target == com.example.ui.components.ClipTarget.BOTH

        if (wantRingtone) {
            val rtFile = java.io.File(appContext.filesDir, "linko_tones/custom_ringtone_clip.m4a")
            runCatching { clip.file.copyTo(rtFile, overwrite = true) }
            val uriStr = android.net.Uri.fromFile(if (rtFile.exists()) rtFile else clip.file).toString()
            prefs.setCustomRingtone(uriStr, cleanTitle)
        }

        var callerTuneSyncError: String? = null
        if (wantCallerTune) {
            val ctFile = java.io.File(appContext.filesDir, "linko_tones/custom_callertune_clip.m4a")
            runCatching { clip.file.copyTo(ctFile, overwrite = true) }
            val targetFile = if (ctFile.exists()) ctFile else clip.file
            val base64 = com.example.calls.LinkoAudioClipper.encodeClipToBase64(targetFile)
            if (base64 == null) {
                return "Clip is too large to sync as a Caller Tune. Try a shorter segment (10–20s)."
            }
            prefs.setCustomCallerTune(targetFile.absolutePath, cleanTitle)
            val uploadRes = coreRepo.uploadCustomCallerTune(
                title = cleanTitle,
                audioBase64 = base64,
                mimeType = clip.mimeType,
                durationMs = clip.durationMs
            )
            if (uploadRes.isFailure) {
                callerTuneSyncError = uploadRes.exceptionOrNull()?.localizedMessage
                    ?: "Saved locally, but cloud Caller Tune sync failed."
            }
        }

        _snackbarMessage.value = when {
            callerTuneSyncError != null -> callerTuneSyncError
            target == com.example.ui.components.ClipTarget.BOTH -> "Saved '$cleanTitle' to Ringtone & Caller Tune"
            target == com.example.ui.components.ClipTarget.RINGTONE -> "Custom ringtone saved: $cleanTitle"
            else -> "Custom Caller Tune live: $cleanTitle"
        }
        return null
    }

    fun ensureBackgroundCallServiceRunning() {
        if (pushNotificationsEnabled.value && LinkoNotificationHelper.hasNotificationPermission(appContext)) {
            LinkoBackgroundSyncService.start(appContext)
        }
    }

    fun refreshPushToken(silent: Boolean = false) {
        viewModelScope.launch {
            LinkoNotificationHelper.ensureChannels(appContext)
            if (pushNotificationsEnabled.value) {
                LinkoBackgroundSyncService.start(appContext)
            }
            val (token, _) = LinkoMessagingService.syncFcmToken(appContext)
            val status = if (!token.isNullOrBlank()) {
                "Free live alerts + FCM token active"
            } else {
                "Free live background alerts active"
            }
            _pushStatusMessage.value = status
            if (!silent) _snackbarMessage.value = status
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (_checkingUpdate.value) return
        _checkingUpdate.value = true
        viewModelScope.launch {
            try {
                val res = LinkoUpdateManager.fetchLatestConfig(appContext)
                res.onSuccess { cfg ->
                    if (cfg != null && LinkoUpdateManager.isUpdateAvailable(cfg)) {
                        _availableUpdate.value = cfg
                        _updateDownloadState.value = UpdateDownloadState.Idle
                        _showUpdateDialog.value = true
                    } else {
                        _availableUpdate.value = null
                        if (manual) {
                            _snackbarMessage.value = "You're on the latest version (v${LinkoUpdateManager.CURRENT_VERSION_NAME})"
                        }
                    }
                }.onFailure {
                    if (manual) {
                        _snackbarMessage.value = "Could not check for updates right now"
                    }
                }
            } finally {
                _checkingUpdate.value = false
            }
        }
    }

    fun openUpdateDialog() {
        if (_availableUpdate.value != null) _showUpdateDialog.value = true
        else checkForUpdates(manual = true)
    }

    fun dismissUpdateDialog() {
        val cfg = _availableUpdate.value
        if (cfg?.forceUpdate == true) return
        _showUpdateDialog.value = false
    }

    fun startUpdateDownload() {
        val cfg = _availableUpdate.value ?: return
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        _updateDownloadState.value = UpdateDownloadState.Downloading(0, 0L, -1L)
        viewModelScope.launch {
            val res = LinkoUpdateManager.downloadApk(appContext, cfg) { prog ->
                _updateDownloadState.value = prog
            }
            res.onSuccess { apkFile ->
                _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(apkFile)
                val launched = runCatching { LinkoUpdateManager.launchInstaller(appContext, apkFile) }.getOrDefault(false)
                if (!launched) {
                    _snackbarMessage.value = "Allow 'Install unknown apps' for LINKO, then tap Install Now"
                }
            }.onFailure { err ->
                _updateDownloadState.value = UpdateDownloadState.Error(
                    err.localizedMessage ?: "Download failed. Tap Open Link to download in browser."
                )
            }
        }
    }

    fun installDownloadedUpdate() {
        val ready = _updateDownloadState.value as? UpdateDownloadState.ReadyToInstall ?: return
        val launched = runCatching { LinkoUpdateManager.launchInstaller(appContext, ready.file) }.getOrDefault(false)
        if (!launched) {
            _snackbarMessage.value = "Allow 'Install unknown apps' for LINKO, then tap Install Now"
        }
    }

    fun openUpdateUrlInBrowser() {
        val url = _availableUpdate.value?.downloadUrl ?: return
        LinkoUpdateManager.openInBrowser(appContext, url)
    }

    private fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(("linko_pin_v1:$pin").toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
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
        if (_startingChat.value) return
        _startingChat.value = true
        viewModelScope.launch {
            val res = chatRepo.openOrCreateDirectChat(me, peer)
            _startingChat.value = false
            res.onSuccess { conv ->
                insertOptimisticConversation(conv)
                openConversation(conv.id)
                onOpened(conv)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not open chat."
            }
        }
    }

    // --- Messaging & Groups ---
    fun sendTextMessage(
        conv: Conversation,
        text: String,
        replyToStatusId: String? = null,
        replyToMessage: ChatMessage? = null,
        replyToPreview: String? = null
    ) {
        val me = _profile.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            chatRepo.sendMessage(
                conv = conv,
                me = me,
                messageType = "text",
                plainText = text.trim(),
                replyToStatusId = replyToStatusId,
                replyToMessageId = replyToMessage?.id,
                replyToSenderName = replyToMessage?.senderName,
                replyToPreview = replyToPreview
            ).onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to send message." }
        }
    }

    fun editMessage(conv: Conversation, msg: ChatMessage, newText: String) {
        if (newText.isBlank()) return
        viewModelScope.launch {
            chatRepo.editMessage(conv.id, conv, msg, newText)
                .onSuccess { _snackbarMessage.value = "Message edited" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Edit failed." }
        }
    }

    fun unsendMessage(convId: String, msg: ChatMessage) {
        viewModelScope.launch {
            chatRepo.unsendMessage(convId, msg)
                .onSuccess { _snackbarMessage.value = "Message unsent" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not unsend." }
        }
    }

    fun toggleStarMessage(convId: String, msg: ChatMessage) {
        viewModelScope.launch {
            val wasStarred = msg.starredByUids.contains(uid)
            chatRepo.toggleStarMessage(convId, msg)
                .onSuccess { _snackbarMessage.value = if (wasStarred) "Removed star" else "Message starred" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update star." }
        }
    }

    fun sendPoll(conv: Conversation, question: String, options: List<String>) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.sendPoll(conv, me, question, options)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create poll." }
        }
    }

    fun votePoll(convId: String, msg: ChatMessage, optionIndex: Int) {
        viewModelScope.launch {
            chatRepo.votePoll(convId, msg, optionIndex)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Vote failed." }
        }
    }

    fun pinMessage(convId: String, messageId: String?, preview: String?) {
        viewModelScope.launch {
            chatRepo.pinMessage(convId, messageId, preview)
                .onSuccess { _snackbarMessage.value = if (messageId == null) "Message unpinned" else "Message pinned" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Pin failed." }
        }
    }

    fun togglePinChat(conv: Conversation) {
        viewModelScope.launch {
            chatRepo.toggleConvFlag(conv, "pinnedByUids", uid)
                .onSuccess {
                    _snackbarMessage.value = if (conv.pinnedByUids.contains(uid)) "Chat unpinned" else "Chat pinned"
                }
        }
    }

    fun toggleMuteChat(conv: Conversation) {
        viewModelScope.launch {
            chatRepo.toggleConvFlag(conv, "mutedByUids", uid)
                .onSuccess {
                    _snackbarMessage.value = if (conv.mutedByUids.contains(uid)) "Chat unmuted" else "Chat muted"
                }
        }
    }

    fun toggleHideChat(conv: Conversation) {
        viewModelScope.launch {
            chatRepo.toggleConvFlag(conv, "hiddenByUids", uid)
                .onSuccess {
                    _snackbarMessage.value = if (conv.hiddenByUids.contains(uid)) "Moved back to Chats" else "Chat moved to Hidden"
                }
        }
    }

    fun setDisappearingHours(convId: String, hours: Int) {
        viewModelScope.launch {
            chatRepo.setDisappearingHours(convId, hours)
                .onSuccess {
                    val label = when (hours) {
                        24 -> "24 hours"
                        168 -> "7 days"
                        else -> "Off"
                    }
                    _snackbarMessage.value = "Disappearing messages: $label"
                }
        }
    }

    fun setGroupAdminsOnly(convId: String, adminsOnly: Boolean) {
        viewModelScope.launch {
            chatRepo.setGroupAdminsOnly(convId, adminsOnly)
                .onSuccess {
                    _snackbarMessage.value = if (adminsOnly) "Only admins can send messages" else "All members can send messages"
                }
        }
    }

    fun createOrGetGroupInvite(conv: Conversation, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = chatRepo.createOrGetGroupInvite(conv)
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create invite." }
            onDone(res)
        }
    }

    fun joinGroupByInvite(code: String, onJoined: (String) -> Unit) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.joinGroupByInvite(code, me)
                .onSuccess { convId ->
                    _snackbarMessage.value = "Joined group"
                    openConversation(convId)
                    onJoined(convId)
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not join group." }
        }
    }

    fun loadStarredMessages() {
        val convs = _conversations.value
        _loadingStarred.value = true
        viewModelScope.launch {
            val items = mutableListOf<StarredMessageItem>()
            convs.forEach { conv ->
                items.addAll(chatRepo.fetchStarredMessagesForConv(conv, uid))
            }
            _starredMessages.value = items.sortedByDescending { it.message.createdAt?.toDate()?.time ?: 0L }
            _loadingStarred.value = false
        }
    }

    fun sendMediaMessage(conv: Conversation, type: String, media: CompressedMedia, caption: String?) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.sendMessage(conv, me, type, media.fileName, media = media, caption = caption)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to send $type." }
        }
    }

    fun sendBroadcast(targets: List<Conversation>, text: String) {
        val me = _profile.value ?: return
        val clean = text.trim()
        if (targets.isEmpty() || clean.isBlank()) return
        viewModelScope.launch {
            var sent = 0
            targets.forEach { target ->
                val res = chatRepo.sendMessage(target, me, "text", clean)
                if (res.isSuccess) sent++
            }
            _snackbarMessage.value = if (sent == 1) "Sent to 1 chat" else "Sent to $sent chats"
        }
    }

    fun exportConversationTranscript(
        context: Context,
        conv: Conversation,
        messages: List<ChatMessage>,
        decrypted: Map<String, String>
    ) {
        val sdf = java.text.SimpleDateFormat("MMM d, yyyy h:mm a", java.util.Locale.US)
        val header = buildString {
            appendLine("LINKO Chat Export — ${conv.displayTitle(uid)}")
            appendLine("Exported: ${sdf.format(java.util.Date())}")
            appendLine("Messages: ${messages.size}")
            appendLine("----------------------------------------")
            appendLine()
            messages.forEach { msg ->
                val time = msg.createdAt?.toDate()?.let { sdf.format(it) } ?: "Pending"
                val sender = if (msg.senderUid == uid) "You" else msg.senderName.ifBlank { msg.senderUid.take(8) }
                val body = when {
                    msg.deleted -> "[deleted message]"
                    msg.messageType == "image" -> if (msg.mediaName?.startsWith("viewonce_") == true) "[View-once photo]" else "[Photo: ${msg.mediaName ?: "image"}]"
                    msg.messageType == "voice" -> "[Voice note]"
                    msg.messageType == "video" -> "[Video: ${msg.mediaName ?: "video"}]"
                    msg.messageType == "file" -> "[File: ${msg.mediaName ?: "file"}]"
                    else -> decrypted[msg.id] ?: msg.ciphertext
                }
                appendLine("[$time] $sender: $body")
            }
        }
        val safeTitle = conv.displayTitle(uid)
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "chat" }
        com.example.data.MediaUtils.shareTextFile(
            context = context,
            fileName = "linko_chat_${safeTitle}.txt",
            content = header,
            mimeType = "text/plain"
        )
    }

    fun sendVideoOrFileUri(conv: Conversation, type: String, meta: UriMediaMeta, caption: String?) {
        val me = _profile.value ?: return
        if (_uploadProgress.value != null) {
            _snackbarMessage.value = "Another upload is already in progress."
            return
        }
        _uploadProgress.value = 0.02f
        viewModelScope.launch {
            chatRepo.sendChunkedMediaMessage(
                context = appContext,
                conv = conv,
                me = me,
                messageType = type,
                meta = meta,
                caption = caption,
                onProgress = { p -> _uploadProgress.value = p }
            ).onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to upload $type."
            }
            _uploadProgress.value = null
        }
    }

    fun openMessageMedia(context: Context, convId: String, msg: ChatMessage) {
        viewModelScope.launch {
            _snackbarMessage.value = "Loading ${msg.messageType}…"
            val res = chatRepo.fetchMessageMediaFile(context, convId, msg, uid)
            res.onSuccess { file ->
                com.example.data.MediaUtils.openCachedFile(
                    context,
                    file,
                    msg.mediaMime ?: if (msg.messageType == "video") "video/mp4" else "application/octet-stream"
                )
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not load ${msg.messageType}."
            }
        }
    }

    suspend fun loadChatPhotoBitmap(context: Context, convId: String, msg: ChatMessage): android.graphics.Bitmap? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val inline = msg.mediaBase64
            if (!inline.isNullOrBlank()) {
                return@withContext com.example.data.MediaUtils.decodeBase64ToBitmap(inline, highQuality = true)
            }
            val file = chatRepo.fetchMessageMediaFile(context, convId, msg, uid).getOrNull() ?: return@withContext null
            runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }

    fun saveChatPhoto(
        context: Context,
        convId: String,
        msg: ChatMessage,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val bmp = loadChatPhotoBitmap(context, convId, msg)
                    ?: return@withContext Result.failure<String>(IllegalStateException("Could not load photo."))
                val suggestedName = msg.mediaName ?: "LINKO_${msg.id.take(8)}.jpg"
                com.example.data.MediaUtils.saveBitmapToGallery(context, bmp, suggestedName)
            }
            res.onSuccess { message ->
                _snackbarMessage.value = message
                onResult?.invoke(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not save photo."
                onResult?.invoke(false)
            }
        }
    }

    fun shareChatPhoto(context: Context, convId: String, msg: ChatMessage) {
        viewModelScope.launch {
            val bmp = loadChatPhotoBitmap(context, convId, msg)
            if (bmp == null) {
                _snackbarMessage.value = "Could not load photo to share."
                return@launch
            }
            val suggestedName = msg.mediaName ?: "LINKO_${msg.id.take(8)}.jpg"
            com.example.data.MediaUtils.shareBitmapImage(context, bmp, suggestedName)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not share photo." }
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

    fun createGroup(
        name: String,
        desc: String,
        color: String,
        members: List<LookupResult>,
        avatarBase64: String? = null,
        onCreated: (Conversation) -> Unit
    ) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.createGroupChat(me, name, desc, color, members, avatarBase64)
                .onSuccess { conv ->
                    insertOptimisticConversation(conv)
                    openConversation(conv.id)
                    onCreated(conv)
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create group." }
        }
    }

    fun updateGroupInfo(
        convId: String,
        name: String,
        desc: String,
        color: String,
        avatarBase64: String? = null,
        removeAvatar: Boolean = false
    ) {
        viewModelScope.launch {
            chatRepo.updateGroupInfo(convId, name, desc, color, avatarBase64, removeAvatar)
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
    fun postStatus(
        type: String,
        text: String,
        bgColor: String,
        media: CompressedMedia?,
        customViewerIds: List<String>? = null,
        musicTitle: String = "",
        musicBase64: String? = null,
        musicMimeType: String = "audio/mp4",
        musicDurationMs: Int = 0,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val me = _profile.value ?: return
        viewModelScope.launch {
            chatRepo.postStatus(
                me = me,
                statusType = type,
                text = text,
                bgColor = bgColor,
                media = media,
                customViewerIds = customViewerIds,
                musicTitle = musicTitle,
                musicBase64 = musicBase64,
                musicMimeType = musicMimeType,
                musicDurationMs = musicDurationMs
            )
                .onSuccess {
                    _snackbarMessage.value = if (!musicBase64.isNullOrBlank()) {
                        "Musical status published · expires in 24h"
                    } else {
                        "Status published · expires in 24h"
                    }
                    onDone()
                }
                .onFailure {
                    val msg = it.localizedMessage ?: "Could not post status."
                    _snackbarMessage.value = msg
                    onError(msg)
                }
        }
    }

    suspend fun fetchStatusAudioFile(status: StatusUpdate): java.io.File? {
        return chatRepo.fetchStatusAudioFile(appContext, status)
    }

    fun postStatusVideoUri(
        text: String,
        bgColor: String,
        meta: UriMediaMeta,
        customViewerIds: List<String>? = null,
        onDone: () -> Unit = {}
    ) {
        val me = _profile.value ?: return
        if (_uploadProgress.value != null) {
            _snackbarMessage.value = "Another upload is already in progress."
            return
        }
        _uploadProgress.value = 0.02f
        viewModelScope.launch {
            chatRepo.postChunkedStatusVideo(
                context = appContext,
                me = me,
                text = text,
                bgColor = bgColor,
                meta = meta,
                customViewerIds = customViewerIds,
                onProgress = { p -> _uploadProgress.value = p }
            ).onSuccess {
                _snackbarMessage.value = "Video status published · expires in 24h"
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not publish video status."
            }
            _uploadProgress.value = null
        }
    }

    fun recordStatusView(status: StatusUpdate, reactionEmoji: String? = null) {
        val me = _profile.value ?: return
        if (status.authorUid == uid) return
        viewModelScope.launch { chatRepo.recordStatusView(status, me, reactionEmoji) }
    }

    fun observeStatusViews(status: StatusUpdate?) {
        statusViewsJob?.cancel()
        _statusViews.value = emptyList()
        if (status == null || status.authorUid != uid) return
        statusViewsJob = viewModelScope.launch {
            chatRepo.observeStatusViews(status.id, uid).collect { views ->
                _statusViews.value = views
                views.forEach { v -> ensureUserAvatar(v.viewerUid) }
            }
        }
    }

    suspend fun fetchStatusVideoFile(status: StatusUpdate): Result<File> =
        chatRepo.fetchStatusVideoFile(appContext, status, uid)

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
                LinkoCallService.showActive(appContext, peerName, callType == "video", call.id)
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
                LinkoCallService.stopIfMatching(appContext, call.id)
            }
        }
    }

    fun handleNotificationCallIntent(callId: String, autoAnswer: Boolean) {
        if (callId.isBlank()) return
        if (callId == LinkoCallService.TEST_CALL_ID) {
            LinkoCallService.stop(appContext)
            _snackbarMessage.value = if (autoAnswer) {
                "Test call answered — incoming alerts work!"
            } else {
                "Test incoming call opened — alerts work!"
            }
            return
        }
        viewModelScope.launch {
            val cached = _activeCall.value?.takeIf { it.id == callId }
                ?: _calls.value.firstOrNull { it.id == callId }
            val call = cached ?: runCatching {
                val dbId = appContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId)
                    .collection("incomingCalls")
                    .document(callId)
                    .get()
                    .await()
                    .toObject(IncomingCall::class.java)
            }.getOrNull()

            if (call == null) {
                LinkoCallService.stopIfMatching(appContext, callId)
                _snackbarMessage.value = "Call is no longer active."
                return@launch
            }
            when (call.status) {
                "ringing" -> {
                    lastRingingCallId = call.id
                    _activeCall.value = call
                    if (autoAnswer) {
                        answerCall(call)
                    }
                }
                "accepted" -> {
                    _activeCall.value = call
                    LinkoNotificationHelper.cancelIncomingCallPushNotification(appContext, call.id)
                }
                else -> {
                    LinkoCallService.stopIfMatching(appContext, call.id)
                    _snackbarMessage.value = if (call.status == "missed") {
                        "Missed call from ${call.callerName}"
                    } else {
                        "Call already ended"
                    }
                }
            }
        }
    }

    fun answerCall(call: IncomingCall) {
        _activeCall.value = call.copy(status = "accepted")
        LinkoNotificationHelper.cancelIncomingCallPushNotification(appContext, call.id)
        LinkoCallService.showActive(appContext, call.callerName, call.callType == "video", call.id)
        viewModelScope.launch {
            chatRepo.updateCallStatus(call.id, "accepted")
        }
    }

    fun declineCall(call: IncomingCall) {
        viewModelScope.launch {
            timeoutJob?.cancel()
            chatRepo.updateCallStatus(call.id, "declined")
            LinkoCallService.stopIfMatching(appContext, call.id)
            _activeCall.value = null
        }
    }

    fun endCall(call: IncomingCall) {
        viewModelScope.launch {
            timeoutJob?.cancel()
            chatRepo.updateCallStatus(call.id, "ended")
            LinkoCallService.stopIfMatching(appContext, call.id)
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

    private fun initScheduleAndEvents() {
        LinkoScheduleStore.setActiveUid(appContext, uid)
        _events.value = LinkoScheduleStore.loadEvents(appContext, uid)
        _scheduledMessages.value = LinkoScheduleStore.loadScheduledMessages(appContext, uid)
        LinkoScheduleAlarm.rescheduleAll(appContext, uid)

        schedulerTickerJob?.cancel()
        schedulerTickerJob = viewModelScope.launch {
            while (true) {
                delay(12_000L)
                processDueScheduledItems()
            }
        }
    }

    fun refreshScheduleFromDisk() {
        _events.value = LinkoScheduleStore.loadEvents(appContext, uid)
        _scheduledMessages.value = LinkoScheduleStore.loadScheduledMessages(appContext, uid)
    }

    private suspend fun processDueScheduledItems() {
        val now = System.currentTimeMillis()
        // Refresh in case AlarmReceiver fired in the background
        val latestEvents = LinkoScheduleStore.loadEvents(appContext, uid)
        latestEvents.forEach { ev ->
            val trig = ev.reminderTriggerMs
            if (!ev.reminderSent && trig != null && trig <= now) {
                val updated = ev.copy(reminderSent = true)
                LinkoScheduleStore.upsertEvent(appContext, uid, updated)
                LinkoNotificationHelper.showEventReminderNotification(
                    context = appContext,
                    eventId = ev.id,
                    title = ev.title,
                    whenLabel = ScheduleTimeUtils.formatDateTime(ev.dateTimeMs),
                    location = ev.location
                )
            }
        }
        _events.value = LinkoScheduleStore.loadEvents(appContext, uid)

        val me = _profile.value
        val convs = _conversations.value
        val latestMsgs = LinkoScheduleStore.loadScheduledMessages(appContext, uid)
        var deliveredAny = false
        latestMsgs.forEach { msg ->
            if (msg.status == ScheduledMessage.STATUS_PENDING && msg.scheduledAtMs <= now && me != null) {
                val conv = convs.firstOrNull { it.id == msg.conversationId } ?: return@forEach
                if (!LinkoScheduleStore.tryClaimMessage(msg.id)) return@forEach
                try {
                    val res = chatRepo.sendMessage(conv, me, "text", msg.text)
                    if (res.isSuccess) {
                        LinkoScheduleStore.upsertScheduledMessage(
                            appContext,
                            uid,
                            msg.copy(
                                status = ScheduledMessage.STATUS_SENT,
                                sentAtMs = System.currentTimeMillis(),
                                errorMessage = null
                            )
                        )
                        LinkoScheduleAlarm.cancelMessageAlarm(appContext, msg.id)
                        LinkoNotificationHelper.showScheduledSentNotification(
                            context = appContext,
                            conversationId = conv.id,
                            conversationTitle = msg.conversationTitle,
                            preview = msg.text
                        )
                        deliveredAny = true
                    } else {
                        LinkoScheduleStore.upsertScheduledMessage(
                            appContext,
                            uid,
                            msg.copy(
                                status = ScheduledMessage.STATUS_FAILED,
                                errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to send"
                            )
                        )
                    }
                } finally {
                    LinkoScheduleStore.releaseMessageClaim(msg.id)
                }
            }
        }
        _scheduledMessages.value = LinkoScheduleStore.loadScheduledMessages(appContext, uid)
        if (deliveredAny) {
            _snackbarMessage.value = "Scheduled message sent"
        }
    }

    fun saveEvent(
        event: LinkoEvent,
        alsoSendTo: List<Conversation> = emptyList()
    ) {
        val me = _profile.value
        val normalized = event.copy(
            title = event.title.trim().take(80),
            location = event.location.trim().take(100),
            note = event.note.trim().take(240),
            reminderSent = false,
            createdByName = event.createdByName.ifBlank { me?.displayName.orEmpty() }
        )
        if (normalized.title.isBlank()) return
        val updated = LinkoScheduleStore.upsertEvent(appContext, uid, normalized)
        _events.value = updated
        LinkoScheduleAlarm.scheduleEventReminder(appContext, uid, normalized)

        if (alsoSendTo.isNotEmpty() && me != null) {
            sendEventToConversations(normalized, alsoSendTo)
        } else {
            _snackbarMessage.value = "Event saved"
        }
    }

    fun deleteEvent(eventId: String) {
        LinkoScheduleAlarm.cancelEventReminder(appContext, eventId)
        _events.value = LinkoScheduleStore.deleteEvent(appContext, uid, eventId)
        _snackbarMessage.value = "Event removed"
    }

    fun sendEventToConversations(event: LinkoEvent, targets: List<Conversation>) {
        val me = _profile.value ?: return
        if (targets.isEmpty()) return
        val encoded = LinkoEventCodec.encodeInviteMessage(event, me.displayName)
        viewModelScope.launch {
            var sent = 0
            targets.forEach { conv ->
                val res = chatRepo.sendMessage(conv, me, "text", encoded)
                if (res.isSuccess) sent++
            }
            _snackbarMessage.value = when (sent) {
                0 -> "Could not send event invite"
                1 -> "Event sent to ${targets.first().displayTitle(uid)}"
                else -> "Event sent to $sent chats"
            }
        }
    }

    fun scheduleMessage(
        targets: List<Conversation>,
        text: String,
        scheduledAtMs: Long,
        existingId: String? = null
    ) {
        val clean = text.trim()
        if (clean.isBlank() || targets.isEmpty()) return
        val safeAt = scheduledAtMs.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        targets.forEach { conv ->
            val msg = ScheduledMessage(
                id = if (existingId != null && targets.size == 1) existingId else java.util.UUID.randomUUID().toString(),
                conversationId = conv.id,
                conversationTitle = conv.displayTitle(uid),
                text = clean,
                scheduledAtMs = safeAt,
                status = ScheduledMessage.STATUS_PENDING
            )
            _scheduledMessages.value = LinkoScheduleStore.upsertScheduledMessage(appContext, uid, msg)
            LinkoScheduleAlarm.scheduleMessageAlarm(appContext, uid, msg)
        }
        val whenLabel = ScheduleTimeUtils.formatDateTime(safeAt)
        _snackbarMessage.value = if (targets.size == 1) {
            "Scheduled for $whenLabel"
        } else {
            "Scheduled for ${targets.size} chats · $whenLabel"
        }
    }

    fun sendScheduledNow(msg: ScheduledMessage) {
        val me = _profile.value ?: return
        val conv = _conversations.value.firstOrNull { it.id == msg.conversationId } ?: run {
            _snackbarMessage.value = "Conversation not found"
            return
        }
        LinkoScheduleAlarm.cancelMessageAlarm(appContext, msg.id)
        viewModelScope.launch {
            val res = chatRepo.sendMessage(conv, me, "text", msg.text)
            if (res.isSuccess) {
                _scheduledMessages.value = LinkoScheduleStore.upsertScheduledMessage(
                    appContext,
                    uid,
                    msg.copy(
                        status = ScheduledMessage.STATUS_SENT,
                        sentAtMs = System.currentTimeMillis(),
                        errorMessage = null
                    )
                )
                _snackbarMessage.value = "Sent to ${msg.conversationTitle}"
            } else {
                _scheduledMessages.value = LinkoScheduleStore.upsertScheduledMessage(
                    appContext,
                    uid,
                    msg.copy(
                        status = ScheduledMessage.STATUS_FAILED,
                        errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Send failed"
                    )
                )
                _snackbarMessage.value = "Could not send message"
            }
        }
    }

    fun deleteScheduledMessage(msgId: String) {
        LinkoScheduleAlarm.cancelMessageAlarm(appContext, msgId)
        _scheduledMessages.value = LinkoScheduleStore.deleteScheduledMessage(appContext, uid, msgId)
        _snackbarMessage.value = "Scheduled message deleted"
    }

    override fun onCleared() {
        if (LinkoNotificationState.activeConversationId == _selectedConversationId.value) {
            LinkoNotificationState.activeConversationId = null
        }
        messageJob?.cancel()
        statusViewsJob?.cancel()
        timeoutJob?.cancel()
        presenceHeartbeatJob?.cancel()
        schedulerTickerJob?.cancel()
        presenceJobs.values.forEach { it.cancel() }
        presenceJobs.clear()
        LinkoCallService.stop(appContext)
        super.onCleared()
    }
}
