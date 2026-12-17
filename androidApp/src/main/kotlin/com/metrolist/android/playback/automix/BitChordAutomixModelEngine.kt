package com.metrolist.android.playback.automix

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.metrolist.shared.playback.AutoMixModelDownloadBridge
import com.metrolist.shared.playback.AutoMixModelState
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * BitChord (BeatThis + Open-Unmix) ONNX model host for AutoMix beat/downbeat tracking,
 * vocal-overlap detection, performance thread scaling, and speakerphone bypass.
 */
object BitChordAutomixModelEngine {
    private const val BEAT_MODEL_FILE = "beat_this_final0_q8.onnx"
    private const val BEAT_MODEL_BYTES = 23_138_816L
    private const val BEAT_MODEL_SHA256 = "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd"

    private const val VOCAL_MODEL_FILE = "vocals_umxhq_int8.onnx"
    private const val VOCAL_MODEL_BYTES = 9_054_206L
    private const val VOCAL_MODEL_SHA256 = "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb"

    private val MODEL_BASE_URLS =
        listOf(
            "https://github.com/utkpjpt/STAX/releases/latest/download/model_",
            "https://github.com/kushagrasinghx/BitChord/releases/latest/download/model_",
        )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient by lazy { OkHttpClient() }

    @Volatile
    private var appFilesDir: File? = null

    @Volatile
    private var downloadJob: Job? = null
    private const val SAMPLE_RATE = 22_050
    private const val HOP_LENGTH = 441 // 50 fps at 22050 Hz
    private const val N_FFT = 1024
    private const val N_MELS = 128

    @Volatile
    private var beatSession: OrtSession? = null

    @Volatile
    private var beatThreadsLoaded: Int = -1

    @Volatile
    private var vocalSession: OrtSession? = null

    @Volatile
    private var vocalThreadsLoaded: Int = -1

    data class BeatInferenceResult(
        val bpm: Float,
        val beatTimesSec: List<Float>,
        val downbeatTimesSec: List<Float>,
        val confidence: Float,
    )

    fun isBuiltInSpeakerActive(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasExternal =
            outputs.any { device ->
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_HDMI
            }
        return !hasExternal
    }

    fun shouldBypassAutomixForSpeaker(context: Context): Boolean =
        Settings.shared.automixOffOnSpeaker && isBuiltInSpeakerActive(context)

    fun install(context: Context) {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        appFilesDir = dir
        AutoMixModelDownloadBridge.onDownloadRequested = {
            startDownloadIfNeeded(context.applicationContext)
        }
        if (areModelsReady(dir)) {
            AutoMixModelDownloadBridge.updateState(AutoMixModelState.Ready)
        } else {
            AutoMixModelDownloadBridge.updateState(AutoMixModelState.Missing)
            if (Settings.shared.autoDjMixingEnabled) {
                startDownloadIfNeeded(context.applicationContext)
            }
        }
    }

    fun startDownloadIfNeeded(context: Context) {
        val dir = appFilesDir ?: File(context.filesDir, "models").apply { mkdirs() }
        appFilesDir = dir
        if (areModelsReady(dir)) {
            AutoMixModelDownloadBridge.updateState(AutoMixModelState.Ready)
            return
        }
        if (downloadJob?.isActive == true) return
        downloadJob =
            scope.launch {
                AutoMixModelDownloadBridge.updateState(AutoMixModelState.Downloading(0f))
                val beatOk =
                    downloadAndVerify(
                        file = File(dir, BEAT_MODEL_FILE),
                        fileName = BEAT_MODEL_FILE,
                        expectedBytes = BEAT_MODEL_BYTES,
                        expectedSha256 = BEAT_MODEL_SHA256,
                        progressStart = 0f,
                        progressSpan = 0.7f,
                    )
                val vocalOk =
                    if (beatOk) {
                        downloadAndVerify(
                            file = File(dir, VOCAL_MODEL_FILE),
                            fileName = VOCAL_MODEL_FILE,
                            expectedBytes = VOCAL_MODEL_BYTES,
                            expectedSha256 = VOCAL_MODEL_SHA256,
                            progressStart = 0.7f,
                            progressSpan = 0.3f,
                        )
                    } else {
                        false
                    }
                if (beatOk && vocalOk) {
                    AutoMixModelDownloadBridge.updateState(AutoMixModelState.Ready)
                } else {
                    AutoMixModelDownloadBridge.updateState(AutoMixModelState.Failed("Model download failed"))
                }
            }
    }

    private fun areModelsReady(dir: File): Boolean =
        File(dir, BEAT_MODEL_FILE).let { it.isFile && it.length() == BEAT_MODEL_BYTES } &&
            File(dir, VOCAL_MODEL_FILE).let { it.isFile && it.length() == VOCAL_MODEL_BYTES }

    private fun downloadAndVerify(
        file: File,
        fileName: String,
        expectedBytes: Long,
        expectedSha256: String,
        progressStart: Float,
        progressSpan: Float,
    ): Boolean {
        if (file.isFile && file.length() == expectedBytes) return true
        val tmp = File(file.parentFile, "$fileName.tmp")
        for (baseUrl in MODEL_BASE_URLS) {
            val ok =
                runCatching {
                    val req = Request.Builder().url("$baseUrl$fileName").build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val body = resp.body ?: return@use false
                        val digest = MessageDigest.getInstance("SHA-256")
                        var copied = 0L
                        body.byteStream().use { input ->
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                    digest.update(buf, 0, n)
                                    copied += n
                                    val frac = (progressStart + progressSpan * (copied.toFloat() / expectedBytes.toFloat())).coerceIn(0f, 1f)
                                    AutoMixModelDownloadBridge.updateState(AutoMixModelState.Downloading(frac))
                                }
                            }
                        }
                        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                        if (copied == expectedBytes && actualHash.equals(expectedSha256, ignoreCase = true)) {
                            tmp.renameTo(file)
                        } else {
                            tmp.delete()
                            false
                        }
                    }
                }.getOrDefault(false)
            if (ok) return true
        }
        tmp.delete()
        return false
    }

    fun ensureModelsInstalled(context: Context): Pair<File?, File?> {
        val dir = appFilesDir ?: File(context.filesDir, "models").apply { mkdirs() }
        appFilesDir = dir
        val beatFile = File(dir, BEAT_MODEL_FILE).takeIf { it.isFile && it.length() == BEAT_MODEL_BYTES }
        val vocalFile = File(dir, VOCAL_MODEL_FILE).takeIf { it.isFile && it.length() == VOCAL_MODEL_BYTES }
        return beatFile to vocalFile
    }

    private fun getOrCreateBeatSession(context: Context): OrtSession? {
        val threads = Settings.shared.automixPerformanceMode.threads.coerceIn(1, 4)
        beatSession?.let { existing ->
            if (beatThreadsLoaded == threads) return existing
            runCatching { existing.close() }
            beatSession = null
        }
        val (beatFile, _) = ensureModelsInstalled(context)
        if (beatFile == null) return null
        val env = OrtEnvironment.getEnvironment()
        val session =
            runCatching {
                val opts =
                    OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(threads)
                        setInterOpNumThreads(1)
                        setCPUArenaAllocator(false)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    }
                env.createSession(beatFile.absolutePath, opts)
            }.getOrElse {
                runCatching {
                    val opts =
                        OrtSession.SessionOptions().apply {
                            setIntraOpNumThreads(threads)
                            setInterOpNumThreads(1)
                            setCPUArenaAllocator(false)
                            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                        }
                    env.createSession(beatFile.absolutePath, opts)
                }.getOrNull()
            }
        beatSession = session
        beatThreadsLoaded = threads
        return session
    }

    /**
     * Runs BitChord's BeatThis ONNX model on mono PCM audio ([sampleRate] Hz) to estimate
     * BPM and beat/downbeat timestamps.
     */
    fun analyzeBeatsWithModel(
        context: Context,
        monoPcm: FloatArray,
        sampleRate: Int = SAMPLE_RATE,
    ): BeatInferenceResult? {
        if (monoPcm.size < sampleRate * 4) return null
        val session = getOrCreateBeatSession(context) ?: return null
        val resampled = if (sampleRate == SAMPLE_RATE) monoPcm else resampleLinear(monoPcm, sampleRate, SAMPLE_RATE)
        val frames = computeLogMel128(resampled)
        if (frames.isEmpty()) return null
        val numFrames = frames.size
        val flat = FloatArray(numFrames * N_MELS)
        for (t in 0 until numFrames) {
            System.arraycopy(frames[t], 0, flat, t * N_MELS, N_MELS)
        }
        val env = OrtEnvironment.getEnvironment()
        return runCatching {
            val inputName = session.inputNames.firstOrNull() ?: return null
            val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), longArrayOf(1L, numFrames.toLong(), N_MELS.toLong()))
            tensor.use {
                session.run(mapOf(inputName to tensor)).use { results ->
                    val beatLogits = extract1DFloatOutput(results[0].value, numFrames) ?: return null
                    val downbeatLogits =
                        if (results.size() > 1) extract1DFloatOutput(results[1].value, numFrames) else null
                    val beatProbs = FloatArray(beatLogits.size) { sigmoid(beatLogits[it]) }
                    val beats = pickPeaks(beatProbs, minGapFrames = 14, threshold = 0.35f) // ~140ms min gap
                    val downbeats =
                        downbeatLogits?.let { logits ->
                            val probs = FloatArray(logits.size) { sigmoid(logits[it]) }
                            pickPeaks(probs, minGapFrames = 45, threshold = 0.32f)
                        }.orEmpty()
                    val intervals =
                        beats.zipWithNext { a, b -> (b - a) * (HOP_LENGTH.toFloat() / SAMPLE_RATE) }
                            .filter { it in 0.28f..1.5f }
                    val medianIbi =
                        if (intervals.isNotEmpty()) {
                            intervals.sorted()[intervals.size / 2]
                        } else {
                            0.5f
                        }
                    val bpm = (60f / medianIbi).coerceIn(60f, 195f)
                    val confidence =
                        if (beats.size >= 4) {
                            beats.map { beatProbs[it] }.average().toFloat().coerceIn(0f, 1f)
                        } else {
                            0.25f
                        }
                    BeatInferenceResult(
                        bpm = bpm,
                        beatTimesSec = beats.map { it * (HOP_LENGTH.toFloat() / SAMPLE_RATE) },
                        downbeatTimesSec = downbeats.map { it * (HOP_LENGTH.toFloat() / SAMPLE_RATE) },
                        confidence = confidence,
                    )
                }
            }
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun extract1DFloatOutput(
        value: Any?,
        expectedLen: Int,
    ): FloatArray? =
        when (value) {
            is Array<*> -> {
                val first = value.firstOrNull()
                when (first) {
                    is FloatArray -> first
                    is Array<*> -> (first.firstOrNull() as? FloatArray)
                    else -> null
                }
            }
            is FloatArray -> if (value.size >= expectedLen) value else null
            else -> null
        }

    private fun sigmoid(x: Float): Float = (1.0f / (1.0f + kotlin.math.exp(-x.coerceIn(-20f, 20f))))

    private fun pickPeaks(
        probs: FloatArray,
        minGapFrames: Int,
        threshold: Float,
    ): List<Int> {
        val peaks = mutableListOf<Int>()
        var lastPeak = -minGapFrames
        for (i in 1 until probs.size - 1) {
            val p = probs[i]
            if (p >= threshold && p >= probs[i - 1] && p >= probs[i + 1] && (i - lastPeak) >= minGapFrames) {
                peaks.add(i)
                lastPeak = i
            }
        }
        return peaks
    }

    private fun resampleLinear(
        input: FloatArray,
        srcRate: Int,
        dstRate: Int,
    ): FloatArray {
        if (srcRate <= 0 || dstRate <= 0 || input.isEmpty()) return input
        val outSize = ((input.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = FloatArray(outSize)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (i in 0 until outSize) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.size - 1)
            val next = (idx + 1).coerceIn(0, input.size - 1)
            val frac = (pos - idx).toFloat()
            out[i] = input[idx] * (1f - frac) + input[next] * frac
        }
        return out
    }

    private fun computeLogMel128(samples: FloatArray): Array<FloatArray> {
        val frameCount = ((samples.size - N_FFT) / HOP_LENGTH).coerceAtLeast(0)
        if (frameCount <= 0) return emptyArray()
        val hann = FloatArray(N_FFT) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / N_FFT)).toFloat() }
        val bins = N_FFT / 2 + 1
        val melFilters = buildMelFilterBank(SAMPLE_RATE, N_FFT, N_MELS)
        val out = Array(frameCount) { FloatArray(N_MELS) }
        val re = FloatArray(N_FFT)
        val im = FloatArray(N_FFT)
        val power = FloatArray(bins)

        for (f in 0 until frameCount) {
            val offset = f * HOP_LENGTH
            for (i in 0 until N_FFT) {
                re[i] = samples[offset + i] * hann[i]
                im[i] = 0f
            }
            fftRadix2(re, im)
            for (k in 0 until bins) {
                power[k] = re[k] * re[k] + im[k] * im[k]
            }
            for (m in 0 until N_MELS) {
                var sum = 1e-6f
                val filt = melFilters[m]
                for (k in 0 until bins) {
                    sum += filt[k] * power[k]
                }
                out[f][m] = ln(sum)
            }
        }
        return out
    }

    private fun buildMelFilterBank(
        sampleRate: Int,
        nFft: Int,
        nMels: Int,
    ): Array<FloatArray> {
        fun hzToMel(hz: Double): Double = 2595.0 * ln(1.0 + hz / 700.0) / ln(10.0)
        fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

        val fMinMel = hzToMel(30.0)
        val fMaxMel = hzToMel(sampleRate / 2.0)
        val melPoints = DoubleArray(nMels + 2) { i -> fMinMel + (fMaxMel - fMinMel) * i / (nMels + 1) }
        val bins = IntArray(nMels + 2) { i -> ((nFft + 1) * melToHz(melPoints[i]) / sampleRate).toInt().coerceIn(0, nFft / 2) }
        val numBins = nFft / 2 + 1
        val bank = Array(nMels) { FloatArray(numBins) }
        for (m in 1..nMels) {
            val left = bins[m - 1]
            val center = bins[m]
            val right = bins[m + 1]
            for (k in left until center) {
                if (center > left) bank[m - 1][k] = (k - left).toFloat() / (center - left)
            }
            for (k in center..right) {
                if (right > center) bank[m - 1][k] = (right - k).toFloat() / (right - center)
            }
        }
        return bank
    }

    private fun fftRadix2(
        re: FloatArray,
        im: FloatArray,
    ) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang).toFloat()
            val wLenIm = kotlin.math.sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                val half = len shr 1
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                    val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
