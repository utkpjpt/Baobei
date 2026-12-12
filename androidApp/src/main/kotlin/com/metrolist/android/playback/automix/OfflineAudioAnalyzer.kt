package com.metrolist.android.playback.automix

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import com.metrolist.shared.playback.automix.AutoMixAnalysis
import com.metrolist.shared.playback.automix.BeatTracker
import com.metrolist.shared.playback.automix.KeyDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Pure-Kotlin MediaExtractor + MediaCodec offline analyzer for local / downloaded audio files.
 * Feeds [BeatTracker] and [KeyDetector] off the main thread without external native libraries.
 */
object OfflineAudioAnalyzer {
    private const val TAG = "BaobeiOfflineAnalyzer"
    private const val TIMEOUT_US = 8_000L
    private const val MAX_STALL_MS = 4_000L
    private const val ANALYSIS_WINDOW_US = 15_000_000L

    fun isLocalUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return uriString.startsWith("file://", ignoreCase = true) ||
            uriString.startsWith("content://", ignoreCase = true) ||
            uriString.startsWith("/")
    }

    suspend fun analyzeLocalUri(
        context: Context,
        uri: Uri,
    ): AutoMixAnalysis? =
        withContext(Dispatchers.Default) {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                if (uri.scheme.isNullOrEmpty() && uri.path != null) {
                    extractor.setDataSource(uri.path!!)
                } else {
                    extractor.setDataSource(context, uri, null)
                }
                val trackIndex =
                    (0 until extractor.trackCount).firstOrNull { index ->
                        extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                    } ?: return@withContext null
                extractor.selectTrack(trackIndex)
                val format = extractor.getTrackFormat(trackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                var sampleRate = format.takeIf { it.containsKey(MediaFormat.KEY_SAMPLE_RATE) }?.getInteger(MediaFormat.KEY_SAMPLE_RATE) ?: 44_100
                var channelCount = format.takeIf { it.containsKey(MediaFormat.KEY_CHANNEL_COUNT) }?.getInteger(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
                var beatTracker = BeatTracker(sampleRate).apply { beginAt(0L) }
                var keyDetector = KeyDetector(sampleRate)

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var lastProgress = SystemClock.elapsedRealtime()

                while (!outputDone) {
                    if (SystemClock.elapsedRealtime() - lastProgress > MAX_STALL_MS) break
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf == null) {
                                inputDone = true
                            } else {
                                val read = extractor.readSampleData(inBuf, 0)
                                val pts = extractor.sampleTime
                                if (read < 0 || (pts in 0..Long.MAX_VALUE && pts > ANALYSIS_WINDOW_US)) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, read, pts, 0)
                                    extractor.advance()
                                }
                            }
                            lastProgress = SystemClock.elapsedRealtime()
                        }
                    }

                    when (val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            val newRate = if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else sampleRate
                            channelCount = if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else channelCount
                            if (newRate != sampleRate && newRate > 0) {
                                sampleRate = newRate
                                beatTracker = BeatTracker(sampleRate).apply { beginAt(0L) }
                                keyDetector = KeyDetector(sampleRate)
                            }
                        }
                        else -> if (outIdx >= 0) {
                            lastProgress = SystemClock.elapsedRealtime()
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            if (info.size > 0) {
                                val buffer = codec.getOutputBuffer(outIdx)
                                if (buffer != null) {
                                    feedMono(buffer, info, max(1, channelCount), beatTracker, keyDetector)
                                }
                                if ((beatTracker.isAnalysisComplete && keyDetector.hasEnoughData) ||
                                    info.presentationTimeUs > ANALYSIS_WINDOW_US
                                ) {
                                    outputDone = true
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                        }
                    }
                }

                val grid = beatTracker.estimate()
                val key = keyDetector.estimate().takeIf { it.pitchClass >= 0 }
                if (grid.bpm <= 0f && key == null) return@withContext null
                AutoMixAnalysis(
                    grid = grid,
                    key = key,
                    energyProfile = beatTracker.energyProfile(),
                    lowEnergyProfile = beatTracker.lowEnergyProfile(),
                )
            } catch (error: Throwable) {
                Timber.tag(TAG).w(error, "Offline analysis skipped for %s", uri)
                null
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }

    private fun feedMono(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
        beatTracker: BeatTracker,
        keyDetector: KeyDetector,
    ) {
        val shorts =
            buffer.duplicate().apply {
                order(ByteOrder.LITTLE_ENDIAN)
                position(info.offset)
                limit(info.offset + info.size)
            }.asShortBuffer()
        val frames = shorts.remaining() / channels
        var c = 0
        var sum = 0
        for (i in 0 until frames * channels) {
            sum += shorts.get()
            c++
            if (c == channels) {
                val mono = (sum / channels.toFloat()) / 32768f
                beatTracker.accept(mono)
                if (!keyDetector.hasEnoughData) keyDetector.accept(mono)
                sum = 0
                c = 0
            }
        }
    }
}
