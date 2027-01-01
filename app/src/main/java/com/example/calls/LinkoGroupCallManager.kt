package com.example.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.GroupCallSignal
import org.json.JSONObject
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
 * Multi-peer WebRTC mesh manager (up to 6 participants) for LINKO Group Calling Rooms.
 * Creates one DTLS-SRTP PeerConnection per remote UID, using deterministic offerer selection
 * (smaller UID sends offer) to eliminate glare collisions cleanly.
 */
class LinkoGroupCallManager(
    private val context: Context,
    private val myUid: String,
    private val onSendSignal: (toUid: String, signalType: String, payload: String) -> Unit,
    private val onLocalVideoTrack: (VideoTrack?) -> Unit,
    private val onRemoteTracksChanged: (Map<String, VideoTrack?>) -> Unit
) {
    val eglBase: EglBase = EglBase.create()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val peers = mutableMapOf<String, PeerConnection>()
    private val remoteVideoTracks = mutableMapOf<String, VideoTrack?>()
    private val pendingIce = mutableMapOf<String, MutableList<IceCandidate>>()
    private val remoteDescReady = mutableSetOf<String>()

    @Volatile private var started = false
    @Volatile private var released = false

    fun start(isVideo: Boolean, hasMicPermission: Boolean, hasCameraPermission: Boolean): Boolean {
        if (started || released) return started
        return try {
            synchronized(initLock) {
                if (!factoryReady) {
                    val initOptions = PeerConnectionFactory.InitializationOptions
                        .builder(context.applicationContext)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOptions)
                    factoryReady = true
                }
            }

            factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
                .createPeerConnectionFactory()

            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeaker(isVideo)

            if (hasMicPermission) {
                audioSource = factory?.createAudioSource(MediaConstraints())
                localAudioTrack = factory?.createAudioTrack("group_audio_$myUid", audioSource)
                localAudioTrack?.setEnabled(true)
            }

            if (isVideo && hasCameraPermission) {
                startLocalVideo()
            }

            started = true
            true
        } catch (e: Exception) {
            Log.e("GroupWebRTC", "Failed starting group call manager", e)
            false
        }
    }

    private fun startLocalVideo() {
        val f = factory ?: return
        try {
            val enumerator = Camera2Enumerator(context)
            val camName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: return
            videoCapturer = enumerator.createCapturer(camName, null)
            surfaceTextureHelper = SurfaceTextureHelper.create("GroupCapThread", eglBase.eglBaseContext)
            videoSource = f.createVideoSource(videoCapturer!!.isScreencast)
            videoCapturer?.initialize(surfaceTextureHelper, context.applicationContext, videoSource!!.capturerObserver)
            videoCapturer?.startCapture(480, 640, 20)
            localVideoTrack = f.createVideoTrack("group_video_$myUid", videoSource)
            localVideoTrack?.setEnabled(true)
            postMain { onLocalVideoTrack(localVideoTrack) }
        } catch (e: Exception) {
            Log.w("GroupWebRTC", "Camera capture unavailable", e)
        }
    }

    fun syncParticipants(participantUids: List<String>) {
        if (!started || released) return
        val remoteSet = participantUids.filter { it != myUid }.toSet()

        // Tear down connections for users who left.
        val departed = peers.keys.filter { it !in remoteSet }
        departed.forEach { uid ->
            runCatching { peers.remove(uid)?.close() }
            remoteVideoTracks.remove(uid)
            pendingIce.remove(uid)
            remoteDescReady.remove(uid)
        }
        if (departed.isNotEmpty()) emitRemoteTracks()

        // Create PeerConnections for new participants.
        remoteSet.forEach { remoteUid ->
            if (!peers.containsKey(remoteUid)) {
                val pc = createPeerConnection(remoteUid) ?: return@forEach
                peers[remoteUid] = pc
                // Deterministic glare avoidance: lexicographically smaller UID initiates offer.
                if (myUid < remoteUid) {
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                    }
                    pc.createOffer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(sdp: SessionDescription?) {
                            if (sdp == null) return
                            pc.setLocalDescription(SimpleSdpObserver(), sdp)
                            onSendSignal(remoteUid, "offer", sdp.description)
                        }
                    }, constraints)
                }
            }
        }
    }

    fun handleSignal(signal: GroupCallSignal) {
        if (!started || released || signal.fromUid == myUid) return
        val remoteUid = signal.fromUid
        val pc = peers.getOrPut(remoteUid) {
            createPeerConnection(remoteUid) ?: return
        }

        when (signal.signalType) {
            "offer" -> {
                pc.setRemoteDescription(
                    object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            remoteDescReady.add(remoteUid)
                            flushIce(remoteUid, pc)
                            val constraints = MediaConstraints().apply {
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                            }
                            pc.createAnswer(object : SimpleSdpObserver() {
                                override fun onCreateSuccess(sdp: SessionDescription?) {
                                    if (sdp == null) return
                                    pc.setLocalDescription(SimpleSdpObserver(), sdp)
                                    onSendSignal(remoteUid, "answer", sdp.description)
                                }
                            }, constraints)
                        }
                    },
                    SessionDescription(SessionDescription.Type.OFFER, signal.payload)
                )
            }
            "answer" -> {
                pc.setRemoteDescription(
                    object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            remoteDescReady.add(remoteUid)
                            flushIce(remoteUid, pc)
                        }
                    },
                    SessionDescription(SessionDescription.Type.ANSWER, signal.payload)
                )
            }
            "ice" -> {
                runCatching {
                    val obj = JSONObject(signal.payload)
                    val ice = IceCandidate(
                        obj.optString("sdpMid"),
                        obj.optInt("sdpMLineIndex", 0),
                        obj.optString("candidate")
                    )
                    if (remoteDescReady.contains(remoteUid)) {
                        pc.addIceCandidate(ice)
                    } else {
                        pendingIce.getOrPut(remoteUid) { mutableListOf() }.add(ice)
                    }
                }
            }
        }
    }

    private fun createPeerConnection(remoteUid: String): PeerConnection? {
        val f = factory ?: return null
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = f.createPeerConnection(cfg, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val payload = JSONObject().apply {
                    put("sdpMid", candidate.sdpMid ?: "")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("candidate", candidate.sdp)
                }.toString()
                onSendSignal(remoteUid, "ice", payload)
            }
            override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTracks[remoteUid] = track
                    emitRemoteTracks()
                }
            }
            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let { track ->
                    remoteVideoTracks[remoteUid] = track
                    emitRemoteTracks()
                }
            }
            override fun onRemoveStream(stream: MediaStream?) {
                remoteVideoTracks.remove(remoteUid)
                emitRemoteTracks()
            }
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(arr: Array<out IceCandidate>?) {}
            override fun onDataChannel(dc: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("group_stream_$myUid")) }
        localVideoTrack?.let { pc.addTrack(it, listOf("group_stream_$myUid")) }
        return pc
    }

    private fun flushIce(remoteUid: String, pc: PeerConnection) {
        val queued = pendingIce.remove(remoteUid) ?: return
        queued.forEach { runCatching { pc.addIceCandidate(it) } }
    }

    private fun emitRemoteTracks() {
        val snapshot = remoteVideoTracks.toMap()
        postMain { onRemoteTracksChanged(snapshot) }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (enabled && localVideoTrack == null) {
            startLocalVideo()
        } else {
            localVideoTrack?.setEnabled(enabled)
        }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun setSpeaker(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (enabled) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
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

    fun release() {
        if (released) return
        released = true
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioManager.clearCommunicationDevice()
            audioManager.mode = AudioManager.MODE_NORMAL
        }
        peers.values.forEach { runCatching { it.close(); it.dispose() } }
        peers.clear()
        remoteVideoTracks.clear()
        pendingIce.clear()
        remoteDescReady.clear()
        runCatching { videoCapturer?.stopCapture(); videoCapturer?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        runCatching { localVideoTrack?.dispose(); videoSource?.dispose() }
        runCatching { localAudioTrack?.dispose(); audioSource?.dispose() }
        runCatching { factory?.dispose(); eglBase.release() }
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
        @Volatile private var factoryReady = false
    }
}
