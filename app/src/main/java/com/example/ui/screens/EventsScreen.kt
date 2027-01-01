package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.example.schedule.LinkoEvent
import com.example.schedule.ScheduleTimeUtils
import com.example.schedule.ScheduledMessage
import com.example.ui.LinkoViewModel
import com.example.ui.components.CreateEditEventDialog
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEmptyState
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.ScheduleMessageDialog
import com.example.ui.components.SendEventToChatsDialog
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.parseHexColor

@Composable
fun EventsScreen(
    viewModel: LinkoViewModel,
    onOpenSettings: () -> Unit = {}
) {
    val c = LinkoThemeTokens.colors
    val myUid = viewModel.uid
    val events by viewModel.events.collectAsState()
    val scheduledMessages by viewModel.scheduledMessages.collectAsState()
    val conversations by viewModel.conversations.collectAsState()

    var subTab by remember { mutableIntStateOf(0) } // 0 = Upcoming Events, 1 = Scheduled Messages
    var showCreateEvent by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<LinkoEvent?>(null) }
    var sendingEvent by remember { mutableStateOf<LinkoEvent?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var editingScheduled by remember { mutableStateOf<ScheduledMessage?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshScheduleFromDisk()
    }

    val upcomingEvents = remember(events) {
        events.filter { !it.isPast }.sortedBy { it.dateTimeMs }
    }
    val pastEvents = remember(events) {
        events.filter { it.isPast }.sortedByDescending { it.dateTimeMs }
    }
    val pendingCount = remember(scheduledMessages) {
        scheduledMessages.count { it.status == ScheduledMessage.STATUS_PENDING }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Events", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    val eyebrow = when {
                        subTab == 0 && upcomingEvents.isNotEmpty() -> "${upcomingEvents.size} upcoming"
                        subTab == 1 && pendingCount > 0 -> "$pendingCount scheduled"
                        else -> "Reminders & Timed Messages"
                    }
                    LinkoEyebrow(
                        text = eyebrow,
                        dotColor = if (upcomingEvents.isNotEmpty() || pendingCount > 0) SignalGreen else c.accent
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.textPrimary)
                }
            }

            // Sub-tab switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    leadingIcon = { Icon(Icons.Outlined.Event, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Upcoming (${upcomingEvents.size})", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.weight(1f).testTag("events_subtab_upcoming")
                )
                FilterChip(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    leadingIcon = { Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Scheduled ($pendingCount)", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.weight(1f).testTag("events_subtab_scheduled")
                )
            }

            Spacer(Modifier.height(10.dp))
            DotMatrixDivider(modifier = Modifier.padding(horizontal = 20.dp))

            if (subTab == 0) {
                if (events.isEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LinkoEmptyState(
                            icon = Icons.Outlined.CalendarToday,
                            eyebrow = "Plan & Share",
                            title = "No upcoming events",
                            subtitle = "Add birthdays, meetings, or hangouts with date & time reminders and send invite cards straight to any chat."
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { showCreateEvent = true },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("events_empty_add_button")
                        ) {
                            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Event")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (upcomingEvents.isNotEmpty()) {
                            item {
                                Text(
                                    "Upcoming",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.textPrimary
                                )
                            }
                            items(upcomingEvents, key = { it.id }) { ev ->
                                EventRowCard(
                                    event = ev,
                                    onSend = { sendingEvent = ev },
                                    onEdit = { editingEvent = ev },
                                    onDelete = { viewModel.deleteEvent(ev.id) }
                                )
                            }
                        }
                        if (pastEvents.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Past Events",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.textTertiary
                                )
                            }
                            items(pastEvents, key = { it.id }) { ev ->
                                EventRowCard(
                                    event = ev,
                                    isPast = true,
                                    onSend = { sendingEvent = ev },
                                    onEdit = { editingEvent = ev },
                                    onDelete = { viewModel.deleteEvent(ev.id) }
                                )
                            }
                        }
                    }
                }
            } else {
                if (scheduledMessages.isEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LinkoEmptyState(
                            icon = Icons.Outlined.Schedule,
                            eyebrow = "Timed Delivery",
                            title = "No scheduled messages",
                            subtitle = "Write a message now and pick any date and time. LINKO sends it automatically to the chosen chats."
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { showScheduleDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("scheduled_empty_add_button")
                        ) {
                            Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Schedule Message")
                        }
                    }
                } else {
                    val sorted = remember(scheduledMessages) {
                        scheduledMessages.sortedWith(
                            compareBy<ScheduledMessage> {
                                when (it.status) {
                                    ScheduledMessage.STATUS_PENDING -> 0
                                    ScheduledMessage.STATUS_FAILED -> 1
                                    else -> 2
                                }
                            }.thenBy { it.scheduledAtMs }
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sorted, key = { it.id }) { msg ->
                            ScheduledMessageCard(
                                msg = msg,
                                onSendNow = { viewModel.sendScheduledNow(msg) },
                                onEdit = { editingScheduled = msg },
                                onDelete = { viewModel.deleteScheduledMessage(msg.id) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (subTab == 0) showCreateEvent = true else showScheduleDialog = true
            },
            containerColor = c.accent,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .testTag("events_fab")
        ) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = if (subTab == 0) "Add upcoming event" else "Schedule message"
            )
        }
    }

    if (showCreateEvent || editingEvent != null) {
        CreateEditEventDialog(
            myUid = myUid,
            conversations = conversations,
            existingEvent = editingEvent,
            onDismiss = {
                showCreateEvent = false
                editingEvent = null
            },
            onSave = { event, targets ->
                viewModel.saveEvent(event, alsoSendTo = targets)
                showCreateEvent = false
                editingEvent = null
            }
        )
    }

    sendingEvent?.let { ev ->
        SendEventToChatsDialog(
            myUid = myUid,
            event = ev,
            conversations = conversations,
            onDismiss = { sendingEvent = null },
            onSend = { targets ->
                viewModel.sendEventToConversations(ev, targets)
                sendingEvent = null
            }
        )
    }

    if (showScheduleDialog || editingScheduled != null) {
        ScheduleMessageDialog(
            myUid = myUid,
            conversations = conversations,
            existingMessage = editingScheduled,
            onDismiss = {
                showScheduleDialog = false
                editingScheduled = null
            },
            onSchedule = { targets, text, atMs ->
                val edit = editingScheduled
                if (edit != null) {
                    val conv = conversations.firstOrNull { it.id == edit.conversationId }
                    if (conv != null) {
                        viewModel.scheduleMessage(listOf(conv), text, atMs, existingId = edit.id)
                    }
                } else {
                    viewModel.scheduleMessage(targets, text, atMs)
                }
                showScheduleDialog = false
                editingScheduled = null
            }
        )
    }
}

@Composable
private fun EventRowCard(
    event: LinkoEvent,
    isPast: Boolean = false,
    onSend: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val accent = parseHexColor(event.colorHex)
    val countdown = remember(event.dateTimeMs) { ScheduleTimeUtils.formatCountdown(event.dateTimeMs) }

    LinkoCard(
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.fillMaxWidth().clickable { onEdit() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isPast) c.textTertiary else accent)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isPast) c.textSecondary else c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isPast) c.surfaceHigh else accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = if (isPast) c.textTertiary else accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.CalendarToday, null, tint = c.textTertiary, modifier = Modifier.size(13.dp))
                    Text(
                        text = ScheduleTimeUtils.formatDateTime(event.dateTimeMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
                if (event.location.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.LocationOn, null, tint = c.textTertiary, modifier = Modifier.size(13.dp))
                        Text(event.location, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (event.note.isNotBlank()) {
                    Text(event.note, style = MaterialTheme.typography.bodySmall, color = c.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (event.reminderMinutesBefore >= 0 && !isPast) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.NotificationsActive, null, tint = SignalGreen, modifier = Modifier.size(12.dp))
                        Text(
                            text = ScheduleTimeUtils.reminderLabel(event.reminderMinutesBefore),
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSend,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send to People", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit event", tint = c.textSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete event", tint = c.textTertiary)
            }
        }
    }
}

@Composable
private fun ScheduledMessageCard(
    msg: ScheduledMessage,
    onSendNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val isPending = msg.status == ScheduledMessage.STATUS_PENDING
    val isSent = msg.status == ScheduledMessage.STATUS_SENT
    val statusColor = when {
        isSent -> SignalGreen
        msg.status == ScheduledMessage.STATUS_FAILED -> c.accent
        else -> Color(0xFFF59E0B)
    }
    val statusLabel = when {
        isSent -> "Sent"
        msg.status == ScheduledMessage.STATUS_FAILED -> "Failed"
        else -> ScheduleTimeUtils.formatCountdown(msg.scheduledAtMs)
    }

    LinkoCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "To: ${msg.conversationTitle}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = statusColor.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isSent -> Icons.Outlined.CheckCircle
                            msg.status == ScheduledMessage.STATUS_FAILED -> Icons.Outlined.ErrorOutline
                            else -> Icons.Outlined.Schedule
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = statusColor
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = msg.text,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isSent && msg.sentAtMs != null) {
                "Sent ${ScheduleTimeUtils.formatDateTime(msg.sentAtMs)}"
            } else {
                "Scheduled for ${ScheduleTimeUtils.formatDateTime(msg.scheduledAtMs)}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary
        )
        if (!msg.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(msg.errorMessage, style = MaterialTheme.typography.labelSmall, color = c.accent)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isSent) {
                OutlinedButton(
                    onClick = onSendNow,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(15.dp), tint = c.accent)
                    Spacer(Modifier.width(6.dp))
                    Text("Send Now", color = c.accent, style = MaterialTheme.typography.labelMedium)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (isPending) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit scheduled message", tint = c.textSecondary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete scheduled message", tint = c.textTertiary)
            }
        }
    }
}
