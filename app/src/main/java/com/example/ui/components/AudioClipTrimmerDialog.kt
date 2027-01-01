package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.calls.LinkoAudioClipper
import com.example.calls.LinkoTonePlayer
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.launch

enum class ClipTarget(val label: String) {
    BOTH("Both"),
    RINGTONE("Ringtone"),
    CALLER_TUNE("Caller Tune")
}

/**
 * Interactive song-segment cutter allowing users to select any 3s-30s clip from
 * a chosen song, preview it looping in real time, and apply it to Ringtone,
 * Caller Tune (synced to Firestore so callers hear it), or Both.
 */
@Composable
fun AudioClipTrimmerDialog(
    sourceUri: Uri,
    songTitle: String,
    initialTarget: ClipTarget = ClipTarget.BOTH,
    showTargetSelector: Boolean = true,
    customSaveLabel: String? = null,
    onApply: suspend (startMs: Long, endMs: Long, target: ClipTarget) -> String?,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val totalDurationMs = remember(sourceUri) {
        LinkoAudioClipper.getAudioDurationMs(context, sourceUri).coerceAtLeast(3_000L)
    }
    val initialEndMs = remember(totalDurationMs) {
        totalDurationMs.coerceAtMost(20_000L)
    }

    var startMs by remember(sourceUri) { mutableLongStateOf(0L) }
    var endMs by remember(sourceUri) { mutableLongStateOf(initialEndMs) }
    var playheadMs by remember(sourceUri) { mutableLongStateOf(0L) }
    var isPreviewing by remember { mutableStateOf(false) }
    var selectedTarget by remember { mutableStateOf(initialTarget) }
    var saving by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val previewPlayer = remember(sourceUri) { LinkoTonePlayer() }

    // Deterministic decorative waveform bars scaled smoothly to song title
    val bars = remember(songTitle) {
        val seed = abs(songTitle.hashCode())
        List(44) { idx ->
            val w1 = abs(sin((idx + seed % 13) * 0.42))
            val w2 = abs(sin((idx * 1.7 + seed % 7) * 0.23))
            (0.22f + 0.78f * (0.65 * w1 + 0.35 * w2).toFloat()).coerceIn(0.2f, 1f)
        }
    }

    fun startPreview() {
        isPreviewing = true
        playheadMs = startMs
        previewPlayer.playSegmentPreview(
            context = context,
            uri = sourceUri,
            startMs = startMs,
            endMs = endMs,
            onProgressMs = { pos -> playheadMs = pos }
        )
    }

    fun stopPreview() {
        isPreviewing = false
        previewPlayer.stop()
    }

    LaunchedEffect(startMs, endMs) {
        if (isPreviewing) {
            previewPlayer.playSegmentPreview(
                context = context,
                uri = sourceUri,
                startMs = startMs,
                endMs = endMs,
                onProgressMs = { pos -> playheadMs = pos }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    val selectedDurationMs = (endMs - startMs).coerceAtLeast(1_000L)
    val maxRange = totalDurationMs.toFloat().coerceAtLeast(3_000f)

    Dialog(
        onDismissRequest = {
            if (!saving) {
                stopPreview()
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.ContentCut, null, tint = c.accent, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Select Part of Song", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                songTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        enabled = !saving,
                        onClick = {
                            stopPreview()
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }

                // Visual waveform highlighting selected clip region + live playhead
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.surfaceHigh.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        ) {
                            val barCount = bars.size
                            val slotW = size.width / barCount
                            val barW = (slotW * 0.56f).coerceAtLeast(3f)
                            val startFrac = (startMs.toFloat() / maxRange).coerceIn(0f, 1f)
                            val endFrac = (endMs.toFloat() / maxRange).coerceIn(0f, 1f)
                            val playFrac = (playheadMs.toFloat() / maxRange).coerceIn(0f, 1f)

                            bars.forEachIndexed { idx, amp ->
                                val frac = idx.toFloat() / barCount.toFloat()
                                val inRange = frac in startFrac..endFrac
                                val barH = size.height * amp
                                val x = idx * slotW + (slotW - barW) / 2f
                                val y = (size.height - barH) / 2f
                                val color = when {
                                    isPreviewing && inRange && frac <= playFrac -> SignalGreen
                                    inRange -> c.accent
                                    else -> c.textTertiary.copy(alpha = 0.28f)
                                }
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(x, y),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                            if (isPreviewing) {
                                val px = playFrac * size.width
                                drawLine(
                                    color = Color.White,
                                    start = Offset(px, 0f),
                                    end = Offset(px, size.height),
                                    strokeWidth = 3f
                                )
                            }
                        }

                        RangeSlider(
                            value = startMs.toFloat()..endMs.toFloat(),
                            onValueChange = { range ->
                                var s = range.start.toLong().coerceIn(0L, totalDurationMs)
                                var e = range.endInclusive.toLong().coerceIn(0L, totalDurationMs)
                                // Enforce 3s min and 30s max clip length cleanly.
                                if (e - s < LinkoAudioClipper.MIN_CLIP_MS) {
                                    if (s != startMs) {
                                        s = (e - LinkoAudioClipper.MIN_CLIP_MS).coerceAtLeast(0L)
                                    } else {
                                        e = (s + LinkoAudioClipper.MIN_CLIP_MS).coerceAtMost(totalDurationMs)
                                    }
                                }
                                if (e - s > LinkoAudioClipper.MAX_CLIP_MS) {
                                    if (s != startMs) {
                                        e = (s + LinkoAudioClipper.MAX_CLIP_MS).coerceAtMost(totalDurationMs)
                                    } else {
                                        s = (e - LinkoAudioClipper.MAX_CLIP_MS).coerceAtLeast(0L)
                                    }
                                }
                                startMs = s
                                endMs = e
                                errorText = null
                            },
                            valueRange = 0f..maxRange,
                            enabled = !saving,
                            colors = SliderDefaults.colors(
                                thumbColor = c.accent,
                                activeTrackColor = c.accent,
                                inactiveTrackColor = c.border
                            ),
                            modifier = Modifier.testTag("audio_trim_range_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Start ${formatMs(startMs)}", style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
                            Text(
                                "${formatMs(selectedDurationMs)} clip",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                            Text("End ${formatMs(endMs)}", style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
                        }
                    }
                }

                // Quick length presets + fine nudge controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(10, 15, 20, 30).forEach { sec ->
                        val targetDurMs = (sec * 1000L).coerceAtMost(totalDurationMs)
                        val selected = abs(selectedDurationMs - targetDurMs) < 900L
                        FilterChip(
                            selected = selected,
                            enabled = !saving && totalDurationMs >= 3_000L,
                            onClick = {
                                val newEnd = (startMs + targetDurMs).coerceAtMost(totalDurationMs)
                                val newStart = if (newEnd - startMs < targetDurMs) {
                                    (newEnd - targetDurMs).coerceAtLeast(0L)
                                } else startMs
                                startMs = newStart
                                endMs = newEnd
                            },
                            label = { Text("${sec}s", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                // Preview button
                OutlinedButton(
                    onClick = { if (isPreviewing) stopPreview() else startPreview() },
                    enabled = !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_trimmed_clip_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isPreviewing) SignalGreen else c.border)
                ) {
                    Icon(
                        if (isPreviewing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        null,
                        tint = if (isPreviewing) SignalGreen else c.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isPreviewing) "Stop Selected Preview" else "Preview Selected Part (${formatMs(startMs)} – ${formatMs(endMs)})",
                        color = if (isPreviewing) SignalGreen else c.textPrimary
                    )
                }

                // Apply Target selector
                if (showTargetSelector) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.MusicNote, null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text("Apply this clip to:", style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClipTarget.entries.forEach { target ->
                                FilterChip(
                                    selected = selectedTarget == target,
                                    enabled = !saving,
                                    onClick = { selectedTarget = target },
                                    label = { Text(target.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(errorText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.accent)
                }

                // Save button
                Button(
                    onClick = {
                        stopPreview()
                        saving = true
                        errorText = null
                        scope.launch {
                            val err = onApply(startMs, endMs, selectedTarget)
                            saving = false
                            if (err == null) {
                                onDismiss()
                            } else {
                                errorText = err
                            }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_trimmed_clip_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Cutting & Syncing Clip…")
                    } else {
                        Text(
                            customSaveLabel ?: when (selectedTarget) {
                                ClipTarget.BOTH -> "Save to Ringtone & Caller Tune"
                                ClipTarget.RINGTONE -> "Save as Ringtone"
                                ClipTarget.CALLER_TUNE -> "Save & Sync Caller Tune"
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
