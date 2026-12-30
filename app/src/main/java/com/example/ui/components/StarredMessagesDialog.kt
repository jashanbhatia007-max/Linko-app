package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StarredMessageItem
import com.example.ui.theme.LinkoThemeTokens
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun StarredMessagesDialog(
    items: List<StarredMessageItem>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onJumpToChat: (conversationId: String) -> Unit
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
                        LinkoEyebrow(text = "Saved")
                        Text("Starred Messages", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp)
                        }
                    }
                    items.isEmpty() -> {
                        LinkoEmptyState(
                            icon = Icons.Outlined.StarBorder,
                            eyebrow = "Empty",
                            title = "No starred messages",
                            subtitle = "Long-press or tap any message and choose Star to save it here."
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                        ) {
                            items(items, key = { "${it.conversationId}_${it.message.id}" }) { item ->
                                val timeStr = item.message.createdAt?.toDate()?.let {
                                    SimpleDateFormat("MMM d, h:mm a", Locale.US).format(it)
                                } ?: ""
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onDismiss()
                                            onJumpToChat(item.conversationId)
                                        }
                                        .padding(vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.Star, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            item.conversationTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = c.accent,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(timeStr, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${item.message.senderName}: ${
                                            when (item.message.messageType) {
                                                "image" -> "Photo"
                                                "video" -> "Video"
                                                "voice" -> "Voice note"
                                                "file" -> item.message.mediaName ?: "File"
                                                "poll" -> "Poll: ${item.message.pollQuestion.orEmpty()}"
                                                else -> item.decryptedText
                                            }
                                        }",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.textPrimary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(color = c.borderSubtle, thickness = 0.8.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
