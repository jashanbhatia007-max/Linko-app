package com.example.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reusable looping tone player for:
 * - Incoming ringtones (synthesized preset, device default, or custom SAF audio file)
 * - Outgoing caller tunes / ringback tones (synthesized preset)
 * - In-app previews inside Settings -> Caller Tune & Ringtone
 */
class LinkoTonePlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var fadeRunnable: Runnable? = null
    private var segmentLoopRunnable: Runnable? = null

    fun playRingtone(
        context: Context,
        ringtoneId: String,
        customUriString: String?,
        fadeIn: Boolean = false,
        looping: Boolean = true,
        usage: Int = AudioAttributes.USAGE_NOTIFICATION_RINGTONE
    ) {
        stop()
        if (ringtoneId == LinkoToneCatalog.RINGTONE_SILENT) return

        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val played = when (ringtoneId) {
            LinkoToneCatalog.RINGTONE_DEVICE_DEFAULT -> {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri != null) playUri(context, uri, attrs, looping, fadeIn) else false
            }
            LinkoToneCatalog.RINGTONE_CUSTOM -> {
                val parsed = customUriString?.takeIf { it.isNotBlank() }?.let {
                    runCatching { Uri.parse(it) }.getOrNull()
                }
                if (parsed != null) playUri(context, parsed, attrs, looping, fadeIn) else false
            }
            else -> {
                val file = runCatching {
                    LinkoToneSynthesizer.ensureToneFile(context, ringtoneId, isCallerTune = false)
                }.getOrNull()
                if (file != null) playUri(context, Uri.fromFile(file), attrs, looping, fadeIn) else false
            }
        }

        if (!played) {
            // Safe fallback to device default ringtone so calls never go silent unexpectedly.
            val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (fallback != null) {
                playUri(context, fallback, attrs, looping, fadeIn)
            }
        }
    }

    fun playCallerTune(
        context: Context,
        tuneId: String,
        looping: Boolean = true,
        usage: Int = AudioAttributes.USAGE_MEDIA,
        volume: Float = 0.85f
    ) {
        stop()
        val file = runCatching {
            LinkoToneSynthesizer.ensureToneFile(context, tuneId, isCallerTune = true)
        }.getOrNull() ?: return

        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        playUri(context, Uri.fromFile(file), attrs, looping, fadeIn = false, targetVolume = volume)
    }

    fun playCustomFile(
        context: Context,
        file: java.io.File,
        looping: Boolean = true,
        usage: Int = AudioAttributes.USAGE_MEDIA,
        volume: Float = 0.85f
    ) {
        stop()
        if (!file.exists() || file.length() < 256L) return
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        playUri(context, Uri.fromFile(file), attrs, looping, fadeIn = false, targetVolume = volume)
    }

    fun playSegmentPreview(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        onProgressMs: (Long) -> Unit = {}
    ) {
        stop()
        val safeStart = startMs.coerceAtLeast(0L).toInt()
        val safeEnd = endMs.coerceAtLeast(startMs + 1_000L).toInt()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                prepare()
                seekTo(safeStart)
                setVolume(0.95f, 0.95f)
                start()
            }
            mediaPlayer = mp
            val tick = object : Runnable {
                override fun run() {
                    if (mediaPlayer !== mp) return
                    val pos = runCatching { mp.currentPosition }.getOrDefault(safeStart)
                    if (pos >= safeEnd || !runCatching { mp.isPlaying }.getOrDefault(false)) {
                        runCatching {
                            mp.seekTo(safeStart)
                            if (!mp.isPlaying) mp.start()
                        }
                        onProgressMs(safeStart.toLong())
                    } else {
                        onProgressMs(pos.toLong())
                    }
                    mainHandler.postDelayed(this, 80L)
                }
            }
            segmentLoopRunnable = tick
            mainHandler.postDelayed(tick, 80L)
        } catch (_: Exception) {
            stop()
        }
    }

    suspend fun playRingtoneAsync(
        context: Context,
        ringtoneId: String,
        customUriString: String?,
        fadeIn: Boolean = false,
        looping: Boolean = true,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ) {
        if (ringtoneId != LinkoToneCatalog.RINGTONE_DEVICE_DEFAULT &&
            ringtoneId != LinkoToneCatalog.RINGTONE_CUSTOM &&
            ringtoneId != LinkoToneCatalog.RINGTONE_SILENT
        ) {
            withContext(Dispatchers.IO) {
                runCatching { LinkoToneSynthesizer.ensureToneFile(context, ringtoneId, isCallerTune = false) }
            }
        }
        withContext(Dispatchers.Main) {
            playRingtone(context, ringtoneId, customUriString, fadeIn, looping, usage)
        }
    }

    suspend fun playCallerTuneAsync(
        context: Context,
        tuneId: String,
        looping: Boolean = true,
        usage: Int = AudioAttributes.USAGE_MEDIA,
        volume: Float = 0.85f
    ) {
        withContext(Dispatchers.IO) {
            runCatching { LinkoToneSynthesizer.ensureToneFile(context, tuneId, isCallerTune = true) }
        }
        withContext(Dispatchers.Main) {
            playCallerTune(context, tuneId, looping, usage, volume)
        }
    }

    private fun playUri(
        context: Context,
        uri: Uri,
        attrs: AudioAttributes,
        looping: Boolean,
        fadeIn: Boolean,
        targetVolume: Float = 1.0f
    ): Boolean {
        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                isLooping = looping
                prepare()
                val startVol = if (fadeIn) 0.12f else targetVolume
                setVolume(startVol, startVol)
                start()
            }
            mediaPlayer = mp
            if (fadeIn) startFadeIn(mp, targetVolume)
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    private fun startFadeIn(mp: MediaPlayer, targetVolume: Float) {
        cancelFade()
        var step = 1
        val totalSteps = 12
        val runnable = object : Runnable {
            override fun run() {
                if (mediaPlayer !== mp) return
                val v = (0.12f + (targetVolume - 0.12f) * (step.toFloat() / totalSteps)).coerceIn(0f, targetVolume)
                runCatching { mp.setVolume(v, v) }
                if (step < totalSteps) {
                    step++
                    mainHandler.postDelayed(this, 350L)
                }
            }
        }
        fadeRunnable = runnable
        mainHandler.postDelayed(runnable, 350L)
    }

    private fun cancelFade() {
        fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeRunnable = null
        segmentLoopRunnable?.let { mainHandler.removeCallbacks(it) }
        segmentLoopRunnable = null
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) mp.pause()
        }
    }

    fun resume() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (!mp.isPlaying) mp.start()
        }
    }

    fun stop() {
        cancelFade()
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    companion object {
        /** Shared preview player so tapping a new row always stops the previous preview. */
        val previewInstance = LinkoTonePlayer()
    }
}
