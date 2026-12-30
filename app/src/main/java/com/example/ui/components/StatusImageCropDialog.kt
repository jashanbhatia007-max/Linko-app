package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaUtils
import com.example.ui.theme.LinkoThemeTokens
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropAspect(val label: String, val ratio: Float?) {
    STORY("9:16", 9f / 16f),
    PORTRAIT("4:5", 4f / 5f),
    SQUARE("1:1", 1f),
    WIDE("16:9", 16f / 9f),
    ORIGINAL("Original", null)
}

@Composable
fun StatusImageCropDialog(
    sourceBitmap: Bitmap,
    title: String = "Crop Status Photo",
    confirmLabel: String = "Apply Crop",
    defaultToOriginal: Boolean = false,
    onCancel: () -> Unit,
    onCropped: (Bitmap) -> Unit
) {
    val c = LinkoThemeTokens.colors
    var rotationSteps by remember(sourceBitmap) { mutableIntStateOf(0) }
    var aspect by remember(sourceBitmap, defaultToOriginal) {
        mutableStateOf(if (defaultToOriginal) CropAspect.ORIGINAL else CropAspect.STORY)
    }
    var zoom by remember(sourceBitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceBitmap) { mutableFloatStateOf(0f) }

    val activeBitmap = remember(sourceBitmap, rotationSteps) {
        if (rotationSteps == 0) sourceBitmap
        else MediaUtils.rotateBitmap(sourceBitmap, rotationSteps * 90f)
    }

    val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
    val bmpW = activeBitmap.width.toFloat().coerceAtLeast(1f)
    val bmpH = activeBitmap.height.toFloat().coerceAtLeast(1f)

    // Reset framing when aspect ratio or rotation changes
    LaunchedEffect(aspect, rotationSteps) {
        zoom = 1f
        offsetX = 0f
        offsetY = 0f
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09090B))
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("crop_cancel_button")
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Cancel crop",
                            tint = Color.White
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            "Pinch to zoom · drag to frame",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { rotationSteps = (rotationSteps + 1) % 4 },
                        modifier = Modifier.testTag("crop_rotate_button")
                    ) {
                        Icon(
                            Icons.Outlined.RotateRight,
                            contentDescription = "Rotate 90 degrees",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        modifier = Modifier.testTag("crop_reset_button")
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "Reset crop",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Interactive crop canvas
            var savedCropAction by remember { mutableStateOf<(() -> Bitmap)?>(null) }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                val targetRatio = aspect.ratio ?: (bmpW / bmpH)
                val paddingPx = with(density) { 12.dp.toPx() }
                val availW = (boxW - paddingPx * 2f).coerceAtLeast(1f)
                val availH = (boxH - paddingPx * 2f).coerceAtLeast(1f)

                val cropW: Float
                val cropH: Float
                if (availW / availH > targetRatio) {
                    cropH = availH
                    cropW = cropH * targetRatio
                } else {
                    cropW = availW
                    cropH = cropW / targetRatio
                }
                val cropLeft = (boxW - cropW) / 2f
                val cropTop = (boxH - cropH) / 2f
                val cropRect = Rect(cropLeft, cropTop, cropLeft + cropW, cropTop + cropH)

                // Scale so the image always covers the crop frame at zoom = 1f
                val baseScale = max(cropW / bmpW, cropH / bmpH)
                val currentScale = baseScale * zoom
                val drawnW = bmpW * currentScale
                val drawnH = bmpH * currentScale
                val maxOffsetX = max(0f, (drawnW - cropW) / 2f)
                val maxOffsetY = max(0f, (drawnH - cropH) / 2f)

                val clampedX = offsetX.coerceIn(-maxOffsetX, maxOffsetX)
                val clampedY = offsetY.coerceIn(-maxOffsetY, maxOffsetY)

                savedCropAction = {
                    val imgLeftInBox = (boxW / 2f) + clampedX - (drawnW / 2f)
                    val imgTopInBox = (boxH / 2f) + clampedY - (drawnH / 2f)

                    val srcLeft = ((cropLeft - imgLeftInBox) / currentScale).roundToInt()
                        .coerceIn(0, activeBitmap.width - 1)
                    val srcTop = ((cropTop - imgTopInBox) / currentScale).roundToInt()
                        .coerceIn(0, activeBitmap.height - 1)
                    val srcWidth = (cropW / currentScale).roundToInt()
                        .coerceIn(1, activeBitmap.width - srcLeft)
                    val srcHeight = (cropH / currentScale).roundToInt()
                        .coerceIn(1, activeBitmap.height - srcTop)

                    Bitmap.createBitmap(activeBitmap, srcLeft, srcTop, srcWidth, srcHeight)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeBitmap, aspect, cropW, cropH, baseScale) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val nextZoom = (zoom * gestureZoom).coerceIn(1f, 5f)
                                val nextDrawnW = bmpW * baseScale * nextZoom
                                val nextDrawnH = bmpH * baseScale * nextZoom
                                val nextMaxX = max(0f, (nextDrawnW - cropW) / 2f)
                                val nextMaxY = max(0f, (nextDrawnH - cropH) / 2f)
                                zoom = nextZoom
                                offsetX = (offsetX + pan.x).coerceIn(-nextMaxX, nextMaxX)
                                offsetY = (offsetY + pan.y).coerceIn(-nextMaxY, nextMaxY)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Photo to crop",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(
                                width = with(density) { (bmpW * baseScale).toDp() },
                                height = with(density) { (bmpH * baseScale).toDp() }
                            )
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = clampedX
                                translationY = clampedY
                            }
                    )

                    // Dimmed mask + crisp rule-of-thirds grid + corner brackets
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    ) {
                        // Outside scrim
                        drawRect(color = Color.Black.copy(alpha = 0.62f))
                        // Cut out clear crop area
                        drawRect(
                            color = Color.Transparent,
                            topLeft = cropRect.topLeft,
                            size = Size(cropRect.width, cropRect.height),
                            blendMode = BlendMode.Clear
                        )
                        // Rule of thirds lines
                        val gridColor = Color.White.copy(alpha = 0.28f)
                        for (i in 1..2) {
                            val gx = cropRect.left + cropRect.width * i / 3f
                            val gy = cropRect.top + cropRect.height * i / 3f
                            drawLine(gridColor, Offset(gx, cropRect.top), Offset(gx, cropRect.bottom), strokeWidth = 1.dp.toPx())
                            drawLine(gridColor, Offset(cropRect.left, gy), Offset(cropRect.right, gy), strokeWidth = 1.dp.toPx())
                        }
                        // Hairline border
                        drawRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = cropRect.topLeft,
                            size = Size(cropRect.width, cropRect.height),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                        )
                        // Corner L-brackets in LINKO accent
                        val brLen = min(cropRect.width, cropRect.height).coerceAtMost(24.dp.toPx() * 2f) * 0.42f
                        val brStroke = 3.dp.toPx()
                        val brColor = c.accent
                        // Top-left
                        drawLine(brColor, Offset(cropRect.left, cropRect.top), Offset(cropRect.left + brLen, cropRect.top), brStroke)
                        drawLine(brColor, Offset(cropRect.left, cropRect.top), Offset(cropRect.left, cropRect.top + brLen), brStroke)
                        // Top-right
                        drawLine(brColor, Offset(cropRect.right, cropRect.top), Offset(cropRect.right - brLen, cropRect.top), brStroke)
                        drawLine(brColor, Offset(cropRect.right, cropRect.top), Offset(cropRect.right, cropRect.top + brLen), brStroke)
                        // Bottom-left
                        drawLine(brColor, Offset(cropRect.left, cropRect.bottom), Offset(cropRect.left + brLen, cropRect.bottom), brStroke)
                        drawLine(brColor, Offset(cropRect.left, cropRect.bottom), Offset(cropRect.left, cropRect.bottom - brLen), brStroke)
                        // Bottom-right
                        drawLine(brColor, Offset(cropRect.right, cropRect.bottom), Offset(cropRect.right - brLen, cropRect.bottom), brStroke)
                        drawLine(brColor, Offset(cropRect.right, cropRect.bottom), Offset(cropRect.right, cropRect.bottom - brLen), brStroke)
                    }
                }
            }

            // Bottom aspect ratio selector + confirm bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141418))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CropAspect.entries.forEach { preset ->
                        val selected = preset == aspect
                        Surface(
                            onClick = { aspect = preset },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.accent else Color(0xFF1F1F24),
                            border = BorderStroke(
                                1.dp,
                                if (selected) c.accent else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("crop_ratio_${preset.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val cropped = savedCropAction?.invoke() ?: activeBitmap
                        onCropped(cropped)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("crop_apply_button")
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        confirmLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
