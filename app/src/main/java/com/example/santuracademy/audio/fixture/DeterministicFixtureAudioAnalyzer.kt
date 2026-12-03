package com.example.santuracademy.audio.fixture

import com.example.santuracademy.audio.AudioEventProcessor
import com.example.santuracademy.audio.AudioFrame
import com.example.santuracademy.audio.FrequencyAnalysisStatus
import com.example.santuracademy.audio.FrequencyAnalyzer
import com.example.santuracademy.audio.SignalDiagnosticsAnalyzer
import com.example.santuracademy.audio.YinFrequencyAnalyzer
import kotlin.math.max

/**
 * Phase 2-E Task C: Deterministic Offline Audio Fixture Replay & Diagnostic Analyzer.
 *
 * Slices a validated [LoadedAudioFixture] into deterministic [AudioFrame] windows and runs them
 * through the exact production signal diagnostics, fundamental frequency estimation, and onset/event
 * pipelines without touching live microphone capture, Room storage, or musical note mappings.
 *
 * Uses fresh per-run analyzer instances via factories so repeated runs on the same fixture are
 * 100% deterministic and state-isolated.
 */
class DeterministicFixtureAudioAnalyzer(
    private val diagnosticsFactory: () -> SignalDiagnosticsAnalyzer = { SignalDiagnosticsAnalyzer() },
    private val frequencyAnalyzerFactory: () -> FrequencyAnalyzer = { YinFrequencyAnalyzer() },
    private val eventProcessorFactory: () -> AudioEventProcessor = { AudioEventProcessor() }
) {

    fun analyze(
        fixture: LoadedAudioFixture,
        frameSize: Int = DEFAULT_FRAME_SIZE,
        hopSize: Int = frameSize
    ): AudioFixtureAnalysisSummary {
        require(frameSize >= MIN_FRAME_SIZE) { "frameSize ($frameSize) must be >= $MIN_FRAME_SIZE" }
        require(hopSize in 1..frameSize) { "hopSize ($hopSize) must be within 1..$frameSize" }

        val diagnostics = diagnosticsFactory().apply { reset() }
        val frequencyAnalyzer = frequencyAnalyzerFactory()
        val eventProcessor = eventProcessorFactory().apply { reset() }

        val pcm = fixture.pcmSamples
        val sampleRate = fixture.metadata.sampleRateHz
        val sessionId = "fixture_${fixture.metadata.fixtureName}"

        val validHzValues = ArrayList<Double>()
        val onsetTimestamps = ArrayList<Long>()
        var confidenceSum = 0.0
        var clippedFrames = 0
        var maxRmsDbfs: Float? = null
        var maxPeakDbfs: Float? = null
        var lastNoiseFloorDbfs: Float? = null
        var totalProcessingMicros = 0L
        var maxProcessingMicros = 0L
        var frameCount = 0
        var lastCompletedEventCount = 0

        var startIdx = 0
        var seq = 0L
        while (startIdx < pcm.size) {
            val remaining = pcm.size - startIdx
            val currentLen = minOf(frameSize, remaining)
            // Skip tiny trailing remainder that cannot be meaningfully analyzed if we already processed full frames
            if (frameCount > 0 && currentLen < MIN_TRAILING_FRAME_SAMPLES) {
                break
            }

            val slice = if (currentLen == frameSize) {
                pcm.copyOfRange(startIdx, startIdx + frameSize)
            } else {
                // Zero-pad only if the entire fixture is shorter than frameSize (still bounded & honest)
                ShortArray(currentLen) { idx -> pcm[startIdx + idx] }
            }

            val timestampMs = ((startIdx.toDouble() / sampleRate.toDouble()) * 1000.0).toLong()
            val stats = SignalDiagnosticsAnalyzer.computeSampleStats(slice, slice.size)
            val frame = AudioFrame(
                sequenceNumber = seq++,
                timestampMs = timestampMs,
                sampleRateHz = sampleRate,
                pcmSamples = slice,
                rmsAmplitude = stats.rmsAmplitude,
                peakAmplitude = stats.peakAmplitude,
                channelCount = fixture.metadata.channelCount,
                sampleFormat = fixture.metadata.sampleFormat,
                sampleCount = slice.size,
                sessionId = sessionId
            )

            val t0 = System.nanoTime()
            val diag = diagnostics.analyzeFrame(frame)
            val freq = frequencyAnalyzer.analyzeFrame(frame)
            val eventState = eventProcessor.processFrame(frame, freq)
            val elapsedMicros = max(0L, (System.nanoTime() - t0) / 1000L)

            totalProcessingMicros += elapsedMicros
            if (elapsedMicros > maxProcessingMicros) maxProcessingMicros = elapsedMicros

            if (diag.clippingDetected) clippedFrames += 1
            diag.rmsDb?.let { db ->
                maxRmsDbfs = maxRmsDbfs?.let { max(it, db) } ?: db
            }
            diag.peakDb?.let { db ->
                maxPeakDbfs = maxPeakDbfs?.let { max(it, db) } ?: db
            }
            if (diag.noiseFloorEstimateDb != null) {
                lastNoiseFloorDbfs = diag.noiseFloorEstimateDb
            }

            confidenceSum += freq.confidence.toDouble()
            if (freq.status == FrequencyAnalysisStatus.VALID && freq.estimatedFrequencyHz != null) {
                validHzValues.add(freq.estimatedFrequencyHz)
            }
            if (eventState.latestOnset.isOnset) {
                onsetTimestamps.add(eventState.latestOnset.onsetTimestampMs ?: timestampMs)
            }
            lastCompletedEventCount = eventState.totalDetectedEvents

            frameCount += 1
            if (startIdx + frameSize >= pcm.size) break
            startIdx += hopSize
        }

        // Flush any trailing active event at end of fixture so completedEventCount reflects the full clip
        val flushed = eventProcessor.eventSegmenter.flushActiveEvent()
        val finalCompletedEvents = if (flushed != null && flushed.isValid) {
            lastCompletedEventCount + 1
        } else {
            lastCompletedEventCount
        }

        val sortedHz = validHzValues.sorted()
        val medianHz = if (sortedHz.isEmpty()) {
            null
        } else {
            val mid = sortedHz.size / 2
            if (sortedHz.size % 2 == 1) sortedHz[mid] else (sortedHz[mid - 1] + sortedHz[mid]) / 2.0
        }

        val safeFrames = frameCount.coerceAtLeast(1)
        return AudioFixtureAnalysisSummary(
            fixtureName = fixture.metadata.fixtureName,
            sampleRateHz = sampleRate,
            channelCount = fixture.metadata.channelCount,
            bitDepth = fixture.metadata.bitDepth,
            durationMs = fixture.metadata.durationMs,
            frameSize = frameSize,
            hopSize = hopSize,
            totalFrames = frameCount,
            validFrequencyFrames = validHzValues.size,
            medianFrequencyHz = medianHz,
            meanFrequencyHz = validHzValues.takeIf { it.isNotEmpty() }?.average(),
            minFrequencyHz = sortedHz.firstOrNull(),
            maxFrequencyHz = sortedHz.lastOrNull(),
            meanConfidence = (confidenceSum / safeFrames.toDouble()).toFloat().coerceIn(0f, 1f),
            detectedOnsetCount = onsetTimestamps.size,
            detectedOnsetTimestampsMs = onsetTimestamps.toList(),
            completedEventCount = finalCompletedEvents,
            clippingDetected = clippedFrames > 0,
            clippedFrameCount = clippedFrames,
            maxRmsDbfs = maxRmsDbfs,
            maxPeakDbfs = maxPeakDbfs,
            estimatedNoiseFloorDbfs = lastNoiseFloorDbfs,
            avgProcessingMicros = totalProcessingMicros.toDouble() / safeFrames.toDouble(),
            maxProcessingMicros = maxProcessingMicros
        )
    }

    companion object {
        const val DEFAULT_FRAME_SIZE = 2048
        const val MIN_FRAME_SIZE = 256
        const val MIN_TRAILING_FRAME_SAMPLES = 256
    }
}
