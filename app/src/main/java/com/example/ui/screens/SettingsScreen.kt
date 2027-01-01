package com.example.ui.screens

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.calls.LinkoCallService
import com.example.calls.LinkoToneCatalog
import com.example.crypto.LinkoCrypto
import com.example.data.MediaUtils
import com.example.notifications.LinkoBackgroundSyncService
import com.example.ui.LinkoViewModel
import com.example.ui.components.CallHistoryDialog
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LINKO_WALLPAPERS
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.RingtoneCallerTuneDialog
import com.example.ui.components.SetPinDialog
import com.example.ui.components.StarredMessagesDialog
import com.example.ui.components.WallpaperPickerDialog
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen

@Composable
fun SettingsScreen(
    viewModel: LinkoViewModel,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenQr: () -> Unit,
    onSignOut: () -> Unit,
    onOpenConversation: (String) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    if (onBack != null) {
        BackHandler { onBack() }
    }
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val backupHint by viewModel.backupKeyHint.collectAsState()
    val appLockPinHash by viewModel.appLockPinHash.collectAsState()
    val blockScreenshots by viewModel.blockScreenshots.collectAsState()
    val chatWallpaper by viewModel.chatWallpaper.collectAsState()
    val globalWallpaperPhotoPath by viewModel.globalWallpaperPhotoPath.collectAsState()
    val globalWallpaperDim by viewModel.globalWallpaperDim.collectAsState()
    val aiHelpersEnabled by viewModel.aiHelpersEnabled.collectAsState()
    val calls by viewModel.calls.collectAsState()
    val userAvatars by viewModel.userAvatars.collectAsState()
    val starredItems by viewModel.starredMessages.collectAsState()
    val loadingStarred by viewModel.loadingStarred.collectAsState()

    var showEditProfile by remember { mutableStateOf(false) }
    var showRenameHandle by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSetPin by remember { mutableStateOf(false) }
    var showBlockedUsers by remember { mutableStateOf(false) }
    var showCallHistory by remember { mutableStateOf(false) }
    var showStarred by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showTonesDialog by remember { mutableStateOf(false) }
    var tonesInitialTab by remember { mutableStateOf(0) }
    var cacheBytes by remember { mutableStateOf(MediaUtils.getCacheSizeBytes(context)) }
    var generatedBackupKey by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var fullScreenAllowed by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
            } else true
        )
    }
    var batteryUnrestricted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        )
    }
    var bgServiceActive by remember { mutableStateOf(LinkoBackgroundSyncService.isRunning) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                fullScreenAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
                } else true
                batteryUnrestricted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
                bgServiceActive = LinkoBackgroundSyncService.isRunning
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
        if (granted) {
            viewModel.refreshPushToken(silent = true)
            bgServiceActive = LinkoBackgroundSyncService.isRunning
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val comp = MediaUtils.compressImageUriToBase64(context, uri, maxDimension = 1080, quality = 88, maxBytes = 520_000)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = c.textPrimary
                    )
                }
            }
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                LinkoEyebrow(text = "Profile · Privacy · Calls")
            }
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
            SettingsToggleRow(
                title = "AI Smart Helpers",
                subtitle = "On-demand reply suggestions & chat summaries",
                checked = aiHelpersEnabled,
                onCheckedChange = { viewModel.setAiHelpersEnabled(it) },
                testTag = "ai_helpers_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showWallpaperPicker = true }
                    .padding(vertical = 4.dp)
                    .testTag("settings_wallpaper_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Palette, null, tint = c.accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Chat Wallpaper", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    val wpLabel = LINKO_WALLPAPERS.firstOrNull { it.id == chatWallpaper }?.label ?: "Obsidian"
                    Text("Current: $wpLabel", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Text("Change", style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
        }

        // Privacy & Security Card
        LinkoCard(contentPadding = PaddingValues(16.dp)) {
            LinkoEyebrow(text = "Privacy & Security", dotColor = c.accent)
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = "Online / Last Seen",
                subtitle = "Share active status with contacts",
                checked = p.showLastSeen,
                onCheckedChange = { viewModel.updateProfile(showLastSeen = it) },
                testTag = "show_last_seen_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            SettingsToggleRow(
                title = "Block Screenshots",
                subtitle = "Prevent captures & recent-app preview",
                checked = blockScreenshots,
                onCheckedChange = { viewModel.setBlockScreenshots(it) },
                testTag = "block_screenshots_toggle"
            )
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSetPin = true }
                    .padding(vertical = 4.dp)
                    .testTag("settings_app_lock_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Lock, null, tint = if (appLockPinHash.isNotBlank()) SignalGreen else c.textSecondary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Lock (4-Digit PIN)", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        if (appLockPinHash.isNotBlank()) "Enabled · locks on resume" else "Tap to set a PIN",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
                Text(if (appLockPinHash.isNotBlank()) "Manage" else "Set", style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showBlockedUsers = true }
                    .padding(vertical = 4.dp)
                    .testTag("settings_blocked_users_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Block, null, tint = c.textSecondary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Blocked Users", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text("${p.blockedUids.size} blocked", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Text("View", style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
            DotMatrixDivider(Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        viewModel.loadStarredMessages()
                        showStarred = true
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.StarBorder, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Starred")
                }
                OutlinedButton(
                    onClick = { showCallHistory = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.History, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Call History")
                }
            }
        }

        // Notifications & Background Push Alerts
        val pushEnabled by viewModel.pushNotificationsEnabled.collectAsState()
        val hidePreviews by viewModel.hideNotificationPreviews.collectAsState()
        val pushStatus by viewModel.pushStatusMessage.collectAsState()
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
                    Icon(Icons.Outlined.Notifications, null, tint = if (notifGranted && pushEnabled) SignalGreen else c.accent)
                    Column {
                        Text("Call & Push Alerts", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            if (notifGranted) pushStatus else "Permission needed for background alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(
                        onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("allow_notifications_button")
                    ) { Text("Allow") }
                } else {
                    TextButton(
                        onClick = { viewModel.refreshPushToken(silent = false) },
                        modifier = Modifier.testTag("refresh_push_token_button")
                    ) { Text("Sync") }
                }
            }
            Spacer(Modifier.height(10.dp))
            DotMatrixDivider()
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background Push Alerts", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text("Notify for new messages, statuses & calls", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Switch(
                    checked = pushEnabled,
                    onCheckedChange = { viewModel.setPushNotificationsEnabled(it) },
                    modifier = Modifier.testTag("toggle_push_notifications")
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hide Message Previews", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text("Off: show actual message text in alerts", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Switch(
                    checked = hidePreviews,
                    onCheckedChange = { viewModel.setHideNotificationPreviews(it) },
                    modifier = Modifier.testTag("toggle_hide_notif_previews")
                )
            }
            Spacer(Modifier.height(10.dp))
            DotMatrixDivider()
            Spacer(Modifier.height(10.dp))
            LinkoEyebrow(text = "Call Reliability", dotColor = if (notifGranted && fullScreenAllowed && batteryUnrestricted && bgServiceActive) SignalGreen else c.accent)
            Spacer(Modifier.height(8.dp))

            // Background Call Service Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Sync, null, tint = if (bgServiceActive) SignalGreen else c.accent, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background Call Listener", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(
                        if (bgServiceActive) "Active · listening for incoming calls" else "Paused · tap restart to resume",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
                TextButton(
                    onClick = {
                        if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.ensureBackgroundCallServiceRunning()
                            bgServiceActive = LinkoBackgroundSyncService.isRunning || true
                            viewModel.showToast("Background call listener refreshed")
                        }
                    },
                    modifier = Modifier.testTag("restart_bg_call_service_button")
                ) {
                    Text(if (bgServiceActive) "Active" else "Restart", color = if (bgServiceActive) SignalGreen else c.accent)
                }
            }

            // Full-Screen Call Banner (Android 14+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Fullscreen, null, tint = if (fullScreenAllowed) SignalGreen else c.accent, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Full-Screen Call Alerts", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                        Text(
                            if (fullScreenAllowed) "Allowed on lockscreen" else "Needed so calls ring over locked screen",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                viewModel.showToast("Open Settings → Apps → LINKO → Full screen notifications")
                            }
                        },
                        modifier = Modifier.testTag("fix_fullscreen_intent_button")
                    ) {
                        Text(if (fullScreenAllowed) "Allowed" else "Allow", color = if (fullScreenAllowed) SignalGreen else c.accent)
                    }
                }
            }

            // Battery Optimization Unrestricted Shortcut
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.BatteryChargingFull, null, tint = if (batteryUnrestricted) SignalGreen else c.accent, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Battery Optimization", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(
                        if (batteryUnrestricted) "Unrestricted · OS won't drop calls" else "Set Unrestricted so calls arrive every time",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
                TextButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }.onFailure {
                                viewModel.showToast("Open Phone Settings → Battery → LINKO → Unrestricted")
                            }
                        }
                    },
                    modifier = Modifier.testTag("fix_battery_opt_button")
                ) {
                    Text(if (batteryUnrestricted) "Unrestricted" else "Fix", color = if (batteryUnrestricted) SignalGreen else c.accent)
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        LinkoCallService.showTestIncoming(context)
                        viewModel.showToast("Ringing test call — check notification & lockscreen")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_incoming_call_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Call, null, Modifier.size(16.dp), tint = c.accent)
                Spacer(Modifier.width(6.dp))
                Text("Test Incoming Call Ringing", color = c.textPrimary)
            }
        }

        // Caller Tune & Ringtone Studio Card
        val selectedRingtoneId by viewModel.selectedRingtoneId.collectAsState()
        val customRingtoneName by viewModel.customRingtoneName.collectAsState()
        val selectedCallerTuneId by viewModel.selectedCallerTuneId.collectAsState()
        val customCallerTuneName by viewModel.customCallerTuneName.collectAsState()
        val activeRingtoneLabel = if (selectedRingtoneId == LinkoToneCatalog.RINGTONE_CUSTOM && customRingtoneName.isNotBlank()) {
            customRingtoneName
        } else {
            LinkoToneCatalog.findRingtone(selectedRingtoneId).title
        }
        val activeCallerTune = LinkoToneCatalog.findCallerTune(selectedCallerTuneId)
        val activeCallerTuneLabel = if (selectedCallerTuneId == LinkoToneCatalog.CALLER_TUNE_CUSTOM && customCallerTuneName.isNotBlank()) {
            "$customCallerTuneName · Custom Song"
        } else {
            "${activeCallerTune.title} · ${activeCallerTune.mood}"
        }
        LinkoCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.MusicNote, null, tint = c.accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Caller Tune & Ringtone", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        "Personalize what you and your callers hear",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            DotMatrixDivider()
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        tonesInitialTab = 0
                        showTonesDialog = true
                    }
                    .padding(vertical = 4.dp)
                    .testTag("settings_ringtone_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.NotificationsActive, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Incoming Ringtone", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(activeRingtoneLabel, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Text("Change", style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        tonesInitialTab = 1
                        showTonesDialog = true
                    }
                    .padding(vertical = 4.dp)
                    .testTag("settings_caller_tune_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.MusicNote, null, tint = SignalGreen, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("My Caller Tune", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(activeCallerTuneLabel, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Text("Change", style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
        }

        // App Updates
        val availableUpdate by viewModel.availableUpdate.collectAsState()
        val checkingUpdate by viewModel.checkingUpdate.collectAsState()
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
                    Icon(
                        Icons.Outlined.SystemUpdate,
                        null,
                        tint = if (availableUpdate != null) SignalGreen else c.textSecondary
                    )
                    Column {
                        Text("App Updates", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        val subtitle = if (availableUpdate != null) {
                            "v${availableUpdate!!.latestVersionName.ifBlank { availableUpdate!!.latestVersionCode.toString() }} ready to install"
                        } else {
                            "LINKO v${com.example.updates.LinkoUpdateManager.CURRENT_VERSION_NAME} (build ${com.example.updates.LinkoUpdateManager.CURRENT_VERSION_CODE})"
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (availableUpdate != null) SignalGreen else c.textSecondary
                        )
                    }
                }
                if (availableUpdate != null) {
                    Button(
                        onClick = { viewModel.openUpdateDialog() },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                        modifier = Modifier.testTag("open_update_dialog_button")
                    ) { Text("Update") }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.checkForUpdates(manual = true) },
                        enabled = !checkingUpdate,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("check_updates_button")
                    ) { Text(if (checkingUpdate) "Checking…" else "Check") }
                }
            }
        }

        // Storage & Cache Manager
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
                    Icon(Icons.Outlined.Storage, null, tint = c.textSecondary)
                    Column {
                        Text("Storage & Cache", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            "Temporary files: ${MediaUtils.formatBytes(cacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val freed = MediaUtils.clearAppCache(context)
                        cacheBytes = MediaUtils.getCacheSizeBytes(context)
                        viewModel.showToast("Cleared ${MediaUtils.formatBytes(freed)}")
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("clear_cache_button")
                ) {
                    Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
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
                        "Save this recovery key safely and export a backup file to restore your account and chats on another phone.",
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
                    ) { Text("Export Backup File") }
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
                Text("This removes your profile, @handle, LNK ID, and saved data on this device.", color = c.textSecondary)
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

    if (showSetPin) {
        SetPinDialog(
            hasExistingPin = appLockPinHash.isNotBlank(),
            onDismiss = { showSetPin = false },
            onSavePin = { pin -> viewModel.setAppLockPin(pin) },
            onDisablePin = { viewModel.clearAppLockPin() }
        )
    }

    if (showBlockedUsers) {
        AlertDialog(
            onDismissRequest = { showBlockedUsers = false },
            containerColor = c.surface,
            title = { Text("Blocked Users", color = c.textPrimary) },
            text = {
                if (p.blockedUids.isEmpty()) {
                    Text("You haven't blocked anyone.", color = c.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.blockedUids.forEach { bUid ->
                            val convMatch = conversations.firstOrNull { it.type == "direct" && it.peerUid(viewModel.uid) == bUid }
                            val label = convMatch?.displayTitle(viewModel.uid) ?: "User ${bUid.take(6)}"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { viewModel.unblockUser(bUid) }) {
                                    Text("Unblock", color = c.accent)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlockedUsers = false }) { Text("Done", color = c.textSecondary) }
            }
        )
    }

    if (showCallHistory) {
        CallHistoryDialog(
            myUid = viewModel.uid,
            calls = calls,
            userAvatars = userAvatars,
            onDismiss = { showCallHistory = false },
            onCallBack = { convId, callType ->
                val conv = conversations.firstOrNull { it.id == convId }
                if (conv != null) viewModel.startCall(conv, callType)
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

    if (showWallpaperPicker) {
        WallpaperPickerDialog(
            selectedId = chatWallpaper,
            onSelect = { viewModel.setChatWallpaper(it) },
            onDismiss = { showWallpaperPicker = false },
            globalPhotoPath = globalWallpaperPhotoPath,
            globalDimAlpha = globalWallpaperDim,
            onSelectGlobalPhoto = { photoPath, dimAlpha ->
                viewModel.setGlobalWallpaperPhoto(photoPath, dimAlpha)
            }
        )
    }

    if (showTonesDialog) {
        RingtoneCallerTuneDialog(
            viewModel = viewModel,
            initialTab = tonesInitialTab,
            onDismiss = { showTonesDialog = false }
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
