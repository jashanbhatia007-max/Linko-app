package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallMissed
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.IncomingCall
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun CallHistoryDialog(
    myUid: String,
    calls: List<IncomingCall>,
    userAvatars: Map<String, String?>,
    onDismiss: () -> Unit,
    onCallBack: (conversationId: String, callType: String) -> Unit
) {
    val c = LinkoThemeTokens.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Calls")
                        Text("Call History", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (calls.isEmpty()) {
                    LinkoEmptyState(
                        icon = Icons.Outlined.History,
                        eyebrow = "No Calls",
                        title = "History is empty",
                        subtitle = "Your voice and video calls will appear here with 1-tap callback."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                    ) {
                        items(calls, key = { it.id }) { call ->
                            val isOutgoing = call.callerUid == myUid
                            val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            val peerColor = if (isOutgoing) call.calleeColor else call.callerColor
                            val isMissed = call.status == "missed" || call.status == "declined"
                            val timeLabel = call.updatedAt?.toDate()?.let {
                                SimpleDateFormat("MMM d, h:mm a", Locale.US).format(it)
                            } ?: ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LinkoAvatar(
                                    displayName = peerName.ifBlank { "LINKO User" },
                                    colorHex = peerColor,
                                    size = 44.dp,
                                    avatarBase64 = userAvatars[peerUid]
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        peerName.ifBlank { "LINKO User" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isMissed && !isOutgoing) c.accent else c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isMissed -> Icons.AutoMirrored.Outlined.CallMissed
                                                isOutgoing -> Icons.AutoMirrored.Outlined.CallMade
                                                else -> Icons.AutoMirrored.Outlined.CallReceived
                                            },
                                            contentDescription = null,
                                            tint = if (isMissed) c.accent else SignalGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            buildString {
                                                append(if (isMissed) "Missed" else if (isOutgoing) "Outgoing" else "Incoming")
                                                append(" · ")
                                                append(if (call.callType == "video") "Video" else "Voice")
                                                if (timeLabel.isNotBlank()) append(" · $timeLabel")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (call.conversationId.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onCallBack(call.conversationId, "voice")
                                        },
                                        modifier = Modifier.testTag("call_history_voice_${call.id}")
                                    ) {
                                        Icon(Icons.Outlined.Call, contentDescription = "Voice call", tint = c.textPrimary, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onCallBack(call.conversationId, "video")
                                        },
                                        modifier = Modifier.testTag("call_history_video_${call.id}")
                                    ) {
                                        Icon(Icons.Outlined.Videocam, contentDescription = "Video call", tint = c.accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = c.borderSubtle, thickness = 0.8.dp)
                        }
                    }
                }
            }
        }
    }
}
