package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Conversation
import com.example.data.LookupResult
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEmptyState
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.LinkoLogoMark
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatsScreen(
    viewModel: LinkoViewModel,
    onOpenConversation: (String) -> Unit,
    onOpenQr: () -> Unit,
    onOpenFind: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val conversations by viewModel.conversations.collectAsState()
    val calls by viewModel.calls.collectAsState()
    val dismissedMissedId by viewModel.dismissedMissedCallId.collectAsState()
    val myUid = viewModel.uid

    var searchQuery by remember { mutableStateOf("") }
    var showCreateGroup by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Conversation?>(null) }

    val latestMissedCall = remember(calls, dismissedMissedId, myUid) {
        calls.firstOrNull {
            it.status == "missed" && it.calleeUid == myUid && it.id != dismissedMissedId
        }
    }

    val filtered = remember(conversations, searchQuery, myUid) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) conversations
        else conversations.filter {
            it.displayTitle(myUid).lowercase().contains(q) ||
                it.displayHandle(myUid).lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        // Minimal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinkoLogoMark(size = 34.dp)
                Column {
                    Text("Chats", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    LinkoEyebrow(text = "${conversations.size} active", dotColor = c.accent)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onOpenQr, modifier = Modifier.testTag("chats_qr_button")) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = "QR Connect", tint = c.textPrimary)
                }
                IconButton(onClick = { showCreateGroup = true }, modifier = Modifier.testTag("new_group_button")) {
                    Icon(Icons.Outlined.GroupAdd, contentDescription = "New Group", tint = c.textPrimary)
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search chats or groups", color = c.textTertiary) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = c.textTertiary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.border,
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedTextColor = c.textPrimary,
                unfocusedTextColor = c.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("chats_search_input")
        )

        Spacer(Modifier.height(12.dp))

        // Missed Calls Banner with 1-tap Call Back
        if (latestMissedCall != null) {
            LinkoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = c.accentSoft,
                borderColor = c.accent.copy(alpha = 0.55f),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(c.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.CallMissed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Missed ${latestMissedCall.callType} call",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent
                        )
                        Text(
                            text = latestMissedCall.callerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            val conv = conversations.firstOrNull { it.id == latestMissedCall.conversationId }
                            if (conv != null) {
                                viewModel.dismissMissedCallBanner(latestMissedCall.id)
                                viewModel.startCall(conv, latestMissedCall.callType)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                        modifier = Modifier.testTag("missed_call_back_button")
                    ) {
                        Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Call Back", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = { viewModel.dismissMissedCallBanner(latestMissedCall.id) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        DotMatrixDivider(modifier = Modifier.padding(horizontal = 20.dp))

        if (filtered.isEmpty()) {
            LinkoEmptyState(
                icon = Icons.Outlined.ChatBubbleOutline,
                eyebrow = "End-to-End Encrypted",
                title = if (searchQuery.isBlank()) "No conversations yet" else "No matching chats",
                subtitle = "Look up someone by @username, LNK-XXXX-XXXX ID, or scan their QR code to start an encrypted chat.",
                modifier = Modifier.weight(1f),
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenFind,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.canvas)
                        ) {
                            Text("Find People")
                        }
                        Button(
                            onClick = onOpenQr,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                        ) {
                            Text("QR Connect")
                        }
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { conv ->
                    val otherTyping = conv.typingUids.any { it != myUid }
                    val timeLabel = conv.lastMessageAt?.toDate()?.let { formatShortTime(it) }.orEmpty()
                    LinkoCard(
                        onClick = { onOpenConversation(conv.id) },
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("conversation_row_${conv.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LinkoAvatar(
                                displayName = conv.displayTitle(myUid),
                                colorHex = conv.displayColor(myUid),
                                size = 48.dp,
                                badgeIcon = if (conv.type == "group") Icons.Outlined.Groups else null
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = conv.displayTitle(myUid),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (conv.type == "direct") {
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Encrypted",
                                            tint = c.accent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Text(
                                        text = if (otherTyping) "typing…" else conv.lastPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (otherTyping) c.accent else c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { deleteCandidate = conv },
                                modifier = Modifier.testTag("delete_chat_${conv.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete chat",
                                    tint = c.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroup) {
        CreateGroupDialog(
            viewModel = viewModel,
            onDismiss = { showCreateGroup = false },
            onCreated = { conv ->
                showCreateGroup = false
                onOpenConversation(conv.id)
            }
        )
    }

    deleteCandidate?.let { conv ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = c.surface,
            title = { Text("Delete conversation?", color = c.textPrimary) },
            text = {
                Text(
                    "This deletes \"${conv.displayTitle(myUid)}\" and its messages.",
                    color = c.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteConversation(conv.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel", color = c.textSecondary) }
            }
        )
    }
}

@Composable
private fun CreateGroupDialog(
    viewModel: LinkoViewModel,
    onDismiss: () -> Unit,
    onCreated: (Conversation) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(LinkoAvatarColors.first()) }
    var memberQuery by remember { mutableStateOf("") }
    var memberStatus by remember { mutableStateOf<String?>(null) }
    val addedMembers = remember { mutableStateListOf<LookupResult>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("New Group", color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Group Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(200) },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LinkoAvatarColors.take(7).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(
                                    BorderStroke(if (hex == color) 2.dp else 0.dp, c.textPrimary),
                                    CircleShape
                                )
                                .clickable { color = hex }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = memberQuery,
                        onValueChange = { memberQuery = it; memberStatus = null },
                        placeholder = { Text("@handle or LNK ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (memberQuery.isNotBlank()) {
                                viewModel.lookupUser(memberQuery)
                                memberStatus = "Searching…"
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.canvas)
                    ) { Text("Add") }
                }
                val lookupResult by viewModel.lookupResult.collectAsState()
                lookupResult?.let { found ->
                    if (addedMembers.none { it.uid == found.uid } && found.uid != viewModel.uid) {
                        TextButton(onClick = {
                            addedMembers.add(found)
                            viewModel.clearLookup()
                            memberQuery = ""
                            memberStatus = null
                        }) {
                            Text("+ Add ${found.displayName} (@${found.handle})", color = c.accent)
                        }
                    }
                }
                if (!memberStatus.isNullOrBlank() && lookupResult == null) {
                    Text(memberStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
                }
                if (addedMembers.isNotEmpty()) {
                    Text(
                        "Members: ${addedMembers.joinToString { "@${it.handle}" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        viewModel.createGroup(name, desc, color, addedMembers.toList(), onCreated)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        }
    )
}

internal fun formatShortTime(date: Date): String {
    val now = System.currentTimeMillis()
    val diff = now - date.time
    return if (diff < 24L * 60 * 60 * 1000) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}
