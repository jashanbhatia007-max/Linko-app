package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.calls.LinkoTonePlayer
import com.example.calls.LinkoWebRtcManager
import com.example.data.IncomingCall
import com.example.ui.LinkoViewModel
import com.example.ui.theme.LinkoRed
import com.example.ui.theme.SignalGreen
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

private val ONE_TO_ONE_REACTIONS = listOf("❤️", "👍", "😂", "👋")

@Composable
fun CallOverlay(
    call: IncomingCall,
    viewModel: LinkoViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val myUid = viewModel.uid
    val isOutgoing = call.callerUid == myUid
    val isVideo = call.callType == "video"
    val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
    val peerName = if (isOutgoing) call.calleeName else call.callerName
    val peerHandle = if (isOutgoing) call.calleeHandle else call.callerHandle
    val peerColor = if (isOutgoing) call.calleeColor else call.callerColor
    val userAvatars by viewModel.userAvatars.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val activeConv = remember(conversations, call.conversationId) {
        conversations.firstOrNull { it.id == call.conversationId }
    }
    val messages by viewModel.activeMessages.collectAsState()
    val decrypted by viewModel.decryptedMap.collectAsState()
    LaunchedEffect(peerUid) { viewModel.ensureUserAvatar(peerUid) }

    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(isVideo) }
    var cameraEnabled by remember { mutableStateOf(isVideo) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var connectionLabel by remember { mutableStateOf("Connecting…") }
    var rttMs by remember { mutableStateOf<Long?>(null) }
    var localVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var remoteVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var webrtcReady by remember(call.id) { mutableStateOf(false) }
    var swapVideoViews by remember(call.id) { mutableStateOf(false) }
    var pipOffsetX by remember(call.id) { mutableFloatStateOf(0f) }
    var pipOffsetY by remember(call.id) { mutableFloatStateOf(0f) }
    var showMiniChat by remember { mutableStateOf(false) }
    var showReactionsBar by remember { mutableStateOf(false) }
    var floatingEmoji by remember { mutableStateOf<String?>(null) }
    var unreadSinceOpen by remember { mutableIntStateOf(0) }
    var lastSeenMsgCount by remember { mutableIntStateOf(messages.size) }

    var playingPeerTune by remember(call.id) { mutableStateOf<com.example.data.PeerCallerTune?>(null) }
    val callerTunePlayer = remember(call.id) { LinkoTonePlayer() }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionsAsked by remember(call.id) { mutableStateOf(false) }
    var permissionsResolved by remember(call.id) { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        hasCameraPermission = results[Manifest.permission.CAMERA]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        permissionsResolved = true
        if (!hasMicPermission) {
            viewModel.showToast("Microphone permission is required for calls.")
        }
        if (isVideo && !hasCameraPermission) {
            viewModel.showToast("Camera permission denied — continuing with voice.")
        }
    }

    LaunchedEffect(call.id) {
        if (!permissionsAsked) {
            permissionsAsked = true
            val needed = buildList {
                if (!hasMicPermission) add(Manifest.permission.RECORD_AUDIO)
                if (isVideo && !hasCameraPermission) add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (needed.isNotEmpty()) {
                permissionLauncher.launch(needed.toTypedArray())
            } else {
                permissionsResolved = true
            }
        }
    }

    val webRtc = remember(call.id) {
        LinkoWebRtcManager(
            context = context,
            onLocalIceCandidate = { cand ->
                scope.launch {
                    viewModel.chatRepo.sendIceCandidate(
                        call.id, call.memberUids, cand.sdpMid ?: "0", cand.sdpMLineIndex, cand.sdp
                    )
                }
            },
            onLocalVideoTrack = { track -> localVideoTrack = track },
            onRemoteVideoTrack = { track -> remoteVideoTrack = track },
            onConnectionState = { label -> connectionLabel = label }
        )
    }

    LaunchedEffect(call.id, call.status, permissionsResolved, hasMicPermission, hasCameraPermission) {
        if (permissionsResolved && call.status == "accepted" && !webrtcReady) {
            val started = webRtc.start(
                isVideo = isVideo,
                hasMicPermission = hasMicPermission,
                hasCameraPermission = hasCameraPermission
            )
            if (started) {
                webRtc.setSpeaker(speaker)
                webrtcReady = true
                if (isOutgoing) {
                    webRtc.createOffer { sdp ->
                        scope.launch { viewModel.chatRepo.updateCallStatus(call.id, "accepted", offerSdp = sdp) }
                    }
                }
            }
        }
    }

    // Call timer + RTT quality polling every 3s while accepted
    LaunchedEffect(call.id, call.status, webrtcReady) {
        if (call.status == "accepted") {
            while (true) {
                delay(1000L)
                elapsedSec++
                if (webrtcReady && elapsedSec % 3 == 0) {
                    webRtc.pollRttMs { ms -> rttMs = ms }
                }
            }
        }
    }

    LaunchedEffect(webrtcReady, call.offerSdp, call.status) {
        if (webrtcReady && !isOutgoing && call.status == "accepted" && !call.offerSdp.isNullOrBlank()) {
            webRtc.acceptOfferAndCreateAnswer(call.offerSdp) { answer ->
                scope.launch { viewModel.chatRepo.updateCallStatus(call.id, "accepted", answerSdp = answer) }
            }
        }
    }

    LaunchedEffect(webrtcReady, call.answerSdp, call.status) {
        if (webrtcReady && isOutgoing && call.status == "accepted" && !call.answerSdp.isNullOrBlank()) {
            webRtc.setRemoteAnswer(call.answerSdp)
        }
    }

    LaunchedEffect(call.id) {
        try {
            viewModel.chatRepo.observeIceCandidates(call.id, myUid).collect { list ->
                list.filter { it.senderUid != myUid }.forEach { cand ->
                    webRtc.addIceCandidate(cand.sdpMid, cand.sdpMLineIndex, cand.candidate)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    // Caller tune while ringing
    LaunchedEffect(call.id, call.status, isOutgoing, speaker) {
        if (isOutgoing && call.status == "ringing") {
            val peerTune = playingPeerTune ?: viewModel.fetchPeerCallerTune(peerUid).also {
                playingPeerTune = it
            }
            val usage = if (speaker) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_VOICE_COMMUNICATION
            val clipFile = peerTune.localClipFile
            if (clipFile != null && clipFile.exists()) {
                callerTunePlayer.playCustomFile(
                    context = context.applicationContext,
                    file = clipFile,
                    looping = true,
                    usage = usage,
                    volume = 0.85f
                )
            } else {
                callerTunePlayer.playCallerTuneAsync(
                    context = context.applicationContext,
                    tuneId = peerTune.tuneId,
                    looping = true,
                    usage = usage,
                    volume = 0.78f
                )
            }
        } else {
            callerTunePlayer.stop()
        }
    }

    // Floating reaction animation on incoming/outgoing burst
    LaunchedEffect(call.lastReactionEmoji, call.lastReactionAt) {
        if (call.lastReactionEmoji.isNotBlank()) {
            floatingEmoji = call.lastReactionEmoji
            delay(1900L)
            floatingEmoji = null
        }
    }

    // Unread mini chat counter
    LaunchedEffect(messages.size, showMiniChat) {
        if (showMiniChat) {
            unreadSinceOpen = 0
            lastSeenMsgCount = messages.size
        } else if (messages.size > lastSeenMsgCount) {
            unreadSinceOpen += (messages.size - lastSeenMsgCount)
            lastSeenMsgCount = messages.size
        }
    }

    DisposableEffect(call.id) {
        onDispose {
            callerTunePlayer.stop()
            webRtc.release()
        }
    }

    val showingRemoteVideo = isVideo && remoteVideoTrack != null
    val primaryTrack = if (swapVideoViews && localVideoTrack != null) localVideoTrack else remoteVideoTrack
    val pipTrack = if (swapVideoViews && remoteVideoTrack != null) remoteVideoTrack else localVideoTrack
    val primaryIsMirror = swapVideoViews && localVideoTrack != null
    val pipIsMirror = !swapVideoViews

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Fullscreen primary video surface
        if (showingRemoteVideo && primaryTrack != null) {
            var remoteRenderer by remember(call.id, primaryTrack) { mutableStateOf<SurfaceViewRenderer?>(null) }
            DisposableEffect(primaryTrack, remoteRenderer) {
                val r = remoteRenderer
                if (r != null) primaryTrack.addSink(r)
                onDispose {
                    if (r != null) runCatching { primaryTrack.removeSink(r) }
                }
            }
            DisposableEffect(call.id, primaryTrack) {
                onDispose { runCatching { remoteRenderer?.release() } }
            }
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtc.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setMirror(primaryIsMirror)
                        setEnableHardwareScaler(true)
                        remoteRenderer = this
                    }
                },
                update = { it.setMirror(primaryIsMirror) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Draggable PiP video tile (tap to swap primary/self!)
        if (isVideo && (cameraEnabled || swapVideoViews) && pipTrack != null) {
            var pipRenderer by remember(call.id, pipTrack) { mutableStateOf<SurfaceViewRenderer?>(null) }
            DisposableEffect(pipTrack, pipRenderer) {
                val r = pipRenderer
                if (r != null) pipTrack.addSink(r)
                onDispose {
                    if (r != null) runCatching { pipTrack.removeSink(r) }
                }
            }
            DisposableEffect(call.id, pipTrack) {
                onDispose { runCatching { pipRenderer?.release() } }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 72.dp, end = 16.dp)
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    .size(width = 108.dp, height = 152.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .pointerInput(call.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(-680f, 12f)
                            pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(-120f, 920f)
                        }
                    }
                    .clickable {
                        if (remoteVideoTrack != null && localVideoTrack != null) {
                            swapVideoViews = !swapVideoViews
                        }
                    }
                    .testTag("call_pip_video_tile")
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(webRtc.eglBase.eglBaseContext, null)
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setMirror(pipIsMirror)
                            setZOrderMediaOverlay(true)
                            setEnableHardwareScaler(true)
                            pipRenderer = this
                        }
                    },
                    update = { it.setMirror(pipIsMirror) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header pills (E2E lock + Network Quality bars + Timer)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Outlined.Lock, null, tint = SignalGreen, modifier = Modifier.size(13.dp))
                            Text(
                                text = if (isVideo) "E2E Video" else "E2E Voice",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    if (call.status == "accepted") {
                        NetworkQualityBadge(rttMs = rttMs, connected = connectionLabel == "Connected")
                    }
                }

                // Video upgrade request prompt when peer requests switching voice -> video
                if (!isVideo && call.status == "accepted" && call.videoUpgradeState == "requested") {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xE6141418),
                        border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Videocam, null, tint = SignalGreen, modifier = Modifier.size(18.dp))
                            Text("Switch to video?", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            Button(
                                onClick = {
                                    scope.launch {
                                        viewModel.chatRepo.updateVideoUpgradeState(call.id, "accepted", newCallType = "video")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalGreen, contentColor = Color.Black),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Accept") }
                            TextButton(
                                onClick = {
                                    scope.launch { viewModel.chatRepo.updateVideoUpgradeState(call.id, "declined") }
                                }
                            ) { Text("No", color = Color.White.copy(alpha = 0.7f)) }
                        }
                    }
                }

                if (showingRemoteVideo) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = Color.Black.copy(alpha = 0.48f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(peerName, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                text = String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (connectionLabel == "Connected") SignalGreen else Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(28.dp))
                    LinkoAvatar(
                        displayName = peerName,
                        colorHex = peerColor,
                        size = 104.dp,
                        avatarBase64 = userAvatars[peerUid]
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(peerName, style = MaterialTheme.typography.displayMedium, color = Color.White)
                    if (peerHandle.isNotBlank()) {
                        Text("@$peerHandle", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.65f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when (call.status) {
                            "ringing" -> if (isOutgoing) "Ringing… (45s timeout)" else "Incoming ${call.callType} call…"
                            "accepted" -> "$connectionLabel · ${String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)}"
                            "missed" -> "No answer · Missed call"
                            "declined" -> "Call declined"
                            else -> "Call ended"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (call.status == "accepted") SignalGreen else Color.White.copy(alpha = 0.75f)
                    )
                    if (isOutgoing && call.status == "ringing" && playingPeerTune != null) {
                        val tuneLabel = playingPeerTune!!.title
                        val pulseTransition = rememberInfiniteTransition(label = "callerTunePulse")
                        val pulseAlpha by pulseTransition.animateFloat(
                            initialValue = 0.55f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                            label = "callerTuneAlpha"
                        )
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.MusicNote,
                                    contentDescription = "Caller Tune",
                                    tint = LinkoRed,
                                    modifier = Modifier.size(16.dp).alpha(pulseAlpha)
                                )
                                Text(
                                    text = "Caller Tune · $tuneLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.90f)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom area: incoming ring buttons OR active controls dock
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(visible = showReactionsBar && call.status == "accepted", enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        modifier = Modifier.padding(bottom = 12.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xE6141418),
                        border = BorderStroke(1.dp, Color(0xFF27272A))
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            ONE_TO_ONE_REACTIONS.forEach { emoji ->
                                IconButton(
                                    onClick = {
                                        scope.launch { viewModel.chatRepo.sendCallReaction(call.id, emoji) }
                                        showReactionsBar = false
                                    }
                                ) { Text(emoji, fontSize = 22.sp) }
                            }
                        }
                    }
                }

                if (call.status == "ringing" && !isOutgoing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(
                            onClick = { viewModel.declineCall(call) },
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(LinkoRed)
                                .testTag("decline_call_button")
                        ) {
                            Icon(Icons.Outlined.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(
                            onClick = { viewModel.answerCall(call) },
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(SignalGreen)
                                .testTag("answer_call_button")
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = "Answer", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                } else if (call.status in listOf("missed", "declined", "ended")) {
                    IconButton(
                        onClick = { viewModel.dismissActiveCallOverlay() },
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF27272A))
                    ) {
                        Icon(Icons.Outlined.CallEnd, contentDescription = "Close", tint = Color.White)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallControlButton(
                            icon = if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            active = muted,
                            contentDescription = "Mute",
                            onClick = {
                                muted = !muted
                                webRtc.setMuted(muted)
                            }
                        )
                        CallControlButton(
                            icon = Icons.Outlined.VolumeUp,
                            active = speaker,
                            contentDescription = "Speaker",
                            onClick = {
                                speaker = !speaker
                                webRtc.setSpeaker(speaker)
                            }
                        )
                        if (isVideo) {
                            CallControlButton(
                                icon = if (cameraEnabled) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                active = !cameraEnabled,
                                contentDescription = "Camera",
                                onClick = {
                                    cameraEnabled = !cameraEnabled
                                    webRtc.setCameraEnabled(cameraEnabled)
                                }
                            )
                            CallControlButton(
                                icon = Icons.Outlined.Cameraswitch,
                                active = false,
                                contentDescription = "Switch camera",
                                onClick = { webRtc.switchCamera() }
                            )
                        } else if (call.status == "accepted") {
                            CallControlButton(
                                icon = Icons.Outlined.Videocam,
                                active = call.videoUpgradeState == "requested",
                                contentDescription = "Switch to video",
                                onClick = {
                                    scope.launch {
                                        viewModel.chatRepo.updateVideoUpgradeState(call.id, "requested")
                                        viewModel.showToast("Requested video switch")
                                    }
                                }
                            )
                        }
                        if (call.status == "accepted") {
                            CallControlButton(
                                icon = Icons.Outlined.Mood,
                                active = showReactionsBar,
                                contentDescription = "Send reaction",
                                onClick = { showReactionsBar = !showReactionsBar }
                            )
                            Box {
                                CallControlButton(
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    active = showMiniChat,
                                    contentDescription = "In-call mini chat",
                                    onClick = { showMiniChat = !showMiniChat }
                                )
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
                        }
                        IconButton(
                            onClick = { viewModel.endCall(call) },
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(LinkoRed)
                                .testTag("end_call_button")
                        ) {
                            Icon(Icons.Outlined.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        }

        // Floating reaction burst
        floatingEmoji?.let { emoji ->
            val rise by animateFloatAsState(targetValue = 1f, animationSpec = tween(1600), label = "callEmojiRise")
            Text(
                text = emoji,
                fontSize = 54.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-120 - 150 * rise).dp)
                    .alpha((1f - rise * 0.85f).coerceIn(0f, 1f))
            )
        }

        // Reusable In-Call Mini Chat Drawer
        InCallMiniChatSheet(
            visible = showMiniChat,
            title = peerName,
            messages = messages,
            decrypted = decrypted,
            myUid = myUid,
            onSend = { text -> activeConv?.let { viewModel.sendTextMessage(it, text) } },
            onDismiss = { showMiniChat = false },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun NetworkQualityBadge(rttMs: Long?, connected: Boolean) {
    val barCount = when {
        !connected || rttMs == null -> 1
        rttMs < 120L -> 3
        rttMs < 260L -> 2
        else -> 1
    }
    val tint = when (barCount) {
        3 -> SignalGreen
        2 -> Color(0xFFF59E0B)
        else -> LinkoRed
    }
    Surface(
        color = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            listOf(6.dp, 9.dp, 12.dp).forEachIndexed { idx, h ->
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(h)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (idx < barCount) tint else Color.White.copy(alpha = 0.22f))
                )
            }
            if (rttMs != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    "${rttMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = tint
                )
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) Color.White else Color(0xFF27272A))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.Black else Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}
