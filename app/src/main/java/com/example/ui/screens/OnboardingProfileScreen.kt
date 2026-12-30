package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.theme.LinkoAvatarColors
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.parseHexColor

@Composable
fun OnboardingProfileScreen(
    viewModel: LinkoViewModel,
    onOpenRecovery: () -> Unit,
    onCompleted: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current

    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(LinkoAvatarColors.first()) }
    var avatarBase64 by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val compressed = MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 1080, quality = 88, maxBytes = 520_000)
            if (compressed != null) avatarBase64 = compressed.base64
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = c.textSecondary,
        unfocusedLabelColor = c.textTertiary,
        cursorColor = c.accent,
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surface
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LinkoEyebrow(text = "New Identity")
            TextButton(onClick = onOpenRecovery) {
                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accent)
                Spacer(Modifier.width(6.dp))
                Text("Restore Key", color = c.textPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }

        Column {
            Text(
                text = "Claim your\nLINKO identity.",
                style = MaterialTheme.typography.displayMedium,
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your @handle and auto-generated LNK ID make you discoverable without sharing your email or phone number.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
        }

        // Avatar Preview + Picker
        LinkoCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.clickable {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    LinkoAvatar(
                        displayName = displayName.ifBlank { "LK" },
                        colorHex = selectedColor,
                        size = 64.dp,
                        avatarBase64 = avatarBase64,
                        badgeIcon = Icons.Outlined.AddAPhoto
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName.ifBlank { "Your Name" },
                        style = MaterialTheme.typography.titleLarge,
                        color = c.textPrimary
                    )
                    Text(
                        text = if (handle.isBlank()) "@username" else "@${handle.lowercase().removePrefix("@")}",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent
                    )
                    Text(
                        text = "Tap avatar to add photo",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            DotMatrixDivider()
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LinkoAvatarColors.take(8).forEach { hex ->
                    val selected = hex == selectedColor
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(hex))
                            .border(
                                BorderStroke(
                                    if (selected) 2.dp else 0.dp,
                                    if (selected) c.textPrimary else Color.Transparent
                                ),
                                CircleShape
                            )
                            .clickable { selectedColor = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it.take(50); errorMsg = null },
            label = { Text("Display Name") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_display_name")
        )

        OutlinedTextField(
            value = handle,
            onValueChange = {
                handle = it.lowercase().filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '_' }.take(24)
                errorMsg = null
            },
            label = { Text("Unique @username") },
            prefix = { Text("@", color = c.accent) },
            supportingText = { Text("3–24 lowercase letters, numbers, or underscores", color = c.textTertiary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_handle")
        )

        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it.take(160) },
            label = { Text("Short Bio (optional)") },
            minLines = 2,
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_bio")
        )

        if (!errorMsg.isNullOrBlank()) {
            LinkoCard(
                backgroundColor = c.accentSoft,
                borderColor = c.accent.copy(alpha = 0.5f),
                cornerRadius = 12.dp
            ) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
            }
        }

        Button(
            onClick = {
                if (displayName.trim().isEmpty()) {
                    errorMsg = "Please enter a display name."
                    return@Button
                }
                if (handle.length < 3) {
                    errorMsg = "Username must be at least 3 characters."
                    return@Button
                }
                isSaving = true
                errorMsg = null
                viewModel.claimProfile(
                    handle = handle,
                    displayName = displayName,
                    bio = bio,
                    avatarColor = selectedColor,
                    avatarBase64 = avatarBase64
                ) { res ->
                    isSaving = false
                    res.onSuccess { onCompleted() }
                        .onFailure { errorMsg = it.localizedMessage ?: "Failed to claim profile." }
                }
            },
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("claim_profile_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = Color.White
            )
        ) {
            if (isSaving) {
                CircularProgressIndicator(Modifier.size(20.dp), Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Generating E2EE Keys…")
            } else {
                Text(
                    "Create Profile & Keys",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
