package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mesh.MeshPeer
import com.example.mesh.MeshTransport
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val MeshBtBlue = Color(0xFF38BDF8)

@Composable
fun MeshNetworkMap(
    isActive: Boolean,
    myNodeId: String,
    peers: List<MeshPeer>,
    knownKeys: Map<String, String>,
    onSelectPeer: (MeshPeer) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LinkoThemeTokens.colors
    val displayPeers = remember(peers) {
        peers.distinctBy { if (it.linkoId.isNotBlank()) it.linkoId else it.key }.take(8)
    }

    val transition = rememberInfiniteTransition(label = "topology_anim")
    val packetProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "packet_dot"
    )
    val ringPulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "ring_pulse"
    )

    LinkoCard(
        modifier = modifier.fillMaxWidth().testTag("mesh_network_map_card"),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Mesh Topology",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary
                )
                Text(
                    text = if (displayPeers.isEmpty()) "Waiting for nearby nodes" else "Tap a node to open a private DM",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapLegendDot(color = MeshBtBlue, label = "BT")
                MapLegendDot(color = SignalGreen, label = "Wi-Fi")
                MapLegendDot(color = c.accent, label = "E2EE")
            }
        }

        Spacer(Modifier.height(10.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.canvas)
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val centerPx = Offset(widthPx / 2f, heightPx / 2f)
            val orbitRadiusPx = minOf(widthPx, heightPx) * 0.34f

            val nodeOffsets = remember(displayPeers, widthPx, heightPx) {
                val count = displayPeers.size
                displayPeers.mapIndexed { index, _ ->
                    val angle = (-PI / 2.0) + (2.0 * PI * index / maxOf(1, count))
                    Offset(
                        x = centerPx.x + (cos(angle) * orbitRadiusPx).toFloat(),
                        y = centerPx.y + (sin(angle) * orbitRadiusPx).toFloat()
                    )
                }
            }

            // Lines, concentric radar rings, and animated packet dots
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxR = minOf(size.width, size.height) * 0.44f
                drawCircle(
                    color = c.border.copy(alpha = 0.6f),
                    radius = maxR,
                    center = centerPx,
                    style = Stroke(width = 1.2f)
                )
                drawCircle(
                    color = c.border.copy(alpha = 0.45f),
                    radius = maxR * 0.66f,
                    center = centerPx,
                    style = Stroke(width = 1.2f)
                )
                if (isActive) {
                    drawCircle(
                        color = c.accent.copy(alpha = (1f - ringPulse) * 0.35f),
                        radius = maxR * ringPulse,
                        center = centerPx,
                        style = Stroke(width = 2f)
                    )
                }

                val dashed = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                displayPeers.forEachIndexed { i, peer ->
                    val target = nodeOffsets[i]
                    val linkColor = if (peer.transport == MeshTransport.BT) MeshBtBlue else SignalGreen
                    if (peer.isConnected) {
                        drawLine(
                            color = linkColor.copy(alpha = 0.85f),
                            start = centerPx,
                            end = target,
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )
                        val t = (packetProgress + i * 0.27f) % 1f
                        val dotPos = Offset(
                            x = centerPx.x + (target.x - centerPx.x) * t,
                            y = centerPx.y + (target.y - centerPx.y) * t
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 5.5f,
                            center = dotPos
                        )
                        drawCircle(
                            color = linkColor,
                            radius = 3.5f,
                            center = dotPos
                        )
                    } else {
                        drawLine(
                            color = c.textTertiary.copy(alpha = 0.45f),
                            start = centerPx,
                            end = target,
                            strokeWidth = 2f,
                            pathEffect = dashed
                        )
                    }
                }
            }

            // Center "YOU" node
            val centerSize = 54.dp
            val centerSizePx = with(density) { centerSize.toPx() }
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (centerPx.x - centerSizePx / 2f).roundToInt(),
                            (centerPx.y - centerSizePx / 2f).roundToInt()
                        )
                    }
                    .size(centerSize)
                    .clip(CircleShape)
                    .background(if (isActive) c.accent else c.surfaceHigh)
                    .border(2.dp, Color.White.copy(alpha = if (isActive) 0.85f else 0.2f), CircleShape),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "YOU",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = if (isActive) Color.White else c.textSecondary
                )
                Text(
                    text = myNodeId.takeLast(4),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = if (isActive) Color.White.copy(alpha = 0.85f) else c.textTertiary,
                    maxLines = 1
                )
            }

            // Peer nodes (48.dp touch target)
            displayPeers.forEachIndexed { i, peer ->
                val pos = nodeOffsets[i]
                val hasKey = peer.linkoId.isNotBlank() && knownKeys.containsKey(peer.linkoId)
                val accent = if (peer.transport == MeshTransport.BT) MeshBtBlue else SignalGreen
                val chipSize = 52.dp
                val chipSizePx = with(density) { chipSize.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pos.x - chipSizePx / 2f).roundToInt(),
                                (pos.y - chipSizePx / 2f).roundToInt()
                            )
                        }
                        .size(chipSize)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPeer(peer) }
                        .testTag("mesh_map_node_${peer.key}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (peer.isConnected) accent.copy(alpha = 0.22f) else c.surface)
                                .border(
                                    width = if (peer.isConnected) 2.dp else 1.dp,
                                    color = if (peer.isConnected) accent else c.border,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = peer.displayTitle.take(2).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = if (peer.isConnected) accent else c.textPrimary,
                                maxLines = 1
                            )
                            if (hasKey) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "End-to-end encrypted",
                                    tint = c.accent,
                                    modifier = Modifier
                                        .size(11.dp)
                                        .align(Alignment.BottomEnd)
                                        .clip(CircleShape)
                                        .background(c.canvas)
                                        .padding(1.dp)
                                )
                            }
                        }
                        Text(
                            text = if (peer.handle.isNotBlank()) "@${peer.handle.take(7)}" else peer.displayTitle.take(7),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLegendDot(color: Color, label: String) {
    val c = LinkoThemeTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = c.textTertiary
        )
    }
}

@Composable
fun MeshSosDialog(
    onDismiss: () -> Unit,
    onSendSos: (note: String, includeGps: Boolean) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var note by remember { mutableStateOf("") }
    var includeGps by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        icon = {
            Icon(
                Icons.Outlined.WarningAmber,
                contentDescription = "Emergency SOS",
                tint = c.accent,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text("Broadcast SOS Beacon", color = c.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Sends an urgent alarm across every nearby Bluetooth & Wi-Fi Direct node up to 10 hops away with no internet required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 160) note = it },
                    placeholder = { Text("Optional status note (e.g. Need water / battery low)", color = c.textTertiary) },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedContainerColor = c.canvas,
                        unfocusedContainerColor = c.canvas,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("mesh_sos_note_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.MyLocation, null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Include GPS pin", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text("Attaches last known coordinates", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                        }
                    }
                    Switch(
                        checked = includeGps,
                        onCheckedChange = { includeGps = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = c.accent
                        ),
                        modifier = Modifier.testTag("mesh_sos_gps_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSendSos(note, includeGps) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp).testTag("mesh_sos_confirm_button")
            ) {
                Icon(Icons.Outlined.WarningAmber, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Broadcast SOS", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = c.textSecondary)
            }
        }
    )
}
