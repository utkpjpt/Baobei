package com.metrolist.android.playback.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.metrolist.shared.playback.automix.Biquad
import com.metrolist.shared.playback.automix.MusicalKey
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Elemental DJ stem mixer & beat-locked stem synthesizer.
 *
 * Splits each stereo 16-bit PCM stream into 3 clean crossover stems:
 *   - Low / Bass stem (< 175 Hz)
 *   - Mid / Vocal-Instrument stem (175 Hz .. 2.8 kHz)
 *   - High / Percussion-Air stem (> 2.8 kHz)
 *
 * During transitions, instead of bending pitch (which causes audible distortion),
 * this processor smoothly swaps individual song stems and optionally layers musical,
 * beat-locked elemental stems (punchy kick, groove snare/rim, hi-hat/shaker, or
 * harmonically tuned sub-bass bridge) locked to [bpm] and [musicalKeyRootHz].
 */
@UnstableApi
class StemMixAudioProcessor : BaseAudioProcessor() {
    enum class StemMixStyle {
        OFF,
        BEAT_BRIDGE,
        DRUM_GROOVE,
        BASS_SURGE,
        CLEAN_STEM_SWAP,
    }

    @Volatile var lowStemGain: Float = 1f
    @Volatile var midStemGain: Float = 1f
    @Volatile var highStemGain: Float = 1f
    @Volatile var stemStyle: StemMixStyle = StemMixStyle.OFF
    @Volatile var stemMixLevel: Float = 0f
    @Volatile var bpm: Float = 120f
    @Volatile var musicalKeyRootHz: Float = DEFAULT_SUB_HZ
    @Volatile var isIncomingDeck: Boolean = false

    private var currentLowGain = 1f
    private var currentMidGain = 1f
    private var currentHighGain = 1f
    private var currentStemMix = 0f

    private var lowSplitL = Biquad()
    private var lowSplitR = Biquad()
    private var lowSplitL2 = Biquad()
    private var lowSplitR2 = Biquad()
    private var highSplitL = Biquad()
    private var highSplitR = Biquad()
    private var highSplitL2 = Biquad()
    private var highSplitR2 = Biquad()

    private var beatPhase = 0.0
    private var subPhase = 0.0
    private var kickPhase = 0.0
    private var snareBodyPhase = 0.0
    private var hatHpState = 0.0
    private var hatLpState = 0.0
    private var prngState = 0x5EEDBEEF.toInt()
    private var lastSampleRate = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.sampleRate != lastSampleRate) {
            lastSampleRate = inputAudioFormat.sampleRate
            configureCrossovers(lastSampleRate)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bypass =
            stemStyle == StemMixStyle.OFF &&
                stemMixLevel <= EPSILON &&
                currentStemMix <= EPSILON &&
                lowStemGain in 0.995f..1.005f &&
                midStemGain in 0.995f..1.005f &&
                highStemGain in 0.995f..1.005f &&
                currentLowGain in 0.995f..1.005f &&
                currentMidGain in 0.995f..1.005f &&
                currentHighGain in 0.995f..1.005f

        val output = replaceOutputBuffer(remaining)
        if (bypass) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000).toDouble()
        val smoothCoeff = 1f - exp((-1.0 / (0.015 * sampleRate))).toFloat()
        val effectiveBpm = bpm.takeIf { it in 55f..210f } ?: 120f
        val beatsPerSample = effectiveBpm.toDouble() / (60.0 * sampleRate)
        val subHz = musicalKeyRootHz.takeIf { it in 36f..98f }?.toDouble() ?: DEFAULT_SUB_HZ.toDouble()
        val targetLow = lowStemGain.coerceIn(0f, 1.35f)
        val targetMid = midStemGain.coerceIn(0f, 1.25f)
        val targetHigh = highStemGain.coerceIn(0f, 1.35f)
        val targetStemMix = if (stemStyle == StemMixStyle.OFF) 0f else stemMixLevel.coerceIn(0f, 1f)
        val style = stemStyle

        val frames = remaining / 4
        for (i in 0 until frames) {
            currentLowGain += (targetLow - currentLowGain) * smoothCoeff
            currentMidGain += (targetMid - currentMidGain) * smoothCoeff
            currentHighGain += (targetHigh - currentHighGain) * smoothCoeff
            currentStemMix += (targetStemMix - currentStemMix) * smoothCoeff

            val inL = inputBuffer.short / 32768.0
            val inR = inputBuffer.short / 32768.0

            val lowL = lowSplitL2.process(lowSplitL.process(inL))
            val lowR = lowSplitR2.process(lowSplitR.process(inR))
            val highL = highSplitL2.process(highSplitL.process(inL))
            val highR = highSplitR2.process(highSplitR.process(inR))
            val midL = inL - lowL - highL
            val midR = inR - lowR - highR

            var outL = lowL * currentLowGain + midL * currentMidGain + highL * currentHighGain
            var outR = lowR * currentLowGain + midR * currentMidGain + highR * currentHighGain

            if (currentStemMix > 0.002f && style != StemMixStyle.OFF && style != StemMixStyle.CLEAN_STEM_SWAP) {
                val stem = synthesizeElementalStem(style, beatsPerSample, sampleRate, subHz)
                val level = currentStemMix.toDouble()
                outL += stem.first * level
                outR += stem.second * level
            }

            // Soft limiter keeps multi-stem summation warm and distortion-free.
            val limitedL = if (kotlin.math.abs(outL) > 0.92) tanh(outL * 0.95) else outL
            val limitedR = if (kotlin.math.abs(outR) > 0.92) tanh(outR * 0.95) else outR

            output.putShort((limitedL * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
            output.putShort((limitedR * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
        }
        output.flip()
    }

    private fun synthesizeElementalStem(
        style: StemMixStyle,
        beatsPerSample: Double,
        sampleRate: Double,
        subHz: Double,
    ): Pair<Double, Double> {
        val prevBeat = beatPhase
        beatPhase = (beatPhase + beatsPerSample) % 4.0 // 4/4 bar phase [0..4)
        val beatFrac = beatPhase % 1.0
        val beatIndex = beatPhase.toInt()
        val eighthFrac = (beatPhase * 2.0) % 1.0
        val sixteenthFrac = (beatPhase * 4.0) % 1.0

        val isDownbeatTrigger = (beatPhase < prevBeat) || (beatIndex != prevBeat.toInt())
        if (isDownbeatTrigger) {
            kickPhase = 0.0
            if (beatIndex == 1 || beatIndex == 3) {
                snareBodyPhase = 0.0
            }
        }

        val beatSeconds = beatFrac / (beatsPerSample * sampleRate).coerceAtLeast(1e-6)
        val eighthSeconds = eighthFrac / (beatsPerSample * 2.0 * sampleRate).coerceAtLeast(1e-6)
        val sixteenthSeconds = sixteenthFrac / (beatsPerSample * 4.0 * sampleRate).coerceAtLeast(1e-6)

        // 1. Tight kick transient (135 Hz -> 48 Hz exponential pitch drop)
        var kick = 0.0
        if (style == StemMixStyle.BEAT_BRIDGE || style == StemMixStyle.DRUM_GROOVE || style == StemMixStyle.BASS_SURGE) {
            val kickFreq = 48.0 + 88.0 * exp(-beatSeconds * 42.0)
            kickPhase += 2.0 * PI * kickFreq / sampleRate
            if (kickPhase > 2.0 * PI) kickPhase -= 2.0 * PI
            val kickEnv = exp(-beatSeconds * 16.5) * (1.0 - exp(-beatSeconds * 450.0))
            val kickGain =
                when (style) {
                    StemMixStyle.DRUM_GROOVE -> 0.24
                    StemMixStyle.BEAT_BRIDGE -> 0.20
                    StemMixStyle.BASS_SURGE -> 0.16
                    else -> 0.0
                }
            kick = sin(kickPhase) * kickEnv * kickGain
        }

        // 2. Crisp off-beat shaker / hi-hat pulse for rhythmic glue
        val noise = nextWhiteNoise()
        hatHpState = 0.86 * (hatHpState + noise - hatLpState)
        hatLpState = noise
        val crispNoise = hatHpState
        var shakerL = 0.0
        var shakerR = 0.0
        if (style == StemMixStyle.BEAT_BRIDGE || style == StemMixStyle.DRUM_GROOVE) {
            // Accent the off-beat 8th + subtle 16th ghost groove
            val offBeatWeight = if ((beatFrac >= 0.45 && beatFrac <= 0.85)) 1.0 else 0.42
            val hatEnv = exp(-sixteenthSeconds * 48.0) * offBeatWeight
            val hatGain = if (style == StemMixStyle.DRUM_GROOVE) 0.085 else 0.065
            val panOffset = if (isIncomingDeck) 0.14 else -0.14
            shakerL = crispNoise * hatEnv * hatGain * (1.0 - panOffset)
            shakerR = crispNoise * hatEnv * hatGain * (1.0 + panOffset)
        }

        // 3. Clap / rimshot backbeat on beats 2 & 4
        var snare = 0.0
        if ((style == StemMixStyle.DRUM_GROOVE || style == StemMixStyle.BEAT_BRIDGE) && (beatIndex == 1 || beatIndex == 3)) {
            snareBodyPhase += 2.0 * PI * 192.0 / sampleRate
            if (snareBodyPhase > 2.0 * PI) snareBodyPhase -= 2.0 * PI
            val snareEnv = exp(-beatSeconds * 26.0)
            val snap = sin(snareBodyPhase) * 0.45 + crispNoise * 0.55
            val snareGain = if (style == StemMixStyle.DRUM_GROOVE) 0.14 else 0.09
            snare = snap * snareEnv * snareGain
        }

        // 4. Harmonic key-locked sub-bass stem (ducks under kick for clean punch)
        var subBass = 0.0
        if (style == StemMixStyle.BASS_SURGE || style == StemMixStyle.BEAT_BRIDGE) {
            subPhase += 2.0 * PI * subHz / sampleRate
            if (subPhase > 2.0 * PI) subPhase -= 2.0 * PI
            val kickDuck = 1.0 - 0.65 * exp(-beatSeconds * 18.0)
            val pulseEnv = 0.45 + 0.55 * exp(-eighthSeconds * 5.2)
            val fundamental = sin(subPhase)
            val warmSecond = sin(subPhase * 2.0) * 0.18
            val bassGain = if (style == StemMixStyle.BASS_SURGE) 0.22 else 0.12
            subBass = (fundamental + warmSecond) * kickDuck * pulseEnv * bassGain
        }

        val center = kick + snare + subBass
        return (center + shakerL) to (center + shakerR)
    }

    private fun nextWhiteNoise(): Double {
        // Xorshift32
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        prngState = x
        return (x.toDouble() / Int.MAX_VALUE.toDouble())
    }

    private fun configureCrossovers(sampleRate: Int) {
        lowSplitL.setLowPass(sampleRate, LOW_CROSSOVER_HZ, 0.707)
        lowSplitR.setLowPass(sampleRate, LOW_CROSSOVER_HZ, 0.707)
        lowSplitL2.setLowPass(sampleRate, LOW_CROSSOVER_HZ, 0.707)
        lowSplitR2.setLowPass(sampleRate, LOW_CROSSOVER_HZ, 0.707)
        highSplitL.setHighPass(sampleRate, HIGH_CROSSOVER_HZ, 0.707)
        highSplitR.setHighPass(sampleRate, HIGH_CROSSOVER_HZ, 0.707)
        highSplitL2.setHighPass(sampleRate, HIGH_CROSSOVER_HZ, 0.707)
        highSplitR2.setHighPass(sampleRate, HIGH_CROSSOVER_HZ, 0.707)
    }

    fun resetToClean(incomingDeck: Boolean = isIncomingDeck) {
        isIncomingDeck = incomingDeck
        lowStemGain = 1f
        midStemGain = 1f
        highStemGain = 1f
        stemStyle = StemMixStyle.OFF
        stemMixLevel = 0f
    }

    fun syncPhaseFrom(other: StemMixAudioProcessor) {
        beatPhase = other.beatPhase
        subPhase = other.subPhase
    }

    override fun onFlush() {
        lowSplitL.reset()
        lowSplitR.reset()
        lowSplitL2.reset()
        lowSplitR2.reset()
        highSplitL.reset()
        highSplitR.reset()
        highSplitL2.reset()
        highSplitR2.reset()
        currentLowGain = lowStemGain
        currentMidGain = midStemGain
        currentHighGain = highStemGain
        currentStemMix = if (stemStyle == StemMixStyle.OFF) 0f else stemMixLevel
    }

    override fun onReset() {
        onFlush()
        resetToClean()
        beatPhase = 0.0
        subPhase = 0.0
        kickPhase = 0.0
        snareBodyPhase = 0.0
        hatHpState = 0.0
        hatLpState = 0.0
        lastSampleRate = 0
    }

    companion object {
        private const val LOW_CROSSOVER_HZ = 175f
        private const val HIGH_CROSSOVER_HZ = 2_800f
        private const val DEFAULT_SUB_HZ = 55f // A1
        private const val EPSILON = 0.002f

        /** Maps detected [MusicalKey] to a clean sub-bass root frequency in 41..82 Hz (E1..E2). */
        fun subBassRootHz(key: MusicalKey?): Float {
            if (key == null || key.pitchClass !in 0..11) return DEFAULT_SUB_HZ
            // Base E1 (pitchClass 4 = 41.20 Hz) .. D#2 (pitchClass 3 = 77.78 Hz)
            val semitonesAboveC1 = key.pitchClass
            val c1Hz = 32.703
            val raw = c1Hz * 2.0.pow(semitonesAboveC1 / 12.0)
            return (if (raw < 41.0) raw * 2.0 else raw).toFloat().coerceIn(41f, 82.5f)
        }
    }
}
