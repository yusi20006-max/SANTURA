package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase3ESyntheticSignalAnalysisTest {

    private val sampleRate = 44100
    private val frameSize = 2048

    @Test
    fun `signal diagnostics computes accurate RMS peak dBFS near-clipping clipping and defensible SNR`() {
        val analyzer = SignalDiagnosticsAnalyzer()

        // 1. Quiet noise baseline frames (needed before SNR is defensible)
        val quietNoise1 = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.008, seed = 101L)
        val quietNoise2 = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.008, seed = 102L)
        val d1 = analyzer.analyzeFrame(SyntheticSignalGenerator.toAudioFrame(quietNoise1, sampleRate, sequenceNumber = 0L, timestampMs = 100L))
        assertNull("SNR must remain null on initial frame before noise floor stabilizes", d1.estimatedSnrDb)

        val d2 = analyzer.analyzeFrame(SyntheticSignalGenerator.toAudioFrame(quietNoise2, sampleRate, sequenceNumber = 1L, timestampMs = 150L))
        assertNotNull("Noise floor should be initialized", d2.noiseFloorEstimateDb)

        // 2. Clean moderate 440 Hz sine wave (~ -9 dBFS RMS)
        val moderateSine = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.5)
        val dMod = analyzer.analyzeFrame(SyntheticSignalGenerator.toAudioFrame(moderateSine, sampleRate, sequenceNumber = 2L, timestampMs = 200L))
        assertFalse(dMod.clippingDetected)
        assertFalse(dMod.nearClippingDetected)
        assertEquals(SignalActivityState.NORMAL_INPUT, dMod.activityState)
        assertNotNull("Defensible SNR estimate should be present once noise floor is established", dMod.estimatedSnrDb)
        assertTrue("Clean signal over quiet floor should have strong positive SNR (${dMod.estimatedSnrDb})", dMod.estimatedSnrDb!! > 15f)
        assertTrue("RMS amplitude of 0.5 peak sine should be ~0.3535", abs(dMod.rmsAmplitude - 0.3535f) < 0.02f)

        // 3. Near-clipping sine (~93% full scale: > 90% threshold, < 99% clipping threshold)
        val nearClipSine = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.93)
        val dNear = analyzer.analyzeFrame(SyntheticSignalGenerator.toAudioFrame(nearClipSine, sampleRate, sequenceNumber = 3L, timestampMs = 250L))
        assertFalse("93% full scale should not trigger full clipping", dNear.clippingDetected)
        assertTrue("93% full scale must trigger near-clipping warning", dNear.nearClippingDetected)

        // 4. Full clipping sine (saturated at full scale)
        val clipped = ShortArray(frameSize) { i ->
            val v = 1.8 * kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / sampleRate)
            (v.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
        }
        val dClip = analyzer.analyzeFrame(SyntheticSignalGenerator.toAudioFrame(clipped, sampleRate, sequenceNumber = 4L, timestampMs = 300L))
        assertTrue(dClip.clippingDetected)
        assertEquals(SignalActivityState.CLIPPING, dClip.activityState)
        assertNull("SNR must be null during clipping distortion", dClip.estimatedSnrDb)
    }

    @Test
    fun `signal diagnostics silence hysteresis prevents flicker near threshold`() {
        val analyzer = SignalDiagnosticsAnalyzer()

        // Frame 1: pure silence -> enters SILENCE state
        val silentFrame = SyntheticSignalGenerator.toAudioFrame(
            SyntheticSignalGenerator.silence(frameSize),
            sampleRate,
            sequenceNumber = 0L,
            timestampMs = 100L
        )
        val res1 = analyzer.analyzeFrame(silentFrame)
        assertEquals(SignalActivityState.SILENCE, res1.activityState)

        // Frame 2: sine around -58.5 dBFS RMS (amplitude ~0.00168 -> RMS ~0.00119 -> -58.5 dBFS)
        // Above -60 dBFS entry threshold, but below -57 dBFS hysteresis exit threshold -> must STAY in SILENCE
        val borderlineQuiet = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.00168)
        val res2 = analyzer.analyzeFrame(
            SyntheticSignalGenerator.toAudioFrame(borderlineQuiet, sampleRate, sequenceNumber = 1L, timestampMs = 150L)
        )
        assertEquals("Hysteresis must hold SILENCE between -60 and -57 dBFS", SignalActivityState.SILENCE, res2.activityState)

        // Frame 3: clear signal around -48 dBFS (amplitude 0.0056) -> exits SILENCE cleanly into LOW_INPUT
        val clearLow = SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.0056)
        val res3 = analyzer.analyzeFrame(
            SyntheticSignalGenerator.toAudioFrame(clearLow, sampleRate, sequenceNumber = 2L, timestampMs = 200L)
        )
        assertEquals(SignalActivityState.LOW_INPUT, res3.activityState)
    }

    @Test
    fun `pure sine waves at 110 220 440 and 880 Hz report accurate fundamental and dominant FFT frequencies`() {
        val analyzer = YinFrequencyAnalyzer()
        val testFrequencies = listOf(110.0, 220.0, 440.0, 880.0)

        for (targetHz in testFrequencies) {
            val samples = SyntheticSignalGenerator.sineWave(
                frequencyHz = targetHz,
                sampleRateHz = sampleRate,
                sampleCount = 4096,
                amplitude = 0.55
            )
            val result = analyzer.analyzeSamples(samples, sampleRateHz = sampleRate)

            assertEquals("Expected VALID for $targetHz Hz", FrequencyAnalysisStatus.VALID, result.status)
            assertEquals(AudioUnreliabilityReason.NONE, result.unreliabilityReason)
            assertTrue(result.reliability.isReliable)
            assertNotNull(result.estimatedFrequencyHz)
            assertNotNull(result.dominantFrequencyHz)

            val fundErr = abs(result.estimatedFrequencyHz!! - targetHz)
            val domErr = abs(result.dominantFrequencyHz!! - targetHz)
            assertTrue("Fundamental error for $targetHz Hz was $fundErr Hz", fundErr < 1.5)
            assertTrue("Dominant FFT peak error for $targetHz Hz was $domErr Hz", domErr < 3.0)
        }
    }

    @Test
    fun `harmonic rich signal and strong second harmonic with weak fundamental distinguish fundamental from dominant peak`() {
        val analyzer = YinFrequencyAnalyzer()

        // 1. Harmonic-rich signal (fundamental 220 Hz + harmonics 2, 3, 4)
        val rich = SyntheticSignalGenerator.harmonicSeries(
            fundamentalHz = 220.0,
            sampleRateHz = sampleRate,
            sampleCount = 4096,
            harmonicAmplitudes = listOf(1.0, 0.7, 0.45, 0.25),
            overallScale = 0.65
        )
        val richResult = analyzer.analyzeSamples(rich, sampleRateHz = sampleRate)
        assertEquals(FrequencyAnalysisStatus.VALID, richResult.status)
        assertEquals(AudioUnreliabilityReason.NONE, richResult.unreliabilityReason)
        assertTrue(
            "Expected ~220 Hz fundamental, got ${richResult.estimatedFrequencyHz}",
            abs(richResult.estimatedFrequencyHz!! - 220.0) < 2.0
        )

        // 2. Weak fundamental (220 Hz at 0.35) + dominant 2nd harmonic (440 Hz at 1.0)
        val weakFundamental = SyntheticSignalGenerator.harmonicSeries(
            fundamentalHz = 220.0,
            sampleRateHz = sampleRate,
            sampleCount = 4096,
            harmonicAmplitudes = listOf(0.35, 1.0, 0.25),
            overallScale = 0.65
        )
        val weakFundResult = analyzer.analyzeSamples(weakFundamental, sampleRateHz = sampleRate)
        assertNotNull("Dominant spectral peak should detect ~440 Hz", weakFundResult.dominantFrequencyHz)
        assertTrue(
            "Dominant spectral peak should reflect strong 2nd harmonic (~440 Hz), got ${weakFundResult.dominantFrequencyHz}",
            abs(weakFundResult.dominantFrequencyHz!! - 440.0) < 6.0
        )
        if (weakFundResult.status == FrequencyAnalysisStatus.VALID) {
            val estHz = weakFundResult.estimatedFrequencyHz!!
            assertTrue(
                "When valid, YIN should resolve fundamental (~220 Hz) or harmonic without fabricating unrelated pitch",
                abs(estHz - 220.0) < 3.0 ||
                    abs(estHz - 440.0) < 3.0
            )
        } else {
            assertNull(weakFundResult.estimatedFrequencyHz)
            assertTrue(weakFundResult.unreliabilityReason != AudioUnreliabilityReason.NONE)
        }
    }

    @Test
    fun `multiple simultaneous non-harmonic frequencies are honestly rejected without fabricating pitch`() {
        val analyzer = YinFrequencyAnalyzer()
        val polyphonic = SyntheticSignalGenerator.twoToneMixture(
            freq1Hz = 261.63,
            freq2Hz = 370.0,
            sampleRateHz = sampleRate,
            sampleCount = 4096,
            amp1 = 0.38,
            amp2 = 0.38
        )
        val result = analyzer.analyzeSamples(polyphonic, sampleRateHz = sampleRate)

        assertNotNull("Dominant peak may still be observed for tonal mixture", result.dominantFrequencyHz)
        assertNull("Conflicting polyphonic mixture must NOT emit a fabricated single fundamental Hz", result.estimatedFrequencyHz)
        assertFalse(result.reliability.isReliable)
        assertEquals(AudioUnreliabilityReason.MULTIPLE_FREQUENCIES, result.unreliabilityReason)
    }

    @Test
    fun `silence low amplitude broadband noise clipping short buffer and invalid buffers report exact unreliability reasons`() {
        val analyzer = YinFrequencyAnalyzer()

        // Silence
        val silent = analyzer.analyzeSamples(SyntheticSignalGenerator.silence(frameSize), sampleRate)
        assertNull(silent.estimatedFrequencyHz)
        assertNull(silent.dominantFrequencyHz)
        assertEquals(AudioUnreliabilityReason.SILENCE, silent.unreliabilityReason)

        // Too quiet (-52 dBFS)
        val tooQuiet = analyzer.analyzeSamples(
            SyntheticSignalGenerator.sineWave(440.0, sampleRate, frameSize, amplitude = 0.0035),
            sampleRate
        )
        assertNull(tooQuiet.estimatedFrequencyHz)
        assertEquals(AudioUnreliabilityReason.TOO_QUIET, tooQuiet.unreliabilityReason)

        // Broadband white noise
        val noise = analyzer.analyzeSamples(
            SyntheticSignalGenerator.whiteNoise(4096, rmsAmplitude = 0.3, seed = 999L),
            sampleRate
        )
        assertNull(noise.estimatedFrequencyHz)
        assertNull(noise.dominantFrequencyHz)
        assertEquals(AudioUnreliabilityReason.EXCESSIVE_NOISE, noise.unreliabilityReason)

        // Severe clipping (hard-clipped square-like overdrive)
        val severeClip = ShortArray(frameSize) { i ->
            if ((i / 25) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE
        }
        val clipped = analyzer.analyzeSamples(severeClip, sampleRate)
        assertNull(clipped.estimatedFrequencyHz)
        assertNull(clipped.dominantFrequencyHz)
        assertEquals(AudioUnreliabilityReason.CLIPPING, clipped.unreliabilityReason)

        // Short buffer (128 samples < minSampleCount 256)
        val shortBuf = analyzer.analyzeSamples(
            SyntheticSignalGenerator.sineWave(440.0, sampleRate, 128, amplitude = 0.5),
            sampleRate
        )
        assertNull(shortBuf.estimatedFrequencyHz)
        assertEquals(AudioUnreliabilityReason.SHORT_BUFFER, shortBuf.unreliabilityReason)

        // Invalid sample rate / empty buffer
        val invalidRate = analyzer.analyzeSamples(ShortArray(frameSize), sampleRateHz = 0)
        assertNull(invalidRate.estimatedFrequencyHz)
        assertEquals(AudioUnreliabilityReason.INSUFFICIENT_DATA, invalidRate.unreliabilityReason)

        val emptyBuf = analyzer.analyzeSamples(ShortArray(0), sampleRateHz = sampleRate)
        assertNull(emptyBuf.estimatedFrequencyHz)
        assertEquals(AudioUnreliabilityReason.INSUFFICIENT_DATA, emptyBuf.unreliabilityReason)
    }

    @Test
    fun `frequency transition and experimental transient onset detection track synthetic streams deterministically`() {
        val analyzer = YinFrequencyAnalyzer()
        val tracker = AdaptiveTemporalFrequencyTracker()

        // 1. Frequency transition across consecutive frames: 220 Hz -> 440 Hz
        val f220 = SyntheticSignalGenerator.sineWave(220.0, sampleRate, 2048, amplitude = 0.55)
        val f440 = SyntheticSignalGenerator.sineWave(440.0, sampleRate, 2048, amplitude = 0.55)

        var lastSnap = TemporalFrequencySnapshot.idle()
        for (i in 0 until 4) {
            val res = analyzer.analyzeSamples(f220, sampleRate, sequenceNumber = i.toLong(), timestampMs = 1000L + i * 46L)
            lastSnap = tracker.update(res)
        }
        assertNotNull(lastSnap.trackedFrequencyHz)
        assertTrue("Tracker should settle near 220 Hz, got ${lastSnap.trackedFrequencyHz}", abs(lastSnap.trackedFrequencyHz!! - 220.0) < 4.0)

        for (i in 4 until 9) {
            val res = analyzer.analyzeSamples(f440, sampleRate, sequenceNumber = i.toLong(), timestampMs = 1000L + i * 46L)
            lastSnap = tracker.update(res)
        }
        assertNotNull(lastSnap.trackedFrequencyHz)
        assertTrue("Tracker should transition cleanly to ~440 Hz, got ${lastSnap.trackedFrequencyHz}", abs(lastSnap.trackedFrequencyHz!! - 440.0) < 10.0)

        // 2. Experimental transient/onset detection: silence -> percussive tone -> silence vs impulse spike rejection
        val processor = AudioEventProcessor()
        val silenceBefore = SyntheticSignalGenerator.silence(sampleRate / 4) // 250ms
        val struckTone = SyntheticSignalGenerator.percussiveDecayTone(
            frequencyHz = 330.0,
            sampleRateHz = sampleRate,
            durationMs = 300.0,
            peakAmplitude = 0.72
        )
        val silenceAfter = SyntheticSignalGenerator.silence(sampleRate / 4) // 250ms
        val stream = SyntheticSignalGenerator.concat(silenceBefore, struckTone, silenceAfter)
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRateHz = sampleRate, frameSize = 1024)

        var detectedOnset = false
        var finalState = AudioEventEngineState.inactive()
        for (frame in frames) {
            val freq = analyzer.analyzeFrame(frame)
            finalState = processor.processFrame(frame, freq)
            if (finalState.latestOnset.isOnset) {
                detectedOnset = true
            }
        }
        assertTrue("Percussive synthetic transient after silence must trigger experimental onset", detectedOnset)
        assertTrue("At least one audio event should be segmented", finalState.totalDetectedEvents >= 1)

        // Isolated impulse spike must be rejected by onset detector
        val spikeDetector = HybridSpectralEnergyOnsetDetector()
        spikeDetector.processSamples(SyntheticSignalGenerator.silence(1024), sampleRate, timestampMs = 100L)
        val spikeResult = spikeDetector.processSamples(
            SyntheticSignalGenerator.isolatedImpulseSpike(1024, spikeIndex = 512, spikeWidthSamples = 2, spikeAmplitude = 0.95),
            sampleRate,
            timestampMs = 130L
        )
        assertFalse("Isolated 2-sample impulse spike must not trigger a valid onset", spikeResult.isOnset)
        assertEquals(OnsetDetectionStatus.REJECTED_SPIKE, spikeResult.status)
    }
}
