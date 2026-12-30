package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

data class CompressedMedia(
    val base64: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Int
)

data class ParsedLinkoQr(
    val linkoId: String?,
    val handle: String?
)

data class UriMediaMeta(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

object MediaUtils {
    const val INLINE_MAX_BYTES: Int = 600_000
    const val CHUNK_RAW_BYTES: Int = 500_000
    const val MAX_CHUNKED_MEDIA_BYTES: Long = 20L * 1024L * 1024L // 20 MB

    fun compressImageUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048,
        quality: Int = 90,
        maxBytes: Int = 580_000
    ): CompressedMedia? {
        return try {
            val decoded = decodeImageUriBitmap(context, uri, maxDimension = maxDimension) ?: return null
            compressBitmapToBase64(
                bitmap = decoded,
                maxDimension = maxDimension,
                quality = quality,
                maxBytes = maxBytes,
                fileName = queryFileName(context, uri) ?: "photo.jpg"
            )
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun compressBitmapToBase64(
        bitmap: Bitmap,
        maxDimension: Int = 2048,
        quality: Int = 90,
        maxBytes: Int = 580_000,
        fileName: String = "capture.jpg"
    ): CompressedMedia {
        // Keep base64 comfortably under Firestore's 820,000-char rule & 1 MiB document limit
        val effectiveMaxBytes = min(maxBytes, 585_000)
        var current = run {
            val scale = min(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat())
            if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap
        }

        var jpeg = ByteArray(0)
        var attempts = 0
        while (attempts < 8) {
            var q = quality
            do {
                val out = ByteArrayOutputStream()
                current.compress(Bitmap.CompressFormat.JPEG, q, out)
                jpeg = out.toByteArray()
                q -= 10
            } while (jpeg.size > effectiveMaxBytes && q >= 30)

            if (jpeg.size <= effectiveMaxBytes || maxOf(current.width, current.height) <= 240) break

            val shrink = 0.78f
            current = Bitmap.createScaledBitmap(
                current,
                (current.width * shrink).toInt().coerceAtLeast(1),
                (current.height * shrink).toInt().coerceAtLeast(1),
                true
            )
            attempts++
        }

        val encoded = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        return CompressedMedia(
            base64 = encoded,
            mimeType = "image/jpeg",
            fileName = fileName.take(120),
            sizeBytes = jpeg.size
        )
    }

    fun decodeImageUriBitmap(context: Context, uri: Uri, maxDimension: Int = 2560): Bitmap? {
        val targets = listOf(maxDimension, 1600, 1024).filter { it <= maxDimension }.distinct()
        for (target in targets) {
            // Strategy 1: API 28+ ImageDecoder (handles HEIC/HEIF/AVIF/WebP/PNG/JPEG + EXIF in one pass)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
                        decoder.isMutableRequired = false
                        val srcW = info.size.width
                        val srcH = info.size.height
                        val maxSide = maxOf(srcW, srcH)
                        if (maxSide > target) {
                            val scale = target.toFloat() / maxSide.toFloat()
                            decoder.setTargetSize(
                                (srcW * scale).toInt().coerceAtLeast(1),
                                (srcH * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                    return decoded
                } catch (oom: OutOfMemoryError) {
                    Log.w("MediaUtils", "ImageDecoder OOM at ${target}px, retrying smaller", oom)
                    continue
                } catch (e: Exception) {
                    Log.w("MediaUtils", "ImageDecoder failed (${e.javaClass.simpleName}: ${e.message}), trying file fallback")
                }
            }

            // Strategy 2: Single-open temp file + BitmapFactory + ExifInterface fallback
            val tempFile = try {
                val f = File.createTempFile("linko_img_", ".tmp", context.cacheDir)
                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(f).use { output -> input.copyTo(output) }
                    true
                } ?: false
                if (!copied || f.length() <= 0L) {
                    f.delete()
                    null
                } else {
                    f
                }
            } catch (e: Exception) {
                Log.w("MediaUtils", "Could not copy image URI (${e.javaClass.simpleName}: ${e.message})")
                null
            }

            if (tempFile != null) {
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
                    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                        var sampleSize = 1
                        while (
                            bounds.outWidth / sampleSize > target ||
                            bounds.outHeight / sampleSize > target
                        ) {
                            sampleSize *= 2
                        }
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inPreferredConfig = Bitmap.Config.RGB_565
                        }
                        val raw = BitmapFactory.decodeFile(tempFile.absolutePath, opts)
                        if (raw != null) {
                            val exifRotation = try {
                                val exif = android.media.ExifInterface(tempFile.absolutePath)
                                when (
                                    exif.getAttributeInt(
                                        android.media.ExifInterface.TAG_ORIENTATION,
                                        android.media.ExifInterface.ORIENTATION_NORMAL
                                    )
                                ) {
                                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                    else -> 0f
                                }
                            } catch (_: Exception) {
                                0f
                            }
                            val rotated = if (exifRotation != 0f) rotateBitmap(raw, exifRotation) else raw
                            val maxSide = maxOf(rotated.width, rotated.height)
                            return if (maxSide > target) {
                                val scale = target.toFloat() / maxSide.toFloat()
                                Bitmap.createScaledBitmap(
                                    rotated,
                                    (rotated.width * scale).toInt().coerceAtLeast(1),
                                    (rotated.height * scale).toInt().coerceAtLeast(1),
                                    true
                                )
                            } else {
                                rotated
                            }
                        }
                    }
                } catch (oom: OutOfMemoryError) {
                    Log.w("MediaUtils", "BitmapFactory OOM at ${target}px, retrying smaller", oom)
                } catch (e: Exception) {
                    Log.w("MediaUtils", "BitmapFactory fallback failed (${e.javaClass.simpleName}: ${e.message})")
                } finally {
                    try {
                        tempFile.delete()
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return null
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        val norm = ((degrees % 360f) + 360f) % 360f
        if (norm == 0f) return bitmap
        val matrix = android.graphics.Matrix().apply { postRotate(norm) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun readFileUriToBase64(context: Context, uri: Uri, maxBytes: Int = 340_000): CompressedMedia? {
        return try {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = queryFileName(context, uri) ?: "file"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size > maxBytes) return null
            CompressedMedia(
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                mimeType = mime,
                fileName = name,
                sizeBytes = bytes.size
            )
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String?, highQuality: Boolean = false): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val clean = base64.substringAfter("base64,", base64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = if (highQuality) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String? = null
    ): Result<String> {
        val base = (fileName?.substringBeforeLast('.') ?: "LINKO_${System.currentTimeMillis()}")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "LINKO_${System.currentTimeMillis()}" }
        val finalName = if (base.lowercase().endsWith(".jpg") || base.lowercase().endsWith(".jpeg")) {
            base
        } else {
            "${base}.jpg"
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, finalName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LINKO")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Could not create gallery entry."))
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                            throw IllegalStateException("Failed to encode photo.")
                        }
                    } ?: throw IllegalStateException("Could not open output stream.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                Result.success("Saved to Gallery (Pictures/LINKO)")
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                    "LINKO"
                )
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, finalName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                        throw IllegalStateException("Failed to encode photo.")
                    }
                }
                Result.success("Saved to ${outFile.name}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveImageBytesToGallery(
        context: Context,
        bytes: ByteArray,
        fileName: String? = null
    ): Result<String> {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return Result.failure(IllegalStateException("Could not decode photo."))
        return saveBitmapToGallery(context, bmp, fileName)
    }

    fun saveBase64ImageToGallery(
        context: Context,
        base64: String,
        fileName: String? = null
    ): Result<String> {
        val bmp = decodeBase64ToBitmap(base64, highQuality = true)
            ?: return Result.failure(IllegalStateException("Could not decode photo."))
        return saveBitmapToGallery(context, bmp, fileName)
    }

    fun shareBitmapImage(
        context: Context,
        bitmap: Bitmap,
        fileName: String? = null
    ): Result<Unit> {
        return try {
            val safe = (fileName?.substringBeforeLast('.') ?: "linko_photo_${System.currentTimeMillis()}")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "linko_photo_${System.currentTimeMillis()}" }
            val file = File(context.cacheDir, "${safe}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share photo"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun queryFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun buildQrPayload(linkoId: String, handle: String): String {
        val h = if (handle.startsWith("@")) handle else "@$handle"
        return "linko://connect?id=$linkoId&h=$h"
    }

    fun parseQrPayload(raw: String): ParsedLinkoQr? {
        val text = raw.trim()
        if (text.startsWith("linko://connect", ignoreCase = true)) {
            val uri = Uri.parse(text)
            val id = uri.getQueryParameter("id")?.trim()?.uppercase()
            val h = uri.getQueryParameter("h")?.trim()?.lowercase()?.removePrefix("@")
            if (!id.isNullOrBlank() || !h.isNullOrBlank()) {
                return ParsedLinkoQr(linkoId = id, handle = h)
            }
        }
        if (text.uppercase().matches(Regex("^LNK-[A-Z0-9]{4}-[A-Z0-9]{4}$"))) {
            return ParsedLinkoQr(linkoId = text.uppercase(), handle = null)
        }
        val cleanHandle = text.lowercase().removePrefix("@")
        if (cleanHandle.matches(Regex("^[a-z0-9_]{3,24}$"))) {
            return ParsedLinkoQr(linkoId = null, handle = cleanHandle)
        }
        return null
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, fileName: String, text: String) {
        val file = File(context.cacheDir, fileName)
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share LINKO QR"))
    }

    fun shareTextFile(context: Context, fileName: String, content: String, mimeType: String = "application/octet-stream") {
        val file = File(context.cacheDir, fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export $fileName"))
    }

    fun openBase64File(context: Context, base64: String, fileName: String, mimeType: String) {
        try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val file = File(context.cacheDir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open $fileName"))
        } catch (_: Exception) {
        }
    }

    fun queryUriMeta(context: Context, uri: Uri, defaultName: String = "video.mp4"): UriMediaMeta? {
        return try {
            val mime = context.contentResolver.getType(uri) ?: "video/mp4"
            var name: String? = null
            var size = -1L
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
            if (size <= 0L) {
                size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }
            UriMediaMeta(
                uri = uri,
                fileName = name ?: defaultName,
                mimeType = mime,
                sizeBytes = size
            )
        } catch (_: Exception) {
            null
        }
    }

    fun openCachedFile(context: Context, file: File, mimeType: String) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
        } catch (_: Exception) {
        }
    }

    fun formatBytes(bytes: Int): String = formatBytes(bytes.toLong())

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.1f MB", bytes / (1024f * 1024f))
    }

    fun getCacheSizeBytes(context: Context): Long {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var total = 0L
            dir.listFiles()?.forEach { f ->
                total += if (f.isDirectory) dirSize(f) else f.length()
            }
            return total
        }
        return dirSize(context.cacheDir)
    }

    fun clearAppCache(context: Context): Long {
        val before = getCacheSizeBytes(context)
        fun deleteChildren(dir: File?) {
            dir?.listFiles()?.forEach { f ->
                if (f.isDirectory) {
                    deleteChildren(f)
                    runCatching { f.delete() }
                } else {
                    runCatching { f.delete() }
                }
            }
        }
        deleteChildren(context.cacheDir)
        val after = getCacheSizeBytes(context)
        return (before - after).coerceAtLeast(0L)
    }
}

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun start(): Boolean {
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(32_000)
                setAudioSamplingRate(16_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            true
        } catch (_: Exception) {
            release()
            false
        }
    }

    fun stopAndEncode(): CompressedMedia? {
        val file = outputFile ?: return null
        return try {
            recorder?.stop()
            release()
            val bytes = file.readBytes()
            file.delete()
            if (bytes.isEmpty() || bytes.size > 340_000) return null
            CompressedMedia(
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                mimeType = "audio/mp4",
                fileName = "voice_note.m4a",
                sizeBytes = bytes.size
            )
        } catch (_: Exception) {
            release()
            file.delete()
            null
        }
    }

    fun cancel() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        release()
        outputFile?.delete()
        outputFile = null
    }

    private fun release() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }
}

class VoiceNotePlayer {
    private var player: MediaPlayer? = null
    private var currentId: String? = null
    private var currentSpeed: Float = 1.0f

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                player?.let { mp ->
                    if (mp.isPlaying) {
                        mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed)
                    }
                }
            }
        }
    }

    fun toggle(
        context: Context,
        messageId: String,
        base64: String,
        speed: Float = currentSpeed,
        onStateChange: (Boolean) -> Unit
    ) {
        if (currentId == messageId && player?.isPlaying == true) {
            stop()
            onStateChange(false)
            return
        }
        stop()
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val file = File(context.cacheDir, "play_$messageId.m4a")
            file.writeBytes(bytes)
            currentId = messageId
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onStateChange(false)
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && currentSpeed != 1.0f) {
                    runCatching {
                        playbackParams = playbackParams.setSpeed(currentSpeed)
                    }
                }
                start()
            }
            onStateChange(true)
        } catch (_: Exception) {
            stop()
            onStateChange(false)
        }
    }

    fun stop() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        currentId = null
    }
}
