package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ChatMessage
import com.example.data.CompressedMedia
import com.example.data.Conversation
import com.example.data.MediaUtils
import com.example.data.VoiceNotePlayer
import com.example.data.VoiceNoteRecorder
import com.example.ui.LinkoViewModel
import com.example.ui.components.ChatPhotoViewerDialog
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.GroupInviteDialog
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.SharedMediaGalleryDialog
import com.example.ui.components.StatusImageCropDialog
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    viewModel: LinkoViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val myUid = viewModel.uid
    val conversations by viewModel.conversations.collectAsState()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val peerPresenceMap by viewModel.peerPresence.collectAsState()
    val myProfile by viewModel.profile.collectAsState()
    val conv = conversations.firstOrNull { it.id == conversationId }
    val messages by viewModel.activeMessages.collectAsState()
    val decrypted by viewModel.decryptedMap.collectAsState()
    val decryptedCaps by viewModel.decryptedCaptions.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()

    var input by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }
    var showCreatePoll by remember { mutableStateOf(false) }
    var showMediaGallery by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var envelopeMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var pendingCropBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var pendingCropFileName by remember { mutableStateOf("photo.jpg") }
    var viewingPhotoId by remember { mutableStateOf<String?>(null) }

    val recorder = remember { VoiceNoteRecorder(context) }
    val player = remember { VoiceNotePlayer() }
    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
            conv?.let { viewModel.setTyping(it, false) }
        }
    }

    val listState = rememberLazyListState()
    val visibleMessages = remember(messages, decrypted, searchQuery) {
        val now = System.currentTimeMillis()
        val active = messages.filter { !it.isExpired(now) }
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) active
        else active.filter {
            (decrypted[it.id] ?: it.ciphertext).lowercase().contains(q)
        }
    }
    val photoMessages = remember(visibleMessages) {
        visibleMessages.filter {
            !it.deleted && it.messageType == "image" &&
                (!it.mediaBase64.isNullOrBlank() || (it.mediaChunkCount ?: 0) > 0)
        }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    // Media Pickers (Zero broad storage permissions!)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conv != null) {
            scope.launch {
                val (decoded, fileName) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val bmp = MediaUtils.decodeImageUriBitmap(context, uri, maxDimension = 2560)
                    val name = MediaUtils.queryFileName(context, uri) ?: "photo.jpg"
                    bmp to name
                }
                if (decoded != null) {
                    pendingCropFileName = fileName
                    pendingCropBitmap = decoded
                } else {
                    viewModel.showToast("Could not load image. Please try another photo.")
                }
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conv != null) {
            val meta = MediaUtils.queryUriMeta(context, uri, defaultName = "video.mp4")
            if (meta != null && meta.sizeBytes <= MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                viewModel.sendVideoOrFileUri(conv, "video", meta, input.ifBlank { null })
                input = ""
            } else {
                viewModel.showToast("Video exceeds maximum 20 MB limit.")
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && conv != null) {
            val meta = MediaUtils.queryUriMeta(context, uri, defaultName = "file")
            if (meta != null && meta.sizeBytes <= MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                viewModel.sendVideoOrFileUri(conv, "file", meta, input.ifBlank { null })
                input = ""
            } else {
                viewModel.showToast("File exceeds maximum 20 MB limit.")
            }
        }
    }
    val cameraCapture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null && conv != null) {
            pendingCropFileName = "capture.jpg"
            pendingCropBitmap = bmp
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && recorder.start()) isRecording = true
        else if (!granted) viewModel.showToast("Microphone permission required for voice notes.")
    }

    if (conv == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            TextButton(onClick = onBack) { Text("Back to Chats", color = c.accent) }
        }
        return
    }

    val peerTyping = conv.typingUids.any { it != myUid }

    val cropCandidate = pendingCropBitmap
    if (cropCandidate != null) {
        StatusImageCropDialog(
            sourceBitmap = cropCandidate,
            title = "Crop Photo",
            confirmLabel = "Send Photo",
            defaultToOriginal = true,
            onCancel = { pendingCropBitmap = null },
            onCropped = { croppedBmp ->
                val targetConv = conv
                val fileName = pendingCropFileName
                val caption = input.ifBlank { null }
                input = ""
                pendingCropBitmap = null
                scope.launch {
                    val media = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        MediaUtils.compressBitmapToBase64(
                            bitmap = croppedBmp,
                            maxDimension = 2048,
                            quality = 90,
                            maxBytes = 580_000,
                            fileName = fileName
                        )
                    }
                    viewModel.sendMediaMessage(targetConv, "image", media, caption)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        if (uploadProgress != null) {
            val pct = ((uploadProgress ?: 0f) * 100).toInt().coerceIn(1, 100)
            androidx.compose.material3.LinearProgressIndicator(
                progress = { uploadProgress ?: 0f },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = c.accent,
                trackColor = c.surfaceHigh
            )
            Text(
                text = "Uploading media… $pct%",
                style = MaterialTheme.typography.labelSmall,
                color = c.accent,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        // Top Header
        Surface(
            color = c.surface,
            border = BorderStroke(0.dp, Color.Transparent),
            tonalElevation = 0.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    val headerAvatar = if (conv.type == "group") conv.avatarBase64 else userAvatars[conv.peerUid(myUid)]
                    LinkoAvatar(
                        displayName = conv.displayTitle(myUid),
                        colorHex = conv.displayColor(myUid),
                        size = 40.dp,
                        avatarBase64 = headerAvatar,
                        badgeIcon = if (conv.type == "group") Icons.Outlined.Groups else null,
                        modifier = Modifier.clickable { if (conv.type == "group") showGroupInfo = true }
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { if (conv.type == "group") showGroupInfo = true }
                    ) {
                        Text(
                            text = conv.displayTitle(myUid),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (conv.type == "direct") {
                                Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(11.dp))
                            }
                            val peerPresence = if (conv.type == "direct") peerPresenceMap[conv.peerUid(myUid)] else null
                            val peerIsOnline = peerPresence?.isCurrentlyOnline() == true
                            val presenceText = when {
                                peerTyping -> "typing…"
                                conv.type == "group" -> "${conv.memberUids.size} members · Tap for info"
                                peerIsOnline -> "Online"
                                peerPresence != null && peerPresence.showLastSeen && peerPresence.lastSeenAt != null -> {
                                    "Offline · Last seen ${SimpleDateFormat("h:mm a", Locale.US).format(peerPresence.lastSeenAt.toDate())}"
                                }
                                peerPresence != null && peerPresence.showLastSeen -> "Offline"
                                else -> conv.displayHandle(myUid)
                            }
                            val timerSuffix = when (conv.disappearingHours) {
                                24 -> " · 24h"
                                168 -> " · 7d"
                                else -> ""
                            }
                            Text(
                                text = presenceText + timerSuffix,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    peerTyping -> c.accent
                                    peerIsOnline -> SignalGreen
                                    else -> c.textTertiary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (conv.type == "direct") {
                        IconButton(onClick = { viewModel.startCall(conv, "voice") }, modifier = Modifier.testTag("voice_call_button")) {
                            Icon(Icons.Outlined.Call, contentDescription = "Voice Call", tint = c.textPrimary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { viewModel.startCall(conv, "video") }, modifier = Modifier.testTag("video_call_button")) {
                            Icon(Icons.Outlined.Videocam, contentDescription = "Video Call", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        IconButton(
                            onClick = { showGroupInfo = true },
                            modifier = Modifier.testTag("group_members_button")
                        ) {
                            Icon(Icons.Outlined.Groups, contentDescription = "Group info & members", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Options", tint = c.textPrimary)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Search messages") },
                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                onClick = { searchOpen = !searchOpen; showMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Shared media gallery") },
                                leadingIcon = { Icon(Icons.Outlined.PermMedia, null) },
                                onClick = { showMediaGallery = true; showMenu = false }
                            )
                            DropdownMenuItem(
                                text = {
                                    val label = when (conv.disappearingHours) {
                                        24 -> "Disappearing: 24h"
                                        168 -> "Disappearing: 7d"
                                        else -> "Disappearing: Off"
                                    }
                                    Text(label)
                                },
                                leadingIcon = { Icon(Icons.Outlined.Timer, null) },
                                onClick = { showDisappearingDialog = true; showMenu = false }
                            )
                            if (conv.type == "group") {
                                DropdownMenuItem(
                                    text = { Text("Create poll") },
                                    leadingIcon = { Icon(Icons.Outlined.Poll, null) },
                                    onClick = { showCreatePoll = true; showMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Group info & members") },
                                    leadingIcon = { Icon(Icons.Outlined.Groups, null) },
                                    onClick = { showGroupInfo = true; showMenu = false }
                                )
                            } else {
                                val peerUid = conv.peerUid(myUid)
                                val isBlocked = peerUid in (myProfile?.blockedUids ?: emptyList())
                                DropdownMenuItem(
                                    text = { Text(if (isBlocked) "Unblock user" else "Block user") },
                                    leadingIcon = { Icon(Icons.Outlined.Block, null) },
                                    onClick = {
                                        showMenu = false
                                        if (isBlocked) viewModel.unblockUser(peerUid) else viewModel.blockUser(peerUid)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Report user", color = c.accent) },
                                    leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = c.accent) },
                                    onClick = { showReportDialog = true; showMenu = false }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete conversation", color = c.accent) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = c.accent) },
                                onClick = {
                                    showMenu = false
                                    viewModel.deleteConversation(conv.id, onBack)
                                }
                            )
                        }
                    }
                }
                if (searchOpen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search in conversation…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { searchQuery = ""; searchOpen = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close search", tint = c.textSecondary)
                        }
                    }
                }
                if (!conv.pinnedMessageId.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.surfaceHigh)
                            .clickable {
                                val targetIdx = visibleMessages.indexOfFirst { it.id == conv.pinnedMessageId }
                                if (targetIdx >= 0) scope.launch { listState.animateScrollToItem(targetIdx) }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = c.accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = conv.pinnedMessagePreview ?: "Pinned message",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.pinMessage(conv.id, null, null) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Unpin", tint = c.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            }
        }

        // Message List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visibleMessages, key = { it.id }) { msg ->
                val isMine = msg.senderUid == myUid
                val body = decrypted[msg.id] ?: msg.ciphertext
                val cap = decryptedCaps[msg.id]
                val isMissed = msg.messageType == "missed_voice" || msg.messageType == "missed_video"

                if (isMissed) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LinkoCard(
                            backgroundColor = c.accentSoft,
                            borderColor = c.accent.copy(alpha = 0.4f),
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.CallMissed, null, tint = c.accent, modifier = Modifier.size(16.dp))
                                Text(body, style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        if (!isMine && conv.type == "group") {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 18.dp
                            ),
                            color = if (isMine) c.bubbleOutgoing else c.bubbleIncoming,
                            border = if (isMine) null else BorderStroke(1.dp, c.border),
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clickable { selectedMessage = msg }
                                .testTag("message_bubble_${msg.id}")
                        ) {
                            val txtColor = if (isMine) c.bubbleOutgoingText else c.bubbleIncomingText
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                if (!msg.replyToMessageId.isNullOrBlank() && !msg.deleted) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = (if (isMine) Color.Black else c.accent).copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val idx = visibleMessages.indexOfFirst { it.id == msg.replyToMessageId }
                                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                                            }
                                            .padding(bottom = 4.dp)
                                    ) {
                                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(26.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(c.accent)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    msg.replyToSenderName ?: "Message",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = c.accent,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    msg.replyToPreview.orEmpty(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = txtColor.copy(alpha = 0.72f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                if (msg.forwarded && !msg.deleted) {
                                    Text(
                                        "↪ Forwarded",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = txtColor.copy(alpha = 0.65f)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }

                                if (msg.deleted) {
                                    Text(
                                        text = "This message was deleted",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                                        color = txtColor.copy(alpha = 0.55f)
                                    )
                                } else when (msg.messageType) {
                                    "poll" -> {
                                        val totalVotes = msg.pollVotes.values.sumOf { it.size }
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Outlined.Poll, null, tint = c.accent, modifier = Modifier.size(16.dp))
                                                Text(
                                                    msg.pollQuestion ?: body,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = txtColor
                                                )
                                            }
                                            msg.pollOptions.forEachIndexed { optIdx, optText ->
                                                val voters = msg.pollVotes[optIdx.toString()].orEmpty()
                                                val votedByMe = myUid in voters
                                                val frac = if (totalVotes > 0) voters.size.toFloat() / totalVotes.toFloat() else 0f
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background((if (votedByMe) c.accent else txtColor).copy(alpha = 0.1f))
                                                        .border(
                                                            BorderStroke(1.dp, if (votedByMe) c.accent else txtColor.copy(alpha = 0.2f)),
                                                            RoundedCornerShape(10.dp)
                                                        )
                                                        .clickable { viewModel.votePoll(conv.id, msg, optIdx) }
                                                ) {
                                                    if (frac > 0f) {
                                                        Box(
                                                            modifier = Modifier
                                                                .matchParentSize()
                                                                .fillMaxWidth(frac)
                                                                .background((if (votedByMe) c.accent else txtColor).copy(alpha = 0.22f))
                                                        )
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(optText, style = MaterialTheme.typography.bodySmall, color = txtColor, modifier = Modifier.weight(1f))
                                                        Text("${voters.size}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (votedByMe) c.accent else txtColor.copy(alpha = 0.7f))
                                                    }
                                                }
                                            }
                                            Text(
                                                "$totalVotes vote${if (totalVotes == 1) "" else "s"} · tap to vote",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = txtColor.copy(alpha = 0.55f)
                                            )
                                        }
                                    }
                                    "image" -> {
                                        val bmp = remember(msg.mediaBase64) { MediaUtils.decodeBase64ToBitmap(msg.mediaBase64) }
                                        val hasMedia = bmp != null || (msg.mediaChunkCount ?: 0) > 0
                                        if (bmp != null) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .combinedClickable(
                                                        onClick = { viewingPhotoId = msg.id },
                                                        onLongClick = { selectedMessage = msg }
                                                    )
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "Tap to view photo",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 260.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                                IconButton(
                                                    onClick = { viewModel.saveChatPhoto(context, conv.id, msg) },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .testTag("chat_photo_download_${msg.id}")
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(30.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.58f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Download,
                                                            contentDescription = "Download photo",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (!cap.isNullOrBlank()) {
                                                Spacer(Modifier.height(6.dp))
                                                Text(cap, style = MaterialTheme.typography.bodyMedium, color = txtColor)
                                            }
                                        } else if (hasMedia) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .combinedClickable(
                                                        onClick = { viewingPhotoId = msg.id },
                                                        onLongClick = { selectedMessage = msg }
                                                    )
                                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                            ) {
                                                Icon(Icons.Outlined.Image, contentDescription = null, tint = c.accent)
                                                Text(
                                                    msg.mediaName ?: "Photo · Tap to view & download",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = txtColor
                                                )
                                            }
                                        } else {
                                            Text("Photo", color = txtColor)
                                        }
                                    }
                                    "voice" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.clickable {
                                                msg.mediaBase64?.let { b64 ->
                                                    player.toggle(context, msg.id, b64) { playing ->
                                                        playingMsgId = if (playing) msg.id else null
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                if (playingMsgId == msg.id) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                                contentDescription = "Play voice note",
                                                tint = c.accent
                                            )
                                            Column {
                                                Text("Voice note", style = MaterialTheme.typography.titleSmall, color = txtColor)
                                                Text(
                                                    MediaUtils.formatBytes(msg.mediaSizeBytes ?: 0),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = txtColor.copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    }
                                    "file", "video" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.clickable {
                                                if (!msg.mediaBase64.isNullOrBlank() || (msg.mediaChunkCount ?: 0) > 0) {
                                                    viewModel.openMessageMedia(context, conv.id, msg)
                                                }
                                            }
                                        ) {
                                            Icon(
                                                if (msg.messageType == "video") Icons.Outlined.Videocam else Icons.AutoMirrored.Outlined.InsertDriveFile,
                                                null,
                                                tint = c.accent
                                            )
                                            Column {
                                                Text(
                                                    msg.mediaName ?: body,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = txtColor,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${msg.messageType.uppercase()} · ${MediaUtils.formatBytes(msg.mediaSizeBytes ?: 0)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = txtColor.copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = body,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = txtColor,
                                            softWrap = true
                                        )
                                        val firstUrl = remember(body) {
                                            Regex("https?://\\S+").find(body)?.value
                                        }
                                        if (firstUrl != null) {
                                            Spacer(Modifier.height(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = txtColor.copy(alpha = 0.09f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(firstUrl)))
                                                        }.onFailure { viewModel.showToast("Could not open link.") }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(Icons.Outlined.Link, null, tint = c.accent, modifier = Modifier.size(14.dp))
                                                    Text(
                                                        firstUrl.removePrefix("https://").removePrefix("http://").take(40),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = txtColor.copy(alpha = 0.85f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.align(Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (myUid in msg.starredByUids && !msg.deleted) {
                                        Icon(
                                            Icons.Outlined.Star,
                                            contentDescription = "Starred",
                                            tint = Color(0xFFFACC15),
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                    if (msg.edited && !msg.deleted) {
                                        Text(
                                            "edited",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = txtColor.copy(alpha = 0.55f)
                                        )
                                    }
                                    if (msg.encrypted) {
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Encrypted",
                                            tint = if (isMine) c.accent else c.accent,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                    val ts = msg.createdAt?.toDate()?.let {
                                        SimpleDateFormat("h:mm a", Locale.US).format(it)
                                    }.orEmpty()
                                    Text(
                                        text = ts,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = txtColor.copy(alpha = 0.55f)
                                    )
                                    if (isMine) {
                                        val isSeen = msg.readByUids.any { it != myUid }
                                        val isDelivered = isSeen || msg.deliveredByUids.any { it != myUid }
                                        val (tickIcon, tickTint, tickDesc) = when {
                                            msg.createdAt == null -> Triple(
                                                Icons.Outlined.Schedule,
                                                txtColor.copy(alpha = 0.52f),
                                                "Sending"
                                            )
                                            isSeen -> Triple(
                                                Icons.Outlined.DoneAll,
                                                Color(0xFF38BDF8),
                                                "Seen"
                                            )
                                            isDelivered -> Triple(
                                                Icons.Outlined.DoneAll,
                                                txtColor.copy(alpha = 0.72f),
                                                "Delivered"
                                            )
                                            else -> Triple(
                                                Icons.Outlined.Check,
                                                txtColor.copy(alpha = 0.58f),
                                                "Sent"
                                            )
                                        }
                                        Icon(
                                            imageVector = tickIcon,
                                            contentDescription = tickDesc,
                                            tint = tickTint,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Reactions row
                        if (msg.reactions.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(top = 3.dp)
                            ) {
                                msg.reactions.forEach { (emoji, uids) ->
                                    if (uids.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = c.surfaceHigh,
                                            border = BorderStroke(
                                                1.dp,
                                                if (uids.contains(myUid)) c.accent else c.border
                                            ),
                                            modifier = Modifier.clickable { viewModel.toggleReaction(conv.id, msg, emoji) }
                                        ) {
                                            Text(
                                                "$emoji ${uids.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.textPrimary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Bar
        val canSend = conv.type != "group" || !conv.adminsOnly || myUid in conv.adminUids
        Surface(color = c.surface, tonalElevation = 0.dp) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                if (!canSend) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Only group admins can send messages",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                } else {
                    if (replyTarget != null || editingTarget != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.surfaceHigh)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (editingTarget != null) Icons.Outlined.Edit else Icons.AutoMirrored.Outlined.Reply,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (editingTarget != null) "Editing message" else "Replying to ${replyTarget!!.senderName}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.accent
                                )
                                val previewMsg = editingTarget ?: replyTarget!!
                                Text(
                                    decrypted[previewMsg.id] ?: previewMsg.ciphertext,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                replyTarget = null
                                if (editingTarget != null) {
                                    editingTarget = null
                                    input = ""
                                }
                            }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(onClick = { showAttachMenu = true }, modifier = Modifier.testTag("attach_button")) {
                                Icon(Icons.Outlined.Add, contentDescription = "Attach", tint = c.textPrimary)
                            }
                            DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Photo") },
                                    leadingIcon = { Icon(Icons.Outlined.Image, null) },
                                    onClick = {
                                        showAttachMenu = false
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Camera Capture") },
                                    leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                                    onClick = {
                                        showAttachMenu = false
                                        cameraCapture.launch(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Video") },
                                    leadingIcon = { Icon(Icons.Outlined.Videocam, null) },
                                    onClick = {
                                        showAttachMenu = false
                                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Document / File") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null) },
                                    onClick = {
                                        showAttachMenu = false
                                        filePicker.launch(arrayOf("*/*"))
                                    }
                                )
                                if (conv.type == "group") {
                                    DropdownMenuItem(
                                        text = { Text("Poll") },
                                        leadingIcon = { Icon(Icons.Outlined.Poll, null) },
                                        onClick = {
                                            showAttachMenu = false
                                            showCreatePoll = true
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                viewModel.setTyping(conv, it.isNotBlank())
                            },
                            placeholder = {
                                Text(
                                    if (isRecording) "Recording voice note…"
                                    else if (editingTarget != null) "Edit message…"
                                    else if (conv.type == "direct") "Encrypted message…"
                                    else "Message group…",
                                    color = c.textTertiary
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.accent,
                                unfocusedBorderColor = c.border,
                                focusedContainerColor = c.canvas,
                                unfocusedContainerColor = c.canvas,
                                focusedTextColor = c.textPrimary,
                                unfocusedTextColor = c.textPrimary
                            ),
                            modifier = Modifier.weight(1f).testTag("chat_message_input")
                        )

                        Spacer(Modifier.width(4.dp))

                        if (input.isBlank()) {
                            IconButton(
                                onClick = {
                                    if (isRecording) {
                                        isRecording = false
                                        val voice = recorder.stopAndEncode()
                                        if (voice != null) viewModel.sendMediaMessage(conv, "voice", voice, null)
                                        else viewModel.showToast("Voice note was empty or too long.")
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            if (recorder.start()) isRecording = true
                                        } else {
                                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isRecording) c.accent else c.surfaceHigh)
                                    .testTag("voice_record_button")
                            ) {
                                Icon(
                                    if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                    contentDescription = "Voice Note",
                                    tint = if (isRecording) Color.White else c.textPrimary
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val editing = editingTarget
                                    val replying = replyTarget
                                    if (editing != null) {
                                        viewModel.editMessage(conv, editing, input)
                                        editingTarget = null
                                    } else {
                                        val preview = replying?.let { decrypted[it.id] ?: it.ciphertext }
                                        viewModel.sendTextMessage(conv, input, replyToMessage = replying, replyToPreview = preview)
                                        replyTarget = null
                                    }
                                    input = ""
                                    viewModel.setTyping(conv, false)
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .testTag("send_message_button")
                            ) {
                                Icon(
                                    if (editingTarget != null) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Send",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Action Sheet Dialog (Reactions + Reply + Edit + Star + Pin + Forward + Envelope + Unsend + Delete)
    selectedMessage?.let { msg ->
        val isMineMsg = msg.senderUid == myUid
        val isStarred = myUid in msg.starredByUids
        val isPinned = conv.pinnedMessageId == msg.id
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            containerColor = c.surface,
            title = { Text("Message Options", color = c.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!msg.deleted) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            QUICK_REACTIONS.forEach { emoji ->
                                Text(
                                    text = emoji,
                                    fontSize = 24.sp,
                                    modifier = Modifier
                                        .clickable {
                                            viewModel.toggleReaction(conv.id, msg, emoji)
                                            selectedMessage = null
                                        }
                                        .padding(4.dp)
                                )
                            }
                        }
                        DotMatrixDivider()
                        TextButton(
                            onClick = { replyTarget = msg; editingTarget = null; selectedMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Reply, null, tint = c.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Reply", color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                        if (msg.messageType == "image" && (!msg.mediaBase64.isNullOrBlank() || (msg.mediaChunkCount ?: 0) > 0)) {
                            TextButton(
                                onClick = {
                                    viewingPhotoId = msg.id
                                    selectedMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Image, null, tint = c.textPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("View photo", color = c.textPrimary, modifier = Modifier.weight(1f))
                            }
                            TextButton(
                                onClick = {
                                    viewModel.saveChatPhoto(context, conv.id, msg)
                                    selectedMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Download, null, tint = c.textPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("Save photo to gallery", color = c.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                        if (isMineMsg && msg.messageType == "text") {
                            TextButton(
                                onClick = {
                                    editingTarget = msg
                                    replyTarget = null
                                    input = decrypted[msg.id] ?: msg.ciphertext
                                    selectedMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Edit, null, tint = c.textPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("Edit message", color = c.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                        TextButton(
                            onClick = { viewModel.toggleStarMessage(conv.id, msg); selectedMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(if (isStarred) Icons.Outlined.Star else Icons.Outlined.StarBorder, null, tint = c.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isStarred) "Unstar message" else "Star message", color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                        TextButton(
                            onClick = {
                                if (isPinned) viewModel.pinMessage(conv.id, null, null)
                                else viewModel.pinMessage(conv.id, msg.id, decrypted[msg.id] ?: msg.ciphertext)
                                selectedMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.PushPin, null, tint = c.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isPinned) "Unpin message" else "Pin message", color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                        TextButton(
                            onClick = { envelopeMessage = msg; selectedMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Info, null, tint = c.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Inspect Envelope (TTL / Encryption)", color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                        TextButton(
                            onClick = { forwardMessage = msg; selectedMessage = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Forward, null, tint = c.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Forward message", color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                        if (isMineMsg) {
                            TextButton(
                                onClick = {
                                    viewModel.unsendMessage(conv.id, msg)
                                    selectedMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Undo, null, tint = c.accent)
                                Spacer(Modifier.width(8.dp))
                                Text("Unsend for everyone", color = c.accent, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.deleteMessage(conv.id, msg.id)
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = c.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Remove message", color = c.accent, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessage = null }) { Text("Close", color = c.textSecondary) }
            }
        )
    }

    // Message Envelope Inspector
    envelopeMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { envelopeMessage = null },
            containerColor = c.surface,
            title = {
                Column {
                    LinkoEyebrow(text = "Packet Inspector")
                    Text("Message Envelope", color = c.textPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val othersCount = (conv.memberUids.size - 1).coerceAtLeast(1)
                    val deliveredCount = msg.deliveredByUids.count { it != msg.senderUid }
                    val seenCount = msg.readByUids.count { it != msg.senderUid }
                    val statusText = when {
                        msg.createdAt == null -> "Sending…"
                        seenCount > 0 && conv.type == "group" -> "Seen ($seenCount/$othersCount) · Delivered ($deliveredCount/$othersCount)"
                        seenCount > 0 -> "Seen (blue double tick)"
                        deliveredCount > 0 && conv.type == "group" -> "Delivered ($deliveredCount/$othersCount)"
                        deliveredCount > 0 -> "Delivered (double tick)"
                        else -> "Sent (single tick)"
                    }
                    EnvelopeRow("Status", statusText)
                    EnvelopeRow("Encryption", if (msg.encrypted) "ECDH-P256-AES-GCM-256" else "Group / Plain")
                    EnvelopeRow("TTL", "${msg.ttl} hops")
                    EnvelopeRow("Hop Count", "${msg.hopCount}")
                    EnvelopeRow("Transport", msg.transport.uppercase())
                    EnvelopeRow("Size", MediaUtils.formatBytes((msg.mediaSizeBytes ?: 0) + msg.ciphertext.length))
                    EnvelopeRow("Message ID", msg.id.take(16))
                }
            },
            confirmButton = {
                Button(
                    onClick = { envelopeMessage = null },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) { Text("Done") }
            }
        )
    }

    // Forward Message Dialog
    forwardMessage?.let { msg ->
        val otherConvs = conversations.filter { it.id != conv.id }
        AlertDialog(
            onDismissRequest = { forwardMessage = null },
            containerColor = c.surface,
            title = { Text("Forward to…", color = c.textPrimary) },
            text = {
                if (otherConvs.isEmpty()) {
                    Text("No other conversations available.", color = c.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        otherConvs.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    val plain = decrypted[msg.id] ?: msg.ciphertext
                                    val media = msg.mediaBase64?.let {
                                        CompressedMedia(
                                            base64 = it,
                                            mimeType = msg.mediaMime ?: "application/octet-stream",
                                            fileName = msg.mediaName ?: "file",
                                            sizeBytes = msg.mediaSizeBytes ?: 0
                                        )
                                    }
                                    viewModel.forwardMessage(target, plain, msg.messageType, media)
                                    forwardMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(target.displayTitle(myUid), color = c.textPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardMessage = null }) { Text("Cancel", color = c.textSecondary) }
            }
        )
    }

    if (showGroupInfo) {
        GroupInfoDialog(
            conv = conv,
            viewModel = viewModel,
            onDismiss = { showGroupInfo = false },
            onLeft = { showGroupInfo = false; onBack() }
        )
    }

    if (showCreatePoll) {
        CreatePollDialog(
            onDismiss = { showCreatePoll = false },
            onSendPoll = { q, opts -> viewModel.sendPoll(conv, q, opts) }
        )
    }

    if (showMediaGallery) {
        SharedMediaGalleryDialog(
            messages = visibleMessages,
            onDismiss = { showMediaGallery = false },
            onOpenMedia = { msg ->
                if (msg.messageType == "image") {
                    viewingPhotoId = msg.id
                } else {
                    viewModel.openMessageMedia(context, conv.id, msg)
                }
            }
        )
    }

    viewingPhotoId?.let { targetPhotoId ->
        ChatPhotoViewerDialog(
            photos = photoMessages,
            initialPhotoId = targetPhotoId,
            decryptedCaptions = decryptedCaps,
            memberNames = conv.memberNames,
            myUid = myUid,
            onLoadBitmap = { msg -> viewModel.loadChatPhotoBitmap(context, conv.id, msg) },
            onDownload = { msg, done -> viewModel.saveChatPhoto(context, conv.id, msg, done) },
            onShare = { msg -> viewModel.shareChatPhoto(context, conv.id, msg) },
            onDismiss = { viewingPhotoId = null }
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            containerColor = c.surface,
            title = { Text("Disappearing Messages", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off (keep messages)", 24 to "24 hours", 168 to "7 days").forEach { (hrs, label) ->
                        val active = conv.disappearingHours == hrs
                        OutlinedButton(
                            onClick = {
                                viewModel.setDisappearingHours(conv.id, hrs)
                                showDisappearingDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, if (active) c.accent else c.border)
                        ) {
                            Text(label, color = if (active) c.accent else c.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingDialog = false }) { Text("Close", color = c.textSecondary) }
            }
        )
    }

    if (showReportDialog && conv.type == "direct") {
        ReportUserDialog(
            targetName = conv.displayTitle(myUid),
            onDismiss = { showReportDialog = false },
            onSubmit = { reason -> viewModel.reportUser(conv.peerUid(myUid), reason) }
        )
    }
}

@Composable
private fun EnvelopeRow(label: String, value: String) {
    val c = LinkoThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
        Text(value, style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
    }
}

@Composable
private fun GroupInfoDialog(
    conv: Conversation,
    viewModel: LinkoViewModel,
    onDismiss: () -> Unit,
    onLeft: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val peerPresenceMap by viewModel.peerPresence.collectAsState()
    var name by remember { mutableStateOf(conv.title) }
    var desc by remember { mutableStateOf(conv.description) }
    var color by remember { mutableStateOf(conv.accentColor) }
    var pendingAvatarBase64 by remember { mutableStateOf<String?>(null) }
    var removeAvatar by remember { mutableStateOf(false) }
    var addQuery by remember { mutableStateOf("") }
    var inviteCodeToShow by remember { mutableStateOf<String?>(null) }
    val isCurrentAdmin = viewModel.uid in conv.adminUids

    LaunchedEffect(conv.memberUids) {
        conv.memberUids.forEach { mUid ->
            viewModel.ensureUserAvatar(mUid)
            viewModel.ensureObservingPresence(mUid)
        }
    }

    val groupPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 1080, quality = 88, maxBytes = 520_000)
                }
                if (compressed != null) {
                    pendingAvatarBase64 = compressed.base64
                    removeAvatar = false
                } else {
                    viewModel.showToast("Could not load selected image.")
                }
            }
        }
    }

    val displayedAvatar = when {
        removeAvatar -> null
        pendingAvatarBase64 != null -> pendingAvatarBase64
        else -> conv.avatarBase64
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Group Info & Members", color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LinkoAvatar(
                        displayName = name.ifBlank { conv.title },
                        colorHex = color,
                        size = 58.dp,
                        avatarBase64 = displayedAvatar,
                        badgeIcon = Icons.Outlined.Groups,
                        modifier = Modifier
                            .clickable {
                                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("group_info_avatar_button")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (displayedAvatar == null) "Add Photo" else "Change Photo")
                        }
                        if (displayedAvatar != null) {
                            TextButton(
                                onClick = {
                                    pendingAvatarBase64 = null
                                    removeAvatar = true
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Remove photo", color = c.accent, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Group Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(200) },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LinkoAvatarColors.take(7).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(BorderStroke(if (hex == color) 2.dp else 0.dp, c.textPrimary), CircleShape)
                                .clickable { color = hex }
                        )
                    }
                }
                DotMatrixDivider()
                Text(
                    "Members (${conv.memberUids.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    conv.memberUids.forEach { mUid ->
                        val mName = conv.memberNames[mUid]?.ifBlank { null } ?: mUid.take(8)
                        val mHandle = conv.memberHandles[mUid].orEmpty()
                        val mColor = conv.memberColors[mUid] ?: conv.accentColor
                        val isAdmin = mUid in conv.adminUids
                        val isSelf = mUid == viewModel.uid
                        val mPresence = peerPresenceMap[mUid]
                        val mOnline = isSelf || mPresence?.isCurrentlyOnline() == true
                        val mShowDot = isSelf || mPresence?.showLastSeen != false
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceHigh)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box {
                                LinkoAvatar(
                                    displayName = mName,
                                    colorHex = mColor,
                                    size = 36.dp,
                                    avatarBase64 = userAvatars[mUid]
                                )
                                if (mShowDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(if (mOnline) SignalGreen else c.textTertiary)
                                            .border(1.5.dp, c.surfaceHigh, CircleShape)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isSelf) "$mName (You)" else mName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isAdmin) {
                                        Surface(
                                            color = c.accentSoft,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                "Admin",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                color = c.accent,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                val mStatusLine = when {
                                    mOnline -> "Online"
                                    mPresence != null && !mPresence.showLastSeen -> if (mHandle.isNotBlank()) "@$mHandle" else "Status hidden"
                                    mPresence?.lastSeenAt != null -> "Offline · ${SimpleDateFormat("h:mm a", Locale.US).format(mPresence.lastSeenAt.toDate())}"
                                    else -> "Offline"
                                }
                                Text(
                                    text = mStatusLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mOnline) SignalGreen else c.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!isSelf) {
                                TextButton(
                                    onClick = { viewModel.removeGroupMember(conv, mUid) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Remove", color = c.accent, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = addQuery,
                        onValueChange = { addQuery = it },
                        placeholder = { Text("@handle / LNK ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (addQuery.isNotBlank()) {
                            viewModel.addGroupMember(conv, addQuery)
                            addQuery = ""
                        }
                    }) { Text("Add") }
                }
                DotMatrixDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Admins Only", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text("Only admins can send messages", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Switch(
                        checked = conv.adminsOnly,
                        enabled = isCurrentAdmin,
                        onCheckedChange = { viewModel.setGroupAdminsOnly(conv.id, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent),
                        modifier = Modifier.testTag("group_admins_only_toggle")
                    )
                }
                OutlinedButton(
                    onClick = {
                        viewModel.createOrGetGroupInvite(conv) { res ->
                            res.onSuccess { code -> inviteCodeToShow = code }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("group_invite_qr_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.QrCode2, null, modifier = Modifier.size(18.dp), tint = c.accent)
                    Spacer(Modifier.width(8.dp))
                    Text("Invite Code & QR")
                }
                TextButton(
                    onClick = {
                        viewModel.removeGroupMember(conv, viewModel.uid, leave = true)
                        onLeft()
                    }
                ) {
                    Text("Leave Group", color = c.accent)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.updateGroupInfo(
                        convId = conv.id,
                        name = name,
                        desc = desc,
                        color = color,
                        avatarBase64 = pendingAvatarBase64,
                        removeAvatar = removeAvatar
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) }
        }
    )

    inviteCodeToShow?.let { code ->
        GroupInviteDialog(
            groupTitle = conv.title.ifBlank { "Group" },
            inviteCode = code,
            onDismiss = { inviteCodeToShow = null },
            onToast = { viewModel.showToast(it) }
        )
    }
}
