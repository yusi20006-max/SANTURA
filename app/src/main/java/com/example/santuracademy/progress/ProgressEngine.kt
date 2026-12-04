package com.example.santuracademy.progress

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

/**
 * Progress domain models and repository contract.
 * Completely independent of instrument model, kharak count, or audio engine.
 */

enum class LessonCompletionStatus {
    NOT_STARTED,
    IN_PROGRESS,
    SAMPLE_STUDIED,
    COMPLETED
}

enum class LessonExecutionState {
    NOT_STARTED,
    IN_PROGRESS,
    PAUSED,
    COMPLETED
}

enum class LearnerReflectionChoice {
    UNDERSTOOD,
    NEED_MORE_PRACTICE,
    REPEAT_LESSON
}

data class LessonCompletionRecord(
    val recordId: String,
    val learnerId: String,
    val courseId: String,
    val lessonId: String,
    val status: LessonCompletionStatus,
    val completedAtEpochMs: Long?,
    val notesFa: String
)

data class LessonRuntimeProgress(
    val recordId: String,
    val learnerId: String,
    val courseId: String,
    val chapterId: String,
    val lessonId: String,
    val state: LessonExecutionState,
    val currentActivityIndex: Int,
    val completedActivityIds: Set<String>,
    val completedRepetitions: Int,
    val elapsedPracticeSeconds: Int,
    val reflectionChoice: LearnerReflectionChoice?,
    val lastUpdatedEpochMs: Long
)

data class PracticeSessionRecord(
    val sessionId: String,
    val learnerId: String,
    val lessonId: String?,
    val startedAtEpochMs: Long,
    val durationSeconds: Int,
    val isPlaceholderSession: Boolean,
    val summaryFa: String,
    val repetitionCount: Int = 0,
    /**
     * Instrument profile snapshot pinned when this session started. `null` means the record has
     * no traceable snapshot (legacy rows written before schema v4, or sessions saved without a
     * pinned profile); see [InstrumentSnapshotRecord.SCHEMA_VERSION_LEGACY_UNKNOWN].
     */
    val instrumentSnapshot: InstrumentSnapshotRecord? = null
)

/**
 * Instrument-agnostic persistence reference for the instrument profile snapshot of a practice
 * session.
 *
 * The progress layer stays independent of the instrument model, kharak count, and audio engine
 * (see the file header), so only primitive identifiers and enum names are stored. Values are
 * copied verbatim at session save time: later edits or deletions of the instrument profile row
 * never rewrite an already-saved practice record.
 */
data class InstrumentSnapshotRecord(
    val profileId: String,
    val profileNameFa: String,
    val profileVersion: Int,
    /** [com.example.santuracademy.instrument.profile.InstrumentProfileCategory] name. */
    val category: String,
    /** [com.example.santuracademy.instrument.profile.ExpertValidationStatus] name. */
    val validationStatus: String,
    val schemaVersion: Int = SCHEMA_VERSION_V1
) {
    companion object {
        /** Explicit marker for sessions persisted before instrument snapshots existed. */
        const val SCHEMA_VERSION_LEGACY_UNKNOWN = 0
        /** Snapshot layout: profile id, name, version, category, validation status. */
        const val SCHEMA_VERSION_V1 = 1
    }
}

enum class HistoryEventType {
    PROFILE_CREATED,
    LESSON_OPENED,
    LESSON_STARTED,
    LESSON_STUDIED,
    LESSON_COMPLETED,
    PRACTICE_PLACEHOLDER_VISITED,
    PRACTICE_SESSION_COMPLETED,
    REFLECTION_RECORDED,
    MILESTONE_ACHIEVED
}

data class LearningHistoryEntry(
    val entryId: String,
    val learnerId: String,
    val eventType: HistoryEventType,
    val titleFa: String,
    val detailFa: String,
    val timestampEpochMs: Long
)

data class LearnerMilestone(
    val milestoneId: String,
    val learnerId: String,
    val code: String,
    val titleFa: String,
    val descriptionFa: String,
    val achievedAtEpochMs: Long
)

data class ProgressSummary(
    val learnerId: String,
    val completedLessonsCount: Int,
    val totalPracticeSeconds: Int,
    val practiceSessionsCount: Int,
    val milestonesCount: Int,
    val lastActivityEpochMs: Long?,
    val startedLessonsCount: Int = 0,
    val totalRepetitionsCount: Int = 0
) {
    val totalPracticeMinutes: Int
        get() = totalPracticeSeconds / 60
}

interface ProgressRepository {
    fun observeLessonCompletions(learnerId: String): Flow<List<LessonCompletionRecord>>
    fun observeLessonRuntimeProgress(learnerId: String): Flow<List<LessonRuntimeProgress>>
    fun observePracticeSessions(learnerId: String): Flow<List<PracticeSessionRecord>>
    fun observeLearningHistory(learnerId: String): Flow<List<LearningHistoryEntry>>
    fun observeMilestones(learnerId: String): Flow<List<LearnerMilestone>>

    suspend fun getLessonRuntimeProgress(learnerId: String, lessonId: String): LessonRuntimeProgress?
    suspend fun saveLessonRuntimeProgress(progress: LessonRuntimeProgress)
    suspend fun deleteLessonRuntimeProgress(learnerId: String, lessonId: String)

    suspend fun saveLessonCompletion(record: LessonCompletionRecord)
    suspend fun recordPracticeSession(session: PracticeSessionRecord)
    suspend fun appendHistory(entry: LearningHistoryEntry)
    suspend fun awardMilestoneIfAbsent(milestone: LearnerMilestone)
    suspend fun clearProgressForLearner(learnerId: String)
}

class ProgressEngine(
    private val progressRepository: ProgressRepository
) {
    fun observeProgressSummary(learnerId: String): Flow<ProgressSummary> {
        return combine(
            progressRepository.observeLessonCompletions(learnerId),
            progressRepository.observeLessonRuntimeProgress(learnerId),
            progressRepository.observePracticeSessions(learnerId),
            progressRepository.observeMilestones(learnerId),
            progressRepository.observeLearningHistory(learnerId)
        ) { completions, runtimeList, sessions, milestones, history ->
            val completedIds = completions
                .filter {
                    it.status == LessonCompletionStatus.COMPLETED ||
                        it.status == LessonCompletionStatus.SAMPLE_STUDIED
                }
                .map { it.lessonId }
                .toSet()

            val startedIds = (
                completions.filter { it.status != LessonCompletionStatus.NOT_STARTED }.map { it.lessonId } +
                    runtimeList.filter { it.state != LessonExecutionState.NOT_STARTED }.map { it.lessonId }
                ).toSet()

            val totalSeconds = sessions.sumOf { it.durationSeconds }
            val linkedSessionRepsByLesson = sessions
                .filter { it.lessonId != null }
                .groupBy { it.lessonId!! }
                .mapValues { (_, list) -> list.sumOf { it.repetitionCount } }
            val extraInLessonReps = runtimeList.sumOf { runtime ->
                val linkedForLesson = linkedSessionRepsByLesson[runtime.lessonId] ?: 0
                (runtime.completedRepetitions - linkedForLesson).coerceAtLeast(0)
            }
            val totalRepetitions = sessions.sumOf { it.repetitionCount } + extraInLessonReps

            val lastActivity = listOfNotNull(
                history.maxOfOrNull { it.timestampEpochMs },
                sessions.maxOfOrNull { it.startedAtEpochMs },
                completions.mapNotNull { it.completedAtEpochMs }.maxOrNull(),
                runtimeList.maxOfOrNull { it.lastUpdatedEpochMs }
            ).maxOrNull()

            ProgressSummary(
                learnerId = learnerId,
                completedLessonsCount = completedIds.size,
                totalPracticeSeconds = totalSeconds,
                practiceSessionsCount = sessions.size,
                milestonesCount = milestones.size,
                lastActivityEpochMs = lastActivity,
                startedLessonsCount = startedIds.size,
                totalRepetitionsCount = totalRepetitions
            )
        }
    }

    suspend fun recordProfileInitialized(learnerId: String, learnerName: String) {
        val now = System.currentTimeMillis()
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.PROFILE_CREATED,
                titleFa = "ساخت نمایه هنرجو",
                detailFa = "نمایه «$learnerName» در حافظه محلی ایجاد شد.",
                timestampEpochMs = now
            )
        )
        progressRepository.awardMilestoneIfAbsent(
            LearnerMilestone(
                milestoneId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                code = MILESTONE_WELCOME,
                titleFa = "آغاز سفر یادگیری سنتور",
                descriptionFa = "نمایه شخصی خود را با موفقیت ساختید.",
                achievedAtEpochMs = now
            )
        )
    }

    suspend fun recordLessonStarted(
        learnerId: String,
        courseId: String,
        chapterId: String,
        lessonId: String,
        lessonTitleFa: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val existingRuntime = progressRepository.getLessonRuntimeProgress(learnerId, lessonId)
        val initialRuntime = existingRuntime?.copy(
            state = LessonExecutionState.IN_PROGRESS,
            lastUpdatedEpochMs = nowEpochMs
        ) ?: LessonRuntimeProgress(
            recordId = "${learnerId}_$lessonId",
            learnerId = learnerId,
            courseId = courseId,
            chapterId = chapterId,
            lessonId = lessonId,
            state = LessonExecutionState.IN_PROGRESS,
            currentActivityIndex = 0,
            completedActivityIds = emptySet(),
            completedRepetitions = 0,
            elapsedPracticeSeconds = 0,
            reflectionChoice = null,
            lastUpdatedEpochMs = nowEpochMs
        )
        progressRepository.saveLessonRuntimeProgress(initialRuntime)
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.LESSON_STARTED,
                titleFa = "شروع درس",
                detailFa = lessonTitleFa,
                timestampEpochMs = nowEpochMs
            )
        )
    }

    suspend fun saveLessonRuntimeState(progress: LessonRuntimeProgress) {
        progressRepository.saveLessonRuntimeProgress(progress)
    }

    suspend fun recordLessonCompleted(
        learnerId: String,
        courseId: String,
        chapterId: String,
        lessonId: String,
        lessonTitleFa: String,
        completedActivityIds: Set<String>,
        currentActivityIndex: Int,
        completedRepetitions: Int,
        elapsedPracticeSeconds: Int,
        reflectionChoice: LearnerReflectionChoice?,
        totalChapterLessonsCount: Int = 0,
        completedChapterLessonsCountAfterThis: Int = 0,
        nowEpochMs: Long = System.currentTimeMillis(),
        chapterTitleFa: String = ""
    ) {
        progressRepository.saveLessonCompletion(
            LessonCompletionRecord(
                recordId = "${learnerId}_$lessonId",
                learnerId = learnerId,
                courseId = courseId,
                lessonId = lessonId,
                status = LessonCompletionStatus.COMPLETED,
                completedAtEpochMs = nowEpochMs,
                notesFa = "تکمیل درس ثبت شد (آفلاین، بدون نمره‌دهی صوتی)."
            )
        )
        progressRepository.saveLessonRuntimeProgress(
            LessonRuntimeProgress(
                recordId = "${learnerId}_$lessonId",
                learnerId = learnerId,
                courseId = courseId,
                chapterId = chapterId,
                lessonId = lessonId,
                state = LessonExecutionState.COMPLETED,
                currentActivityIndex = currentActivityIndex,
                completedActivityIds = completedActivityIds,
                completedRepetitions = completedRepetitions,
                elapsedPracticeSeconds = elapsedPracticeSeconds,
                reflectionChoice = reflectionChoice,
                lastUpdatedEpochMs = nowEpochMs
            )
        )
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.LESSON_COMPLETED,
                titleFa = "تکمیل درس",
                detailFa = lessonTitleFa,
                timestampEpochMs = nowEpochMs
            )
        )
        progressRepository.awardMilestoneIfAbsent(
            LearnerMilestone(
                milestoneId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                code = MILESTONE_FIRST_LESSON_COMPLETED,
                titleFa = "تکمیل نخستین درس سنتور",
                descriptionFa = "نخستین درس آموزشی خود را با موفقیت به پایان رساندید.",
                achievedAtEpochMs = nowEpochMs
            )
        )
        if (totalChapterLessonsCount > 0 && completedChapterLessonsCountAfterThis >= totalChapterLessonsCount) {
            val isChapterOne = chapterId == "chapter_1_intro_santur" || chapterId == "ch1" || chapterTitleFa.isBlank()
            val milestoneCode = if (isChapterOne) {
                MILESTONE_CHAPTER_1_COMPLETED
            } else {
                "milestone_chapter_completed_$chapterId"
            }
            val milestoneTitle = if (isChapterOne) {
                "پایان فصل اول: آشنایی با سنتور"
            } else {
                "پایان $chapterTitleFa"
            }
            val milestoneDesc = if (isChapterOne) {
                "تمامی درس‌های فصل آشنایی با سنتور را با موفقیت کامل کردید."
            } else {
                "تمامی درس‌های $chapterTitleFa را با موفقیت کامل کردید."
            }
            progressRepository.awardMilestoneIfAbsent(
                LearnerMilestone(
                    milestoneId = UUID.randomUUID().toString(),
                    learnerId = learnerId,
                    code = milestoneCode,
                    titleFa = milestoneTitle,
                    descriptionFa = milestoneDesc,
                    achievedAtEpochMs = nowEpochMs
                )
            )
        }
    }

    suspend fun recordGuidedPracticeSession(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        repetitionCount: Int,
        summaryFa: String,
        instrumentSnapshot: InstrumentSnapshotRecord? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        progressRepository.recordPracticeSession(
            PracticeSessionRecord(
                sessionId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                lessonId = lessonId,
                startedAtEpochMs = nowEpochMs,
                durationSeconds = durationSeconds.coerceAtLeast(0),
                isPlaceholderSession = false,
                summaryFa = summaryFa,
                repetitionCount = repetitionCount.coerceAtLeast(0),
                instrumentSnapshot = instrumentSnapshot
            )
        )
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.PRACTICE_SESSION_COMPLETED,
                titleFa = "ثبت نشست تمرین سنتور",
                detailFa = summaryFa,
                timestampEpochMs = nowEpochMs
            )
        )
        progressRepository.awardMilestoneIfAbsent(
            LearnerMilestone(
                milestoneId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                code = MILESTONE_FIRST_PRACTICE_SESSION,
                titleFa = "نخستین نشست تمرین هدایت‌شده",
                descriptionFa = "اولین تمرین ساختارمند سنتور خود را ثبت کردید.",
                achievedAtEpochMs = nowEpochMs
            )
        )
    }

    suspend fun recordLearnerReflection(
        learnerId: String,
        lessonTitleFa: String,
        choice: LearnerReflectionChoice,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val labelFa = when (choice) {
            LearnerReflectionChoice.UNDERSTOOD -> "متوجه شدم"
            LearnerReflectionChoice.NEED_MORE_PRACTICE -> "نیاز به تمرین بیشتر دارم"
            LearnerReflectionChoice.REPEAT_LESSON -> "می‌خواهم درس را تکرار کنم"
        }
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.REFLECTION_RECORDED,
                titleFa = "ثبت بازخورد یادگیری",
                detailFa = "$lessonTitleFa — $labelFa",
                timestampEpochMs = nowEpochMs
            )
        )
    }

    suspend fun recordPracticeSelfAssessment(
        learnerId: String,
        exerciseTitleFa: String,
        assessmentLabelFa: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.REFLECTION_RECORDED,
                titleFa = "خودارزیابی تمرین",
                detailFa = "$exerciseTitleFa — $assessmentLabelFa",
                timestampEpochMs = nowEpochMs
            )
        )
    }

    suspend fun recordSampleLessonStudied(
        learnerId: String,
        courseId: String,
        lessonId: String,
        lessonTitleFa: String
    ) {
        val now = System.currentTimeMillis()
        progressRepository.saveLessonCompletion(
            LessonCompletionRecord(
                recordId = "${learnerId}_$lessonId",
                learnerId = learnerId,
                courseId = courseId,
                lessonId = lessonId,
                status = LessonCompletionStatus.SAMPLE_STUDIED,
                completedAtEpochMs = now,
                notesFa = "مطالعه درس نمونه معماری فاز ۱ ثبت شد (بدون ارزیابی صوتی)."
            )
        )
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.LESSON_STUDIED,
                titleFa = "ثبت مطالعه درس نمونه",
                detailFa = lessonTitleFa,
                timestampEpochMs = now
            )
        )
        progressRepository.awardMilestoneIfAbsent(
            LearnerMilestone(
                milestoneId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                code = MILESTONE_FIRST_SAMPLE_LESSON,
                titleFa = "مرور نخستین درس نمونه",
                descriptionFa = "با ساختار درس‌ها و اهداف آموزشی فاز ۱ آشنا شدید.",
                achievedAtEpochMs = now
            )
        )
    }

    suspend fun recordPlaceholderPracticeVisit(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        noteFa: String,
        instrumentSnapshot: InstrumentSnapshotRecord? = null
    ) {
        val now = System.currentTimeMillis()
        progressRepository.recordPracticeSession(
            PracticeSessionRecord(
                sessionId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                lessonId = lessonId,
                startedAtEpochMs = now,
                durationSeconds = durationSeconds,
                isPlaceholderSession = true,
                summaryFa = noteFa,
                repetitionCount = 0,
                instrumentSnapshot = instrumentSnapshot
            )
        )
        progressRepository.appendHistory(
            LearningHistoryEntry(
                entryId = UUID.randomUUID().toString(),
                learnerId = learnerId,
                eventType = HistoryEventType.PRACTICE_PLACEHOLDER_VISITED,
                titleFa = "ثبت نشست آشنایی تمرینی (فاز ۱)",
                detailFa = noteFa,
                timestampEpochMs = now
            )
        )
    }

    companion object {
        const val MILESTONE_WELCOME = "milestone_welcome"
        const val MILESTONE_FIRST_SAMPLE_LESSON = "milestone_first_sample_lesson"
        const val MILESTONE_FIRST_LESSON_COMPLETED = "milestone_first_lesson_completed"
        const val MILESTONE_FIRST_PRACTICE_SESSION = "milestone_first_practice_session"
        const val MILESTONE_CHAPTER_1_COMPLETED = "milestone_chapter_1_completed"
    }
}
