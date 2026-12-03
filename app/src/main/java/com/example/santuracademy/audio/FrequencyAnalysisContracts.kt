package com.example.santuracademy.audio

/**
 * Phase 2-B Audio Frequency Analysis Contracts.
 *
 * Strictly instrument-independent and UI-independent:
 * - Operates exclusively on PCM audio frames and returns fundamental frequency estimates in Hz.
 * - Contains ZERO musical note mappings, tuning tables, 12-TET assumptions, Santur string tables,
 *   Dastgah definitions, or Koron/Sori reference frequencies.
 * - Any future mapping from Hz to Santur musical concepts remains outside this subsystem and
 *   is marked PENDING_EXPERT_VALIDATION.
 */

enum class FrequencyAnalysisStatus {
    /** Capture or analysis is currently inactive/stopped. */
    INACTIVE,

    /** A reliable fundamental frequency was estimated in Hz. */
    VALID,

    /** Signal AC energy is below the silence threshold. */
    SILENCE,

    /** Signal is above silence but too weak for reliable estimation. */
    LOW_SIGNAL,

    /** Signal has sufficient energy, but no reliable periodic fundamental could be isolated (e.g., ambiguous/polyphonic or out-of-range). */
    NO_RELIABLE_FREQUENCY,

    /** Signal is dominated by broadband noise or severe clipping distortion. */
    NOISY_SIGNAL,

    /** Input frame contains too few samples to analyze within the configured frequency bounds. */
    INSUFFICIENT_SAMPLES,

    /** Input metadata or buffers are invalid (e.g., unsupported sample rate, invalid sample count, or unsupported channel count). */
    INVALID_INPUT
}

enum class FrequencyDiagnosticCode {
    NONE,
    CAPTURE_INACTIVE,
    INVALID_SAMPLE_RATE,
    INVALID_CHANNEL_COUNT,
    INVALID_SAMPLE_COUNT,
    TOO_FEW_SAMPLES,
    BELOW_SILENCE_THRESHOLD,
    BELOW_SIGNAL_THRESHOLD,
    SEVERE_CLIPPING,
    BROADBAND_NOISE,
    APERIODIC_OR_AMBIGUOUS,
    OUT_OF_FREQUENCY_RANGE,
    LOW_CONFIDENCE
}

/**
 * Explicit learner- and diagnostic-facing reason whenever a frequency estimate is unreliable.
 * Ensures uncertainty is communicated honestly without fabricating pitch readings.
 */
enum class AudioUnreliabilityReason(val labelFa: String) {
    NONE("قابل اعتماد"),
    INACTIVE("تحلیل غیرفعال است"),
    SILENCE("سکوت محیط"),
    TOO_QUIET("سیگنال خیلی ضعیف است"),
    EXCESSIVE_NOISE("نویز محیط بیش از حد است"),
    MULTIPLE_FREQUENCIES("چند فرکانس هم‌زمان یا تداخل هارمونیک"),
    SHORT_BUFFER("بافر صوتی کوتاه است"),
    WEAK_FUNDAMENTAL("فرکانس پایه ضعیف است"),
    UNSTABLE_ESTIMATE("تخمین فرکانس ناپایدار است"),
    CLIPPING("اعوجاج و کلیپینگ ورودی"),
    INSUFFICIENT_DATA("داده ورودی ناکافی یا نامعتبر است")
}

/**
 * Signal quality and algorithm reliability metadata accompanying each [FrequencyAnalysisResult].
 */
data class FrequencyReliabilityIndicators(
    val isReliable: Boolean,
    val periodicityScore: Float = 0f,
    val spectralFlatness: Float = 0f,
    val clippingDetected: Boolean = false,
    val clippedSampleRatio: Float = 0f,
    val dcOffset: Float = 0f,
    val dcOffsetRemoved: Boolean = false,
    val effectiveMinFrequencyHz: Double = 0.0,
    val effectiveMaxFrequencyHz: Double = 0.0
) {
    init {
        require(periodicityScore in 0f..1f && !periodicityScore.isNaN()) {
            "periodicityScore must be in [0, 1]"
        }
        require(spectralFlatness in 0f..1f && !spectralFlatness.isNaN()) {
            "spectralFlatness must be in [0, 1]"
        }
        require(clippedSampleRatio in 0f..1f && !clippedSampleRatio.isNaN()) {
            "clippedSampleRatio must be in [0, 1]"
        }
    }
}

/**
 * Structured, immutable result of fundamental and dominant frequency analysis on a single PCM frame.
 *
 * Invariant:
 * - [estimatedFrequencyHz] is strictly `null` whenever [status] != [FrequencyAnalysisStatus.VALID].
 * - [dominantFrequencyHz] represents the Hann-windowed FFT spectral peak (in Hz) when tonal energy
 *   exists in-band, and is `null` for inactive/invalid/silent/severely-clipped/broadband-noise frames.
 * - Frequency is always expressed in Hertz (Hz); no musical note conversion is performed.
 */
data class FrequencyAnalysisResult(
    val estimatedFrequencyHz: Double?,
    val confidence: Float,
    val rmsAmplitude: Float,
    val peakAmplitude: Float,
    val rmsDbfs: Float?,
    val peakDbfs: Float?,
    val status: FrequencyAnalysisStatus,
    val reliability: FrequencyReliabilityIndicators,
    val sampleRateHz: Int,
    val sampleCount: Int,
    val frameDurationMs: Double,
    val processingDurationMicros: Long,
    val diagnosticCode: FrequencyDiagnosticCode,
    val diagnosticMessageFa: String,
    val frameSequenceNumber: Long? = null,
    val timestampMs: Long = 0L,
    val analyzerId: String = "yin_fft_v1",
    val dominantFrequencyHz: Double? = null,
    val unreliabilityReason: AudioUnreliabilityReason = AudioUnreliabilityReason.NONE
) {
    init {
        require(confidence in 0f..1f && !confidence.isNaN()) {
            "confidence must be in [0, 1]"
        }
        require(rmsAmplitude in 0f..1f && !rmsAmplitude.isNaN()) {
            "rmsAmplitude must be in [0, 1]"
        }
        require(peakAmplitude in 0f..1f && !peakAmplitude.isNaN()) {
            "peakAmplitude must be in [0, 1]"
        }
        require(processingDurationMicros >= 0L) {
            "processingDurationMicros must be non-negative"
        }
        if (dominantFrequencyHz != null) {
            require(dominantFrequencyHz.isFinite() && dominantFrequencyHz > 0.0) {
                "dominantFrequencyHz must be finite and positive when present"
            }
        }
        if (status == FrequencyAnalysisStatus.VALID) {
            require(estimatedFrequencyHz != null && estimatedFrequencyHz.isFinite() && estimatedFrequencyHz > 0.0) {
                "estimatedFrequencyHz must be finite and positive when status is VALID"
            }
        } else {
            require(estimatedFrequencyHz == null) {
                "estimatedFrequencyHz must be null when status is $status (no fabricated frequencies)"
            }
        }
    }

    val processingDurationMs: Double
        get() = processingDurationMicros / 1000.0

    val isValid: Boolean
        get() = status == FrequencyAnalysisStatus.VALID && estimatedFrequencyHz != null

    companion object {
        fun inactive(
            analyzerId: String = "yin_fft_v1",
            messageFa: String = "تحلیل فرکانس غیرفعال است. برای مشاهده فرکانس پایه (هرتز)، تست میکروفون را شروع کنید."
        ): FrequencyAnalysisResult = FrequencyAnalysisResult(
            estimatedFrequencyHz = null,
            confidence = 0f,
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            rmsDbfs = null,
            peakDbfs = null,
            status = FrequencyAnalysisStatus.INACTIVE,
            reliability = FrequencyReliabilityIndicators(isReliable = false),
            sampleRateHz = 0,
            sampleCount = 0,
            frameDurationMs = 0.0,
            processingDurationMicros = 0L,
            diagnosticCode = FrequencyDiagnosticCode.CAPTURE_INACTIVE,
            diagnosticMessageFa = messageFa,
            analyzerId = analyzerId,
            dominantFrequencyHz = null,
            unreliabilityReason = AudioUnreliabilityReason.INACTIVE
        )
    }
}

/**
 * Configuration parameters for fundamental frequency estimation.
 *
 * Parameter rationale:
 * - [minFrequencyHz] / [maxFrequencyHz]: Bounds the lag search space [tauMin, tauMax].
 *   Upper bound is automatically clamped to `sampleRateHz / 4.0` to maintain >= 4 samples/period
 *   for accurate parabolic lag interpolation.
 * - [minSupportedSampleRateHz] / [maxSupportedSampleRateHz]: Rejects nonsensical sample rates
 *   safely as [FrequencyAnalysisStatus.INVALID_INPUT].
 * - [minSampleCount]: Minimum PCM samples needed for meaningful periodicity analysis.
 * - [silenceThresholdDbfs]: AC RMS (post-DC-removal) below this digital level is [FrequencyAnalysisStatus.SILENCE].
 * - [lowSignalThresholdDbfs]: AC RMS between silence and this threshold is [FrequencyAnalysisStatus.LOW_SIGNAL].
 * - [clippingPcm16Threshold]: Raw |sample| threshold (~99% full scale) matching Phase 2-A diagnostics.
 * - [severeClippingRatio]: Clipped sample ratio above which waveform distortion is too severe for reliable estimation.
 * - [yinThreshold]: Primary YIN CMNDF dip threshold (de Cheveigné & Kawahara recommend 0.10–0.15).
 *   Lower values increase strictness; higher values tolerate more noise at higher octave-error risk.
 * - [maxAperiodicity]: Relaxed secondary YIN CMNDF limit for noisier signals (e.g., ~6–10 dB SNR).
 *   Above this value, periodicity is too weak and the frame is rejected.
 * - [minReliableConfidence]: Minimum post-penalty confidence required to emit [FrequencyAnalysisStatus.VALID].
 * - [noiseSpectralFlatnessThreshold]: Hann-windowed spectral flatness above which an aperiodic frame is
 *   classified as [FrequencyAnalysisStatus.NOISY_SIGNAL] rather than [FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY].
 */
data class FrequencyAnalyzerConfig(
    val minFrequencyHz: Double = 60.0,
    val maxFrequencyHz: Double = 2500.0,
    val minSupportedSampleRateHz: Int = 8000,
    val maxSupportedSampleRateHz: Int = 192000,
    val minSampleCount: Int = 256,
    val silenceThresholdDbfs: Float = -60.0f,
    val lowSignalThresholdDbfs: Float = -46.0f,
    val floorDbMin: Float = -96.0f,
    val clippingPcm16Threshold: Int = 32440,
    val severeClippingRatio: Float = 0.15f,
    val yinThreshold: Double = 0.15,
    val maxAperiodicity: Double = 0.25,
    val minReliableConfidence: Float = 0.72f,
    val noiseSpectralFlatnessThreshold: Float = 0.25f
) {
    init {
        require(minFrequencyHz > 0.0 && maxFrequencyHz > minFrequencyHz) {
            "Frequency range must satisfy 0 < minFrequencyHz < maxFrequencyHz"
        }
        require(minSupportedSampleRateHz > 0 && maxSupportedSampleRateHz >= minSupportedSampleRateHz) {
            "Sample rate bounds must be positive and ordered"
        }
        require(minSampleCount >= 64) {
            "minSampleCount must be at least 64"
        }
        require(lowSignalThresholdDbfs > silenceThresholdDbfs) {
            "lowSignalThresholdDbfs must be greater than silenceThresholdDbfs"
        }
        require(yinThreshold in 0.01..0.5 && maxAperiodicity in yinThreshold..0.6) {
            "YIN thresholds must satisfy 0.01 <= yinThreshold <= maxAperiodicity <= 0.6"
        }
        require(minReliableConfidence in 0f..1f) {
            "minReliableConfidence must be in [0, 1]"
        }
        require(severeClippingRatio in 0.01f..1f) {
            "severeClippingRatio must be in [0.01, 1]"
        }
    }
}

/**
 * Modular, instrument-independent fundamental frequency analysis interface.
 * Implementations can be swapped or upgraded (e.g., YIN, MPM, hybrid spectral) without affecting
 * upstream capture or downstream consumers.
 */
interface FrequencyAnalyzer {
    val analyzerId: String
    val config: FrequencyAnalyzerConfig

    fun analyzeFrame(frame: AudioFrame): FrequencyAnalysisResult

    fun analyzeSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        sampleCount: Int = samples.size,
        channelCount: Int = 1,
        sequenceNumber: Long? = null,
        timestampMs: Long = 0L
    ): FrequencyAnalysisResult
}

/**
 * Adapter bridging the Phase 1 [PitchDetector] contract to the Phase 2-B [FrequencyAnalyzer].
 * Exposes Hz-only fundamental frequency estimates without any musical note assumptions.
 */
class FrequencyAnalyzerPitchDetector(
    private val frequencyAnalyzer: FrequencyAnalyzer
) : PitchDetector {
    override val detectorId: String
        get() = frequencyAnalyzer.analyzerId

    override val isImplemented: Boolean = true

    override fun analyzeFrame(frame: AudioFrame): PitchDetectionResult {
        val result = frequencyAnalyzer.analyzeFrame(frame)
        val hz = result.estimatedFrequencyHz
        return if (result.status == FrequencyAnalysisStatus.VALID && hz != null) {
            PitchDetectionResult.Estimated(
                frequencyHz = hz,
                confidence = result.confidence,
                timestampMs = frame.timestampMs
            )
        } else {
            PitchDetectionResult.NoPitchDetected
        }
    }
}
