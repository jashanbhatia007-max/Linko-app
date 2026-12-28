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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.ui.theme.LinkoStatusBgColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.delay

private val STATUS_REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

@Composable
fun StatusScreen(viewModel: LinkoViewModel) {
    val c = LinkoThemeTokens.colors
    val myProfile by viewModel.profile.collectAsState()
    val statuses by viewModel.statuses.collectAsState()
    val myUid = viewModel.uid

    var showComposer by remember { mutableStateOf(false) }
    var viewingGroup by remember { mutableStateOf<List<StatusUpdate>?>(null) }

    val myStatuses = remember(statuses, myUid) { statuses.filter { it.authorUid == myUid } }
    val contactGroups = remember(statuses, myUid) {
        statuses.filter { it.authorUid != myUid }.groupBy { it.authorUid }.values.toList()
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
                subtitle = "Statuses posted by your contacts appear here for 24 hours. React or reply directly into your encrypted 1-on-1 chat.",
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
    var text by remember { mutableStateOf("") }
    var bgColor by remember { mutableStateOf(LinkoStatusBgColors[2]) }
    var media by remember { mutableStateOf<CompressedMedia?>(null) }
    var statusType by remember { mutableStateOf("text") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val comp = MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 720, quality = 70, maxBytes = 150_000)
            if (comp != null) { media = comp; statusType = "image" }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val comp = MediaUtils.readFileUriToBase64(context, uri, maxBytes = 340_000)
            if (comp != null) { media = comp; statusType = "video" }
            else viewModel.showToast("Video exceeds compact cloud limit (340 KB).")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("New 24h Status", color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(parseHexColor(bgColor)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = remember(media?.base64) {
                        if (statusType == "image") MediaUtils.decodeBase64ToBitmap(media?.base64) else null
                    }
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Text(
                            text.ifBlank { if (statusType == "video") "Video attached" else "Preview" },
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isNotBlank() || media != null) {
                        viewModel.postStatus(statusType, text, bgColor, media, onDone = onDismiss)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Publish") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        }
    )
}

@Composable
private fun FullscreenStoryViewer(
    stories: List<StatusUpdate>,
    isMine: Boolean,
    onDismiss: () -> Unit,
    onDelete: (StatusUpdate) -> Unit,
    onSendReactionOrReply: (StatusUpdate, String) -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var replyText by remember { mutableStateOf("") }
    var isTyping by remember { mutableStateOf(false) }
    var burstEmoji by remember { mutableStateOf<String?>(null) }

    val current = stories.getOrNull(index) ?: return

    LaunchedEffect(index, isTyping) {
        if (!isTyping) {
            while (progress < 1f) {
                delay(60L)
                progress += 0.012f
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
                    detectTapGestures { offset ->
                        if (offset.x < size.width / 3f) {
                            if (index > 0) { index--; progress = 0f }
                        } else if (offset.x > size.width * 2f / 3f) {
                            if (index < stories.lastIndex) { index++; progress = 0f }
                            else onDismiss()
                        }
                    }
                }
        ) {
            // Optional Photo background
            val bmp = remember(current.mediaBase64) {
                if (current.statusType == "image") MediaUtils.decodeBase64ToBitmap(current.mediaBase64) else null
            }
            if (bmp != null) {
                Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
                    LinkoAvatar(current.authorName, current.authorColor, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(current.authorName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            formatRemaining(current),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    if (isMine) {
                        IconButton(onClick = { onDelete(current) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            // Bottom quick reactions + encrypted reply bar for other users' statuses
            if (!isMine) {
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
                            placeholder = { Text("Reply privately (E2EE)…", color = Color.White.copy(0.6f)) },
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
}

private fun formatRemaining(status: StatusUpdate): String {
    val exp = status.expiresAt?.toDate()?.time ?: return "24h left"
    val diffMs = (exp - System.currentTimeMillis()).coerceAtLeast(0L)
    val hrs = diffMs / (1000 * 60 * 60)
    val mins = (diffMs / (1000 * 60)) % 60
    return if (hrs > 0) "${hrs}h ${mins}m left" else "${mins}m left"
}
