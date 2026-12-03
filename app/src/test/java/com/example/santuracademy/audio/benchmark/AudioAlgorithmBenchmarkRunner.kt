package com.example.santuracademy.audio.benchmark

import com.example.santuracademy.assessment.DefaultTuningAssessmentEngine
import com.example.santuracademy.audio.FrequencyAnalysisStatus
import com.example.santuracademy.audio.fixture.AudioFixtureLoadResult
import com.example.santuracademy.audio.fixture.WavPcmFixtureLoader
import java.lang.management.ManagementFactory
import kotlin.math.abs

/**
 * Clean-room benchmark runner evaluating any pluggable list of [FrequencyEstimatorCandidate]s
 * and [OnsetDetectorCandidate]s across deterministic [SyntheticBenchmarkCase]s.
 *
 * Records:
 * - Frequency error (Hz and cents)
 * - Detection latency (ms)
 * - False positive count & rate
 * - Missed onset count & rate
 * - Confidence behavior (mean, min, max, voiced ratio)
 * - Processing time (average & max microseconds per frame)
 * - Measured per-frame thread memory allocation (bytes/frame) when supported by the host JVM
 * - Invalid/truncated WAV fixture loader validation timing & rejection behavior
 */
class AudioAlgorithmBenchmarkRunner {

    fun runSuite(
        cases: List<SyntheticBenchmarkCase>,
        frequencyCandidates: List<FrequencyEstimatorCandidate>,
        onsetCandidates: List<OnsetDetectorCandidate>,
        fixtureSamples: List<Pair<String, ByteArray>> = emptyList()
    ): BenchmarkSuiteReport {
        val frequencyMetrics = mutableListOf<FrequencyBenchmarkCaseMetrics>()
        val onsetMetrics = mutableListOf<OnsetBenchmarkCaseMetrics>()

        for (candidate in frequencyCandidates) {
            for (case in cases) {
                frequencyMetrics.add(runFrequencyCase(candidate, case))
            }
        }

        for (candidate in onsetCandidates) {
            for (case in cases) {
                onsetMetrics.add(runOnsetCase(candidate, case))
            }
        }

        val fixtureMetrics = if (fixtureSamples.isNotEmpty()) {
            runFixtureValidationSuite(fixtureSamples)
        } else {
            emptyList()
        }

        return BenchmarkSuiteReport(
            dataDomain = BenchmarkDataDomain.SYNTHETIC_LABORATORY,
            frequencyResults = frequencyMetrics,
            onsetResults = onsetMetrics,
            fixtureValidationResults = fixtureMetrics
        )
    }

    fun runFixtureValidationSuite(
        fixtureSamples: List<Pair<String, ByteArray>>,
        loader: WavPcmFixtureLoader = WavPcmFixtureLoader()
    ): List<BenchmarkFixtureValidationMetrics> {
        return fixtureSamples.map { (caseId, rawBytes) ->
            val startNs = System.nanoTime()
            val result = loader.loadFromBytes(rawBytes, fixtureName = caseId)
            val elapsedMicros = (System.nanoTime() - startNs) / 1000L
            when (result) {
                is AudioFixtureLoadResult.Success -> BenchmarkFixtureValidationMetrics(
                    fixtureCaseId = caseId,
                    accepted = true,
                    errorCodeName = null,
                    elapsedMicros = elapsedMicros
                )
                is AudioFixtureLoadResult.Failure -> BenchmarkFixtureValidationMetrics(
                    fixtureCaseId = caseId,
                    accepted = false,
                    errorCodeName = result.errorCode.name,
                    elapsedMicros = elapsedMicros
                )
            }
        }
    }

    private fun runFrequencyCase(
        candidate: FrequencyEstimatorCandidate,
        case: SyntheticBenchmarkCase
    ): FrequencyBenchmarkCaseMetrics {
        val estimatedHzList = mutableListOf<Double>()
        val absErrorsHz = mutableListOf<Double>()
        val absErrorsCents = mutableListOf<Double>()
        val confidences = mutableListOf<Double>()
        var unreliableCount = 0
        var totalMicros = 0L
        var maxMicros = 0L

        val allocBefore = currentThreadAllocatedBytesOrNull()
        for (i in case.frames.indices) {
            val frame = case.frames[i]
            val ts = case.frameTimestampsMs[i]
            val startNs = System.nanoTime()
            val result = candidate.estimate(frame, case.sampleRateHz, ts)
            val elapsedMicros = (System.nanoTime() - startNs) / 1000L

            totalMicros += elapsedMicros
            if (elapsedMicros > maxMicros) maxMicros = elapsedMicros
            confidences.add(result.confidence.toDouble())

            if (result.reliability.clippingDetected ||
                result.status == FrequencyAnalysisStatus.NOISY_SIGNAL ||
                result.status == FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY
            ) {
                unreliableCount++
            }

            val estHz = result.estimatedFrequencyHz
            if (estHz != null && estHz.isFinite() && estHz > 0.0) {
                estimatedHzList.add(estHz)
                val targetHz = case.expectedFrequencyHz
                if (targetHz != null && targetHz > 0.0) {
                    absErrorsHz.add(abs(estHz - targetHz))
                    absErrorsCents.add(abs(DefaultTuningAssessmentEngine.computeCentsDeviation(estHz, targetHz)))
                }
            }
        }
        val allocAfter = currentThreadAllocatedBytesOrNull()
        val totalFrames = case.frames.size.coerceAtLeast(1)
        val allocPerFrame = if (allocBefore != null && allocAfter != null && allocAfter >= allocBefore) {
            (allocAfter - allocBefore) / totalFrames.toLong()
        } else {
            null
        }

        return FrequencyBenchmarkCaseMetrics(
            candidateId = candidate.candidateId,
            family = candidate.family,
            caseId = case.caseId,
            scenarioType = case.scenarioType,
            sampleRateHz = case.sampleRateHz,
            frameSize = case.frameSize,
            totalFrames = case.frames.size,
            voicedFrames = estimatedHzList.size,
            voicedFrameRatio = estimatedHzList.size.toDouble() / totalFrames.toDouble(),
            meanEstimatedHz = estimatedHzList.takeIf { it.isNotEmpty() }?.average(),
            meanAbsoluteErrorHz = absErrorsHz.takeIf { it.isNotEmpty() }?.average(),
            maxAbsoluteErrorHz = absErrorsHz.maxOrNull(),
            meanAbsoluteErrorCents = absErrorsCents.takeIf { it.isNotEmpty() }?.average(),
            meanConfidence = confidences.takeIf { it.isNotEmpty() }?.average() ?: 0.0,
            minConfidence = confidences.minOrNull() ?: 0.0,
            maxConfidence = confidences.maxOrNull() ?: 0.0,
            unreliableFrameCount = unreliableCount,
            avgProcessingMicros = totalMicros.toDouble() / totalFrames.toDouble(),
            maxProcessingMicros = maxMicros,
            estimatedAllocatedBytesPerFrame = allocPerFrame
        )
    }

    private fun runOnsetCase(
        candidate: OnsetDetectorCandidate,
        case: SyntheticBenchmarkCase
    ): OnsetBenchmarkCaseMetrics {
        candidate.reset()
        val detectedTimestamps = mutableListOf<Double>()
        var unreliableCount = 0
        var totalMicros = 0L
        var maxMicros = 0L

        val allocBefore = currentThreadAllocatedBytesOrNull()
        for (i in case.frames.indices) {
            val frame = case.frames[i]
            val ts = case.frameTimestampsMs[i]
            val startNs = System.nanoTime()
            val result = candidate.processFrame(frame, case.sampleRateHz, ts)
            val elapsedMicros = (System.nanoTime() - startNs) / 1000L

            totalMicros += elapsedMicros
            if (elapsedMicros > maxMicros) maxMicros = elapsedMicros
            if (!result.isReliable && result.clippingDetected) {
                unreliableCount++
            }
            if (result.isOnset) {
                val preciseTs = (result.onsetTimestampMs ?: ts).toDouble() + result.subFrameOffsetMs
                detectedTimestamps.add(preciseTs)
            }
        }
        val allocAfter = currentThreadAllocatedBytesOrNull()

        // Greedy nearest-neighbor matching within onsetMatchWindowMs
        val usedDetectedIndices = mutableSetOf<Int>()
        val latenciesMs = mutableListOf<Double>()

        for (expectedTs in case.expectedOnsetTimestampsMs) {
            var bestIdx = -1
            var bestAbsDiff = Double.MAX_VALUE
            for (idx in detectedTimestamps.indices) {
                if (idx in usedDetectedIndices) continue
                val diff = abs(detectedTimestamps[idx] - expectedTs.toDouble())
                if (diff <= case.onsetMatchWindowMs && diff < bestAbsDiff) {
                    bestAbsDiff = diff
                    bestIdx = idx
                }
            }
            if (bestIdx >= 0) {
                usedDetectedIndices.add(bestIdx)
                latenciesMs.add(detectedTimestamps[bestIdx] - expectedTs.toDouble())
            }
        }

        val expectedCount = case.expectedOnsetTimestampsMs.size
        val matchedCount = usedDetectedIndices.size
        val missedCount = (expectedCount - matchedCount).coerceAtLeast(0)
        val falsePositiveCount = (detectedTimestamps.size - matchedCount).coerceAtLeast(0)
        val totalFrames = case.frames.size.coerceAtLeast(1)
        val allocPerFrame = if (allocBefore != null && allocAfter != null && allocAfter >= allocBefore) {
            (allocAfter - allocBefore) / totalFrames.toLong()
        } else {
            null
        }

        return OnsetBenchmarkCaseMetrics(
            candidateId = candidate.candidateId,
            family = candidate.family,
            caseId = case.caseId,
            scenarioType = case.scenarioType,
            sampleRateHz = case.sampleRateHz,
            frameSize = case.frameSize,
            totalFrames = case.frames.size,
            expectedOnsetCount = expectedCount,
            detectedOnsetCount = detectedTimestamps.size,
            matchedOnsetCount = matchedCount,
            missedOnsetCount = missedCount,
            falsePositiveCount = falsePositiveCount,
            missedOnsetRate = if (expectedCount == 0) 0.0 else missedCount.toDouble() / expectedCount.toDouble(),
            falsePositiveRate = falsePositiveCount.toDouble() / totalFrames.toDouble(),
            meanDetectionLatencyMs = latenciesMs.takeIf { it.isNotEmpty() }?.average(),
            maxAbsDetectionLatencyMs = latenciesMs.maxOfOrNull { abs(it) },
            unreliableFrameCount = unreliableCount,
            avgProcessingMicros = totalMicros.toDouble() / totalFrames.toDouble(),
            maxProcessingMicros = maxMicros,
            estimatedAllocatedBytesPerFrame = allocPerFrame
        )
    }

    companion object {
        private fun currentThreadAllocatedBytesOrNull(): Long? {
            return runCatching {
                val bean = ManagementFactory.getThreadMXBean()
                val method = bean.javaClass.methods.firstOrNull {
                    it.name == "getCurrentThreadAllocatedBytes" && it.parameterCount == 0
                } ?: return@runCatching null
                val bytes = method.invoke(bean) as? Long ?: return@runCatching null
                if (bytes >= 0L) bytes else null
            }.getOrNull()
        }
    }
}
