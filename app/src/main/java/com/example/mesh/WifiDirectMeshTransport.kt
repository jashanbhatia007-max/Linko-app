package com.example.mesh

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WifiDirectMeshTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (fromPeerKey: String, packet: MeshPacket) -> Unit,
    private val onStateChanged: () -> Unit,
    private val onLog: (String) -> Unit,
    private val helloPacketProvider: () -> MeshPacket? = { null }
) {
    companion object {
        const val MESH_PORT = 45455
    }

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null

    private val connections = ConcurrentHashMap<String, TcpConnection>()
    private val discoveredPeers = ConcurrentHashMap<String, MeshPeer>()
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var clientJob: Job? = null
    private var receiverRegistered = false

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    var isScanning: Boolean = false
        private set

    @Volatile
    var isGroupConnected: Boolean = false
        private set

    @Volatile
    var roleLabel: String = ""
        private set

    val isSupported: Boolean get() = manager != null

    private val p2pReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    isEnabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    onStateChanged()
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    requestPeers()
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    if (networkInfo?.isConnected == true) {
                        requestConnectionInfo()
                    } else {
                        isGroupConnected = false
                        roleLabel = ""
                        closeSockets()
                        onStateChanged()
                    }
                }
            }
        }
    }

    fun start() {
        val mgr = manager ?: return
        channel = mgr.initialize(context, Looper.getMainLooper(), null)
        registerReceiver()
        onStateChanged()
    }

    fun stop() {
        closeSockets()
        runCatching {
            val ch = channel
            if (ch != null) manager?.stopPeerDiscovery(ch, null)
        }
        unregisterReceiver()
        isScanning = false
        isGroupConnected = false
        roleLabel = ""
    }

    fun snapshotPeers(): List<MeshPeer> = discoveredPeers.values.toList()

    fun updatePeerIdentity(peerKey: String, packet: MeshPacket) {
        val current = discoveredPeers[peerKey] ?: MeshPeer(
            key = peerKey,
            name = packet.originName,
            address = peerKey.removePrefix("WIFI:"),
            transport = MeshTransport.WIFI,
            isConnected = connections.containsKey(peerKey)
        )
        discoveredPeers[peerKey] = current.copy(
            name = packet.originName.ifBlank { current.name },
            linkoId = packet.originId,
            handle = packet.originHandle,
            colorHex = packet.originColor,
            isConnected = connections.containsKey(peerKey) || current.isConnected,
            lastSeenMs = System.currentTimeMillis(),
            publicKeyBase64 = packet.publicKeyBase64 ?: current.publicKeyBase64
        )
        onStateChanged()
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val mgr = manager ?: run {
            onLog("Wi-Fi Direct not supported on this device")
            return
        }
        val ch = channel ?: return
        if (!MeshPermissions.hasWifiDirect(context)) {
            onLog("Nearby Wi-Fi permission required")
            return
        }
        isScanning = true
        onStateChanged()
        runCatching {
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    onLog("Scanning Wi-Fi Direct peers…")
                    onStateChanged()
                }

                override fun onFailure(reason: Int) {
                    isScanning = false
                    onLog("Wi-Fi Direct scan failed (code $reason). Ensure Wi-Fi is ON.")
                    onStateChanged()
                }
            })
        }.onFailure {
            isScanning = false
            onLog("Wi-Fi Direct error: ${it.message ?: "unavailable"}")
            onStateChanged()
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!MeshPermissions.hasWifiDirect(context)) return
        runCatching {
            mgr.requestPeers(ch) { peerList ->
                val seenKeys = mutableSetOf<String>()
                peerList.deviceList.forEach { dev: WifiP2pDevice ->
                    val addr = dev.deviceAddress ?: return@forEach
                    val key = peerKey(addr)
                    seenKeys.add(key)
                    val existing = discoveredPeers[key]
                    val name = dev.deviceName?.ifBlank { null } ?: "Wi-Fi ${addr.takeLast(5)}"
                    discoveredPeers[key] = (existing ?: MeshPeer(
                        key = key,
                        name = name,
                        address = addr,
                        transport = MeshTransport.WIFI
                    )).copy(
                        name = existing?.linkoId?.takeIf { it.isNotBlank() }?.let { existing.name } ?: name,
                        isConnected = dev.status == WifiP2pDevice.CONNECTED || connections.containsKey(key),
                        lastSeenMs = System.currentTimeMillis()
                    )
                }
                // Keep socket-connected peers even if not in discovery list
                discoveredPeers.keys.toList().forEach { k ->
                    if (k !in seenKeys && !connections.containsKey(k)) {
                        discoveredPeers.remove(k)
                    }
                }
                onStateChanged()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectTo(deviceAddress: String) {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!MeshPermissions.hasWifiDirect(context)) {
            onLog("Nearby Wi-Fi permission required")
            return
        }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
        }
        onLog("Requesting Wi-Fi Direct link…")
        runCatching {
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    onLog("Wi-Fi Direct invitation sent")
                }

                override fun onFailure(reason: Int) {
                    onLog("Wi-Fi Direct connect failed (code $reason)")
                }
            })
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionInfo() {
        val mgr = manager ?: return
        val ch = channel ?: return
        runCatching {
            mgr.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                if (info == null || !info.groupFormed) return@requestConnectionInfo
                isGroupConnected = true
                if (info.isGroupOwner) {
                    roleLabel = "Host"
                    startGroupOwnerServer()
                } else {
                    roleLabel = "Client"
                    val host = info.groupOwnerAddress?.hostAddress
                    if (!host.isNullOrBlank()) connectToGroupOwner(host)
                }
                onStateChanged()
            }
        }
    }

    private fun startGroupOwnerServer() {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch(Dispatchers.IO) {
            val srv = runCatching { ServerSocket(MESH_PORT) }.getOrNull() ?: return@launch
            serverSocket = srv
            onLog("Wi-Fi Direct host ready on port $MESH_PORT")
            while (isActive) {
                val sock = runCatching { srv.accept() }.getOrNull() ?: break
                handleTcpSocket(sock)
            }
        }
    }

    private fun connectToGroupOwner(host: String) {
        clientJob?.cancel()
        clientJob = scope.launch(Dispatchers.IO) {
            repeat(6) { attempt ->
                if (!isActive) return@launch
                val socket = Socket()
                val ok = runCatching {
                    socket.connect(InetSocketAddress(host, MESH_PORT), 3500)
                    true
                }.getOrElse {
                    runCatching { socket.close() }
                    false
                }
                if (ok) {
                    handleTcpSocket(socket)
                    return@launch
                }
                delay(1200L * (attempt + 1).coerceAtMost(3))
            }
            onLog("Wi-Fi Direct socket timed out")
        }
    }

    private fun handleTcpSocket(socket: Socket) {
        val addr = socket.inetAddress?.hostAddress ?: "peer"
        val key = peerKey(addr)
        connections.remove(key)?.close()
        val conn = TcpConnection(key, socket)
        connections[key] = conn

        val existing = discoveredPeers[key]
        discoveredPeers[key] = (existing ?: MeshPeer(
            key = key,
            name = "Wi-Fi Node ($addr)",
            address = addr,
            transport = MeshTransport.WIFI
        )).copy(isConnected = true, lastSeenMs = System.currentTimeMillis())

        onLog("Wi-Fi Direct link established ($addr)")
        onStateChanged()

        helloPacketProvider()?.let { hello ->
            scope.launch(Dispatchers.IO) { conn.sendLine(hello.toJsonLine()) }
        }

        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val pkt = MeshPacket.fromJsonLine(line)?.copy(transport = MeshTransport.WIFI) ?: continue
                    onPacketReceived(key, pkt)
                }
            } catch (_: Exception) {
            } finally {
                connections.remove(key)
                conn.close()
                discoveredPeers[key]?.let { discoveredPeers[key] = it.copy(isConnected = false) }
                onStateChanged()
            }
        }
    }

    fun broadcastPacket(packet: MeshPacket, excludePeerKey: String? = null) {
        val line = packet.toJsonLine()
        connections.forEach { (key, conn) ->
            if (key != excludePeerKey) {
                scope.launch(Dispatchers.IO) {
                    if (!conn.sendLine(line)) {
                        connections.remove(key)
                        conn.close()
                        discoveredPeers[key]?.let { discoveredPeers[key] = it.copy(isConnected = false) }
                        onStateChanged()
                    }
                }
            }
        }
    }

    fun disconnectGroup() {
        closeSockets()
        val mgr = manager ?: return
        val ch = channel ?: return
        runCatching { mgr.removeGroup(ch, null) }
        isGroupConnected = false
        roleLabel = ""
        onStateChanged()
    }

    private fun closeSockets() {
        serverJob?.cancel()
        serverJob = null
        clientJob?.cancel()
        clientJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        connections.values.forEach { it.close() }
        connections.clear()
        discoveredPeers.keys.forEach { k ->
            discoveredPeers[k]?.let { discoveredPeers[k] = it.copy(isConnected = false) }
        }
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        runCatching {
            ContextCompat.registerReceiver(context, p2pReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    private fun unregisterReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(p2pReceiver) }
        receiverRegistered = false
    }

    private fun peerKey(address: String) = "WIFI:$address"

    private class TcpConnection(val key: String, val socket: Socket) {
        private val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))

        @Synchronized
        fun sendLine(line: String): Boolean {
            return try {
                writer.write(line)
                writer.newLine()
                writer.flush()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun close() {
            runCatching { writer.close() }
            runCatching { socket.close() }
        }
    }
}
