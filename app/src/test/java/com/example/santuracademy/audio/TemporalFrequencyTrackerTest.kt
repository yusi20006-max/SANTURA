package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Phase 2-C Automated Verification: Temporal Frequency Tracking Subsystem (Scenarios 20–28 + Benchmarks).
 */
class TemporalFrequencyTrackerTest {

    private fun validResult(
        hz: Double,
        confidence: Float = 0.96f,
        timestampMs: Long = 1000L
    ): FrequencyAnalysisResult = FrequencyAnalysisResult(
        estimatedFrequencyHz = hz,
        confidence = confidence,
        rmsAmplitude = 0.35f,
        peakAmplitude = 0.50f,
        rmsDbfs = -9.0f,
        peakDbfs = -6.0f,
        status = FrequencyAnalysisStatus.VALID,
        reliability = FrequencyReliabilityIndicators(
            isReliable = true,
            periodicityScore = confidence
        ),
        sampleRateHz = 44100,
        sampleCount = 2048,
        frameDurationMs = 46.44,
        processingDurationMicros = 250L,
        diagnosticCode = FrequencyDiagnosticCode.NONE,
        diagnosticMessageFa = "معتبر",
        timestampMs = timestampMs
    )

    private fun nonValidResult(
        status: FrequencyAnalysisStatus,
        timestampMs: Long = 1000L,
        hz: Double? = null,
        confidence: Float = 0f
    ): FrequencyAnalysisResult = FrequencyAnalysisResult(
        estimatedFrequencyHz = if (status == FrequencyAnalysisStatus.VALID) hz else null,
        confidence = confidence,
        rmsAmplitude = 0.01f,
        peakAmplitude = 0.02f,
        rmsDbfs = -45.0f,
        peakDbfs = -34.0f,
        status = status,
        reliability = FrequencyReliabilityIndicators(
            isReliable = false,
            periodicityScore = 0f
        ),
        sampleRateHz = 44100,
        sampleCount = 2048,
        frameDurationMs = 46.44,
        processingDurationMicros = 120L,
        diagnosticCode = FrequencyDiagnosticCode.LOW_CONFIDENCE,
        diagnosticMessageFa = status.name,
        timestampMs = timestampMs
    )

    private fun stdDev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size.toDouble())
    }

    // Scenario 20: Steady frequency -> STABLE, high stability score, accurate estimate
    @Test
    fun `scenario 20 - steady frequency stays STABLE with high stability and accuracy`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        var snap = TemporalFrequencySnapshot.idle()
        repeat(15) { i ->
            snap = tracker.update(validResult(440.0, confidence = 0.98f, timestampMs = 1000L + i * 25L))
        }

        assertEquals(FrequencyTrackingState.STABLE, snap.state)
        assertNotNull(snap.trackedFrequencyHz)
        assertNotNull(snap.stableFrequencyHz)
        assertTrue(abs(snap.trackedFrequencyHz!! - 440.0) < 0.05)
        assertTrue(abs(snap.stableFrequencyHz!! - 440.0) < 0.05)
        assertTrue("Stability score (${snap.stabilityScore}) must be > 0.9", snap.stabilityScore > 0.9f)
        assertFalse(snap.jumpDetected)
        assertFalse(snap.outlierRejected)
        assertEquals(15, snap.validObservationCount)
    }

    // Scenario 21: Noisy frequency jitter -> sliding median + EMA reduces variance significantly
    @Test
    fun `scenario 21 - noisy jitter is smoothed with measurable standard deviation reduction`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        val rawSequence = listOf(
            440.0, 444.2, 435.8, 443.6, 436.9, 444.8, 435.2, 443.1,
            436.5, 444.5, 435.6, 443.8, 436.2, 444.0, 436.0, 443.5
        )
        val trackedValues = mutableListOf<Double>()
        var last = TemporalFrequencySnapshot.idle()
        rawSequence.forEachIndexed { i, hz ->
            last = tracker.update(validResult(hz, confidence = 0.90f, timestampMs = 1000L + i * 25L))
            trackedValues.add(last.trackedFrequencyHz!!)
        }

        val rawStd = stdDev(rawSequence)
        val trackedStd = stdDev(trackedValues.drop(2))
        println(
            "BENCHMARK_TRACKER: raw_jitter_std_hz=${"%.3f".format(java.util.Locale.US, rawStd)} " +
                "tracked_std_hz=${"%.3f".format(java.util.Locale.US, trackedStd)} " +
                "reduction_pct=${"%.1f".format(java.util.Locale.US, (1.0 - trackedStd / rawStd) * 100.0)}"
        )

        assertTrue(
            "Tracked stdDev ($trackedStd Hz) must be substantially lower than raw stdDev ($rawStd Hz)",
            trackedStd < rawStd * 0.45
        )
        assertTrue("Final tracked Hz (${last.trackedFrequencyHz}) stays close to 440 Hz", abs(last.trackedFrequencyHz!! - 440.0) <= 1.8)
        assertEquals(FrequencyTrackingState.STABLE, last.state)
    }

    // Scenario 22: Single-frame outlier spike (octave error / glitch) -> rejected cleanly without corrupting track
    @Test
    fun `scenario 22 - single-frame outlier spike is rejected without contaminating tracked frequency`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        repeat(6) { i ->
            tracker.update(validResult(440.0, confidence = 0.96f, timestampMs = 1000L + i * 25L))
        }

        // Inject isolated 880 Hz octave spike for 1 frame
        val duringSpike = tracker.update(validResult(880.0, confidence = 0.90f, timestampMs = 1200L))
        assertTrue(
            "Tracked frequency must NOT jump on unconfirmed single-frame spike (${duringSpike.trackedFrequencyHz})",
            abs(duringSpike.trackedFrequencyHz!! - 440.0) < 1.0
        )
        assertFalse(duringSpike.jumpDetected)

        // Next frame returns to 440.5 Hz -> spike is discarded and flagged as outlierRejected
        val afterSpike = tracker.update(validResult(440.5, confidence = 0.96f, timestampMs = 1225L))
        assertTrue("Outlier rejection flag must be raised", afterSpike.outlierRejected)
        assertFalse(afterSpike.jumpDetected)
        assertTrue("Tracked Hz must remain clean around 440 Hz", abs(afterSpike.trackedFrequencyHz!! - 440.0) < 1.5)
        assertEquals(1, afterSpike.rejectedObservationCount)
    }

    // Scenario 23: Real sudden frequency jump (sustained >= 2 frames) -> confirmed immediately without sluggish bleed
    @Test
    fun `scenario 23 - real sustained frequency jump is confirmed on second frame and converges cleanly`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        repeat(6) { i ->
            tracker.update(validResult(440.0, confidence = 0.96f, timestampMs = 1000L + i * 25L))
        }

        // Frame 1 at 660 Hz -> held pending confirmation
        val f1 = tracker.update(validResult(660.0, confidence = 0.95f, timestampMs = 1200L))
        assertFalse(f1.jumpDetected)
        assertTrue(abs(f1.trackedFrequencyHz!! - 440.0) < 1.0)

        // Frame 2 at 661 Hz -> agrees within tolerance -> immediate jump confirmation!
        val f2 = tracker.update(validResult(661.0, confidence = 0.96f, timestampMs = 1225L))
        assertTrue("Real jump must be confirmed on second agreeing frame", f2.jumpDetected)
        assertEquals(FrequencyTrackingState.CHANGING, f2.state)
        assertTrue("Tracked Hz (${f2.trackedFrequencyHz}) must snap cleanly to ~660.5 Hz", abs(f2.trackedFrequencyHz!! - 660.5) <= 2.0)

        // Follow-up steady frames at 660 Hz -> returns to STABLE at 660 Hz
        var settled = f2
        repeat(5) { k ->
            settled = tracker.update(validResult(660.0, confidence = 0.97f, timestampMs = 1250L + k * 25L))
        }
        assertEquals(FrequencyTrackingState.STABLE, settled.state)
        assertTrue(abs(settled.stableFrequencyHz!! - 660.0) <= 1.0)
    }

    // Scenario 24: Slow frequency glide -> switches to CHANGING and tracks closely without excessive lag
    @Test
    fun `scenario 24 - slow monotonic frequency glide enters CHANGING and tracks with low lag`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        var sawChanging = false
        var last = TemporalFrequencySnapshot.idle()
        // Smooth glide from 400 Hz to 520 Hz (+6 Hz per frame, ~1.5% step < 6% jump threshold)
        for (i in 0..20) {
            val targetHz = 400.0 + i * 6.0
            last = tracker.update(validResult(targetHz, confidence = 0.95f, timestampMs = 1000L + i * 25L))
            if (last.state == FrequencyTrackingState.CHANGING) {
                sawChanging = true
            }
        }

        assertTrue("Directional glide must trigger FrequencyTrackingState.CHANGING", sawChanging)
        assertEquals(FrequencyTrackingState.CHANGING, last.state)
        val lagHz = abs(last.trackedFrequencyHz!! - 520.0)
        assertTrue("Glide tracking lag ($lagHz Hz) must stay small (<= 10 Hz)", lagHz <= 10.0)
    }

    // Scenario 25: Brief missing observations (<= maxMissingFramesHold) -> MISSING_OBSERVATION hold with confidence decay
    @Test
    fun `scenario 25 - brief missing observations hold estimate with decayed confidence and recover`() {
        val tracker = AdaptiveTemporalFrequencyTracker(TemporalTrackerConfig(maxMissingFramesHold = 2))
        var initial = TemporalFrequencySnapshot.idle()
        repeat(5) { i ->
            initial = tracker.update(validResult(330.0, confidence = 0.96f, timestampMs = 1000L + i * 25L))
        }

        val miss1 = tracker.update(nonValidResult(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, timestampMs = 1200L))
        assertEquals(FrequencyTrackingState.MISSING_OBSERVATION, miss1.state)
        assertNotNull(miss1.trackedFrequencyHz)
        assertTrue(abs(miss1.trackedFrequencyHz!! - 330.0) < 0.5)
        assertTrue("Confidence must decay on missing frame", miss1.trackingConfidence < initial.trackingConfidence)

        val miss2 = tracker.update(nonValidResult(FrequencyAnalysisStatus.SILENCE, timestampMs = 1225L))
        assertEquals(FrequencyTrackingState.MISSING_OBSERVATION, miss2.state)
        assertTrue("Confidence must decay further on second missing frame", miss2.trackingConfidence < miss1.trackingConfidence)

        // Valid observation returns -> resumes smoothly
        val recovered = tracker.update(validResult(330.2, confidence = 0.97f, timestampMs = 1250L))
        assertEquals(FrequencyTrackingState.STABLE, recovered.state)
        assertTrue(abs(recovered.trackedFrequencyHz!! - 330.1) < 0.5)
        assertTrue(recovered.trackingConfidence > miss2.trackingConfidence)
    }

    // Scenario 26: Prolonged missing / noisy frames -> transitions to UNRELIABLE with null trackedFrequencyHz
    @Test
    fun `scenario 26 - prolonged missing or noisy observations become UNRELIABLE with null frequency`() {
        val tracker = AdaptiveTemporalFrequencyTracker(TemporalTrackerConfig(maxMissingFramesHold = 2))
        repeat(4) { i ->
            tracker.update(validResult(440.0, confidence = 0.95f, timestampMs = 1000L + i * 25L))
        }

        // 3 consecutive missing frames exceeds maxMissingFramesHold (2)
        tracker.update(nonValidResult(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, timestampMs = 1200L))
        tracker.update(nonValidResult(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, timestampMs = 1225L))
        val thirdMiss = tracker.update(nonValidResult(FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY, timestampMs = 1250L))

        assertEquals(FrequencyTrackingState.UNRELIABLE, thirdMiss.state)
        assertNull("UNRELIABLE state must NEVER fabricate a tracked frequency", thirdMiss.trackedFrequencyHz)
        assertNull(thirdMiss.stableFrequencyHz)
        assertEquals(0f, thirdMiss.trackingConfidence, 0.001f)

        // Also verify immediate UNRELIABLE on NOISY_SIGNAL
        tracker.reset()
        tracker.update(validResult(440.0, confidence = 0.95f, timestampMs = 2000L))
        val noisy = tracker.update(nonValidResult(FrequencyAnalysisStatus.NOISY_SIGNAL, timestampMs = 2025L))
        assertEquals(FrequencyTrackingState.UNRELIABLE, noisy.state)
        assertNull(noisy.trackedFrequencyHz)
    }

    // Scenario 27: Mixed confidence observations -> low-confidence frames rejected or down-weighted
    @Test
    fun `scenario 27 - mixed confidence observations reject sub-threshold frames and attenuate marginal frames`() {
        val tracker = AdaptiveTemporalFrequencyTracker(TemporalTrackerConfig(minObservationConfidence = 0.75f))
        repeat(5) { i ->
            tracker.update(validResult(440.0, confidence = 0.98f, timestampMs = 1000L + i * 25L))
        }

        // Below minObservationConfidence (0.60 < 0.75) -> rejected, does not alter track
        val lowRejected = tracker.update(validResult(455.0, confidence = 0.60f, timestampMs = 1200L))
        assertTrue(lowRejected.outlierRejected)
        assertEquals(1, lowRejected.rejectedObservationCount)
        assertTrue(abs(lowRejected.trackedFrequencyHz!! - 440.0) < 0.1)

        // Marginal confidence (0.76) slightly off (448 Hz) -> attenuated strongly compared to high confidence
        val marginal = tracker.update(validResult(448.0, confidence = 0.76f, timestampMs = 1225L))
        assertTrue(
            "Low-confidence accepted frame should exert very small pull (${marginal.trackedFrequencyHz})",
            abs(marginal.trackedFrequencyHz!! - 440.0) < 2.0
        )
    }

    // Scenario 28: Reset / new event isolation -> zero state leakage between events
    @Test
    fun `scenario 28 - reset isolates consecutive events with zero state leakage`() {
        val tracker = AdaptiveTemporalFrequencyTracker()
        repeat(8) { i ->
            tracker.update(validResult(261.63, confidence = 0.97f, timestampMs = 1000L + i * 25L))
        }
        assertEquals(8, tracker.getObservationsSnapshot().size)

        tracker.reset()
        val idle = tracker.currentSnapshot()
        assertEquals(FrequencyTrackingState.IDLE, idle.state)
        assertNull(idle.trackedFrequencyHz)
        assertTrue(tracker.getObservationsSnapshot().isEmpty())

        // Immediately start new event at 587.33 Hz -> no pull toward 261.63 Hz
        val newEventFirst = tracker.update(validResult(587.33, confidence = 0.96f, timestampMs = 2000L))
        assertEquals(FrequencyTrackingState.STABLE, newEventFirst.state)
        assertEquals(587.33, newEventFirst.trackedFrequencyHz!!, 0.001)
        assertEquals(1, newEventFirst.validObservationCount)
        assertEquals(1, tracker.getObservationsSnapshot().size)
    }
}
