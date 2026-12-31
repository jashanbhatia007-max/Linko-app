package com.example.calls

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Base64
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of trimming an audio clip locally from any song on the device.
 */
data class TrimmedAudioClip(
    val file: File,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String = "audio/mp4"
)

/**
 * Zero-dependency on-device audio clipper built on Android's native
 * MediaExtractor + MediaCodec + MediaMuxer stack.
 *
 * Produces compact AAC-LC (.m4a) clips (~90-220 KB for 15-30s) suitable both for
 * instant looping Ringtone playback AND free Firestore Caller Tune syncing.
 */
object LinkoAudioClipper {
    const val MIN_CLIP_MS = 3_000L
    const val MAX_CLIP_MS = 30_000L
    const val MAX_FIRESTORE_CLIP_BYTES = 480_000 // ~640 KB Base64, safely under 700 KB rule & 1 MB doc limit.
    private const val TARGET_BITRATE = 48_000 // 48 kbps AAC-LC -> ~180 KB for 30s
    private const val TIMEOUT_US = 10_000L

    fun getAudioDurationMs(context: Context, uri: Uri): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val raw = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            raw?.toLongOrNull()?.coerceAtLeast(1_000L) ?: 30_000L
        } catch (_: Exception) {
            30_000L
        } finally {
            runCatching { mmr.release() }
        }
    }

    /**
     * Trims [startMs]..[endMs] from [sourceUri] into a compact local `.m4a` file.
     */
    suspend fun trimToCompactM4a(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outputFileName: String
    ): Result<TrimmedAudioClip> = withContext(Dispatchers.IO) {
        val safeStartMs = startMs.coerceAtLeast(0L)
        val safeEndMs = endMs.coerceIn(safeStartMs + MIN_CLIP_MS, safeStartMs + MAX_CLIP_MS)
        val clipDurationMs = (safeEndMs - safeStartMs).coerceAtLeast(1_000L)

        val outDir = File(context.filesDir, "linko_tones").apply { mkdirs() }
        val outFile = File(outDir, outputFileName)
        val tempFile = File(outDir, "$outputFileName.tmp")
        if (tempFile.exists()) tempFile.delete()

        // Try direct lossless remux first ONLY if source is already AAC/M4A AND compact.
        val directOk = runCatching {
            remuxAacIfCompact(context, sourceUri, safeStartMs * 1_000L, safeEndMs * 1_000L, tempFile)
        }.getOrDefault(false)

        val ok = if (directOk && tempFile.exists() && tempFile.length() in 1_024L..MAX_FIRESTORE_CLIP_BYTES.toLong()) {
            true
        } else {
            if (tempFile.exists()) tempFile.delete()
            // Universal path: decode selected segment (MP3/WAV/OGG/FLAC/M4A) -> encode 48kbps AAC-LC .m4a
            runCatching {
                transcodeSegmentToAac(context, sourceUri, safeStartMs * 1_000L, safeEndMs * 1_000L, tempFile)
            }.getOrDefault(false)
        }

        if (!ok || !tempFile.exists() || tempFile.length() < 512L) {
            tempFile.delete()
            return@withContext Result.failure(
                IllegalStateException("Could not clip this audio format. Try an MP3, M4A, or WAV file.")
            )
        }

        if (outFile.exists()) outFile.delete()
        if (!tempFile.renameTo(outFile)) {
            tempFile.copyTo(outFile, overwrite = true)
            tempFile.delete()
        }

        val finalDuration = getAudioDurationMs(context, Uri.fromFile(outFile))
            .coerceIn(1_000L, clipDurationMs + 1_500L)
        Result.success(
            TrimmedAudioClip(
                file = outFile,
                durationMs = finalDuration,
                sizeBytes = outFile.length(),
                mimeType = "audio/mp4"
            )
        )
    }

    fun encodeClipToBase64(file: File): String? {
        if (!file.exists() || file.length() > MAX_FIRESTORE_CLIP_BYTES) return null
        return runCatching {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun saveCachedPeerCallerTune(context: Context, peerUid: String, versionTag: String, base64: String): File? {
        if (peerUid.isBlank() || base64.isBlank()) return null
        val dir = File(context.filesDir, "linko_tones/peers").apply { mkdirs() }
        val safePeer = peerUid.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val safeTag = versionTag.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24)
        val outFile = File(dir, "ct_${safePeer}_${safeTag}.m4a")
        if (outFile.exists() && outFile.length() > 512L) return outFile
        // Clean older cached clips for the same peer.
        dir.listFiles()?.filter { it.name.startsWith("ct_${safePeer}_") }?.forEach { runCatching { it.delete() } }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.size < 256) return null
            outFile.writeBytes(bytes)
            outFile
        }.getOrNull()
    }

    private fun selectAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat>? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) return i to fmt
        }
        return null
    }

    private fun remuxAacIfCompact(
        context: Context,
        sourceUri: Uri,
        startUs: Long,
        endUs: Long,
        outFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, sourceUri, null)
            val (trackIdx, fmt) = selectAudioTrack(extractor) ?: return false
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime != MediaFormat.MIMETYPE_AUDIO_AAC) return false

            extractor.selectTrack(trackIdx)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(fmt)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            var firstPts = -1L

            while (true) {
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                if (sampleTimeUs >= startUs) {
                    if (firstPts < 0L) firstPts = sampleTimeUs
                    info.offset = 0
                    info.presentationTimeUs = (sampleTimeUs - firstPts).coerceAtLeast(0L)
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else 0
                    muxer.writeSampleData(muxTrack, buffer, info)
                }
                extractor.advance()
            }
            muxer.stop()
            outFile.exists() && outFile.length() > 1_024L
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun transcodeSegmentToAac(
        context: Context,
        sourceUri: Uri,
        startUs: Long,
        endUs: Long,
        outFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxTrack = -1

        return try {
            extractor.setDataSource(context, sourceUri, null)
            val (trackIdx, inFmt) = selectAudioTrack(extractor) ?: return false
            val inMime = inFmt.getString(MediaFormat.KEY_MIME) ?: return false
            val sampleRate = if (inFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            val channelCount = if (inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 1
            // Downmix to mono 32kHz or keep <=44.1kHz mono for super small crisp clips.
            val encChannels = 1
            val encSampleRate = sampleRate.coerceIn(16_000, 44_100)

            extractor.selectTrack(trackIdx)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(inFmt, null, null, 0)
                start()
            }

            val encFmt = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                encSampleRate,
                encChannels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, TARGET_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var extractorDone = false
            var decoderDone = false
            var encoderDone = false
            var totalEncodedSamples = 0L
            val targetMaxSamples = ((endUs - startUs) * encSampleRate) / 1_000_000L

            var pcmPending = ShortArray(0)
            var pcmReadOffset = 0
            val monoScratch = ShortArray(16_384)
            var srcRate = sampleRate
            var srcChannels = channelCount

            while (!encoderDone) {
                // 1. Feed extractor -> decoder
                if (!extractorDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: return false
                        val size = extractor.readSampleData(inBuf, 0)
                        val pts = extractor.sampleTime
                        if (size < 0 || pts > endUs) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                // 2. Drain decoder -> mono PCM queue
                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val nf = decoder.outputFormat
                            if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && decInfo.size > 0 && decInfo.presentationTimeUs >= startUs - 50_000L) {
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                val shortCount = decInfo.size / 2
                                val rawShorts = if (shortCount <= monoScratch.size) monoScratch else ShortArray(shortCount)
                                outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawShorts, 0, shortCount)
                                val frames = shortCount / srcChannels
                                val mono = ShortArray(frames)
                                for (f in 0 until frames) {
                                    mono[f] = if (srcChannels == 1) rawShorts[f]
                                    else (((rawShorts[f * 2].toInt() + rawShorts[f * 2 + 1].toInt()) / 2).toShort())
                                }
                                val resampled = if (srcRate == encSampleRate) mono else linearResample(mono, srcRate, encSampleRate)
                                // Append cleanly
                                val remaining = pcmPending.size - pcmReadOffset
                                val combined = ShortArray(remaining + resampled.size)
                                if (remaining > 0) System.arraycopy(pcmPending, pcmReadOffset, combined, 0, remaining)
                                System.arraycopy(resampled, 0, combined, remaining, resampled.size)
                                pcmPending = combined
                                pcmReadOffset = 0
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                totalEncodedSamples >= targetMaxSamples
                            ) {
                                decoderDone = true
                            }
                        }
                    }
                }

                // 3. Feed mono PCM -> AAC encoder
                val remainingPcm = pcmPending.size - pcmReadOffset
                if (remainingPcm > 0 || decoderDone) {
                    val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (encInIdx >= 0) {
                        val encInBuf = encoder.getInputBuffer(encInIdx) ?: return false
                        encInBuf.clear()
                        if (remainingPcm > 0 && totalEncodedSamples < targetMaxSamples) {
                            val maxSamples = (encInBuf.capacity() / 2).coerceAtMost(remainingPcm)
                            val count = maxSamples.coerceAtMost((targetMaxSamples - totalEncodedSamples).toInt().coerceAtLeast(1))
                            val ptsUs = (totalEncodedSamples * 1_000_000L) / encSampleRate
                            encInBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcmPending, pcmReadOffset, count)
                            pcmReadOffset += count
                            totalEncodedSamples += count
                            encoder.queueInputBuffer(encInIdx, 0, count * 2, ptsUs, 0)
                        } else if (decoderDone) {
                            val ptsUs = (totalEncodedSamples * 1_000_000L) / encSampleRate
                            encoder.queueInputBuffer(encInIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                    }
                }

                // 4. Drain AAC encoder -> MP4 muxer
                while (true) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, if (decoderDone) TIMEOUT_US else 0L)
                    when {
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxTrack = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encOutIdx >= 0 -> {
                            val encoded = encoder.getOutputBuffer(encOutIdx)
                            if (encoded != null && encInfo.size > 0 && muxerStarted &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encoded.position(encInfo.offset)
                                encoded.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxTrack, encoded, encInfo)
                            }
                            encoder.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true
                                break
                            }
                        }
                        else -> break
                    }
                }
            }

            if (muxerStarted) muxer.stop()
            outFile.exists() && outFile.length() > 1_024L
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun linearResample(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) return input
        val outLen = ((input.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (i in 0 until outLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, input.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, input.lastIndex)
            val frac = pos - i0
            out[i] = (input[i0] * (1.0 - frac) + input[i1] * frac).toInt().toShort()
        }
        return out
    }
}
