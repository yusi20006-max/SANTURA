package com.example.santuracademy.learning

import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonActivityDefinition
import com.example.santuracademy.lesson.content.LessonContentRepository
import com.example.santuracademy.lesson.content.LessonDefinition
import com.example.santuracademy.lesson.content.LessonTrackFilter
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.LessonRuntimeProgress
import com.example.santuracademy.progress.ProgressEngine
import com.example.santuracademy.progress.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * Pure-Kotlin, deterministic, instrument-independent and audio-independent Lesson Engine (Phase 3-A).
 *
 * Manages lesson loading, section/activity navigation, explicit state transitions
 * (NOT_STARTED -> IN_PROGRESS <-> PAUSED -> COMPLETED), activity completion,
 * practice repetition tracking, learner reflections, and restart-safe persistence.
 */
data class LessonSessionSnapshot(
    val learnerId: String,
    val learnerTrack: LearnerTrack,
    val lesson: LessonDefinition,
    val chapterId: String,
    val chapterTitleFa: String,
    val activities: List<LessonActivityDefinition>,
    val state: LessonExecutionState,
    val currentActivityIndex: Int,
    val completedActivityIds: Set<String>,
    val completedRepetitions: Int,
    val elapsedPracticeSeconds: Int,
    val reflectionChoice: LearnerReflectionChoice?,
    val nextLessonId: String?,
    val lastTransitionErrorFa: String? = null
) {
    val isChildTrack: Boolean
        get() = learnerTrack == LearnerTrack.CHILD

    val currentActivity: LessonActivityDefinition?
        get() = activities.getOrNull(currentActivityIndex)

    val canMovePrevious: Boolean
        get() = currentActivityIndex > 0

    val canMoveNext: Boolean
        get() = currentActivityIndex < activities.lastIndex

    val isCurrentActivityCompleted: Boolean
        get() = currentActivity?.activityId?.let { it in completedActivityIds } ?: false

    val requiredActivityIds: Set<String>
        get() = activities.filter { it.requiresCompletion }.map { it.activityId }.toSet()

    val allRequiredActivitiesCompleted: Boolean
        get() = activities.isNotEmpty() && requiredActivityIds.all { it in completedActivityIds }

    val reflectionRequirementMet: Boolean
        get() = !lesson.completionCriteria.requireReflectionSelection ||
            activities.none { it.type == LearningActivityType.REFLECTION } ||
            reflectionChoice != null

    val canCompleteLesson: Boolean
        get() = (state == LessonExecutionState.IN_PROGRESS || state == LessonExecutionState.PAUSED) &&
            allRequiredActivitiesCompleted &&
            reflectionRequirementMet

    val progressFraction: Float
        get() = if (activities.isEmpty()) {
            0f
        } else {
            val completedCount = activities.count { it.activityId in completedActivityIds }
            (completedCount.toFloat() / activities.size.toFloat()).coerceIn(0f, 1f)
        }
}

enum class LessonTransitionErrorReason {
    NO_ACTIVE_SESSION,
    LESSON_NOT_FOUND,
    INVALID_STATE_TRANSITION,
    INDEX_OUT_OF_BOUNDS,
    ACTIVITY_REQUIREMENTS_NOT_MET,
    LESSON_REQUIREMENTS_NOT_MET
}

sealed interface LessonTransitionResult {
    data class Success(val snapshot: LessonSessionSnapshot) : LessonTransitionResult
    data class InvalidTransition(
        val reason: LessonTransitionErrorReason,
        val messageFa: String
    ) : LessonTransitionResult
}

class LessonEngine(
    private val lessonContentRepository: LessonContentRepository,
    private val progressRepository: ProgressRepository,
    private val progressEngine: ProgressEngine,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _sessionState = MutableStateFlow<LessonSessionSnapshot?>(null)
    val sessionState: StateFlow<LessonSessionSnapshot?> = _sessionState.asStateFlow()

    /**
     * Loads a lesson for [learner], restoring any persisted [LessonRuntimeProgress] so the
     * learner can seamlessly resume after app restart, rotation, or navigation away.
     */
    suspend fun loadLesson(
        learner: LearnerProfile,
        lessonId: String,
        autoStartIfNotStarted: Boolean = false
    ): LessonTransitionResult {
        val lesson = lessonContentRepository.getLessonById(lessonId)
            ?: return LessonTransitionResult.InvalidTransition(
                reason = LessonTransitionErrorReason.LESSON_NOT_FOUND,
                messageFa = "درس مورد نظر در کاتالوگ محتوا یافت نشد."
            )

        val isChild = learner.track == LearnerTrack.CHILD
        val filter = if (isChild) LessonTrackFilter.CHILD else LessonTrackFilter.ADULT
        val courses = lessonContentRepository.getCoursesForTrack(filter)
        val containingChapter = courses
            .flatMap { it.levels }
            .firstOrNull { level -> level.lessons.any { it.lessonId == lessonId } }

        val orderedLessons = courses
            .flatMap { it.levels.sortedBy { lvl -> lvl.orderIndex } }
            .flatMap { it.lessons.sortedBy { l -> l.orderIndex } }
        val currentLessonIndex = orderedLessons.indexOfFirst { it.lessonId == lessonId }
        val nextLessonId = orderedLessons.getOrNull(currentLessonIndex + 1)?.lessonId

        val activities = lesson.resolvedActivities()
        val savedRuntime = progressRepository.getLessonRuntimeProgress(learner.learnerId, lessonId)
        val completionRecord = progressRepository.observeLessonCompletions(learner.learnerId)
            .first()
            .firstOrNull { it.lessonId == lessonId }

        val restoredState = when {
            savedRuntime != null -> savedRuntime.state
            completionRecord?.status == LessonCompletionStatus.COMPLETED -> LessonExecutionState.COMPLETED
            else -> LessonExecutionState.NOT_STARTED
        }

        val validActivityIds = activities.map { it.activityId }.toSet()
        val restoredCompletedIds = savedRuntime?.completedActivityIds
            ?.filterTo(mutableSetOf()) { it in validActivityIds }
            ?: if (restoredState == LessonExecutionState.COMPLETED) validActivityIds else emptySet()

        val clampedIndex = (savedRuntime?.currentActivityIndex ?: 0)
            .coerceIn(0, (activities.lastIndex).coerceAtLeast(0))

        val snapshot = LessonSessionSnapshot(
            learnerId = learner.learnerId,
            learnerTrack = learner.track,
            lesson = lesson,
            chapterId = containingChapter?.levelId ?: lesson.levelId,
            chapterTitleFa = containingChapter?.resolvedTitleFa(isChild) ?: lesson.levelId,
            activities = activities,
            state = restoredState,
            currentActivityIndex = clampedIndex,
            completedActivityIds = restoredCompletedIds,
            completedRepetitions = (savedRuntime?.completedRepetitions ?: 0).coerceAtLeast(0),
            elapsedPracticeSeconds = (savedRuntime?.elapsedPracticeSeconds ?: 0).coerceAtLeast(0),
            reflectionChoice = savedRuntime?.reflectionChoice,
            nextLessonId = nextLessonId,
            lastTransitionErrorFa = null
        )
        _sessionState.value = snapshot

        return if (autoStartIfNotStarted && snapshot.state == LessonExecutionState.NOT_STARTED) {
            startLesson()
        } else {
            LessonTransitionResult.Success(snapshot)
        }
    }

    suspend fun startLesson(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (current.state != LessonExecutionState.NOT_STARTED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "درس در وضعیت فعلی (${current.state}) قابل شروع مجدد نیست؛ از ادامه یا بازشروع استفاده کنید."
            )
        }
        val updated = current.copy(
            state = LessonExecutionState.IN_PROGRESS,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        progressEngine.recordLessonStarted(
            learnerId = updated.learnerId,
            courseId = updated.lesson.courseId,
            chapterId = updated.chapterId,
            lessonId = updated.lesson.lessonId,
            lessonTitleFa = updated.lesson.resolvedTitleFa(updated.isChildTrack),
            nowEpochMs = clockEpochMs()
        )
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun pauseLesson(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (current.state != LessonExecutionState.IN_PROGRESS) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "تنها درسی که در حال اجراست قابل توقف موقت است."
            )
        }
        val updated = current.copy(
            state = LessonExecutionState.PAUSED,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun resumeLesson(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (current.state != LessonExecutionState.PAUSED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "درس در حالت توقف نیست تا ادامه داده شود."
            )
        }
        val updated = current.copy(
            state = LessonExecutionState.IN_PROGRESS,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun nextActivity(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (!current.canMoveNext) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS,
                messageFa = "در آخرین بخش درس قرار دارید."
            )
        }
        return goToActivity(current.currentActivityIndex + 1)
    }

    suspend fun previousActivity(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (!current.canMovePrevious) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS,
                messageFa = "در نخستین بخش درس قرار دارید."
            )
        }
        return goToActivity(current.currentActivityIndex - 1)
    }

    suspend fun goToActivity(index: Int): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (index !in current.activities.indices) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS,
                messageFa = "شماره بخش انتخاب‌شده معتبر نیست."
            )
        }
        val transitioningFromNotStarted = current.state == LessonExecutionState.NOT_STARTED
        val ensuredState = if (transitioningFromNotStarted) {
            LessonExecutionState.IN_PROGRESS
        } else {
            current.state
        }
        val updated = current.copy(
            state = ensuredState,
            currentActivityIndex = index,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        if (transitioningFromNotStarted) {
            progressEngine.recordLessonStarted(
                learnerId = updated.learnerId,
                courseId = updated.lesson.courseId,
                chapterId = updated.chapterId,
                lessonId = updated.lesson.lessonId,
                lessonTitleFa = updated.lesson.resolvedTitleFa(updated.isChildTrack),
                nowEpochMs = clockEpochMs()
            )
        }
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun completeCurrentActivity(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        val activity = current.currentActivity ?: return invalidTransition(
            current = current,
            reason = LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS,
            messageFa = "فعالیت فعالی برای ثبت وجود ندارد."
        )
        if (current.state == LessonExecutionState.NOT_STARTED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "ابتدا درس را شروع کنید."
            )
        }
        if (current.state == LessonExecutionState.COMPLETED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "این درس قبلاً تکمیل شده است؛ برای تمرین مجدد از بازشروع درس استفاده کنید."
            )
        }
        if (activity.type == LearningActivityType.REFLECTION && current.reflectionChoice == null) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.ACTIVITY_REQUIREMENTS_NOT_MET,
                messageFa = "لطفاً ابتدا یکی از گزینه‌های بازخورد را انتخاب کنید."
            )
        }
        if (
            activity.type == LearningActivityType.REPETITION &&
            current.completedRepetitions < activity.targetRepetitions.coerceAtLeast(1)
        ) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.ACTIVITY_REQUIREMENTS_NOT_MET,
                messageFa = "لطفاً ابتدا تعداد تکرار هدف (${activity.targetRepetitions.coerceAtLeast(1)} بار) را انجام دهید."
            )
        }
        val updated = current.copy(
            state = if (current.state == LessonExecutionState.PAUSED) LessonExecutionState.IN_PROGRESS else current.state,
            completedActivityIds = current.completedActivityIds + activity.activityId,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun recordRepetition(increment: Int = 1): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (increment <= 0) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.ACTIVITY_REQUIREMENTS_NOT_MET,
                messageFa = "تعداد تکرار باید بزرگ‌تر از صفر باشد."
            )
        }
        if (current.state == LessonExecutionState.NOT_STARTED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "ابتدا درس را شروع کنید."
            )
        }
        if (current.state == LessonExecutionState.COMPLETED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "درس تکمیل شده است؛ برای تکرار دوباره، درس را بازشروع کنید."
            )
        }
        val activity = current.currentActivity
        val newRepetitions = (current.completedRepetitions.toLong() + increment.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val updatedCompleted = if (
            activity != null &&
            (activity.type == LearningActivityType.REPETITION || activity.type == LearningActivityType.GUIDED_PRACTICE) &&
            newRepetitions >= activity.targetRepetitions.coerceAtLeast(1)
        ) {
            current.completedActivityIds + activity.activityId
        } else {
            current.completedActivityIds
        }

        val updated = current.copy(
            state = if (current.state == LessonExecutionState.PAUSED) LessonExecutionState.IN_PROGRESS else current.state,
            completedRepetitions = newRepetitions,
            completedActivityIds = updatedCompleted,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun recordPracticeContribution(
        activityId: String?,
        addedSeconds: Int,
        addedRepetitions: Int,
        markActivityCompleted: Boolean = true
    ): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (addedSeconds < 0 || addedRepetitions < 0) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.ACTIVITY_REQUIREMENTS_NOT_MET,
                messageFa = "مدت تمرین یا تعداد تکرار نمی‌تواند منفی باشد."
            )
        }
        val validActivityIds = current.activities.map { it.activityId }.toSet()
        if (activityId != null && activityId !in validActivityIds) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS,
                messageFa = "شناسه فعالیت تمرینی در این درس معتبر نیست."
            )
        }
        val resolvedActivityId = activityId ?: current.currentActivity?.activityId
        val updatedCompleted = if (markActivityCompleted && resolvedActivityId != null && resolvedActivityId in validActivityIds) {
            current.completedActivityIds + resolvedActivityId
        } else {
            current.completedActivityIds
        }
        val transitioningFromNotStarted = current.state == LessonExecutionState.NOT_STARTED
        val safeReps = (current.completedRepetitions.toLong() + addedRepetitions.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val safeSeconds = (current.elapsedPracticeSeconds.toLong() + addedSeconds.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val updated = current.copy(
            state = if (current.state == LessonExecutionState.COMPLETED) {
                LessonExecutionState.COMPLETED
            } else {
                LessonExecutionState.IN_PROGRESS
            },
            completedRepetitions = safeReps,
            elapsedPracticeSeconds = safeSeconds,
            completedActivityIds = updatedCompleted,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        if (transitioningFromNotStarted) {
            progressEngine.recordLessonStarted(
                learnerId = updated.learnerId,
                courseId = updated.lesson.courseId,
                chapterId = updated.chapterId,
                lessonId = updated.lesson.lessonId,
                lessonTitleFa = updated.lesson.resolvedTitleFa(updated.isChildTrack),
                nowEpochMs = clockEpochMs()
            )
        }
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    suspend fun selectReflection(optionType: ReflectionOptionType): LessonTransitionResult {
        val choice = when (optionType) {
            ReflectionOptionType.UNDERSTOOD -> LearnerReflectionChoice.UNDERSTOOD
            ReflectionOptionType.NEED_MORE_PRACTICE -> LearnerReflectionChoice.NEED_MORE_PRACTICE
            ReflectionOptionType.REPEAT_LESSON -> LearnerReflectionChoice.REPEAT_LESSON
        }
        return selectReflection(choice)
    }

    suspend fun selectReflection(choice: LearnerReflectionChoice): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (current.state == LessonExecutionState.NOT_STARTED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "ابتدا درس را شروع کنید."
            )
        }
        if (current.state == LessonExecutionState.COMPLETED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "این درس تکمیل شده است؛ برای ثبت بازخورد جدید درس را بازشروع کنید."
            )
        }
        val currentAct = current.currentActivity
        val reflectionActivityIds = if (currentAct?.type == LearningActivityType.REFLECTION) {
            setOf(currentAct.activityId)
        } else {
            current.activities
                .filter { it.type == LearningActivityType.REFLECTION }
                .map { it.activityId }
                .toSet()
        }

        val updated = current.copy(
            state = if (current.state == LessonExecutionState.PAUSED) LessonExecutionState.IN_PROGRESS else current.state,
            reflectionChoice = choice,
            completedActivityIds = current.completedActivityIds + reflectionActivityIds,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        progressEngine.recordLearnerReflection(
            learnerId = updated.learnerId,
            lessonTitleFa = updated.lesson.resolvedTitleFa(updated.isChildTrack),
            choice = choice,
            nowEpochMs = clockEpochMs()
        )
        return LessonTransitionResult.Success(updated)
    }

    suspend fun completeLesson(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        if (current.state != LessonExecutionState.IN_PROGRESS && current.state != LessonExecutionState.PAUSED) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
                messageFa = "درس باید ابتدا در حال اجرا باشد تا تکمیل شود."
            )
        }
        if (!current.allRequiredActivitiesCompleted || !current.reflectionRequirementMet) {
            return invalidTransition(
                current = current,
                reason = LessonTransitionErrorReason.LESSON_REQUIREMENTS_NOT_MET,
                messageFa = "لطفاً ابتدا تمام بخش‌های الزامی درس را کامل کنید."
            )
        }

        val now = clockEpochMs()
        val filter = if (current.isChildTrack) LessonTrackFilter.CHILD else LessonTrackFilter.ADULT
        val chapterLessons = lessonContentRepository.getCoursesForTrack(filter)
            .flatMap { it.levels }
            .firstOrNull { it.levelId == current.chapterId }
            ?.lessons
            .orEmpty()
        val existingCompletedIds = progressRepository.observeLessonCompletions(current.learnerId)
            .first()
            .filter { it.status == LessonCompletionStatus.COMPLETED }
            .map { it.lessonId }
            .toSet()
        val chapterCompletedAfter = (existingCompletedIds + current.lesson.lessonId)
            .count { id -> chapterLessons.any { it.lessonId == id } }

        val updated = current.copy(
            state = LessonExecutionState.COMPLETED,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        progressEngine.recordLessonCompleted(
            learnerId = updated.learnerId,
            courseId = updated.lesson.courseId,
            chapterId = updated.chapterId,
            lessonId = updated.lesson.lessonId,
            lessonTitleFa = updated.lesson.resolvedTitleFa(updated.isChildTrack),
            completedActivityIds = updated.completedActivityIds,
            currentActivityIndex = updated.currentActivityIndex,
            completedRepetitions = updated.completedRepetitions,
            elapsedPracticeSeconds = updated.elapsedPracticeSeconds,
            reflectionChoice = updated.reflectionChoice,
            totalChapterLessonsCount = chapterLessons.size,
            completedChapterLessonsCountAfterThis = chapterCompletedAfter,
            nowEpochMs = now,
            chapterTitleFa = updated.chapterTitleFa
        )
        return LessonTransitionResult.Success(updated)
    }

    suspend fun restartLesson(): LessonTransitionResult {
        val current = _sessionState.value ?: return noSessionError()
        val updated = current.copy(
            state = LessonExecutionState.IN_PROGRESS,
            currentActivityIndex = 0,
            completedActivityIds = emptySet(),
            completedRepetitions = 0,
            reflectionChoice = null,
            lastTransitionErrorFa = null
        )
        _sessionState.value = updated
        persistRuntime(updated)
        return LessonTransitionResult.Success(updated)
    }

    fun clearActiveSession() {
        _sessionState.value = null
    }

    private suspend fun persistRuntime(snapshot: LessonSessionSnapshot) {
        progressEngine.saveLessonRuntimeState(
            LessonRuntimeProgress(
                recordId = "${snapshot.learnerId}_${snapshot.lesson.lessonId}",
                learnerId = snapshot.learnerId,
                courseId = snapshot.lesson.courseId,
                chapterId = snapshot.chapterId,
                lessonId = snapshot.lesson.lessonId,
                state = snapshot.state,
                currentActivityIndex = snapshot.currentActivityIndex,
                completedActivityIds = snapshot.completedActivityIds,
                completedRepetitions = snapshot.completedRepetitions,
                elapsedPracticeSeconds = snapshot.elapsedPracticeSeconds,
                reflectionChoice = snapshot.reflectionChoice,
                lastUpdatedEpochMs = clockEpochMs()
            )
        )
    }

    private fun noSessionError(): LessonTransitionResult.InvalidTransition =
        LessonTransitionResult.InvalidTransition(
            reason = LessonTransitionErrorReason.NO_ACTIVE_SESSION,
            messageFa = "هیچ درس فعالی بارگذاری نشده است."
        )

    private fun invalidTransition(
        current: LessonSessionSnapshot,
        reason: LessonTransitionErrorReason,
        messageFa: String
    ): LessonTransitionResult.InvalidTransition {
        _sessionState.value = current.copy(lastTransitionErrorFa = messageFa)
        return LessonTransitionResult.InvalidTransition(reason, messageFa)
    }
}
