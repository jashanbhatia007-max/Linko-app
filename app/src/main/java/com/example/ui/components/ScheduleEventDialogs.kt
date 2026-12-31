package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.Conversation
import com.example.schedule.LinkoEvent
import com.example.schedule.ScheduleTimeUtils
import com.example.schedule.ScheduledMessage
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.parseHexColor
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEditEventDialog(
    myUid: String,
    conversations: List<Conversation>,
    existingEvent: LinkoEvent? = null,
    preselectedConversationIds: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (event: LinkoEvent, sendTo: List<Conversation>) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val defaultMs = remember(existingEvent) {
        existingEvent?.dateTimeMs ?: Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var title by remember { mutableStateOf(existingEvent?.title.orEmpty()) }
    var location by remember { mutableStateOf(existingEvent?.location.orEmpty()) }
    var note by remember { mutableStateOf(existingEvent?.note.orEmpty()) }
    var colorHex by remember { mutableStateOf(existingEvent?.colorHex ?: "#EF4444") }
    var reminderMinutes by remember { mutableIntStateOf(existingEvent?.reminderMinutesBefore ?: 15) }
    var dateTimeMs by remember { mutableLongStateOf(defaultMs) }
    var selectedConvIds by remember { mutableStateOf(preselectedConversationIds) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                text = if (existingEvent != null) "Edit Event" else "New Upcoming Event",
                color = c.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Event title") },
                    placeholder = { Text("Dinner, meeting, birthday…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("event_title_input")
                )

                // Date & Time row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("event_pick_date_button")
                    ) {
                        Icon(Icons.Outlined.CalendarToday, null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(ScheduleTimeUtils.formatShortDate(dateTimeMs), maxLines = 1, color = c.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("event_pick_time_button")
                    ) {
                        Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(ScheduleTimeUtils.formatTime(dateTimeMs), maxLines = 1, color = c.textPrimary)
                    }
                }

                // Quick presets
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickTimeChip("In 1 hr") {
                        dateTimeMs = Calendar.getInstance().apply {
                            add(Calendar.HOUR_OF_DAY, 1)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                    QuickTimeChip("Tonight 8 PM") {
                        dateTimeMs = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 20)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                        }.timeInMillis
                    }
                    QuickTimeChip("Tomorrow 9 AM") {
                        dateTimeMs = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }.timeInMillis
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { if (it.length <= 100) location = it },
                    label = { Text("Location (optional)") },
                    placeholder = { Text("Place, address, or link") },
                    leadingIcon = { Icon(Icons.Outlined.LocationOn, null, tint = c.textTertiary, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 240) note = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("Details or reminders") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                // Color picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Color", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinkoAvatarColors.take(6).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(
                                        BorderStroke(if (hex == colorHex) 2.dp else 0.dp, c.textPrimary),
                                        CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }

                // Reminder chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.NotificationsActive, null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Text("Reminder", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-1 to "Off", 0 to "At time", 15 to "15m", 60 to "1h", 1440 to "1d").forEach { (mins, label) ->
                            FilterChip(
                                selected = reminderMinutes == mins,
                                onClick = { reminderMinutes = mins },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Send invite right away
                if (conversations.isNotEmpty() && existingEvent == null) {
                    DotMatrixDivider()
                    Text(
                        text = "Send invite to people (optional)",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        conversations.take(8).forEach { conv ->
                            val checked = conv.id in selectedConvIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) c.accentSoft else c.canvas)
                                    .clickable {
                                        selectedConvIds = if (checked) selectedConvIds - conv.id else selectedConvIds + conv.id
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedConvIds = if (it) selectedConvIds + conv.id else selectedConvIds - conv.id
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent)
                                )
                                LinkoAvatar(displayName = conv.displayTitle(myUid), colorHex = conv.displayColor(myUid), size = 28.dp)
                                Text(
                                    text = conv.displayTitle(myUid),
                                    style = MaterialTheme.typography.bodySmall,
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
                    val event = (existingEvent ?: LinkoEvent(title = title, dateTimeMs = dateTimeMs)).copy(
                        title = title.trim(),
                        dateTimeMs = dateTimeMs,
                        location = location.trim(),
                        note = note.trim(),
                        colorHex = colorHex,
                        reminderMinutesBefore = reminderMinutes,
                        reminderSent = false
                    )
                    val targets = conversations.filter { it.id in selectedConvIds }
                    onSave(event, targets)
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                modifier = Modifier.height(48.dp).testTag("event_save_button")
            ) {
                Text(if (selectedConvIds.isNotEmpty() && existingEvent == null) "Save & Send" else "Save Event")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = c.textSecondary)
            }
        }
    )

    if (showDatePicker) {
        LinkoDatePickerModal(
            initialLocalMs = dateTimeMs,
            onDismiss = { showDatePicker = false },
            onSelected = { utcDateMs ->
                val cal = Calendar.getInstance().apply { timeInMillis = dateTimeMs }
                dateTimeMs = ScheduleTimeUtils.combineDateAndTime(
                    utcDateMs,
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        LinkoTimePickerModal(
            initialLocalMs = dateTimeMs,
            onDismiss = { showTimePicker = false },
            onSelected = { hour24, minute ->
                dateTimeMs = Calendar.getInstance().apply {
                    timeInMillis = dateTimeMs
                    set(Calendar.HOUR_OF_DAY, hour24)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                showTimePicker = false
            }
        )
    }
}

@Composable
fun ScheduleMessageDialog(
    myUid: String,
    conversations: List<Conversation>,
    preselectedConversation: Conversation? = null,
    existingMessage: ScheduledMessage? = null,
    initialText: String = "",
    onDismiss: () -> Unit,
    onSchedule: (targets: List<Conversation>, text: String, scheduledAtMs: Long) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val defaultAtMs = remember(existingMessage) {
        existingMessage?.scheduledAtMs ?: Calendar.getInstance().apply {
            add(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var text by remember { mutableStateOf(existingMessage?.text ?: initialText) }
    var scheduledAtMs by remember { mutableLongStateOf(defaultAtMs) }
    var selectedIds by remember {
        mutableStateOf(
            when {
                preselectedConversation != null -> setOf(preselectedConversation.id)
                existingMessage != null -> setOf(existingMessage.conversationId)
                else -> emptySet()
            }
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val lockRecipient = preselectedConversation != null || existingMessage != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                text = if (existingMessage != null) "Edit Scheduled Message" else "Schedule Message",
                color = c.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (lockRecipient) {
                    val label = preselectedConversation?.displayTitle(myUid)
                        ?: existingMessage?.conversationTitle
                        ?: "Chat"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.accentSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Schedule, null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text("To: $label", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        }
                    }
                } else if (conversations.isNotEmpty()) {
                    Text("Choose recipients", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Column(
                        modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        conversations.forEach { conv ->
                            val checked = conv.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) c.accentSoft else c.canvas)
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - conv.id else selectedIds + conv.id
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (it) selectedIds + conv.id else selectedIds - conv.id
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent)
                                )
                                LinkoAvatar(displayName = conv.displayTitle(myUid), colorHex = conv.displayColor(myUid), size = 28.dp)
                                Text(
                                    text = conv.displayTitle(myUid),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 2000) text = it },
                    label = { Text("Message") },
                    placeholder = { Text("Type what to send automatically…") },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("schedule_msg_input")
                )

                // Date & Time row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("schedule_pick_date_button")
                    ) {
                        Icon(Icons.Outlined.CalendarToday, null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(ScheduleTimeUtils.formatShortDate(scheduledAtMs), maxLines = 1, color = c.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("schedule_pick_time_button")
                    ) {
                        Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(16.dp), tint = c.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(ScheduleTimeUtils.formatTime(scheduledAtMs), maxLines = 1, color = c.textPrimary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickTimeChip("+15m") {
                        scheduledAtMs = System.currentTimeMillis() + 15 * 60_000L
                    }
                    QuickTimeChip("+1 hr") {
                        scheduledAtMs = System.currentTimeMillis() + 60 * 60_000L
                    }
                    QuickTimeChip("Tonight 8 PM") {
                        scheduledAtMs = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 20)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                        }.timeInMillis
                    }
                    QuickTimeChip("Tomorrow 9 AM") {
                        scheduledAtMs = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }.timeInMillis
                    }
                }

                Text(
                    text = "Will send: ${ScheduleTimeUtils.formatDateTime(scheduledAtMs)} (${ScheduleTimeUtils.formatCountdown(scheduledAtMs)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalGreen
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targets = if (preselectedConversation != null) {
                        listOf(preselectedConversation)
                    } else {
                        conversations.filter { it.id in selectedIds }
                    }
                    onSchedule(targets, text, scheduledAtMs)
                },
                enabled = text.isNotBlank() && (preselectedConversation != null || selectedIds.isNotEmpty()),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                modifier = Modifier.height(48.dp).testTag("schedule_confirm_button")
            ) {
                Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (existingMessage != null) "Update" else "Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = c.textSecondary)
            }
        }
    )

    if (showDatePicker) {
        LinkoDatePickerModal(
            initialLocalMs = scheduledAtMs,
            onDismiss = { showDatePicker = false },
            onSelected = { utcDateMs ->
                val cal = Calendar.getInstance().apply { timeInMillis = scheduledAtMs }
                scheduledAtMs = ScheduleTimeUtils.combineDateAndTime(
                    utcDateMs,
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        LinkoTimePickerModal(
            initialLocalMs = scheduledAtMs,
            onDismiss = { showTimePicker = false },
            onSelected = { hour24, minute ->
                scheduledAtMs = Calendar.getInstance().apply {
                    timeInMillis = scheduledAtMs
                    set(Calendar.HOUR_OF_DAY, hour24)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                showTimePicker = false
            }
        )
    }
}

@Composable
fun SendEventToChatsDialog(
    myUid: String,
    event: LinkoEvent,
    conversations: List<Conversation>,
    onDismiss: () -> Unit,
    onSend: (List<Conversation>) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Send Event Invite", color = c.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.canvas,
                    border = BorderStroke(1.dp, parseHexColor(event.colorHex).copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(event.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(ScheduleTimeUtils.formatDateTime(event.dateTimeMs), style = MaterialTheme.typography.labelSmall, color = c.accent)
                        if (event.location.isNotBlank()) {
                            Text(event.location, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                    }
                }
                if (conversations.isEmpty()) {
                    Text("No active chats yet. Start a chat first to send invites.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        conversations.forEach { conv ->
                            val checked = conv.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) c.accentSoft else c.canvas)
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - conv.id else selectedIds + conv.id
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (it) selectedIds + conv.id else selectedIds - conv.id
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent)
                                )
                                LinkoAvatar(displayName = conv.displayTitle(myUid), colorHex = conv.displayColor(myUid), size = 32.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(conv.displayTitle(myUid), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(conv.displayHandle(myUid), style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(conversations.filter { it.id in selectedIds }) },
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send (${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = c.textSecondary)
            }
        }
    )
}

@Composable
fun PickEventToSendDialog(
    events: List<LinkoEvent>,
    onDismiss: () -> Unit,
    onPickEvent: (LinkoEvent) -> Unit,
    onCreateNew: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Send Event", color = c.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (events.isEmpty()) {
                    Text(
                        "You don't have any upcoming events yet. Create one now to send an invite card.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                } else {
                    events.forEach { ev ->
                        val accent = parseHexColor(ev.colorHex)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.canvas,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickEvent(ev) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ScheduleTimeUtils.formatDateTime(ev.dateTimeMs), style = MaterialTheme.typography.labelSmall, color = c.accent)
                                    if (ev.location.isNotBlank()) {
                                        Text(ev.location, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Outlined.Send, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onCreateNew,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("New Event")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Close", color = c.textSecondary)
            }
        }
    )
}

@Composable
fun EventInviteBubbleCard(
    event: LinkoEvent,
    isMine: Boolean,
    alreadySaved: Boolean,
    onSaveEvent: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val eventColor = parseHexColor(event.colorHex)
    val fg = if (isMine) c.bubbleOutgoingText else c.bubbleIncomingText

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isMine) Color.White.copy(alpha = 0.14f) else c.canvas,
        border = BorderStroke(1.dp, eventColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(eventColor))
                Text(
                    text = "EVENT INVITE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = eventColor
                )
            }
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.CalendarToday, null, tint = eventColor, modifier = Modifier.size(14.dp))
                Text(
                    text = ScheduleTimeUtils.formatDateTime(event.dateTimeMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.9f)
                )
            }
            if (event.location.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.LocationOn, null, tint = fg.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                    Text(event.location, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.85f))
                }
            }
            if (event.note.isNotBlank()) {
                Text(event.note, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.75f))
            }
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onSaveEvent,
                enabled = !alreadySaved,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (alreadySaved) SignalGreen.copy(alpha = 0.25f) else eventColor,
                    contentColor = if (alreadySaved) SignalGreen else Color.White,
                    disabledContainerColor = SignalGreen.copy(alpha = 0.22f),
                    disabledContentColor = SignalGreen
                ),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Icon(
                    if (alreadySaved) Icons.Outlined.Check else Icons.Outlined.EventAvailable,
                    null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (alreadySaved) "Saved to Events" else "Add to My Events", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkoDatePickerModal(
    initialLocalMs: Long,
    onDismiss: () -> Unit,
    onSelected: (utcDateMidnightMs: Long) -> Unit
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = ScheduleTimeUtils.localDateToUtcPickerMillis(initialLocalMs)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = state.selectedDateMillis
                    if (chosen != null) onSelected(chosen) else onDismiss()
                },
                modifier = Modifier.height(48.dp)
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Cancel") }
        }
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkoTimePickerModal(
    initialLocalMs: Long,
    onDismiss: () -> Unit,
    onSelected: (hour24: Int, minute: Int) -> Unit
) {
    val cal = remember(initialLocalMs) { Calendar.getInstance().apply { timeInMillis = initialLocalMs } }
    val state = rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick Time") },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSelected(state.hour, state.minute) },
                modifier = Modifier.height(48.dp)
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
private fun QuickTimeChip(label: String, onClick: () -> Unit) {
    val c = LinkoThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = c.surfaceHigh,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textPrimary)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LinkoThemeTokens.colors.accent,
    unfocusedBorderColor = LinkoThemeTokens.colors.border,
    focusedContainerColor = LinkoThemeTokens.colors.canvas,
    unfocusedContainerColor = LinkoThemeTokens.colors.canvas,
    focusedTextColor = LinkoThemeTokens.colors.textPrimary,
    unfocusedTextColor = LinkoThemeTokens.colors.textPrimary
)
