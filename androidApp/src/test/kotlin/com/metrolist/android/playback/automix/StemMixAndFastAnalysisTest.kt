package com.metrolist.android.playback.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.metrolist.shared.playback.automix.AutoMixAnalysis
import com.metrolist.shared.playback.automix.BeatGrid
import com.metrolist.shared.playback.automix.BeatTracker
import com.metrolist.shared.playback.automix.DjMixTier
import com.metrolist.shared.playback.automix.MusicalKey
import com.metrolist.shared.playback.automix.TransitionSelector
import com.metrolist.shared.playback.automix.TransitionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class StemMixAndFastAnalysisTest {
    @Test
    fun beatTrackerReachesPreliminaryReadyBySevenSecondsAndCompletesByFourteenSeconds() {
        val sampleRate = 44_100
        val tracker = BeatTracker(sampleRate)
        tracker.beginAt(0L)
        val beatIntervalSamples = sampleRate / 2 // 120 BPM

        // 7 seconds should reach preliminary grid
        for (i in 0 until sampleRate * 7) {
            val posInBeat = i % beatIntervalSamples
            val t = posInBeat.toDouble() / sampleRate
            tracker.accept((exp(-t * 32.0) * sin(2.0 * PI * 68.0 * t)).toFloat())
        }
        assertTrue("Expected preliminary beat grid by 7s", tracker.isPreliminaryReady)
        val prelim = tracker.estimate()
        assertTrue("Expected preliminary BPM near 120, got ${prelim.bpm}", prelim.bpm in 115f..125f)

        // Continue up to 14s total -> analysis should be complete (no longer waiting 25s+)
        for (i in sampleRate * 7 until sampleRate * 14) {
            val posInBeat = i % beatIntervalSamples
            val t = posInBeat.toDouble() / sampleRate
            tracker.accept((exp(-t * 32.0) * sin(2.0 * PI * 68.0 * t)).toFloat())
        }
        assertTrue("Expected fast completion by 14s", tracker.isAnalysisComplete)
    }

    @Test
    fun transitionSelectorUsesStemBeatStylesAndExcludesPitchDistortion() {
        val gridA = BeatGrid(bpm = 126f, anchorBeatMs = 100f, confidence = 0.85f)
        val gridB = BeatGrid(bpm = 128f, anchorBeatMs = 120f, confidence = 0.85f)
        val profile = ByteArray(40) { 205.toByte() }
        val analysisA = AutoMixAnalysis(gridA, MusicalKey(0, false, 0.8f), profile, profile)
        val analysisB = AutoMixAnalysis(gridB, MusicalKey(7, false, 0.8f), profile, profile)

        val picked =
            (0L until 8L).map { idx ->
                TransitionSelector.selectBeatAdaptive(
                    tier = DjMixTier.FULL_DJ,
                    outgoing = analysisA,
                    incoming = analysisB,
                    creativeEnabled = true,
                    transitionIndex = idx,
                )
            }

        assertTrue(
            picked.any {
                it == TransitionStyle.STEM_BEAT_BRIDGE ||
                    it == TransitionStyle.STEM_DRUM_GROOVE ||
                    it == TransitionStyle.STEM_BASS_SURGE
            },
        )
        assertFalse(TransitionStyle.entries.any { it.name == "PITCH_BLEND" || it.name == "TAPE_STOP" })
    }

    @Test
    fun stemMixAudioProcessorInjectsElementalBeatsAndStaysBounded() {
        val processor = StemMixAudioProcessor()
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()

        processor.stemStyle = StemMixAudioProcessor.StemMixStyle.BEAT_BRIDGE
        processor.stemMixLevel = 0.85f
        processor.bpm = 124f
        processor.musicalKeyRootHz = StemMixAudioProcessor.rootFrequencyForKey(MusicalKey(4, false, 0.9f))
        processor.lowStemGain = 1.0f
        processor.midStemGain = 0.8f
        processor.highStemGain = 1.0f

        // Feed 0.5s of quiet stereo PCM so any output energy comes purely from synthesized elemental stems
        val frames = 22_050
        val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames * 2) { input.putShort(0) }
        input.flip()

        processor.queueInput(input)
        val out = processor.getOutput().order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(frames * 4, out.remaining())

        var nonZeroCount = 0
        var maxSample = 0
        while (out.remaining() >= 2) {
            val sample = out.getShort().toInt()
            if (sample != 0) nonZeroCount++
            val mag = abs(sample)
            if (mag > maxSample) maxSample = mag
        }
        assertTrue("Expected synthesized stem audio samples, got $nonZeroCount", nonZeroCount > 1000)
        assertTrue("Expected bounded 16-bit PCM output, max=$maxSample", maxSample in 100..32_767)
    }
}
