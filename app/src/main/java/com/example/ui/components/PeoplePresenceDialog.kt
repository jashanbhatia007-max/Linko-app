package com.example.ui.components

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PeerPresence
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import java.text.SimpleDateFormat
import java.util.Locale

data class PresencePersonEntry(
    val uid: String,
    val name: String,
    val handle: String,
    val colorHex: String,
    val avatarBase64: String?,
    val directConversationId: String?,
    val presence: PeerPresence?
)

@Composable
fun PeoplePresenceDialog(
    people: List<PresencePersonEntry>,
    onOpenChat: (PresencePersonEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    var filter by remember { mutableIntStateOf(0) } // 0 = All, 1 = Online, 2 = Offline
    val nowMs = remember(people) { System.currentTimeMillis() }

    val onlinePeople = people.filter { it.presence?.isCurrentlyOnline(nowMs) == true }
    val offlinePeople = people.filter { it.presence?.isCurrentlyOnline(nowMs) != true }
    val shown = when (filter) {
        1 -> onlinePeople
        2 -> offlinePeople
        else -> onlinePeople + offlinePeople
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (onlinePeople.isNotEmpty()) SignalGreen else c.textTertiary)
                )
                Text("Online & Offline", color = c.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = filter == 0,
                        onClick = { filter = 0 },
                        label = { Text("All (${people.size})") },
                        modifier = Modifier.testTag("presence_filter_all")
                    )
                    FilterChip(
                        selected = filter == 1,
                        onClick = { filter = 1 },
                        label = { Text("Online (${onlinePeople.size})") },
                        modifier = Modifier.testTag("presence_filter_online")
                    )
                    FilterChip(
                        selected = filter == 2,
                        onClick = { filter = 2 },
                        label = { Text("Offline (${offlinePeople.size})") },
                        modifier = Modifier.testTag("presence_filter_offline")
                    )
                }

                if (shown.isEmpty()) {
                    Text(
                        when (filter) {
                            1 -> "Nobody is online right now."
                            2 -> "Everyone is currently online."
                            else -> "Start a chat to see contacts' online status."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(shown, key = { it.uid }) { person ->
                            val isOnline = person.presence?.isCurrentlyOnline(nowMs) == true
                            val statusText = when {
                                isOnline -> "Online now"
                                person.presence == null -> "Offline"
                                !person.presence.showLastSeen -> "Status hidden"
                                person.presence.lastSeenAt != null -> {
                                    "Offline · Last seen ${SimpleDateFormat("h:mm a", Locale.US).format(person.presence.lastSeenAt.toDate())}"
                                }
                                else -> "Offline"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceHigh)
                                    .clickable { onOpenChat(person) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box {
                                    LinkoAvatar(
                                        displayName = person.name,
                                        colorHex = person.colorHex,
                                        size = 40.dp,
                                        avatarBase64 = person.avatarBase64
                                    )
                                    if (person.presence?.showLastSeen != false) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .align(Alignment.BottomEnd)
                                                .clip(CircleShape)
                                                .background(if (isOnline) SignalGreen else c.textTertiary)
                                                .border(2.dp, c.surfaceHigh, CircleShape)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOnline) SignalGreen else c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (person.handle.isNotBlank()) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "@${person.handle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = c.textPrimary)
            }
        }
    )
}
