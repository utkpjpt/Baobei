package com.metrolist.android.playback.automix

import com.metrolist.shared.playback.automix.AutoMixAnalysis
import com.metrolist.shared.playback.automix.BeatGrid
import com.metrolist.shared.playback.automix.BeatTracker
import com.metrolist.shared.playback.automix.DjMixPlanner
import com.metrolist.shared.playback.automix.DjMixTier
import com.metrolist.shared.playback.automix.EnergyProfile
import com.metrolist.shared.playback.automix.KeyDetector
import com.metrolist.shared.playback.automix.MusicalKey
import com.metrolist.shared.playback.automix.TransitionSelector
import com.metrolist.shared.playback.automix.TransitionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class AutoMixEngineComponentsTest {
    @Test
    fun beatTrackerDetects120BpmAndProfilesFromKickTrain() {
        val sampleRate = 44_100
        val tracker = BeatTracker(sampleRate)
        tracker.beginAt(0L)
        val totalSamples = sampleRate * 26 // 26 seconds -> > 2500 frames
        val beatIntervalSamples = sampleRate / 2 // 120 BPM = 2 beats/sec
        for (i in 0 until totalSamples) {
            val posInBeat = i % beatIntervalSamples
            val t = posInBeat.toDouble() / sampleRate
            // Crisp kick-like transient + sub decay
            val kick = exp(-t * 32.0) * sin(2.0 * PI * 68.0 * t)
            tracker.accept(kick.toFloat())
        }
        assertTrue(tracker.isAnalysisComplete)
        val grid = tracker.estimate()
        assertTrue("Expected BPM near 120, got ${grid.bpm}", grid.bpm in 118.0f..122.0f)
        assertTrue("Expected positive confidence, got ${grid.confidence}", grid.confidence > 0.2f)
        assertTrue(tracker.energyProfile().isNotEmpty())
        assertTrue(tracker.lowEnergyProfile().isNotEmpty())
    }

    @Test
    fun keyDetectorIdentifiesCMajorHarmonicTriad() {
        val sampleRate = 44_100
        val detector = KeyDetector(sampleRate)
        // C4 (261.63 Hz), E4 (329.63 Hz), G4 (392.00 Hz)
        val totalSamples = sampleRate * 12
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val s = 0.4 * sin(2.0 * PI * 261.63 * t) + 0.3 * sin(2.0 * PI * 329.63 * t) + 0.3 * sin(2.0 * PI * 392.00 * t)
            detector.accept(s.toFloat())
        }
        assertTrue(detector.hasEnoughData)
        val key = detector.estimate()
        assertTrue("Expected confident key, got $key", key.confidence >= MusicalKey.MIN_USABLE_CONFIDENCE)
        assertEquals(0, key.pitchClass) // C
        assertEquals(false, key.isMinor)
    }

    @Test
    fun plannerSupportsOctaveFoldingAndSemitoneMatching() {
        val outgoing = BeatGrid(bpm = 128f, anchorBeatMs = 200f, confidence = 0.85f)
        val incomingHalfTime = BeatGrid(bpm = 65f, anchorBeatMs = 150f, confidence = 0.80f) // folded -> 130 BPM
        val outKey = MusicalKey(pitchClass = 0, isMinor = false, confidence = 0.8f) // 8B
        val inKeyShifted = MusicalKey(pitchClass = 11, isMinor = false, confidence = 0.8f) // 1B (+1 st -> 8B)

        val plan = DjMixPlanner.plan(outgoing, incomingHalfTime, outKey, inKeyShifted)
        assertEquals(DjMixTier.FULL_DJ, plan.tier)
        assertTrue(plan.incomingSpeedAdjustment in 0.96f..1.02f)
        assertEquals(1, plan.incomingPitchShiftSemitones)
    }

    @Test
    fun transitionSelectorPicksHighBeatCreativeStylesWithoutImmediateRepeat() {
        val gridA = BeatGrid(bpm = 132f, anchorBeatMs = 100f, confidence = 0.8f)
        val gridB = BeatGrid(bpm = 130f, anchorBeatMs = 120f, confidence = 0.8f)
        val profile = ByteArray(40) { 210.toByte() }
        val analysisA = AutoMixAnalysis(gridA, null, profile, profile)
        val analysisB = AutoMixAnalysis(gridB, null, profile, profile)

        val first =
            TransitionSelector.selectBeatAdaptive(
                tier = DjMixTier.FULL_DJ,
                outgoing = analysisA,
                incoming = analysisB,
                creativeEnabled = true,
                transitionIndex = 0L,
            )
        val second =
            TransitionSelector.selectBeatAdaptive(
                tier = DjMixTier.FULL_DJ,
                outgoing = analysisA,
                incoming = analysisB,
                creativeEnabled = true,
                recentStyles = listOf(first),
                transitionIndex = 0L,
            )
        assertNotEquals(TransitionStyle.TRANSPARENT, first)
        assertNotEquals(first, second)
    }

    @Test
    fun energyProfileDetectsOutroDrop() {
        val profile =
            ByteArray(40) { sec ->
                when {
                    sec < 28 -> 220.toByte()
                    else -> 40.toByte()
                }
            }
        assertTrue(EnergyProfile.isUsable(profile))
        assertTrue(EnergyProfile.coversOutro(profile, 40_000L))
        val drop = EnergyProfile.outroDropSecond(profile)
        assertTrue("Expected drop near 26-34s, got $drop", drop in 26..34)
    }
}
