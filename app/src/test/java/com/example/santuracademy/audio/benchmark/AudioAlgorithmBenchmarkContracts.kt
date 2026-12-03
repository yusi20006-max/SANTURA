package com.example.santuracademy.audio.benchmark

import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyAnalyzer
import com.example.santuracademy.audio.HybridSpectralEnergyOnsetDetector
import com.example.santuracademy.audio.OnsetDetectionResult
import com.example.santuracademy.audio.OnsetDetector
import com.example.santuracademy.audio.YinFrequencyAnalyzer

/**
 * Phase 2-D: Independent, Clean-Room Algorithm Benchmark Preparation Contracts.
 *
 * Allows future clean-room implementations of alternative pitch estimators (e.g. FastYin, YINFFT)
 * and onset detectors (e.g. Complex-Domain, HFC, Spectral Flux) to be compared head-to-head
 * against SANTURA's current engines without introducing GPL/AGPL dependencies or copied code.
 */

enum class FrequencyAlgorithmFamily {
    YIN_CURRENT,
    FAST_YIN_REFERENCE,
    YINFFT_REFERENCE,
    CUSTOM
}

enum class OnsetAlgorithmFamily {
    HYBRID_SPECTRAL_ENERGY_CURRENT,
    COMPLEX_DOMAIN_REFERENCE,
    HFC_REFERENCE,
    SPECTRAL_FLUX_REFERENCE,
    CUSTOM
}

enum class BenchmarkDataDomain {
    SYNTHETIC_LABORATORY,
    REAL_INSTRUMENT_FIELD_RECORDING
}

enum class BenchmarkSignalScenarioType {
    PURE_SINE,
    HARMONIC_RICH,
    HARMONIC_INTERFERENCE,
    AMPLITUDE_VARIATION,
    DECAYING_PERCUSSIVE,
    VARIABLE_ATTACK_DURATION,
    BACKGROUND_NOISE,
    FREQUENCY_DRIFT,
    SIMULTANEOUS_MULTI_TONE,
    WEAK_AND_STRONG_ATTACKS,
    SILENCE,
    CLIPPING
}

interface FrequencyEstimatorCandidate {
    val candidateId: String
    val family: FrequencyAlgorithmFamily
    val description: String

    fun estimate(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long
    ): FrequencyAnalysisResult
}

interface OnsetDetectorCandidate {
    val candidateId: String
    val family: OnsetAlgorithmFamily
    val description: String

    fun processFrame(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long
    ): OnsetDetectionResult

    fun reset()
}

class YinFrequencyAnalyzerCandidate(
    private val analyzer: FrequencyAnalyzer = YinFrequencyAnalyzer()
) : FrequencyEstimatorCandidate {
    override val candidateId: String = analyzer.analyzerId
    override val family: FrequencyAlgorithmFamily = FrequencyAlgorithmFamily.YIN_CURRENT
    override val description: String = "Current SANTURA Radix-2 FFT accelerated YIN estimator (Phase 2-B)"

    override fun estimate(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long
    ): FrequencyAnalysisResult = analyzer.analyzeSamples(
        samples = samples,
        sampleRateHz = sampleRateHz,
        timestampMs = timestampMs
    )
}

class HybridSpectralEnergyOnsetCandidate(
    private val detectorFactory: () -> OnsetDetector = { HybridSpectralEnergyOnsetDetector() }
) : OnsetDetectorCandidate {
    private var detector: OnsetDetector = detectorFactory()

    override val candidateId: String = detector.detectorId
    override val family: OnsetAlgorithmFamily = OnsetAlgorithmFamily.HYBRID_SPECTRAL_ENERGY_CURRENT
    override val description: String = "Current SANTURA adaptive energy + positive log-spectral flux detector (Phase 2-C)"

    override fun processFrame(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long
    ): OnsetDetectionResult = detector.processSamples(
        samples = samples,
        sampleRateHz = sampleRateHz,
        timestampMs = timestampMs
    )

    override fun reset() {
        detector = detectorFactory()
        detector.reset()
    }
}

data class SyntheticBenchmarkCase(
    val caseId: String,
    val scenarioType: BenchmarkSignalScenarioType,
    val sampleRateHz: Int,
    val frameSize: Int,
    val frames: List<ShortArray>,
    val frameTimestampsMs: List<Long>,
    val expectedFrequencyHz: Double? = null,
    val expectedOnsetTimestampsMs: List<Long> = emptyList(),
    val onsetMatchWindowMs: Double = 95.0,
    val expectZeroOnsets: Boolean = false,
    val notes: String = ""
)

data class FrequencyBenchmarkCaseMetrics(
    val candidateId: String,
    val family: FrequencyAlgorithmFamily,
    val caseId: String,
    val scenarioType: BenchmarkSignalScenarioType,
    val sampleRateHz: Int,
    val frameSize: Int,
    val totalFrames: Int,
    val voicedFrames: Int,
    val voicedFrameRatio: Double,
    val meanEstimatedHz: Double?,
    val meanAbsoluteErrorHz: Double?,
    val maxAbsoluteErrorHz: Double?,
    val meanAbsoluteErrorCents: Double?,
    val meanConfidence: Double,
    val minConfidence: Double,
    val maxConfidence: Double,
    val unreliableFrameCount: Int,
    val avgProcessingMicros: Double,
    val maxProcessingMicros: Long,
    val estimatedAllocatedBytesPerFrame: Long? = null
)

data class OnsetBenchmarkCaseMetrics(
    val candidateId: String,
    val family: OnsetAlgorithmFamily,
    val caseId: String,
    val scenarioType: BenchmarkSignalScenarioType,
    val sampleRateHz: Int,
    val frameSize: Int,
    val totalFrames: Int,
    val expectedOnsetCount: Int,
    val detectedOnsetCount: Int,
    val matchedOnsetCount: Int,
    val missedOnsetCount: Int,
    val falsePositiveCount: Int,
    val missedOnsetRate: Double,
    val falsePositiveRate: Double,
    val meanDetectionLatencyMs: Double?,
    val maxAbsDetectionLatencyMs: Double?,
    val unreliableFrameCount: Int,
    val avgProcessingMicros: Double,
    val maxProcessingMicros: Long,
    val estimatedAllocatedBytesPerFrame: Long? = null
)

data class BenchmarkFixtureValidationMetrics(
    val fixtureCaseId: String,
    val accepted: Boolean,
    val errorCodeName: String?,
    val elapsedMicros: Long
)

data class BenchmarkSuiteReport(
    val dataDomain: BenchmarkDataDomain = BenchmarkDataDomain.SYNTHETIC_LABORATORY,
    val frequencyResults: List<FrequencyBenchmarkCaseMetrics>,
    val onsetResults: List<OnsetBenchmarkCaseMetrics>,
    val fixtureValidationResults: List<BenchmarkFixtureValidationMetrics> = emptyList(),
    val syntheticDisclaimer: String = SYNTHETIC_BENCHMARK_DISCLAIMER
) {
    companion object {
        const val SYNTHETIC_BENCHMARK_DISCLAIMER: String =
            "Synthetic benchmark results measure deterministic behavior on controlled laboratory waveforms ONLY and DO NOT prove real-world Iranian Santur acoustic performance."
    }
}
