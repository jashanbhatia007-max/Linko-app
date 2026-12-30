package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MonetizationOn
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Conversation
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import kotlin.random.Random

data class ChatWallpaperPreset(
    val id: String,
    val label: String,
    val topColor: Color,
    val bottomColor: Color,
    val dotMatrix: Boolean = false
)

val LINKO_WALLPAPERS: List<ChatWallpaperPreset> = listOf(
    ChatWallpaperPreset("default", "Obsidian", Color(0xFF09090B), Color(0xFF09090B), false),
    ChatWallpaperPreset("dot_grid", "Dot Matrix", Color(0xFF09090B), Color(0xFF101014), true),
    ChatWallpaperPreset("midnight", "Midnight Blue", Color(0xFF070B14), Color(0xFF0F172A), false),
    ChatWallpaperPreset("crimson", "Crimson Mist", Color(0xFF14080A), Color(0xFF09090B), false),
    ChatWallpaperPreset("emerald", "Emerald Dusk", Color(0xFF06120E), Color(0xFF09090B), false),
    ChatWallpaperPreset("slate", "Carbon Slate", Color(0xFF121318), Color(0xFF1C1E26), true)
)

fun wallpaperBrush(presetId: String, isDark: Boolean, defaultCanvas: Color): Brush {
    if (!isDark && presetId == "default") {
        return Brush.verticalGradient(listOf(defaultCanvas, defaultCanvas))
    }
    val preset = LINKO_WALLPAPERS.firstOrNull { it.id == presetId } ?: LINKO_WALLPAPERS.first()
    if (!isDark && preset.id != "default") {
        return Brush.verticalGradient(
            listOf(
                preset.topColor.copy(alpha = 0.08f),
                defaultCanvas
            )
        )
    }
    return Brush.verticalGradient(listOf(preset.topColor, preset.bottomColor))
}

@Composable
fun WallpaperPickerDialog(
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Column {
                LinkoEyebrow(text = "Appearance", dotColor = c.accent)
                Text("Chat Wallpaper", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LINKO_WALLPAPERS.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { preset ->
                            val active = preset.id == selectedId
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSelect(preset.id)
                                        onDismiss()
                                    }
                                    .testTag("wallpaper_${preset.id}"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) c.accent else c.border
                                ),
                                color = Color.Transparent
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(preset.topColor, preset.bottomColor)))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.align(Alignment.BottomStart)
                                    )
                                    if (active) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = c.accent,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .align(Alignment.TopEnd)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) }
        }
    )
}

private val FULL_REACTION_EMOJIS = listOf(
    "❤️", "😂", "😮", "😢", "👏", "🔥", "👍", "👎",
    "🙏", "🎉", "🥳", "😍", "🥰", "😎", "🤩", "💯",
    "✨", "⚡", "💪", "🤝", "🫶", "🙌", "🤯", "🤔",
    "😅", "😊", "😉", "😇", "😴", "😭", "😡", "🤡",
    "💀", "👻", "🫡", "🤫", "🤭", "🫠", "👀", "💎",
    "🚀", "🌟", "🌈", "☀️", "🌙", "☕", "🍕", "🎮",
    "🎵", "📸", "🏆", "🎯", "🧠", "💡", "🛡️", "🔒"
)

@Composable
fun FullEmojiPickerDialog(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pick Reaction", color = c.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(FULL_REACTION_EMOJIS) { emoji ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onPick(emoji)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 22.sp)
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun ReactionDetailsDialog(
    reactions: Map<String, List<String>>,
    memberNames: Map<String, String>,
    myUid: String,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val entries = reactions.entries.filter { it.value.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Reactions", color = c.textPrimary) },
        text = {
            if (entries.isEmpty()) {
                Text("No reactions yet.", color = c.textSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { it.key }) { (emoji, uids) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(emoji, fontSize = 20.sp)
                                Text(
                                    "${uids.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.textSecondary
                                )
                            }
                            val names = uids.joinToString(", ") { u ->
                                if (u == myUid) "You" else memberNames[u]?.ifBlank { null } ?: u.take(8)
                            }
                            Text(
                                names,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = c.textPrimary) }
        }
    )
}

@Composable
fun ContactNoteDialog(
    defaultName: String,
    initialNickname: String,
    initialNote: String,
    onSave: (nickname: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    var nickname by remember { mutableStateOf(initialNickname) }
    var note by remember { mutableStateOf(initialNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.EditNote, contentDescription = null, tint = c.accent)
                Text("Nickname & Note", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Private to your phone only — $defaultName won't see this.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { if (it.length <= 40) nickname = it },
                    label = { Text("Local nickname") },
                    placeholder = { Text(defaultName) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("contact_nickname_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = { Text("Private note") },
                    placeholder = { Text("Met at school, birthday, reminder…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("contact_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(nickname, note)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                modifier = Modifier.testTag("contact_note_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        }
    )
}

private val TRUTH_PROMPTS = listOf(
    "What's the funniest thing that happened to you this week?",
    "What's a secret talent nobody in this chat knows about?",
    "If you could relive one day from this year, which one?",
    "What's the last song you played on repeat?",
    "What's your most unpopular food opinion?",
    "Who's the last person you searched online?"
)

private val DARE_PROMPTS = listOf(
    "Send your most recent non-personal screenshot!",
    "Drop a 5-second voice note singing your favorite chorus.",
    "Reply to the next 3 messages using only emojis.",
    "Share the most embarrassing autocorrect text you remember.",
    "Send a photo of whatever is directly to your left right now.",
    "Give everyone in this chat a 2-word nickname."
)

@Composable
fun FunToolsDialog(
    onSendResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Column {
                LinkoEyebrow(text = "Mini Games", dotColor = c.accent)
                Text("Fun Tools", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FunToolRow(
                    icon = Icons.Outlined.MonetizationOn,
                    title = "Flip a Coin",
                    subtitle = "Heads or Tails"
                ) {
                    val side = if (Random.nextBoolean()) "Heads" else "Tails"
                    onSendResult("🪙 Coin Flip: $side")
                    onDismiss()
                }
                FunToolRow(
                    icon = Icons.Outlined.Casino,
                    title = "Roll a Die",
                    subtitle = "Random 1–6"
                ) {
                    val roll = Random.nextInt(1, 7)
                    onSendResult("🎲 Rolled a $roll")
                    onDismiss()
                }
                FunToolRow(
                    icon = Icons.Outlined.Numbers,
                    title = "Lucky Number",
                    subtitle = "Random 1–100"
                ) {
                    val n = Random.nextInt(1, 101)
                    onSendResult("🔢 Random Number: $n")
                    onDismiss()
                }
                FunToolRow(
                    icon = Icons.Outlined.Psychology,
                    title = "Truth Question",
                    subtitle = "Send a random Truth prompt"
                ) {
                    val prompt = TRUTH_PROMPTS.random()
                    onSendResult("❓ Truth: $prompt")
                    onDismiss()
                }
                FunToolRow(
                    icon = Icons.Outlined.Whatshot,
                    title = "Dare Challenge",
                    subtitle = "Send a random Dare challenge"
                ) {
                    val prompt = DARE_PROMPTS.random()
                    onSendResult("🔥 Dare: $prompt")
                    onDismiss()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) }
        }
    )
}

@Composable
private fun FunToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}

@Composable
fun BroadcastMessageDialog(
    conversations: List<Conversation>,
    myUid: String,
    nicknames: Map<String, String>,
    onSendBroadcast: (targets: List<Conversation>, text: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val selectedIds = remember { mutableStateListOf<String>() }
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Column {
                LinkoEyebrow(text = "Multi-Send", dotColor = c.accent)
                Text("Broadcast Message", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1000) text = it },
                    placeholder = { Text("Type message to send to selected chats…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("broadcast_message_input")
                )
                Text(
                    "Recipients (${selectedIds.size} selected)",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary
                )
                if (conversations.isEmpty()) {
                    Text("No chats available yet.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(conversations, key = { it.id }) { conv ->
                            val peerUid = if (conv.type == "direct") conv.peerUid(myUid) else ""
                            val label = if (conv.type == "direct" && !nicknames[peerUid].isNullOrBlank()) {
                                nicknames[peerUid]!!
                            } else {
                                conv.displayTitle(myUid)
                            }
                            val checked = conv.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) c.accentSoft else c.surfaceHigh)
                                    .clickable {
                                        if (checked) selectedIds.remove(conv.id) else selectedIds.add(conv.id)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        if (on && conv.id !in selectedIds) selectedIds.add(conv.id)
                                        else if (!on) selectedIds.remove(conv.id)
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targets = conversations.filter { it.id in selectedIds }
                    if (targets.isNotEmpty() && text.isNotBlank()) {
                        onSendBroadcast(targets, text.trim())
                        onDismiss()
                    }
                },
                enabled = selectedIds.isNotEmpty() && text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                modifier = Modifier.testTag("broadcast_send_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send (${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        }
    )
}
