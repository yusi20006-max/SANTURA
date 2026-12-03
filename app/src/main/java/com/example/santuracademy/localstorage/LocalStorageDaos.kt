package com.example.santuracademy.localstorage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LearnerProfileDao {
    @Query("SELECT * FROM learner_profiles ORDER BY createdAtEpochMs ASC")
    fun observeAllLearners(): Flow<List<LearnerProfileEntity>>

    @Query("SELECT * FROM learner_profiles ORDER BY createdAtEpochMs ASC")
    suspend fun getAllLearners(): List<LearnerProfileEntity>

    @Query("SELECT * FROM learner_profiles WHERE learnerId = :learnerId LIMIT 1")
    suspend fun getLearnerById(learnerId: String): LearnerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLearner(entity: LearnerProfileEntity)

    @Update
    suspend fun updateLearner(entity: LearnerProfileEntity)

    @Query("DELETE FROM learner_profiles WHERE learnerId = :learnerId")
    suspend fun deleteLearnerById(learnerId: String)

    @Query("SELECT activeLearnerId FROM device_state WHERE id = 1 LIMIT 1")
    fun observeActiveLearnerId(): Flow<String?>

    @Query("SELECT activeLearnerId FROM device_state WHERE id = 1 LIMIT 1")
    suspend fun getActiveLearnerId(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeviceState(state: DeviceStateEntity)
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM lesson_completions WHERE learnerId = :learnerId ORDER BY completedAtEpochMs DESC")
    fun observeLessonCompletions(learnerId: String): Flow<List<LessonCompletionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLessonCompletion(entity: LessonCompletionEntity)

    @Query("SELECT * FROM lesson_runtime_progress WHERE learnerId = :learnerId ORDER BY lastUpdatedEpochMs DESC")
    fun observeLessonRuntimeProgress(learnerId: String): Flow<List<LessonRuntimeProgressEntity>>

    @Query("SELECT * FROM lesson_runtime_progress WHERE learnerId = :learnerId AND lessonId = :lessonId LIMIT 1")
    suspend fun getLessonRuntimeProgress(learnerId: String, lessonId: String): LessonRuntimeProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLessonRuntimeProgress(entity: LessonRuntimeProgressEntity)

    @Query("DELETE FROM lesson_runtime_progress WHERE learnerId = :learnerId AND lessonId = :lessonId")
    suspend fun deleteLessonRuntimeProgress(learnerId: String, lessonId: String)

    @Query("DELETE FROM lesson_runtime_progress WHERE learnerId = :learnerId")
    suspend fun deleteAllRuntimeProgressForLearner(learnerId: String)

    @Query("SELECT * FROM practice_sessions WHERE learnerId = :learnerId ORDER BY startedAtEpochMs DESC")
    fun observePracticeSessions(learnerId: String): Flow<List<PracticeSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPracticeSession(entity: PracticeSessionEntity)

    @Query("SELECT * FROM learning_history WHERE learnerId = :learnerId ORDER BY timestampEpochMs DESC")
    fun observeLearningHistory(learnerId: String): Flow<List<LearningHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryEntry(entity: LearningHistoryEntity)

    @Query("SELECT * FROM learner_milestones WHERE learnerId = :learnerId ORDER BY achievedAtEpochMs DESC")
    fun observeMilestones(learnerId: String): Flow<List<LearnerMilestoneEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMilestoneIfAbsent(entity: LearnerMilestoneEntity)

    @Query("DELETE FROM lesson_completions WHERE learnerId = :learnerId")
    suspend fun deleteCompletionsForLearner(learnerId: String)

    @Query("DELETE FROM practice_sessions WHERE learnerId = :learnerId")
    suspend fun deletePracticeSessionsForLearner(learnerId: String)

    @Query("DELETE FROM learning_history WHERE learnerId = :learnerId")
    suspend fun deleteHistoryForLearner(learnerId: String)

    @Query("DELETE FROM learner_milestones WHERE learnerId = :learnerId")
    suspend fun deleteMilestonesForLearner(learnerId: String)
}

@Dao
interface InstrumentProfileDao {
    @Query("SELECT * FROM instrument_profiles ORDER BY isSystemProfile DESC, createdAtEpochMs ASC")
    fun observeAllProfiles(): Flow<List<InstrumentProfileEntity>>

    @Query("SELECT * FROM instrument_profiles ORDER BY isSystemProfile DESC, createdAtEpochMs ASC")
    suspend fun getAllProfiles(): List<InstrumentProfileEntity>

    @Query("SELECT * FROM instrument_profiles WHERE profileId = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: String): InstrumentProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: InstrumentProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfileIfAbsent(entity: InstrumentProfileEntity)

    @Query("DELETE FROM instrument_profiles WHERE profileId = :profileId AND isSystemProfile = 0")
    suspend fun deleteUserProfileById(profileId: String): Int

    @Query("DELETE FROM instrument_profiles WHERE ownerLearnerId = :learnerId AND isSystemProfile = 0")
    suspend fun deleteUserProfilesForLearner(learnerId: String)

    @Query("SELECT * FROM instrument_validation_audits ORDER BY timestampEpochMs ASC")
    fun observeAllAuditRecords(): Flow<List<InstrumentValidationAuditEntity>>

    @Query("SELECT * FROM instrument_validation_audits WHERE profileId = :profileId ORDER BY timestampEpochMs ASC")
    suspend fun getAuditRecordsForProfile(profileId: String): List<InstrumentValidationAuditEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditRecords(records: List<InstrumentValidationAuditEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditRecordsIfAbsent(records: List<InstrumentValidationAuditEntity>)

    @Query("DELETE FROM instrument_validation_audits WHERE profileId = :profileId")
    suspend fun deleteAuditRecordsForProfile(profileId: String)

    @Query("SELECT selectedProfileId FROM instrument_selection_state WHERE id = 1 LIMIT 1")
    suspend fun getSelectedProfileId(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSelectionState(state: InstrumentSelectionStateEntity)
}

