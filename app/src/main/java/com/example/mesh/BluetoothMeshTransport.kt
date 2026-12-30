package com.example.mesh

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BluetoothMeshTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (fromPeerKey: String, packet: MeshPacket) -> Unit,
    private val onStateChanged: () -> Unit,
    private val onLog: (String) -> Unit
) {
    companion object {
        private const val SERVICE_NAME = "LINKO_MESH_BT"
        val SERVICE_UUID: UUID = UUID.fromString("8b3e6a10-4f2d-4c8a-9b1e-7d5c3a2f1098")
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val connections = ConcurrentHashMap<String, BtConnection>()
    private val discoveredDevices = ConcurrentHashMap<String, MeshPeer>()
    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private var receiverRegistered = false

    @Volatile
    var isScanning: Boolean = false
        private set

    val isSupported: Boolean get() = adapter != null
    val isEnabled: Boolean get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_ON) {
                        startListening()
                        refreshPairedDevices()
                    } else if (state == BluetoothAdapter.STATE_OFF) {
                        stopListening()
                        disconnectAll()
                    }
                    onStateChanged()
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    isScanning = true
                    onStateChanged()
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    isScanning = false
                    onStateChanged()
                }
                BluetoothDevice.ACTION_FOUND -> {
                    if (!MeshPermissions.hasBluetoothConnect(context)) return
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null) {
                        val addr = device.address ?: return
                        val key = peerKey(addr)
                        val name = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "BT Device ${addr.takeLast(5)}" }
                        val existing = discoveredDevices[key]
                        discoveredDevices[key] = (existing ?: MeshPeer(
                            key = key,
                            name = name,
                            address = addr,
                            transport = MeshTransport.BT
                        )).copy(
                            name = existing?.linkoId?.takeIf { it.isNotBlank() }?.let { existing.name } ?: name,
                            isPaired = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
                            isConnected = connections.containsKey(key),
                            lastSeenMs = System.currentTimeMillis()
                        )
                        onStateChanged()
                    }
                }
            }
        }
    }

    fun start() {
        registerReceiver()
        refreshPairedDevices()
        if (isEnabled && MeshPermissions.hasBluetoothConnect(context)) {
            startListening()
        }
        onStateChanged()
    }

    fun stop() {
        stopDiscovery()
        stopListening()
        disconnectAll()
        unregisterReceiver()
    }

    fun snapshotPeers(): List<MeshPeer> = discoveredDevices.values.map { p ->
        p.copy(isConnected = connections.containsKey(p.key))
    }

    fun updatePeerIdentity(peerKey: String, packet: MeshPacket) {
        val current = discoveredDevices[peerKey] ?: MeshPeer(
            key = peerKey,
            name = packet.originName,
            address = peerKey.removePrefix("BT:"),
            transport = MeshTransport.BT,
            isConnected = connections.containsKey(peerKey)
        )
        discoveredDevices[peerKey] = current.copy(
            name = packet.originName.ifBlank { current.name },
            linkoId = packet.originId,
            handle = packet.originHandle,
            colorHex = packet.originColor,
            lastSeenMs = System.currentTimeMillis(),
            publicKeyBase64 = packet.publicKeyBase64 ?: current.publicKeyBase64
        )
        onStateChanged()
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        if (!MeshPermissions.hasBluetoothConnect(context)) return
        val bt = adapter ?: return
        runCatching {
            bt.bondedDevices?.forEach { dev ->
                val addr = dev.address ?: return@forEach
                val key = peerKey(addr)
                val name = dev.name?.ifBlank { null } ?: "Paired ${addr.takeLast(5)}"
                val existing = discoveredDevices[key]
                discoveredDevices[key] = (existing ?: MeshPeer(
                    key = key,
                    name = name,
                    address = addr,
                    transport = MeshTransport.BT
                )).copy(
                    isPaired = true,
                    isConnected = connections.containsKey(key)
                )
            }
        }
        onStateChanged()
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val bt = adapter ?: run {
            onLog("Bluetooth not available on this device")
            return
        }
        if (!isEnabled) {
            onLog("Turn on Bluetooth to scan nearby devices")
            return
        }
        if (!MeshPermissions.hasBluetoothScan(context)) {
            onLog("Bluetooth scan permission required")
            return
        }
        refreshPairedDevices()
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
            val ok = bt.startDiscovery()
            if (ok) onLog("Scanning Bluetooth devices…")
            else onLog("Could not start Bluetooth scan")
        }.onFailure {
            onLog("Bluetooth scan error: ${it.message ?: "denied"}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        if (!MeshPermissions.hasBluetoothScan(context)) return
        runCatching {
            if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
        }
        isScanning = false
    }

    @SuppressLint("MissingPermission")
    fun startListening() {
        if (acceptJob?.isActive == true) return
        if (!MeshPermissions.hasBluetoothConnect(context)) return
        val bt = adapter ?: return
        if (!isEnabled) return

        acceptJob = scope.launch(Dispatchers.IO) {
            val srv = runCatching {
                bt.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            }.getOrNull() ?: return@launch
            serverSocket = srv
            while (isActive) {
                val socket = runCatching { srv.accept() }.getOrNull() ?: break
                handleConnectedSocket(socket)
            }
        }
    }

    private fun stopListening() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    @SuppressLint("MissingPermission")
    fun connectTo(address: String, helloPacket: MeshPacket?) {
        if (!MeshPermissions.hasBluetoothConnect(context)) {
            onLog("Bluetooth connect permission required")
            return
        }
        val bt = adapter ?: return
        if (!isEnabled) {
            onLog("Turn on Bluetooth first")
            return
        }
        scope.launch(Dispatchers.IO) {
            stopDiscovery()
            val dev = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: return@launch
            val key = peerKey(address)
            if (connections.containsKey(key)) {
                onLog("Already connected via Bluetooth")
                return@launch
            }
            onLog("Connecting to ${runCatching { dev.name }.getOrNull() ?: address.takeLast(5)}…")
            val socket = runCatching {
                dev.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
            }.getOrNull() ?: return@launch

            val connected = runCatching {
                socket.connect()
                true
            }.getOrElse {
                runCatching { socket.close() }
                onLog("Bluetooth connect failed — make sure LINKO Mesh is open on that phone")
                false
            }
            if (connected) {
                handleConnectedSocket(socket, helloPacket)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleConnectedSocket(socket: BluetoothSocket, helloPacket: MeshPacket? = null) {
        val addr = runCatching { socket.remoteDevice.address }.getOrNull() ?: return
        val name = runCatching { socket.remoteDevice.name }.getOrNull().orEmpty().ifBlank { "BT Node ${addr.takeLast(5)}" }
        val key = peerKey(addr)

        connections.remove(key)?.close()
        val conn = BtConnection(key, socket)
        connections[key] = conn

        val existing = discoveredDevices[key]
        discoveredDevices[key] = (existing ?: MeshPeer(
            key = key,
            name = name,
            address = addr,
            transport = MeshTransport.BT
        )).copy(isConnected = true, lastSeenMs = System.currentTimeMillis())

        onLog("Connected via Bluetooth to $name")
        onStateChanged()

        if (helloPacket != null) {
            scope.launch(Dispatchers.IO) { conn.sendLine(helloPacket.toJsonLine()) }
        }

        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val pkt = MeshPacket.fromJsonLine(line)?.copy(transport = MeshTransport.BT) ?: continue
                    onPacketReceived(key, pkt)
                }
            } catch (_: Exception) {
            } finally {
                connections.remove(key)
                conn.close()
                discoveredDevices[key]?.let { discoveredDevices[key] = it.copy(isConnected = false) }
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
                        discoveredDevices[key]?.let { discoveredDevices[key] = it.copy(isConnected = false) }
                        onStateChanged()
                    }
                }
            }
        }
    }

    fun disconnectAll() {
        connections.values.forEach { it.close() }
        connections.clear()
        discoveredDevices.keys.forEach { k ->
            discoveredDevices[k]?.let { discoveredDevices[k] = it.copy(isConnected = false) }
        }
        onStateChanged()
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
        }
        runCatching {
            ContextCompat.registerReceiver(context, btReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    private fun unregisterReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(btReceiver) }
        receiverRegistered = false
    }

    private fun peerKey(address: String) = "BT:$address"

    private class BtConnection(val key: String, val socket: BluetoothSocket) {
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
