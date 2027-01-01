package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Conversation
import com.example.data.LookupResult
import com.example.data.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.LinkoViewModel
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.BroadcastMessageDialog
import com.example.ui.components.CallHistoryDialog
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.JoinGroupByCodeDialog
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEmptyState
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.LinkoLogoMark
import com.example.ui.components.PeoplePresenceDialog
import com.example.ui.components.PresencePersonEntry
import com.example.ui.components.StarredMessagesDialog
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatsScreen(
    viewModel: LinkoViewModel,
    onOpenConversation: (String) -> Unit,
    onOpenQr: () -> Unit,
    onOpenFind: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val c = LinkoThemeTokens.colors
    val conversations by viewModel.conversations.collectAsState()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val peerPresenceMap by viewModel.peerPresence.collectAsState()
    val unreadCounts by viewModel.unreadCounts.collectAsState()
    val contactNicknames by viewModel.contactNicknames.collectAsState()
    val starredItems by viewModel.starredMessages.collectAsState()
    val loadingStarred by viewModel.loadingStarred.collectAsState()
    val appLockPinHash by viewModel.appLockPinHash.collectAsState()
    val myProfile by viewModel.profile.collectAsState()
    val calls by viewModel.calls.collectAsState()
    val dismissedMissedId by viewModel.dismissedMissedCallId.collectAsState()
    val myUid = viewModel.uid

    var searchQuery by remember { mutableStateOf("") }
    var inboxFilter by remember { mutableStateOf(0) } // 0=All, 1=Unread, 2=Groups, 3=Direct
    var showCreateGroup by remember { mutableStateOf(false) }
    var showJoinGroup by remember { mutableStateOf(false) }
    var showBroadcast by remember { mutableStateOf(false) }
    var showCallHistory by remember { mutableStateOf(false) }
    var showStarred by remember { mutableStateOf(false) }
    var showPeoplePresence by remember { mutableStateOf(false) }
    var showHiddenFolder by remember { mutableStateOf(false) }
    var showHiddenPinPrompt by remember { mutableStateOf(false) }
    var showHeaderMoreMenu by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Conversation?>(null) }

    val blockedUids = myProfile?.blockedUids ?: emptyList()

    val presencePeople = remember(conversations, peerPresenceMap, userAvatars, blockedUids, myUid) {
        val byUid = linkedMapOf<String, PresencePersonEntry>()
        conversations.forEach { conv ->
            conv.memberUids.filter { it != myUid && it !in blockedUids }.forEach { peerUid ->
                val existing = byUid[peerUid]
                val dmId = if (conv.type == "direct") conv.id else existing?.directConversationId
                if (existing == null || (dmId != null && existing.directConversationId == null)) {
                    byUid[peerUid] = PresencePersonEntry(
                        uid = peerUid,
                        name = conv.memberNames[peerUid]?.ifBlank { null } ?: existing?.name ?: peerUid.take(8),
                        handle = conv.memberHandles[peerUid].orEmpty().ifBlank { existing?.handle.orEmpty() },
                        colorHex = conv.memberColors[peerUid] ?: existing?.colorHex ?: conv.accentColor,
                        avatarBase64 = userAvatars[peerUid] ?: existing?.avatarBase64,
                        directConversationId = dmId,
                        presence = peerPresenceMap[peerUid]
                    )
                }
            }
        }
        byUid.values.toList()
    }
    val onlineCount = presencePeople.count { it.presence?.isCurrentlyOnline() == true }

    val latestMissedCall = remember(calls, dismissedMissedId, myUid, blockedUids) {
        calls.firstOrNull {
            it.status == "missed" && it.calleeUid == myUid && it.callerUid !in blockedUids && it.id != dismissedMissedId
        }
    }

    val hiddenCount = remember(conversations, myUid) {
        conversations.count { myUid in it.hiddenByUids }
    }

    val filtered = remember(conversations, searchQuery, myUid, showHiddenFolder, blockedUids, inboxFilter, unreadCounts, contactNicknames) {
        val q = searchQuery.trim().lowercase()
        val scoped = conversations.filter { conv ->
            val isHidden = myUid in conv.hiddenByUids
            val isBlockedDirect = conv.type == "direct" && conv.peerUid(myUid) in blockedUids
            val tabMatch = when (inboxFilter) {
                1 -> (unreadCounts[conv.id] ?: 0) > 0
                2 -> conv.type == "group"
                3 -> conv.type == "direct"
                else -> true
            }
            !isBlockedDirect && (if (showHiddenFolder) isHidden else !isHidden) && tabMatch
        }
        val searched = if (q.isBlank()) scoped
        else scoped.filter { conv ->
            val peerUid = if (conv.type == "direct") conv.peerUid(myUid) else ""
            val nick = contactNicknames[peerUid].orEmpty().lowercase()
            conv.displayTitle(myUid).lowercase().contains(q) ||
                conv.displayHandle(myUid).lowercase().contains(q) ||
                (nick.isNotBlank() && nick.contains(q))
        }
        searched.sortedWith(
            compareByDescending<Conversation> { myUid in it.pinnedByUids }
                .thenByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
        )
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
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showCreateGroup = true }, modifier = Modifier.testTag("new_group_button")) {
                    Icon(Icons.Outlined.GroupAdd, contentDescription = "New Group", tint = c.textPrimary)
                }
                Box {
                    IconButton(onClick = { showHeaderMoreMenu = true }, modifier = Modifier.testTag("chats_more_button")) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "More options", tint = c.textPrimary)
                    }
                    DropdownMenu(
                        expanded = showHeaderMoreMenu,
                        onDismissRequest = { showHeaderMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("QR Connect") },
                            leadingIcon = { Icon(Icons.Outlined.QrCode2, null) },
                            onClick = { showHeaderMoreMenu = false; onOpenQr() }
                        )
                        DropdownMenuItem(
                            text = { Text("Call History") },
                            leadingIcon = { Icon(Icons.Outlined.History, null) },
                            onClick = { showHeaderMoreMenu = false; showCallHistory = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Starred Messages") },
                            leadingIcon = { Icon(Icons.Outlined.StarBorder, null) },
                            onClick = {
                                showHeaderMoreMenu = false
                                viewModel.loadStarredMessages()
                                showStarred = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Broadcast Message") },
                            leadingIcon = { Icon(Icons.Outlined.Campaign, null) },
                            onClick = { showHeaderMoreMenu = false; showBroadcast = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Join Group by Code") },
                            leadingIcon = { Icon(Icons.Outlined.Key, null) },
                            onClick = { showHeaderMoreMenu = false; showJoinGroup = true }
                        )
                    }
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("open_settings_button")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.textPrimary)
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

        Spacer(Modifier.height(8.dp))

        // Clean Filter Strip (extra actions live in top-right More menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0 to "All", 1 to "Unread", 2 to "Groups", 3 to "Direct").forEach { (id, label) ->
                FilterChip(
                    selected = inboxFilter == id,
                    onClick = { inboxFilter = id },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("inbox_filter_${label.lowercase()}")
                )
            }
            FilterChip(
                selected = false,
                onClick = { showPeoplePresence = true },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (onlineCount > 0) SignalGreen else c.textTertiary)
                    )
                },
                label = { Text("Online ($onlineCount)", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("chip_online_people")
            )
            if (hiddenCount > 0 || showHiddenFolder) {
                FilterChip(
                    selected = showHiddenFolder,
                    onClick = {
                        if (showHiddenFolder) {
                            showHiddenFolder = false
                        } else if (appLockPinHash.isNotBlank()) {
                            showHiddenPinPrompt = true
                        } else {
                            showHiddenFolder = true
                        }
                    },
                    leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Hidden ($hiddenCount)", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("chip_hidden_chats")
                )
            }
        }

        Spacer(Modifier.height(6.dp))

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
                eyebrow = "Private Messaging",
                title = if (searchQuery.isBlank()) "No conversations yet" else "No matching chats",
                subtitle = "Look up someone by @username, LNK-XXXX-XXXX ID, or scan their QR code to start chatting.",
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
            ) {
                items(filtered, key = { it.id }) { conv ->
                    val otherTyping = conv.typingUids.any { it != myUid }
                    val timeLabel = conv.lastMessageAt?.toDate()?.let { formatShortTime(it) }.orEmpty()
                    val isPinned = myUid in conv.pinnedByUids
                    val isMuted = myUid in conv.mutedByUids
                    val isHidden = myUid in conv.hiddenByUids
                    val unread = unreadCounts[conv.id] ?: 0
                    var menuOpen by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenConversation(conv.id) }
                            .testTag("conversation_row_${conv.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val peerUid = if (conv.type == "direct") conv.peerUid(myUid) else ""
                            val localTitle = if (conv.type == "direct" && !contactNicknames[peerUid].isNullOrBlank()) {
                                contactNicknames[peerUid]!!
                            } else {
                                conv.displayTitle(myUid)
                            }
                            val rowAvatar = if (conv.type == "group") conv.avatarBase64 else userAvatars[peerUid]
                            val rowPresence = if (conv.type == "direct") peerPresenceMap[peerUid] else null
                            val rowOnline = rowPresence?.isCurrentlyOnline() == true
                            Box {
                                LinkoAvatar(
                                    displayName = localTitle,
                                    colorHex = conv.displayColor(myUid),
                                    size = 50.dp,
                                    avatarBase64 = rowAvatar,
                                    badgeIcon = if (conv.type == "group") Icons.Outlined.Groups else null
                                )
                                if (conv.type == "direct" && rowPresence?.showLastSeen != false) {
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(if (rowOnline) SignalGreen else c.textTertiary)
                                            .border(2.dp, c.canvas, CircleShape)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isPinned) {
                                            Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = c.accent, modifier = Modifier.size(13.dp))
                                        }
                                        Text(
                                            text = localTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = c.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isMuted) {
                                            Icon(Icons.Outlined.NotificationsOff, contentDescription = "Muted", tint = c.textTertiary, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (unread > 0) c.accent else c.textTertiary
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (otherTyping) "typing…" else conv.lastPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (otherTyping) c.accent else c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (unread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isMuted) c.textTertiary else c.accent)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (unread > 99) "99+" else unread.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.testTag("chat_menu_${conv.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.MoreVert,
                                        contentDescription = "Chat options",
                                        tint = c.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isPinned) "Unpin chat" else "Pin chat") },
                                        leadingIcon = { Icon(Icons.Outlined.PushPin, null, Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; viewModel.togglePinChat(conv) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isMuted) "Unmute" else "Mute") },
                                        leadingIcon = { Icon(Icons.Outlined.NotificationsOff, null, Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; viewModel.toggleMuteChat(conv) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isHidden) "Unhide chat" else "Hide chat") },
                                        leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; viewModel.toggleHideChat(conv) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete chat", color = c.accent) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = c.accent, modifier = Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; deleteCandidate = conv }
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 82.dp, end = 20.dp)
                                .height(1.dp)
                                .background(c.border.copy(alpha = 0.6f))
                        )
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

    if (showJoinGroup) {
        JoinGroupByCodeDialog(
            onDismiss = { showJoinGroup = false },
            onJoin = { code ->
                viewModel.joinGroupByInvite(code) { convId ->
                    onOpenConversation(convId)
                }
            }
        )
    }

    if (showCallHistory) {
        CallHistoryDialog(
            myUid = myUid,
            calls = calls,
            userAvatars = userAvatars,
            onDismiss = { showCallHistory = false },
            onCallBack = { convId, callType ->
                val conv = conversations.firstOrNull { it.id == convId }
                if (conv != null) viewModel.startCall(conv, callType)
                else viewModel.showToast("Open the chat first to call back.")
            }
        )
    }

    if (showStarred) {
        StarredMessagesDialog(
            items = starredItems,
            isLoading = loadingStarred,
            onDismiss = { showStarred = false },
            onJumpToChat = onOpenConversation
        )
    }

    if (showPeoplePresence) {
        PeoplePresenceDialog(
            people = presencePeople,
            onOpenChat = { person ->
                showPeoplePresence = false
                if (!person.directConversationId.isNullOrBlank()) {
                    onOpenConversation(person.directConversationId)
                } else {
                    onOpenFind()
                }
            },
            onDismiss = { showPeoplePresence = false }
        )
    }

    if (showBroadcast) {
        val visibleConvs = conversations.filter { conv ->
            val isBlockedDirect = conv.type == "direct" && conv.peerUid(myUid) in blockedUids
            !isBlockedDirect && myUid !in conv.hiddenByUids
        }
        BroadcastMessageDialog(
            conversations = visibleConvs,
            myUid = myUid,
            nicknames = contactNicknames,
            onSendBroadcast = { targets, text -> viewModel.sendBroadcast(targets, text) },
            onDismiss = { showBroadcast = false }
        )
    }

    if (showHiddenPinPrompt) {
        AppLockOverlay(
            title = "Hidden Chats",
            subtitle = "Enter your PIN to unlock hidden chats",
            allowDismiss = true,
            onDismiss = { showHiddenPinPrompt = false },
            onVerifyPin = { viewModel.verifyAppLockPin(it) },
            onUnlocked = {
                showHiddenPinPrompt = false
                showHiddenFolder = true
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(LinkoAvatarColors.first()) }
    var groupAvatarBase64 by remember { mutableStateOf<String?>(null) }
    var memberQuery by remember { mutableStateOf("") }
    var memberStatus by remember { mutableStateOf<String?>(null) }
    val addedMembers = remember { mutableStateListOf<LookupResult>() }

    val groupPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 1080, quality = 88, maxBytes = 520_000)
                }
                if (compressed != null) groupAvatarBase64 = compressed.base64
                else viewModel.showToast("Could not load selected image.")
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("New Group", color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LinkoAvatar(
                        displayName = name.ifBlank { "Group" },
                        colorHex = color,
                        size = 56.dp,
                        avatarBase64 = groupAvatarBase64,
                        badgeIcon = Icons.Outlined.Groups,
                        modifier = Modifier
                            .clickable {
                                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("create_group_avatar_button")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (groupAvatarBase64 == null) "Add Group Photo" else "Change Photo")
                        }
                        if (groupAvatarBase64 != null) {
                            TextButton(
                                onClick = { groupAvatarBase64 = null },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Remove photo", color = c.accent, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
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
                val lookupBusy by viewModel.lookupBusy.collectAsState()
                val lookupError by viewModel.lookupError.collectAsState()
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
                if (lookupBusy) {
                    Text("Searching…", style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
                } else if (!lookupError.isNullOrBlank()) {
                    Text(lookupError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.accent)
                } else if (!memberStatus.isNullOrBlank() && lookupResult == null) {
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
                        viewModel.createGroup(name, desc, color, addedMembers.toList(), groupAvatarBase64, onCreated)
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
        SimpleDateFormat("h:mm a", Locale.US).format(date)
    } else {
        SimpleDateFormat("MMM d", Locale.US).format(date)
    }
}
