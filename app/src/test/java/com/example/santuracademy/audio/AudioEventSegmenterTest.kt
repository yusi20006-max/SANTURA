package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Phase 2-C Automated Verification: Audio Event Segmentation & Attack/Resonance Analysis
 * (Scenarios 11–19 + Boundary & Accuracy Benchmarks).
 */
class AudioEventSegmenterTest {

    private val sampleRate = 44100
    private val frameSize = 1024 // ~23.22 ms per frame

    private fun msToSamples(ms: Double): Int = ((ms / 1000.0) * sampleRate).roundToInt()

    private fun runPipeline(
        stream: ShortArray,
        startTimestampMs: Long = 1000L,
        onsetConfig: OnsetDetectorConfig = OnsetDetectorConfig(),
        segmenterConfig: AudioEventSegmenterConfig = AudioEventSegmenterConfig()
    ): Pair<List<EventSegmentationStep>, List<AudioEvent>> {
        val detector = HybridSpectralEnergyOnsetDetector(onsetConfig)
        val analyzer = YinFrequencyAnalyzer()
        val segmenter = EnvelopeAudioEventSegmenter(segmenterConfig)
        val frames = SyntheticSignalGenerator.sliceIntoFrames(stream, sampleRate, frameSize, startTimestampMs = startTimestampMs)
        val steps = mutableListOf<EventSegmentationStep>()
        val completed = mutableListOf<AudioEvent>()

        for (frame in frames) {
            val onset = detector.processFrame(frame)
            val freq = analyzer.analyzeFrame(frame)
            val step = segmenter.processFrame(onset, freq)
            steps.add(step)
            step.newlyCompletedEvent?.let { completed.add(it) }
        }
        return steps to completed
    }

    // Scenario 11: Single clean sound event surrounded by silence -> complete lifecycle & accurate metrics
    @Test
    fun `scenario 11 - single clean sound event transitions through lifecycle and completes accurately`() {
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            SyntheticSignalGenerator.envelopedTone(440.0, sampleRate, msToSamples(320.0)) { _, t ->
                when {
                    t < 0.02 -> 0.55 * (t / 0.02)
                    else -> 0.55
                }
            },
            SyntheticSignalGenerator.silence(msToSamples(250.0))
        )

        val (steps, completed) = runPipeline(stream, startTimestampMs = 1000L)
        assertEquals("Expected exactly 1 completed event", 1, completed.size)
        val event = completed.first()
        assertEquals(EventLifecycleState.COMPLETED, event.lifecycleState)
        assertEquals(EventCompletionReason.SILENCE_GAP_REACHED, event.completionReason)
        assertTrue(event.isValid)
        assertTrue(event.reliability.isReliable)
        assertNotNull(event.endTimestampMs)
        assertTrue("Duration (${event.durationMs} ms) should approximate 320ms", event.durationMs in 260.0..380.0)
        assertTrue("Peak amplitude should be > 0.4", event.peakAmplitude > 0.4f)
        assertTrue("Envelope summary must be populated", event.rmsEnvelopeSummary.isNotEmpty())
        assertTrue("Lifecycle should have passed through ATTACK", steps.any { it.currentState == EventLifecycleState.ATTACK })
        assertTrue("Lifecycle should have passed through RELEASE", steps.any { it.currentState == EventLifecycleState.RELEASE })
        assertNotNull(event.stableFrequencyHz)
        assertTrue("Stable Hz (${event.stableFrequencyHz}) should be near 440 Hz", abs(event.stableFrequencyHz!! - 440.0) <= 2.0)
    }

    // Scenario 12: Percussive / decaying sound -> ATTACK -> DECAY -> RELEASE -> COMPLETED without forced SUSTAIN
    @Test
    fun `scenario 12 - percussive decaying sound does not force sustain and measures decay rate`() {
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            SyntheticSignalGenerator.percussiveDecayTone(
                frequencyHz = 330.0,
                sampleRateHz = sampleRate,
                durationMs = 420.0,
                peakAmplitude = 0.72,
                attackMs = 4.0,
                decayTimeConstantMs = 110.0
            ),
            SyntheticSignalGenerator.silence(msToSamples(260.0))
        )

        val (steps, completed) = runPipeline(stream, startTimestampMs = 1000L)
        assertEquals(1, completed.size)
        val event = completed.first()
        assertEquals(EventLifecycleState.COMPLETED, event.lifecycleState)
        assertTrue("Percussive sound should enter DECAY", steps.any { it.currentState == EventLifecycleState.DECAY })
        assertEquals("Percussive decaying sound must NOT force SUSTAIN", 0.0, event.sustainedDurationMs, 0.001)
        assertNotNull("Decay rate (dB/sec) should be measured", event.decayRateDbPerSec)
        assertTrue("Decay rate (${event.decayRateDbPerSec}) should be positive", event.decayRateDbPerSec!! > 10.0f)
        assertTrue("Attack duration should be short (< 60 ms)", event.attackDurationMs < 60.0)
    }

    // Scenario 13: Sustained sound -> enters SUSTAIN with positive sustainedDurationMs
    @Test
    fun `scenario 13 - sustained constant-amplitude sound enters SUSTAIN state`() {
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            SyntheticSignalGenerator.sineWave(392.0, sampleRate, msToSamples(400.0), amplitude = 0.55),
            SyntheticSignalGenerator.silence(msToSamples(250.0))
        )

        val (steps, completed) = runPipeline(stream)
        assertEquals(1, completed.size)
        val event = completed.first()
        assertTrue("Sustained tone must pass through SUSTAIN", steps.any { it.currentState == EventLifecycleState.SUSTAIN })
        assertTrue("sustainedDurationMs (${event.sustainedDurationMs}) must be > 150 ms", event.sustainedDurationMs > 150.0)
        assertNotNull(event.stableFrequencyHz)
        assertTrue(abs(event.stableFrequencyHz!! - 392.0) <= 2.0)
    }

    // Scenario 14: Two consecutive events separated by silence -> 2 isolated events with unique IDs & isolated frequencies
    @Test
    fun `scenario 14 - two consecutive events separated by silence produce two isolated events`() {
        val gap = SyntheticSignalGenerator.silence(msToSamples(240.0))
        val ev1 = SyntheticSignalGenerator.percussiveDecayTone(261.63, sampleRate, 260.0, peakAmplitude = 0.65)
        val ev2 = SyntheticSignalGenerator.percussiveDecayTone(523.25, sampleRate, 260.0, peakAmplitude = 0.65)
        val stream = SyntheticSignalGenerator.concat(gap, ev1, gap, ev2, gap)

        val (_, completed) = runPipeline(stream, startTimestampMs = 1000L)
        assertEquals("Expected 2 completed events", 2, completed.size)
        val first = completed[0]
        val second = completed[1]

        assertNotEquals(first.eventId, second.eventId)
        assertTrue("Event 2 start must follow Event 1 end", second.startTimestampMs >= first.endTimestampMs!!)
        assertTrue("Event 1 Hz (${first.stableFrequencyHz}) should be near 261.63", abs(first.stableFrequencyHz!! - 261.63) <= 2.5)
        assertTrue("Event 2 Hz (${second.stableFrequencyHz}) should be near 523.25", abs(second.stableFrequencyHz!! - 523.25) <= 2.5)
    }

    // Scenario 15: Rapid consecutive attacks with overlapping resonance -> previous finalized as SUPERSEDED_BY_NEW_ONSET
    @Test
    fun `scenario 15 - overlapping re-attack finalizes prior event cleanly and starts new isolated event`() {
        val lead = msToSamples(180.0)
        val attack1 = SyntheticSignalGenerator.percussiveDecayTone(293.66, sampleRate, 520.0, peakAmplitude = 0.68, decayTimeConstantMs = 140.0)
        val attack2 = SyntheticSignalGenerator.percussiveDecayTone(440.0, sampleRate, 420.0, peakAmplitude = 0.72, decayTimeConstantMs = 130.0)

        var stream = SyntheticSignalGenerator.concat(SyntheticSignalGenerator.silence(lead), attack1)
        stream = SyntheticSignalGenerator.mixAtOffset(stream, attack2, lead + msToSamples(210.0))
        stream = SyntheticSignalGenerator.concat(stream, SyntheticSignalGenerator.silence(msToSamples(260.0)))

        val (_, completed) = runPipeline(stream, startTimestampMs = 1000L)
        assertEquals("Expected 2 segmented events across overlapping re-attack", 2, completed.size)

        val first = completed[0]
        val second = completed[1]
        assertEquals(EventCompletionReason.SUPERSEDED_BY_NEW_ONSET, first.completionReason)
        assertTrue(EventDiagnosticCode.OVERLAPPING_RE_ATTACK in first.diagnosticCodes)
        assertEquals(EventCompletionReason.SILENCE_GAP_REACHED, second.completionReason)
        assertTrue("Event 1 Hz (${first.stableFrequencyHz}) near 293.66 Hz", abs(first.stableFrequencyHz!! - 293.66) <= 4.0)
        assertTrue("Event 2 Hz (${second.stableFrequencyHz}) near 440.0 Hz", abs(second.stableFrequencyHz!! - 440.0) <= 4.0)
    }

    // Scenario 16: Ultra-short burst below minEventDurationMs -> discarded (zero valid events)
    @Test
    fun `scenario 16 - ultra-short burst below minEventDurationMs is discarded`() {
        val segmenterConfig = AudioEventSegmenterConfig(minEventDurationMs = 70.0, minSilenceGapMs = 90.0)
        val shortBurst = SyntheticSignalGenerator.sineWave(440.0, sampleRate, msToSamples(25.0), amplitude = 0.60)
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            shortBurst,
            SyntheticSignalGenerator.silence(msToSamples(220.0))
        )

        val (steps, completed) = runPipeline(stream, segmenterConfig = segmenterConfig)
        assertEquals("Ultra-short burst below minEventDurationMs must not be emitted as completed event", 0, completed.size)
        assertEquals(0, steps.last().totalValidEventCount)
    }

    // Scenario 17: Continuous silence -> remains IDLE, zero events
    @Test
    fun `scenario 17 - continuous silence remains IDLE with zero events`() {
        val (steps, completed) = runPipeline(SyntheticSignalGenerator.silence(msToSamples(800.0)))
        assertTrue(completed.isEmpty())
        assertTrue(steps.all { it.currentState == EventLifecycleState.IDLE && it.activeEvent == null })
        assertEquals(0, steps.last().totalValidEventCount)
    }

    // Scenario 18: Short interruption (< minSilenceGapMs) inside an event -> bridged as 1 event
    @Test
    fun `scenario 18 - short interruption shorter than minSilenceGapMs bridges into one single event`() {
        val segmenterConfig = AudioEventSegmenterConfig(minSilenceGapMs = 110.0)
        val segmenter = EnvelopeAudioEventSegmenter(segmenterConfig)

        fun syntheticOnset(
            tsMs: Long,
            isOnset: Boolean,
            active: Boolean,
            rmsAmp: Float,
            rmsDb: Float
        ): OnsetDetectionResult = OnsetDetectionResult(
            isOnset = isOnset,
            onsetType = if (isOnset) OnsetType.INITIAL_ATTACK else OnsetType.NONE,
            status = if (isOnset) OnsetDetectionStatus.ONSET_DETECTED else OnsetDetectionStatus.NO_ONSET,
            onsetTimestampMs = if (isOnset) tsMs else null,
            subFrameOffsetMs = 0.0,
            frameTimestampMs = tsMs,
            frameDurationMs = 23.0,
            rmsAmplitude = rmsAmp,
            peakAmplitude = (rmsAmp * 1.4f).coerceAtMost(1f),
            rmsDbfs = rmsDb,
            adaptiveNoiseFloorDbfs = -65f,
            energyDeltaDb = 0f,
            positiveSpectralFlux = 0f,
            spectralFluxRatio = 0f,
            spectralFlatness = 0.02f,
            crestFactor = 1.4f,
            onsetStrength = if (isOnset) 0.8f else 0f,
            isSignalActive = active,
            clippingDetected = false,
            clippedSampleRatio = 0f,
            isReliable = true,
            processingDurationMicros = 50L,
            diagnosticMessageFa = ""
        )

        val completed = mutableListOf<AudioEvent>()
        var ts = 1000L
        // 1. Initial attack + 4 active frames (~115 ms)
        for (i in 0 until 5) {
            segmenter.processFrame(syntheticOnset(ts, isOnset = (i == 0), active = true, rmsAmp = 0.45f, rmsDb = -7f), null)
                .newlyCompletedEvent?.let { completed.add(it) }
            ts += 23L
        }
        // 2. Brief 2-frame interruption (~46 ms < 110 ms minSilenceGapMs)
        for (i in 0 until 2) {
            val step = segmenter.processFrame(syntheticOnset(ts, isOnset = false, active = false, rmsAmp = 0.001f, rmsDb = -60f), null)
            assertEquals(EventLifecycleState.RELEASE, step.currentState)
            step.newlyCompletedEvent?.let { completed.add(it) }
            ts += 23L
        }
        assertTrue("Event must NOT have closed during brief interruption", completed.isEmpty())

        // 3. Resume active signal without new onset (~115 ms)
        for (i in 0 until 5) {
            segmenter.processFrame(syntheticOnset(ts, isOnset = false, active = true, rmsAmp = 0.40f, rmsDb = -8f), null)
                .newlyCompletedEvent?.let { completed.add(it) }
            ts += 23L
        }
        // 4. Long silence (>= 110 ms -> 6 frames = 138 ms) -> closes cleanly as 1 bridged event
        for (i in 0 until 6) {
            segmenter.processFrame(syntheticOnset(ts, isOnset = false, active = false, rmsAmp = 0.0001f, rmsDb = -80f), null)
                .newlyCompletedEvent?.let { completed.add(it) }
            ts += 23L
        }

        assertEquals("Short interruption must keep event unified as 1 completed event", 1, completed.size)
        val ev = completed.first()
        assertEquals(EventLifecycleState.COMPLETED, ev.lifecycleState)
        assertTrue(
            "Event must record SHORT_INTERRUPTION_BRIDGED diagnostic",
            EventDiagnosticCode.SHORT_INTERRUPTION_BRIDGED in ev.diagnosticCodes
        )
    }

    // Scenario 19: Severe clipping event -> marked INVALID with isReliable = false, never counted as valid
    @Test
    fun `scenario 19 - severely clipped event is marked INVALID and never reported as reliable`() {
        val clippedTone = SyntheticSignalGenerator.sineWave(440.0, sampleRate, msToSamples(260.0), amplitude = 2.8)
        val stream = SyntheticSignalGenerator.concat(
            SyntheticSignalGenerator.silence(msToSamples(200.0)),
            clippedTone,
            SyntheticSignalGenerator.silence(msToSamples(240.0))
        )

        val (steps, completed) = runPipeline(stream)
        assertEquals("Severely clipped burst should finish as 1 INVALID event record", 1, completed.size)
        val invalidEvent = completed.first()
        assertEquals(EventLifecycleState.INVALID, invalidEvent.lifecycleState)
        assertEquals(EventCompletionReason.INVALID_SIGNAL, invalidEvent.completionReason)
        assertFalse("INVALID event must have isReliable == false", invalidEvent.reliability.isReliable)
        assertFalse(invalidEvent.isValid)
        assertTrue(EventDiagnosticCode.SEVERE_CLIPPING in invalidEvent.diagnosticCodes)
        assertEquals("Invalid clipped events must not increment totalValidEventCount", 0, steps.last().totalValidEventCount)
        assertEquals(1, steps.last().totalInvalidEventCount)
    }

    // Accuracy & boundary telemetry benchmark over a 5-event sequence
    @Test
    fun `benchmark - multi-event segmentation accuracy and boundary timing`() {
        val gap = SyntheticSignalGenerator.silence(msToSamples(220.0))
        val freqs = listOf(220.0, 330.0, 440.0, 587.33, 783.99)
        val parts = mutableListOf(gap)
        val expectedStarts = mutableListOf<Long>()
        var cursorMs = 1000L + 220L
        freqs.forEach { hz ->
            expectedStarts.add(cursorMs)
            parts.add(SyntheticSignalGenerator.percussiveDecayTone(hz, sampleRate, 260.0, peakAmplitude = 0.65))
            parts.add(gap)
            cursorMs += 260L + 220L
        }
        val stream = SyntheticSignalGenerator.concat(*parts.toTypedArray())
        val (_, completed) = runPipeline(stream, startTimestampMs = 1000L)

        assertEquals(freqs.size, completed.size)
        val startErrorsMs = completed.zip(expectedStarts).map { (ev, exp) -> abs(ev.startTimestampMs - exp) }
        val freqErrorsHz = completed.zip(freqs).map { (ev, hz) -> abs((ev.stableFrequencyHz ?: 0.0) - hz) }

        println(
            "BENCHMARK_SEGMENT: expected=${freqs.size} detected=${completed.size} " +
                "max_start_err_ms=${startErrorsMs.maxOrNull()} avg_start_err_ms=${"%.1f".format(java.util.Locale.US, startErrorsMs.average())} " +
                "max_hz_err=${"%.2f".format(java.util.Locale.US, freqErrorsHz.maxOrNull() ?: 0.0)}"
        )

        assertTrue((startErrorsMs.maxOrNull() ?: 999L) <= 35L)
        assertTrue((freqErrorsHz.maxOrNull() ?: 99.0) <= 3.0)
    }
}
