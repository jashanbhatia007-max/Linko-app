package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CompressedMedia
import com.example.ui.theme.LinkoThemeTokens
import java.io.ByteArrayOutputStream

private data class DrawStroke(
    val color: Color,
    val points: List<Offset> // normalized 0..1 coordinates
)

@Composable
fun StatusDrawOverlayDialog(
    sourceMedia: CompressedMedia,
    onDismiss: () -> Unit,
    onApply: (CompressedMedia) -> Unit
) {
    val c = LinkoThemeTokens.colors
    val palette = listOf(Color.White, Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF38BDF8), Color(0xFF09090B))
    var selectedColor by remember { mutableStateOf(Color(0xFFEF4444)) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var overlayText by remember { mutableStateOf("") }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val baseBitmap: Bitmap? = remember(sourceMedia.base64) {
        try {
            val cleaned = sourceMedia.base64.substringAfter("base64,", sourceMedia.base64)
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Text("Draw & Caption", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Row {
                        IconButton(
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            modifier = Modifier.testTag("draw_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = Color.White)
                        }
                        IconButton(
                            onClick = { strokes.clear() },
                            modifier = Modifier.testTag("draw_clear_button")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear", tint = Color.White)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val aspect = if (baseBitmap != null && baseBitmap.height > 0) {
                        (baseBitmap.width.toFloat() / baseBitmap.height.toFloat()).coerceIn(0.5f, 1.8f)
                    } else 0.75f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(18.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(selectedColor) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val nx = (offset.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (offset.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        currentPoints = listOf(Offset(nx, ny))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val nx = (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        currentPoints = currentPoints + Offset(nx, ny)
                                    },
                                    onDragEnd = {
                                        if (currentPoints.size >= 2) {
                                            strokes.add(DrawStroke(selectedColor, currentPoints))
                                        }
                                        currentPoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        baseBitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Status photo canvas",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            fun drawOne(color: Color, pts: List<Offset>) {
                                if (pts.size < 2) return
                                val path = Path().apply {
                                    moveTo(pts[0].x * size.width, pts[0].y * size.height)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = color,
                                    style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            strokes.forEach { drawOne(it.color, it.points) }
                            if (currentPoints.isNotEmpty()) drawOne(selectedColor, currentPoints)
                        }
                        if (overlayText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 20.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = overlayText,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        palette.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selectedColor == color) 3.dp else 1.dp,
                                        color = if (selectedColor == color) c.accent else Color.White.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = color }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = { if (it.length <= 80) overlayText = it },
                        placeholder = { Text("Add overlay text (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("draw_overlay_text_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Button(
                        onClick = {
                            if (baseBitmap == null) {
                                onApply(sourceMedia)
                                return@Button
                            }
                            val result = compositeOverlayBitmap(baseBitmap, strokes.toList(), overlayText.trim())
                            val baos = ByteArrayOutputStream()
                            result.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                            val bytes = baos.toByteArray()
                            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                            onApply(
                                sourceMedia.copy(
                                    base64 = b64,
                                    sizeBytes = bytes.size
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("draw_apply_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Apply to Status")
                    }
                }
            }
        }
    }
}

private fun compositeOverlayBitmap(
    source: Bitmap,
    strokes: List<DrawStroke>,
    overlayText: String
): Bitmap {
    val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(mutable)
    val w = mutable.width.toFloat()
    val h = mutable.height.toFloat()

    val strokeWidth = (minOf(w, h) * 0.015f).coerceIn(5f, 18f)
    strokes.forEach { s ->
        if (s.points.size < 2) return@forEach
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color.toArgb()
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = AndroidPath().apply {
            moveTo(s.points[0].x * w, s.points[0].y * h)
            for (i in 1 until s.points.size) {
                lineTo(s.points[i].x * w, s.points[i].y * h)
            }
        }
        canvas.drawPath(path, paint)
    }

    if (overlayText.isNotBlank()) {
        val textSize = (minOf(w, h) * 0.065f).coerceIn(28f, 64f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            this.textSize = textSize
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val tw = textPaint.measureText(overlayText).coerceAtMost(w * 0.85f)
        val padH = 26f
        val padV = 18f
        val cy = h / 2f
        val rect = RectF(
            w / 2f - tw / 2f - padH,
            cy - textSize / 2f - padV,
            w / 2f + tw / 2f + padH,
            cy + textSize / 2f + padV
        )
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(160, 0, 0, 0)
        }
        canvas.drawRoundRect(rect, 20f, 20f, bgPaint)
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(overlayText, w / 2f, baseline, textPaint)
    }

    return mutable
}
