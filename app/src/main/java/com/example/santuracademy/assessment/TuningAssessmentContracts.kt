package com.example.santuracademy.assessment

/**
 * Phase 2-D: Pure-Kotlin Tuning Assessment Contracts.
 *
 * Strictly independent of Android UI, Compose, Room, AudioRecord, and instrument profiles.
 * Enforces explicit target validation gating so unverified or missing tuning targets can NEVER
 * produce musical tuning judgments or fabricated cents deviations.
 */

enum class TuningTargetValidationState {
    PENDING_EXPERT_VALIDATION,
    VERIFIED,
    REJECTED,
    INCOMPLETE
}

enum class TuningAssessmentStatus {
    TARGET_UNAVAILABLE,
    TARGET_UNVERIFIED,
    LOW_CONFIDENCE,
    BELOW_TARGET,
    ABOVE_TARGET,
    IN_TUNE,
    INVALID_INPUT
}

enum class TuningDiagnosticCode {
    NONE,
    INVALID_MEASURED_FREQUENCY,
    INVALID_TARGET_FREQUENCY,
    INVALID_CONFIDENCE,
    MEASURED_OUT_OF_RANGE,
    TARGET_MISSING,
    TARGET_PENDING_EXPERT_VALIDATION,
    TARGET_REJECTED,
    TARGET_INCOMPLETE,
    MEASUREMENT_UNAVAILABLE,
    MEASUREMENT_LOW_CONFIDENCE,
    FLAT_BELOW_TOLERANCE,
    SHARP_ABOVE_TOLERANCE,
    WITHIN_TOLERANCE
}

/**
 * Configurable tuning assessment tolerances — strictly external to instrument profiles.
 */
data class TuningAssessmentConfig(
    /** Symmetric tolerance window around target in cents (e.g., ±10 cents). */
    val inTuneToleranceCents: Double = 10.0,
    /** Minimum measurement confidence [0..1] required before evaluating pitch deviation. */
    val minConfidence: Float = 0.72f,
    /** Minimum physically acceptable frequency in Hz for assessment. */
    val minValidFrequencyHz: Double = 20.0,
    /** Maximum physically acceptable frequency in Hz for assessment. */
    val maxValidFrequencyHz: Double = 20_000.0
) {
    init {
        require(inTuneToleranceCents.isFinite() && inTuneToleranceCents > 0.0 && inTuneToleranceCents <= 200.0) {
            "inTuneToleranceCents must be finite and within (0, 200]"
        }
        require(!minConfidence.isNaN() && minConfidence in 0f..1f) {
            "minConfidence must be in [0, 1]"
        }
        require(minValidFrequencyHz.isFinite() && minValidFrequencyHz > 0.0) {
            "minValidFrequencyHz must be finite and positive"
        }
        require(maxValidFrequencyHz.isFinite() && maxValidFrequencyHz > minValidFrequencyHz) {
            "maxValidFrequencyHz must be finite and greater than minValidFrequencyHz"
        }
    }
}

/**
 * Input snapshot to [TuningAssessmentEngine].
 * Separates measured frequency (Hz + confidence) from target metadata (optional Hz + validation state).
 */
data class TuningAssessmentInput(
    val measuredFrequencyHz: Double?,
    val measurementConfidence: Float,
    val targetFrequencyHz: Double?,
    val targetValidationState: TuningTargetValidationState,
    val positionId: String? = null
)

/**
 * Immutable output of [TuningAssessmentEngine].
 *
 * Invariants enforced at construction time:
 * - [deviationCents] and [deviationHz] are ALWAYS `null` unless [isTargetVerified] is true and
 *   [status] is one of [TuningAssessmentStatus.IN_TUNE], [TuningAssessmentStatus.BELOW_TARGET],
 *   or [TuningAssessmentStatus.ABOVE_TARGET].
 * - [status] can NEVER be [TuningAssessmentStatus.IN_TUNE], [TuningAssessmentStatus.BELOW_TARGET],
 *   or [TuningAssessmentStatus.ABOVE_TARGET] when [isTargetVerified] is false.
 */
data class TuningAssessmentResult(
    val positionId: String?,
    val measuredFrequencyHz: Double?,
    val targetFrequencyHz: Double?,
    val deviationHz: Double?,
    val deviationCents: Double?,
    val measurementConfidence: Float,
    val status: TuningAssessmentStatus,
    val isTargetVerified: Boolean,
    val toleranceCentsUsed: Double,
    val diagnosticCode: TuningDiagnosticCode,
    val diagnosticMessageFa: String
) {
    init {
        val isTuningEvaluated = status == TuningAssessmentStatus.IN_TUNE ||
            status == TuningAssessmentStatus.BELOW_TARGET ||
            status == TuningAssessmentStatus.ABOVE_TARGET

        if (isTuningEvaluated) {
            require(isTargetVerified) {
                "Tuning judgment ($status) is forbidden when target is not VERIFIED"
            }
            require(measuredFrequencyHz != null && measuredFrequencyHz.isFinite() && measuredFrequencyHz > 0.0) {
                "Valid measuredFrequencyHz is required when status is $status"
            }
            require(targetFrequencyHz != null && targetFrequencyHz.isFinite() && targetFrequencyHz > 0.0) {
                "Valid targetFrequencyHz is required when status is $status"
            }
            require(deviationHz != null && deviationHz.isFinite()) {
                "Finite deviationHz is required when status is $status"
            }
            require(deviationCents != null && deviationCents.isFinite()) {
                "Finite deviationCents is required when status is $status"
            }
        } else {
            require(deviationCents == null) {
                "deviationCents must be null when status is $status"
            }
            require(deviationHz == null) {
                "deviationHz must be null when status is $status"
            }
        }
    }

    val isEvaluatedJudgment: Boolean
        get() = status == TuningAssessmentStatus.IN_TUNE ||
            status == TuningAssessmentStatus.BELOW_TARGET ||
            status == TuningAssessmentStatus.ABOVE_TARGET
}

interface TuningAssessmentEngine {
    val engineId: String
    val defaultConfig: TuningAssessmentConfig

    fun assess(
        input: TuningAssessmentInput,
        config: TuningAssessmentConfig = defaultConfig
    ): TuningAssessmentResult
}
