package com.example.mesh

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.io.File
import java.util.UUID
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

enum class MeshTransport(val label: String) {
    BT("BT"),
    WIFI("Wi-Fi")
}

data class MeshIdentity(
    val linkoId: String,
    val handle: String,
    val displayName: String,
    val colorHex: String
) {
    companion object {
        private const val PREFS_NAME = "linko_mesh_identity"
        private const val KEY_ID = "offline_linko_id"
        private const val KEY_HANDLE = "offline_handle"
        private const val KEY_NAME = "offline_name"
        private const val KEY_COLOR = "offline_color"

        fun localFallback(context: Context): MeshIdentity {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedId = sp.getString(KEY_ID, null)
            if (!savedId.isNullOrBlank()) {
                return MeshIdentity(
                    linkoId = savedId,
                    handle = sp.getString(KEY_HANDLE, "mesh_node") ?: "mesh_node",
                    displayName = sp.getString(KEY_NAME, "Nearby Node") ?: "Nearby Node",
                    colorHex = sp.getString(KEY_COLOR, "#EF4444") ?: "#EF4444"
                )
            }
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            fun block() = (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
            val newId = "LNK-${block()}-${block()}"
            val shortTag = newId.takeLast(4).lowercase()
            val handle = "node_$shortTag"
            val name = "Node ${shortTag.uppercase()}"
            val colors = listOf("#EF4444", "#3B82F6", "#10B981", "#F59E0B", "#8B5CF6", "#EC4899")
            val color = colors[Random.nextInt(colors.size)]
            sp.edit()
                .putString(KEY_ID, newId)
                .putString(KEY_HANDLE, handle)
                .putString(KEY_NAME, name)
                .putString(KEY_COLOR, color)
                .apply()
            return MeshIdentity(newId, handle, name, color)
        }
    }
}

data class MeshPacket(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = KIND_CHAT, // "chat" | "hello" | "image" | "file" | "voice" | "sos"
    val originId: String,
    val originHandle: String,
    val originName: String,
    val originColor: String,
    val targetId: String = TARGET_BROADCAST,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val ttl: Int = 5,
    val hops: Int = 0,
    val transport: MeshTransport = MeshTransport.BT,
    val path: List<String> = emptyList(),
    val mediaName: String? = null,
    val mediaMime: String? = null,
    val mediaBase64: String? = null,
    val encrypted: Boolean = false,
    val publicKeyBase64: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind)
        put("originId", originId)
        put("originHandle", originHandle)
        put("originName", originName)
        put("originColor", originColor)
        put("targetId", targetId)
        put("text", text)
        put("ts", timestampMs)
        put("ttl", ttl)
        put("hops", hops)
        put("transport", transport.name)
        put("path", JSONArray().apply { path.forEach { put(it) } })
        if (!mediaName.isNullOrBlank()) put("mediaName", mediaName)
        if (!mediaMime.isNullOrBlank()) put("mediaMime", mediaMime)
        if (!mediaBase64.isNullOrBlank()) put("mediaBase64", mediaBase64)
        if (encrypted) put("encrypted", true)
        if (!publicKeyBase64.isNullOrBlank()) put("pubKey", publicKeyBase64)
    }

    fun toJsonLine(): String = toJson().toString()

    companion object {
        const val KIND_CHAT = "chat"
        const val KIND_HELLO = "hello"
        const val KIND_IMAGE = "image"
        const val KIND_FILE = "file"
        const val KIND_VOICE = "voice"
        const val KIND_SOS = "sos"
        const val TARGET_BROADCAST = "*"

        fun fromJsonLine(raw: String): MeshPacket? {
            if (raw.isBlank()) return null
            return try {
                val obj = JSONObject(raw)
                val transportStr = obj.optString("transport", MeshTransport.BT.name)
                val transport = runCatching { MeshTransport.valueOf(transportStr) }.getOrDefault(MeshTransport.BT)
                val pathArr = obj.optJSONArray("path")
                val path = buildList {
                    if (pathArr != null) {
                        for (i in 0 until pathArr.length()) {
                            pathArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                MeshPacket(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    kind = obj.optString("kind", KIND_CHAT),
                    originId = obj.optString("originId", ""),
                    originHandle = obj.optString("originHandle", "node"),
                    originName = obj.optString("originName", "Nearby Node"),
                    originColor = obj.optString("originColor", "#EF4444"),
                    targetId = obj.optString("targetId", TARGET_BROADCAST),
                    text = obj.optString("text", ""),
                    timestampMs = obj.optLong("ts", System.currentTimeMillis()),
                    ttl = obj.optInt("ttl", 3).coerceIn(0, 12),
                    hops = obj.optInt("hops", 0).coerceIn(0, 12),
                    transport = transport,
                    path = path,
                    mediaName = obj.optString("mediaName", "").ifBlank { null },
                    mediaMime = obj.optString("mediaMime", "").ifBlank { null },
                    mediaBase64 = obj.optString("mediaBase64", "").ifBlank { null },
                    encrypted = obj.optBoolean("encrypted", false),
                    publicKeyBase64 = obj.optString("pubKey", "").ifBlank { null }
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class MeshPeer(
    val key: String, // e.g., "BT:AA:BB:..." or "WIFI:AA:BB:..."
    val name: String,
    val address: String,
    val transport: MeshTransport,
    val linkoId: String = "",
    val handle: String = "",
    val colorHex: String = "#EF4444",
    val isConnected: Boolean = false,
    val isPaired: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val publicKeyBase64: String? = null
) {
    val displayTitle: String
        get() = name.ifBlank { if (handle.isNotBlank()) "@$handle" else address.takeLast(8) }
}

data class MeshState(
    val isActive: Boolean = false,
    val identity: MeshIdentity? = null,
    val btSupported: Boolean = true,
    val btEnabled: Boolean = false,
    val btScanning: Boolean = false,
    val wifiDirectSupported: Boolean = true,
    val wifiDirectEnabled: Boolean = false,
    val wifiDirectScanning: Boolean = false,
    val wifiDirectConnected: Boolean = false,
    val wifiDirectRole: String = "",
    val peers: List<MeshPeer> = emptyList(),
    val messages: List<MeshPacket> = emptyList(),
    val relayedCount: Int = 0,
    val activeTtl: Int = 5,
    val selectedTargetId: String = MeshPacket.TARGET_BROADCAST,
    val statusNote: String = "Mesh standby",
    val activeSosAlert: MeshPacket? = null,
    val knownKeys: Map<String, String> = emptyMap(),
    val backgroundAlertsEnabled: Boolean = true
) {
    val connectedCount: Int
        get() = peers.count { it.isConnected }
}

object MeshPermissions {
    fun requiredPermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
            list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            list.add(Manifest.permission.ACCESS_FINE_LOCATION)
            list.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        return list.distinct().toTypedArray()
    }

    fun hasAll(context: Context): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasBluetoothConnect(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasBluetoothScan(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasWifiDirect(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }
}

class MeshMessageStore(context: Context) {
    private val file = File(context.filesDir, "linko_mesh_messages.json")
    private val maxMessages = 300

    @Synchronized
    fun load(): List<MeshPacket> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    MeshPacket.fromJsonLine(obj.toString())?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun save(messages: List<MeshPacket>) {
        runCatching {
            val arr = JSONArray()
            messages.takeLast(maxMessages).forEach { arr.put(it.toJson()) }
            file.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    @Synchronized
    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}
