package com.example.santuracademy.assessment

import kotlin.math.abs
import kotlin.math.ln

/**
 * Phase 2-D: Default Pure-Kotlin Tuning Assessment Engine.
 *
 * Strictly enforces all safety & musicology rules:
 * 1. Rejects invalid confidence values (NaN, infinite, < 0, > 1).
 * 2. Rejects zero, negative, NaN, or infinite frequencies (both measured and target).
 * 3. NEVER assesses tuning against an unverified target ([TuningTargetValidationState.PENDING_EXPERT_VALIDATION]
 *    or [TuningTargetValidationState.REJECTED]), even if a numeric target frequency is present.
 * 4. NEVER substitutes a missing target with zero ([TuningAssessmentStatus.TARGET_UNAVAILABLE]).
 * 5. NEVER claims IN_TUNE when target is missing/unverified or confidence is below threshold.
 * 6. Uses exact logarithmic cents formula: `cents = 1200 * log2(measuredFrequency / targetFrequency)`.
 * 7. Completely decoupled from Android UI, Compose, Room, AudioRecord, and Santur tuning tables.
 */
class DefaultTuningAssessmentEngine(
    override val defaultConfig: TuningAssessmentConfig = TuningAssessmentConfig()
) : TuningAssessmentEngine {

    override val engineId: String = "default_tuning_assessment_engine_v1"

    override fun assess(
        input: TuningAssessmentInput,
        config: TuningAssessmentConfig
    ): TuningAssessmentResult {
        // 1. Validate confidence strictly
        if (!input.measurementConfidence.isFinite() || input.measurementConfidence < 0f || input.measurementConfidence > 1f) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.INVALID_INPUT,
                isTargetVerified = false,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.INVALID_CONFIDENCE,
                messageFa = "ضریب اطمینان ورودی نامعتبر است (باید عددی حقیقی در بازه ۰ تا ۱ باشد).",
                sanitizedMeasuredHz = sanitizeOptionalFrequency(input.measuredFrequencyHz),
                sanitizedTargetHz = sanitizeOptionalFrequency(input.targetFrequencyHz),
                sanitizedConfidence = 0f
            )
        }

        // 2. Validate non-null targetFrequencyHz strictly (reject 0, negative, NaN, Infinite)
        val rawTargetHz = input.targetFrequencyHz
        if (rawTargetHz != null && (!rawTargetHz.isFinite() || rawTargetHz <= 0.0)) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.INVALID_INPUT,
                isTargetVerified = false,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.INVALID_TARGET_FREQUENCY,
                messageFa = "فرکانس هدف نامعتبر است (صفر، منفی یا غیرمتناهی مجاز نیست).",
                sanitizedMeasuredHz = sanitizeOptionalFrequency(input.measuredFrequencyHz),
                sanitizedTargetHz = null,
                sanitizedConfidence = input.measurementConfidence
            )
        }

        // 3. Validate non-null measuredFrequencyHz strictly (reject 0, negative, NaN, Infinite)
        val rawMeasuredHz = input.measuredFrequencyHz
        if (rawMeasuredHz != null && (!rawMeasuredHz.isFinite() || rawMeasuredHz <= 0.0)) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.INVALID_INPUT,
                isTargetVerified = false,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.INVALID_MEASURED_FREQUENCY,
                messageFa = "فرکانس اندازه‌گیری‌شده نامعتبر است (صفر، منفی یا غیرمتناهی مجاز نیست).",
                sanitizedMeasuredHz = null,
                sanitizedTargetHz = rawTargetHz,
                sanitizedConfidence = input.measurementConfidence
            )
        }

        // 4. Target validation gate — NEVER evaluate tuning unless target is explicitly VERIFIED
        when (input.targetValidationState) {
            TuningTargetValidationState.PENDING_EXPERT_VALIDATION -> {
                return rejectedResult(
                    input = input,
                    status = TuningAssessmentStatus.TARGET_UNVERIFIED,
                    isTargetVerified = false,
                    toleranceCents = config.inTuneToleranceCents,
                    diagnosticCode = TuningDiagnosticCode.TARGET_PENDING_EXPERT_VALIDATION,
                    messageFa = "فرکانس هدف این جایگاه هنوز به تأیید کارشناس موسیقی سنتور نرسیده است؛ ارزیابی کوک انجام نمی‌شود.",
                    sanitizedMeasuredHz = rawMeasuredHz,
                    sanitizedTargetHz = rawTargetHz,
                    sanitizedConfidence = input.measurementConfidence
                )
            }
            TuningTargetValidationState.REJECTED -> {
                return rejectedResult(
                    input = input,
                    status = TuningAssessmentStatus.TARGET_UNVERIFIED,
                    isTargetVerified = false,
                    toleranceCents = config.inTuneToleranceCents,
                    diagnosticCode = TuningDiagnosticCode.TARGET_REJECTED,
                    messageFa = "داده هدف این جایگاه رد شده و معتبر نیست؛ ارزیابی کوک غیرفعال است.",
                    sanitizedMeasuredHz = rawMeasuredHz,
                    sanitizedTargetHz = rawTargetHz,
                    sanitizedConfidence = input.measurementConfidence
                )
            }
            TuningTargetValidationState.INCOMPLETE -> {
                return rejectedResult(
                    input = input,
                    status = TuningAssessmentStatus.TARGET_UNAVAILABLE,
                    isTargetVerified = false,
                    toleranceCents = config.inTuneToleranceCents,
                    diagnosticCode = TuningDiagnosticCode.TARGET_INCOMPLETE,
                    messageFa = "اطلاعات هدف این جایگاه ناقص است و ارزیابی کوک ممکن نیست.",
                    sanitizedMeasuredHz = rawMeasuredHz,
                    sanitizedTargetHz = rawTargetHz,
                    sanitizedConfidence = input.measurementConfidence
                )
            }
            TuningTargetValidationState.VERIFIED -> {
                if (rawTargetHz == null) {
                    return rejectedResult(
                        input = input,
                        status = TuningAssessmentStatus.TARGET_UNAVAILABLE,
                        isTargetVerified = false,
                        toleranceCents = config.inTuneToleranceCents,
                        diagnosticCode = TuningDiagnosticCode.TARGET_MISSING,
                        messageFa = "فرکانس هدف برای این جایگاه تعریف نشده است (مقدار ناموجود با صفر جایگزین نمی‌شود).",
                        sanitizedMeasuredHz = rawMeasuredHz,
                        sanitizedTargetHz = null,
                        sanitizedConfidence = input.measurementConfidence
                    )
                }
            }
        }

        // 5. Measured frequency range & confidence gating
        if (rawMeasuredHz == null) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.LOW_CONFIDENCE,
                isTargetVerified = true,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.MEASUREMENT_UNAVAILABLE,
                messageFa = "فرکانس معتبری از ورودی صوتی دریافت نشده است.",
                sanitizedMeasuredHz = null,
                sanitizedTargetHz = rawTargetHz,
                sanitizedConfidence = input.measurementConfidence
            )
        }

        if (rawMeasuredHz < config.minValidFrequencyHz || rawMeasuredHz > config.maxValidFrequencyHz) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.INVALID_INPUT,
                isTargetVerified = true,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.MEASURED_OUT_OF_RANGE,
                messageFa = "فرکانس اندازه‌گیری‌شده خارج از بازه فیزیکی مجاز ارزیابی است.",
                sanitizedMeasuredHz = rawMeasuredHz,
                sanitizedTargetHz = rawTargetHz,
                sanitizedConfidence = input.measurementConfidence
            )
        }

        if (input.measurementConfidence < config.minConfidence) {
            return rejectedResult(
                input = input,
                status = TuningAssessmentStatus.LOW_CONFIDENCE,
                isTargetVerified = true,
                toleranceCents = config.inTuneToleranceCents,
                diagnosticCode = TuningDiagnosticCode.MEASUREMENT_LOW_CONFIDENCE,
                messageFa = "ضریب اطمینان اندازه‌گیری کمتر از آستانه مجاز است؛ نتیجه کوک قابل اتکا نیست.",
                sanitizedMeasuredHz = rawMeasuredHz,
                sanitizedTargetHz = rawTargetHz,
                sanitizedConfidence = input.measurementConfidence
            )
        }

        // 6. Target is VERIFIED and measurement is valid & confident -> exact Hz & cents calculation
        val deviationHz = rawMeasuredHz - rawTargetHz
        val deviationCents = computeCentsDeviation(rawMeasuredHz, rawTargetHz)

        val (status, code, messageFa) = when {
            abs(deviationCents) <= config.inTuneToleranceCents -> Triple(
                TuningAssessmentStatus.IN_TUNE,
                TuningDiagnosticCode.WITHIN_TOLERANCE,
                "فرکانس اندازه‌گیری‌شده در محدوده تلورانس مجاز هدف قرار دارد."
            )
            deviationCents < 0.0 -> Triple(
                TuningAssessmentStatus.BELOW_TARGET,
                TuningDiagnosticCode.FLAT_BELOW_TOLERANCE,
                "فرکانس اندازه‌گیری‌شده پایین‌تر از فرکانس هدف (بم‌تر) است."
            )
            else -> Triple(
                TuningAssessmentStatus.ABOVE_TARGET,
                TuningDiagnosticCode.SHARP_ABOVE_TOLERANCE,
                "فرکانس اندازه‌گیری‌شده بالاتر از فرکانس هدف (زیرتر) است."
            )
        }

        return TuningAssessmentResult(
            positionId = input.positionId,
            measuredFrequencyHz = rawMeasuredHz,
            targetFrequencyHz = rawTargetHz,
            deviationHz = deviationHz,
            deviationCents = deviationCents,
            measurementConfidence = input.measurementConfidence,
            status = status,
            isTargetVerified = true,
            toleranceCentsUsed = config.inTuneToleranceCents,
            diagnosticCode = code,
            diagnosticMessageFa = messageFa
        )
    }

    private fun rejectedResult(
        input: TuningAssessmentInput,
        status: TuningAssessmentStatus,
        isTargetVerified: Boolean,
        toleranceCents: Double,
        diagnosticCode: TuningDiagnosticCode,
        messageFa: String,
        sanitizedMeasuredHz: Double?,
        sanitizedTargetHz: Double?,
        sanitizedConfidence: Float
    ): TuningAssessmentResult = TuningAssessmentResult(
        positionId = input.positionId,
        measuredFrequencyHz = sanitizedMeasuredHz,
        targetFrequencyHz = sanitizedTargetHz,
        deviationHz = null,
        deviationCents = null,
        measurementConfidence = sanitizedConfidence,
        status = status,
        isTargetVerified = isTargetVerified,
        toleranceCentsUsed = toleranceCents,
        diagnosticCode = diagnosticCode,
        diagnosticMessageFa = messageFa
    )

    private fun sanitizeOptionalFrequency(hz: Double?): Double? =
        if (hz != null && hz.isFinite() && hz > 0.0) hz else null

    companion object {
        private val LN_2 = ln(2.0)

        /**
         * Exact musical interval deviation in cents:
         * `cents = 1200 * log2(measuredFrequency / targetFrequency)`.
         */
        fun computeCentsDeviation(measuredFrequencyHz: Double, targetFrequencyHz: Double): Double {
            require(measuredFrequencyHz.isFinite() && measuredFrequencyHz > 0.0)
            require(targetFrequencyHz.isFinite() && targetFrequencyHz > 0.0)
            return 1200.0 * (ln(measuredFrequencyHz / targetFrequencyHz) / LN_2)
        }
    }
}
