package com.example.santuracademy.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Phase 3-H Layer 1: Signal Quality classification states.
 * Pure physical signal states — zero musical note assumptions.
 */
enum class SignalQualityStatus(val labelFa: String, val isUsableForRecognition: Boolean) {
    SILENT("سکوت تشخیص داده شد", false),
    TOO_QUIET("سیگنال ضعیف است", false),
    NOISY("محیط پرنویز است", false),
    CLIPPING("اعوجاج و کلیپینگ ورودی", false),
    UNSTABLE("فرکانس ناپایدار", false),
    USABLE("کیفیت سیگنال مناسب است", true),
    ANALYZING("در حال تحلیل", false)
}

/**
 * Configurable, unit-testable thresholds for Layer 1 Signal Quality analysis.
 */
data class SignalQualityConfig(
    val clippingPcm16Threshold: Int = 32440,
    val nearClippingPcm16Threshold: Int = 29490,
    val silenceRmsDbfsThreshold: Float = -60.0f,
    val silenceExitRmsDbfsThreshold: Float = -57.0f,
    val tooQuietRmsDbfsThreshold: Float = -44.0f,
    val highNoiseFloorDbfsThreshold: Float = -32.0f,
    val minSnrDbForUsable: Float = 8.0f,
    val maxNoiseSpectralFlatness: Float = 0.25f,
    val minFramesForNoiseFloor: Int = 4,
    val minFramesForSnr: Int = 2,
    val stabilityWindowSize: Int = 5,
    val maxLevelStdDevDbForStable: Float = 7.5f,
    val minSignalStabilityForUsable: Float = 0.45f,
    val floorDbMin: Float = -96.0f
) {
    init {
        require(silenceExitRmsDbfsThreshold >= silenceRmsDbfsThreshold) {
            "silenceExitRmsDbfsThreshold must be >= silenceRmsDbfsThreshold"
        }
        require(tooQuietRmsDbfsThreshold > silenceExitRmsDbfsThreshold) {
            "tooQuietRmsDbfsThreshold must be > silenceExitRmsDbfsThreshold"
        }
        require(nearClippingPcm16Threshold in 1..clippingPcm16Threshold) {
            "nearClippingPcm16Threshold must be within 1..clippingPcm16Threshold"
        }
        require(stabilityWindowSize >= 2) {
            "stabilityWindowSize must be >= 2"
        }
        require(minSnrDbForUsable >= 0f) {
            "minSnrDbForUsable must be non-negative"
        }
        require(minSignalStabilityForUsable in 0f..1f) {
            "minSignalStabilityForUsable must be in [0, 1]"
        }
    }
}

/**
 * Immutable snapshot produced by Layer 1 [SignalQualityAnalyzer].
 * Every metric is physically derived from PCM samples and frequency reliability —
 * never fabricated or artificially boosted.
 */
data class SignalQualitySnapshot(
    val status: SignalQualityStatus,
    val rmsAmplitude: Float,
    val peakAmplitude: Float,
    val rmsDbfs: Float?,
    val peakDbfs: Float?,
    val noiseFloorDbfs: Float?,
    val snrDb: Float?,
    val isSnrReliable: Boolean,
    val clippingDetected: Boolean,
    val nearClippingDetected: Boolean,
    val clippedSampleCount: Int,
    val silenceDetected: Boolean,
    val signalStability: Float,
    val isFrequencyReliable: Boolean,
    val isUsable: Boolean,
    val analyzedFrameCount: Int,
    val guidanceMessageFa: String
) {
    init {
        require(rmsAmplitude in 0f..1f && !rmsAmplitude.isNaN())
        require(peakAmplitude in 0f..1f && !peakAmplitude.isNaN())
        require(signalStability in 0f..1f && !signalStability.isNaN())
    }

    companion object {
        fun inactive(): SignalQualitySnapshot = SignalQualitySnapshot(
            status = SignalQualityStatus.SILENT,
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            rmsDbfs = null,
            peakDbfs = null,
            noiseFloorDbfs = null,
            snrDb = null,
            isSnrReliable = false,
            clippingDetected = false,
            nearClippingDetected = false,
            clippedSampleCount = 0,
            silenceDetected = true,
            signalStability = 0f,
            isFrequencyReliable = false,
            isUsable = false,
            analyzedFrameCount = 0,
            guidanceMessageFa = "در حال شنیدن"
        )
    }
}

/**
 * Phase 3-H Layer 1: Independent, pure-Kotlin Signal Quality Analyzer.
 *
 * Zero per-frame heap allocations (uses fixed primitive ring buffer for level stability),
 * thread-safe, instrument-agnostic, and strictly offline.
 */
class SignalQualityAnalyzer(
    val config: SignalQualityConfig = SignalQualityConfig()
) {
    private val lock = Any()

    // Fixed primitive ring buffer for RMS dBFS stability (zero allocations per frame)
    private val levelHistoryDb = FloatArray(config.stabilityWindowSize)
    private var levelCount: Int = 0
    private var levelWriteIndex: Int = 0

    private var estimatedNoiseFloorDbfs: Float? = null
    private var nonClippingFrameCount: Int = 0
    private var analyzedFrameCount: Int = 0
    private var wasInSilence: Boolean = false
    private var lastSnapshot: SignalQualitySnapshot = SignalQualitySnapshot.inactive()

    fun reset(): SignalQualitySnapshot = synchronized(lock) {
        levelCount = 0
        levelWriteIndex = 0
        estimatedNoiseFloorDbfs = null
        nonClippingFrameCount = 0
        analyzedFrameCount = 0
        wasInSilence = false
        lastSnapshot = SignalQualitySnapshot.inactive()
        lastSnapshot
    }

    fun currentSnapshot(): SignalQualitySnapshot = synchronized(lock) { lastSnapshot }

    /**
     * Analyzes raw PCM-16 samples directly (independent of [LiveAudioEngine] for direct unit testing).
     */
    fun analyzeSamples(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        frequencyResult: FrequencyAnalysisResult? = null
    ): SignalQualitySnapshot = synchronized(lock) {
        require(sampleCount in 1..samples.size) {
            "sampleCount ($sampleCount) must be within 1..${samples.size}"
        }
        val stats = SignalDiagnosticsAnalyzer.computeSampleStats(
            samples = samples,
            sampleCount = sampleCount,
            clippingThreshold = config.clippingPcm16Threshold,
            nearClippingThreshold = config.nearClippingPcm16Threshold
        )
        val rmsDbfs = SignalDiagnosticsAnalyzer.amplitudeToDbfs(stats.rmsAmplitude, config.floorDbMin)
        val peakDbfs = SignalDiagnosticsAnalyzer.amplitudeToDbfs(stats.peakAmplitude, config.floorDbMin)

        evaluateMeasurementsLocked(
            rmsAmplitude = stats.rmsAmplitude,
            peakAmplitude = stats.peakAmplitude,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            clippingDetected = stats.clippingDetected,
            nearClippingDetected = stats.nearClippingDetected,
            clippedSampleCount = stats.clippedSampleCount,
            externalNoiseFloorDbfs = null,
            externalHighNoise = false,
            frequencyResult = frequencyResult
        )
    }

    /**
     * Evaluates signal quality from existing [SignalDiagnostics] + [FrequencyAnalysisResult]
     * without re-scanning PCM buffers (optimal for live UI / recognition pipeline).
     */
    fun analyzeDiagnostics(
        diagnostics: SignalDiagnostics,
        frequencyResult: FrequencyAnalysisResult? = null
    ): SignalQualitySnapshot = synchronized(lock) {
        if (diagnostics.signalQuality == SignalQuality.INACTIVE ||
            diagnostics.activityState == SignalActivityState.INACTIVE
        ) {
            lastSnapshot = SignalQualitySnapshot.inactive()
            return@synchronized lastSnapshot
        }

        val rmsDbfs = diagnostics.rmsDb
            ?: SignalDiagnosticsAnalyzer.amplitudeToDbfs(diagnostics.rmsAmplitude, config.floorDbMin)
        val peakDbfs = diagnostics.peakDb
            ?: SignalDiagnosticsAnalyzer.amplitudeToDbfs(diagnostics.peakAmplitude, config.floorDbMin)

        evaluateMeasurementsLocked(
            rmsAmplitude = diagnostics.rmsAmplitude,
            peakAmplitude = diagnostics.peakAmplitude,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            clippingDetected = diagnostics.clippingDetected,
            nearClippingDetected = diagnostics.nearClippingDetected,
            clippedSampleCount = diagnostics.clippedSampleCount,
            externalNoiseFloorDbfs = diagnostics.noiseFloorEstimateDb,
            externalHighNoise = diagnostics.highNoiseDetected || diagnostics.signalQuality == SignalQuality.HIGH_NOISE,
            frequencyResult = frequencyResult
        )
    }

    private fun evaluateMeasurementsLocked(
        rmsAmplitude: Float,
        peakAmplitude: Float,
        rmsDbfs: Float,
        peakDbfs: Float,
        clippingDetected: Boolean,
        nearClippingDetected: Boolean,
        clippedSampleCount: Int,
        externalNoiseFloorDbfs: Float?,
        externalHighNoise: Boolean,
        frequencyResult: FrequencyAnalysisResult?
    ): SignalQualitySnapshot {
        analyzedFrameCount += 1

        // Update lower-envelope noise floor estimate (excluding clipped frames)
        if (!clippingDetected) {
            nonClippingFrameCount += 1
            val currentFloor = estimatedNoiseFloorDbfs
            estimatedNoiseFloorDbfs = when {
                currentFloor == null -> rmsDbfs
                rmsDbfs < currentFloor -> currentFloor + 0.35f * (rmsDbfs - currentFloor)
                else -> currentFloor + 0.02f * (rmsDbfs - currentFloor)
            }
        }

        // Prefer conservative lower-envelope estimate; incorporate external baseline if present
        val noiseFloor = when {
            estimatedNoiseFloorDbfs != null && externalNoiseFloorDbfs != null ->
                minOf(estimatedNoiseFloorDbfs!!, externalNoiseFloorDbfs)
            estimatedNoiseFloorDbfs != null -> estimatedNoiseFloorDbfs
            else -> externalNoiseFloorDbfs
        }

        val isSilent = if (wasInSilence) {
            rmsDbfs <= config.silenceExitRmsDbfsThreshold
        } else {
            rmsDbfs <= config.silenceRmsDbfsThreshold
        }
        wasInSilence = isSilent

        // Track active (above too-quiet), non-clipped level history for genuine amplitude stability
        val isTooQuiet = rmsDbfs <= config.tooQuietRmsDbfsThreshold
        if (!isSilent && !isTooQuiet && !clippingDetected) {
            pushLevelSample(rmsDbfs)
        } else if (isSilent || isTooQuiet) {
            levelCount = 0
            levelWriteIndex = 0
        }

        val levelStability = computeLevelStability()

        // SNR is reported ONLY when a valid non-clipping baseline exists
        val isSnrReliable = !clippingDetected &&
            noiseFloor != null &&
            nonClippingFrameCount >= config.minFramesForSnr &&
            !isSilent
        val snrDb = if (isSnrReliable) {
            (rmsDbfs - noiseFloor).coerceAtLeast(0f)
        } else {
            null
        }

        val highNoiseFloor = externalHighNoise || (
            noiseFloor != null &&
                nonClippingFrameCount >= config.minFramesForNoiseFloor &&
                noiseFloor > config.highNoiseFloorDbfsThreshold
            )
        val spectralBroadbandNoise = frequencyResult != null && (
            frequencyResult.status == FrequencyAnalysisStatus.NOISY_SIGNAL ||
                frequencyResult.unreliabilityReason == AudioUnreliabilityReason.EXCESSIVE_NOISE ||
                frequencyResult.reliability.spectralFlatness >= config.maxNoiseSpectralFlatness
            )
        val lowSnrNoise = isSnrReliable &&
            snrDb != null &&
            nonClippingFrameCount >= config.minFramesForNoiseFloor &&
            snrDb < config.minSnrDbForUsable &&
            noiseFloor > config.silenceRmsDbfsThreshold + 8f &&
            (frequencyResult == null || !frequencyResult.isValid)

        val isNoisy = highNoiseFloor || spectralBroadbandNoise || lowSnrNoise

        val freqReliable = frequencyResult?.let {
            it.isValid && it.reliability.isReliable && !clippingDetected
        } ?: false

        // Combine amplitude stability with frequency periodicity (if available) without fabricating confidence
        val signalStability = when {
            isSilent || clippingDetected -> 0f
            frequencyResult != null && frequencyResult.isValid -> {
                (levelStability * 0.55f + frequencyResult.reliability.periodicityScore * 0.45f).coerceIn(0f, 1f)
            }
            frequencyResult != null &&
                (frequencyResult.status == FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY ||
                    frequencyResult.unreliabilityReason == AudioUnreliabilityReason.MULTIPLE_FREQUENCIES ||
                    frequencyResult.unreliabilityReason == AudioUnreliabilityReason.UNSTABLE_ESTIMATE) -> {
                (levelStability * 0.40f).coerceIn(0f, 0.44f)
            }
            else -> levelStability
        }

        val status: SignalQualityStatus
        val guidanceFa: String
        when {
            clippingDetected -> {
                status = SignalQualityStatus.CLIPPING
                guidanceFa = "اعوجاج و کلیپینگ ورودی — گوشی را کمی از ساز دورتر کنید."
            }
            isSilent -> {
                status = SignalQualityStatus.SILENT
                guidanceFa = "در حال شنیدن"
            }
            rmsDbfs <= config.tooQuietRmsDbfsThreshold -> {
                status = SignalQualityStatus.TOO_QUIET
                guidanceFa = "سیگنال ضعیف است — صدای ساز را واضح‌تر اجرا کنید."
            }
            isNoisy -> {
                status = SignalQualityStatus.NOISY
                guidanceFa = "محیط پرنویز است — در فضای آرام‌تر یا نزدیک‌تر به ساز بنوازید."
            }
            frequencyResult != null &&
                (frequencyResult.status == FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY ||
                    frequencyResult.status == FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES) -> {
                status = SignalQualityStatus.UNSTABLE
                guidanceFa = "فرکانس ناپایدار — صدای ساز را واضح‌تر اجرا کنید."
            }
            levelCount >= 2 && signalStability < config.minSignalStabilityForUsable -> {
                status = SignalQualityStatus.UNSTABLE
                guidanceFa = "فرکانس ناپایدار — سطح سیگنال نوسان زیادی دارد."
            }
            frequencyResult != null && frequencyResult.status == FrequencyAnalysisStatus.INACTIVE -> {
                status = SignalQualityStatus.ANALYZING
                guidanceFa = "در حال تحلیل"
            }
            frequencyResult == null && analyzedFrameCount == 1 -> {
                status = SignalQualityStatus.ANALYZING
                guidanceFa = "در حال تحلیل"
            }
            else -> {
                status = SignalQualityStatus.USABLE
                guidanceFa = if (nearClippingDetected) {
                    "کیفیت سیگنال مناسب است، اما نزدیک به کلیپینگ است."
                } else {
                    "کیفیت سیگنال مناسب است"
                }
            }
        }

        val snapshot = SignalQualitySnapshot(
            status = status,
            rmsAmplitude = rmsAmplitude,
            peakAmplitude = peakAmplitude,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            noiseFloorDbfs = noiseFloor,
            snrDb = snrDb,
            isSnrReliable = isSnrReliable,
            clippingDetected = clippingDetected,
            nearClippingDetected = nearClippingDetected,
            clippedSampleCount = clippedSampleCount,
            silenceDetected = isSilent,
            signalStability = signalStability,
            isFrequencyReliable = freqReliable,
            isUsable = status.isUsableForRecognition,
            analyzedFrameCount = analyzedFrameCount,
            guidanceMessageFa = guidanceFa
        )
        lastSnapshot = snapshot
        return snapshot
    }

    private fun pushLevelSample(levelDb: Float) {
        levelHistoryDb[levelWriteIndex] = levelDb
        levelWriteIndex = (levelWriteIndex + 1) % levelHistoryDb.size
        if (levelCount < levelHistoryDb.size) {
            levelCount += 1
        }
    }

    private fun computeLevelStability(): Float {
        if (levelCount == 0) return 0f
        if (levelCount == 1) return 0.75f
        var sum = 0.0
        for (i in 0 until levelCount) {
            sum += levelHistoryDb[i].toDouble()
        }
        val mean = sum / levelCount.toDouble()
        var sqSum = 0.0
        for (i in 0 until levelCount) {
            val d = levelHistoryDb[i].toDouble() - mean
            sqSum += d * d
        }
        val stdDevDb = sqrt(sqSum / levelCount.toDouble())
        val maxSpan = max(config.maxLevelStdDevDbForStable.toDouble(), 0.5)
        // Also check immediate step jump between last two samples so abrupt alternating bursts are caught fast
        val latestIdx = (levelWriteIndex - 1 + levelHistoryDb.size) % levelHistoryDb.size
        val prevIdx = (levelWriteIndex - 2 + levelHistoryDb.size) % levelHistoryDb.size
        val stepJumpDb = abs(levelHistoryDb[latestIdx] - levelHistoryDb[prevIdx]).toDouble()
        val combinedPenalty = (stdDevDb / maxSpan) * 0.7 + (stepJumpDb / (maxSpan * 2.0)) * 0.3
        return (1.0 - combinedPenalty).toFloat().coerceIn(0f, 1f)
    }
}
