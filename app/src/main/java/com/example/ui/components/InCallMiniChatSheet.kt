package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.ui.theme.LinkoRed
import com.example.ui.theme.SignalGreen

/**
 * Translucent slide-up mini chat drawer used inside both 1:1 CallOverlay and GroupCallOverlay.
 * Reads and sends real encrypted messages inside the active conversation without ending the call.
 */
@Composable
fun InCallMiniChatSheet(
    visible: Boolean,
    title: String,
    messages: List<ChatMessage>,
    decrypted: Map<String, String>,
    myUid: String,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(visible, messages.size) {
        if (visible && messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 380.dp)
                .imePadding(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = Color(0xEC141418),
            border = BorderStroke(1.dp, Color(0xFF27272A))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "IN-CALL CHAT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFFFAFAFA)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_in_call_chat_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close mini chat", tint = Color(0xFFA1A1AA))
                    }
                }

                Spacer(Modifier.height(6.dp))

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val recent = messages.takeLast(30)
                    if (recent.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Drop a note, link, or number during the call.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFA1A1AA)
                                )
                            }
                        }
                    } else {
                        items(recent, key = { it.id }) { msg ->
                            val isMe = msg.senderUid == myUid
                            val body = when {
                                msg.deleted -> "Message deleted"
                                msg.messageType == "text" -> decrypted[msg.id].orEmpty().ifBlank { "…" }
                                msg.messageType == "image" -> "Photo${msg.caption?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}"
                                msg.messageType == "video" -> "Video"
                                msg.messageType == "voice" -> "Voice message"
                                else -> msg.caption ?: msg.mediaName ?: msg.messageType
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isMe) LinkoRed.copy(alpha = 0.25f) else Color(0xFF27272A),
                                    modifier = Modifier.widthIn(max = 260.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                        if (!isMe && msg.senderName.isNotBlank()) {
                                            Text(
                                                msg.senderName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SignalGreen
                                            )
                                        }
                                        Text(
                                            body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFFAFAFA)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Message without hanging up…", color = Color(0xFF71717A)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("in_call_chat_input"),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LinkoRed,
                            unfocusedBorderColor = Color(0xFF27272A),
                            focusedTextColor = Color(0xFFFAFAFA),
                            unfocusedTextColor = Color(0xFFFAFAFA),
                            focusedContainerColor = Color(0xFF09090B),
                            unfocusedContainerColor = Color(0xFF09090B)
                        )
                    )
                    IconButton(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotEmpty()) {
                                onSend(clean)
                                draft = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(LinkoRed, CircleShape)
                            .testTag("in_call_chat_send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send message",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
