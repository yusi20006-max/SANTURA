package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Phase 2-C Automated Verification: Onset Detection Subsystem (Scenarios 1–10 + Edge Cases + Benchmarks).
 *
 * Pure JVM deterministic tests using synthetic PCM-16 waveforms — zero musical/Santur assumptions.
 */
class OnsetDetectorTest {

    private val sampleRate = 44100
    private val frameSize = 1024 // ~23.22 ms per frame

    private fun msToSamples(ms: Double): Int = ((ms / 1000.0) * sampleRate).roundToInt()

    // Scenario 1: Silence followed by abrupt attack -> onset detected accurately
    @Test
    fun `scenario 01 - silence followed by abrupt attack detects onset accurately`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val silenceSamples = msToSamples(250.0)
        val expectedOnsetMs = 1000L + 250L
        val attackTone = SyntheticSignalGenerator.percussiveDecayTone(
            frequencyHz = 440.0,
            sampleRateHz = sampleRate,
            durationMs = 350.0,
            peakAmplitude = 0.65
        )
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(silenceSamples),
            attackTone
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize, startTimestampMs = 1000L)
        val results = frames.map { detector.processFrame(it) }
        val onsets = results.filter { it.isOnset }

        assertEquals("Expected exactly 1 onset for single abrupt attack", 1, onsets.size)
        val onset = onsets.first()
        assertEquals(OnsetType.INITIAL_ATTACK, onset.onsetType)
        assertEquals(OnsetDetectionStatus.ONSET_DETECTED, onset.status)
        assertNotNull(onset.onsetTimestampMs)
        val timingErrorMs = abs(onset.onsetTimestampMs!! - expectedOnsetMs)
        assertTrue("Onset timing error ($timingErrorMs ms) should be <= 30 ms", timingErrorMs <= 30L)
        assertTrue("Onset strength should be strong (> 0.3)", onset.onsetStrength > 0.3f)
    }

    // Scenario 2: Silence followed by soft / low-amplitude attack -> detected reliably above adaptive noise floor
    @Test
    fun `scenario 02 - silence followed by soft low-amplitude attack is detected reliably`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(250.0)),
            SyntheticSignalGenerator.percussiveDecayTone(
                frequencyHz = 330.0,
                sampleRateHz = sampleRate,
                durationMs = 350.0,
                peakAmplitude = 0.045 // ~ -30 dBFS soft attack
            )
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize, startTimestampMs = 1000L)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertEquals("Soft attack should still trigger exactly 1 onset", 1, onsets.size)
        assertEquals(OnsetType.INITIAL_ATTACK, onsets.first().onsetType)
        assertTrue(onsets.first().isReliable)
    }

    // Scenario 3: Continuous silence -> zero onsets
    @Test
    fun `scenario 03 - continuous silence produces zero onsets`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val frames = SyntheticSignalGenerator.sliceIntoFrames(
            SyntheticSignalGenerator.silence(msToSamples(1000.0)),
            sampleRate,
            frameSize
        )
        val results = frames.map { detector.processFrame(it) }
        assertTrue("Continuous silence must never produce any onset", results.none { it.isOnset })
        assertTrue("Continuous silence must keep isSignalActive == false", results.none { it.isSignalActive })
    }

    // Scenario 4: Steady broadband background white noise -> zero false onsets
    @Test
    fun `scenario 04 - steady broadband white noise produces zero false onsets`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val noiseStream = SyntheticSignalGenerator.whiteNoise(
            sampleCount = msToSamples(1200.0),
            rmsAmplitude = 0.08,
            seed = 20260304L
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(noiseStream, sampleRate, frameSize)
        val results = frames.map { detector.processFrame(it) }
        val onsets = results.filter { it.isOnset }

        assertEquals("Steady white noise must produce zero false onsets", 0, onsets.size)
        assertTrue(
            "White noise frames should be classified as REJECTED_NOISE",
            results.any { it.status == OnsetDetectionStatus.REJECTED_NOISE }
        )
    }

    // Scenario 5: Isolated transient impulse spike -> rejected (REJECTED_SPIKE, no onset)
    @Test
    fun `scenario 05 - isolated impulse spike in silence is rejected without false onset`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            SyntheticSignalGenerator.isolatedImpulseSpike(sampleCount = frameSize, spikeIndex = 512, spikeWidthSamples = 2, spikeAmplitude = 0.90),
            SyntheticSignalGenerator.silence(msToSamples(200.0))
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize)
        val results = frames.map { detector.processFrame(it) }

        assertTrue("Isolated impulse spike must NOT trigger an onset", results.none { it.isOnset })
        assertTrue(
            "Impulse spike frame must report REJECTED_SPIKE",
            results.any { it.status == OnsetDetectionStatus.REJECTED_SPIKE }
        )
    }

    // Scenario 6: Multiple distinct attacks separated by clear silence -> exact onset count
    @Test
    fun `scenario 06 - three distinct attacks separated by silence produce exact onset count`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val gap = SyntheticSignalGenerator.silence(msToSamples(220.0))
        val attack1 = SyntheticSignalGenerator.percussiveDecayTone(293.66, sampleRate, 240.0, peakAmplitude = 0.65)
        val attack2 = SyntheticSignalGenerator.percussiveDecayTone(392.00, sampleRate, 240.0, peakAmplitude = 0.60)
        val attack3 = SyntheticSignalGenerator.percussiveDecayTone(523.25, sampleRate, 240.0, peakAmplitude = 0.68)

        val stream = SyntheticSignalGenerator.concat(gap, attack1, gap, attack2, gap, attack3, gap)
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize, startTimestampMs = 1000L)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertEquals("Expected exactly 3 distinct onsets", 3, onsets.size)
        val expectedMs = listOf(1220L, 1680L, 2140L)
        val errorsMs = onsets.zip(expectedMs).map { (res, exp) -> abs(res.onsetTimestampMs!! - exp) }
        errorsMs.forEach { err ->
            assertTrue("Each onset timing error ($err ms) must be <= 35 ms", err <= 35L)
        }
    }

    // Scenario 7: Rapid consecutive attacks during decaying resonance -> detects re-attack onsets cleanly
    @Test
    fun `scenario 07 - rapid consecutive attacks during decaying resonance detect re-attacks`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val leadSilence = msToSamples(180.0)
        val attack1 = SyntheticSignalGenerator.percussiveDecayTone(
            frequencyHz = 330.0,
            sampleRateHz = sampleRate,
            durationMs = 550.0,
            peakAmplitude = 0.70,
            decayTimeConstantMs = 140.0
        )
        val attack2 = SyntheticSignalGenerator.percussiveDecayTone(
            frequencyHz = 440.0,
            sampleRateHz = sampleRate,
            durationMs = 500.0,
            peakAmplitude = 0.72,
            decayTimeConstantMs = 140.0
        )
        val attack3 = SyntheticSignalGenerator.percussiveDecayTone(
            frequencyHz = 554.37,
            sampleRateHz = sampleRate,
            durationMs = 450.0,
            peakAmplitude = 0.72,
            decayTimeConstantMs = 140.0
        )

        var mixed = SyntheticSignalGenerator.concat(SyntheticSignalGenerator.silence(leadSilence), attack1)
        // Re-attack 2 at +200ms while attack 1 resonance is still active
        mixed = SyntheticSignalGenerator.mixAtOffset(mixed, attack2, leadSilence + msToSamples(200.0))
        // Re-attack 3 at +400ms while attack 2 resonance is still active
        mixed = SyntheticSignalGenerator.mixAtOffset(mixed, attack3, leadSilence + msToSamples(400.0))
        mixed = SyntheticSignalGenerator.concat(mixed, SyntheticSignalGenerator.silence(msToSamples(200.0)))

        val frames = SyntheticSignalGenerator.sliceIntoFrames(mixed, sampleRate, frameSize, startTimestampMs = 1000L)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertEquals("Expected 3 onsets (1 initial + 2 re-attacks)", 3, onsets.size)
        assertEquals(OnsetType.INITIAL_ATTACK, onsets[0].onsetType)
        assertEquals(OnsetType.RE_ATTACK, onsets[1].onsetType)
        assertEquals(OnsetType.RE_ATTACK, onsets[2].onsetType)
    }

    // Scenario 8: Gradual fade-in ramp -> at most 1 entry onset, no false repeated re-attacks during smooth swell
    @Test
    fun `scenario 08 - gradual fade-in does not trigger repeated false re-attacks`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val fadeDurationMs = 900.0
        val fadeSamples = msToSamples(fadeDurationMs)
        val fadeWave = SyntheticSignalGenerator.envelopedTone(
            frequencyHz = 440.0,
            sampleRateHz = sampleRate,
            sampleCount = fadeSamples,
            harmonicWeights = listOf(1.0, 0.25)
        ) { idx, _ ->
            val progress = idx.toDouble() / fadeSamples.toDouble()
            0.002 + 0.55 * progress * progress // smooth quadratic ramp
        }
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            fadeWave
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertTrue("Gradual fade-in must trigger at most 1 initial entry onset, got ${onsets.size}", onsets.size <= 1)
        assertTrue("Gradual fade-in must NEVER trigger RE_ATTACK", onsets.none { it.onsetType == OnsetType.RE_ATTACK })
    }

    // Scenario 9: Amplitude modulation (tremolo +-20% on sustained tone) -> only initial onset, zero false re-onsets
    @Test
    fun `scenario 09 - sustained tone with amplitude modulation does not trigger false re-onsets`() {
        val detector = HybridSpectralEnergyOnsetDetector()
        val durMs = 1000.0
        val count = msToSamples(durMs)
        val tremoloWave = SyntheticSignalGenerator.envelopedTone(
            frequencyHz = 440.0,
            sampleRateHz = sampleRate,
            sampleCount = count,
            harmonicWeights = listOf(1.0, 0.3, 0.1)
        ) { _, t ->
            0.45 * (1.0 + 0.20 * sin(2.0 * PI * 4.5 * t)) // +-20% 4.5 Hz tremolo
        }
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            tremoloWave
        )
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertEquals("Sustained tone with tremolo should trigger only the single initial onset", 1, onsets.size)
        assertEquals(OnsetType.INITIAL_ATTACK, onsets.first().onsetType)
    }

    // Scenario 10: Refractory period (minInterOnsetIntervalMs) prevents double-triggering on closely spaced transients
    @Test
    fun `scenario 10 - refractory period prevents double triggering within minInterOnsetIntervalMs`() {
        val config = OnsetDetectorConfig(minInterOnsetIntervalMs = 100.0)
        val detector = HybridSpectralEnergyOnsetDetector(config = config)

        val lead = msToSamples(180.0)
        val first = SyntheticSignalGenerator.percussiveDecayTone(440.0, sampleRate, 260.0, peakAmplitude = 0.65)
        val secondTooClose = SyntheticSignalGenerator.percussiveDecayTone(660.0, sampleRate, 220.0, peakAmplitude = 0.78)
        val thirdAfterRefractory = SyntheticSignalGenerator.percussiveDecayTone(523.25, sampleRate, 220.0, peakAmplitude = 0.78)

        var stream = SyntheticSignalGenerator.concat(SyntheticSignalGenerator.silence(lead), first)
        // Only 45 ms after first (< 100 ms refractory window) -> must be suppressed
        stream = SyntheticSignalGenerator.mixAtOffset(stream, secondTooClose, lead + msToSamples(45.0))
        // 190 ms after first (> 100 ms refractory window) -> must be accepted
        stream = SyntheticSignalGenerator.mixAtOffset(stream, thirdAfterRefractory, lead + msToSamples(190.0))

        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize, startTimestampMs = 1000L)
        val onsets = frames.map { detector.processFrame(it) }.filter { it.isOnset }

        assertEquals("Refractory window must suppress the 45ms bounce while detecting the 190ms attack", 2, onsets.size)
        val gapMs = onsets[1].onsetTimestampMs!! - onsets[0].onsetTimestampMs!!
        assertTrue("Detected inter-onset interval ($gapMs ms) must respect refractory window", gapMs >= 95L)
    }

    // Edge cases: Severe clipping, invalid inputs, and processing latency benchmark
    @Test
    fun `severely clipped and invalid inputs are flagged safely and onset processing stays real-time fast`() {
        val detector = HybridSpectralEnergyOnsetDetector()

        // Invalid inputs
        val badRate = detector.processSamples(ShortArray(1024), sampleRateHz = 0, timestampMs = 1000L)
        assertEquals(OnsetDetectionStatus.INVALID_INPUT, badRate.status)
        assertFalse(badRate.isOnset)
        assertNull(badRate.onsetTimestampMs)

        val tooShort = detector.processSamples(ShortArray(16), sampleRateHz = sampleRate, timestampMs = 1000L)
        assertEquals(OnsetDetectionStatus.INVALID_INPUT, tooShort.status)
        assertFalse(tooShort.isOnset)

        // Severely clipped frame -> UNRELIABLE_CLIPPING
        val clipped = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 2.5)
        val clippedRes = detector.processSamples(clipped, sampleRate, timestampMs = 2000L)
        assertEquals(OnsetDetectionStatus.UNRELIABLE_CLIPPING, clippedRes.status)
        assertTrue(clippedRes.clippingDetected)
        assertFalse(clippedRes.isReliable)
        assertFalse(clippedRes.isOnset)

        // Reset + latency benchmark over 200 frames
        detector.reset()
        val benchStream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            SyntheticSignalGenerator.percussiveDecayTone(440.0, sampleRate, 4600.0, peakAmplitude = 0.65)
        )
        val benchFrames = SyntheticSignalGenerator.sliceIntoFrames(benchStream, sampleRate, frameSize).take(200)
        // Warmup
        repeat(10) { detector.processFrame(benchFrames[it]) }
        detector.reset()

        val durationsMicros = benchFrames.map { detector.processFrame(it).processingDurationMicros }
        val avgMicros = durationsMicros.average()
        val maxMicros = durationsMicros.maxOrNull() ?: 0L
        println("BENCHMARK_ONSET: frames=${benchFrames.size} avg_us=${"%.1f".format(java.util.Locale.US, avgMicros)} max_us=$maxMicros")
        assertTrue("Average onset detection frame latency ($avgMicros us) should stay well under 10 ms", avgMicros < 10_000.0)
    }
}
