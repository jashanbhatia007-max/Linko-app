package com.example.mesh

import android.content.Context
import com.example.data.CompressedMedia
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LinkoMeshEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = MeshMessageStore(context)
    private val seenPacketIds = LinkedHashSet<String>()
    private val knownPublicKeys = ConcurrentHashMap<String, String>()
    private val maxSeenIds = 1000
    private val myPublicKey: String by lazy { MeshCrypto.myPublicKeyBase64(context) }

    private val _state = MutableStateFlow(
        MeshState(
            messages = store.load().also { saved ->
                saved.forEach { seenPacketIds.add(it.id) }
            }
        )
    )
    val state: StateFlow<MeshState> = _state.asStateFlow()

    private val btTransport = BluetoothMeshTransport(
        context = context,
        scope = scope,
        onPacketReceived = { fromKey, pkt -> handleIncomingPacket(fromKey, pkt) },
        onStateChanged = { syncState() },
        onLog = { msg -> setStatus(msg) }
    )

    private val wifiTransport = WifiDirectMeshTransport(
        context = context,
        scope = scope,
        onPacketReceived = { fromKey, pkt -> handleIncomingPacket(fromKey, pkt) },
        onStateChanged = { syncState() },
        onLog = { msg -> setStatus(msg) },
        helloPacketProvider = { buildHelloPacket(MeshTransport.WIFI) }
    )

    private var currentIdentity: MeshIdentity = MeshIdentity.localFallback(context)

    fun configureIdentity(identity: MeshIdentity, defaultTtl: Int = 5) {
        currentIdentity = identity
        _state.update {
            it.copy(
                identity = identity,
                activeTtl = defaultTtl.coerceIn(1, 10)
            )
        }
    }

    fun setActiveTtl(ttl: Int) {
        _state.update { it.copy(activeTtl = ttl.coerceIn(1, 10)) }
    }

    fun selectTarget(targetId: String) {
        _state.update { it.copy(selectedTargetId = targetId.ifBlank { MeshPacket.TARGET_BROADCAST }) }
    }

    fun setBackgroundAlertsEnabled(enabled: Boolean) {
        _state.update { it.copy(backgroundAlertsEnabled = enabled) }
        if (enabled && _state.value.isActive) {
            MeshForegroundService.startOrUpdate(context, serviceStatusLine())
        } else if (!enabled) {
            MeshForegroundService.stop(context)
        }
    }

    fun dismissSosAlert() {
        _state.update { it.copy(activeSosAlert = null) }
    }

    fun hasEncryptionKeyFor(linkoId: String): Boolean {
        return !knownPublicKeys[linkoId].isNullOrBlank()
    }

    fun startMesh() {
        if (_state.value.isActive) return
        _state.update {
            it.copy(
                isActive = true,
                identity = currentIdentity,
                statusNote = "Mesh active · listening nearby"
            )
        }
        btTransport.start()
        wifiTransport.start()
        if (_state.value.backgroundAlertsEnabled) {
            MeshForegroundService.startOrUpdate(context, serviceStatusLine())
        }
        syncState()
    }

    fun stopMesh() {
        btTransport.stop()
        wifiTransport.stop()
        MeshForegroundService.stop(context)
        _state.update {
            it.copy(
                isActive = false,
                btScanning = false,
                wifiDirectScanning = false,
                wifiDirectConnected = false,
                wifiDirectRole = "",
                statusNote = "Mesh paused"
            )
        }
        syncState()
    }

    fun scanBluetooth() {
        if (!_state.value.isActive) startMesh()
        btTransport.startDiscovery()
        syncState()
    }

    fun scanWifiDirect() {
        if (!_state.value.isActive) startMesh()
        wifiTransport.startDiscovery()
        syncState()
    }

    fun refreshPairedBluetooth() {
        btTransport.refreshPairedDevices()
        syncState()
    }

    fun connectPeer(peer: MeshPeer) {
        if (!_state.value.isActive) startMesh()
        when (peer.transport) {
            MeshTransport.BT -> btTransport.connectTo(peer.address, buildHelloPacket(MeshTransport.BT))
            MeshTransport.WIFI -> wifiTransport.connectTo(peer.address)
        }
    }

    fun sendHelloAll() {
        if (!_state.value.isActive) return
        btTransport.broadcastPacket(buildHelloPacket(MeshTransport.BT))
        wifiTransport.broadcastPacket(buildHelloPacket(MeshTransport.WIFI))
    }

    fun sendMessage(rawText: String, targetId: String = _state.value.selectedTargetId): Boolean {
        val clean = rawText.trim()
        if (clean.isEmpty()) return false
        if (!_state.value.isActive) startMesh()

        val id = currentIdentity
        val isDirect = targetId != MeshPacket.TARGET_BROADCAST
        val peerPub = if (isDirect) knownPublicKeys[targetId] else null
        val cipher = if (!peerPub.isNullOrBlank()) MeshCrypto.encrypt(context, peerPub, clean) else null
        val isEncrypted = cipher != null

        val localPacket = MeshPacket(
            kind = MeshPacket.KIND_CHAT,
            originId = id.linkoId,
            originHandle = id.handle,
            originName = id.displayName,
            originColor = id.colorHex,
            targetId = targetId,
            text = clean,
            timestampMs = System.currentTimeMillis(),
            ttl = _state.value.activeTtl,
            hops = 0,
            transport = preferredTransport(),
            path = listOf(id.linkoId),
            encrypted = isEncrypted,
            publicKeyBase64 = myPublicKey
        )
        markSeen(localPacket.id)
        appendMessage(localPacket)

        val wirePacket = if (isEncrypted) {
            localPacket.copy(text = cipher!!)
        } else {
            localPacket
        }
        btTransport.broadcastPacket(wirePacket.copy(transport = MeshTransport.BT))
        wifiTransport.broadcastPacket(wirePacket.copy(transport = MeshTransport.WIFI))
        return true
    }

    fun sendMediaPacket(
        kind: String,
        media: CompressedMedia,
        caption: String = "",
        targetId: String = _state.value.selectedTargetId
    ): Boolean {
        if (!_state.value.isActive) startMesh()
        val id = currentIdentity
        val fallbackLabel = when (kind) {
            MeshPacket.KIND_IMAGE -> "Photo"
            MeshPacket.KIND_VOICE -> "Walkie-talkie voice clip"
            else -> media.fileName
        }
        val packet = MeshPacket(
            kind = kind,
            originId = id.linkoId,
            originHandle = id.handle,
            originName = id.displayName,
            originColor = id.colorHex,
            targetId = targetId,
            text = caption.ifBlank { fallbackLabel },
            timestampMs = System.currentTimeMillis(),
            ttl = _state.value.activeTtl,
            hops = 0,
            transport = preferredTransport(),
            path = listOf(id.linkoId),
            mediaName = media.fileName,
            mediaMime = media.mimeType,
            mediaBase64 = media.base64,
            publicKeyBase64 = myPublicKey
        )
        markSeen(packet.id)
        appendMessage(packet)
        btTransport.broadcastPacket(packet.copy(transport = MeshTransport.BT))
        wifiTransport.broadcastPacket(packet.copy(transport = MeshTransport.WIFI))
        return true
    }

    fun sendSosBeacon(note: String, gpsCoords: String? = null) {
        if (!_state.value.isActive) startMesh()
        val id = currentIdentity
        val body = buildString {
            append("🆘 EMERGENCY SOS")
            if (note.isNotBlank()) append("\n${note.trim()}")
            if (!gpsCoords.isNullOrBlank()) append("\n📍 https://maps.google.com/?q=$gpsCoords")
        }
        val sosPacket = MeshPacket(
            kind = MeshPacket.KIND_SOS,
            originId = id.linkoId,
            originHandle = id.handle,
            originName = id.displayName,
            originColor = "#EF4444",
            targetId = MeshPacket.TARGET_BROADCAST,
            text = body,
            timestampMs = System.currentTimeMillis(),
            ttl = 10, // Maximum hop radius for emergencies
            hops = 0,
            transport = preferredTransport(),
            path = listOf(id.linkoId),
            publicKeyBase64 = myPublicKey
        )
        markSeen(sosPacket.id)
        appendMessage(sosPacket)
        MeshForegroundService.vibrateUrgent(context)
        setStatus("SOS beacon broadcast across all nearby nodes!")
        btTransport.broadcastPacket(sosPacket.copy(transport = MeshTransport.BT))
        wifiTransport.broadcastPacket(sosPacket.copy(transport = MeshTransport.WIFI))
    }

    fun clearMessages() {
        store.clear()
        _state.update {
            it.copy(
                messages = emptyList(),
                relayedCount = 0,
                activeSosAlert = null,
                statusNote = "Mesh history cleared"
            )
        }
    }

    fun disconnectAll() {
        btTransport.disconnectAll()
        wifiTransport.disconnectGroup()
        setStatus("Disconnected from nearby peers")
        syncState()
    }

    fun destroy() {
        stopMesh()
        scope.cancel()
    }

    private fun handleIncomingPacket(fromPeerKey: String, packet: MeshPacket) {
        if (packet.originId == currentIdentity.linkoId) return

        // Always learn sender's ECDH public key for private direct DMs
        if (!packet.publicKeyBase64.isNullOrBlank() && packet.originId.isNotBlank()) {
            knownPublicKeys[packet.originId] = packet.publicKeyBase64
        }

        if (packet.kind == MeshPacket.KIND_HELLO) {
            if (!markSeen("hello_${packet.id}")) return
            when (packet.transport) {
                MeshTransport.BT -> btTransport.updatePeerIdentity(fromPeerKey, packet)
                MeshTransport.WIFI -> wifiTransport.updatePeerIdentity(fromPeerKey, packet)
            }
            if (packet.ttl > 0 && currentIdentity.linkoId !in packet.path) {
                val relayedHello = packet.copy(
                    ttl = packet.ttl - 1,
                    hops = packet.hops + 1,
                    path = packet.path + currentIdentity.linkoId
                )
                btTransport.broadcastPacket(
                    relayedHello.copy(transport = MeshTransport.BT),
                    excludePeerKey = if (packet.transport == MeshTransport.BT) fromPeerKey else null
                )
                wifiTransport.broadcastPacket(
                    relayedHello.copy(transport = MeshTransport.WIFI),
                    excludePeerKey = if (packet.transport == MeshTransport.WIFI) fromPeerKey else null
                )
            }
            syncState()
            return
        }

        if (!markSeen(packet.id)) return

        // Update sender identity metadata if arriving directly
        if (packet.hops == 0) {
            when (packet.transport) {
                MeshTransport.BT -> btTransport.updatePeerIdentity(fromPeerKey, packet)
                MeshTransport.WIFI -> wifiTransport.updatePeerIdentity(fromPeerKey, packet)
            }
        }

        // Display if broadcast, SOS, or addressed directly to us
        val forUs = packet.kind == MeshPacket.KIND_SOS ||
            packet.targetId == MeshPacket.TARGET_BROADCAST ||
            packet.targetId == currentIdentity.linkoId

        if (forUs) {
            val displayPacket = if (packet.encrypted && packet.kind == MeshPacket.KIND_CHAT) {
                val senderPub = packet.publicKeyBase64 ?: knownPublicKeys[packet.originId].orEmpty()
                val decrypted = MeshCrypto.decrypt(context, senderPub, packet.text)
                if (decrypted != null) {
                    packet.copy(text = decrypted)
                } else {
                    packet.copy(text = "🔒 Encrypted message (key unavailable)")
                }
            } else {
                packet
            }
            appendMessage(displayPacket)

            if (packet.kind == MeshPacket.KIND_SOS) {
                _state.update { it.copy(activeSosAlert = displayPacket) }
                MeshForegroundService.notifySos(context, displayPacket)
            } else if (_state.value.backgroundAlertsEnabled) {
                MeshForegroundService.notifyIncoming(context, displayPacket, displayPacket.text)
            }
        }

        // Multi-hop TTL cross-transport relay (BT <-> Wi-Fi Direct bridging!)
        if (packet.ttl > 0 && currentIdentity.linkoId !in packet.path) {
            val relayed = packet.copy(
                ttl = packet.ttl - 1,
                hops = packet.hops + 1,
                path = packet.path + currentIdentity.linkoId
            )
            btTransport.broadcastPacket(
                relayed.copy(transport = MeshTransport.BT),
                excludePeerKey = if (packet.transport == MeshTransport.BT) fromPeerKey else null
            )
            wifiTransport.broadcastPacket(
                relayed.copy(transport = MeshTransport.WIFI),
                excludePeerKey = if (packet.transport == MeshTransport.WIFI) fromPeerKey else null
            )
            _state.update { it.copy(relayedCount = it.relayedCount + 1) }
        }
    }

    private fun buildHelloPacket(transport: MeshTransport): MeshPacket = MeshPacket(
        kind = MeshPacket.KIND_HELLO,
        originId = currentIdentity.linkoId,
        originHandle = currentIdentity.handle,
        originName = currentIdentity.displayName,
        originColor = currentIdentity.colorHex,
        targetId = MeshPacket.TARGET_BROADCAST,
        text = "hello",
        ttl = 2,
        hops = 0,
        transport = transport,
        path = listOf(currentIdentity.linkoId),
        publicKeyBase64 = myPublicKey
    )

    private fun preferredTransport(): MeshTransport {
        return if (btTransport.snapshotPeers().any { it.isConnected }) MeshTransport.BT else MeshTransport.WIFI
    }

    private fun serviceStatusLine(): String {
        val count = (btTransport.snapshotPeers() + wifiTransport.snapshotPeers()).count { it.isConnected }
        return if (count > 0) "$count nearby node${if (count == 1) "" else "s"} linked · Ready offline"
        else "Listening via Bluetooth & Wi-Fi Direct"
    }

    @Synchronized
    private fun markSeen(packetId: String): Boolean {
        if (packetId in seenPacketIds) return false
        seenPacketIds.add(packetId)
        while (seenPacketIds.size > maxSeenIds) {
            val it = seenPacketIds.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
        return true
    }

    private fun appendMessage(packet: MeshPacket) {
        _state.update { current ->
            val updated = (current.messages + packet).takeLast(200)
            scope.launch { store.save(updated) }
            current.copy(messages = updated)
        }
    }

    private fun setStatus(note: String) {
        _state.update { it.copy(statusNote = note) }
    }

    private fun syncState() {
        val mergedPeers = (btTransport.snapshotPeers() + wifiTransport.snapshotPeers())
            .sortedWith(compareByDescending<MeshPeer> { it.isConnected }.thenByDescending { it.isPaired }.thenBy { it.name })
        _state.update {
            it.copy(
                identity = currentIdentity,
                btSupported = btTransport.isSupported,
                btEnabled = btTransport.isEnabled,
                btScanning = btTransport.isScanning,
                wifiDirectSupported = wifiTransport.isSupported,
                wifiDirectEnabled = wifiTransport.isEnabled,
                wifiDirectScanning = wifiTransport.isScanning,
                wifiDirectConnected = wifiTransport.isGroupConnected,
                wifiDirectRole = wifiTransport.roleLabel,
                peers = mergedPeers,
                knownKeys = knownPublicKeys.toMap()
            )
        }
        if (_state.value.isActive && _state.value.backgroundAlertsEnabled) {
            MeshForegroundService.startOrUpdate(context, serviceStatusLine())
        }
    }
}
