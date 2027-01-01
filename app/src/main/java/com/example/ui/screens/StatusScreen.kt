package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CompressedMedia
import com.example.data.MediaUtils
import com.example.data.StatusUpdate
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEmptyState
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.StatusDrawOverlayDialog
import com.example.ui.components.StatusImageCropDialog
import com.example.ui.theme.LinkoStatusBgColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val STATUS_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

@Composable
fun StatusScreen(
    viewModel: LinkoViewModel,
    onOpenSettings: () -> Unit = {}
) {
    val c = LinkoThemeTokens.colors
    val myProfile by viewModel.profile.collectAsState()
    val statuses by viewModel.statuses.collectAsState()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val myUid = viewModel.uid

    var showComposer by remember { mutableStateOf(false) }
    var viewingGroup by remember { mutableStateOf<List<StatusUpdate>?>(null) }

    val myStatuses = remember(statuses, myUid) { statuses.filter { it.authorUid == myUid } }
    val blockedUids = myProfile?.blockedUids ?: emptyList()
    val contactGroups = remember(statuses, myUid, blockedUids) {
        statuses.filter { it.authorUid != myUid && it.authorUid !in blockedUids }
            .groupBy { it.authorUid }.values.toList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Status", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                LinkoEyebrow(text = "24h ephemeral · contacts only")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = { showComposer = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("new_status_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Post", style = MaterialTheme.typography.labelLarge)
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.textPrimary)
                }
            }
        }

        // My Status Card
        myProfile?.let { me ->
            LinkoCard(
                onClick = {
                    if (myStatuses.isNotEmpty()) viewingGroup = myStatuses
                    else showComposer = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(14.dp),
                cornerRadius = 18.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LinkoAvatar(
                        displayName = me.displayName,
                        colorHex = me.avatarColor,
                        size = 50.dp,
                        avatarBase64 = me.avatarBase64,
                        showStatusRing = myStatuses.isNotEmpty()
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("My Status", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(
                            if (myStatuses.isEmpty()) "Tap to share a 24-hour update"
                            else "${myStatuses.size} active · ${formatRemaining(myStatuses.first())}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    IconButton(onClick = { showComposer = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add status", tint = c.accent)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        DotMatrixDivider(modifier = Modifier.padding(horizontal = 20.dp))

        if (contactGroups.isEmpty()) {
            LinkoEmptyState(
                icon = Icons.Outlined.RadioButtonChecked,
                eyebrow = "Contacts Only",
                title = "No contact updates right now",
                subtitle = "Statuses posted by your contacts appear here for 24 hours. React or reply directly into your 1-on-1 chat.",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(contactGroups, key = { it.first().authorUid }) { group ->
                    val first = group.first()
                    LinkoCard(
                        onClick = { viewingGroup = group },
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LinkoAvatar(
                                displayName = first.authorName,
                                colorHex = first.authorColor,
                                size = 50.dp,
                                avatarBase64 = userAvatars[first.authorUid],
                                showStatusRing = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(first.authorName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                Text(
                                    "@${first.authorHandle} · ${group.size} update${if (group.size > 1) "s" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Text(
                                formatRemaining(first),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                        }
                    }
                }
            }
        }
    }

    if (showComposer) {
        StatusComposerDialog(
            viewModel = viewModel,
            onDismiss = { showComposer = false }
        )
    }

    viewingGroup?.let { group ->
        FullscreenStoryViewer(
            stories = group,
            isMine = group.firstOrNull()?.authorUid == myUid,
            viewModel = viewModel,
            onDismiss = { viewingGroup = null },
            onDelete = { s ->
                viewModel.deleteStatus(s.id)
                viewingGroup = null
            },
            onSendReactionOrReply = { s, text ->
                viewModel.replyToStatus(s, text)
            }
        )
    }
}

@Composable
private fun StatusComposerDialog(
    viewModel: LinkoViewModel,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var bgColor by remember { mutableStateOf(LinkoStatusBgColors[2]) }
    var media by remember { mutableStateOf<CompressedMedia?>(null) }
    var statusType by remember { mutableStateOf("text") }
    var originalPhotoBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var selectedVideoMeta by remember { mutableStateOf<com.example.data.UriMediaMeta?>(null) }
    var showCropper by remember { mutableStateOf(false) }
    var showDrawEditor by remember { mutableStateOf(false) }
    var isLoadingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingMusicUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingMusicTitle by remember { mutableStateOf("") }
    var attachedMusicTitle by remember { mutableStateOf("") }
    var attachedMusicBase64 by remember { mutableStateOf<String?>(null) }
    var attachedMusicDurationMs by remember { mutableIntStateOf(0) }
    // Privacy: 0 = All contacts, 1 = Only selected, 2 = Exclude selected
    var privacyMode by remember { mutableIntStateOf(0) }
    val selectedUids = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    val conversations by viewModel.conversations.collectAsState()
    val myProfile by viewModel.profile.collectAsState()
    val directContacts = remember(conversations, viewModel.uid) {
        conversations.filter { it.type == "direct" }
            .map { it.peerUid(viewModel.uid) to it.displayTitle(viewModel.uid) }
            .distinctBy { it.first }
    }
    val uploadProgress by viewModel.uploadProgress.collectAsState()

    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
            }.getOrNull()?.substringBeforeLast('.')?.take(64).orEmpty().ifBlank { "Status Song" }
            pendingMusicTitle = name
            pendingMusicUri = uri
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            isLoadingPhoto = true
            photoError = null
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    MediaUtils.decodeImageUriBitmap(context, uri, maxDimension = 2560)
                }
                isLoadingPhoto = false
                if (decoded != null) {
                    selectedVideoMeta = null
                    originalPhotoBitmap = decoded
                    showCropper = true
                } else {
                    val msg = "Could not load selected image. Try another photo."
                    photoError = msg
                    viewModel.showToast(msg)
                }
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoError = null
            val meta = MediaUtils.queryUriMeta(context, uri, defaultName = "status.mp4")
            if (meta != null && meta.sizeBytes <= MediaUtils.MAX_CHUNKED_MEDIA_BYTES) {
                selectedVideoMeta = meta
                media = null
                originalPhotoBitmap = null
                statusType = "video"
            } else {
                val msg = "Video exceeds maximum 20 MB limit."
                photoError = msg
                viewModel.showToast(msg)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("New 24h Status", color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(parseHexColor(bgColor)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = remember(media?.base64) {
                        if (statusType == "image") MediaUtils.decodeBase64ToBitmap(media?.base64) else null
                    }
                    if (isLoadingPhoto) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text("Loading image…", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (bmp != null) {
                        Image(bmp.asImageBitmap(), "Status photo preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showDrawEditor = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.58f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("status_draw_button")
                            ) {
                                Icon(Icons.Outlined.Brush, contentDescription = "Draw on photo", modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Draw", style = MaterialTheme.typography.labelMedium)
                            }
                            if (originalPhotoBitmap != null) {
                                OutlinedButton(
                                    onClick = { showCropper = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.Black.copy(alpha = 0.58f),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("status_recrop_button")
                                ) {
                                    Icon(Icons.Outlined.Crop, contentDescription = "Crop photo", modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Crop", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    } else {
                        Text(
                            text.ifBlank {
                                if (statusType == "video" && selectedVideoMeta != null) {
                                    "Video ready · ${MediaUtils.formatBytes(selectedVideoMeta!!.sizeBytes)}"
                                } else "Preview"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                photoError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent
                    )
                }
                if (uploadProgress != null) {
                    val pct = ((uploadProgress ?: 0f) * 100).toInt().coerceIn(1, 100)
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { uploadProgress ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = c.accent,
                        trackColor = c.surfaceHigh
                    )
                    Text(
                        "Uploading video… $pct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(400) },
                    placeholder = { Text("Write a short update…") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LinkoStatusBgColors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(BorderStroke(if (hex == bgColor) 2.dp else 0.dp, Color.White), CircleShape)
                                .clickable { bgColor = hex }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Image, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Photo")
                    }
                    OutlinedButton(
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Videocam, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Video")
                    }
                }
                OutlinedButton(
                    onClick = { musicPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.fillMaxWidth().testTag("status_add_music_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (attachedMusicBase64 != null) c.accent.copy(alpha = 0.6f) else c.border)
                ) {
                    Icon(Icons.Outlined.MusicNote, null, Modifier.size(16.dp), tint = c.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (attachedMusicTitle.isNotBlank()) "♪ $attachedMusicTitle (Change)" else "Add Music Clip (3s–30s)",
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                if (attachedMusicBase64 != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Clip attached · ${attachedMusicDurationMs / 1000}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = com.example.ui.theme.SignalGreen
                        )
                        TextButton(onClick = {
                            attachedMusicTitle = ""
                            attachedMusicBase64 = null
                            attachedMusicDurationMs = 0
                        }) { Text("Remove", color = c.textSecondary) }
                    }
                }

                // Status Privacy Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Who can see this", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All", "Only", "Exclude").forEachIndexed { mode, label ->
                            FilterChip(
                                selected = privacyMode == mode,
                                onClick = { privacyMode = mode },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (privacyMode != 0 && directContacts.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            directContacts.take(6).forEach { (peerUid, peerName) ->
                                val checked = peerUid in selectedUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (checked) selectedUids.remove(peerUid) else selectedUids.add(peerUid)
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            if (it) { if (peerUid !in selectedUids) selectedUids.add(peerUid) }
                                            else selectedUids.remove(peerUid)
                                        }
                                    )
                                    Text(peerName, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val allContacts = myProfile?.contactUids ?: emptyList()
                    val customViewers: List<String>? = when (privacyMode) {
                        1 -> selectedUids.toList()
                        2 -> allContacts.filter { it !in selectedUids }
                        else -> null
                    }
                    val vMeta = selectedVideoMeta
                    if (statusType == "video" && vMeta != null) {
                        viewModel.postStatusVideoUri(text, bgColor, vMeta, customViewerIds = customViewers, onDone = onDismiss)
                    } else if (text.isNotBlank() || media != null) {
                        photoError = null
                        viewModel.postStatus(
                            type = statusType,
                            text = text,
                            bgColor = bgColor,
                            media = media,
                            customViewerIds = customViewers,
                            musicTitle = attachedMusicTitle,
                            musicBase64 = attachedMusicBase64,
                            musicMimeType = "audio/mp4",
                            musicDurationMs = attachedMusicDurationMs,
                            onDone = onDismiss,
                            onError = { err -> photoError = err }
                        )
                    }
                },
                enabled = uploadProgress == null && !isLoadingPhoto,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text(if (uploadProgress != null) "Uploading…" else "Publish") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        }
    )

    val cropSource = originalPhotoBitmap
    if (showCropper && cropSource != null) {
        StatusImageCropDialog(
            sourceBitmap = cropSource,
            onCancel = { showCropper = false },
            onCropped = { croppedBmp ->
                showCropper = false
                isLoadingPhoto = true
                photoError = null
                scope.launch {
                    val compressed = withContext(Dispatchers.IO) {
                        MediaUtils.compressBitmapToBase64(
                            bitmap = croppedBmp,
                            maxDimension = 2048,
                            quality = 90,
                            maxBytes = 580_000,
                            fileName = "status.jpg"
                        )
                    }
                    isLoadingPhoto = false
                    statusType = "image"
                    media = compressed
                }
            }
        )
    }

    if (showDrawEditor && media != null) {
        StatusDrawOverlayDialog(
            sourceMedia = media!!,
            onDismiss = { showDrawEditor = false },
            onApply = { updated ->
                media = updated
                showDrawEditor = false
            }
        )
    }

    pendingMusicUri?.let { mUri ->
        com.example.ui.components.AudioClipTrimmerDialog(
            sourceUri = mUri,
            songTitle = pendingMusicTitle,
            showTargetSelector = false,
            customSaveLabel = "Attach Clip to Status",
            onApply = { startMs, endMs, _ ->
                val trimRes = com.example.calls.LinkoAudioClipper.trimToCompactM4a(
                    context = context,
                    sourceUri = mUri,
                    startMs = startMs,
                    endMs = endMs,
                    outputFileName = "status_music_clip.m4a"
                )
                val clip = trimRes.getOrElse { return@AudioClipTrimmerDialog it.localizedMessage ?: "Could not trim audio." }
                val b64 = com.example.calls.LinkoAudioClipper.encodeClipToBase64(clip.file)
                    ?: return@AudioClipTrimmerDialog "Clip is too large. Try a shorter segment (10–20s)."
                attachedMusicTitle = pendingMusicTitle
                attachedMusicBase64 = b64
                attachedMusicDurationMs = clip.durationMs.toInt()
                null
            },
            onDismiss = { pendingMusicUri = null }
        )
    }
}

@Composable
private fun FullscreenStoryViewer(
    stories: List<StatusUpdate>,
    isMine: Boolean,
    viewModel: LinkoViewModel,
    onDismiss: () -> Unit,
    onDelete: (StatusUpdate) -> Unit,
    onSendReactionOrReply: (StatusUpdate, String) -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var replyText by remember { mutableStateOf("") }
    var isTyping by remember { mutableStateOf(false) }
    var burstEmoji by remember { mutableStateOf<String?>(null) }
    var videoFile by remember { mutableStateOf<java.io.File?>(null) }
    var videoLoading by remember { mutableStateOf(false) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var viewerSearch by remember { mutableStateOf("") }
    var musicMuted by remember { mutableStateOf(false) }
    var isHolding by remember { mutableStateOf(false) }
    val statusMusicPlayer = remember { com.example.calls.LinkoTonePlayer() }
    val statusContext = LocalContext.current
    val viewerScope = rememberCoroutineScope()
    val statusViews by viewModel.statusViews.collectAsState()
    val storyAvatars by viewModel.userAvatars.collectAsState()

    val current = stories.getOrNull(index) ?: return
    val isPaused = isHolding || isTyping || showViewersSheet
    val latestIsPaused by androidx.compose.runtime.rememberUpdatedState(isPaused)

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { statusMusicPlayer.stop() }
    }

    LaunchedEffect(current.id, current.statusType, musicMuted) {
        if (current.hasMusic && !musicMuted) {
            val audioFile = viewModel.fetchStatusAudioFile(current)
            if (audioFile != null && audioFile.exists()) {
                statusMusicPlayer.playCustomFile(
                    context = statusContext.applicationContext,
                    file = audioFile,
                    looping = true,
                    usage = android.media.AudioAttributes.USAGE_MEDIA,
                    volume = 0.85f
                )
                if (latestIsPaused) {
                    statusMusicPlayer.pause()
                }
            }
        } else {
            statusMusicPlayer.stop()
        }
    }

    LaunchedEffect(isPaused, musicMuted, current.hasMusic) {
        if (current.hasMusic && !musicMuted) {
            if (isPaused) statusMusicPlayer.pause()
            else statusMusicPlayer.resume()
        }
    }

    LaunchedEffect(current.id, current.statusType) {
        videoFile = null
        isHolding = false
        if (isMine) {
            viewModel.observeStatusViews(current)
        } else {
            viewModel.recordStatusView(current)
        }
        if (current.statusType == "video") {
            videoLoading = true
            val res = viewModel.fetchStatusVideoFile(current)
            videoFile = res.getOrNull()
            videoLoading = false
        } else {
            videoLoading = false
        }
    }

    LaunchedEffect(index, isPaused, videoLoading) {
        if (!isPaused && !videoLoading) {
            while (progress < 1f) {
                delay(60L)
                progress += if (current.statusType == "video") 0.004f else 0.012f
            }
            if (index < stories.lastIndex) {
                index++
                progress = 0f
            } else {
                onDismiss()
            }
        }
    }

    LaunchedEffect(burstEmoji) {
        if (burstEmoji != null) {
            delay(650L)
            burstEmoji = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(parseHexColor(current.bgColor, Color(0xFF09090B)))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .pointerInput(index, stories.size) {
                    var didHold = false
                    detectTapGestures(
                        onPress = {
                            didHold = false
                            val holdJob = viewerScope.launch {
                                delay(120L)
                                didHold = true
                                isHolding = true
                            }
                            tryAwaitRelease()
                            holdJob.cancel()
                            isHolding = false
                        },
                        onTap = { offset ->
                            if (didHold) {
                                didHold = false
                                return@detectTapGestures
                            }
                            if (offset.x < size.width / 3f) {
                                if (index > 0) { index--; progress = 0f }
                            } else if (offset.x > size.width * 2f / 3f) {
                                if (index < stories.lastIndex) { index++; progress = 0f }
                                else onDismiss()
                            }
                        }
                    )
                }
        ) {
            // Optional Photo background
            val bmp = remember(current.mediaBase64) {
                if (current.statusType == "image") MediaUtils.decodeBase64ToBitmap(current.mediaBase64) else null
            }
            if (current.statusType == "video") {
                val vf = videoFile
                if (vf != null) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { ctx ->
                            android.widget.VideoView(ctx).apply {
                                tag = vf.absolutePath
                                setVideoURI(android.net.Uri.fromFile(vf))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    if (!latestIsPaused) start()
                                }
                            }
                        },
                        update = { vv ->
                            if (vv.tag != vf.absolutePath) {
                                vv.tag = vf.absolutePath
                                vv.setVideoURI(android.net.Uri.fromFile(vf))
                                if (!isPaused) vv.start()
                            } else {
                                if (isPaused && vv.isPlaying) {
                                    vv.pause()
                                } else if (!isPaused && !videoLoading && !vv.isPlaying) {
                                    vv.start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize().align(Alignment.Center)
                    )
                } else if (videoLoading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else if (bmp != null) {
                Image(bmp.asImageBitmap(), "Status photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }

            // Center text
            if (current.text.isNotBlank()) {
                Text(
                    text = current.text,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp)
                )
            }

            // Animated reaction burst
            AnimatedVisibility(
                visible = burstEmoji != null,
                enter = fadeIn(tween(120)) + scaleIn(tween(220)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(burstEmoji.orEmpty(), fontSize = 86.sp)
            }

            // Top segmented bars + author header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { i, _ ->
                        val frac = when {
                            i < index -> 1f
                            i == index -> progress.coerceIn(0f, 1f)
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .background(Color.White)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val storyAvatars by viewModel.userAvatars.collectAsState()
                    LinkoAvatar(
                        displayName = current.authorName,
                        colorHex = current.authorColor,
                        size = 38.dp,
                        avatarBase64 = storyAvatars[current.authorUid]
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(current.authorName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                formatRemaining(current),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            if (isHolding) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                    modifier = Modifier.testTag("status_paused_badge")
                                ) {
                                    Text(
                                        text = "Paused",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (isMine) {
                        IconButton(onClick = { onDelete(current) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = {
                        statusMusicPlayer.stop()
                        onDismiss()
                    }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Floating Now Playing pill when Status includes a music clip
                if (current.hasMusic) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        onClick = { musicMuted = !musicMuted },
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.58f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.testTag("status_now_playing_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.MusicNote, null, tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                            Text(
                                text = current.musicTitle.ifBlank { "Status Music" },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Icon(
                                if (musicMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                                contentDescription = if (musicMuted) "Unmute music" else "Mute music",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Seen by N button for own status
            if (isMine) {
                Surface(
                    onClick = { showViewersSheet = true },
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                        .testTag("status_viewers_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.RemoveRedEye, contentDescription = "Viewers", tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Seen by ${statusViews.size}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        STATUS_REACTIONS.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 26.sp,
                                modifier = Modifier
                                    .clickable {
                                        burstEmoji = emoji
                                        viewModel.recordStatusView(current, reactionEmoji = emoji)
                                        onSendReactionOrReply(current, "$emoji (reacted to your status)")
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text("Send a reply…", color = Color.White.copy(0.6f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(0.4f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isTyping = it.isFocused }
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onSendReactionOrReply(current, replyText.trim())
                                    replyText = ""
                                    isTyping = false
                                }
                            },
                            modifier = Modifier.clip(CircleShape).background(Color(0xFFEF4444))
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send reply", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        val c = LinkoThemeTokens.colors
        val reactionCount = statusViews.count { it.reactionEmoji.isNotBlank() }
        val filteredViews = remember(statusViews, viewerSearch) {
            val q = viewerSearch.trim().lowercase()
            if (q.isBlank()) statusViews
            else statusViews.filter {
                it.viewerName.lowercase().contains(q) || it.viewerHandle.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = {
                viewerSearch = ""
                showViewersSheet = false
            },
            containerColor = c.surface,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Viewer Insights", color = c.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.surfaceHigh,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Text(
                                "${statusViews.size} views",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.accentSoft,
                            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                "$reactionCount reactions",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (statusViews.size >= 2) {
                        OutlinedTextField(
                            value = viewerSearch,
                            onValueChange = { viewerSearch = it },
                            placeholder = { Text("Search viewers…") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("status_viewer_search_input")
                        )
                    }
                    if (filteredViews.isEmpty()) {
                        Text(
                            if (statusViews.isEmpty()) "No views yet." else "No matching viewers.",
                            color = c.textSecondary
                        )
                    } else {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            filteredViews.forEach { v ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LinkoAvatar(
                                        displayName = v.viewerName,
                                        colorHex = v.viewerColor,
                                        size = 38.dp,
                                        avatarBase64 = storyAvatars[v.viewerUid]
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(v.viewerName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                            if (v.reactionEmoji.isNotBlank()) {
                                                Text(v.reactionEmoji, fontSize = 15.sp)
                                            }
                                        }
                                        Text("@${v.viewerHandle}", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                                    }
                                    Text(
                                        v.viewedAt?.toDate()?.let {
                                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(it)
                                        }.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewerSearch = ""
                    showViewersSheet = false
                }) { Text("Close", color = c.textSecondary) }
            }
        )
    }
}

private fun formatRemaining(status: StatusUpdate): String {
    val exp = status.expiresAt?.toDate()?.time ?: return "24h left"
    val diffMs = (exp - System.currentTimeMillis()).coerceAtLeast(0L)
    val hrs = diffMs / (1000 * 60 * 60)
    val mins = (diffMs / (1000 * 60)) % 60
    return if (hrs > 0) "${hrs}h ${mins}m left" else "${mins}m left"
}
