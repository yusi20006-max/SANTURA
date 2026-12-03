package com.example.santuracademy.assessment

/**
 * Phase 1 Assessment Engine Contracts.
 * Receives instrument and lesson data strictly through abstract interfaces.
 * Does NOT hardcode 9-Kharak layouts or claim live performance evaluation works yet.
 */

interface InstrumentAssessmentDescriptor {
    val profileId: String
    val kharakCount: Int
    fun availableSlotIds(): Set<String>
    fun describeSlotFa(slotId: String): String?
}

interface LessonAssessmentSpec {
    val lessonId: String
    val assessmentId: String
    val maxTimingToleranceMs: Long
    val expectedEvents: List<ExpectedMusicalEvent>
}

data class ExpectedMusicalEvent(
    val eventId: String,
    val slotReference: String,
    val expectedTimeMs: Long,
    val durationMs: Long,
    val labelFa: String
)

data class DetectedMusicalEvent(
    val eventId: String,
    val detectedFrequencyHz: Double?,
    val detectedSlotReference: String?,
    val detectedTimeMs: Long,
    val confidence: Float
)

enum class TimingStatus {
    ON_TIME,
    EARLY,
    LATE,
    NOT_EVALUATED_PHASE_1
}

data class TimingInformation(
    val expectedTimeMs: Long,
    val actualTimeMs: Long?,
    val offsetMs: Long?,
    val status: TimingStatus
)

enum class ErrorClassification {
    NONE,
    PITCH_MISMATCH,
    EARLY_TIMING,
    LATE_TIMING,
    MISSED_NOTE,
    EXTRA_NOTE,
    INVALID_INSTRUMENT_SLOT,
    UNCLASSIFIED_PHASE_1
}

enum class AssessmentExecutionStatus {
    NOT_IMPLEMENTED_PHASE_1,
    INSTRUMENT_MISMATCH,
    EVALUATED
}

data class FeedbackResult(
    val headlineFa: String,
    val detailFa: String,
    val suggestedActionFa: String,
    val isPlaceholderFeedback: Boolean
)

data class AssessmentResult(
    val assessmentId: String,
    val instrumentProfileId: String,
    val status: AssessmentExecutionStatus,
    val scorePercent: Int?,
    val timingDetails: List<TimingInformation>,
    val errorClassifications: List<ErrorClassification>,
    val missingSlotReferences: List<String>,
    val feedback: FeedbackResult
)

interface AssessmentEngine {
    val isLiveEvaluationImplemented: Boolean
    fun validateCompatibility(
        instrument: InstrumentAssessmentDescriptor,
        lesson: LessonAssessmentSpec
    ): List<String>

    fun evaluate(
        instrument: InstrumentAssessmentDescriptor,
        lesson: LessonAssessmentSpec,
        detectedEvents: List<DetectedMusicalEvent>
    ): AssessmentResult
}

/**
 * Phase 1 Assessment Engine implementation.
 * Verifies data-driven slot compatibility against any InstrumentAssessmentDescriptor
 * (9-Kharak, 11-Kharak, 12-Kharak, etc.) and explicitly returns NOT_IMPLEMENTED_PHASE_1
 * for audio performance scoring.
 */
class Phase1AssessmentEngine : AssessmentEngine {

    override val isLiveEvaluationImplemented: Boolean = false

    override fun validateCompatibility(
        instrument: InstrumentAssessmentDescriptor,
        lesson: LessonAssessmentSpec
    ): List<String> {
        val available = instrument.availableSlotIds()
        return lesson.expectedEvents
            .map { it.slotReference }
            .filter { it !in available }
            .distinct()
    }

    override fun evaluate(
        instrument: InstrumentAssessmentDescriptor,
        lesson: LessonAssessmentSpec,
        detectedEvents: List<DetectedMusicalEvent>
    ): AssessmentResult {
        val missingSlots = validateCompatibility(instrument, lesson)
        if (missingSlots.isNotEmpty()) {
            return AssessmentResult(
                assessmentId = lesson.assessmentId,
                instrumentProfileId = instrument.profileId,
                status = AssessmentExecutionStatus.INSTRUMENT_MISMATCH,
                scorePercent = null,
                timingDetails = emptyList(),
                errorClassifications = listOf(ErrorClassification.INVALID_INSTRUMENT_SLOT),
                missingSlotReferences = missingSlots,
                feedback = FeedbackResult(
                    headlineFa = "ناهمخوانی با پروفایل ساز انتخاب‌شده",
                    detailFa = "برخی نواحی مورد انتظار درس در پروفایل فعلی ساز (${instrument.profileId}) تعریف نشده‌اند.",
                    suggestedActionFa = "پروفایل ساز سازگار را انتخاب کنید.",
                    isPlaceholderFeedback = true
                )
            )
        }

        val placeholderTimings = lesson.expectedEvents.map { expected ->
            TimingInformation(
                expectedTimeMs = expected.expectedTimeMs,
                actualTimeMs = null,
                offsetMs = null,
                status = TimingStatus.NOT_EVALUATED_PHASE_1
            )
        }

        return AssessmentResult(
            assessmentId = lesson.assessmentId,
            instrumentProfileId = instrument.profileId,
            status = AssessmentExecutionStatus.NOT_IMPLEMENTED_PHASE_1,
            scorePercent = null,
            timingDetails = placeholderTimings,
            errorClassifications = listOf(ErrorClassification.UNCLASSIFIED_PHASE_1),
            missingSlotReferences = emptyList(),
            feedback = FeedbackResult(
                headlineFa = "ارزیابی هوشمند اجرا در فاز ۲ فعال می‌شود",
                detailFa = "ساختار درس با پروفایل ${instrument.kharakCount} خرک بررسی شد، اما تشخیص نت و نمره‌دهی عملکرد در فاز ۱ پیاده‌سازی نشده است.",
                suggestedActionFa = "فعلاً می‌توانید ساختار درس و چیدمان ساز را مطالعه کنید.",
                isPlaceholderFeedback = true
            )
        )
    }
}
