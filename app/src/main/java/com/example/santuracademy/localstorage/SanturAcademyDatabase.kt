package com.example.santuracademy.localstorage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LearnerProfileEntity::class,
        DeviceStateEntity::class,
        LessonCompletionEntity::class,
        LessonRuntimeProgressEntity::class,
        PracticeSessionEntity::class,
        LearningHistoryEntity::class,
        LearnerMilestoneEntity::class,
        InstrumentProfileEntity::class,
        InstrumentValidationAuditEntity::class,
        InstrumentSelectionStateEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class SanturAcademyDatabase : RoomDatabase() {
    abstract fun learnerProfileDao(): LearnerProfileDao
    abstract fun progressDao(): ProgressDao
    abstract fun instrumentProfileDao(): InstrumentProfileDao

    companion object {
        const val DATABASE_NAME = "santur_academy_local.db"

        /**
         * Explicit non-destructive Room migration from schema v1 (Phase 1) to v2 (Phase 3-A).
         * Preserves all existing learner profiles, completions, practice sessions, history, and milestones.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `repetitionCount` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lesson_runtime_progress` (
                        `recordId` TEXT NOT NULL,
                        `learnerId` TEXT NOT NULL,
                        `courseId` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `lessonId` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `currentActivityIndex` INTEGER NOT NULL,
                        `completedActivityIdsCsv` TEXT NOT NULL,
                        `completedRepetitions` INTEGER NOT NULL,
                        `elapsedPracticeSeconds` INTEGER NOT NULL,
                        `reflectionChoice` TEXT,
                        `lastUpdatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`recordId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lesson_runtime_progress_learnerId` ON `lesson_runtime_progress` (`learnerId`)"
                )
            }
        }

        /**
         * Explicit non-destructive Room migration from schema v2 (Phase 3-A..3-F) to v3 (Phase 3-G).
         * Adds offline instrument profile storage, validation audit log table, and selected instrument state
         * without touching or deleting any existing learner profile, lesson progress, or practice session data.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `instrument_profiles` (
                        `profileId` TEXT NOT NULL,
                        `ownerLearnerId` TEXT,
                        `nameFa` TEXT NOT NULL,
                        `creatorNameFa` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `isSystemProfile` INTEGER NOT NULL,
                        `structuralSpecJson` TEXT NOT NULL,
                        `structuralValidationStatus` TEXT NOT NULL,
                        `structuralProvenanceJson` TEXT,
                        `musicalMappingJson` TEXT,
                        `overallValidationStatus` TEXT NOT NULL,
                        `overallProvenanceJson` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`profileId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_instrument_profiles_ownerLearnerId` ON `instrument_profiles` (`ownerLearnerId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `instrument_validation_audits` (
                        `recordId` TEXT NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `profileVersion` INTEGER NOT NULL,
                        `previousStatus` TEXT,
                        `newStatus` TEXT NOT NULL,
                        `scope` TEXT NOT NULL,
                        `targetSectionId` TEXT,
                        `provenanceJson` TEXT,
                        `reasonFa` TEXT NOT NULL,
                        `timestampEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`recordId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_instrument_validation_audits_profileId` ON `instrument_validation_audits` (`profileId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `instrument_selection_state` (
                        `id` INTEGER NOT NULL,
                        `selectedProfileId` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Explicit non-destructive Room migration from schema v3 (Phase 3-G) to v4 (Phase 4-C).
         *
         * Adds the persisted instrument profile snapshot columns to `practice_sessions` so every
         * completed practice record stays traceable to the instrument profile that was pinned when
         * the session started. Only additive `ALTER TABLE ... ADD COLUMN` statements are used:
         * existing learner profiles, lesson progress, history, milestones, and practice rows are
         * preserved untouched. Rows written before v4 keep NULL snapshot columns and
         * `instrumentProfileSnapshotSchemaVersion = 0`, the explicit "snapshot unknown" marker.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileId` TEXT"
                )
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileNameFa` TEXT"
                )
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileVersion` INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileCategory` TEXT"
                )
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileValidationStatus` TEXT"
                )
                db.execSQL(
                    "ALTER TABLE `practice_sessions` ADD COLUMN `instrumentProfileSnapshotSchemaVersion` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        @Volatile
        private var INSTANCE: SanturAcademyDatabase? = null

        fun getInstance(context: Context): SanturAcademyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SanturAcademyDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun createInMemory(context: Context): SanturAcademyDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                SanturAcademyDatabase::class.java
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .allowMainThreadQueries()
                .build()
        }
    }
}

