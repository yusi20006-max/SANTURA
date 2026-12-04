package com.example.santuracademy.localstorage

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "learner_profiles")
data class LearnerProfileEntity(
    @PrimaryKey val learnerId: String,
    val displayName: String,
    val track: String,
    val selectedInstrumentProfileId: String,
    val dailyGoalMinutes: Int,
    val simplifiedLanguageEnabled: Boolean,
    val visualStepGuideEnabled: Boolean,
    val showTechnicalMetadata: Boolean,
    val showPracticeMetronomeControls: Boolean,
    val parentSummaryShortcutEnabled: Boolean,
    val progressReferenceId: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "device_state")
data class DeviceStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val activeLearnerId: String?
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Entity(
    tableName = "lesson_completions",
    indices = [Index(value = ["learnerId"])]
)
data class LessonCompletionEntity(
    @PrimaryKey val recordId: String,
    val learnerId: String,
    val courseId: String,
    val lessonId: String,
    val status: String,
    val completedAtEpochMs: Long?,
    val notesFa: String
)

@Entity(
    tableName = "lesson_runtime_progress",
    indices = [Index(value = ["learnerId"])]
)
data class LessonRuntimeProgressEntity(
    @PrimaryKey val recordId: String,
    val learnerId: String,
    val courseId: String,
    val chapterId: String,
    val lessonId: String,
    val state: String,
    val currentActivityIndex: Int,
    val completedActivityIdsCsv: String,
    val completedRepetitions: Int,
    val elapsedPracticeSeconds: Int,
    val reflectionChoice: String?,
    val lastUpdatedEpochMs: Long
)

@Entity(
    tableName = "practice_sessions",
    indices = [Index(value = ["learnerId"])]
)
data class PracticeSessionEntity(
    @PrimaryKey val sessionId: String,
    val learnerId: String,
    val lessonId: String?,
    val startedAtEpochMs: Long,
    val durationSeconds: Int,
    val isPlaceholderSession: Boolean,
    val summaryFa: String,
    @ColumnInfo(defaultValue = "0")
    val repetitionCount: Int = 0,
    /**
     * Phase 4-C: immutable instrument profile snapshot pinned when the session started.
     * All columns stay NULL (with [instrumentProfileSnapshotSchemaVersion] == 0) for rows written
     * before schema v4, which is the explicit "snapshot unknown" marker for legacy sessions.
     */
    val instrumentProfileId: String? = null,
    val instrumentProfileNameFa: String? = null,
    val instrumentProfileVersion: Int? = null,
    val instrumentProfileCategory: String? = null,
    val instrumentProfileValidationStatus: String? = null,
    @ColumnInfo(defaultValue = "0")
    val instrumentProfileSnapshotSchemaVersion: Int = 0
)

@Entity(
    tableName = "learning_history",
    indices = [Index(value = ["learnerId"])]
)
data class LearningHistoryEntity(
    @PrimaryKey val entryId: String,
    val learnerId: String,
    val eventType: String,
    val titleFa: String,
    val detailFa: String,
    val timestampEpochMs: Long
)

@Entity(
    tableName = "learner_milestones",
    indices = [Index(value = ["learnerId", "code"], unique = true)]
)
data class LearnerMilestoneEntity(
    @PrimaryKey val milestoneId: String,
    val learnerId: String,
    val code: String,
    val titleFa: String,
    val descriptionFa: String,
    val achievedAtEpochMs: Long
)

@Entity(
    tableName = "instrument_profiles",
    indices = [Index(value = ["ownerLearnerId"])]
)
data class InstrumentProfileEntity(
    @PrimaryKey val profileId: String,
    val ownerLearnerId: String?,
    val nameFa: String,
    val creatorNameFa: String,
    val category: String,
    val version: Int,
    val isSystemProfile: Boolean,
    val structuralSpecJson: String,
    val structuralValidationStatus: String,
    val structuralProvenanceJson: String?,
    val musicalMappingJson: String?,
    val overallValidationStatus: String,
    val overallProvenanceJson: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "instrument_validation_audits",
    indices = [Index(value = ["profileId"])]
)
data class InstrumentValidationAuditEntity(
    @PrimaryKey val recordId: String,
    val profileId: String,
    val profileVersion: Int,
    val previousStatus: String?,
    val newStatus: String,
    val scope: String,
    val targetSectionId: String?,
    val provenanceJson: String?,
    val reasonFa: String,
    val timestampEpochMs: Long
)

@Entity(tableName = "instrument_selection_state")
data class InstrumentSelectionStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val selectedProfileId: String?
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

