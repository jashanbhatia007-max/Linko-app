package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaUtils
import com.example.mesh.MeshPacket
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MAPS_URL_REGEX = Regex("https://maps\\.google\\.com/\\?q=[^\\s]+")

@Composable
fun MeshSosBanner(
    sosPacket: MeshPacket,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val mapsUrl = remember(sosPacket.text) {
        MAPS_URL_REGEX.find(sosPacket.text)?.value
    }

    LinkoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mesh_active_sos_banner"),
        backgroundColor = c.accent,
        borderColor = Color.White.copy(alpha = 0.45f),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Outlined.WarningAmber,
                contentDescription = "SOS alert",
                tint = Color.White,
                modifier = Modifier.size(24.dp).padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "SOS ALERT · ${sosPacket.originName}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = sosPacket.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                if (mapsUrl != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Outlined.LocationOn, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("Open GPS Pin in Maps", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("mesh_dismiss_sos_button")
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Dismiss SOS alert", tint = Color.White)
            }
        }
    }
}

@Composable
fun MeshMessageBubble(
    pkt: MeshPacket,
    isMine: Boolean,
    isPlayingVoice: Boolean,
    voiceSpeed: Float,
    onToggleVoice: () -> Unit,
    onCycleVoiceSpeed: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val timeLabel = remember(pkt.timestampMs) {
        SimpleDateFormat("h:mm a", Locale.US).format(Date(pkt.timestampMs))
    }
    val isSos = pkt.kind == MeshPacket.KIND_SOS
    val mapsUrl = remember(pkt.text, isSos) {
        if (isSos) MAPS_URL_REGEX.find(pkt.text)?.value else null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (!isMine) {
            Text(
                text = "${pkt.originName} · @${pkt.originHandle}",
                style = MaterialTheme.typography.labelSmall,
                color = c.accent,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
            )
        }

        val bubbleColor = when {
            isSos -> c.accentSoft
            isMine -> c.bubbleOutgoing
            else -> c.bubbleIncoming
        }
        val bubbleBorder = when {
            isSos -> BorderStroke(1.5.dp, c.accent)
            isMine -> null
            else -> BorderStroke(1.dp, c.border)
        }
        val txtColor = when {
            isSos -> c.textPrimary
            isMine -> c.bubbleOutgoingText
            else -> c.bubbleIncomingText
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp
            ),
            color = bubbleColor,
            border = bubbleBorder,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                when (pkt.kind) {
                    MeshPacket.KIND_SOS -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "EMERGENCY SOS",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.accent
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(text = pkt.text, style = MaterialTheme.typography.bodyMedium, color = txtColor)
                        if (mapsUrl != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Icon(Icons.Outlined.LocationOn, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open in Maps", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    MeshPacket.KIND_IMAGE -> {
                        val bmp = remember(pkt.mediaBase64) {
                            MediaUtils.decodeBase64ToBitmap(pkt.mediaBase64)
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = pkt.mediaName ?: "Offline photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 230.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = pkt.text.ifBlank { pkt.mediaName ?: "Offline photo" },
                                style = MaterialTheme.typography.bodySmall,
                                color = txtColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!pkt.mediaBase64.isNullOrBlank()) {
                                IconButton(
                                    onClick = {
                                        val res = MediaUtils.saveBase64ImageToGallery(context, pkt.mediaBase64, pkt.mediaName)
                                        val msg = res.getOrElse { "Could not save photo" }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("mesh_save_photo_${pkt.id}")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Save photo to gallery", tint = c.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }

                    MeshPacket.KIND_VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onToggleVoice,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isMine) Color.White.copy(alpha = 0.22f) else c.accent)
                                    .testTag("mesh_voice_play_${pkt.id}")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                    contentDescription = if (isPlayingVoice) "Stop voice clip" else "Play voice clip",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.GraphicEq, null, tint = txtColor.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (isPlayingVoice) "Playing…" else "Walkie-Talkie",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = txtColor
                                    )
                                }
                                Text(
                                    text = pkt.mediaName ?: "Offline voice clip",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = txtColor.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isMine) Color.White.copy(alpha = 0.18f) else c.surfaceHigh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCycleVoiceSpeed() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                val label = if (voiceSpeed == 1f) "1x" else if (voiceSpeed == 1.5f) "1.5x" else "2x"
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = txtColor
                                )
                            }
                        }
                    }

                    MeshPacket.KIND_FILE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMine) Color.White.copy(alpha = 0.14f) else c.canvas)
                                .clickable {
                                    if (!pkt.mediaBase64.isNullOrBlank()) {
                                        MediaUtils.openBase64File(
                                            context,
                                            pkt.mediaBase64,
                                            pkt.mediaName ?: "attachment",
                                            pkt.mediaMime ?: "application/octet-stream"
                                        )
                                    } else {
                                        Toast.makeText(context, "File data unavailable", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = if (isMine) Color.White else c.accent, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pkt.mediaName ?: pkt.text.ifBlank { "Offline file" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = txtColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Tap to open offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = txtColor.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = pkt.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = txtColor
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (pkt.encrypted) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "End-to-end encrypted",
                            tint = SignalGreen,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "E2EE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = SignalGreen
                        )
                    }
                    val hopText = when {
                        isMine -> "TTL ${pkt.ttl}"
                        pkt.hops == 0 -> "${pkt.transport.label} · Direct"
                        else -> "${pkt.transport.label} · ${pkt.hops} hop${if (pkt.hops == 1) "" else "s"}"
                    }
                    Text(
                        text = hopText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = c.accent
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = txtColor.copy(alpha = 0.58f)
                    )
                }
            }
        }
    }
}
