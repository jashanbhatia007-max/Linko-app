package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.calls.LinkoWebRtcManager
import com.example.data.IncomingCall
import com.example.ui.LinkoViewModel
import com.example.ui.theme.LinkoRed
import com.example.ui.theme.SignalGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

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
    val peerName = if (isOutgoing) call.calleeName else call.callerName
    val peerHandle = if (isOutgoing) call.calleeHandle else call.callerHandle
    val peerColor = if (isOutgoing) call.calleeColor else call.callerColor

    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(isVideo) }
    var cameraEnabled by remember { mutableStateOf(isVideo) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var remoteVideoTrack by remember { mutableStateOf<VideoTrack?>(null) }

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
            onRemoteVideoTrack = { track -> remoteVideoTrack = track },
            onConnected = {},
            onDisconnected = {}
        )
    }

    LaunchedEffect(call.id, call.status) {
        if (call.status == "accepted") {
            webRtc.start(isVideo)
            webRtc.setSpeaker(speaker)
            if (isOutgoing) {
                webRtc.createOffer { sdp ->
                    scope.launch { viewModel.chatRepo.updateCallStatus(call.id, "accepted", offerSdp = sdp) }
                }
            }
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    LaunchedEffect(call.offerSdp, call.status) {
        if (!isOutgoing && call.status == "accepted" && !call.offerSdp.isNullOrBlank()) {
            webRtc.acceptOfferAndCreateAnswer(call.offerSdp) { answer ->
                scope.launch { viewModel.chatRepo.updateCallStatus(call.id, "accepted", answerSdp = answer) }
            }
        }
    }

    LaunchedEffect(call.answerSdp, call.status) {
        if (isOutgoing && call.status == "accepted" && !call.answerSdp.isNullOrBlank()) {
            webRtc.setRemoteAnswer(call.answerSdp)
        }
    }

    LaunchedEffect(call.id) {
        viewModel.chatRepo.observeIceCandidates(call.id, myUid).collect { list ->
            list.filter { it.senderUid != myUid }.forEach { c ->
                webRtc.addIceCandidate(c.sdpMid, c.sdpMLineIndex, c.candidate)
            }
        }
    }

    DisposableEffect(call.id) {
        onDispose { webRtc.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (isVideo && remoteVideoTrack != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtc.eglBase.eglBaseContext, null)
                        remoteVideoTrack?.addSink(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LinkoEyebrow(
                    text = if (isVideo) "WebRTC Video · DTLS-SRTP" else "WebRTC Voice · DTLS-SRTP",
                    dotColor = if (call.status == "accepted") SignalGreen else LinkoRed
                )
                Spacer(Modifier.height(28.dp))
                LinkoAvatar(displayName = peerName, colorHex = peerColor, size = 104.dp)
                Spacer(Modifier.height(18.dp))
                Text(peerName, style = MaterialTheme.typography.displayMedium, color = Color.White)
                if (peerHandle.isNotBlank()) {
                    Text("@$peerHandle", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.65f))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (call.status) {
                        "ringing" -> if (isOutgoing) "Ringing… (45s timeout)" else "Incoming ${call.callType} call…"
                        "accepted" -> String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                        "missed" -> "No answer · Missed call"
                        "declined" -> "Call declined"
                        else -> "Call ended"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (call.status == "accepted") SignalGreen else Color.White.copy(alpha = 0.75f)
                )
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
