package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import android.media.AudioAttributes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.ui.draw.alpha
import com.example.calls.LinkoToneCatalog
import com.example.calls.LinkoTonePlayer
import com.example.calls.LinkoWebRtcManager
import com.example.data.IncomingCall
import com.example.ui.LinkoViewModel
import com.example.ui.theme.LinkoRed
import com.example.ui.theme.SignalGreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.Locale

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
    LaunchedEffect(peerUid) { viewModel.ensureUserAvatar(peerUid) }

    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(isVideo) }
    var cameraEnabled by remember { mutableStateOf(isVideo) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var connectionLabel by remember { mutableStateOf("Connecting…") }
    var localVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var remoteVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var webrtcReady by remember(call.id) { mutableStateOf(false) }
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

    // Start WebRTC once call is accepted AND permission prompt has settled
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

    // Call timer runs while accepted
    LaunchedEffect(call.id, call.status) {
        if (call.status == "accepted") {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    // Callee answers ONLY after WebRTC is initialized (never drops early offerSdp!)
    LaunchedEffect(webrtcReady, call.offerSdp, call.status) {
        if (webrtcReady && !isOutgoing && call.status == "accepted" && !call.offerSdp.isNullOrBlank()) {
            webRtc.acceptOfferAndCreateAnswer(call.offerSdp) { answer ->
                scope.launch { viewModel.chatRepo.updateCallStatus(call.id, "accepted", answerSdp = answer) }
            }
        }
    }

    // Caller sets remote answer once WebRTC is ready
    LaunchedEffect(webrtcReady, call.answerSdp, call.status) {
        if (webrtcReady && isOutgoing && call.status == "accepted" && !call.answerSdp.isNullOrBlank()) {
            webRtc.setRemoteAnswer(call.answerSdp)
        }
    }

    // Observe remote ICE candidates (buffered safely inside WebRTC manager until remote SDP is set)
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

    // Play the callee's chosen Caller Tune (custom trimmed clip OR built-in) while waiting for them to answer.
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

    DisposableEffect(call.id) {
        onDispose {
            callerTunePlayer.stop()
            webRtc.release()
        }
    }

    val showingRemoteVideo = isVideo && remoteVideoTrack != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Fullscreen remote video surface
        if (showingRemoteVideo) {
            val activeRemote = remoteVideoTrack
            var remoteRenderer by remember(call.id) { mutableStateOf<SurfaceViewRenderer?>(null) }
            DisposableEffect(activeRemote, remoteRenderer) {
                val r = remoteRenderer
                val t = activeRemote
                if (r != null && t != null) {
                    t.addSink(r)
                }
                onDispose {
                    if (r != null && t != null) {
                        try { t.removeSink(r) } catch (_: Exception) {}
                    }
                }
            }
            DisposableEffect(call.id) {
                onDispose {
                    try { remoteRenderer?.release() } catch (_: Exception) {}
                }
            }
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtc.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        remoteRenderer = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Local camera PiP self-preview
        if (isVideo && cameraEnabled && localVideoTrack != null) {
            val activeLocal = localVideoTrack
            var localRenderer by remember(call.id) { mutableStateOf<SurfaceViewRenderer?>(null) }
            DisposableEffect(activeLocal, localRenderer) {
                val r = localRenderer
                val t = activeLocal
                if (r != null && t != null) {
                    t.addSink(r)
                }
                onDispose {
                    if (r != null && t != null) {
                        try { t.removeSink(r) } catch (_: Exception) {}
                    }
                }
            }
            DisposableEffect(call.id) {
                onDispose {
                    try { localRenderer?.release() } catch (_: Exception) {}
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 16.dp)
                    .size(width = 104.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(webRtc.eglBase.eglBaseContext, null)
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setMirror(true)
                            setZOrderMediaOverlay(true)
                            setEnableHardwareScaler(true)
                            localRenderer = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LinkoEyebrow(
                    text = if (isVideo) "WebRTC Video · DTLS-SRTP" else "WebRTC Voice · DTLS-SRTP",
                    dotColor = if (call.status == "accepted") SignalGreen else LinkoRed
                )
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
                                text = if (connectionLabel == "Connected") {
                                    String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                                } else {
                                    "$connectionLabel · ${String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)}"
                                },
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
                            animationSpec = infiniteRepeatable(
                                animation = tween(750),
                                repeatMode = RepeatMode.Reverse
                            ),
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
                                    modifier = Modifier
                                        .size(16.dp)
                                        .alpha(pulseAlpha)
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
                    }
                    IconButton(
                        onClick = { viewModel.endCall(call) },
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(LinkoRed)
                            .testTag("end_call_button")
                    ) {
                        Icon(Icons.Outlined.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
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
            .size(54.dp)
            .clip(CircleShape)
            .background(if (active) Color.White else Color(0xFF27272A))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.Black else Color.White,
            modifier = Modifier.size(24.dp)
        )
    }
}
