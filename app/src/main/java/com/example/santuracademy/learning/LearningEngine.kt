package com.example.santuracademy.learning

import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.CourseDefinition
import com.example.santuracademy.lesson.content.LessonContentRepository
import com.example.santuracademy.lesson.content.LessonDefinition
import com.example.santuracademy.lesson.content.LessonTrackFilter
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.ProgressEngine
import com.example.santuracademy.progress.ProgressRepository
import kotlinx.coroutines.flow.first

/**
 * Learning Engine.
 * Strictly decoupled from any specific instrument layout (does NOT import instrument.profile or instrument.engine)
 * and decoupled from the Audio Engine.
 * Coordinates track-specific learning paths, prerequisite checks, real stored progress summaries, and lesson framing.
 */

data class LearningPathItem(
    val lesson: LessonDefinition,
    val levelTitleFa: String,
    val isUnlocked: Boolean,
    val completionStatus: LessonCompletionStatus,
    val chapterId: String = lesson.levelId,
    val executionState: LessonExecutionState = LessonExecutionState.NOT_STARTED,
    val currentActivityIndex: Int = 0,
    val totalActivitiesCount: Int = lesson.resolvedActivities().size,
    val completedActivitiesCount: Int = 0,
    val reflectionChoice: LearnerReflectionChoice? = null,
    val lastUpdatedEpochMs: Long? = null
) {
    val isCompleted: Boolean
        get() = completionStatus == LessonCompletionStatus.COMPLETED ||
            completionStatus == LessonCompletionStatus.SAMPLE_STUDIED ||
            executionState == LessonExecutionState.COMPLETED

    val isInProgressOrPaused: Boolean
        get() = !isCompleted &&
            (executionState == LessonExecutionState.IN_PROGRESS || executionState == LessonExecutionState.PAUSED)
}

data class LearningPathSnapshot(
    val track: LearnerTrack,
    val catalogSchemaVersion: String,
    val contentVersion: String,
    val noticeFa: String,
    val courses: List<CourseDefinition>,
    val items: List<LearningPathItem>,
    val currentChapterTitleFa: String? = null,
    val activeResumableItem: LearningPathItem? = null,
    val nextRecommendedItem: LearningPathItem? = null,
    val recentlyCompletedItems: List<LearningPathItem> = emptyList(),
    val completedLessonsCount: Int = items.count { it.isCompleted },
    val totalLessonsCount: Int = items.size
) {
    val overallProgressFraction: Float
        get() = if (totalLessonsCount <= 0) {
            0f
        } else {
            (completedLessonsCount.toFloat() / totalLessonsCount.toFloat()).coerceIn(0f, 1f)
        }

    val overallProgressPercent: Int
        get() = (overallProgressFraction * 100f).toInt().coerceIn(0, 100)

    val totalChaptersCount: Int
        get() {
            val courseLevelsCount = courses.sumOf { it.levels.size }
            return if (courseLevelsCount > 0) courseLevelsCount else items.map { it.chapterId }.distinct().size
        }

    val completedChaptersCount: Int
        get() {
            if (items.isEmpty()) return 0
            val byChapter = items.groupBy { it.chapterId }
            return byChapter.values.count { chapterItems ->
                chapterItems.isNotEmpty() && chapterItems.all { it.isCompleted }
            }
        }

    val upcomingUnlockedItems: List<LearningPathItem>
        get() = items.filter { it.isUnlocked && !it.isCompleted }
}

data class TrackTailoredLessonOverview(
    val lesson: LessonDefinition,
    val learnerTrack: LearnerTrack,
    val primaryNoteFa: String,
    val prerequisitesSatisfied: Boolean,
    val missingPrerequisiteIds: List<String>,
    val completionStatus: LessonCompletionStatus,
    val showTechnicalDetails: Boolean,
    val executionState: LessonExecutionState = LessonExecutionState.NOT_STARTED,
    val currentActivityIndex: Int = 0,
    val totalActivitiesCount: Int = lesson.resolvedActivities().size,
    val completedActivitiesCount: Int = 0,
    val chapterTitleFa: String = "",
    val prerequisiteTitlesFa: List<String> = emptyList()
)

class LearningEngine(
    private val lessonContentRepository: LessonContentRepository,
    private val progressRepository: ProgressRepository,
    private val progressEngine: ProgressEngine
) {
    suspend fun getLearningPath(learner: LearnerProfile): LearningPathSnapshot {
        val catalog = lessonContentRepository.loadCatalog()
        val isChild = learner.track == LearnerTrack.CHILD
        val filter = if (isChild) LessonTrackFilter.CHILD else LessonTrackFilter.ADULT
        val courses = lessonContentRepository.getCoursesForTrack(filter)
        val completions = progressRepository.observeLessonCompletions(learner.learnerId).first()
        val runtimeList = progressRepository.observeLessonRuntimeProgress(learner.learnerId).first()
        val completionMap = completions.associateBy { it.lessonId }
        val runtimeMap = runtimeList.associateBy { it.lessonId }

        val items = courses.flatMap { course ->
            course.levels.sortedBy { it.orderIndex }.flatMap { level ->
                val resolvedLevelTitle = level.resolvedTitleFa(isChild)
                level.lessons.sortedBy { it.orderIndex }.map { lesson ->
                    val completion = completionMap[lesson.lessonId]
                    val runtime = runtimeMap[lesson.lessonId]
                    val totalActivities = lesson.resolvedActivities().size
                    val status = when {
                        completion?.status == LessonCompletionStatus.COMPLETED ||
                            completion?.status == LessonCompletionStatus.SAMPLE_STUDIED -> completion.status
                        runtime?.state == LessonExecutionState.COMPLETED -> LessonCompletionStatus.COMPLETED
                        runtime?.state == LessonExecutionState.IN_PROGRESS ||
                            runtime?.state == LessonExecutionState.PAUSED -> LessonCompletionStatus.IN_PROGRESS
                        else -> LessonCompletionStatus.NOT_STARTED
                    }
                    val executionState = when {
                        runtime != null -> runtime.state
                        status == LessonCompletionStatus.COMPLETED ||
                            status == LessonCompletionStatus.SAMPLE_STUDIED -> LessonExecutionState.COMPLETED
                        else -> LessonExecutionState.NOT_STARTED
                    }
                    val unlocked = arePrerequisitesMet(lesson.prerequisites, completionMap)
                    LearningPathItem(
                        lesson = lesson,
                        levelTitleFa = resolvedLevelTitle,
                        isUnlocked = unlocked,
                        completionStatus = status,
                        chapterId = level.levelId,
                        executionState = executionState,
                        currentActivityIndex = runtime?.currentActivityIndex ?: 0,
                        totalActivitiesCount = totalActivities,
                        completedActivitiesCount = runtime?.completedActivityIds?.size
                            ?: if (executionState == LessonExecutionState.COMPLETED) totalActivities else 0,
                        reflectionChoice = runtime?.reflectionChoice,
                        lastUpdatedEpochMs = runtime?.lastUpdatedEpochMs ?: completion?.completedAtEpochMs
                    )
                }
            }
        }

        val activeResumable = items
            .filter { it.isUnlocked && it.isInProgressOrPaused }
            .maxByOrNull { it.lastUpdatedEpochMs ?: 0L }

        val nextRecommended = activeResumable
            ?: items.firstOrNull { it.isUnlocked && !it.isCompleted }
            ?: items.lastOrNull()

        val recentlyCompleted = items
            .filter { it.isCompleted }
            .sortedByDescending { it.lastUpdatedEpochMs ?: 0L }

        val currentChapterTitle = nextRecommended?.levelTitleFa
            ?: items.firstOrNull()?.levelTitleFa

        return LearningPathSnapshot(
            track = learner.track,
            catalogSchemaVersion = catalog?.schemaVersion ?: "1.1.0",
            contentVersion = catalog?.contentVersion ?: "unknown",
            noticeFa = catalog?.noticeFa.orEmpty(),
            courses = courses,
            items = items,
            currentChapterTitleFa = currentChapterTitle,
            activeResumableItem = activeResumable,
            nextRecommendedItem = nextRecommended,
            recentlyCompletedItems = recentlyCompleted,
            completedLessonsCount = items.count { it.isCompleted },
            totalLessonsCount = items.size
        )
    }

    suspend fun getLessonOverview(
        learner: LearnerProfile,
        lessonId: String
    ): TrackTailoredLessonOverview? {
        val lesson = lessonContentRepository.getLessonById(lessonId) ?: return null
        val isChild = learner.track == LearnerTrack.CHILD
        val completions = progressRepository.observeLessonCompletions(learner.learnerId).first()
        val runtime = progressRepository.getLessonRuntimeProgress(learner.learnerId, lessonId)
        val completionMap = completions.associateBy { it.lessonId }
        val filter = if (isChild) LessonTrackFilter.CHILD else LessonTrackFilter.ADULT
        val coursesForTrack = lessonContentRepository.getCoursesForTrack(filter)
        val chapter = coursesForTrack
            .flatMap { it.levels }
            .firstOrNull { lvl -> lvl.lessons.any { it.lessonId == lessonId } }
        val lessonLookup = coursesForTrack
            .flatMap { it.levels }
            .flatMap { it.lessons }
            .associateBy { it.lessonId }

        val missingPrereqs = lesson.prerequisites.filterNot { prereqId ->
            val st = completionMap[prereqId]?.status
            st == LessonCompletionStatus.COMPLETED || st == LessonCompletionStatus.SAMPLE_STUDIED
        }
        val prerequisiteTitles = lesson.prerequisites.map { prereqId ->
            lessonLookup[prereqId]?.resolvedTitleFa(isChild)
                ?: lessonContentRepository.getLessonById(prereqId)?.resolvedTitleFa(isChild)
                ?: prereqId
        }

        val primaryNote = when (learner.track) {
            LearnerTrack.CHILD -> lesson.explanation.childFriendlyNoteFa
            LearnerTrack.ADULT -> lesson.explanation.adultTechnicalNoteFa
        }

        val completionStatus = completionMap[lesson.lessonId]?.status ?: when (runtime?.state) {
            LessonExecutionState.IN_PROGRESS, LessonExecutionState.PAUSED -> LessonCompletionStatus.IN_PROGRESS
            LessonExecutionState.COMPLETED -> LessonCompletionStatus.COMPLETED
            else -> LessonCompletionStatus.NOT_STARTED
        }

        val executionState = runtime?.state ?: when (completionStatus) {
            LessonCompletionStatus.COMPLETED, LessonCompletionStatus.SAMPLE_STUDIED -> LessonExecutionState.COMPLETED
            LessonCompletionStatus.IN_PROGRESS -> LessonExecutionState.IN_PROGRESS
            LessonCompletionStatus.NOT_STARTED -> LessonExecutionState.NOT_STARTED
        }

        val activities = lesson.resolvedActivities()
        return TrackTailoredLessonOverview(
            lesson = lesson,
            learnerTrack = learner.track,
            primaryNoteFa = primaryNote,
            prerequisitesSatisfied = missingPrereqs.isEmpty(),
            missingPrerequisiteIds = missingPrereqs,
            completionStatus = completionStatus,
            showTechnicalDetails = learner.preferences.showTechnicalMetadata,
            executionState = executionState,
            currentActivityIndex = runtime?.currentActivityIndex ?: 0,
            totalActivitiesCount = activities.size,
            completedActivitiesCount = runtime?.completedActivityIds?.size
                ?: if (executionState == LessonExecutionState.COMPLETED) activities.size else 0,
            chapterTitleFa = chapter?.resolvedTitleFa(isChild) ?: "",
            prerequisiteTitlesFa = prerequisiteTitles
        )
    }

    suspend fun markSampleLessonStudied(learner: LearnerProfile, lessonId: String): Boolean {
        val lesson = lessonContentRepository.getLessonById(lessonId) ?: return false
        progressEngine.recordSampleLessonStudied(
            learnerId = learner.learnerId,
            courseId = lesson.courseId,
            lessonId = lesson.lessonId,
            lessonTitleFa = lesson.titleFa
        )
        return true
    }

    private fun arePrerequisitesMet(
        prerequisites: List<String>,
        completions: Map<String, LessonCompletionRecord>
    ): Boolean {
        return prerequisites.all { id ->
            val status = completions[id]?.status
            status == LessonCompletionStatus.COMPLETED || status == LessonCompletionStatus.SAMPLE_STUDIED
        }
    }
}
