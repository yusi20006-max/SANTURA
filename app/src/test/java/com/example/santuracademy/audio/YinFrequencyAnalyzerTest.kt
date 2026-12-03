package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Comprehensive Phase 2-B Synthetic Signal Test Suite for [YinFrequencyAnalyzer].
 *
 * Verifies all 16 mandatory signal categories against mathematical ground truth with explicit,
 * justified accuracy tolerances, confidence assertions, and result-state invariants.
 */
class YinFrequencyAnalyzerTest {

    private val analyzer = YinFrequencyAnalyzer()

    // 1. Pure sine waves at several known frequencies
    @Test
    fun `pure sine waves across spectrum estimate fundamental frequency accurately with high confidence`() {
        val testFrequencies = listOf(110.0, 196.0, 261.63, 329.63, 440.0, 659.25, 880.0, 1318.51)
        val sampleRate = 44100
        val frameSize = 2048

        for (expectedHz in testFrequencies) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, sampleRate, frameSize, amplitude = 0.5)
            val result = analyzer.analyzeSamples(pcm, sampleRate)

            assertEquals("Expected VALID for $expectedHz Hz", FrequencyAnalysisStatus.VALID, result.status)
            assertEquals(FrequencyDiagnosticCode.NONE, result.diagnosticCode)
            assertTrue("Reliability flag should be true for $expectedHz Hz", result.reliability.isReliable)
            assertNotNull(result.estimatedFrequencyHz)

            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            // Parabolic-interpolated YIN tolerance: <= 0.15% (e.g. <= 0.66 Hz at 440 Hz, <= 1.98 Hz at 1318.5 Hz)
            val maxAllowedErrorHz = (expectedHz * 0.0015).coerceAtLeast(0.35)
            assertTrue(
                "Error for $expectedHz Hz was $errorHz Hz (estimated=${result.estimatedFrequencyHz}, allowed=$maxAllowedErrorHz Hz)",
                errorHz <= maxAllowedErrorHz
            )
            assertTrue(
                "Expected confidence >= 0.95 for clean sine $expectedHz Hz, got ${result.confidence}",
                result.confidence >= 0.95f
            )
            assertFalse(result.reliability.clippingDetected)
            assertEquals(sampleRate, result.sampleRateHz)
            assertEquals(frameSize, result.sampleCount)
            assertEquals(frameSize * 1000.0 / sampleRate, result.frameDurationMs, 0.01)
        }
    }

    // 2. Low-frequency signals
    @Test
    fun `low-frequency signals estimate accurately with adequate window lengths`() {
        val lowCases = listOf(
            Triple(65.41, 44100, 2048),
            Triple(82.41, 44100, 2048),
            Triple(98.0, 44100, 2048),
            Triple(110.0, 48000, 2048),
            Triple(62.0, 48000, 4096)
        )

        for ((expectedHz, sr, n) in lowCases) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, sr, n, amplitude = 0.55)
            val result = analyzer.analyzeSamples(pcm, sr)

            assertEquals("Expected VALID for low freq $expectedHz Hz", FrequencyAnalysisStatus.VALID, result.status)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            // Low-frequency tolerance: <= 0.4 Hz
            assertTrue(
                "Low-freq error for $expectedHz Hz ($sr Hz, N=$n) was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= 0.4
            )
            assertTrue("Expected confidence >= 0.93 for $expectedHz Hz, got ${result.confidence}", result.confidence >= 0.93f)
        }
    }

    // 3. Mid-frequency signals
    @Test
    fun `mid-frequency signals achieve sub-hertz precision`() {
        val midFrequencies = listOf(220.0, 293.66, 349.23, 440.0, 523.25, 587.33, 740.0)
        for (expectedHz in midFrequencies) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 0.45)
            val result = analyzer.analyzeSamples(pcm, 44100)

            assertEquals(FrequencyAnalysisStatus.VALID, result.status)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            // Mid-frequency tolerance: <= 0.5 Hz
            assertTrue(
                "Mid-freq error for $expectedHz Hz was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= 0.5
            )
            assertTrue(result.confidence >= 0.95f)
        }
    }

    // 4. High-frequency signals
    @Test
    fun `high-frequency signals up to 2350 Hz estimate accurately within percentage tolerance`() {
        val highFrequencies = listOf(1046.5, 1480.0, 1760.0, 2000.0, 2350.0)
        for (expectedHz in highFrequencies) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 0.5)
            val result = analyzer.analyzeSamples(pcm, 44100)

            assertEquals("Expected VALID for $expectedHz Hz", FrequencyAnalysisStatus.VALID, result.status)
            val relError = abs(result.estimatedFrequencyHz!! - expectedHz) / expectedHz
            // At high frequencies fewer samples per cycle exist (~18–42 samples/cycle),
            // so parabolic interpolation tolerance is <= 0.35%
            assertTrue(
                "High-freq relative error for $expectedHz Hz was ${relError * 100}% (est=${result.estimatedFrequencyHz})",
                relError <= 0.0035
            )
            assertTrue("Expected confidence >= 0.93 for $expectedHz Hz, got ${result.confidence}", result.confidence >= 0.93f)
        }
    }

    // 5. Different supported sample rates
    @Test
    fun `supports multiple sample rates accurately`() {
        val sampleRates = listOf(16000, 22050, 44100, 48000)
        val expectedHz = 370.0

        for (sr in sampleRates) {
            val frameLen = if (sr <= 22050) 1024 else 2048
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, sr, frameLen, amplitude = 0.5)
            val result = analyzer.analyzeSamples(pcm, sr)

            assertEquals("Expected VALID at $sr Hz", FrequencyAnalysisStatus.VALID, result.status)
            assertEquals(sr, result.sampleRateHz)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            // Tolerance <= 0.25% (~0.92 Hz at 370 Hz) across all sample rates including 16 kHz
            assertTrue(
                "Sample rate $sr Hz error was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= expectedHz * 0.0025
            )
            assertTrue(result.confidence >= 0.94f)
        }
    }

    // 6. Different frame lengths (power-of-two and non-power-of-two)
    @Test
    fun `handles varying frame lengths including non-power-of-two buffers`() {
        val frameLengths = listOf(512, 1024, 1500, 2048, 3000, 4096)
        val expectedHz = 440.0
        val sr = 44100

        for (len in frameLengths) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, sr, len, amplitude = 0.5)
            val result = analyzer.analyzeSamples(pcm, sr)

            assertEquals("Expected VALID for frame length $len", FrequencyAnalysisStatus.VALID, result.status)
            assertEquals(len, result.sampleCount)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            assertTrue(
                "Frame length $len error was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= 0.6
            )
            assertTrue(result.confidence >= 0.95f)
        }
    }

    // 7. Signals with different amplitudes
    @Test
    fun `estimates accurately across wide dynamic range of valid amplitudes`() {
        val amplitudes = listOf(0.02, 0.06, 0.15, 0.40, 0.75, 0.90)
        val expectedHz = 330.0

        for (amp in amplitudes) {
            val pcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = amp)
            val result = analyzer.analyzeSamples(pcm, 44100)

            assertEquals("Expected VALID for amplitude $amp", FrequencyAnalysisStatus.VALID, result.status)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedHz)
            assertTrue(
                "Amplitude $amp error was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= 0.6
            )
            assertTrue("Expected confidence >= 0.94 for amplitude $amp, got ${result.confidence}", result.confidence >= 0.94f)
        }
    }

    // 8. Signals containing DC offset (and pure constant DC bias)
    @Test
    fun `removes DC offset accurately and rejects pure constant DC as silence`() {
        val expectedHz = 315.0
        val positiveDcPcm = SyntheticSignalGenerator.sineWave(
            frequencyHz = expectedHz,
            sampleRateHz = 44100,
            sampleCount = 2048,
            amplitude = 0.35,
            dcOffset = 0.30
        )
        val posResult = analyzer.analyzeSamples(positiveDcPcm, 44100)
        assertEquals(FrequencyAnalysisStatus.VALID, posResult.status)
        assertTrue(posResult.reliability.dcOffsetRemoved)
        assertEquals(0.30f, posResult.reliability.dcOffset, 0.02f)
        assertTrue(abs(posResult.estimatedFrequencyHz!! - expectedHz) <= 0.5)
        assertTrue(posResult.confidence >= 0.95f)

        val negativeDcPcm = SyntheticSignalGenerator.sineWave(
            frequencyHz = expectedHz,
            sampleRateHz = 44100,
            sampleCount = 2048,
            amplitude = 0.35,
            dcOffset = -0.40
        )
        val negResult = analyzer.analyzeSamples(negativeDcPcm, 44100)
        assertEquals(FrequencyAnalysisStatus.VALID, negResult.status)
        assertTrue(negResult.reliability.dcOffsetRemoved)
        assertTrue(abs(negResult.estimatedFrequencyHz!! - expectedHz) <= 0.5)

        // Pure constant DC (no oscillation) must never fabricate a frequency
        val pureDc = SyntheticSignalGenerator.constantDc(2048, dcValueNormalized = 0.45)
        val pureDcResult = analyzer.analyzeSamples(pureDc, 44100)
        assertEquals(FrequencyAnalysisStatus.SILENCE, pureDcResult.status)
        assertNull(pureDcResult.estimatedFrequencyHz)
        assertTrue(pureDcResult.reliability.dcOffsetRemoved)
        assertFalse(pureDcResult.reliability.isReliable)
    }

    // 9. Signals with added white noise (moderate SNR vs heavy noise)
    @Test
    fun `handles white noise robustly with graded confidence and rejects heavy noise`() {
        val expectedHz = 440.0
        val cleanPcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 0.35)
        val cleanResult = analyzer.analyzeSamples(cleanPcm, 44100)

        // Moderate noise: SNR = 18 dB
        val snr18Pcm = SyntheticSignalGenerator.sineWithWhiteNoise(expectedHz, 44100, 2048, snrDb = 18.0, seed = 101L)
        val snr18Result = analyzer.analyzeSamples(snr18Pcm, 44100)
        assertEquals(FrequencyAnalysisStatus.VALID, snr18Result.status)
        assertTrue(
            "SNR 18 dB error exceeded 1.0 Hz: est=${snr18Result.estimatedFrequencyHz}",
            abs(snr18Result.estimatedFrequencyHz!! - expectedHz) <= 1.0
        )
        assertTrue(snr18Result.confidence >= 0.90f)

        // Higher noise: SNR = 10 dB
        val snr10Pcm = SyntheticSignalGenerator.sineWithWhiteNoise(expectedHz, 44100, 2048, snrDb = 10.0, seed = 202L)
        val snr10Result = analyzer.analyzeSamples(snr10Pcm, 44100)
        assertEquals(FrequencyAnalysisStatus.VALID, snr10Result.status)
        assertTrue(
            "SNR 10 dB error exceeded 2.0 Hz: est=${snr10Result.estimatedFrequencyHz}",
            abs(snr10Result.estimatedFrequencyHz!! - expectedHz) <= 2.0
        )
        // Confidence must decrease noticeably under 10 dB noise compared to clean sine
        assertTrue(
            "Expected SNR 10 dB confidence (${snr10Result.confidence}) < clean (${cleanResult.confidence})",
            snr10Result.confidence < cleanResult.confidence
        )

        // Heavy noise (SNR = -4 dB) -> must NOT fabricate a reliable frequency
        val heavyNoisePcm = SyntheticSignalGenerator.sineWithWhiteNoise(expectedHz, 44100, 2048, snrDb = -4.0, seed = 303L)
        val heavyResult = analyzer.analyzeSamples(heavyNoisePcm, 44100)
        assertEquals(FrequencyAnalysisStatus.NOISY_SIGNAL, heavyResult.status)
        assertNull(heavyResult.estimatedFrequencyHz)
        assertFalse(heavyResult.reliability.isReliable)

        // Pure broadband white noise
        val pureNoise = SyntheticSignalGenerator.whiteNoise(2048, rmsAmplitude = 0.25, seed = 404L)
        val noiseResult = analyzer.analyzeSamples(pureNoise, 44100)
        assertEquals(FrequencyAnalysisStatus.NOISY_SIGNAL, noiseResult.status)
        assertEquals(FrequencyDiagnosticCode.BROADBAND_NOISE, noiseResult.diagnosticCode)
        assertNull(noiseResult.estimatedFrequencyHz)
        assertFalse(noiseResult.reliability.isReliable)
        assertTrue(noiseResult.reliability.spectralFlatness >= 0.25f)
    }

    // 10. Harmonic-rich synthetic signals (including dominant upper harmonics)
    @Test
    fun `harmonic-rich signals resolve fundamental frequency without octave errors`() {
        val cases = listOf(
            // Rich descending harmonic spectrum
            Pair(150.0, listOf(1.0, 0.75, 0.55, 0.40, 0.25, 0.15)),
            // Stronger 2nd and 3rd harmonics than fundamental (common in struck strings)
            Pair(220.0, listOf(0.30, 0.85, 0.65, 0.45, 0.25)),
            // Extreme weak fundamental with dominant 2nd harmonic
            Pair(200.0, listOf(0.15, 0.85, 0.10, 0.08)),
            // Higher fundamental with bright harmonics
            Pair(415.0, listOf(0.50, 0.90, 0.60, 0.35))
        )

        for ((expectedF0, harmonics) in cases) {
            val pcm = SyntheticSignalGenerator.harmonicSeries(
                fundamentalHz = expectedF0,
                sampleRateHz = 44100,
                sampleCount = 2048,
                harmonicAmplitudes = harmonics
            )
            val result = analyzer.analyzeSamples(pcm, 44100)

            assertEquals("Expected VALID for harmonic signal f0=$expectedF0 Hz", FrequencyAnalysisStatus.VALID, result.status)
            val errorHz = abs(result.estimatedFrequencyHz!! - expectedF0)
            assertTrue(
                "Harmonic f0=$expectedF0 Hz error was $errorHz Hz (est=${result.estimatedFrequencyHz})",
                errorHz <= 0.6
            )
            assertTrue("Expected high confidence for periodic harmonic signal, got ${result.confidence}", result.confidence >= 0.95f)
        }
    }

    // 11. Silence
    @Test
    fun `silence returns SILENCE with null frequency and zero confidence`() {
        val silence = ShortArray(2048) { 0 }
        val result = analyzer.analyzeSamples(silence, 44100)

        assertEquals(FrequencyAnalysisStatus.SILENCE, result.status)
        assertEquals(FrequencyDiagnosticCode.BELOW_SILENCE_THRESHOLD, result.diagnosticCode)
        assertNull(result.estimatedFrequencyHz)
        assertEquals(0f, result.confidence, 0.0001f)
        assertFalse(result.reliability.isReliable)
    }

    // 12. Near-silence
    @Test
    fun `near-silence returns SILENCE or LOW_SIGNAL without fabricating a frequency`() {
        // Ultra-quiet (< -60 dBFS RMS) -> SILENCE
        val ultraQuiet = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.0008)
        val ultraQuietResult = analyzer.analyzeSamples(ultraQuiet, 44100)
        assertEquals(FrequencyAnalysisStatus.SILENCE, ultraQuietResult.status)
        assertNull(ultraQuietResult.estimatedFrequencyHz)
        assertEquals(0f, ultraQuietResult.confidence, 0.0001f)

        // Weak signal (~ -53 dBFS RMS, between -60 dBFS and -46 dBFS) -> LOW_SIGNAL
        val weakSignal = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.003)
        val weakResult = analyzer.analyzeSamples(weakSignal, 44100)
        assertEquals(FrequencyAnalysisStatus.LOW_SIGNAL, weakResult.status)
        assertEquals(FrequencyDiagnosticCode.BELOW_SIGNAL_THRESHOLD, weakResult.diagnosticCode)
        assertNull(weakResult.estimatedFrequencyHz)
        assertEquals(0f, weakResult.confidence, 0.0001f)
        assertFalse(weakResult.reliability.isReliable)
    }

    // 13. Clipped signals (mild vs severe clipping)
    @Test
    fun `detects mild clipping with reduced confidence and rejects severe clipping`() {
        val expectedHz = 330.0
        val clean = analyzer.analyzeSamples(
            SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 0.5),
            44100
        )

        // Mild peak clipping (~9% of samples clipped): flags clipping and penalizes confidence
        val mildClippedPcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 1.01)
        val mildResult = analyzer.analyzeSamples(mildClippedPcm, 44100)
        assertTrue("Mild clipping must be flagged", mildResult.reliability.clippingDetected)
        assertTrue(mildResult.reliability.clippedSampleRatio > 0f)
        assertTrue(
            "Mild clipping confidence (${mildResult.confidence}) must be lower than clean (${clean.confidence})",
            mildResult.confidence < clean.confidence
        )
        if (mildResult.status == FrequencyAnalysisStatus.VALID) {
            assertTrue(abs(mildResult.estimatedFrequencyHz!! - expectedHz) <= 1.0)
        }

        // Severe clipping (2.0x overdriven -> ~67% samples flat-topped): rejected as NOISY_SIGNAL
        val severeClippedPcm = SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 2.0)
        val severeResult = analyzer.analyzeSamples(severeClippedPcm, 44100)
        assertEquals(FrequencyAnalysisStatus.NOISY_SIGNAL, severeResult.status)
        assertEquals(FrequencyDiagnosticCode.SEVERE_CLIPPING, severeResult.diagnosticCode)
        assertTrue(severeResult.reliability.clippingDetected)
        assertTrue(severeResult.reliability.clippedSampleRatio >= 0.15f)
        assertNull(severeResult.estimatedFrequencyHz)
        assertFalse(severeResult.reliability.isReliable)
    }

    // 14. Invalid or insufficient input + result invariant enforcement
    @Test
    fun `rejects invalid sample rates, channel counts, buffers, and insufficient sample lengths safely`() {
        val validWave = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048)

        // Invalid sample rates
        for (badRate in listOf(0, -44100, 4000, 384000)) {
            val res = analyzer.analyzeSamples(validWave, sampleRateHz = badRate)
            assertEquals(FrequencyAnalysisStatus.INVALID_INPUT, res.status)
            assertEquals(FrequencyDiagnosticCode.INVALID_SAMPLE_RATE, res.diagnosticCode)
            assertNull(res.estimatedFrequencyHz)
        }

        // Invalid channel counts
        for (badCh in listOf(0, -1, 2)) {
            val res = analyzer.analyzeSamples(validWave, sampleRateHz = 44100, channelCount = badCh)
            assertEquals(FrequencyAnalysisStatus.INVALID_INPUT, res.status)
            assertEquals(FrequencyDiagnosticCode.INVALID_CHANNEL_COUNT, res.diagnosticCode)
            assertNull(res.estimatedFrequencyHz)
        }

        // Empty or mismatched buffer bounds
        val emptyRes = analyzer.analyzeSamples(ShortArray(0), sampleRateHz = 44100)
        assertEquals(FrequencyAnalysisStatus.INVALID_INPUT, emptyRes.status)
        assertEquals(FrequencyDiagnosticCode.INVALID_SAMPLE_COUNT, emptyRes.diagnosticCode)
        assertNull(emptyRes.estimatedFrequencyHz)

        val mismatchRes = analyzer.analyzeSamples(validWave, sampleRateHz = 44100, sampleCount = 4096)
        assertEquals(FrequencyAnalysisStatus.INVALID_INPUT, mismatchRes.status)
        assertNull(mismatchRes.estimatedFrequencyHz)

        // Insufficient sample counts (< minSampleCount = 256)
        for (shortLen in listOf(32, 128, 255)) {
            val shortPcm = SyntheticSignalGenerator.sineWave(440.0, 44100, shortLen)
            val res = analyzer.analyzeSamples(shortPcm, sampleRateHz = 44100)
            assertEquals("Expected INSUFFICIENT_SAMPLES for length $shortLen", FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES, res.status)
            assertEquals(FrequencyDiagnosticCode.TOO_FEW_SAMPLES, res.diagnosticCode)
            assertNull(res.estimatedFrequencyHz)
            assertFalse(res.reliability.isReliable)
        }

        // Verify contract invariant prevents fabricating a frequency on non-VALID status
        var invariantTriggered = false
        try {
            FrequencyAnalysisResult(
                estimatedFrequencyHz = 440.0,
                confidence = 0.1f,
                rmsAmplitude = 0f,
                peakAmplitude = 0f,
                rmsDbfs = -96f,
                peakDbfs = -96f,
                status = FrequencyAnalysisStatus.SILENCE,
                reliability = FrequencyReliabilityIndicators(isReliable = false),
                sampleRateHz = 44100,
                sampleCount = 2048,
                frameDurationMs = 46.4,
                processingDurationMicros = 10L,
                diagnosticCode = FrequencyDiagnosticCode.BELOW_SILENCE_THRESHOLD,
                diagnosticMessageFa = "سکوت"
            )
        } catch (e: IllegalArgumentException) {
            invariantTriggered = true
        }
        assertTrue("FrequencyAnalysisResult must forbid non-null Hz when status != VALID", invariantTriggered)
    }

    // 15. Frequency changes across consecutive frames (reusing one analyzer instance)
    @Test
    fun `tracks rapid frequency transitions across consecutive frames without stale carryover`() {
        val sequence: List<Double?> = listOf(220.0, 330.0, 440.0, null, 185.0, 880.0, 147.5, null, 587.33)
        val statefulInstance = YinFrequencyAnalyzer()

        sequence.forEachIndexed { idx, expectedHz ->
            val pcm = if (expectedHz == null) {
                ShortArray(2048) { 0 }
            } else {
                SyntheticSignalGenerator.sineWave(expectedHz, 44100, 2048, amplitude = 0.5)
            }
            val frame = SyntheticSignalGenerator.toAudioFrame(pcm, sampleRateHz = 44100, sequenceNumber = idx.toLong())
            val res = statefulInstance.analyzeFrame(frame)

            assertEquals(idx.toLong(), res.frameSequenceNumber)
            if (expectedHz == null) {
                assertEquals(FrequencyAnalysisStatus.SILENCE, res.status)
                assertNull("Silent frame $idx must not retain previous frequency", res.estimatedFrequencyHz)
            } else {
                assertEquals("Frame $idx ($expectedHz Hz) should be VALID", FrequencyAnalysisStatus.VALID, res.status)
                val err = abs(res.estimatedFrequencyHz!! - expectedHz)
                assertTrue("Frame $idx ($expectedHz Hz) error was $err Hz", err <= 0.6)
                assertTrue(res.confidence >= 0.95f)
            }
        }
    }

    // 16. Unreliable and ambiguous signals (dissonant multi-tone & out-of-range frequencies)
    @Test
    fun `rejects ambiguous inharmonic multi-tone mixtures and out-of-range frequencies`() {
        // Equal-amplitude dissonant tritone (220 Hz + 311.13 Hz) — non-periodic in window
        val tritone = SyntheticSignalGenerator.twoToneMixture(220.0, 311.13, 44100, 2048, amp1 = 0.35, amp2 = 0.35)
        val tritoneResult = analyzer.analyzeSamples(tritone, 44100)
        assertEquals(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, tritoneResult.status)
        assertNull(tritoneResult.estimatedFrequencyHz)
        assertFalse(tritoneResult.reliability.isReliable)

        // Equal-amplitude inharmonic pair (300 Hz + 437 Hz)
        val inharmonic = SyntheticSignalGenerator.twoToneMixture(300.0, 437.0, 44100, 2048, amp1 = 0.35, amp2 = 0.35)
        val inharmonicResult = analyzer.analyzeSamples(inharmonic, 44100)
        assertEquals(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, inharmonicResult.status)
        assertNull(inharmonicResult.estimatedFrequencyHz)
        assertFalse(inharmonicResult.reliability.isReliable)

        // Out-of-range ultra-low frequency (22 Hz -> period > frame window at 44100 Hz / 2048)
        val subRange = SyntheticSignalGenerator.sineWave(22.0, 44100, 2048, amplitude = 0.5)
        val subResult = analyzer.analyzeSamples(subRange, 44100)
        assertEquals(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, subResult.status)
        assertNull(subResult.estimatedFrequencyHz)

        // Out-of-range high frequency (6200 Hz > default maxFrequencyHz = 2500 Hz)
        val superRange = SyntheticSignalGenerator.sineWave(6200.0, 44100, 2048, amplitude = 0.5)
        val superResult = analyzer.analyzeSamples(superRange, 44100)
        assertEquals(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, superResult.status)
        assertEquals(FrequencyDiagnosticCode.OUT_OF_FREQUENCY_RANGE, superResult.diagnosticCode)
        assertNull(superResult.estimatedFrequencyHz)
    }

    @Test
    fun `measures exact estimation accuracy and processing speed across key test categories`() {
        val benchmarkCases = listOf(
            "Low 65.41 Hz (44.1k/2048)" to Pair(65.41, SyntheticSignalGenerator.sineWave(65.41, 44100, 2048, 0.5)),
            "Low 110.0 Hz (44.1k/2048)" to Pair(110.0, SyntheticSignalGenerator.sineWave(110.0, 44100, 2048, 0.5)),
            "Mid 261.63 Hz (44.1k/2048)" to Pair(261.63, SyntheticSignalGenerator.sineWave(261.63, 44100, 2048, 0.5)),
            "Mid 440.0 Hz (44.1k/2048)" to Pair(440.0, SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, 0.5)),
            "High 1046.5 Hz (44.1k/2048)" to Pair(1046.5, SyntheticSignalGenerator.sineWave(1046.5, 44100, 2048, 0.5)),
            "High 2350.0 Hz (44.1k/2048)" to Pair(2350.0, SyntheticSignalGenerator.sineWave(2350.0, 44100, 2048, 0.5)),
            "Harmonic 200.0 Hz (weak f0)" to Pair(200.0, SyntheticSignalGenerator.harmonicSeries(200.0, 44100, 2048, listOf(0.15, 0.85, 0.10, 0.08))),
            "Noisy 440.0 Hz (SNR 10 dB)" to Pair(440.0, SyntheticSignalGenerator.sineWithWhiteNoise(440.0, 44100, 2048, snrDb = 10.0, seed = 202L))
        )

        benchmarkCases.forEach { (label, pair) ->
            val (expectedHz, pcm) = pair
            val res = analyzer.analyzeSamples(pcm, 44100)
            assertEquals("Expected VALID for $label", FrequencyAnalysisStatus.VALID, res.status)
            val errHz = abs(res.estimatedFrequencyHz!! - expectedHz)
            val errPct = (errHz / expectedHz) * 100.0
            println(
                String.format(
                    java.util.Locale.US,
                    "BENCHMARK | %s -> est=%.3f Hz | err=%.3f Hz (%.4f%%) | conf=%.3f | time=%d us",
                    label,
                    res.estimatedFrequencyHz,
                    errHz,
                    errPct,
                    res.confidence,
                    res.processingDurationMicros
                )
            )
            assertTrue("Relative error for $label exceeded 0.5%: $errPct%", errPct <= 0.5)
        }
    }
}

