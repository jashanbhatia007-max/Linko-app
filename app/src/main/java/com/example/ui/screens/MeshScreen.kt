package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.MediaUtils
import com.example.data.VoiceNotePlayer
import com.example.data.VoiceNoteRecorder
import com.example.mesh.LinkoMeshEngine
import com.example.mesh.MeshPacket
import com.example.mesh.MeshPeer
import com.example.mesh.MeshPermissions
import com.example.mesh.MeshTransport
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEmptyState
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.MeshMessageBubble
import com.example.ui.components.MeshNetworkMap
import com.example.ui.components.MeshSosBanner
import com.example.ui.components.MeshSosDialog
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MeshScreen(
    engine: LinkoMeshEngine,
    isStandaloneOffline: Boolean = false,
    onBack: (() -> Unit)? = null
) {
    if (isStandaloneOffline && onBack != null) {
        BackHandler { onBack() }
    }

    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by engine.state.collectAsState()

    var hasPermissions by remember { mutableStateOf(MeshPermissions.hasAll(context)) }
    var subTab by remember { mutableIntStateOf(0) } // 0 = Radar & Map, 1 = Mesh Chat
    var input by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showSosDialog by remember { mutableStateOf(false) }
    var pendingSosNote by remember { mutableStateOf<String?>(null) }

    // Walkie-Talkie state
    val recorder = remember(context) { VoiceNoteRecorder(context) }
    val player = remember { VoiceNotePlayer() }
    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var playingVoiceId by remember { mutableStateOf<String?>(null) }
    var voiceSpeed by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0
            while (isRecording) {
                delay(1000L)
                recordSeconds += 1
                if (recordSeconds >= 45) {
                    // Auto-send at 45s so clip stays compact for Bluetooth/Wi-Fi Direct
                    val clip = withContext(Dispatchers.IO) { recorder.stopAndEncode() }
                    isRecording = false
                    if (clip != null) {
                        engine.sendMediaPacket(MeshPacket.KIND_VOICE, clip, "Walkie-talkie (${recordSeconds}s)")
                    } else {
                        Toast.makeText(context, "Voice clip too large for offline relay", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermissions = MeshPermissions.hasAll(context)
        if (hasPermissions && !state.isActive) {
            engine.startMesh()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "Enable notifications to receive background mesh alerts", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (recorder.start()) {
                isRecording = true
            } else {
                Toast.makeText(context, "Could not start microphone", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Microphone permission is needed for Walkie-Talkie", Toast.LENGTH_SHORT).show()
        }
    }

    val sosLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val note = pendingSosNote ?: ""
        pendingSosNote = null
        val coords = readLastKnownCoords(context)
        engine.sendSosBeacon(note, coords)
        Toast.makeText(context, "SOS beacon broadcast offline", Toast.LENGTH_LONG).show()
        subTab = 1
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    MediaUtils.compressImageUriToBase64(
                        context = context,
                        uri = uri,
                        maxDimension = 1280,
                        quality = 75,
                        maxBytes = 180_000
                    )
                }
                if (compressed != null) {
                    engine.sendMediaPacket(MeshPacket.KIND_IMAGE, compressed, compressed.fileName)
                    Toast.makeText(context, "Photo queued for offline mesh", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not compress photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val media = withContext(Dispatchers.IO) {
                    MediaUtils.readFileUriToBase64(context, uri, maxBytes = 340_000)
                }
                if (media != null) {
                    engine.sendMediaPacket(MeshPacket.KIND_FILE, media, media.fileName)
                    Toast.makeText(context, "Sending ${media.fileName} offline", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "File must be under 340 KB for offline mesh", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        engine.refreshPairedBluetooth()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (state.isActive) {
            engine.refreshPairedBluetooth()
        }
    }

    val filteredMessages = remember(state.messages, state.selectedTargetId, state.identity) {
        val target = state.selectedTargetId
        val myId = state.identity?.linkoId.orEmpty()
        if (target == MeshPacket.TARGET_BROADCAST) {
            state.messages.filter { it.targetId == MeshPacket.TARGET_BROADCAST || it.kind == MeshPacket.KIND_SOS }
        } else {
            state.messages.filter {
                (it.originId == myId && it.targetId == target) ||
                    (it.originId == target && it.targetId == myId)
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(filteredMessages.size, subTab) {
        if (subTab == 1 && filteredMessages.isNotEmpty()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    val isTargetEncrypted = remember(state.selectedTargetId, state.knownKeys) {
        state.selectedTargetId != MeshPacket.TARGET_BROADCAST &&
            engine.hasEncryptionKeyFor(state.selectedTargetId)
    }

    val containerModifier = if (isStandaloneOffline) {
        Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    } else {
        Modifier
            .fillMaxSize()
            .background(c.canvas)
            .imePadding()
    }

    Column(modifier = containerModifier) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (onBack != null) 8.dp else 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mesh_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                }
                Column {
                    Text("Mesh", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    val eyebrowText = when {
                        state.connectedCount > 0 -> "${state.connectedCount} linked · E2EE Ready"
                        state.isActive -> "Listening nearby · Offline"
                        else -> "Bluetooth · Wi-Fi Direct"
                    }
                    LinkoEyebrow(
                        text = eyebrowText,
                        dotColor = if (state.connectedCount > 0) SignalGreen else if (state.isActive) c.accent else c.textTertiary
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showSosDialog = true },
                    modifier = Modifier.testTag("mesh_header_sos_button")
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = "Broadcast SOS beacon", tint = c.accent)
                }
                if (state.messages.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("mesh_clear_history_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear mesh history", tint = c.textSecondary)
                    }
                }
                Switch(
                    checked = state.isActive,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (!hasPermissions) {
                                permissionLauncher.launch(MeshPermissions.requiredPermissions())
                            } else {
                                engine.startMesh()
                            }
                        } else {
                            engine.stopMesh()
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = SignalGreen
                    ),
                    modifier = Modifier.padding(end = 6.dp).testTag("mesh_power_switch")
                )
            }
        }

        // Active SOS Alert Banner
        state.activeSosAlert?.let { sos ->
            MeshSosBanner(
                sosPacket = sos,
                onDismiss = { engine.dismissSosAlert() },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
        }

        // Sub-tab switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                leadingIcon = { Icon(Icons.Outlined.Radar, null, modifier = Modifier.size(16.dp)) },
                label = { Text("Map & Nodes (${state.peers.size})", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.weight(1f).testTag("mesh_tab_peers")
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                leadingIcon = { Icon(Icons.Outlined.Hub, null, modifier = Modifier.size(16.dp)) },
                label = { Text("Mesh Chat (${state.messages.size})", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.weight(1f).testTag("mesh_tab_chat")
            )
        }

        Spacer(Modifier.height(10.dp))

        // Permission banner if missing
        if (!hasPermissions) {
            LinkoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = c.accentSoft,
                borderColor = c.accent.copy(alpha = 0.5f),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.WifiTethering, null, tint = c.accent, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nearby radio permission", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            "Allow Bluetooth & Wi-Fi Direct access to discover phones without internet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    Button(
                        onClick = { permissionLauncher.launch(MeshPermissions.requiredPermissions()) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                        modifier = Modifier.testTag("mesh_allow_permissions_button")
                    ) { Text("Allow") }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        DotMatrixDivider(modifier = Modifier.padding(horizontal = 20.dp))

        if (subTab == 0) {
            // Radar, Visual Topology Map & Peers View
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    MeshRadarCard(
                        isActive = state.isActive,
                        connectedCount = state.connectedCount,
                        relayedCount = state.relayedCount,
                        myNodeId = state.identity?.linkoId ?: "LNK-LOCAL",
                        statusNote = state.statusNote,
                        btEnabled = state.btEnabled,
                        btScanning = state.btScanning,
                        wifiConnected = state.wifiDirectConnected,
                        wifiRole = state.wifiDirectRole,
                        wifiScanning = state.wifiDirectScanning
                    )
                }

                item {
                    MeshNetworkMap(
                        isActive = state.isActive,
                        myNodeId = state.identity?.linkoId ?: "LOCAL",
                        peers = state.peers,
                        knownKeys = state.knownKeys,
                        onSelectPeer = { peer ->
                            if (peer.linkoId.isNotBlank()) {
                                engine.selectTarget(peer.linkoId)
                                subTab = 1
                            } else {
                                engine.connectPeer(peer)
                            }
                        }
                    )
                }

                item {
                    // Action buttons for Bluetooth, Wi-Fi Direct, Discoverable & SOS
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (!hasPermissions) {
                                        permissionLauncher.launch(MeshPermissions.requiredPermissions())
                                    } else if (!state.btEnabled && state.btSupported) {
                                        runCatching {
                                            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                        }
                                    } else {
                                        engine.scanBluetooth()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_scan_bt_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.canvas)
                            ) {
                                Icon(Icons.Outlined.BluetoothSearching, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        !state.btEnabled && state.btSupported -> "Enable BT"
                                        state.btScanning -> "Scanning…"
                                        else -> "Scan BT"
                                    },
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    if (!hasPermissions) {
                                        permissionLauncher.launch(MeshPermissions.requiredPermissions())
                                    } else {
                                        engine.scanWifiDirect()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_scan_wifi_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                            ) {
                                Icon(Icons.Outlined.Wifi, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.wifiDirectScanning) "Searching…" else "Wi-Fi Direct", maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                                        }
                                        discoverableLauncher.launch(intent)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_discoverable_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.Visibility, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Discoverable", maxLines = 1)
                            }
                            if (state.connectedCount > 0 || state.wifiDirectConnected) {
                                OutlinedButton(
                                    onClick = { engine.disconnectAll() },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_disconnect_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.LinkOff, null, modifier = Modifier.size(16.dp), tint = c.accent)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Disconnect", color = c.accent, maxLines = 1)
                                }
                            } else {
                                Button(
                                    onClick = { showSosDialog = true },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_sos_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accentSoft, contentColor = c.accent)
                                ) {
                                    Icon(Icons.Outlined.WarningAmber, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("SOS Beacon", maxLines = 1, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                item {
                    // TTL Hop Limit + Background Alerts Settings
                    LinkoCard(contentPadding = PaddingValues(14.dp), cornerRadius = 16.dp) {
                        Text("Relay Hop Limit (TTL)", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            "Forwards messages, photos & voice clips across BT & Wi-Fi Direct",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 5, 8).forEach { hops ->
                                FilterChip(
                                    selected = state.activeTtl == hops,
                                    onClick = { engine.setActiveTtl(hops) },
                                    label = { Text("$hops hops", style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        DotMatrixDivider()
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.NotificationsActive, null, tint = c.accent, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Background Mesh Alerts", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text(
                                        "Keep listening with screen off & alert on SOS",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = state.backgroundAlertsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    engine.setBackgroundAlertsEnabled(enabled)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = SignalGreen
                                ),
                                modifier = Modifier.testTag("mesh_background_alerts_switch")
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Nearby Nodes (${state.peers.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (state.peers.isEmpty()) {
                    item {
                        LinkoEmptyState(
                            icon = Icons.Outlined.WifiTethering,
                            eyebrow = "Zero Internet Needed",
                            title = "No nearby devices yet",
                            subtitle = "Turn on Mesh on two phones, tap Discoverable or Wi-Fi Direct, then scan to link them directly.",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(state.peers, key = { it.key }) { peer ->
                        MeshPeerRow(
                            peer = peer,
                            hasEncryptionKey = peer.linkoId.isNotBlank() && state.knownKeys.containsKey(peer.linkoId),
                            onConnect = { engine.connectPeer(peer) },
                            onDirectMessage = {
                                if (peer.linkoId.isNotBlank()) {
                                    engine.selectTarget(peer.linkoId)
                                }
                                subTab = 1
                            }
                        )
                    }
                }
            }
        } else {
            // Mesh Chat View
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedTargetId == MeshPacket.TARGET_BROADCAST,
                    onClick = { engine.selectTarget(MeshPacket.TARGET_BROADCAST) },
                    label = { Text("Nearby Broadcast", style = MaterialTheme.typography.labelMedium) }
                )
                state.peers.filter { it.linkoId.isNotBlank() }.distinctBy { it.linkoId }.forEach { peer ->
                    val hasKey = state.knownKeys.containsKey(peer.linkoId)
                    FilterChip(
                        selected = state.selectedTargetId == peer.linkoId,
                        onClick = { engine.selectTarget(peer.linkoId) },
                        leadingIcon = if (hasKey) {
                            { Icon(Icons.Outlined.Lock, contentDescription = "E2EE", tint = SignalGreen, modifier = Modifier.size(14.dp)) }
                        } else null,
                        label = {
                            Text(
                                if (peer.handle.isNotBlank()) "@${peer.handle}" else peer.displayTitle,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            if (filteredMessages.isEmpty()) {
                LinkoEmptyState(
                    icon = Icons.Outlined.Hub,
                    eyebrow = if (isTargetEncrypted) "E2EE Private DM" else if (state.connectedCount > 0) "Ready Offline" else "Local Queue",
                    title = if (state.selectedTargetId == MeshPacket.TARGET_BROADCAST) "No nearby broadcasts yet" else "No direct mesh messages",
                    subtitle = "Send text, photos, files, walkie-talkie clips, or SOS beacons across linked Bluetooth & Wi-Fi Direct phones.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredMessages, key = { it.id }) { pkt ->
                        val isMine = pkt.originId == state.identity?.linkoId
                        MeshMessageBubble(
                            pkt = pkt,
                            isMine = isMine,
                            isPlayingVoice = playingVoiceId == pkt.id,
                            voiceSpeed = voiceSpeed,
                            onToggleVoice = {
                                val b64 = pkt.mediaBase64 ?: return@MeshMessageBubble
                                player.toggle(context, pkt.id, b64, voiceSpeed) { playing ->
                                    playingVoiceId = if (playing) pkt.id else null
                                }
                            },
                            onCycleVoiceSpeed = {
                                voiceSpeed = when (voiceSpeed) {
                                    1f -> 1.5f
                                    1.5f -> 2f
                                    else -> 1f
                                }
                                player.setSpeed(voiceSpeed)
                            }
                        )
                    }
                }
            }

            // Composer Bar (with + Attach Photo/File & Walkie-Talkie Push-to-Talk)
            Surface(color = c.surface, tonalElevation = 0.dp) {
                Column {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                    if (isRecording) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    recorder.cancel()
                                    isRecording = false
                                },
                                modifier = Modifier.testTag("mesh_voice_cancel_button")
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel recording", tint = c.textSecondary)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(c.accent))
                                val mm = recordSeconds / 60
                                val ss = recordSeconds % 60
                                Text(
                                    text = "Recording ${mm}:${ss.toString().padStart(2, '0')} / 0:45",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.accent
                                )
                            }
                            IconButton(
                                onClick = {
                                    val secs = recordSeconds
                                    isRecording = false
                                    scope.launch {
                                        val clip = withContext(Dispatchers.IO) { recorder.stopAndEncode() }
                                        if (clip != null) {
                                            engine.sendMediaPacket(
                                                MeshPacket.KIND_VOICE,
                                                clip,
                                                "Walkie-talkie (${secs.coerceAtLeast(1)}s)"
                                            )
                                        } else {
                                            Toast.makeText(context, "Voice clip empty or too large for offline relay", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .testTag("mesh_voice_send_button")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = "Stop and send voice clip", tint = Color.White)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                IconButton(
                                    onClick = { showAttachMenu = true },
                                    modifier = Modifier.testTag("mesh_attach_button")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = "Attach offline photo or file", tint = c.textPrimary)
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = { showAttachMenu = false },
                                    containerColor = c.surface
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Offline Photo", color = c.textPrimary) },
                                        leadingIcon = { Icon(Icons.Outlined.Image, null, tint = c.accent) },
                                        onClick = {
                                            showAttachMenu = false
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Offline File (≤340 KB)", color = c.textPrimary) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = SignalGreen) },
                                        onClick = {
                                            showAttachMenu = false
                                            filePickerLauncher.launch(arrayOf("*/*"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("SOS Beacon", color = c.accent, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Outlined.WarningAmber, null, tint = c.accent) },
                                        onClick = {
                                            showAttachMenu = false
                                            showSosDialog = true
                                        }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = input,
                                onValueChange = { if (it.length <= 1000) input = it },
                                placeholder = {
                                    Text(
                                        when {
                                            state.selectedTargetId == MeshPacket.TARGET_BROADCAST -> "Broadcast offline nearby…"
                                            isTargetEncrypted -> "Encrypted DM (E2EE)…"
                                            else -> "Direct mesh message…"
                                        },
                                        color = c.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                maxLines = 4,
                                shape = RoundedCornerShape(20.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (isTargetEncrypted) SignalGreen else c.accent,
                                    unfocusedBorderColor = c.border,
                                    focusedContainerColor = c.canvas,
                                    unfocusedContainerColor = c.canvas,
                                    focusedTextColor = c.textPrimary,
                                    unfocusedTextColor = c.textPrimary
                                ),
                                modifier = Modifier.weight(1f).testTag("mesh_message_input")
                            )

                            if (input.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        if (!hasPermissions) {
                                            permissionLauncher.launch(MeshPermissions.requiredPermissions())
                                        } else {
                                            engine.sendMessage(input)
                                            input = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.accent)
                                        .testTag("mesh_send_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = "Send mesh message",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        if (!hasPermissions) {
                                            permissionLauncher.launch(MeshPermissions.requiredPermissions())
                                            return@IconButton
                                        }
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) {
                                            if (recorder.start()) {
                                                isRecording = true
                                            } else {
                                                Toast.makeText(context, "Could not start microphone", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.surfaceHigh)
                                        .testTag("mesh_walkie_mic_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Mic,
                                        contentDescription = "Record walkie-talkie voice clip",
                                        tint = c.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSosDialog) {
        MeshSosDialog(
            onDismiss = { showSosDialog = false },
            onSendSos = { note, includeGps ->
                showSosDialog = false
                if (!hasPermissions) {
                    permissionLauncher.launch(MeshPermissions.requiredPermissions())
                }
                if (includeGps) {
                    val hasLoc = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasLoc) {
                        engine.sendSosBeacon(note, readLastKnownCoords(context))
                        Toast.makeText(context, "SOS beacon broadcast offline", Toast.LENGTH_LONG).show()
                        subTab = 1
                    } else {
                        pendingSosNote = note
                        sosLocationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                } else {
                    engine.sendSosBeacon(note, null)
                    Toast.makeText(context, "SOS beacon broadcast offline", Toast.LENGTH_LONG).show()
                    subTab = 1
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = c.surface,
            title = { Text("Clear mesh history?", color = c.textPrimary) },
            text = {
                Text("Deletes all locally stored offline mesh messages from this device.", color = c.textSecondary)
            },
            confirmButton = {
                Button(
                    onClick = {
                        engine.clearMessages()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel", color = c.textSecondary) }
            }
        )
    }
}

@SuppressLint("MissingPermission")
private fun readLastKnownCoords(context: Context): String? {
    return runCatching {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        val best = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time } ?: return null
        String.format(java.util.Locale.US, "%.5f,%.5f", best.latitude, best.longitude)
    }.getOrNull()
}

@Composable
private fun MeshRadarCard(
    isActive: Boolean,
    connectedCount: Int,
    relayedCount: Int,
    myNodeId: String,
    statusNote: String,
    btEnabled: Boolean,
    btScanning: Boolean,
    wifiConnected: Boolean,
    wifiRole: String,
    wifiScanning: Boolean
) {
    val c = LinkoThemeTokens.colors
    val pulseTransition = rememberInfiniteTransition(label = "mesh_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Restart),
        label = "pulse_radius"
    )
    val accentPulseColor = if (connectedCount > 0) SignalGreen else c.accent

    LinkoCard(contentPadding = PaddingValues(16.dp), cornerRadius = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(68.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    drawCircle(
                        color = c.border,
                        radius = maxR * 0.9f,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                    if (isActive || btScanning || wifiScanning) {
                        drawCircle(
                            color = accentPulseColor.copy(alpha = (1f - pulse) * 0.65f),
                            radius = maxR * pulse,
                            center = center,
                            style = Stroke(width = 2.5f)
                        )
                    }
                    drawCircle(
                        color = if (isActive) accentPulseColor else c.textTertiary,
                        radius = 10f,
                        center = center
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isActive) "Offline Mesh Online" else "Offline Mesh Standby",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary
                )
                Text(
                    text = "Node $myNodeId · ECDH P-256",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent
                )
                Text(
                    text = statusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusPill(
                icon = Icons.Outlined.Bluetooth,
                label = if (btEnabled) "BT ON" else "BT OFF",
                active = btEnabled,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Outlined.Wifi,
                label = when {
                    wifiConnected && wifiRole.isNotBlank() -> "P2P $wifiRole"
                    wifiConnected -> "P2P Linked"
                    else -> "Wi-Fi Direct"
                },
                active = wifiConnected,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                icon = Icons.Outlined.Hub,
                label = "$relayedCount relayed",
                active = relayedCount > 0,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatusPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LinkoThemeTokens.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) SignalGreen.copy(alpha = 0.14f) else c.surfaceHigh)
            .border(
                1.dp,
                if (active) SignalGreen.copy(alpha = 0.5f) else c.border,
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) SignalGreen else c.textTertiary,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) SignalGreen else c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MeshPeerRow(
    peer: MeshPeer,
    hasEncryptionKey: Boolean,
    onConnect: () -> Unit,
    onDirectMessage: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    LinkoCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box {
                LinkoAvatar(
                    displayName = peer.displayTitle,
                    colorHex = peer.colorHex,
                    size = 44.dp,
                    badgeIcon = if (peer.transport == MeshTransport.BT) Icons.Outlined.Bluetooth else Icons.Outlined.Wifi
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(if (peer.isConnected) SignalGreen else c.textTertiary)
                        .border(2.dp, c.surface, CircleShape)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = peer.displayTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (hasEncryptionKey) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = "End-to-end encrypted",
                            tint = SignalGreen,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                val meta = buildList {
                    add(peer.transport.label)
                    when {
                        peer.isConnected -> add("Connected")
                        peer.isPaired -> add("Paired")
                        else -> add("Nearby")
                    }
                    if (peer.handle.isNotBlank()) add("@${peer.handle}")
                    if (hasEncryptionKey) add("E2EE")
                }.joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (peer.isConnected) SignalGreen else c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (peer.isConnected) {
                OutlinedButton(
                    onClick = onDirectMessage,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Chat", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                Button(
                    onClick = onConnect,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Link", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
