package com.example.santuracademy.localstorage

import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.progress.HistoryEventType
import com.example.santuracademy.progress.LearnerMilestone
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LearningHistoryEntry
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.LessonRuntimeProgress
import com.example.santuracademy.progress.PracticeSessionRecord
import com.example.santuracademy.progress.ProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomLearnerProfileRepository(
    private val dao: LearnerProfileDao
) : LearnerProfileRepository {

    override val allLearners: Flow<List<LearnerProfile>> =
        dao.observeAllLearners().map { list -> list.map { it.toDomain() } }

    override val activeLearnerId: Flow<String?> = dao.observeActiveLearnerId()

    override val activeLearner: Flow<LearnerProfile?> =
        combine(allLearners, activeLearnerId) { learners, activeId ->
            if (learners.isEmpty()) {
                null
            } else {
                learners.firstOrNull { it.learnerId == activeId } ?: learners.first()
            }
        }

    override suspend fun getAllLearnersSnapshot(): List<LearnerProfile> =
        dao.getAllLearners().map { it.toDomain() }

    override suspend fun getLearnerById(learnerId: String): LearnerProfile? =
        dao.getLearnerById(learnerId)?.toDomain()

    override suspend fun createLearner(
        displayName: String,
        track: LearnerTrack,
        selectedInstrumentProfileId: String,
        preferences: LearningPreferences
    ): LearnerProfile {
        val learnerId = "learner_${UUID.randomUUID()}"
        val profile = LearnerProfile(
            learnerId = learnerId,
            displayName = displayName.trim(),
            track = track,
            selectedInstrumentProfileId = selectedInstrumentProfileId,
            preferences = preferences,
            progressReferenceId = "progress_$learnerId",
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.upsertLearner(profile.toEntity())
        dao.upsertDeviceState(DeviceStateEntity(activeLearnerId = profile.learnerId))
        return profile
    }

    override suspend fun updateLearner(profile: LearnerProfile) {
        dao.upsertLearner(profile.toEntity())
    }

    override suspend fun updatePreferences(learnerId: String, preferences: LearningPreferences) {
        val existing = dao.getLearnerById(learnerId) ?: return
        dao.upsertLearner(existing.toDomain().copy(preferences = preferences).toEntity())
    }

    override suspend fun updateSelectedInstrument(learnerId: String, instrumentProfileId: String) {
        val existing = dao.getLearnerById(learnerId) ?: return
        dao.upsertLearner(
            existing.toDomain().copy(selectedInstrumentProfileId = instrumentProfileId).toEntity()
        )
    }

    override suspend fun setActiveLearner(learnerId: String) {
        dao.upsertDeviceState(DeviceStateEntity(activeLearnerId = learnerId))
    }

    override suspend fun deleteLearner(learnerId: String) {
        dao.deleteLearnerById(learnerId)
        val remaining = dao.getAllLearners()
        val currentActive = dao.getActiveLearnerId()
        if (currentActive == learnerId) {
            dao.upsertDeviceState(DeviceStateEntity(activeLearnerId = remaining.firstOrNull()?.learnerId))
        }
    }

    private fun LearnerProfileEntity.toDomain(): LearnerProfile = LearnerProfile(
        learnerId = learnerId,
        displayName = displayName,
        track = runCatching { LearnerTrack.valueOf(track) }.getOrDefault(LearnerTrack.ADULT),
        selectedInstrumentProfileId = selectedInstrumentProfileId,
        preferences = LearningPreferences(
            dailyGoalMinutes = dailyGoalMinutes,
            simplifiedLanguageEnabled = simplifiedLanguageEnabled,
            visualStepGuideEnabled = visualStepGuideEnabled,
            showTechnicalMetadata = showTechnicalMetadata,
            showPracticeMetronomeControls = showPracticeMetronomeControls,
            parentSummaryShortcutEnabled = parentSummaryShortcutEnabled
        ),
        progressReferenceId = progressReferenceId,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun LearnerProfile.toEntity(): LearnerProfileEntity = LearnerProfileEntity(
        learnerId = learnerId,
        displayName = displayName,
        track = track.name,
        selectedInstrumentProfileId = selectedInstrumentProfileId,
        dailyGoalMinutes = preferences.dailyGoalMinutes,
        simplifiedLanguageEnabled = preferences.simplifiedLanguageEnabled,
        visualStepGuideEnabled = preferences.visualStepGuideEnabled,
        showTechnicalMetadata = preferences.showTechnicalMetadata,
        showPracticeMetronomeControls = preferences.showPracticeMetronomeControls,
        parentSummaryShortcutEnabled = preferences.parentSummaryShortcutEnabled,
        progressReferenceId = progressReferenceId,
        createdAtEpochMs = createdAtEpochMs
    )
}

class RoomProgressRepository(
    private val dao: ProgressDao
) : ProgressRepository {

    override fun observeLessonCompletions(learnerId: String): Flow<List<LessonCompletionRecord>> =
        dao.observeLessonCompletions(learnerId).map { list ->
            list.map {
                LessonCompletionRecord(
                    recordId = it.recordId,
                    learnerId = it.learnerId,
                    courseId = it.courseId,
                    lessonId = it.lessonId,
                    status = runCatching { LessonCompletionStatus.valueOf(it.status) }
                        .getOrDefault(LessonCompletionStatus.NOT_STARTED),
                    completedAtEpochMs = it.completedAtEpochMs,
                    notesFa = it.notesFa
                )
            }
        }

    override fun observeLessonRuntimeProgress(learnerId: String): Flow<List<LessonRuntimeProgress>> =
        dao.observeLessonRuntimeProgress(learnerId).map { list -> list.map { it.toDomain() } }

    override suspend fun getLessonRuntimeProgress(learnerId: String, lessonId: String): LessonRuntimeProgress? =
        dao.getLessonRuntimeProgress(learnerId, lessonId)?.toDomain()

    override suspend fun saveLessonRuntimeProgress(progress: LessonRuntimeProgress) {
        dao.upsertLessonRuntimeProgress(progress.toEntity())
    }

    override suspend fun deleteLessonRuntimeProgress(learnerId: String, lessonId: String) {
        dao.deleteLessonRuntimeProgress(learnerId, lessonId)
    }

    override fun observePracticeSessions(learnerId: String): Flow<List<PracticeSessionRecord>> =
        dao.observePracticeSessions(learnerId).map { list ->
            list.map {
                PracticeSessionRecord(
                    sessionId = it.sessionId,
                    learnerId = it.learnerId,
                    lessonId = it.lessonId,
                    startedAtEpochMs = it.startedAtEpochMs,
                    durationSeconds = it.durationSeconds,
                    isPlaceholderSession = it.isPlaceholderSession,
                    summaryFa = it.summaryFa,
                    repetitionCount = it.repetitionCount
                )
            }
        }

    override fun observeLearningHistory(learnerId: String): Flow<List<LearningHistoryEntry>> =
        dao.observeLearningHistory(learnerId).map { list ->
            list.map {
                LearningHistoryEntry(
                    entryId = it.entryId,
                    learnerId = it.learnerId,
                    eventType = runCatching { HistoryEventType.valueOf(it.eventType) }
                        .getOrDefault(HistoryEventType.LESSON_OPENED),
                    titleFa = it.titleFa,
                    detailFa = it.detailFa,
                    timestampEpochMs = it.timestampEpochMs
                )
            }
        }

    override fun observeMilestones(learnerId: String): Flow<List<LearnerMilestone>> =
        dao.observeMilestones(learnerId).map { list ->
            list.map {
                LearnerMilestone(
                    milestoneId = it.milestoneId,
                    learnerId = it.learnerId,
                    code = it.code,
                    titleFa = it.titleFa,
                    descriptionFa = it.descriptionFa,
                    achievedAtEpochMs = it.achievedAtEpochMs
                )
            }
        }

    override suspend fun saveLessonCompletion(record: LessonCompletionRecord) {
        dao.upsertLessonCompletion(
            LessonCompletionEntity(
                recordId = record.recordId,
                learnerId = record.learnerId,
                courseId = record.courseId,
                lessonId = record.lessonId,
                status = record.status.name,
                completedAtEpochMs = record.completedAtEpochMs,
                notesFa = record.notesFa
            )
        )
    }

    override suspend fun recordPracticeSession(session: PracticeSessionRecord) {
        dao.insertPracticeSession(
            PracticeSessionEntity(
                sessionId = session.sessionId,
                learnerId = session.learnerId,
                lessonId = session.lessonId,
                startedAtEpochMs = session.startedAtEpochMs,
                durationSeconds = session.durationSeconds,
                isPlaceholderSession = session.isPlaceholderSession,
                summaryFa = session.summaryFa,
                repetitionCount = session.repetitionCount
            )
        )
    }

    override suspend fun appendHistory(entry: LearningHistoryEntry) {
        dao.insertHistoryEntry(
            LearningHistoryEntity(
                entryId = entry.entryId,
                learnerId = entry.learnerId,
                eventType = entry.eventType.name,
                titleFa = entry.titleFa,
                detailFa = entry.detailFa,
                timestampEpochMs = entry.timestampEpochMs
            )
        )
    }

    override suspend fun awardMilestoneIfAbsent(milestone: LearnerMilestone) {
        dao.insertMilestoneIfAbsent(
            LearnerMilestoneEntity(
                milestoneId = milestone.milestoneId,
                learnerId = milestone.learnerId,
                code = milestone.code,
                titleFa = milestone.titleFa,
                descriptionFa = milestone.descriptionFa,
                achievedAtEpochMs = milestone.achievedAtEpochMs
            )
        )
    }

    override suspend fun clearProgressForLearner(learnerId: String) {
        dao.deleteCompletionsForLearner(learnerId)
        dao.deleteAllRuntimeProgressForLearner(learnerId)
        dao.deletePracticeSessionsForLearner(learnerId)
        dao.deleteHistoryForLearner(learnerId)
        dao.deleteMilestonesForLearner(learnerId)
    }

    private fun LessonRuntimeProgressEntity.toDomain(): LessonRuntimeProgress = LessonRuntimeProgress(
        recordId = recordId,
        learnerId = learnerId,
        courseId = courseId,
        chapterId = chapterId,
        lessonId = lessonId,
        state = runCatching { LessonExecutionState.valueOf(state) }
            .getOrDefault(LessonExecutionState.NOT_STARTED),
        currentActivityIndex = currentActivityIndex.coerceAtLeast(0),
        completedActivityIds = completedActivityIdsCsv
            .split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet(),
        completedRepetitions = completedRepetitions.coerceAtLeast(0),
        elapsedPracticeSeconds = elapsedPracticeSeconds.coerceAtLeast(0),
        reflectionChoice = reflectionChoice?.let {
            runCatching { LearnerReflectionChoice.valueOf(it) }.getOrNull()
        },
        lastUpdatedEpochMs = lastUpdatedEpochMs
    )

    private fun LessonRuntimeProgress.toEntity(): LessonRuntimeProgressEntity = LessonRuntimeProgressEntity(
        recordId = recordId,
        learnerId = learnerId,
        courseId = courseId,
        chapterId = chapterId,
        lessonId = lessonId,
        state = state.name,
        currentActivityIndex = currentActivityIndex.coerceAtLeast(0),
        completedActivityIdsCsv = completedActivityIds.sorted().joinToString("|"),
        completedRepetitions = completedRepetitions.coerceAtLeast(0),
        elapsedPracticeSeconds = elapsedPracticeSeconds.coerceAtLeast(0),
        reflectionChoice = reflectionChoice?.name,
        lastUpdatedEpochMs = lastUpdatedEpochMs
    )
}
