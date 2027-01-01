package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.calls.LinkoGroupCallManager
import com.example.data.GroupCallRoom
import com.example.data.GroupCallSignal
import com.example.ui.LinkoViewModel
import com.example.ui.theme.LinkoRed
import com.example.ui.theme.SignalGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

private val CALL_REACTIONS = listOf("❤️", "👍", "😂", "👋")

@Composable
fun GroupCallOverlay(
    room: GroupCallRoom,
    roomTitle: String,
    viewModel: LinkoViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val myUid = viewModel.uid
    val myProfile by viewModel.profile.collectAsState()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val activeConv = remember(conversations, room.conversationId) {
        conversations.firstOrNull { it.id == room.conversationId }
    }
    val messages by viewModel.activeMessages.collectAsState()
    val decrypted by viewModel.decryptedMap.collectAsState()

    val isVideo = room.callType == "video"
    var muted by remember { mutableStateOf(false) }
    var camOn by remember { mutableStateOf(isVideo) }
    var speaker by remember { mutableStateOf(true) }
    var showMiniChat by remember { mutableStateOf(false) }
    var showReactionsBar by remember { mutableStateOf(false) }
    var floatingEmoji by remember { mutableStateOf<String?>(null) }
    var unreadSinceOpen by remember { mutableIntStateOf(0) }
    var lastSeenMsgCount by remember { mutableIntStateOf(messages.size) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    var localVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var remoteTracks by remember { mutableStateOf<Map<String, VideoTrack?>>(emptyMap()) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCamPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasMicPermission = result[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission
        hasCamPermission = result[Manifest.permission.CAMERA] == true || hasCamPermission
    }

    val manager = remember(room.id) {
        LinkoGroupCallManager(
            context = context.applicationContext,
            myUid = myUid,
            onSendSignal = { toUid, signalType, payload ->
                viewModel.sendGroupSignal(room.id, toUid, room.memberUids, signalType, payload)
            },
            onLocalVideoTrack = { localVideoTrack = it },
            onRemoteTracksChanged = { remoteTracks = it }
        )
    }

    LaunchedEffect(room.id) {
        val needed = buildList {
            if (!hasMicPermission) add(Manifest.permission.RECORD_AUDIO)
            if (isVideo && !hasCamPermission) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
        manager.start(isVideo = isVideo, hasMicPermission = hasMicPermission, hasCameraPermission = hasCamPermission)
    }

    LaunchedEffect(room.participantUids) {
        room.participantUids.forEach { viewModel.ensureUserAvatar(it) }
        manager.syncParticipants(room.participantUids)
    }

    val incomingSignals by viewModel.groupSignals.collectAsState()
    LaunchedEffect(incomingSignals) {
        incomingSignals.forEach { sig ->
            manager.handleSignal(sig)
            viewModel.deleteGroupSignal(room.id, sig.id)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec++
        }
    }

    LaunchedEffect(room.lastReactionEmoji, room.lastReactionAt) {
        if (room.lastReactionEmoji.isNotBlank()) {
            floatingEmoji = room.lastReactionEmoji
            delay(1900L)
            floatingEmoji = null
        }
    }

    LaunchedEffect(messages.size, showMiniChat) {
        if (showMiniChat) {
            unreadSinceOpen = 0
            lastSeenMsgCount = messages.size
        } else if (messages.size > lastSeenMsgCount) {
            unreadSinceOpen += (messages.size - lastSeenMsgCount)
            lastSeenMsgCount = messages.size
        }
    }

    DisposableEffect(room.id) {
        onDispose { manager.release() }
    }

    val participants = remember(room.participantUids, myUid) {
        (listOf(myUid) + room.participantUids).distinct().take(6)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(SignalGreen))
                        Text(
                            "LIVE ROOM · ${participants.size}/6",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        roomTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFFAFAFA),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF141418),
                    border = BorderStroke(1.dp, Color(0xFF27272A))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Groups, null, tint = Color(0xFFA1A1AA), modifier = Modifier.size(16.dp))
                        Text(
                            "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFAFAFA)
                        )
                    }
                }
            }

            // Adaptive Tile Grid (1, 2, 3-4, 5-6)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val rows = when (participants.size) {
                    1 -> listOf(participants)
                    2 -> listOf(listOf(participants[0]), listOf(participants[1]))
                    else -> participants.chunked(2)
                }
                rows.forEach { rowUsers ->
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowUsers.forEach { uid ->
                            val isMe = uid == myUid
                            val meta = room.participantMeta[uid]
                            val name = if (isMe) "${myProfile?.displayName ?: "You"} (You)" else (meta?.get("name") as? String ?: "Member")
                            val colorHex = (meta?.get("color") as? String) ?: "#EF4444"
                            val peerMuted = if (isMe) muted else (meta?.get("muted") as? Boolean ?: false)
                            val peerCamOn = if (isMe) camOn else (meta?.get("camOn") as? Boolean ?: false)
                            val track = if (isMe) localVideoTrack else remoteTracks[uid]

                            Surface(
                                modifier = Modifier.weight(1f).fillMaxSize(),
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xFF141418),
                                border = BorderStroke(
                                    width = if (!peerMuted) 1.5.dp else 1.dp,
                                    color = if (!peerMuted) SignalGreen.copy(alpha = 0.55f) else Color(0xFF27272A)
                                )
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (peerCamOn && track != null) {
                                        AndroidView(
                                            factory = { ctx ->
                                                SurfaceViewRenderer(ctx).apply {
                                                    init(manager.eglBase.eglBaseContext, null)
                                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                                    setMirror(isMe)
                                                    setEnableHardwareScaler(true)
                                                    track.addSink(this)
                                                }
                                            },
                                            update = { view ->
                                                view.setMirror(isMe)
                                            },
                                            onRelease = { view ->
                                                runCatching { track.removeSink(view); view.release() }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            LinkoAvatar(
                                                displayName = name,
                                                colorHex = colorHex,
                                                size = 64.dp,
                                                avatarBase64 = userAvatars[uid]
                                            )
                                        }
                                    }

                                    // Name & mic status pill
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xB809090B)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (peerMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                                contentDescription = null,
                                                tint = if (peerMuted) LinkoRed else SignalGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFAFAFA),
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
            }

            // Reactions strip when toggled
            AnimatedVisibility(visible = showReactionsBar, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF141418),
                        border = BorderStroke(1.dp, Color(0xFF27272A))
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            CALL_REACTIONS.forEach { emoji ->
                                IconButton(
                                    onClick = {
                                        viewModel.sendGroupCallReaction(room.id, emoji)
                                        showReactionsBar = false
                                    }
                                ) {
                                    Text(emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Controls dock
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF141418),
                border = BorderStroke(1.dp, Color(0xFF27272A))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            muted = !muted
                            manager.setMuted(muted)
                            viewModel.updateGroupParticipantMeta(room.id, muted, camOn)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(if (muted) LinkoRed else Color(0xFF27272A), CircleShape)
                    ) {
                        Icon(if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic, "Toggle mic", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            camOn = !camOn
                            if (camOn && !hasCamPermission) permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            manager.setCameraEnabled(camOn)
                            viewModel.updateGroupParticipantMeta(room.id, muted, camOn)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(if (camOn) Color(0xFFFAFAFA) else Color(0xFF27272A), CircleShape)
                    ) {
                        Icon(
                            if (camOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                            "Toggle camera",
                            tint = if (camOn) Color(0xFF09090B) else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            speaker = !speaker
                            manager.setSpeaker(speaker)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(if (speaker) Color(0xFFFAFAFA) else Color(0xFF27272A), CircleShape)
                    ) {
                        Icon(Icons.Outlined.VolumeUp, "Speaker", tint = if (speaker) Color(0xFF09090B) else Color.White)
                    }
                    IconButton(
                        onClick = { showReactionsBar = !showReactionsBar },
                        modifier = Modifier.size(48.dp).background(Color(0xFF27272A), CircleShape)
                    ) {
                        Icon(Icons.Outlined.Mood, "Send reaction", tint = Color.White)
                    }
                    Box {
                        IconButton(
                            onClick = { showMiniChat = !showMiniChat },
                            modifier = Modifier
                                .size(48.dp)
                                .background(if (showMiniChat) SignalGreen else Color(0xFF27272A), CircleShape)
                                .testTag("group_call_mini_chat_button")
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, "In-call chat", tint = Color.White)
                        }
                        if (unreadSinceOpen > 0 && !showMiniChat) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(LinkoRed)
                            )
                        }
                    }
                    if (camOn) {
                        IconButton(
                            onClick = { manager.switchCamera() },
                            modifier = Modifier.size(48.dp).background(Color(0xFF27272A), CircleShape)
                        ) {
                            Icon(Icons.Outlined.Cameraswitch, "Flip camera", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                viewModel.leaveGroupCall(room.id)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(LinkoRed, CircleShape)
                            .testTag("leave_group_room_button")
                    ) {
                        Icon(Icons.Outlined.CallEnd, "Leave room", tint = Color.White)
                    }
                }
            }
        }

        // Floating reaction burst
        floatingEmoji?.let { emoji ->
            val rise by animateFloatAsState(targetValue = 1f, animationSpec = tween(1600), label = "grpEmoji")
            Text(
                text = emoji,
                fontSize = 54.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-120 - 140 * rise).dp)
                    .alpha((1f - rise * 0.85f).coerceIn(0f, 1f))
            )
        }

        // In-call Mini Chat drawer
        InCallMiniChatSheet(
            visible = showMiniChat,
            title = roomTitle,
            messages = messages,
            decrypted = decrypted,
            myUid = myUid,
            onSend = { text -> activeConv?.let { viewModel.sendTextMessage(it, text) } },
            onDismiss = { showMiniChat = false },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
