package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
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
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    viewModel: LinkoViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val myUid = viewModel.uid
    val conversations by viewModel.conversations.collectAsState()
    val conv = conversations.firstOrNull { it.id == conversationId }
    val messages by viewModel.activeMessages.collectAsState()
    val decrypted by viewModel.decryptedMap.collectAsState()
    val decryptedCaps by viewModel.decryptedCaptions.collectAsState()

    var input by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var envelopeMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }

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
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) messages
        else messages.filter {
            (decrypted[it.id] ?: it.ciphertext).lowercase().contains(q)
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
            val media = MediaUtils.compressImageUriToBase64(context, uri)
            if (media != null) viewModel.sendMediaMessage(conv, "image", media, input.ifBlank { null })
            input = ""
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && conv != null) {
            val media = MediaUtils.readFileUriToBase64(context, uri, maxBytes = 340_000)
            if (media != null) viewModel.sendMediaMessage(conv, "video", media, input.ifBlank { null })
            else viewModel.showToast("Video exceeds compact cloud limit (340 KB).")
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && conv != null) {
            val media = MediaUtils.readFileUriToBase64(context, uri, maxBytes = 340_000)
            if (media != null) viewModel.sendMediaMessage(conv, "file", media, input.ifBlank { null })
            else viewModel.showToast("File exceeds compact cloud limit (340 KB).")
        }
    }
    val cameraCapture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null && conv != null) {
            val media = MediaUtils.compressBitmapToBase64(bmp)
            viewModel.sendMediaMessage(conv, "image", media, input.ifBlank { null })
            input = ""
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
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
                    LinkoAvatar(
                        displayName = conv.displayTitle(myUid),
                        colorHex = conv.displayColor(myUid),
                        size = 40.dp,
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
                            Text(
                                text = if (peerTyping) "typing…" else conv.displayHandle(myUid),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (peerTyping) c.accent else c.textTertiary,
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
                            if (conv.type == "group") {
                                DropdownMenuItem(
                                    text = { Text("Group info & members") },
                                    leadingIcon = { Icon(Icons.Outlined.Groups, null) },
                                    onClick = { showGroupInfo = true; showMenu = false }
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
                                if (msg.forwarded) {
                                    Text(
                                        "↪ Forwarded",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = txtColor.copy(alpha = 0.65f)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }

                                when (msg.messageType) {
                                    "image" -> {
                                        val bmp = remember(msg.mediaBase64) { MediaUtils.decodeBase64ToBitmap(msg.mediaBase64) }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 220.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                            if (!cap.isNullOrBlank()) {
                                                Spacer(Modifier.height(6.dp))
                                                Text(cap, style = MaterialTheme.typography.bodyMedium, color = txtColor)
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
                                                if (!msg.mediaBase64.isNullOrBlank()) {
                                                    MediaUtils.openBase64File(
                                                        context,
                                                        msg.mediaBase64,
                                                        msg.mediaName ?: "attachment",
                                                        msg.mediaMime ?: "application/octet-stream"
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = c.accent)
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
                                    }
                                }

                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.align(Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (msg.encrypted) {
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Encrypted",
                                            tint = if (isMine) c.accent else c.accent,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                    val ts = msg.createdAt?.toDate()?.let {
                                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                                    }.orEmpty()
                                    Text(
                                        text = ts,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = txtColor.copy(alpha = 0.55f)
                                    )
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
        Surface(color = c.surface, tonalElevation = 0.dp) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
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
                                viewModel.sendTextMessage(conv, input)
                                input = ""
                                viewModel.setTyping(conv, false)
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accent)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Send,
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

    // Message Action Sheet Dialog (Reactions + Forward + Envelope Inspector + Delete ANY message)
    selectedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            containerColor = c.surface,
            title = { Text("Message Options", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                    TextButton(
                        onClick = {
                            viewModel.deleteMessage(conv.id, msg.id)
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = c.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete message", color = c.accent, modifier = Modifier.weight(1f))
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
    var name by remember { mutableStateOf(conv.title) }
    var desc by remember { mutableStateOf(conv.description) }
    var color by remember { mutableStateOf(conv.accentColor) }
    var addQuery by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Group Info", color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                Text("Members (${conv.memberUids.size})", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                conv.memberUids.forEach { mUid ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            conv.memberNames[mUid] ?: mUid.take(8),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary
                        )
                        if (mUid != viewModel.uid) {
                            TextButton(onClick = { viewModel.removeGroupMember(conv, mUid) }) {
                                Text("Remove", color = c.accent, style = MaterialTheme.typography.labelSmall)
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
                    viewModel.updateGroupInfo(conv.id, name, desc, color)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) }
        }
    )
}
