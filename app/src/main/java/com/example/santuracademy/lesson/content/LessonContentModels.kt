package com.example.santuracademy.lesson.content

import com.squareup.moshi.JsonClass

enum class ContentValidationStatus {
    PENDING_EXPERT_VALIDATION,
    DRAFT,
    EXPERT_VERIFIED
}

enum class LessonTrackFilter {
    CHILD,
    ADULT,
    BOTH
}

enum class LessonDifficulty {
    BEGINNER,
    FOUNDATION,
    INTERMEDIATE
}

enum class LearningActivityType {
    READING,
    GUIDED_PRACTICE,
    OBSERVATION,
    REPETITION,
    REFLECTION
}

enum class ReflectionOptionType {
    UNDERSTOOD,
    NEED_MORE_PRACTICE,
    REPEAT_LESSON
}

@JsonClass(generateAdapter = true)
data class LessonCatalogDocument(
    val schemaVersion: String,
    val contentVersion: String,
    val validationStatus: ContentValidationStatus,
    val noticeFa: String,
    val courses: List<CourseDefinition>
)

@JsonClass(generateAdapter = true)
data class CourseDefinition(
    val courseId: String,
    val titleFa: String,
    val subtitleFa: String,
    val targetInstrumentFamily: String,
    val supportedTracks: List<LessonTrackFilter>,
    val validationStatus: ContentValidationStatus,
    val levels: List<LevelDefinition>,
    val childTitleFa: String? = null,
    val childSubtitleFa: String? = null
) {
    fun resolvedTitleFa(isChild: Boolean): String =
        if (isChild && !childTitleFa.isNullOrBlank()) childTitleFa else titleFa

    fun resolvedSubtitleFa(isChild: Boolean): String =
        if (isChild && !childSubtitleFa.isNullOrBlank()) childSubtitleFa else subtitleFa
}

@JsonClass(generateAdapter = true)
data class LevelDefinition(
    val levelId: String,
    val orderIndex: Int,
    val track: LessonTrackFilter,
    val titleFa: String,
    val descriptionFa: String,
    val lessons: List<LessonDefinition>,
    val childTitleFa: String? = null,
    val childDescriptionFa: String? = null
) {
    fun resolvedTitleFa(isChild: Boolean): String =
        if (isChild && !childTitleFa.isNullOrBlank()) childTitleFa else titleFa

    fun resolvedDescriptionFa(isChild: Boolean): String =
        if (isChild && !childDescriptionFa.isNullOrBlank()) childDescriptionFa else descriptionFa
}

@JsonClass(generateAdapter = true)
data class LessonReflectionOption(
    val optionType: ReflectionOptionType,
    val labelFa: String,
    val childLabelFa: String? = null,
    val guidanceFa: String = "",
    val childGuidanceFa: String? = null
) {
    fun resolvedLabelFa(isChild: Boolean): String =
        if (isChild && !childLabelFa.isNullOrBlank()) childLabelFa else labelFa

    fun resolvedGuidanceFa(isChild: Boolean): String =
        if (isChild && !childGuidanceFa.isNullOrBlank()) childGuidanceFa else guidanceFa
}

@JsonClass(generateAdapter = true)
data class LessonActivityDefinition(
    val activityId: String,
    val orderIndex: Int,
    val type: LearningActivityType,
    val titleFa: String,
    val instructionFa: String,
    val bodyFa: String = "",
    val childTitleFa: String? = null,
    val childInstructionFa: String? = null,
    val childBodyFa: String? = null,
    val observationPromptFa: String? = null,
    val childObservationPromptFa: String? = null,
    val targetRepetitions: Int = 1,
    val recommendedDurationSeconds: Int = 60,
    val targetStringGroupIds: List<String> = emptyList(),
    val reflectionOptions: List<LessonReflectionOption> = emptyList(),
    val requiresCompletion: Boolean = true
) {
    fun resolvedTitleFa(isChild: Boolean): String =
        if (isChild && !childTitleFa.isNullOrBlank()) childTitleFa else titleFa

    fun resolvedInstructionFa(isChild: Boolean): String =
        if (isChild && !childInstructionFa.isNullOrBlank()) childInstructionFa else instructionFa

    fun resolvedBodyFa(isChild: Boolean): String =
        if (isChild && !childBodyFa.isNullOrBlank()) childBodyFa else bodyFa

    fun resolvedObservationPromptFa(isChild: Boolean): String? =
        if (isChild && !childObservationPromptFa.isNullOrBlank()) childObservationPromptFa else observationPromptFa
}

@JsonClass(generateAdapter = true)
data class LessonDefinition(
    val lessonId: String,
    val courseId: String,
    val levelId: String,
    val track: LessonTrackFilter,
    val orderIndex: Int,
    val titleFa: String,
    val summaryFa: String,
    val estimatedMinutes: Int,
    val validationStatus: ContentValidationStatus,
    val isArchitectureSample: Boolean,
    val prerequisites: List<String>,
    val learningObjectives: List<String>,
    val explanation: LessonExplanation,
    val demonstration: LessonDemonstration,
    val practiceActivities: List<PracticeActivityDefinition>,
    val assessmentDefinition: LessonAssessmentDefinition,
    val completionCriteria: CompletionCriteria,
    val feedbackMessages: FeedbackMessageSet,
    val difficulty: LessonDifficulty = LessonDifficulty.BEGINNER,
    val childTitleFa: String? = null,
    val childSummaryFa: String? = null,
    val introductionFa: String = "",
    val childIntroductionFa: String? = null,
    val childLearningObjectives: List<String> = emptyList(),
    val activities: List<LessonActivityDefinition> = emptyList()
) {
    fun resolvedTitleFa(isChild: Boolean): String =
        if (isChild && !childTitleFa.isNullOrBlank()) childTitleFa else titleFa

    fun resolvedSummaryFa(isChild: Boolean): String =
        if (isChild && !childSummaryFa.isNullOrBlank()) childSummaryFa else summaryFa

    fun resolvedIntroductionFa(isChild: Boolean): String {
        val chosen = if (isChild && !childIntroductionFa.isNullOrBlank()) {
            childIntroductionFa
        } else {
            introductionFa
        }
        return chosen.ifBlank { resolvedSummaryFa(isChild) }
    }

    fun resolvedObjectives(isChild: Boolean): List<String> =
        if (isChild && childLearningObjectives.isNotEmpty()) childLearningObjectives else learningObjectives

    /**
     * Returns explicit Phase 3-A structured activities when present, or synthesizes a compatible
     * activity sequence from Phase 1 v1.0.0 schema fields for full backward compatibility.
     */
    fun resolvedActivities(): List<LessonActivityDefinition> {
        if (activities.isNotEmpty()) {
            return activities.sortedBy { it.orderIndex }
        }
        val synthesized = mutableListOf<LessonActivityDefinition>()
        synthesized += LessonActivityDefinition(
            activityId = "${lessonId}_reading_legacy",
            orderIndex = 1,
            type = LearningActivityType.READING,
            titleFa = "مطالعه و توضیح درس",
            instructionFa = explanation.summaryFa,
            bodyFa = explanation.sections.joinToString("\n\n") { "${it.headingFa}\n${it.bodyFa}" },
            childInstructionFa = explanation.childFriendlyNoteFa
        )
        practiceActivities.forEachIndexed { idx, legacyPractice ->
            synthesized += LessonActivityDefinition(
                activityId = legacyPractice.activityId,
                orderIndex = idx + 2,
                type = LearningActivityType.GUIDED_PRACTICE,
                titleFa = legacyPractice.titleFa,
                instructionFa = legacyPractice.instructionFa,
                targetRepetitions = completionCriteria.minPracticeAttempts.coerceAtLeast(1),
                recommendedDurationSeconds = 60,
                targetStringGroupIds = legacyPractice.targetSlotReferences
            )
        }
        synthesized += LessonActivityDefinition(
            activityId = "${lessonId}_reflection_legacy",
            orderIndex = synthesized.size + 1,
            type = LearningActivityType.REFLECTION,
            titleFa = "بازخورد پایان درس",
            instructionFa = "احساس خود را درباره این درس انتخاب کنید.",
            reflectionOptions = defaultReflectionOptions()
        )
        return synthesized
    }

    companion object {
        fun defaultReflectionOptions(): List<LessonReflectionOption> = listOf(
            LessonReflectionOption(
                optionType = ReflectionOptionType.UNDERSTOOD,
                labelFa = "متوجه شدم و آماده ادامه هستم",
                childLabelFa = "یاد گرفتم! بریم بعدی",
                guidanceFa = "عالی است. می‌توانید درس را تکمیل کرده و به گام بعدی بروید."
            ),
            LessonReflectionOption(
                optionType = ReflectionOptionType.NEED_MORE_PRACTICE,
                labelFa = "نیاز به تمرین بیشتر دارم",
                childLabelFa = "دوست دارم کمی بیشتر تمرین کنم",
                guidanceFa = "می‌توانید قبل از ادامه، دوباره به بخش تمرین هدایت‌شده سر بزنید."
            ),
            LessonReflectionOption(
                optionType = ReflectionOptionType.REPEAT_LESSON,
                labelFa = "می‌خواهم این درس را از ابتدا تکرار کنم",
                childLabelFa = "بیا دوباره این درس رو مرور کنیم",
                guidanceFa = "هر زمان مایل بودید می‌توانید درس را از بخش اول دوباره مرور کنید."
            )
        )
    }
}

@JsonClass(generateAdapter = true)
data class LessonExplanation(
    val summaryFa: String,
    val childFriendlyNoteFa: String,
    val adultTechnicalNoteFa: String,
    val validationStatus: ContentValidationStatus,
    val sections: List<ExplanationSection>
)

@JsonClass(generateAdapter = true)
data class ExplanationSection(
    val sectionId: String,
    val headingFa: String,
    val bodyFa: String,
    val childHeadingFa: String? = null,
    val childBodyFa: String? = null
) {
    fun resolvedHeadingFa(isChild: Boolean): String =
        if (isChild && !childHeadingFa.isNullOrBlank()) childHeadingFa else headingFa

    fun resolvedBodyFa(isChild: Boolean): String =
        if (isChild && !childBodyFa.isNullOrBlank()) childBodyFa else bodyFa
}

@JsonClass(generateAdapter = true)
data class LessonDemonstration(
    val demonstrationId: String,
    val mode: String,
    val descriptionFa: String,
    val symbolicCueIds: List<String>,
    val status: String
)

@JsonClass(generateAdapter = true)
data class PracticeActivityDefinition(
    val activityId: String,
    val titleFa: String,
    val activityType: String,
    val instructionFa: String,
    val targetSlotReferences: List<String>,
    val targetTempoBpm: Int?,
    val status: String
)

@JsonClass(generateAdapter = true)
data class LessonAssessmentDefinition(
    val assessmentId: String,
    val mode: String,
    val requiredAccuracyPercent: Int,
    val maxTimingToleranceMs: Long,
    val evaluationStatus: String,
    val expectedCues: List<LessonExpectedCue>
)

@JsonClass(generateAdapter = true)
data class LessonExpectedCue(
    val cueId: String,
    val slotReference: String,
    val expectedTimeMs: Long,
    val durationMs: Long,
    val labelFa: String
)

@JsonClass(generateAdapter = true)
data class CompletionCriteria(
    val minPracticeAttempts: Int,
    val requireExplanationRead: Boolean,
    val requireAssessmentPass: Boolean,
    val requireAllActivitiesCompleted: Boolean = true,
    val requireReflectionSelection: Boolean = false
)

@JsonClass(generateAdapter = true)
data class FeedbackMessageSet(
    val onStartFa: String,
    val onEncouragementFa: String,
    val onNeedsPracticeFa: String,
    val onCompleteFa: String,
    val childOnCompleteFa: String? = null
) {
    fun resolvedOnCompleteFa(isChild: Boolean): String =
        if (isChild && !childOnCompleteFa.isNullOrBlank()) childOnCompleteFa else onCompleteFa
}

sealed interface LessonContentParseResult {
    data class Success(val catalog: LessonCatalogDocument) : LessonContentParseResult
    data class Failure(val reason: LessonParseFailureReason, val message: String) : LessonContentParseResult
}

enum class LessonParseFailureReason {
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    INVALID_CONTENT_STRUCTURE
}
