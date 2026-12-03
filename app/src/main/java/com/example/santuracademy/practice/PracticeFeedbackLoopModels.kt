package com.example.santuracademy.practice

import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.LearningActivityType

/**
 * Phase 3-F Domain Models: Reusable Practice Goals, Lightweight Session Event Timeline,
 * Audio Observation Summary, and Complete Truthful Practice Session Summary.
 *
 * Scientific & Educational Integrity Rules:
 * - Strictly separates learner-confirmed actions (repetitions, self-assessment) from
 *   measured digital audio indicators (silence/noise/clipping/dBFS) and experimental
 *   candidate audio events (transients/onsets).
 * - Never claims Santur note recognition, kharak identification, Mizrab hand classification,
 *   or musical accuracy percentages (PENDING_EXPERT_VALIDATION).
 * - Designed to serialize concisely into existing Room v2 tables without storing raw audio.
 */

enum class PracticeGoalType(val labelFa: String) {
    REPETITION_TARGET("تکمیل تعداد تکرار هدف"),
    DURATION_TARGET("تمرین در مدت زمان هدف"),
    METRONOME_STEADY_TEMPO("تمرین منظم همراه با مترونوم"),
    AUDIO_OBSERVATION("مشاهده ورودی زنده صدا (اختیاری)"),
    GUIDED_STEP_SEQUENCE("اجرای گام‌های تمرین هدایت‌شده"),
    LESSON_ACTIVITY_PRACTICE("تمرین فعالیت درس"),
    REFLECTION_COMPLETION("بازنگری و خودارزیابی تمرین")
}

/**
 * Explicitly distinguishes how each criterion or feedback item is verified.
 */
enum class PracticeGoalCriterionSource(val labelFa: String) {
    LEARNER_CONFIRMED("تأیید هنرجو"),
    MEASURED_TIMER("زمان‌سنج اندازه‌گیری‌شده"),
    MEASURED_AUDIO_ACTIVITY("اندازه‌گیری سیگنال دیجیتال"),
    EXPERIMENTAL_AUDIO_ESTIMATE("تخمین آزمایشی رویداد صوتی"),
    MEASURED_METRONOME("وضعیت مترونوم")
}

data class PracticeGoalCompletionCriteria(
    val targetRepetitions: Int? = null,
    val targetDurationSeconds: Int? = null,
    val requireGuidedStepsCompleted: Boolean = false,
    val requireSelfAssessment: Boolean = false,
    val requireMetronomeUsed: Boolean = false,
    val requireAudioObserved: Boolean = false,
    val criterionSources: Set<PracticeGoalCriterionSource> = setOf(
        PracticeGoalCriterionSource.LEARNER_CONFIRMED
    )
) {
    init {
        if (targetRepetitions != null) {
            require(targetRepetitions >= 1) { "targetRepetitions must be >= 1 when specified" }
        }
        if (targetDurationSeconds != null) {
            require(targetDurationSeconds >= 10) { "targetDurationSeconds must be >= 10 when specified" }
        }
    }

    fun hasLearnerConfirmedCriterion(): Boolean =
        PracticeGoalCriterionSource.LEARNER_CONFIRMED in criterionSources

    fun hasMeasuredCriterion(): Boolean =
        PracticeGoalCriterionSource.MEASURED_TIMER in criterionSources ||
            PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY in criterionSources ||
            PracticeGoalCriterionSource.MEASURED_METRONOME in criterionSources
}

data class PracticeGoal(
    val goalId: String,
    val lessonId: String? = null,
    val activityId: String? = null,
    val goalType: PracticeGoalType,
    val titleFa: String,
    val childTitleFa: String = titleFa,
    val instructionFa: String,
    val childInstructionFa: String = instructionFa,
    val targetDurationSeconds: Int? = null,
    val targetRepetitions: Int? = null,
    val suggestedMetronomeBpm: Int? = null,
    val suggestedMeter: MetronomeMeter? = null,
    val learnerTrack: LearnerTrack? = null,
    val criteria: PracticeGoalCompletionCriteria
) {
    init {
        require(goalId.isNotBlank()) { "goalId must not be blank" }
        require(titleFa.isNotBlank()) { "titleFa must not be blank" }
        require(instructionFa.isNotBlank()) { "instructionFa must not be blank" }
        if (targetRepetitions != null) {
            require(targetRepetitions >= 1) { "targetRepetitions must be >= 1" }
        }
        if (targetDurationSeconds != null) {
            require(targetDurationSeconds >= 10) { "targetDurationSeconds must be >= 10" }
        }
        if (suggestedMetronomeBpm != null) {
            require(suggestedMetronomeBpm in 40..160) { "suggestedMetronomeBpm must be in 40..160" }
        }
    }

    fun resolvedTitleFa(isChild: Boolean): String = if (isChild) childTitleFa else titleFa

    fun resolvedInstructionFa(isChild: Boolean): String = if (isChild) childInstructionFa else instructionFa

    /**
     * Evaluates strictly verifiable completion criteria (never uses fabricated accuracy scores).
     */
    fun isGoalReached(
        confirmedRepetitions: Int,
        elapsedSeconds: Int,
        currentStepIndex: Int,
        totalSteps: Int,
        hasSelfAssessment: Boolean,
        metronomeUsed: Boolean,
        audioObserved: Boolean
    ): Boolean {
        val repsOk = criteria.targetRepetitions?.let { confirmedRepetitions >= it } ?: true
        val durationOk = criteria.targetDurationSeconds?.let { elapsedSeconds >= it } ?: true
        val stepsOk = if (criteria.requireGuidedStepsCompleted) {
            currentStepIndex >= (totalSteps - 1).coerceAtLeast(0)
        } else {
            true
        }
        val selfAssessmentOk = if (criteria.requireSelfAssessment) hasSelfAssessment else true
        val metronomeOk = if (criteria.requireMetronomeUsed) metronomeUsed else true
        val audioOk = if (criteria.requireAudioObserved) audioObserved else true

        return repsOk && durationOk && stepsOk && selfAssessmentOk && metronomeOk && audioOk
    }
}

object PracticeGoalFactory {

    fun forLessonActivity(
        lessonId: String,
        activityId: String,
        activityTitleFa: String,
        activityInstructionFa: String,
        activityType: LearningActivityType = LearningActivityType.GUIDED_PRACTICE,
        targetRepetitions: Int,
        recommendedDurationSeconds: Int,
        suggestedMeter: MetronomeMeter? = null,
        isChild: Boolean = false
    ): PracticeGoal {
        val safeReps = targetRepetitions.coerceAtLeast(1)
        val safeDuration = recommendedDurationSeconds.coerceAtLeast(30)
        val stableId = "goal_lesson_${lessonId}_${activityId}"

        val goalType = when (activityType) {
            LearningActivityType.REPETITION -> PracticeGoalType.REPETITION_TARGET
            LearningActivityType.REFLECTION -> PracticeGoalType.REFLECTION_COMPLETION
            else -> if (suggestedMeter != null) {
                PracticeGoalType.METRONOME_STEADY_TEMPO
            } else {
                PracticeGoalType.LESSON_ACTIVITY_PRACTICE
            }
        }

        val criterionSources = buildSet {
            add(PracticeGoalCriterionSource.LEARNER_CONFIRMED)
            if (suggestedMeter != null) add(PracticeGoalCriterionSource.MEASURED_METRONOME)
        }

        return PracticeGoal(
            goalId = stableId,
            lessonId = lessonId,
            activityId = activityId,
            goalType = goalType,
            titleFa = "هدف تمرین: $activityTitleFa",
            childTitleFa = "هدف این تمرین: $activityTitleFa",
            instructionFa = activityInstructionFa,
            childInstructionFa = activityInstructionFa,
            targetDurationSeconds = safeDuration,
            targetRepetitions = safeReps,
            suggestedMetronomeBpm = if (suggestedMeter != null) (if (isChild) 55 else 65) else null,
            suggestedMeter = suggestedMeter,
            learnerTrack = if (isChild) LearnerTrack.CHILD else LearnerTrack.ADULT,
            criteria = PracticeGoalCompletionCriteria(
                targetRepetitions = safeReps,
                targetDurationSeconds = null,
                requireGuidedStepsCompleted = false,
                requireSelfAssessment = activityType == LearningActivityType.REFLECTION,
                requireMetronomeUsed = false,
                requireAudioObserved = false,
                criterionSources = criterionSources
            )
        )
    }

    fun defaultStandaloneGoal(
        isChild: Boolean,
        targetRepetitions: Int = if (isChild) 3 else 4,
        recommendedDurationSeconds: Int = if (isChild) 60 else 90,
        suggestedMeter: MetronomeMeter? = null
    ): PracticeGoal = forStandalonePreset(
        goalType = PracticeGoalType.REPETITION_TARGET,
        isChild = isChild,
        targetRepetitions = targetRepetitions,
        targetDurationSeconds = recommendedDurationSeconds,
        suggestedMeter = suggestedMeter
    )

    fun standalonePresets(
        isChild: Boolean,
        suggestedMeter: MetronomeMeter? = null
    ): List<PracticeGoal> = listOf(
        forStandalonePreset(
            goalType = PracticeGoalType.REPETITION_TARGET,
            isChild = isChild,
            targetRepetitions = if (isChild) 3 else 4,
            targetDurationSeconds = if (isChild) 60 else 90,
            suggestedMeter = suggestedMeter
        ),
        forStandalonePreset(
            goalType = PracticeGoalType.DURATION_TARGET,
            isChild = isChild,
            targetRepetitions = if (isChild) 2 else 3,
            targetDurationSeconds = if (isChild) 60 else 120,
            suggestedMeter = suggestedMeter
        ),
        forStandalonePreset(
            goalType = PracticeGoalType.METRONOME_STEADY_TEMPO,
            isChild = isChild,
            targetRepetitions = if (isChild) 3 else 4,
            targetDurationSeconds = if (isChild) 60 else 90,
            suggestedMeter = suggestedMeter ?: MetronomeMeter.TWO_FOUR,
            suggestedBpm = if (isChild) 55 else 65
        ),
        forStandalonePreset(
            goalType = PracticeGoalType.AUDIO_OBSERVATION,
            isChild = isChild,
            targetRepetitions = if (isChild) 2 else 3,
            targetDurationSeconds = if (isChild) 45 else 60,
            suggestedMeter = suggestedMeter
        )
    )

    fun forStandalonePreset(
        goalType: PracticeGoalType,
        isChild: Boolean,
        targetRepetitions: Int = if (isChild) 3 else 4,
        targetDurationSeconds: Int = if (isChild) 60 else 90,
        suggestedMeter: MetronomeMeter? = null,
        suggestedBpm: Int? = null
    ): PracticeGoal {
        val safeReps = targetRepetitions.coerceAtLeast(1)
        val safeDuration = targetDurationSeconds.coerceAtLeast(30)
        val track = if (isChild) LearnerTrack.CHILD else LearnerTrack.ADULT
        val trackSlug = if (isChild) "child" else "adult"

        return when (goalType) {
            PracticeGoalType.DURATION_TARGET -> PracticeGoal(
                goalId = "goal_standalone_duration_$trackSlug",
                goalType = PracticeGoalType.DURATION_TARGET,
                titleFa = "تمرین پیوسته به مدت ${safeDuration / 60} دقیقه",
                childTitleFa = "تمرین آرام با زمان‌سنج",
                instructionFa = "زمان‌سنج را روشن کنید و در طول مدت هدف، حرکت یکنواخت و آرام روی خرک انتخابی انجام دهید.",
                childInstructionFa = "زمان‌سنج را روشن کن و با آرامش تا پایان زمان تمرین کن.",
                targetDurationSeconds = safeDuration,
                targetRepetitions = safeReps,
                suggestedMeter = suggestedMeter,
                learnerTrack = track,
                criteria = PracticeGoalCompletionCriteria(
                    targetRepetitions = null,
                    targetDurationSeconds = safeDuration,
                    criterionSources = setOf(PracticeGoalCriterionSource.MEASURED_TIMER)
                )
            )

            PracticeGoalType.METRONOME_STEADY_TEMPO -> PracticeGoal(
                goalId = "goal_standalone_metronome_$trackSlug",
                goalType = PracticeGoalType.METRONOME_STEADY_TEMPO,
                titleFa = "تمرین همگام با مترونوم آفلاین",
                childTitleFa = "تمرین آرام با صدای مترونوم",
                instructionFa = "مترونوم را روی تندای دلخواه روشن کنید، ضرب‌ها را بشمارید و تکرارهای تأییدشده خود را ثبت نمایید.",
                childInstructionFa = "مترونوم آرام را روشن کن، با ریتم آن پیش برو و تکرارهایت را بزن.",
                targetDurationSeconds = safeDuration,
                targetRepetitions = safeReps,
                suggestedMetronomeBpm = suggestedBpm ?: if (isChild) 55 else 65,
                suggestedMeter = suggestedMeter ?: MetronomeMeter.TWO_FOUR,
                learnerTrack = track,
                criteria = PracticeGoalCompletionCriteria(
                    targetRepetitions = safeReps,
                    requireMetronomeUsed = true,
                    criterionSources = setOf(
                        PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                        PracticeGoalCriterionSource.MEASURED_METRONOME
                    )
                )
            )

            PracticeGoalType.AUDIO_OBSERVATION -> PracticeGoal(
                goalId = "goal_standalone_audio_observe_$trackSlug",
                goalType = PracticeGoalType.AUDIO_OBSERVATION,
                titleFa = "تمرین همراه با مشاهده اختیاری ورودی صدا",
                childTitleFa = "تمرین با بررسی اختیاری صدای محیط",
                instructionFa = "در صورت تمایل تحلیل زنده صدا را فعال کنید تا سطح سیگنال دیجیتال و رویدادهای گذرای آزمایشی را ببینید.",
                childInstructionFa = "اگر خواستی میکروفون را روشن کن و سطح صدای تمرین را روی نوار ببین.",
                targetDurationSeconds = safeDuration,
                targetRepetitions = safeReps,
                suggestedMeter = suggestedMeter,
                learnerTrack = track,
                criteria = PracticeGoalCompletionCriteria(
                    targetRepetitions = safeReps,
                    requireAudioObserved = false, // Always optional so learner is never blocked without mic
                    criterionSources = setOf(
                        PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                        PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY
                    )
                )
            )

            else -> PracticeGoal(
                goalId = "goal_standalone_repetition_$trackSlug",
                goalType = PracticeGoalType.REPETITION_TARGET,
                titleFa = "انجام $safeReps تکرار آرام و کنترل‌شده",
                childTitleFa = "انجام $safeReps بار تمرین آرام",
                instructionFa = "یک خرک روی نمای افقی سنتور انتخاب کنید، هر دور را با آرامش بنوازید و دکمه ثبت تکرار را بزنید.",
                childInstructionFa = "یک خرک را روی سنتور انتخاب کن و بعد از هر بار تمرین، دکمه تکرار را بزن.",
                targetDurationSeconds = safeDuration,
                targetRepetitions = safeReps,
                suggestedMeter = suggestedMeter,
                learnerTrack = track,
                criteria = PracticeGoalCompletionCriteria(
                    targetRepetitions = safeReps,
                    criterionSources = setOf(PracticeGoalCriterionSource.LEARNER_CONFIRMED)
                )
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Section 9: Lightweight Practice Event Timeline
// ---------------------------------------------------------------------------

enum class PracticeTimelineEventCategory(val labelFa: String) {
    USER_CONFIRMED("تأیید هنرجو"),
    MEASURED_AUDIO("اندازه‌گیری صوتی"),
    ESTIMATED_AUDIO("تخمین آزمایشی"),
    METRONOME("مترونوم"),
    SESSION_LIFECYCLE("وضعیت نشست")
}

enum class PracticeTimelineEventType {
    SESSION_STARTED,
    PRACTICE_STEP_CHANGED,
    METRONOME_STARTED,
    METRONOME_STOPPED,
    AUDIO_INPUT_STARTED,
    AUDIO_INPUT_STOPPED,
    POSSIBLE_AUDIO_EVENT,
    AUDIO_QUALITY_WARNING,
    USER_REPETITION_CONFIRMED,
    SESSION_PAUSED,
    SESSION_RESUMED,
    GOAL_REACHED,
    SELF_ASSESSMENT_SELECTED,
    SESSION_COMPLETED,
    SESSION_RETRIED
}

data class PracticeTimelineEvent(
    val eventId: String,
    val relativeTimestampMs: Long,
    val category: PracticeTimelineEventCategory,
    val type: PracticeTimelineEventType,
    val labelFa: String,
    val detailFa: String? = null
) {
    init {
        require(eventId.isNotBlank()) { "eventId must not be blank" }
        require(relativeTimestampMs >= 0L) { "relativeTimestampMs must be >= 0" }
        require(labelFa.isNotBlank()) { "labelFa must not be blank" }
    }
}

// ---------------------------------------------------------------------------
// Section 6 & 7: Summarized Local Audio Observations & Complete Session Summary
// ---------------------------------------------------------------------------

/**
 * Lightweight, privacy-safe summary of audio observations within a practice session.
 * Contains ZERO raw PCM samples and strictly separates experimental candidate audio events
 * from learner-confirmed repetitions.
 */
data class PracticeAudioSessionSummary(
    val microphoneUsed: Boolean = false,
    val experimentalCandidateEventCount: Int = 0,
    val usableSignalObserved: Boolean = false,
    val reliableFrequencyObserved: Boolean = false,
    val silenceObserved: Boolean = false,
    val tooQuietObserved: Boolean = false,
    val excessiveNoiseObserved: Boolean = false,
    val clippingObserved: Boolean = false,
    val unreliableFrequencyObserved: Boolean = false,
    val lastReliableFrequencyHz: Double? = null
) {
    fun buildConciseObservationFa(): String {
        if (!microphoneUsed) {
            return "تحلیل زنده میکروفون در این نشست فعال نشده است (تمرین کاملاً آفلاین)."
        }
        val notes = buildList {
            if (usableSignalObserved) add("سیگنال دیجیتال قابل استفاده دریافت شد")
            if (experimentalCandidateEventCount > 0) {
                add("$experimentalCandidateEventCount رویداد گذرای آزمایشی (تخمینی)")
            }
            if (clippingObserved) add("کلیپینگ مشاهده شد")
            if (excessiveNoiseObserved) add("نویز محیط بالا بود")
            if (tooQuietObserved) add("سیگنال ضعیف مشاهده شد")
            if (silenceObserved && !usableSignalObserved) add("عمدتاً سکوت ثبت شد")
            if (unreliableFrequencyObserved && !reliableFrequencyObserved) {
                add("تخمین فرکانس نامطمئن بود")
            }
        }
        return if (notes.isEmpty()) {
            "ورودی صدا فعال شد؛ داده‌ای برای هشدار ثبت نشد."
        } else {
            notes.joinToString(" • ")
        }
    }
}

// ---------------------------------------------------------------------------
// Section 8: Truthful Practice Feedback Messages
// ---------------------------------------------------------------------------

enum class PracticeFeedbackSeverity {
    INFO,
    POSITIVE,
    WARNING
}

enum class PracticeFeedbackCode {
    PRACTICE_READY,
    PRACTICE_STARTED,
    MICROPHONE_RECEIVING,
    AUDIO_USABLE,
    INPUT_TOO_QUIET,
    SILENCE_DETECTED,
    EXCESSIVE_NOISE,
    CLIPPING_DETECTED,
    UNRELIABLE_FREQUENCY,
    POSSIBLE_AUDIO_EVENT,
    TARGET_DURATION_REACHED,
    REPETITION_TARGET_REACHED,
    GOAL_COMPLETED,
    SELF_ASSESSMENT_REQUIRED,
    SESSION_COMPLETED
}

data class PracticeFeedbackMessage(
    val code: PracticeFeedbackCode,
    val severity: PracticeFeedbackSeverity,
    val source: PracticeGoalCriterionSource,
    val messageFa: String,
    val isExperimentalEstimate: Boolean = false
)

// ---------------------------------------------------------------------------
// Section 11 & 12: Completion Summary & Conservative Adaptive Recommendations
// ---------------------------------------------------------------------------

enum class AdaptiveRecommendationAction(val buttonLabelFa: String) {
    REPEAT_SAME_GOAL("تکرار همین هدف تمرینی"),
    REDUCE_TEMPO("کاهش تندای مترونوم و تکرار"),
    SHORTEN_EXERCISE("کوتاه‌تر کردن تمرین و تکرار"),
    CONTINUE_SAME_TEMPO("ادامه تمرین با همین تندا"),
    OPTIONAL_INCREASE_REPETITIONS("افزایش اختیاری تکرار هدف (+۱)"),
    RETURN_TO_GUIDED_STEP("بازگشت به گام اول تمرین هدایت‌شده"),
    TAKE_SHORT_BREAK("استراحت کوتاه و بازگشت بعداً"),
    CONTINUE_NEXT_LESSON("ادامه به درس بعدی بازشده")
}

data class AdaptivePracticeRecommendation(
    val action: AdaptiveRecommendationAction,
    val titleFa: String,
    val explanationFa: String,
    val suggestedTempoBpm: Int? = null,
    val suggestedRepetitions: Int? = null,
    val learnerControlsChoice: Boolean = true
)

data class PracticeSessionSummary(
    val sessionId: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val lessonId: String?,
    val lessonTitleFa: String?,
    val goal: PracticeGoal,
    val durationSeconds: Int,
    val confirmedRepetitions: Int,
    val targetRepetitions: Int,
    val experimentalAudioEventCount: Int,
    val metronomeUsed: Boolean,
    val metronomeBpm: Int?,
    val metronomeMeter: MetronomeMeter?,
    val audioSummary: PracticeAudioSessionSummary,
    val selfAssessment: PracticeSelfAssessment?,
    val goalReached: Boolean,
    val completionStatus: PracticeSessionStatus,
    val retryCount: Int,
    val recommendation: AdaptivePracticeRecommendation
) {
    /**
     * Compact, privacy-safe summary formatted for existing Room v2 `practice_sessions.summaryFa`.
     * Never merges confirmed repetitions with experimental audio events and never claims a score.
     */
    fun toPersistedSummaryFa(isChild: Boolean): String = buildString {
        append(lessonTitleFa ?: goal.resolvedTitleFa(isChild))
        append(" • ")
        append("تکرار تأییدشده: $confirmedRepetitions/$targetRepetitions")
        if (experimentalAudioEventCount > 0) {
            append(" • رویداد صوتی آزمایشی: $experimentalAudioEventCount")
        }
        if (metronomeUsed && metronomeBpm != null && metronomeMeter != null) {
            append(" • مترونوم: ${metronomeMeter.displayFa} ($metronomeBpm BPM)")
        }
        if (audioSummary.microphoneUsed) {
            val flags = buildList {
                if (audioSummary.clippingObserved) add("کلیپینگ")
                if (audioSummary.excessiveNoiseObserved) add("نویز")
                if (audioSummary.usableSignalObserved) add("سیگنال قابل استفاده")
            }
            if (flags.isNotEmpty()) {
                append(" • صدا: ${flags.joinToString("، ")}")
            }
        }
        if (goalReached) {
            append(" • هدف تکمیل شد")
        }
        selfAssessment?.let { assessment ->
            append(" • خودارزیابی: ${assessment.resolvedLabelFa(isChild)}")
        }
        if (retryCount > 0) {
            append(" • تلاش مجدد: $retryCount")
        }
    }
}
