package com.example.santuracademy.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Phase 2-A Unit Tests for AudioFrame invariants and SignalDiagnosticsAnalyzer math.
 */
class AudioFrameAndDiagnosticsTest {

    @Test
    fun `AudioFrame validates invariants, duration, bit depth, and defensive copy isolation`() {
        val raw = ShortArray(2048) { if (it % 2 == 0) 4000 else -4000 }
        val frame = AudioFrame(
            sequenceNumber = 7L,
            timestampMs = 1_700_000_000_000L,
            sampleRateHz = 44100,
            pcmSamples = raw,
            rmsAmplitude = 4000f / 32768f,
            peakAmplitude = 4000f / 32768f,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            sampleCount = 2048,
            sessionId = "rec_test_session"
        )

        assertEquals(16, frame.bitDepth)
        assertEquals(2048, frame.sampleCount)
        assertEquals(46.4399, frame.durationMs, 0.01)

        val copy = frame.copySamples()
        copy[0] = 32767
        assertEquals(4000.toShort(), frame.pcmSamples[0])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `AudioFrame rejects zero sampleCount`() {
        AudioFrame(
            sequenceNumber = 0L,
            timestampMs = 0L,
            sampleRateHz = 44100,
            pcmSamples = ShortArray(16),
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            sampleCount = 0
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `AudioFrame rejects blank sessionId`() {
        AudioFrame(
            sequenceNumber = 0L,
            timestampMs = 0L,
            sampleRateHz = 44100,
            pcmSamples = ShortArray(16),
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            sessionId = "   "
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `AudioFrame rejects NaN amplitude`() {
        AudioFrame(
            sequenceNumber = 0L,
            timestampMs = 0L,
            sampleRateHz = 44100,
            pcmSamples = ShortArray(16),
            rmsAmplitude = Float.NaN,
            peakAmplitude = 0f
        )
    }

    @Test
    fun `computeSampleStats accurately calculates RMS and peak for sine wave and handles Short MIN_VALUE safely`() {
        // 1. Half-scale sine wave: peak ~0.5 (-6.02 dBFS), RMS ~0.5 / sqrt(2) = 0.35355 (-9.03 dBFS)
        val n = 4410
        val sine = ShortArray(n) { i ->
            (16384.0 * sin(2.0 * PI * 440.0 * i / 44100.0)).roundToInt().toShort()
        }
        val sineStats = SignalDiagnosticsAnalyzer.computeSampleStats(sine)
        assertEquals(0.5f, sineStats.peakAmplitude, 0.005f)
        assertEquals(0.35355f, sineStats.rmsAmplitude, 0.005f)
        assertFalse(sineStats.clippingDetected)
        assertEquals(0, sineStats.clippedSampleCount)

        val rmsDbfs = SignalDiagnosticsAnalyzer.amplitudeToDbfs(sineStats.rmsAmplitude)
        val peakDbfs = SignalDiagnosticsAnalyzer.amplitudeToDbfs(sineStats.peakAmplitude)
        assertEquals(-9.03f, rmsDbfs, 0.15f)
        assertEquals(-6.02f, peakDbfs, 0.15f)

        // 2. Short.MIN_VALUE (-32768) must not overflow abs() and must trigger full-scale clipping
        val minValSamples = ShortArray(64) { if (it < 4) Short.MIN_VALUE else 0 }
        val minStats = SignalDiagnosticsAnalyzer.computeSampleStats(minValSamples)
        assertEquals(1.0f, minStats.peakAmplitude, 0.0001f)
        assertTrue(minStats.clippingDetected)
        assertEquals(4, minStats.clippedSampleCount)
        assertEquals(0.0f, SignalDiagnosticsAnalyzer.amplitudeToDbfs(minStats.peakAmplitude), 0.001f)
    }

    @Test
    fun `analyzer detects silence and flags unexpected silence after consecutive threshold`() {
        val analyzer = SignalDiagnosticsAnalyzer(
            DiagnosticsThresholds(unexpectedSilenceFrames = 4)
        )
        val silence = ShortArray(512) { 0 }

        repeat(3) {
            val diag = analyzer.analyzeSamples(silence)
            assertEquals(SignalActivityState.SILENCE, diag.activityState)
            assertEquals(SignalQuality.SILENCE, diag.signalQuality)
            assertEquals(-96.0f, diag.rmsDb!!, 0.01f)
            assertFalse(diag.unexpectedSilenceDetected)
            assertFalse(diag.isInputUsable)
        }

        val fourth = analyzer.analyzeSamples(silence)
        assertTrue(fourth.unexpectedSilenceDetected)
        assertEquals(4, fourth.consecutiveSilentFrames)
        assertEquals(CalibrationStatus.NEEDS_ADJUSTMENT, fourth.calibrationStatus)
    }

    @Test
    fun `analyzer classifies low input, normal usable input, readiness, clipping, and reset`() {
        val analyzer = SignalDiagnosticsAnalyzer(
            DiagnosticsThresholds(requiredUsableFramesForReady = 3)
        )

        // Quiet room noise baseline (-55 dBFS, ~58 PCM)
        val quietRoom = ShortArray(512) { if (it % 2 == 0) 58 else -58 }
        val lowDiag = analyzer.analyzeSamples(quietRoom)
        assertEquals(SignalActivityState.LOW_INPUT, lowDiag.activityState)
        assertEquals(SignalQuality.TOO_QUIET, lowDiag.signalQuality)
        assertFalse(lowDiag.isInputUsable)
        assertNotNull(lowDiag.noiseFloorEstimateDb)
        assertTrue(lowDiag.measurementScaleNoteFa.contains("dBFS"))

        // Balanced musical signal (~-18 dBFS, ~4120 PCM)
        val balanced = ShortArray(512) { if (it % 2 == 0) 4120 else -4120 }
        val frame1 = analyzer.analyzeSamples(balanced)
        assertEquals(SignalActivityState.NORMAL_INPUT, frame1.activityState)
        assertEquals(SignalQuality.OPTIMAL, frame1.signalQuality)
        assertTrue(frame1.isInputUsable)
        assertEquals(CalibrationStatus.CALIBRATING, frame1.calibrationStatus)

        analyzer.analyzeSamples(balanced)
        val frame3 = analyzer.analyzeSamples(balanced)
        assertEquals(3, frame3.usableFrameCount)
        assertEquals(CalibrationStatus.READY, frame3.calibrationStatus)

        // Clipping burst (>= 32440)
        val clipped = ShortArray(512) { if (it < 10) 32700 else 2000 }
        val clipDiag = analyzer.analyzeSamples(clipped)
        assertTrue(clipDiag.clippingDetected)
        assertEquals(10, clipDiag.clippedSampleCount)
        assertEquals(SignalActivityState.CLIPPING, clipDiag.activityState)
        assertFalse(clipDiag.isInputUsable)
        assertEquals(CalibrationStatus.NEEDS_ADJUSTMENT, clipDiag.calibrationStatus)

        // Reset clears internal state
        val resetDiag = analyzer.reset()
        assertEquals(SignalActivityState.INACTIVE, resetDiag.activityState)
        assertEquals(CalibrationStatus.NOT_STARTED, resetDiag.calibrationStatus)
        assertNull(resetDiag.rmsDb)
        assertNull(resetDiag.noiseFloorEstimateDb)
        assertEquals(0, resetDiag.usableFrameCount)
    }

    @Test
    fun `analyzer flags high ambient digital noise floor when room baseline exceeds threshold`() {
        val analyzer = SignalDiagnosticsAnalyzer(
            DiagnosticsThresholds(
                highNoiseFloorDbfsThreshold = -32.0f,
                minFramesForHighNoise = 4
            )
        )
        // Sustained loud room noise (~-20 dBFS, ~3277 PCM) across 4 consecutive frames
        val noisyRoom = ShortArray(512) { if (it % 2 == 0) 3277 else -3277 }
        var diag = analyzer.analyzeSamples(noisyRoom)
        repeat(3) {
            diag = analyzer.analyzeSamples(noisyRoom)
        }

        assertTrue(diag.highNoiseDetected)
        assertEquals(SignalActivityState.HIGH_NOISE, diag.activityState)
        assertEquals(SignalQuality.HIGH_NOISE, diag.signalQuality)
        assertFalse(diag.isInputUsable)
        assertEquals(CalibrationStatus.NEEDS_ADJUSTMENT, diag.calibrationStatus)
    }
}
