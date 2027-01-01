package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen

@Composable
fun FindScreen(
    viewModel: LinkoViewModel,
    onOpenQr: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val c = LinkoThemeTokens.colors
    val myProfile by viewModel.profile.collectAsState()
    val result by viewModel.lookupResult.collectAsState()
    val busy by viewModel.lookupBusy.collectAsState()
    val error by viewModel.lookupError.collectAsState()
    val startingChat by viewModel.startingChat.collectAsState()

    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Find", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                LinkoEyebrow(text = "Global exact lookup")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onOpenQr, modifier = Modifier.testTag("find_qr_button")) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = "Scan or show QR", tint = c.textPrimary)
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("open_settings_button")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.textPrimary)
                }
            }
        }

        // My Identity Pill
        myProfile?.let { me ->
            LinkoCard(contentPadding = PaddingValues(14.dp), cornerRadius = 16.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LinkoAvatar(me.displayName, me.avatarColor, size = 44.dp, avatarBase64 = me.avatarBase64)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Your Identity", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                        Text("@${me.handle}", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(me.linkoId, style = MaterialTheme.typography.labelMedium, color = c.accent)
                    }
                    OutlinedButton(
                        onClick = onOpenQr,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("My QR", style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
                    }
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; if (it.isBlank()) viewModel.clearLookup() },
            label = { Text("Enter @username or LNK-XXXX-XXXX") },
            placeholder = { Text("@alex or LNK-7K2M-9P4Q") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = c.accent) },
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
            modifier = Modifier.fillMaxWidth().testTag("find_lookup_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { viewModel.lookupUser(query) },
                enabled = query.isNotBlank() && !busy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.canvas),
                modifier = Modifier.weight(1f).height(50.dp).testTag("find_search_button")
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), c.canvas, strokeWidth = 2.dp)
                else Text("Lookup Identity", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = onOpenQr,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(50.dp).testTag("find_scan_qr_button")
            ) {
                Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan QR", color = c.textPrimary)
            }
        }

        if (!error.isNullOrBlank()) {
            LinkoCard(backgroundColor = c.accentSoft, borderColor = c.accent.copy(alpha = 0.5f)) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
            }
        }

        result?.let { peer ->
            DotMatrixDivider()
            LinkoCard(
                borderColor = SignalGreen.copy(alpha = 0.55f),
                contentPadding = PaddingValues(20.dp),
                cornerRadius = 20.dp
            ) {
                LinkoEyebrow(text = "Identity Found", dotColor = SignalGreen)
                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LinkoAvatar(
                        displayName = peer.displayName,
                        colorHex = peer.avatarColor,
                        size = 62.dp,
                        avatarBase64 = peer.avatarBase64
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(peer.displayName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text("@${peer.handle}", style = MaterialTheme.typography.labelLarge, color = c.accent)
                        Text(peer.linkoId, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    }
                }
                if (peer.bio.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(peer.bio, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (peer.uid == viewModel.uid) {
                            viewModel.showToast("That's your own LINKO identity.")
                        } else {
                            viewModel.startChatWith(peer) { conv ->
                                onOpenConversation(conv.id)
                            }
                        }
                    },
                    enabled = !startingChat,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_chat_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    if (startingChat) {
                        CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Opening Chat…", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    } else {
                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start Chat", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }

        LinkoCard(contentPadding = PaddingValues(16.dp), cornerRadius = 16.dp) {
            LinkoEyebrow(text = "Privacy Guarantee", dotColor = c.textTertiary)
            Spacer(Modifier.height(6.dp))
            Text(
                "LINKO disables global directory browsing. People can only discover you if they know your exact @handle, LNK-XXXX-XXXX ID, or scan your QR code.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
    }
}
