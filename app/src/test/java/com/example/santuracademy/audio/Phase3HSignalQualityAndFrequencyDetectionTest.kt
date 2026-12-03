package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Phase 3-H Test Suites A & B:
 * - A. Layer 1 Signal Quality Analysis (SILENT, TOO_QUIET, USABLE, NOISY, CLIPPING, UNSTABLE, SNR reliability, boundaries)
 * - B. Layer 2 Synthetic Frequency Detection (pure sine, harmonic-rich with weak fundamental, noise-contaminated,
 *      low amplitude, clipped, frequency sweep, multi-frequency ambiguity, silence, short transient burst, unstable,
 *      plus deterministic frame latency benchmark).
 */
class Phase3HSignalQualityAndFrequencyDetectionTest {

    private val sampleRate = 44100
    private val frameSize = 2048

    // =========================================================================
    // A. Signal Quality Tests
    // =========================================================================

    @Test
    fun `A1 silence produces SILENT status, zero amplitude, unreliable SNR, and isUsable false`() {
        val analyzer = SignalQualityAnalyzer()
        val silence = SyntheticSignalGenerator.silence(frameSize)
        val snap = analyzer.analyzeSamples(silence)

        assertEquals(SignalQualityStatus.SILENT, snap.status)
        assertTrue(snap.silenceDetected)
        assertFalse(snap.isUsable)
        assertFalse(snap.clippingDetected)
        assertFalse(snap.isSnrReliable)
        assertNull(snap.snrDb)
        assertEquals(0f, snap.rmsAmplitude, 1e-6f)
        assertEquals(0f, snap.peakAmplitude, 1e-6f)
    }

    @Test
    fun `A2 low amplitude signal produces TOO_QUIET status and isUsable false`() {
        val analyzer = SignalQualityAnalyzer()
        // Amplitude 0.004 -> RMS ~ -51 dBFS (between silence -60 dBFS and tooQuiet -44 dBFS)
        val quietTone = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.004)
        val freqAnalyzer = YinFrequencyAnalyzer()
        val freq = freqAnalyzer.analyzeSamples(quietTone, sampleRate)

        val snap = analyzer.analyzeSamples(quietTone, frequencyResult = freq)
        assertEquals(SignalQualityStatus.TOO_QUIET, snap.status)
        assertFalse(snap.isUsable)
        assertFalse(snap.silenceDetected)
        assertFalse(snap.clippingDetected)
        val rmsDbfs = requireNotNull(snap.rmsDbfs)
        assertTrue(rmsDbfs <= analyzer.config.tooQuietRmsDbfsThreshold)
        assertTrue(rmsDbfs > analyzer.config.silenceRmsDbfsThreshold)
    }

    @Test
    fun `A3 clean normal signal after baseline produces USABLE status and reliable positive SNR`() {
        val analyzer = SignalQualityAnalyzer()
        val freqAnalyzer = YinFrequencyAnalyzer()

        // Establish quiet noise floor baseline first
        val quietAmbient = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.002, seed = 101L)
        repeat(4) {
            analyzer.analyzeSamples(quietAmbient)
        }

        // Now present normal clean 440 Hz tone
        val tone = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.45)
        val freq = freqAnalyzer.analyzeSamples(tone, sampleRate)
        var lastSnap = analyzer.analyzeSamples(tone, frequencyResult = freq)
        repeat(3) {
            lastSnap = analyzer.analyzeSamples(tone, frequencyResult = freq)
        }

        assertEquals(SignalQualityStatus.USABLE, lastSnap.status)
        assertTrue(lastSnap.isUsable)
        assertTrue(lastSnap.isFrequencyReliable)
        assertTrue(lastSnap.isSnrReliable)
        assertNotNull(lastSnap.snrDb)
        assertTrue("Expected positive SNR > 20 dB, got ${lastSnap.snrDb}", lastSnap.snrDb!! > 20f)
        assertTrue("Expected high signal stability, got ${lastSnap.signalStability}", lastSnap.signalStability >= 0.70f)
        assertFalse(lastSnap.clippingDetected)
        assertFalse(lastSnap.silenceDetected)
    }

    @Test
    fun `A4 broadband noise produces NOISY status and isUsable false`() {
        val analyzer = SignalQualityAnalyzer()
        val freqAnalyzer = YinFrequencyAnalyzer()
        val loudNoise = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.25, seed = 303L)
        val freq = freqAnalyzer.analyzeSamples(loudNoise, sampleRate)

        var snap = analyzer.analyzeSamples(loudNoise, frequencyResult = freq)
        repeat(4) {
            snap = analyzer.analyzeSamples(loudNoise, frequencyResult = freq)
        }

        assertEquals(SignalQualityStatus.NOISY, snap.status)
        assertFalse(snap.isUsable)
        assertFalse(snap.isFrequencyReliable)
    }

    @Test
    fun `A5 clipped signal produces CLIPPING status, clippingDetected true, and suppresses unreliable SNR`() {
        val analyzer = SignalQualityAnalyzer()
        val clipped = ShortArray(frameSize) { i ->
            if ((i / 16) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE
        }
        val snap = analyzer.analyzeSamples(clipped)

        assertEquals(SignalQualityStatus.CLIPPING, snap.status)
        assertTrue(snap.clippingDetected)
        assertTrue(snap.clippedSampleCount > 0)
        assertFalse(snap.isUsable)
        assertFalse(snap.isSnrReliable)
        assertNull("SNR must not be fabricated during clipping", snap.snrDb)
    }

    @Test
    fun `A6 strongly fluctuating alternating signal levels produce UNSTABLE status`() {
        val analyzer = SignalQualityAnalyzer()
        val soft = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.02)   // ~ -37 dBFS
        val loud = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.75)   // ~ -5.5 dBFS

        var snap = analyzer.analyzeSamples(soft)
        snap = analyzer.analyzeSamples(loud)
        snap = analyzer.analyzeSamples(soft)
        snap = analyzer.analyzeSamples(loud)

        assertEquals(SignalQualityStatus.UNSTABLE, snap.status)
        assertFalse(snap.isUsable)
        assertTrue("Expected low stability on wild alternating amplitude, got ${snap.signalStability}", snap.signalStability < analyzer.config.minSignalStabilityForUsable)
    }

    @Test
    fun `A7 SNR is null on first frame before baseline and custom config thresholds are respected`() {
        val customConfig = SignalQualityConfig(
            tooQuietRmsDbfsThreshold = -30.0f,
            minFramesForSnr = 3
        )
        val analyzer = SignalQualityAnalyzer(customConfig)
        val tone = SyntheticSignalGenerator.sineWave(330.0, sampleRate, frameSize, amplitude = 0.025) // ~ -35 dBFS

        val first = analyzer.analyzeSamples(tone)
        assertFalse("SNR must be unreliable on frame 1 when minFramesForSnr=3", first.isSnrReliable)
        assertNull(first.snrDb)
        assertEquals(
            "Custom tooQuiet threshold (-30 dBFS) must classify -35 dBFS tone as TOO_QUIET",
            SignalQualityStatus.TOO_QUIET,
            first.status
        )

        analyzer.reset()
        assertEquals(0, analyzer.currentSnapshot().analyzedFrameCount)
        assertEquals(SignalQualityStatus.SILENT, analyzer.currentSnapshot().status)
    }

    // =========================================================================
    // B. Synthetic Frequency Detection Tests (Layer 2 YinFrequencyAnalyzer)
    // =========================================================================

    @Test
    fun `B1 pure sine waves across Santur-relevant range detect fundamental within 1_5 Hz and 6 cents`() {
        val analyzer = YinFrequencyAnalyzer()
        val testFrequencies = listOf(146.83, 220.0, 293.66, 440.0, 587.33, 880.0)

        for (targetHz in testFrequencies) {
            val samples = SyntheticSignalGenerator.sineWave(targetHz, sampleRate, frameSize, amplitude = 0.50)
            val result = analyzer.analyzeSamples(samples, sampleRate)

            assertTrue("Expected valid frequency for $targetHz Hz, got ${result.status}", result.isValid)
            assertEquals(FrequencyAnalysisStatus.VALID, result.status)
            assertNotNull(result.estimatedFrequencyHz)
            val measured = result.estimatedFrequencyHz!!
            val absErrorHz = abs(measured - targetHz)
            val centsError = abs(1200.0 * (ln(measured / targetHz) / ln(2.0)))

            assertTrue(
                "Target $targetHz Hz measured $measured Hz (error=$absErrorHz Hz, $centsError cents)",
                absErrorHz <= 1.5 && centsError <= 6.0
            )
            assertTrue("Expected high confidence for pure sine $targetHz Hz, got ${result.confidence}", result.confidence >= 0.85f)
        }
    }

    @Test
    fun `B2 harmonic-rich signal with stronger 2nd and 3rd harmonics resolves to fundamental without octave error`() {
        val analyzer = YinFrequencyAnalyzer()
        val fundamentalHz = 220.0
        // Fundamental is intentionally weaker (0.35) than 2nd harmonic (1.0) and 3rd harmonic (0.60)
        val samples = SyntheticSignalGenerator.harmonicSeries(
            fundamentalHz = fundamentalHz,
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            harmonicAmplitudes = listOf(0.35, 1.0, 0.60, 0.25),
            overallScale = 0.65
        )
        val result = analyzer.analyzeSamples(samples, sampleRate)

        assertTrue("Expected valid fundamental for harmonic-rich signal, got ${result.status}", result.isValid)
        assertNotNull(result.estimatedFrequencyHz)
        val measured = result.estimatedFrequencyHz!!
        assertTrue(
            "Expected fundamental ~$fundamentalHz Hz (not 440 Hz octave error), measured $measured Hz",
            abs(measured - fundamentalHz) <= 3.0
        )
    }

    @Test
    fun `B3 noise-contaminated signal detects pitch at moderate SNR and rejects severe noise honestly`() {
        val analyzer = YinFrequencyAnalyzer()

        // Moderate 18 dB SNR -> should still recover 330 Hz accurately
        val moderateSnr = SyntheticSignalGenerator.sineWithWhiteNoise(
            frequencyHz = 330.0,
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            signalAmplitude = 0.40,
            snrDb = 18.0,
            seed = 777L
        )
        val moderateRes = analyzer.analyzeSamples(moderateSnr, sampleRate)
        assertTrue("Expected valid detection at 18 dB SNR, got ${moderateRes.status}", moderateRes.isValid)
        assertTrue(abs(moderateRes.estimatedFrequencyHz!! - 330.0) <= 3.5)

        // Severe -3 dB SNR (noise louder than tone) -> must NOT fabricate a confident frequency
        val severeNoise = SyntheticSignalGenerator.sineWithWhiteNoise(
            frequencyHz = 330.0,
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            signalAmplitude = 0.15,
            snrDb = -3.0,
            seed = 778L
        )
        val severeRes = analyzer.analyzeSamples(severeNoise, sampleRate)
        assertFalse("Severe noise (-3 dB SNR) must be rejected as unreliable", severeRes.isValid)
        assertNull(severeRes.estimatedFrequencyHz)
    }

    @Test
    fun `B4 low amplitude and pure silence are rejected honestly without fake frequency`() {
        val analyzer = YinFrequencyAnalyzer()

        val silence = SyntheticSignalGenerator.silence(frameSize)
        val silenceRes = analyzer.analyzeSamples(silence, sampleRate)
        assertEquals(FrequencyAnalysisStatus.SILENCE, silenceRes.status)
        assertFalse(silenceRes.isValid)
        assertNull(silenceRes.estimatedFrequencyHz)

        val veryQuiet = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.002)
        val quietRes = analyzer.analyzeSamples(veryQuiet, sampleRate)
        assertFalse("Very quiet tone must not be reported as valid frequency", quietRes.isValid)
        assertNull(quietRes.estimatedFrequencyHz)
    }

    @Test
    fun `B5 severely clipped square-like signal is flagged by Layer 1 CLIPPING and never treated as usable`() {
        val qualityAnalyzer = SignalQualityAnalyzer()
        val freqAnalyzer = YinFrequencyAnalyzer()

        val severelyClipped = ShortArray(frameSize) { i ->
            val raw = 4.0 * sin(2.0 * PI * 293.66 * i / sampleRate.toDouble())
            (raw.coerceIn(-1.0, 1.0) * 32767.0).roundToInt().toShort()
        }
        val freqRes = freqAnalyzer.analyzeSamples(severelyClipped, sampleRate)
        val qualitySnap = qualityAnalyzer.analyzeSamples(severelyClipped, frequencyResult = freqRes)

        assertEquals(SignalQualityStatus.CLIPPING, qualitySnap.status)
        assertTrue(qualitySnap.clippingDetected)
        assertFalse("Clipped audio must never be marked usable for recognition", qualitySnap.isUsable)
        assertFalse("Frequency reliability must be suppressed when clipping is present", qualitySnap.isFrequencyReliable)
    }

    @Test
    fun `B6 multi-frequency non-harmonic mixture and rapid sweep are rejected as ambiguous`() {
        val analyzer = YinFrequencyAnalyzer()

        // Non-harmonic tritone/dissonant pair of equal amplitude (261.63 Hz + 373.0 Hz)
        val multiFreq = SyntheticSignalGenerator.twoToneMixture(
            freq1Hz = 261.63,
            freq2Hz = 373.0,
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            amp1 = 0.35,
            amp2 = 0.35
        )
        val multiRes = analyzer.analyzeSamples(multiFreq, sampleRate)
        assertFalse("Ambiguous non-harmonic two-tone mixture must be rejected", multiRes.isValid)
        assertNull(multiRes.estimatedFrequencyHz)

        // Rapid linear chirp sweeping 180 Hz -> 900 Hz within a single 46 ms frame
        val sweep = ShortArray(frameSize) { i ->
            val t = i.toDouble() / sampleRate.toDouble()
            val duration = frameSize.toDouble() / sampleRate.toDouble()
            val f0 = 180.0
            val f1 = 900.0
            val phase = 2.0 * PI * (f0 * t + 0.5 * ((f1 - f0) / duration) * t * t)
            (0.55 * sin(phase) * 32767.0).roundToInt().toShort()
        }
        val sweepRes = analyzer.analyzeSamples(sweep, sampleRate)
        assertFalse("Rapid single-frame chirp sweep must be rejected as unstable/unreliable", sweepRes.isValid)
        assertNull(sweepRes.estimatedFrequencyHz)
    }

    @Test
    fun `B7 short isolated transient click burst is rejected without emitting a false musical pitch`() {
        val analyzer = YinFrequencyAnalyzer()

        // 4 ms isolated burst inside a 46 ms silent frame (e.g., mechanical tap/click)
        val transientBurst = ShortArray(frameSize)
        val burstStart = 900
        val burstLen = 140 // ~3.1 ms
        for (k in 0 until burstLen) {
            val env = sin(PI * k.toDouble() / burstLen.toDouble())
            val wave = sin(2.0 * PI * 440.0 * k / sampleRate.toDouble())
            transientBurst[burstStart + k] = (0.75 * env * wave * 32767.0).roundToInt().toShort()
        }
        val res = analyzer.analyzeSamples(transientBurst, sampleRate)
        assertFalse("Short isolated transient burst must be rejected as non-sustained", res.isValid)
        assertNull(res.estimatedFrequencyHz)
    }

    @Test
    fun `B8 deterministic recognition frame processing latency remains well within real-time frame budget`() {
        val qualityAnalyzer = SignalQualityAnalyzer()
        val freqAnalyzer = YinFrequencyAnalyzer()
        val tracker = RecognitionFrequencyTracker()

        val tone = SyntheticSignalGenerator.harmonicSeries(
            fundamentalHz = 293.66,
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            harmonicAmplitudes = listOf(0.8, 0.5, 0.3, 0.15)
        )

        // Warmup JIT
        repeat(15) { i ->
            val f = freqAnalyzer.analyzeSamples(tone, sampleRate, timestampMs = i * 46L)
            val q = qualityAnalyzer.analyzeSamples(tone, frequencyResult = f)
            tracker.update(q, f)
        }

        val iterations = 60
        val startNs = System.nanoTime()
        for (i in 0 until iterations) {
            val f = freqAnalyzer.analyzeSamples(tone, sampleRate, timestampMs = 1000L + i * 46L)
            val q = qualityAnalyzer.analyzeSamples(tone, frequencyResult = f)
            tracker.update(q, f)
        }
        val elapsedMicros = (System.nanoTime() - startNs) / 1000L
        val avgMicrosPerFrame = elapsedMicros / iterations.toDouble()
        val frameDurationMicros = (frameSize.toDouble() / sampleRate.toDouble()) * 1_000_000.0 // ~46,439 us

        println(
            "PHASE_3H_BENCHMARK: frameSize=$frameSize sampleRate=$sampleRate " +
                "avgMicrosPerFrame=${"%.1f".format(avgMicrosPerFrame)} " +
                "frameBudgetMicros=${"%.1f".format(frameDurationMicros)}"
        )

        // Must be dramatically faster than 46.4 ms real-time frame duration (even on slower JVM CI hosts)
        assertTrue(
            "Average processing time ($avgMicrosPerFrame us) must remain well under real-time frame budget ($frameDurationMicros us)",
            avgMicrosPerFrame < frameDurationMicros * 0.5
        )
    }
}
