package com.example.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/**
 * Peer-to-peer WebRTC DTLS-SRTP media engine wired to Firestore SDP/ICE signaling.
 * Includes ICE candidate buffering, SDP state guards, main-thread callbacks,
 * Android 12+ speaker routing, and front/back camera switching.
 */
class LinkoWebRtcManager(
    private val context: Context,
    private val onLocalIceCandidate: (IceCandidate) -> Unit,
    private val onLocalVideoTrack: (VideoTrack?) -> Unit = {},
    private val onRemoteVideoTrack: (VideoTrack?) -> Unit,
    private val onConnectionState: (String) -> Unit = {}
) {
    val eglBase: EglBase = EglBase.create()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    var localVideoTrack: VideoTrack? = null
        private set
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    @Volatile
    private var isStarted = false
    @Volatile
    private var isReleased = false
    @Volatile
    private var remoteDescriptionSet = false
    @Volatile
    private var offerCreated = false
    @Volatile
    private var answerCreated = false
    @Volatile
    private var remoteAnswerApplied = false
    @Volatile
    private var isVideoCall = false

    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private val seenCandidateKeys = mutableSetOf<String>()

    fun start(isVideo: Boolean, hasMicPermission: Boolean, hasCameraPermission: Boolean): Boolean {
        if (isStarted || isReleased) return isStarted
        isVideoCall = isVideo
        return try {
            synchronized(initLock) {
                if (!factoryInitialized) {
                    val initOptions = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOptions)
                    factoryInitialized = true
                }
            }

            factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
                .createPeerConnectionFactory()

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            peerConnection = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    val label = when (state) {
                        PeerConnection.IceConnectionState.CHECKING -> "Connecting…"
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> "Connected"
                        PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnecting…"
                        PeerConnection.IceConnectionState.FAILED -> "Connection failed"
                        PeerConnection.IceConnectionState.CLOSED -> "Ended"
                        else -> "Connecting…"
                    }
                    postMain { onConnectionState(label) }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null && !isReleased) {
                        postMain { onLocalIceCandidate(candidate) }
                    }
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {
                    val vt = stream?.videoTracks?.firstOrNull()
                    if (vt != null && !isReleased) {
                        postMain { onRemoteVideoTrack(vt) }
                    }
                }
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(channel: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack && !isReleased) {
                        postMain { onRemoteVideoTrack(track) }
                    }
                }
            }) ?: return false

            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            if (hasMicPermission) {
                audioSource = factory?.createAudioSource(MediaConstraints())
                localAudioTrack = factory?.createAudioTrack("LINKO_AUDIO", audioSource)
                localAudioTrack?.let { peerConnection?.addTrack(it, listOf("LINKO_STREAM")) }
            }

            if (isVideo && hasCameraPermission) {
                startCamera()
            }

            isStarted = true
            true
        } catch (e: Exception) {
            Log.e("WebRTC", "Failed to initialize WebRTC: ${e.message}")
            postMain { onConnectionState("Media error") }
            false
        }
    }

    private fun startCamera() {
        try {
            val enumerator = Camera2Enumerator(context)
            val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull() ?: return
            val capturer = enumerator.createCapturer(deviceName, null) ?: return
            videoCapturer = capturer
            surfaceTextureHelper = SurfaceTextureHelper.create("LinkoCaptureThread", eglBase.eglBaseContext)
            videoSource = factory?.createVideoSource(capturer.isScreencast)
            capturer.initialize(surfaceTextureHelper, context, videoSource?.capturerObserver)
            capturer.startCapture(640, 480, 24)
            localVideoTrack = factory?.createVideoTrack("LINKO_VIDEO", videoSource)
            localVideoTrack?.let { track ->
                peerConnection?.addTrack(track, listOf("LINKO_STREAM"))
                postMain { onLocalVideoTrack(track) }
            }
        } catch (e: Exception) {
            Log.w("WebRTC", "Camera start failed: ${e.message}")
        }
    }

    fun switchCamera() {
        try {
            videoCapturer?.switchCamera(null)
        } catch (e: Exception) {
            Log.w("WebRTC", "Camera switch failed: ${e.message}")
        }
    }

    fun createOffer(onSdpReady: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (offerCreated || isReleased) return
        offerCreated = true
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null || isReleased) return
                pc.setLocalDescription(SimpleSdpObserver(), sdp)
                postMain { onSdpReady(sdp.description) }
            }

            override fun onCreateFailure(error: String?) {
                offerCreated = false
                Log.w("WebRTC", "Offer failed: $error")
            }
        }, constraints)
    }

    fun acceptOfferAndCreateAnswer(offerSdp: String, onAnswerReady: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (answerCreated || isReleased) return
        answerCreated = true
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (isReleased) return
                remoteDescriptionSet = true
                flushPendingIceCandidates()
                val constraints = MediaConstraints()
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null || isReleased) return
                        pc.setLocalDescription(SimpleSdpObserver(), answer)
                        postMain { onAnswerReady(answer.description) }
                    }

                    override fun onCreateFailure(error: String?) {
                        answerCreated = false
                        Log.w("WebRTC", "Answer failed: $error")
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                answerCreated = false
                Log.w("WebRTC", "Set remote offer failed: $error")
            }
        }, remoteOffer)
    }

    fun setRemoteAnswer(answerSdp: String) {
        val pc = peerConnection ?: return
        if (remoteAnswerApplied || isReleased) return
        remoteAnswerApplied = true
        pc.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    remoteDescriptionSet = true
                    flushPendingIceCandidates()
                }

                override fun onSetFailure(error: String?) {
                    remoteAnswerApplied = false
                    Log.w("WebRTC", "Set remote answer failed: $error")
                }
            },
            SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        )
    }

    fun addIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val key = "$sdpMid:$sdpMLineIndex:$candidate"
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        synchronized(pendingIceCandidates) {
            if (!seenCandidateKeys.add(key)) return
            if (!remoteDescriptionSet || peerConnection == null) {
                pendingIceCandidates.add(ice)
                return
            }
        }
        try {
            peerConnection?.addIceCandidate(ice)
        } catch (_: Exception) {
        }
    }

    private fun flushPendingIceCandidates() {
        val toFlush: List<IceCandidate>
        synchronized(pendingIceCandidates) {
            toFlush = pendingIceCandidates.toList()
            pendingIceCandidates.clear()
        }
        toFlush.forEach { ice ->
            try {
                peerConnection?.addIceCandidate(ice)
            } catch (_: Exception) {
            }
        }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setSpeaker(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (enabled) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                    return
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        } catch (_: Exception) {
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    /** Queries WebRTC stats for the active candidate-pair round-trip latency in milliseconds. */
    fun pollRttMs(onResult: (Long?) -> Unit) {
        val pc = peerConnection ?: run {
            postMain { onResult(null) }
            return
        }
        try {
            pc.getStats { report ->
                var foundRttMs: Long? = null
                report.statsMap.values.forEach { stats ->
                    if (stats.type == "candidate-pair") {
                        val state = stats.members["state"]?.toString()
                        val nominated = stats.members["nominated"] as? Boolean ?: false
                        if (state == "succeeded" || nominated) {
                            val rttSec = (stats.members["currentRoundTripTime"] as? Number)?.toDouble()
                            if (rttSec != null && rttSec >= 0.0) {
                                foundRttMs = (rttSec * 1000.0).toLong()
                            }
                        }
                    }
                }
                postMain { onResult(foundRttMs) }
            }
        } catch (_: Exception) {
            postMain { onResult(null) }
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
            surfaceTextureHelper?.dispose()
            localVideoTrack?.dispose()
            videoSource?.dispose()
            localAudioTrack?.dispose()
            audioSource?.dispose()
            peerConnection?.close()
            peerConnection?.dispose()
            factory?.dispose()
            eglBase.release()
        } catch (_: Exception) {
        }
        synchronized(pendingIceCandidates) {
            pendingIceCandidates.clear()
            seenCandidateKeys.clear()
        }
        peerConnection = null
        factory = null
        videoCapturer = null
        localVideoTrack = null
        localAudioTrack = null
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        private val initLock = Any()
        @Volatile
        private var factoryInitialized = false
    }
}
