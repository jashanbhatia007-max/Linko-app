package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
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

object MediaUtils {

    fun compressImageUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
        quality: Int = 72,
        maxBytes: Int = 110_000
    ): CompressedMedia? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val scale = min(1f, maxDimension.toFloat() / maxOf(original.width, original.height).toFloat())
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original

            var q = quality
            var jpegBytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                jpegBytes = out.toByteArray()
                q -= 12
            } while (jpegBytes.size > maxBytes && q >= 28)

            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            CompressedMedia(
                base64 = b64,
                mimeType = "image/jpeg",
                fileName = queryFileName(context, uri) ?: "photo.jpg",
                sizeBytes = jpegBytes.size
            )
        } catch (_: Exception) {
            null
        }
    }

    fun compressBitmapToBase64(
        bitmap: Bitmap,
        maxDimension: Int = 640,
        quality: Int = 72
    ): CompressedMedia {
        val scale = min(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat())
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val jpeg = out.toByteArray()
        return CompressedMedia(
            base64 = Base64.encodeToString(jpeg, Base64.NO_WRAP),
            mimeType = "image/jpeg",
            fileName = "capture.jpg",
            sizeBytes = jpeg.size
        )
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

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val clean = base64.substringAfter("base64,", base64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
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

    fun formatBytes(bytes: Int): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024f * 1024f))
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

    fun toggle(context: Context, messageId: String, base64: String, onStateChange: (Boolean) -> Unit) {
        if (currentId == messageId && player?.isPlaying == true) {
            stop()
            onStateChange(false)
            return
        }
        stop()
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
