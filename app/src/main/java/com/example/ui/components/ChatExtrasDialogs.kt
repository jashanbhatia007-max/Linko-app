package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChatMessage
import com.example.data.MediaUtils
import com.example.ui.theme.LinkoThemeTokens

@Composable
fun CreatePollDialog(
    onDismiss: () -> Unit,
    onSendPoll: (question: String, options: List<String>) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Group Poll")
                        Text("Create Poll", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }

                OutlinedTextField(
                    value = question,
                    onValueChange = { if (it.length <= 200) question = it },
                    label = { Text("Question") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("poll_question_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { if (it.length <= 80) options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("poll_option_$idx"),
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = if (options.size > 2) {
                            {
                                IconButton(onClick = { options.removeAt(idx) }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove option", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null
                    )
                }

                if (options.size < 5) {
                    OutlinedButton(
                        onClick = { options.add("") },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Option")
                    }
                }

                val cleanOpts = options.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                Button(
                    onClick = {
                        onSendPoll(question.trim(), cleanOpts)
                        onDismiss()
                    },
                    enabled = question.isNotBlank() && cleanOpts.size >= 2,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("poll_send_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    Icon(Icons.Outlined.Poll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Poll")
                }
            }
        }
    }
}

@Composable
fun SharedMediaGalleryDialog(
    messages: List<ChatMessage>,
    onDismiss: () -> Unit,
    onOpenMedia: (ChatMessage) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val mediaItems = remember(messages) {
        messages.filter { !it.deleted && !it.isExpired() && it.messageType in listOf("image", "video", "file") }
            .reversed()
    }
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
                        LinkoEyebrow(text = "Gallery")
                        Text("Shared Media (${mediaItems.size})", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (mediaItems.isEmpty()) {
                    LinkoEmptyState(
                        icon = Icons.Outlined.PermMedia,
                        eyebrow = "Empty",
                        title = "No media shared yet",
                        subtitle = "Photos, videos, and files sent in this chat will appear here."
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(mediaItems, key = { it.id }) { msg ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceHigh)
                                    .clickable {
                                        onDismiss()
                                        onOpenMedia(msg)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (msg.messageType == "image" && !msg.mediaBase64.isNullOrBlank()) {
                                    val bmp = remember(msg.mediaBase64) {
                                        try {
                                            val clean = msg.mediaBase64.substringAfter("base64,", msg.mediaBase64)
                                            val bytes = Base64.decode(clean, Base64.DEFAULT)
                                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                    bmp?.let {
                                        Image(
                                            bitmap = it.asImageBitmap(),
                                            contentDescription = msg.mediaName ?: "Shared photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(6.dp)
                                    ) {
                                        Icon(
                                            if (msg.messageType == "video") Icons.Outlined.PlayCircle else Icons.Outlined.Description,
                                            contentDescription = msg.messageType,
                                            tint = if (msg.messageType == "video") c.accent else c.textSecondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            msg.mediaName ?: msg.messageType,
                                            style = MaterialTheme.typography.labelSmall,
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
            }
        }
    }
}

@Composable
fun GroupInviteDialog(
    groupTitle: String,
    inviteCode: String,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val qrBitmap = remember(inviteCode) { MediaUtils.generateQrBitmap(inviteCode, 512) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Invite")
                        Text("Group Invite", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                Text(groupTitle, style = MaterialTheme.typography.titleMedium, color = c.textSecondary)
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    qrBitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "Group Invite QR",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.surfaceHigh,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Text(
                        inviteCode,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = c.accent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Group Invite Code", inviteCode))
                        onToast("Copied $inviteCode")
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy Invite Code")
                }
            }
        }
    }
}

@Composable
fun JoinGroupByCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var code by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Join Group")
                        Text("Enter Invite Code", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(16) },
                    label = { Text("LNK-GRP-XXXXXX") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("join_group_code_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        onJoin(code.trim())
                        onDismiss()
                    },
                    enabled = code.trim().matches(Regex("^LNK-GRP-[A-Z0-9]{4,8}$")),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("join_group_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Join Group")
                }
            }
        }
    }
}

@Composable
fun ReportUserDialog(
    targetName: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: String) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val presets = listOf("Spam or scam", "Harassment", "Impersonation", "Inappropriate content")
    var selected by remember { mutableStateOf(presets.first()) }
    var extra by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Safety")
                        Text("Report $targetName", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                presets.forEach { reason ->
                    val isSel = selected == reason
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selected = reason },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) c.accentSoft else c.surfaceHigh,
                        border = BorderStroke(1.dp, if (isSel) c.accent else c.border)
                    ) {
                        Text(
                            reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSel) c.accent else c.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = extra,
                    onValueChange = { if (it.length <= 200) extra = it },
                    label = { Text("Details (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        val full = if (extra.isNotBlank()) "$selected: ${extra.trim()}" else selected
                        onSubmit(full)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("report_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Submit Report")
                }
            }
        }
    }
}
