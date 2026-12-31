package com.example.calls

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure-Kotlin offline PCM synthesizer generating warm, studio-like looping WAV files
 * for LINKO ringtones and caller tunes. Files are cached under filesDir/linko_tones/.
 */
object LinkoToneSynthesizer {
    private const val SAMPLE_RATE = 22_050
    private const val CACHE_VERSION = "v1"

    @Synchronized
    fun ensureToneFile(context: Context, toneId: String, isCallerTune: Boolean): File {
        val dir = File(context.filesDir, "linko_tones").apply { mkdirs() }
        val kind = if (isCallerTune) "ct" else "rt"
        val outFile = File(dir, "${kind}_${toneId}_$CACHE_VERSION.wav")
        if (outFile.exists() && outFile.length() > 1024L) return outFile

        val pcm = if (isCallerTune) renderCallerTune(toneId) else renderRingtone(toneId)
        val tempFile = File(dir, "${outFile.name}.tmp")
        writeWav(tempFile, pcm, SAMPLE_RATE)
        if (outFile.exists()) outFile.delete()
        if (!tempFile.renameTo(outFile)) {
            tempFile.copyTo(outFile, overwrite = true)
            tempFile.delete()
        }
        return outFile
    }

    private fun renderRingtone(id: String): ShortArray = when (id) {
        "linko_pulse" -> {
            // Crisp minimalist Nothing-style motif
            val buf = DoubleArray((SAMPLE_RATE * 2.6).toInt())
            addPluck(buf, 0.00, 587.33, 0.35, 0.55) // D5
            addPluck(buf, 0.14, 880.00, 0.35, 0.52) // A5
            addPluck(buf, 0.28, 1174.66, 0.55, 0.45) // D6
            addPluck(buf, 0.72, 880.00, 0.30, 0.45) // A5
            addPluck(buf, 0.86, 1046.50, 0.55, 0.48) // C6
            addSoftDelay(buf, 0.21, 0.24)
            finalize(buf, 0.88)
        }
        "neon_chime" -> {
            val buf = DoubleArray((SAMPLE_RATE * 2.8).toInt())
            val notes = listOf(523.25, 659.25, 783.99, 1046.50, 1318.51, 1046.50)
            notes.forEachIndexed { idx, f ->
                addBell(buf, idx * 0.16, f, 0.85, 0.36)
            }
            addSoftDelay(buf, 0.26, 0.28)
            finalize(buf, 0.85)
        }
        "minimal_dot" -> {
            val buf = DoubleArray((SAMPLE_RATE * 2.2).toInt())
            addSineClick(buf, 0.00, 932.33, 0.16, 0.55)
            addSineClick(buf, 0.18, 1396.91, 0.22, 0.48)
            addSineClick(buf, 0.65, 932.33, 0.16, 0.52)
            addSineClick(buf, 0.83, 1396.91, 0.26, 0.46)
            finalize(buf, 0.86)
        }
        "classic_bell" -> {
            val buf = DoubleArray((SAMPLE_RATE * 3.0).toInt())
            for (cycle in listOf(0.0, 1.05)) {
                var t = cycle
                while (t < cycle + 0.82) {
                    addBell(buf, t, 1046.5, 0.09, 0.28)
                    addBell(buf, t, 1318.5, 0.09, 0.22)
                    t += 0.055
                }
            }
            finalize(buf, 0.80)
        }
        "aurora_harp" -> {
            val buf = DoubleArray((SAMPLE_RATE * 3.2).toInt())
            val arp = listOf(392.00, 493.88, 587.33, 783.99, 987.77, 1174.66, 987.77, 783.99)
            arp.forEachIndexed { i, f -> addPluck(buf, i * 0.14, f, 0.9, 0.34) }
            addSoftDelay(buf, 0.28, 0.30)
            finalize(buf, 0.86)
        }
        "midnight_synth" -> {
            val buf = DoubleArray((SAMPLE_RATE * 3.0).toInt())
            addPad(buf, 0.0, 220.0, 1.4, 0.24)
            addPad(buf, 0.0, 329.63, 1.4, 0.20)
            addPluck(buf, 0.10, 440.0, 0.45, 0.45)
            addPluck(buf, 0.36, 523.25, 0.45, 0.42)
            addPluck(buf, 0.62, 659.25, 0.65, 0.42)
            addPluck(buf, 1.35, 587.33, 0.55, 0.42)
            addPluck(buf, 1.65, 659.25, 0.65, 0.44)
            addSoftDelay(buf, 0.25, 0.25)
            finalize(buf, 0.88)
        }
        "velvet_marimba" -> {
            val buf = DoubleArray((SAMPLE_RATE * 2.4).toInt())
            val seq = listOf(
                0.00 to 523.25, 0.16 to 659.25, 0.32 to 783.99,
                0.56 to 659.25, 0.72 to 783.99, 0.88 to 1046.50,
                1.24 to 783.99, 1.40 to 659.25
            )
            seq.forEach { (start, freq) -> addMarimba(buf, start, freq, 0.30, 0.52) }
            addSoftDelay(buf, 0.22, 0.20)
            finalize(buf, 0.88)
        }
        else -> renderRingtone("linko_pulse")
    }

    private fun renderCallerTune(id: String): ShortArray = when (id) {
        "classic_ringback" -> {
            // Warm twin-tone international ringback (440 Hz + 480 Hz)
            val buf = DoubleArray((SAMPLE_RATE * 4.0).toInt())
            val dur = (SAMPLE_RATE * 1.45).toInt()
            for (i in 0 until dur) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = fadeEnvelope(i, dur, 800, 1200)
                buf[i] = 0.28 * env * (sin(2 * PI * 440.0 * t) + sin(2 * PI * 480.0 * t))
            }
            finalize(buf, 0.72)
        }
        "lofi_midnight" -> {
            val buf = DoubleArray((SAMPLE_RATE * 6.4).toInt())
            // Warm Am9 -> Fmaj7 -> Cmaj7 -> G6 chord progression
            val chords = listOf(
                0.0 to listOf(220.0, 261.63, 329.63, 493.88),
                1.6 to listOf(174.61, 220.0, 261.63, 329.63),
                3.2 to listOf(196.0, 246.94, 293.66, 392.0),
                4.8 to listOf(164.81, 196.0, 246.94, 329.63)
            )
            chords.forEach { (start, freqs) ->
                freqs.forEach { f -> addWarmKey(buf, start, f, 1.55, 0.14) }
            }
            val melody = listOf(
                0.4 to 659.25, 0.8 to 587.33, 1.2 to 523.25,
                2.0 to 440.0, 2.4 to 523.25, 2.8 to 659.25,
                3.6 to 587.33, 4.0 to 523.25, 4.4 to 493.88,
                5.2 to 392.0, 5.6 to 493.88
            )
            melody.forEach { (t, f) -> addPluck(buf, t, f, 0.7, 0.22) }
            addSoftDelay(buf, 0.30, 0.28)
            finalize(buf, 0.82)
        }
        "chill_pulse" -> {
            val buf = DoubleArray((SAMPLE_RATE * 4.8).toInt())
            val bass = listOf(0.0 to 130.81, 1.2 to 110.0, 2.4 to 146.83, 3.6 to 123.47)
            bass.forEach { (t, f) -> addPad(buf, t, f, 1.15, 0.22) }
            val stepNotes = listOf(523.25, 659.25, 587.33, 783.99, 659.25, 523.25, 587.33, 440.0,
                523.25, 659.25, 880.0, 783.99, 659.25, 587.33, 493.88, 523.25)
            stepNotes.forEachIndexed { idx, f -> addMarimba(buf, idx * 0.30, f, 0.26, 0.24) }
            addSoftDelay(buf, 0.22, 0.26)
            finalize(buf, 0.82)
        }
        "synth_horizon" -> {
            val buf = DoubleArray((SAMPLE_RATE * 6.0).toInt())
            addPad(buf, 0.0, 146.83, 2.9, 0.20)
            addPad(buf, 0.0, 220.0, 2.9, 0.16)
            addPad(buf, 0.0, 293.66, 2.9, 0.14)
            addPad(buf, 3.0, 130.81, 2.9, 0.20)
            addPad(buf, 3.0, 196.0, 2.9, 0.16)
            addPad(buf, 3.0, 261.63, 2.9, 0.14)
            val arp = listOf(587.33, 739.99, 880.0, 1174.66, 880.0, 739.99,
                523.25, 659.25, 783.99, 1046.5, 783.99, 659.25)
            arp.forEachIndexed { idx, f -> addPluck(buf, idx * 0.50, f, 0.85, 0.20) }
            addSoftDelay(buf, 0.33, 0.32)
            finalize(buf, 0.82)
        }
        "acoustic_breeze" -> {
            val buf = DoubleArray((SAMPLE_RATE * 5.6).toInt())
            val picked = listOf(
                0.00 to 261.63, 0.35 to 329.63, 0.70 to 392.00, 1.05 to 523.25,
                1.40 to 220.00, 1.75 to 329.63, 2.10 to 392.00, 2.45 to 493.88,
                2.80 to 174.61, 3.15 to 261.63, 3.50 to 329.63, 3.85 to 440.00,
                4.20 to 196.00, 4.55 to 293.66, 4.90 to 392.00, 5.25 to 523.25
            )
            picked.forEach { (t, f) -> addGuitarPluck(buf, t, f, 1.1, 0.34) }
            addSoftDelay(buf, 0.25, 0.16)
            finalize(buf, 0.82)
        }
        "ambient_orbit" -> {
            val buf = DoubleArray((SAMPLE_RATE * 6.4).toInt())
            addPad(buf, 0.0, 196.0, 3.2, 0.18)
            addPad(buf, 0.0, 293.66, 3.2, 0.15)
            addPad(buf, 3.0, 220.0, 3.2, 0.18)
            addPad(buf, 3.0, 329.63, 3.2, 0.15)
            listOf(0.5 to 783.99, 1.8 to 987.77, 3.2 to 880.0, 4.6 to 1174.66).forEach { (t, f) ->
                addBell(buf, t, f, 2.0, 0.18)
            }
            addSoftDelay(buf, 0.45, 0.36)
            finalize(buf, 0.80)
        }
        "piano_rain" -> {
            val buf = DoubleArray((SAMPLE_RATE * 6.0).toInt())
            val notes = listOf(
                0.0 to 329.63, 0.5 to 493.88, 1.0 to 587.33, 1.5 to 493.88,
                2.0 to 261.63, 2.5 to 392.00, 3.0 to 523.25, 3.5 to 440.00,
                4.0 to 293.66, 4.5 to 440.00, 5.0 to 523.25, 5.5 to 392.00
            )
            notes.forEach { (t, f) -> addWarmKey(buf, t, f, 1.35, 0.28) }
            addSoftDelay(buf, 0.32, 0.28)
            finalize(buf, 0.82)
        }
        "retro_dial" -> {
            val buf = DoubleArray((SAMPLE_RATE * 4.0).toInt())
            val motif = listOf(
                0.00 to 523.25, 0.18 to 659.25, 0.36 to 783.99, 0.54 to 1046.50,
                0.85 to 783.99, 1.05 to 1046.50,
                1.60 to 587.33, 1.78 to 698.46, 1.96 to 880.00, 2.14 to 1174.66,
                2.50 to 880.00, 2.75 to 783.99
            )
            motif.forEach { (t, f) -> addRetroTone(buf, t, f, 0.16, 0.22) }
            addSoftDelay(buf, 0.20, 0.18)
            finalize(buf, 0.80)
        }
        else -> renderCallerTune("classic_ringback")
    }

    private fun addPluck(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 160.0)) * exp(-t * 5.0)
            val s = 0.72 * sin(2 * PI * freq * t) +
                0.20 * sin(2 * PI * freq * 2.0 * t) * exp(-t * 6.0) +
                0.08 * sin(2 * PI * freq * 3.0 * t) * exp(-t * 9.0)
            buf[idx] += amp * env * s
        }
    }

    private fun addGuitarPluck(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 220.0)) * exp(-t * 3.3)
            val s = 0.65 * sin(2 * PI * freq * t) +
                0.25 * sin(2 * PI * freq * 2.0 * t) * exp(-t * 4.5) +
                0.10 * sin(2 * PI * freq * 3.0 * t) * exp(-t * 8.0)
            buf[idx] += amp * env * s
        }
    }

    private fun addBell(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 250.0)) * exp(-t * 3.4)
            val s = 0.68 * sin(2 * PI * freq * t) +
                0.22 * sin(2 * PI * freq * 2.756 * t) * exp(-t * 6.5) +
                0.10 * sin(2 * PI * freq * 4.0 * t) * exp(-t * 9.0)
            buf[idx] += amp * env * s
        }
    }

    private fun addMarimba(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 320.0)) * exp(-t * 9.5)
            val s = 0.85 * sin(2 * PI * freq * t) +
                0.15 * sin(2 * PI * freq * 4.0 * t) * exp(-t * 16.0)
            buf[idx] += amp * env * s
        }
    }

    private fun addWarmKey(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 70.0)) * exp(-t * 2.0)
            val s = 0.78 * sin(2 * PI * freq * t) +
                0.18 * sin(2 * PI * freq * 2.0 * t) * exp(-t * 3.5) +
                0.04 * sin(2 * PI * freq * 3.0 * t) * exp(-t * 7.0)
            buf[idx] += amp * env * s
        }
    }

    private fun addPad(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        val attack = (len * 0.18).toInt().coerceAtLeast(1)
        val release = (len * 0.25).toInt().coerceAtLeast(1)
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = fadeEnvelope(i, len, attack, release)
            val s = 0.50 * sin(2 * PI * freq * t) +
                0.35 * sin(2 * PI * (freq * 1.003) * t) +
                0.15 * sin(2 * PI * freq * 2.0 * t)
            buf[idx] += amp * env * s
        }
    }

    private fun addSineClick(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 300.0)) * exp(-t * 14.0)
            buf[idx] += amp * env * sin(2 * PI * freq * t)
        }
    }

    private fun addRetroTone(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val start = (startSec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = fadeEnvelope(i, len, 120, 450)
            // Soft rounded triangle/odd-harmonic tone
            val s = 0.72 * sin(2 * PI * freq * t) + 0.22 * sin(2 * PI * freq * 3.0 * t) / 3.0
            buf[idx] += amp * env * s
        }
    }

    private fun addSoftDelay(buf: DoubleArray, delaySec: Double, feedback: Double) {
        val delaySamples = (delaySec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        for (i in delaySamples until buf.size) {
            buf[i] += buf[i - delaySamples] * feedback
        }
    }

    private fun fadeEnvelope(idx: Int, len: Int, attack: Int, release: Int): Double {
        return when {
            idx < attack -> idx.toDouble() / attack
            idx > len - release -> ((len - idx).toDouble() / release).coerceAtLeast(0.0)
            else -> 1.0
        }
    }

    private fun finalize(buf: DoubleArray, gain: Double): ShortArray {
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            // Soft clip with tanh so loops never distort or pop
            val sample = tanh(buf[i] * gain)
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun writeWav(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { body.putShort(it) }

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(body.array())
            out.flush()
        }
    }
}
