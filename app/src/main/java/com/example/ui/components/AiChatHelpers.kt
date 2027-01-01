package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.ChatSummaryUiState
import com.example.ai.SmartReplyUiState
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen

/**
 * Compact Smart Reply suggestion strip rendered right above the chat composer when requested.
 */
@Composable
fun SmartReplyChipStrip(
    state: SmartReplyUiState,
    onPickReply: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LinkoThemeTokens.colors
    AnimatedVisibility(
        visible = state !is SmartReplyUiState.Idle,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = "Smart Reply",
                    tint = c.accent,
                    modifier = Modifier.size(16.dp)
                )
                when (state) {
                    is SmartReplyUiState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = c.accent
                        )
                        Text(
                            "Thinking of replies…",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    is SmartReplyUiState.Error -> {
                        Text(
                            state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                    is SmartReplyUiState.Ready -> {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.suggestions.forEachIndexed { idx, suggestion ->
                                Surface(
                                    onClick = { onPickReply(suggestion) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = c.surfaceHigh,
                                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("smart_reply_chip_$idx")
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.textPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                    SmartReplyUiState.Idle -> Unit
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Dismiss suggestions",
                        tint = c.textTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Structured Chat Summary modal showing headline TL;DR, bullet highlights, and action items.
 */
@Composable
fun ChatSummaryDialog(
    chatTitle: String,
    state: ChatSummaryUiState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(22.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(20.dp))
                        Column {
                            LinkoEyebrow("AI SUMMARY")
                            Text(chatTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close summary", tint = c.textSecondary)
                    }
                }

                when (state) {
                    is ChatSummaryUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(12.dp))
                            Text("Summarizing recent messages…", color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is ChatSummaryUiState.Error -> {
                        Text(state.message, color = c.accent, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Try Again")
                        }
                    }
                    is ChatSummaryUiState.Ready -> {
                        val s = state.summary
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.accentSoft,
                            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("TL;DR", style = MaterialTheme.typography.labelSmall, color = c.accent, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(s.headline, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                            }
                        }

                        if (s.highlights.isNotEmpty()) {
                            Text("Key Highlights", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            s.highlights.forEach { bullet ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("•", color = c.accent, fontWeight = FontWeight.Bold)
                                    Text(bullet, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (s.actionItems.isNotEmpty()) {
                            Text("Action Items & Follow-ups", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            s.actionItems.forEach { item ->
                                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = SignalGreen, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                                    Text(item, style = MaterialTheme.typography.bodySmall, color = c.textPrimary, modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        Text(
                            "Generated on demand only when you tap Summarize.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary
                        )
                    }
                    ChatSummaryUiState.Idle -> Unit
                }
            }
        }
    }
}
