package com.example.ui.components

import android.content.Intent
import android.database.Cursor
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.calls.LinkoCallService
import com.example.calls.LinkoToneCatalog
import com.example.calls.LinkoTonePlayer
import com.example.ui.LinkoViewModel
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun RingtoneCallerTuneDialog(
    viewModel: LinkoViewModel,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val selectedRingtoneId by viewModel.selectedRingtoneId.collectAsState()
    val customRingtoneUri by viewModel.customRingtoneUri.collectAsState()
    val customRingtoneName by viewModel.customRingtoneName.collectAsState()
    val vibrationPresetId by viewModel.vibrationPresetId.collectAsState()
    val fadeInRingtone by viewModel.fadeInRingtone.collectAsState()
    val selectedCallerTuneId by viewModel.selectedCallerTuneId.collectAsState()
    val customCallerTunePath by viewModel.customCallerTunePath.collectAsState()
    val customCallerTuneName by viewModel.customCallerTuneName.collectAsState()

    var activeTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var playingPreviewKey by remember { mutableStateOf<String?>(null) }
    var pendingTrimUri by remember { mutableStateOf<Uri?>(null) }
    var pendingTrimTitle by remember { mutableStateOf("") }
    var pendingTrimTarget by remember { mutableStateOf(ClipTarget.BOTH) }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            LinkoTonePlayer.previewInstance.stop()
            playingPreviewKey = null
            pendingTrimTitle = resolveAudioFileName(context, uri)
            pendingTrimUri = uri
        }
    }

    DisposableEffect(Unit) {
        onDispose { LinkoTonePlayer.previewInstance.stop() }
    }

    Dialog(
        onDismissRequest = {
            LinkoTonePlayer.previewInstance.stop()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Caller Tune & Ringtone",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary
                        )
                        LinkoEyebrow(text = "Studio Audio · Works Offline")
                    }
                    IconButton(
                        onClick = {
                            LinkoTonePlayer.previewInstance.stop()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("close_tones_dialog_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }

                // Tabs
                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = Color.Transparent,
                    contentColor = c.textPrimary,
                    indicator = { positions ->
                        if (activeTab < positions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                                color = c.accent
                            )
                        }
                    }
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = {
                            LinkoTonePlayer.previewInstance.stop()
                            playingPreviewKey = null
                            activeTab = 0
                        },
                        text = { Text("Ringtone") },
                        icon = { Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_ringtone")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = {
                            LinkoTonePlayer.previewInstance.stop()
                            playingPreviewKey = null
                            activeTab = 1
                        },
                        text = { Text("Caller Tune") },
                        icon = { Icon(Icons.Outlined.MusicNote, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("tab_caller_tune")
                    )
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeTab == 0) {
                        Text(
                            text = "Plays on your phone when someone calls you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )

                        // Pick local audio file button (zero-permission SAF) -> opens segment cutter
                        OutlinedButton(
                            onClick = {
                                pendingTrimTarget = ClipTarget.RINGTONE
                                audioPicker.launch(arrayOf("audio/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_custom_ringtone_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Icon(Icons.Outlined.ContentCut, null, Modifier.size(18.dp), tint = c.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (customRingtoneName.isNotBlank()) "Cut / Change Song ($customRingtoneName)" else "Cut & Pick Custom Song (.mp3 / .m4a / .wav)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = c.textPrimary
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                        LinkoToneCatalog.ringtones.forEach { option ->
                            val previewKey = "rt_${option.id}"
                            val isSelected = selectedRingtoneId == option.id
                            val isPlaying = playingPreviewKey == previewKey
                            val subtitle = if (option.id == LinkoToneCatalog.RINGTONE_CUSTOM && customRingtoneName.isNotBlank()) {
                                customRingtoneName
                            } else option.subtitle

                            ToneSelectionRow(
                                title = option.title,
                                subtitle = subtitle,
                                badge = null,
                                accentColor = c.accent,
                                selected = isSelected,
                                isPlaying = isPlaying,
                                canPreview = option.id != LinkoToneCatalog.RINGTONE_SILENT &&
                                    (option.id != LinkoToneCatalog.RINGTONE_CUSTOM || customRingtoneUri.isNotBlank()),
                                onPlayToggle = {
                                    if (isPlaying) {
                                        LinkoTonePlayer.previewInstance.stop()
                                        playingPreviewKey = null
                                    } else {
                                        playingPreviewKey = previewKey
                                        scope.launch {
                                            LinkoTonePlayer.previewInstance.playRingtoneAsync(
                                                context = context.applicationContext,
                                                ringtoneId = option.id,
                                                customUriString = customRingtoneUri,
                                                fadeIn = fadeInRingtone,
                                                looping = true,
                                                usage = AudioAttributes.USAGE_MEDIA
                                            )
                                        }
                                    }
                                },
                                onSelect = {
                                    if (option.id == LinkoToneCatalog.RINGTONE_CUSTOM && customRingtoneUri.isBlank()) {
                                        pendingTrimTarget = ClipTarget.RINGTONE
                                        audioPicker.launch(arrayOf("audio/*"))
                                    } else {
                                        viewModel.setSelectedRingtone(option.id)
                                    }
                                }
                            )
                        }

                        DotMatrixDivider(Modifier.padding(vertical = 6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Vibration, null, Modifier.size(18.dp), tint = c.accent)
                            Text("Vibration Pattern", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinkoToneCatalog.vibrationPresets.forEach { preset ->
                                FilterChip(
                                    selected = vibrationPresetId == preset.id,
                                    onClick = {
                                        viewModel.setVibrationPreset(preset.id)
                                        if (preset.pattern.isNotEmpty()) previewVibration(context, preset.pattern)
                                    },
                                    label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Gentle Fade-In", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                                Text("Gradually increase ringtone volume", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            Switch(
                                checked = fadeInRingtone,
                                onCheckedChange = { viewModel.setFadeInRingtone(it) },
                                modifier = Modifier.testTag("fade_in_ringtone_toggle")
                            )
                        }

                        Button(
                            onClick = {
                                LinkoTonePlayer.previewInstance.stop()
                                playingPreviewKey = null
                                LinkoCallService.showTestIncoming(context)
                                viewModel.showToast("Ringing test call with your selected ringtone")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_ringtone_call_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Test Selected Ringtone on Call")
                        }
                    } else {
                        // Caller Tune Tab
                        val hasCustomClip = customCallerTunePath.isNotBlank() && File(customCallerTunePath).exists()
                        val isCustomActive = selectedCallerTuneId == LinkoToneCatalog.CALLER_TUNE_CUSTOM && hasCustomClip
                        val activeTune = LinkoToneCatalog.findCallerTune(selectedCallerTuneId)
                        val activeTitle = if (isCustomActive) {
                            customCallerTuneName.ifBlank { "Custom Caller Tune" }
                        } else {
                            activeTune.title
                        }
                        val activeAccent = if (isCustomActive) {
                            c.accent
                        } else {
                            runCatching { Color(android.graphics.Color.parseColor(activeTune.accentHex)) }
                                .getOrDefault(c.accent)
                        }
                        val heroPreviewKey = if (isCustomActive) "ct_custom_hero" else "ct_${activeTune.id}"
                        val isHeroPlaying = playingPreviewKey == heroPreviewKey
                        val pulseTransition = rememberInfiniteTransition(label = "ctHeroPulse")
                        val pulseAlpha by pulseTransition.animateFloat(
                            initialValue = 0.5f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                            label = "ctHeroAlpha"
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = activeAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(activeAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.GraphicEq,
                                        contentDescription = "Active Caller Tune",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .alpha(if (isHeroPlaying) pulseAlpha else 1f)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isCustomActive) "ACTIVE CUSTOM SONG" else "ACTIVE CALLER TUNE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        activeTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Callers hear this while waiting for you",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (isHeroPlaying) {
                                            LinkoTonePlayer.previewInstance.stop()
                                            playingPreviewKey = null
                                        } else {
                                            playingPreviewKey = heroPreviewKey
                                            if (isCustomActive) {
                                                LinkoTonePlayer.previewInstance.playCustomFile(
                                                    context = context.applicationContext,
                                                    file = File(customCallerTunePath),
                                                    looping = true,
                                                    usage = AudioAttributes.USAGE_MEDIA
                                                )
                                            } else {
                                                scope.launch {
                                                    LinkoTonePlayer.previewInstance.playCallerTuneAsync(
                                                        context = context.applicationContext,
                                                        tuneId = activeTune.id,
                                                        looping = true
                                                    )
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        if (isHeroPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                        contentDescription = "Preview active caller tune",
                                        tint = activeAccent
                                    )
                                }
                            }
                        }

                        // Cut & Upload custom song clip button (syncs via Firestore /callerTunes/{uid})
                        OutlinedButton(
                            onClick = {
                                pendingTrimTarget = ClipTarget.CALLER_TUNE
                                audioPicker.launch(arrayOf("audio/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_custom_caller_tune_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            Icon(Icons.Outlined.ContentCut, null, Modifier.size(18.dp), tint = c.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (hasCustomClip) "Cut New Custom Song Clip" else "Cut & Upload Custom Song Caller Tune",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = c.textPrimary
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                        if (hasCustomClip) {
                            val customPreviewKey = "ct_${LinkoToneCatalog.CALLER_TUNE_CUSTOM}"
                            val isCustomPlaying = playingPreviewKey == customPreviewKey
                            ToneSelectionRow(
                                title = customCallerTuneName.ifBlank { "Custom Song Clip" },
                                subtitle = "Synced custom song clip",
                                badge = "Custom",
                                accentColor = c.accent,
                                selected = selectedCallerTuneId == LinkoToneCatalog.CALLER_TUNE_CUSTOM,
                                isPlaying = isCustomPlaying,
                                canPreview = true,
                                onPlayToggle = {
                                    if (isCustomPlaying) {
                                        LinkoTonePlayer.previewInstance.stop()
                                        playingPreviewKey = null
                                    } else {
                                        playingPreviewKey = customPreviewKey
                                        LinkoTonePlayer.previewInstance.playCustomFile(
                                            context = context.applicationContext,
                                            file = File(customCallerTunePath),
                                            looping = true,
                                            usage = AudioAttributes.USAGE_MEDIA
                                        )
                                    }
                                },
                                onSelect = {
                                    viewModel.setCallerTune(LinkoToneCatalog.CALLER_TUNE_CUSTOM)
                                }
                            )
                        }

                        LinkoToneCatalog.callerTunes.forEach { tune ->
                            val previewKey = "ct_${tune.id}"
                            val isSelected = selectedCallerTuneId == tune.id
                            val isPlaying = playingPreviewKey == previewKey
                            val accent = runCatching { Color(android.graphics.Color.parseColor(tune.accentHex)) }
                                .getOrDefault(c.accent)

                            ToneSelectionRow(
                                title = tune.title,
                                subtitle = tune.subtitle,
                                badge = tune.mood,
                                accentColor = accent,
                                selected = isSelected,
                                isPlaying = isPlaying,
                                canPreview = true,
                                onPlayToggle = {
                                    if (isPlaying) {
                                        LinkoTonePlayer.previewInstance.stop()
                                        playingPreviewKey = null
                                    } else {
                                        playingPreviewKey = previewKey
                                        scope.launch {
                                            LinkoTonePlayer.previewInstance.playCallerTuneAsync(
                                                context = context.applicationContext,
                                                tuneId = tune.id,
                                                looping = true
                                            )
                                        }
                                    }
                                },
                                onSelect = { viewModel.setCallerTune(tune.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingTrimUri?.let { trimUri ->
        AudioClipTrimmerDialog(
            sourceUri = trimUri,
            songTitle = pendingTrimTitle,
            initialTarget = pendingTrimTarget,
            onApply = { startMs, endMs, target ->
                viewModel.applyCustomSongClip(trimUri, pendingTrimTitle, startMs, endMs, target)
            },
            onDismiss = { pendingTrimUri = null }
        )
    }
}

@Composable
fun ContactRingtoneDialog(
    peerName: String,
    currentRingtoneId: String,
    customRingtoneName: String,
    customRingtoneUri: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playingKey by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { LinkoTonePlayer.previewInstance.stop() }
    }

    Dialog(onDismissRequest = {
        LinkoTonePlayer.previewInstance.stop()
        onDismiss()
    }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp),
            shape = RoundedCornerShape(22.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Ringtone for $peerName", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    "Override your default ringtone when $peerName calls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToneSelectionRow(
                        title = "Use Default Ringtone",
                        subtitle = "Follow your global Settings choice",
                        badge = null,
                        accentColor = c.accent,
                        selected = currentRingtoneId.isBlank(),
                        isPlaying = false,
                        canPreview = false,
                        onPlayToggle = {},
                        onSelect = {
                            onSelect("")
                            onDismiss()
                        }
                    )
                    LinkoToneCatalog.ringtones.forEach { option ->
                        val key = "crt_${option.id}"
                        val isPlaying = playingKey == key
                        val subtitle = if (option.id == LinkoToneCatalog.RINGTONE_CUSTOM && customRingtoneName.isNotBlank()) {
                            customRingtoneName
                        } else option.subtitle
                        ToneSelectionRow(
                            title = option.title,
                            subtitle = subtitle,
                            badge = null,
                            accentColor = c.accent,
                            selected = currentRingtoneId == option.id,
                            isPlaying = isPlaying,
                            canPreview = option.id != LinkoToneCatalog.RINGTONE_SILENT &&
                                (option.id != LinkoToneCatalog.RINGTONE_CUSTOM || customRingtoneUri.isNotBlank()),
                            onPlayToggle = {
                                if (isPlaying) {
                                    LinkoTonePlayer.previewInstance.stop()
                                    playingKey = null
                                } else {
                                    playingKey = key
                                    scope.launch {
                                        LinkoTonePlayer.previewInstance.playRingtoneAsync(
                                            context = context.applicationContext,
                                            ringtoneId = option.id,
                                            customUriString = customRingtoneUri,
                                            fadeIn = false,
                                            looping = true,
                                            usage = AudioAttributes.USAGE_MEDIA
                                        )
                                    }
                                }
                            },
                            onSelect = {
                                onSelect(option.id)
                                onDismiss()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        LinkoTonePlayer.previewInstance.stop()
                        onDismiss()
                    }) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun ToneSelectionRow(
    title: String,
    subtitle: String,
    badge: String?,
    accentColor: Color,
    selected: Boolean,
    isPlaying: Boolean,
    canPreview: Boolean,
    onPlayToggle: () -> Unit,
    onSelect: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = 1.dp,
                color = if (selected) accentColor.copy(alpha = 0.7f) else c.border,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onSelect),
        color = if (selected) accentColor.copy(alpha = 0.10f) else c.surfaceHigh.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (canPreview) {
                IconButton(
                    onClick = onPlayToggle,
                    modifier = Modifier
                        .size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) accentColor else c.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Stop preview" else "Play preview",
                            tint = if (isPlaying) Color.White else c.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = c.textTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            color = accentColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Selected",
                    tint = SignalGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun resolveAudioFileName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return@runCatching it.getString(idx).orEmpty().take(64)
            }
        }
        uri.lastPathSegment?.substringAfterLast('/')?.take(64).orEmpty()
    }.getOrDefault("Custom Audio").ifBlank { "Custom Audio" }
}

private fun previewVibration(context: android.content.Context, pattern: LongArray) {
    runCatching {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib?.vibrate(VibrationEffect.createWaveform(pattern.take(4).toLongArray(), -1))
        } else {
            @Suppress("DEPRECATION")
            vib?.vibrate(pattern.take(4).toLongArray(), -1)
        }
    }
}
