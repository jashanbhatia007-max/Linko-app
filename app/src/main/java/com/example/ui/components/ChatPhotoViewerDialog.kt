package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChatMessage
import com.example.ui.theme.SignalGreen
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChatPhotoViewerDialog(
    photos: List<ChatMessage>,
    initialPhotoId: String,
    decryptedCaptions: Map<String, String>,
    memberNames: Map<String, String>,
    myUid: String,
    onLoadBitmap: suspend (ChatMessage) -> Bitmap?,
    onDownload: (ChatMessage, (Boolean) -> Unit) -> Unit,
    onShare: (ChatMessage) -> Unit,
    onDismiss: () -> Unit,
    onViewOnceOpened: ((String) -> Unit)? = null
) {
    if (photos.isEmpty()) {
        onDismiss()
        return
    }

    val startIdx = remember(photos, initialPhotoId) {
        photos.indexOfFirst { it.id == initialPhotoId }.coerceAtLeast(0)
    }
    var currentIndex by remember(startIdx) { mutableIntStateOf(startIdx) }
    val safeIndex = currentIndex.coerceIn(0, photos.lastIndex)
    val current = photos[safeIndex]

    var loadedBitmap by remember(current.id) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(current.id) { mutableStateOf(true) }
    var scale by remember(current.id) { mutableFloatStateOf(1f) }
    var offset by remember(current.id) { mutableStateOf(Offset.Zero) }
    var saving by remember(current.id) { mutableStateOf(false) }
    var savedSuccess by remember(current.id) { mutableStateOf(false) }

    val isViewOnce = current.mediaName?.startsWith("viewonce_") == true
    LaunchedEffect(current.id) {
        isLoading = true
        loadedBitmap = onLoadBitmap(current)
        isLoading = false
        if (isViewOnce && loadedBitmap != null && current.senderUid != myUid) {
            onViewOnceOpened?.invoke(current.id)
        }
    }

    BackHandler(onBack = onDismiss)

    val senderLabel = if (current.senderUid == myUid) {
        "You"
    } else {
        memberNames[current.senderUid]?.takeIf { it.isNotBlank() }
            ?: current.senderName.ifBlank { "Contact" }
    }
    val timeLabel = remember(current.createdAt) {
        current.createdAt?.toDate()?.let {
            SimpleDateFormat("MMM d, h:mm a", Locale.US).format(it)
        }.orEmpty()
    }
    val caption: String? = decryptedCaptions[current.id]?.takeIf { it.isNotBlank() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09090B))
        ) {
            // Zoomable Photo Canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(current.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(current.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator(color = Color.White)
                    loadedBitmap != null -> {
                        Image(
                            bitmap = loadedBitmap!!.asImageBitmap(),
                            contentDescription = caption ?: "Chat photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }
                    else -> {
                        Text(
                            text = "Could not load photo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // Prev / Next Controls when multiple photos exist
            if (photos.size > 1 && scale <= 1.05f) {
                if (safeIndex > 0) {
                    IconButton(
                        onClick = { currentIndex = safeIndex - 1 },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("photo_viewer_prev")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Previous photo",
                            tint = Color.White
                        )
                    }
                }
                if (safeIndex < photos.lastIndex) {
                    IconButton(
                        onClick = { currentIndex = safeIndex + 1 },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("photo_viewer_next")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Next photo",
                            tint = Color.White
                        )
                    }
                }
            }

            // Top Chrome
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("photo_viewer_close")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Close photo viewer",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = senderLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        if (timeLabel.isNotBlank()) append(timeLabel)
                        if (photos.size > 1) {
                            if (isNotEmpty()) append(" · ")
                            append("${safeIndex + 1} / ${photos.size}")
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!isViewOnce) {
                    IconButton(
                        onClick = { onShare(current) },
                        modifier = Modifier.testTag("photo_viewer_share_top")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share photo",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            if (!saving) {
                                saving = true
                                onDownload(current) { ok ->
                                    saving = false
                                    if (ok) savedSuccess = true
                                }
                            }
                        },
                        modifier = Modifier.testTag("photo_viewer_download_top")
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (savedSuccess) Icons.Outlined.Check else Icons.Outlined.Download,
                                contentDescription = "Save photo to gallery",
                                tint = if (savedSuccess) SignalGreen else Color.White
                            )
                        }
                    }
                }
            }

            // Bottom Caption + Save / Share Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!caption.isNullOrBlank()) {
                    Surface(
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                if (isViewOnce) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "View-once photo · Cannot be saved or shared",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!saving) {
                                    saving = true
                                    onDownload(current) { ok ->
                                        saving = false
                                        if (ok) savedSuccess = true
                                    }
                                }
                            },
                            enabled = !isLoading && loadedBitmap != null && !saving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("photo_viewer_save_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (savedSuccess) SignalGreen else Color.White,
                                contentColor = Color(0xFF09090B)
                            )
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color(0xFF09090B),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (savedSuccess) Icons.Outlined.Check else Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    saving -> "Saving…"
                                    savedSuccess -> "Saved to Gallery"
                                    else -> "Save to Gallery"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = { onShare(current) },
                            enabled = !isLoading && loadedBitmap != null,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("photo_viewer_share_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share photo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
