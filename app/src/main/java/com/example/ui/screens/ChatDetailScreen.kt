package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.rotate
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
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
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
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.example.ui.components.ContactNoteDialog
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.FullEmojiPickerDialog
import com.example.ui.components.FunToolsDialog
import com.example.ui.components.GroupInviteDialog
import com.example.ui.components.LINKO_WALLPAPERS
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.ReactionDetailsDialog
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.SharedMediaGalleryDialog
import com.example.ui.components.StatusImageCropDialog
import com.example.ui.components.WallpaperPickerDialog
import com.example.ui.components.wallpaperBrush
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.parseHexColor
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import com.example.ui.components.ChatSummaryDialog
import com.example.ui.components.SmartReplyChipStrip
import com.example.ui.components.parseWallpaperOverride
import java.io.File
import kotlin.math.roundToInt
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
    val chatWallpaper by viewModel.chatWallpaper.collectAsState()
    val chatWallpaperOverrides by viewModel.chatWallpaperOverrides.collectAsState()
    val globalWallpaperPhotoPath by viewModel.globalWallpaperPhotoPath.collectAsState()
    val globalWallpaperDim by viewModel.globalWallpaperDim.collectAsState()
    val aiHelpersEnabled by viewModel.aiHelpersEnabled.collectAsState()
    val smartReplyState by viewModel.smartReplyState.collectAsState()
    val chatSummaryState by viewModel.chatSummaryState.collectAsState()
    val observedGroupRoom by viewModel.observedGroupRoom.collectAsState()
    val openedViewOnceIds by viewModel.openedViewOnceIds.collectAsState()
    val contactNicknames by viewModel.contactNicknames.collectAsState()
    val contactNotes by viewModel.contactNotes.collectAsState()
    val savedEvents by viewModel.events.collectAsState()
    val allScheduled by viewModel.scheduledMessages.collectAsState()

    var input by remember(conversationId) { mutableStateOf(viewModel.getDraft(conversationId)) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(0) } // 0=All, 1=Photos, 2=Files, 3=Links, 4=Starred
    var currentSearchMatchPos by remember { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var attachTab by remember { mutableIntStateOf(0) } // 0 = Basics, 1 = More
    BackHandler(enabled = showAttachMenu) {
        if (attachTab == 1) attachTab = 0 else showAttachMenu = false
    }
    var showGroupInfo by remember { mutableStateOf(false) }
    var showCreatePoll by remember { mutableStateOf(false) }
    var showMediaGallery by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showChatSummary by remember { mutableStateOf(false) }
    var showContactNote by remember { mutableStateOf(false) }
    var showContactRingtone by remember { mutableStateOf(false) }
    var showFunTools by remember { mutableStateOf(false) }
    var showScheduleMsgDialog by remember { mutableStateOf(false) }
    var showPickEventDialog by remember { mutableStateOf(false) }
    var showCreateEventForChat by remember { mutableStateOf(false) }
    var emojiPickerTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var reactionDetailsTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingPhotoViewOnce by remember { mutableStateOf(false) }
    var voiceSpeed by remember { mutableStateOf(1.0f) }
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
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    LaunchedEffect(conv?.id, conv?.type) {
        viewModel.observeConversationGroupRoom(conv)
    }
    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
            viewModel.clearSmartReplies()
            conv?.let { viewModel.setTyping(it, false) }
        }
    }

    val listState = rememberLazyListState()
    val visibleMessages = remember(messages, searchFilter, myUid, decrypted) {
        val now = System.currentTimeMillis()
        val active = messages.filter { !it.isExpired(now) }
        when (searchFilter) {
            1 -> active.filter { !it.deleted && it.messageType == "image" }
            2 -> active.filter { !it.deleted && (it.messageType == "file" || it.messageType == "video") }
            3 -> active.filter {
                !it.deleted && it.messageType == "text" && (decrypted[it.id] ?: it.ciphertext).contains("http", ignoreCase = true)
            }
            4 -> active.filter { !it.deleted && myUid in it.starredByUids }
            else -> active
        }
    }
    val searchMatchIndices = remember(visibleMessages, decrypted, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) emptyList()
        else visibleMessages.mapIndexedNotNull { index, msg ->
            if (!msg.deleted && (decrypted[msg.id] ?: msg.ciphertext).lowercase().contains(q)) index else null
        }
    }
    val focusedSearchMsgId = searchMatchIndices.getOrNull(currentSearchMatchPos)?.let {
        visibleMessages.getOrNull(it)?.id
    }
    LaunchedEffect(searchQuery, searchMatchIndices.size) {
        if (searchMatchIndices.isNotEmpty()) {
            currentSearchMatchPos = searchMatchIndices.lastIndex
            listState.animateScrollToItem(searchMatchIndices[currentSearchMatchPos])
        } else {
            currentSearchMatchPos = 0
        }
    }
    val photoMessages = remember(visibleMessages, openedViewOnceIds, myUid, viewingPhotoId) {
        visibleMessages.filter {
            val isViewOnce = it.mediaName?.startsWith("viewonce_") == true
            val blockedByViewOnce = isViewOnce && it.senderUid != myUid && it.id in openedViewOnceIds && it.id != viewingPhotoId
            !it.deleted && it.messageType == "image" && !blockedByViewOnce &&
                (!it.mediaBase64.isNullOrBlank() || (it.mediaChunkCount ?: 0) > 0)
        }
    }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty() && searchQuery.isBlank() && searchFilter == 0) {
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
    val sendLocationNow: () -> Unit = {
        val targetConv = conv
        if (targetConv != null) {
            val loc = getBestLastKnownLocation(context)
            if (loc != null) {
                val lat = String.format(Locale.US, "%.6f", loc.latitude)
                val lng = String.format(Locale.US, "%.6f", loc.longitude)
                viewModel.sendTextMessage(targetConv, "📍 Location: https://maps.google.com/?q=$lat,$lng")
            } else {
                viewModel.showToast("Could not get location. Ensure GPS/Location is turned on.")
            }
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val fine = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) sendLocationNow()
        else viewModel.showToast("Location permission required to share your pin.")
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
            title = if (pendingPhotoViewOnce) "Crop View-Once Photo" else "Crop Photo",
            confirmLabel = if (pendingPhotoViewOnce) "Send View-Once" else "Send Photo",
            defaultToOriginal = true,
            onCancel = {
                pendingCropBitmap = null
                pendingPhotoViewOnce = false
            },
            onCropped = { croppedBmp ->
                val targetConv = conv
                val isViewOnce = pendingPhotoViewOnce
                val rawName = pendingCropFileName.ifBlank { "photo.jpg" }
                val fileName = if (isViewOnce && !rawName.startsWith("viewonce_")) "viewonce_$rawName" else rawName
                val caption = if (isViewOnce) null else input.ifBlank { null }
                if (!isViewOnce) {
                    input = ""
                    viewModel.clearDraft(targetConv.id)
                }
                pendingCropBitmap = null
                pendingPhotoViewOnce = false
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
                    val headerPeerUid = if (conv.type == "direct") conv.peerUid(myUid) else ""
                    val headerAvatar = if (conv.type == "group") conv.avatarBase64 else userAvatars[headerPeerUid]
                    val localNickname = if (conv.type == "direct") contactNicknames[headerPeerUid].orEmpty() else ""
                    val localPrivateNote = if (conv.type == "direct") contactNotes[headerPeerUid].orEmpty() else ""
                    val headerTitle = localNickname.ifBlank { conv.displayTitle(myUid) }
                    LinkoAvatar(
                        displayName = headerTitle,
                        colorHex = conv.displayColor(myUid),
                        size = 40.dp,
                        avatarBase64 = headerAvatar,
                        badgeIcon = if (conv.type == "group") Icons.Outlined.Groups else null,
                        modifier = Modifier.clickable {
                            if (conv.type == "group") showGroupInfo = true
                            else showContactNote = true
                        }
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (conv.type == "group") showGroupInfo = true
                                else showContactNote = true
                            }
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val peerPresence = if (conv.type == "direct") peerPresenceMap[headerPeerUid] else null
                            val peerIsOnline = peerPresence?.isCurrentlyOnline() == true
                            val presenceText = when {
                                peerTyping -> "typing…"
                                conv.type == "group" -> "${conv.memberUids.size} members"
                                peerIsOnline -> "Online"
                                peerPresence != null && peerPresence.showLastSeen && peerPresence.lastSeenAt != null -> {
                                    "Last seen ${SimpleDateFormat("h:mm a", Locale.US).format(peerPresence.lastSeenAt.toDate())}"
                                }
                                peerPresence != null && peerPresence.showLastSeen -> "Offline"
                                else -> conv.displayHandle(myUid)
                            }
                            val timerSuffix = when (conv.disappearingHours) {
                                24 -> " · 24h"
                                168 -> " · 7d"
                                else -> ""
                            }
                            val noteSuffix = if (localPrivateNote.isNotBlank()) " · Note" else ""
                            Text(
                                text = presenceText + timerSuffix + noteSuffix,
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
                            onClick = { viewModel.startOrJoinGroupCall(conv, "voice") },
                            modifier = Modifier.testTag("group_voice_call_button")
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = "Group voice room", tint = c.textPrimary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { viewModel.startOrJoinGroupCall(conv, "video") },
                            modifier = Modifier.testTag("group_video_call_button")
                        ) {
                            Icon(Icons.Outlined.Videocam, contentDescription = "Group video room", tint = c.textPrimary, modifier = Modifier.size(22.dp))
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
                            if (aiHelpersEnabled) {
                                DropdownMenuItem(
                                    text = { Text("Summarize chat") },
                                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, tint = c.accent) },
                                    onClick = {
                                        showMenu = false
                                        showChatSummary = true
                                        viewModel.requestChatSummary(conv)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Shared media gallery") },
                                leadingIcon = { Icon(Icons.Outlined.PermMedia, null) },
                                onClick = { showMediaGallery = true; showMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Chat wallpaper") },
                                leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                                onClick = { showWallpaperPicker = true; showMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Export chat (.txt)") },
                                leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.exportConversationTranscript(context, conv, visibleMessages, decrypted)
                                }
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
                                    text = { Text("Nickname & note") },
                                    leadingIcon = { Icon(Icons.Outlined.EditNote, null) },
                                    onClick = { showContactNote = true; showMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Custom ringtone") },
                                    leadingIcon = { Icon(Icons.Outlined.NotificationsActive, null) },
                                    onClick = { showContactRingtone = true; showMenu = false }
                                )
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
                // Live Group Call Room Banner
                val liveRoom = observedGroupRoom
                if (conv.type == "group" && liveRoom != null && liveRoom.status == "active") {
                    Surface(
                        color = SignalGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.startOrJoinGroupCall(conv, liveRoom.callType) }
                            .testTag("live_group_room_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(SignalGreen)
                            )
                            Text(
                                text = "Live ${liveRoom.callType} room · ${liveRoom.participantUids.size}/6 joined",
                                style = MaterialTheme.typography.labelLarge,
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SignalGreen
                            ) {
                                Text(
                                    text = "Join",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
                if (searchOpen) {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                modifier = Modifier.weight(1f).testTag("chat_search_input")
                            )
                            if (searchQuery.isNotBlank()) {
                                val countLabel = if (searchMatchIndices.isEmpty()) "0"
                                else "${currentSearchMatchPos + 1}/${searchMatchIndices.size}"
                                Text(
                                    text = countLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (searchMatchIndices.isEmpty()) c.accent else c.textSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = {
                                        if (searchMatchIndices.isNotEmpty()) {
                                            currentSearchMatchPos = (currentSearchMatchPos - 1 + searchMatchIndices.size) % searchMatchIndices.size
                                            scope.launch { listState.animateScrollToItem(searchMatchIndices[currentSearchMatchPos]) }
                                        }
                                    },
                                    enabled = searchMatchIndices.isNotEmpty(),
                                    modifier = Modifier.testTag("search_prev_match")
                                ) {
                                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match", tint = c.textPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        if (searchMatchIndices.isNotEmpty()) {
                                            currentSearchMatchPos = (currentSearchMatchPos + 1) % searchMatchIndices.size
                                            scope.launch { listState.animateScrollToItem(searchMatchIndices[currentSearchMatchPos]) }
                                        }
                                    },
                                    enabled = searchMatchIndices.isNotEmpty(),
                                    modifier = Modifier.testTag("search_next_match")
                                ) {
                                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match", tint = c.textPrimary)
                                }
                            }
                            IconButton(onClick = { searchQuery = ""; searchFilter = 0; currentSearchMatchPos = 0; searchOpen = false }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close search", tint = c.textSecondary)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "All", 1 to "Photos", 2 to "Files", 3 to "Links", 4 to "Starred").forEach { (id, label) ->
                                FilterChip(
                                    selected = searchFilter == id,
                                    onClick = { searchFilter = id },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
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

        // Message List with Per-Chat Photo Wallpaper or Geometric Nothing Presets
        val wpOverride = remember(chatWallpaperOverrides, conv.id) {
            parseWallpaperOverride(chatWallpaperOverrides[conv.id])
        }
        val effectivePresetId = wpOverride?.presetId?.ifBlank { chatWallpaper } ?: chatWallpaper
        val effectivePhotoPath = if (wpOverride != null) wpOverride.photoPath else globalWallpaperPhotoPath
        val effectiveDimAlpha = (if (wpOverride != null) wpOverride.dimAlpha else globalWallpaperDim).coerceIn(0.25f, 0.90f)
        val wallpaperPhotoBitmap = remember(effectivePhotoPath) {
            if (effectivePhotoPath.isNotBlank() && File(effectivePhotoPath).exists()) {
                runCatching { BitmapFactory.decodeFile(effectivePhotoPath) }.getOrNull()
            } else null
        }
        val activePreset = remember(effectivePresetId) {
            LINKO_WALLPAPERS.firstOrNull { it.id == effectivePresetId } ?: LINKO_WALLPAPERS.first()
        }
        val bgBrush = remember(effectivePresetId, c.isDark, c.canvas) {
            wallpaperBrush(effectivePresetId, c.isDark, c.canvas)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(bgBrush)
        ) {
            if (wallpaperPhotoBitmap != null) {
                Image(
                    bitmap = wallpaperPhotoBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveDimAlpha))
                )
            } else if (activePreset.pattern == "dots") {
                val dotColor = if (c.isDark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.045f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 22.dp.toPx()
                    var y = step / 2f
                    while (y < size.height) {
                        var x = step / 2f
                        while (x < size.width) {
                            drawCircle(color = dotColor, radius = 1.2.dp.toPx(), center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
            } else if (activePreset.pattern == "rings") {
                val ringColor = if (c.isDark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.045f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val origin = Offset(size.width * 0.5f, size.height * 0.35f)
                    val step = 52.dp.toPx()
                    var r = step
                    val maxR = maxOf(size.width, size.height) * 1.15f
                    while (r < maxR) {
                        drawCircle(color = ringColor, radius = r, center = origin, style = Stroke(width = 1.dp.toPx()))
                        r += step
                    }
                }
            } else if (activePreset.pattern == "lines") {
                val lineColor = if (c.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 28.dp.toPx()
                    var x = -size.height
                    while (x < size.width + size.height) {
                        drawLine(
                            color = lineColor,
                            start = Offset(x, 0f),
                            end = Offset(x + size.height, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        x += step
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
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
                    val swipeThresholdPx = with(density) { 56.dp.toPx() }
                    val swipeMaxPx = with(density) { 76.dp.toPx() }
                    val dragOffsetX = remember(msg.id) { Animatable(0f) }
                    var hapticFired by remember(msg.id) { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!msg.deleted) {
                                    Modifier.pointerInput(msg.id) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { hapticFired = false },
                                            onHorizontalDrag = { change, dragAmount ->
                                                val next = (dragOffsetX.value + dragAmount).coerceIn(0f, swipeMaxPx)
                                                if (next > 0f) {
                                                    change.consume()
                                                    scope.launch { dragOffsetX.snapTo(next) }
                                                    if (!hapticFired && next >= swipeThresholdPx) {
                                                        hapticFired = true
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                if (dragOffsetX.value >= swipeThresholdPx) {
                                                    replyTarget = msg
                                                }
                                                scope.launch {
                                                    dragOffsetX.animateTo(0f, animationSpec = spring())
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch {
                                                    dragOffsetX.animateTo(0f, animationSpec = spring())
                                                }
                                            }
                                        )
                                    }
                                } else Modifier
                            )
                    ) {
                        if (dragOffsetX.value > 6f) {
                            val progress = (dragOffsetX.value / swipeThresholdPx).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 6.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(c.accent.copy(alpha = 0.22f * progress)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Reply,
                                    contentDescription = "Swipe to reply",
                                    tint = c.accent.copy(alpha = progress),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset(dragOffsetX.value.roundToInt(), 0) },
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
                                        val isViewOnce = msg.mediaName?.startsWith("viewonce_") == true
                                        val alreadyOpened = isViewOnce && !isMine && msg.id in openedViewOnceIds
                                        val bmp = remember(msg.mediaBase64, isViewOnce) {
                                            if (isViewOnce) null else MediaUtils.decodeBase64ToBitmap(msg.mediaBase64)
                                        }
                                        val hasMedia = bmp != null || !msg.mediaBase64.isNullOrBlank() || (msg.mediaChunkCount ?: 0) > 0
                                        if (isViewOnce) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = txtColor.copy(alpha = if (alreadyOpened) 0.06f else 0.14f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(enabled = !alreadyOpened && hasMedia) {
                                                        viewingPhotoId = msg.id
                                                    }
                                                    .testTag("view_once_photo_${msg.id}")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (alreadyOpened) Icons.Outlined.VisibilityOff else Icons.Outlined.Image,
                                                        contentDescription = null,
                                                        tint = if (alreadyOpened) txtColor.copy(alpha = 0.5f) else c.accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = when {
                                                            alreadyOpened -> "Opened · View-once photo"
                                                            isMine -> "View-once photo sent"
                                                            else -> "View-once photo · Tap to view"
                                                        },
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = if (alreadyOpened) txtColor.copy(alpha = 0.55f) else txtColor
                                                    )
                                                }
                                            }
                                        } else if (bmp != null) {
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
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.clickable {
                                                    msg.mediaBase64?.let { b64 ->
                                                        player.toggle(context, msg.id, b64, speed = voiceSpeed) { playing ->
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
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = txtColor.copy(alpha = 0.14f),
                                                modifier = Modifier
                                                    .clickable {
                                                        voiceSpeed = when (voiceSpeed) {
                                                            1.0f -> 1.5f
                                                            1.5f -> 2.0f
                                                            else -> 1.0f
                                                        }
                                                        player.setSpeed(voiceSpeed)
                                                    }
                                                    .testTag("voice_speed_${msg.id}")
                                            ) {
                                                val label = when (voiceSpeed) {
                                                    1.5f -> "1.5x"
                                                    2.0f -> "2x"
                                                    else -> "1x"
                                                }
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = c.accent,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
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
                                        val inviteEvent = remember(body) {
                                            com.example.schedule.LinkoEventCodec.parseInviteMessage(body)
                                        }
                                        if (inviteEvent != null) {
                                            val alreadySaved = savedEvents.any {
                                                it.title == inviteEvent.title && it.dateTimeMs == inviteEvent.dateTimeMs
                                            }
                                            com.example.ui.components.EventInviteBubbleCard(
                                                event = inviteEvent,
                                                isMine = isMine,
                                                alreadySaved = alreadySaved,
                                                onSaveEvent = { viewModel.saveEvent(inviteEvent) }
                                            )
                                        } else {
                                        val mapUrl = remember(body) {
                                            Regex("https://maps\\.google\\.com/\\?q=\\S+").find(body)?.value
                                        }
                                        val mentionColor = if (isMine && c.isDark) c.accent else c.accent
                                        val isFocusedMatch = focusedSearchMsgId == msg.id
                                        val highlightBg = c.accent.copy(alpha = if (isFocusedMatch) 0.6f else 0.28f)
                                        val annotated = remember(body, mentionColor, searchQuery, highlightBg) {
                                            buildAnnotatedString {
                                                append(body)
                                                Regex("@[a-zA-Z0-9_]{2,24}").findAll(body).forEach { m ->
                                                    addStyle(
                                                        SpanStyle(color = mentionColor, fontWeight = FontWeight.SemiBold),
                                                        m.range.first,
                                                        m.range.last + 1
                                                    )
                                                }
                                                val q = searchQuery.trim()
                                                if (q.isNotBlank()) {
                                                    val lowerBody = body.lowercase()
                                                    val lowerQ = q.lowercase()
                                                    var startIdx = 0
                                                    while (startIdx < lowerBody.length) {
                                                        val found = lowerBody.indexOf(lowerQ, startIdx)
                                                        if (found < 0) break
                                                        addStyle(
                                                            SpanStyle(
                                                                background = highlightBg,
                                                                color = Color.White,
                                                                fontWeight = FontWeight.SemiBold
                                                            ),
                                                            found,
                                                            found + lowerQ.length
                                                        )
                                                        startIdx = found + lowerQ.length
                                                    }
                                                }
                                            }
                                        }
                                        if (mapUrl != null) {
                                            val coords = mapUrl.substringAfter("?q=").take(32)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = txtColor.copy(alpha = 0.1f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl)))
                                                        }.onFailure { viewModel.showToast("Could not open Maps.") }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(c.accent),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Outlined.LocationOn, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text("Shared Location", style = MaterialTheme.typography.titleSmall, color = txtColor)
                                                        Text(coords, style = MaterialTheme.typography.labelSmall, color = txtColor.copy(alpha = 0.72f))
                                                        Text("Tap to open in Maps", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                                    }
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = annotated,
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
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = txtColor.copy(alpha = 0.55f)
                                        )
                                    }
                                    val ts = msg.createdAt?.toDate()?.let {
                                        SimpleDateFormat("h:mm a", Locale.US).format(it)
                                    }.orEmpty()
                                    Text(
                                        text = ts,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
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
                                            modifier = Modifier.combinedClickable(
                                                onClick = { viewModel.toggleReaction(conv.id, msg, emoji) },
                                                onLongClick = { reactionDetailsTarget = msg }
                                            )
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
                    val convPendingScheduled = remember(allScheduled, conv.id) {
                        allScheduled.filter {
                            it.conversationId == conv.id && it.status == com.example.schedule.ScheduledMessage.STATUS_PENDING
                        }
                    }
                    if (convPendingScheduled.isNotEmpty()) {
                        val nextMsg = convPendingScheduled.minByOrNull { it.scheduledAtMs }
                        if (nextMsg != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.accentSoft)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Schedule, null, tint = c.accent, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${convPendingScheduled.size} scheduled · next ${com.example.schedule.ScheduleTimeUtils.formatDateTime(nextMsg.scheduledAtMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.sendScheduledNow(nextMsg) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Send now", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                }
                            }
                        }
                    }
                    if (aiHelpersEnabled) {
                        SmartReplyChipStrip(
                            state = smartReplyState,
                            onPickReply = { suggestion ->
                                input = suggestion
                                viewModel.setDraft(conv.id, suggestion)
                                viewModel.clearSmartReplies()
                            },
                            onRetry = { viewModel.requestSmartReplies(conv) },
                            onDismiss = { viewModel.clearSmartReplies() }
                        )
                    }
                    AnimatedVisibility(
                        visible = showAttachMenu,
                        enter = expandVertically(animationSpec = spring(stiffness = 500f)) + fadeIn(),
                        exit = shrinkVertically(animationSpec = spring(stiffness = 500f)) + fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("attach_tray"),
                            shape = RoundedCornerShape(20.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            if (attachTab == 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AttachTrayTile(
                                        icon = Icons.Outlined.Image,
                                        label = "Photo",
                                        tint = c.accent,
                                        containerColor = c.accentSoft,
                                        tag = "attach_photo",
                                        onClick = {
                                            showAttachMenu = false
                                            pendingPhotoViewOnce = false
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.CameraAlt,
                                        label = "Camera",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_camera",
                                        onClick = {
                                            showAttachMenu = false
                                            pendingPhotoViewOnce = false
                                            cameraCapture.launch(null)
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.Videocam,
                                        label = "Video",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_video",
                                        onClick = {
                                            showAttachMenu = false
                                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                                        label = "File",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_file",
                                        onClick = {
                                            showAttachMenu = false
                                            filePicker.launch(arrayOf("*/*"))
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.MoreHoriz,
                                        label = "More",
                                        tint = c.textPrimary,
                                        containerColor = c.canvas,
                                        borderColor = c.border,
                                        tag = "attach_more_tab",
                                        onClick = { attachTab = 1 }
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AttachTrayTile(
                                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                        label = "Back",
                                        tint = c.textSecondary,
                                        containerColor = c.canvas,
                                        borderColor = c.border,
                                        tag = "attach_back_tab",
                                        onClick = { attachTab = 0 }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.VisibilityOff,
                                        label = "View Once",
                                        tint = c.accent,
                                        containerColor = c.accentSoft,
                                        tag = "attach_view_once",
                                        onClick = {
                                            showAttachMenu = false
                                            attachTab = 0
                                            pendingPhotoViewOnce = true
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.LocationOn,
                                        label = "Location",
                                        tint = SignalGreen,
                                        containerColor = SignalGreen.copy(alpha = 0.14f),
                                        tag = "attach_location",
                                        onClick = {
                                            showAttachMenu = false
                                            attachTab = 0
                                            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                            if (hasFine || hasCoarse) sendLocationNow()
                                            else locationPermission.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.Schedule,
                                        label = "Schedule",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_schedule",
                                        onClick = {
                                            showAttachMenu = false
                                            attachTab = 0
                                            showScheduleMsgDialog = true
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.Event,
                                        label = "Event",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_event",
                                        onClick = {
                                            showAttachMenu = false
                                            attachTab = 0
                                            showPickEventDialog = true
                                        }
                                    )
                                    AttachTrayTile(
                                        icon = Icons.Outlined.Casino,
                                        label = "Fun",
                                        tint = c.textPrimary,
                                        containerColor = c.surfaceHigh,
                                        tag = "attach_fun",
                                        onClick = {
                                            showAttachMenu = false
                                            attachTab = 0
                                            showFunTools = true
                                        }
                                    )
                                    if (conv.type == "group") {
                                        AttachTrayTile(
                                            icon = Icons.Outlined.Poll,
                                            label = "Poll",
                                            tint = c.textPrimary,
                                            containerColor = c.surfaceHigh,
                                            tag = "attach_poll",
                                            onClick = {
                                                showAttachMenu = false
                                                attachTab = 0
                                                showCreatePoll = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val attachRotation by animateFloatAsState(
                            targetValue = if (showAttachMenu) 45f else 0f,
                            animationSpec = spring(stiffness = 500f),
                            label = "attach_icon_rotation"
                        )
                        IconButton(
                            onClick = {
                                if (showAttachMenu) {
                                    showAttachMenu = false
                                    attachTab = 0
                                } else {
                                    attachTab = 0
                                    showAttachMenu = true
                                }
                            },
                            modifier = Modifier.testTag("attach_button")
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = if (showAttachMenu) "Close attachments" else "Attach",
                                tint = if (showAttachMenu) c.accent else c.textPrimary,
                                modifier = Modifier.rotate(attachRotation)
                            )
                        }

                        OutlinedTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                viewModel.setDraft(conv.id, it)
                                viewModel.setTyping(conv, it.isNotBlank())
                            },
                            placeholder = {
                                Text(
                                    if (isRecording) "Recording voice note…"
                                    else if (editingTarget != null) "Edit message…"
                                    else if (conv.type == "direct") "Message…"
                                    else "Message group…",
                                    color = c.textTertiary
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(22.dp),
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

                        if (aiHelpersEnabled && !isRecording) {
                            IconButton(
                                onClick = { viewModel.requestSmartReplies(conv) },
                                modifier = Modifier.testTag("ai_smart_reply_button")
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = "AI smart reply suggestions",
                                    tint = c.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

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
                                    viewModel.clearDraft(conv.id)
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
                        val isMsgViewOnce = msg.mediaName?.startsWith("viewonce_") == true
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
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
                            IconButton(
                                onClick = {
                                    emojiPickerTarget = msg
                                    selectedMessage = null
                                }
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "More emojis", tint = c.textPrimary)
                            }
                        }
                        if (msg.reactions.values.any { it.isNotEmpty() }) {
                            TextButton(
                                onClick = {
                                    reactionDetailsTarget = msg
                                    selectedMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Info, null, tint = c.accent)
                                Spacer(Modifier.width(8.dp))
                                Text("Reaction details", color = c.textPrimary, modifier = Modifier.weight(1f))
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
                        if (msg.messageType == "image" && !isMsgViewOnce && (!msg.mediaBase64.isNullOrBlank() || (msg.mediaChunkCount ?: 0) > 0)) {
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
            onViewOnceOpened = { msgId -> viewModel.markViewOnceOpened(msgId) },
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

    if (showWallpaperPicker) {
        WallpaperPickerDialog(
            selectedId = chatWallpaper,
            onSelect = { viewModel.setChatWallpaper(it) },
            onDismiss = { showWallpaperPicker = false },
            conversationId = conv.id,
            conversationTitle = conv.displayTitle(myUid),
            currentOverrideEncoded = chatWallpaperOverrides[conv.id],
            globalPhotoPath = globalWallpaperPhotoPath,
            globalDimAlpha = globalWallpaperDim,
            onSelectOverride = { presetId, photoPath, dimAlpha ->
                viewModel.setChatWallpaperOverride(conv.id, presetId, photoPath, dimAlpha)
            },
            onSelectGlobalPhoto = { photoPath, dimAlpha ->
                viewModel.setGlobalWallpaperPhoto(photoPath, dimAlpha)
            },
            onClearOverride = {
                viewModel.setChatWallpaperOverride(conv.id, "", "", 0.58f)
            }
        )
    }

    if (showChatSummary) {
        ChatSummaryDialog(
            chatTitle = conv.displayTitle(myUid),
            state = chatSummaryState,
            onRetry = { viewModel.requestChatSummary(conv) },
            onDismiss = {
                showChatSummary = false
                viewModel.clearChatSummary()
            }
        )
    }

    if (showContactNote && conv.type == "direct") {
        val peerUid = conv.peerUid(myUid)
        ContactNoteDialog(
            defaultName = conv.displayTitle(myUid),
            initialNickname = contactNicknames[peerUid].orEmpty(),
            initialNote = contactNotes[peerUid].orEmpty(),
            onSave = { nick, note ->
                viewModel.setContactNickname(peerUid, nick)
                viewModel.setContactNote(peerUid, note)
                viewModel.showToast("Saved locally on this phone")
            },
            onDismiss = { showContactNote = false }
        )
    }

    if (showContactRingtone && conv.type == "direct") {
        val peerUid = conv.peerUid(myUid)
        val contactRingtones by viewModel.contactRingtones.collectAsState()
        val customRingtoneName by viewModel.customRingtoneName.collectAsState()
        val customRingtoneUri by viewModel.customRingtoneUri.collectAsState()
        com.example.ui.components.ContactRingtoneDialog(
            peerName = conv.displayTitle(myUid),
            currentRingtoneId = contactRingtones[peerUid].orEmpty(),
            customRingtoneName = customRingtoneName,
            customRingtoneUri = customRingtoneUri,
            onSelect = { ringtoneId ->
                viewModel.setContactRingtone(peerUid, ringtoneId, conv.displayTitle(myUid))
            },
            onDismiss = { showContactRingtone = false }
        )
    }

    if (showFunTools) {
        FunToolsDialog(
            onSendResult = { result -> viewModel.sendTextMessage(conv, result) },
            onDismiss = { showFunTools = false }
        )
    }

    if (showScheduleMsgDialog) {
        com.example.ui.components.ScheduleMessageDialog(
            myUid = myUid,
            conversations = conversations,
            preselectedConversation = conv,
            initialText = input,
            onDismiss = { showScheduleMsgDialog = false },
            onSchedule = { targets, text, atMs ->
                viewModel.scheduleMessage(targets, text, atMs)
                input = ""
                viewModel.clearDraft(conv.id)
                showScheduleMsgDialog = false
            }
        )
    }

    if (showPickEventDialog) {
        com.example.ui.components.PickEventToSendDialog(
            events = savedEvents.filter { !it.isPast }.sortedBy { it.dateTimeMs },
            onDismiss = { showPickEventDialog = false },
            onPickEvent = { ev ->
                viewModel.sendEventToConversations(ev, listOf(conv))
                showPickEventDialog = false
            },
            onCreateNew = {
                showPickEventDialog = false
                showCreateEventForChat = true
            }
        )
    }

    if (showCreateEventForChat) {
        com.example.ui.components.CreateEditEventDialog(
            myUid = myUid,
            conversations = conversations,
            preselectedConversationIds = setOf(conv.id),
            onDismiss = { showCreateEventForChat = false },
            onSave = { ev, sendTo ->
                viewModel.saveEvent(ev, alsoSendTo = if (sendTo.isEmpty()) listOf(conv) else sendTo)
                showCreateEventForChat = false
            }
        )
    }

    emojiPickerTarget?.let { targetMsg ->
        FullEmojiPickerDialog(
            onPick = { emoji -> viewModel.toggleReaction(conv.id, targetMsg, emoji) },
            onDismiss = { emojiPickerTarget = null }
        )
    }

    reactionDetailsTarget?.let { targetMsg ->
        ReactionDetailsDialog(
            reactions = targetMsg.reactions,
            memberNames = conv.memberNames,
            myUid = myUid,
            onDismiss = { reactionDetailsTarget = null }
        )
    }
}

@Suppress("MissingPermission")
private fun getBestLastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    var best: Location? = null
    for (p in providers) {
        val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
        if (best == null || loc.accuracy < best.accuracy) {
            best = loc
        }
    }
    return best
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

@Composable
private fun AttachTrayTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    containerColor: Color,
    tag: String,
    borderColor: Color? = null,
    onClick: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    Column(
        modifier = Modifier
            .width(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            color = containerColor,
            border = borderColor?.let { BorderStroke(1.dp, it) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

