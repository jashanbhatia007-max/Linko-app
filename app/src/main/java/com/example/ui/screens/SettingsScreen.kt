package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.crypto.LinkoCrypto
import com.example.data.MediaUtils
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen

@Composable
fun SettingsScreen(
    viewModel: LinkoViewModel,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenQr: () -> Unit,
    onSignOut: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val backupHint by viewModel.backupKeyHint.collectAsState()

    var showEditProfile by remember { mutableStateOf(false) }
    var showRenameHandle by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var generatedBackupKey by remember { mutableStateOf<String?>(null) }

    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val comp = MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 360, quality = 68, maxBytes = 80_000)
            if (comp != null) viewModel.updateProfile(avatarBase64 = comp.base64)
        }
    }

    val p = profile ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            LinkoEyebrow(text = "Identity · Security · Mesh")
        }

        // Profile Card
        LinkoCard(contentPadding = PaddingValues(16.dp), cornerRadius = 20.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.clickable {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    LinkoAvatar(
                        displayName = p.displayName,
                        colorHex = p.avatarColor,
                        size = 62.dp,
                        avatarBase64 = p.avatarBase64,
                        badgeIcon = Icons.Outlined.AddAPhoto
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.displayName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    Text("@${p.handle}", style = MaterialTheme.typography.labelLarge, color = c.accent)
                    Text(p.linkoId, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                }
            }
            if (p.bio.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(p.bio, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showEditProfile = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                OutlinedButton(
                    onClick = { showRenameHandle = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("@handle")
                }
                OutlinedButton(
                    onClick = onOpenQr,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("settings_qr_button")
                ) {
                    Icon(Icons.Outlined.QrCode2, null, Modifier.size(18.dp), tint = c.accent)
                }
            }
            if (!p.avatarBase64.isNullOrBlank()) {
                TextButton(onClick = { viewModel.updateProfile(removeAvatar = true) }) {
                    Text("Remove Profile Photo", color = c.textTertiary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Appearance & Privacy Toggles
        LinkoCard(contentPadding = PaddingValues(16.dp)) {
            LinkoEyebrow(text = "Preferences")
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = "Dark Mode",
                subtitle = "Nothing OS #09090B canvas",
                checked = darkTheme,
                onCheckedChange = onToggleDarkTheme,
                testTag = "dark_theme_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            SettingsToggleRow(
                title = "Read Receipts",
                subtitle = "Share when you view messages",
                checked = p.readReceiptsEnabled,
                onCheckedChange = { viewModel.updateProfile(readReceiptsEnabled = it) },
                testTag = "read_receipts_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            SettingsToggleRow(
                title = "Typing Indicators",
                subtitle = "Show live typing state",
                checked = p.typingIndicatorsEnabled,
                onCheckedChange = { viewModel.updateProfile(typingIndicatorsEnabled = it) },
                testTag = "typing_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            Text("Default Packet TTL (Mesh Ready)", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 8).forEach { ttl ->
                    FilterChip(
                        selected = p.defaultTtl == ttl,
                        onClick = { viewModel.updateProfile(defaultTtl = ttl) },
                        label = { Text("$ttl hops", style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        // Notifications & Call Alerts
        LinkoCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Notifications, null, tint = if (notifGranted) SignalGreen else c.accent)
                    Column {
                        Text("Call & Message Alerts", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            if (notifGranted) "Active · full-screen incoming call ready" else "Permission needed for call alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(
                        onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Allow") }
                }
            }
        }

        // Secret Backup Key & Encrypted Export
        LinkoCard(contentPadding = PaddingValues(16.dp)) {
            LinkoEyebrow(text = "Backup & Recovery", dotColor = c.accent)
            Spacer(Modifier.height(8.dp))
            Text(
                if (backupHint.isBlank()) "Generate a secret backup key to recover your exact @handle and LNK ID on another device."
                else "Active key: $backupHint",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    viewModel.generateBackupKey { res ->
                        res.onSuccess { key -> generatedBackupKey = key }
                            .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to generate key.") }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_backup_key_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) {
                Icon(Icons.Outlined.Key, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (backupHint.isBlank()) "Generate Secret Backup Key" else "Rotate Secret Backup Key")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val json = viewModel.coreRepo.buildExportJson(p, conversations, includeKeyPair = false)
                    MediaUtils.shareTextFile(context, "linko_export_${p.handle}.json", json, "application/json")
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export JSON")
            }
        }

        // Danger / Session Actions
        LinkoCard(contentPadding = PaddingValues(12.dp)) {
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("disconnect_device_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = c.textPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Disconnect Device", color = c.textPrimary, modifier = Modifier.weight(1f))
            }
            DotMatrixDivider()
            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth().testTag("delete_account_button")
            ) {
                Icon(Icons.Outlined.DeleteForever, null, tint = c.accent)
                Spacer(Modifier.width(8.dp))
                Text("Delete Account", color = c.accent, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    // Secret Backup Key Reveal + Encrypted .linko-backup Export
    generatedBackupKey?.let { key ->
        AlertDialog(
            onDismissRequest = { generatedBackupKey = null },
            containerColor = c.surface,
            title = {
                Column {
                    LinkoEyebrow(text = "Save This Key Safely")
                    Text("Secret Backup Key", color = c.textPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinkoCard(backgroundColor = c.canvas, borderColor = c.accent) {
                        Text(key, style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
                    }
                    Text(
                        "Only its SHA-256 hash is stored online. Save this key and export an encrypted .linko-backup file to preserve your E2EE private keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("LINKO Backup Key", key))
                            viewModel.showToast("Backup key copied")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Copy Key") }
                    Button(
                        onClick = {
                            val json = viewModel.coreRepo.buildExportJson(p, conversations, includeKeyPair = true)
                            val encrypted = LinkoCrypto.encryptBackupPayload(json, key)
                            MediaUtils.shareTextFile(context, "linko_${p.handle}.linko-backup", encrypted)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                    ) { Text("Export Encrypted .linko-backup") }
                }
            },
            confirmButton = {
                TextButton(onClick = { generatedBackupKey = null }) { Text("Done", color = c.textSecondary) }
            }
        )
    }

    if (showEditProfile) {
        var name by remember { mutableStateOf(p.displayName) }
        var bio by remember { mutableStateOf(p.bio) }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            containerColor = c.surface,
            title = { Text("Edit Profile", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(50) }, label = { Text("Display Name") })
                    OutlinedTextField(value = bio, onValueChange = { bio = it.take(160) }, label = { Text("Bio") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateProfile(displayName = name, bio = bio)
                    showEditProfile = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) { Text("Cancel") }
            }
        )
    }

    if (showRenameHandle) {
        var handle by remember { mutableStateOf(p.handle) }
        AlertDialog(
            onDismissRequest = { showRenameHandle = false },
            containerColor = c.surface,
            title = { Text("Rename @username", color = c.textPrimary) },
            text = {
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it.lowercase().filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '_' }.take(24) },
                    prefix = { Text("@") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameHandle(handle) { if (it.isSuccess) showRenameHandle = false }
                }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameHandle = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.surface,
            title = { Text("Delete Account?", color = c.textPrimary) },
            text = {
                Text("This removes your profile, @handle, LNK ID, public key, and local encryption keys.", color = c.textSecondary)
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAccount { res ->
                            showDeleteConfirm = false
                            if (res.isSuccess) onSignOut()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) { Text("Delete Forever") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel", color = c.textSecondary) }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val c = LinkoThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.accent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
