package com.example.santuracademy.localstorage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.progress.InstrumentSnapshotRecord
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Phase 4-C instrument snapshot persistence regression suite.
 *
 * Proves that the instrument profile snapshot pinned when a practice session started is written
 * into `practice_sessions`, survives process recreation, survives later profile edits/deletions,
 * stays owned by the correct learner, and that schema v3 rows migrate to v4 without data loss and
 * with an explicit "snapshot unknown" marker instead of an invented profile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4CInstrumentSnapshotPersistenceRobolectricTest {

    private val genericSnapshot = InstrumentSnapshotRecord(
        profileId = "iranian_santur_9_kharak",
        profileNameFa = "سنتور ایرانی ۹ خرک",
        profileVersion = 3,
        category = "GENERIC",
        validationStatus = "DRAFT"
    )

    private fun openDatabase(context: Context, dbName: String): SanturAcademyDatabase =
        Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

    private fun rawSnapshotMarker(db: SanturAcademyDatabase, sessionId: String): Pair<String?, Int> {
        val cursor = db.openHelper.readableDatabase.query(
            "SELECT instrumentProfileId, instrumentProfileSnapshotSchemaVersion FROM practice_sessions WHERE sessionId = ?",
            arrayOf(sessionId)
        )
        return cursor.use {
            assertTrue(it.moveToFirst())
            it.getString(0) to it.getInt(1)
        }
    }

    @Test
    fun `guided practice session persists the pinned instrument snapshot across database reopen`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase4c_snapshot_persistence_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val learnerId: String
        val snapshotSessionId: String
        val legacyStyleSessionId: String

        val db1 = openDatabase(context, dbName)
        try {
            assertEquals(4, db1.openHelper.readableDatabase.version)
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val engine = ProgressEngine(progressRepo)

            val learner = learnerRepo.createLearner("نگار", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            learnerId = learner.learnerId

            engine.recordGuidedPracticeSession(
                learnerId = learnerId,
                lessonId = "lesson_ch1_first_guided_practice",
                durationSeconds = 90,
                repetitionCount = 4,
                summaryFa = "تمرین با پروفایل عمومی",
                instrumentSnapshot = genericSnapshot,
                nowEpochMs = 5_000L
            )
            // A session saved without a pinned profile must record the explicit unknown marker,
            // never an invented profile.
            engine.recordGuidedPracticeSession(
                learnerId = learnerId,
                lessonId = null,
                durationSeconds = 30,
                repetitionCount = 1,
                summaryFa = "تمرین بدون پروفایل پین‌شده",
                nowEpochMs = 6_000L
            )
            snapshotSessionId = progressRepo.observePracticeSessions(learnerId).first()
                .single { it.summaryFa == "تمرین با پروفایل عمومی" }.sessionId
            legacyStyleSessionId = progressRepo.observePracticeSessions(learnerId).first()
                .single { it.summaryFa == "تمرین بدون پروفایل پین‌شده" }.sessionId
        } finally {
            db1.close()
        }

        // Simulated process recreation: reopen the same file-backed database.
        val db2 = openDatabase(context, dbName)
        try {
            assertEquals(4, db2.openHelper.readableDatabase.version)
            val progressRepo = RoomProgressRepository(db2.progressDao())
            val sessions = progressRepo.observePracticeSessions(learnerId).first()
            assertEquals(2, sessions.size)

            val persisted = sessions.single { it.sessionId == snapshotSessionId }
            val snapshot = persisted.instrumentSnapshot
            assertNotNull("Pinned snapshot must survive process recreation", snapshot)
            assertEquals("iranian_santur_9_kharak", snapshot!!.profileId)
            assertEquals("سنتور ایرانی ۹ خرک", snapshot.profileNameFa)
            assertEquals(3, snapshot.profileVersion)
            assertEquals("GENERIC", snapshot.category)
            assertEquals("DRAFT", snapshot.validationStatus)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_V1, snapshot.schemaVersion)

            // The session payload itself is untouched by snapshot persistence.
            assertEquals(90, persisted.durationSeconds)
            assertEquals(4, persisted.repetitionCount)
            assertEquals("lesson_ch1_first_guided_practice", persisted.lessonId)
            assertFalse(persisted.isPlaceholderSession)

            val withoutSnapshot = sessions.single { it.sessionId == legacyStyleSessionId }
            assertNull(withoutSnapshot.instrumentSnapshot)
            val (legacyProfileId, legacyMarker) = rawSnapshotMarker(db2, legacyStyleSessionId)
            assertNull(legacyProfileId)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_LEGACY_UNKNOWN, legacyMarker)
            val (savedProfileId, savedMarker) = rawSnapshotMarker(db2, snapshotSessionId)
            assertEquals("iranian_santur_9_kharak", savedProfileId)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_V1, savedMarker)
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `MIGRATION_3_4 preserves every v3 row and marks legacy sessions with the unknown snapshot marker`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase4c_migration_v3_v4_${System.nanoTime()}.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // 1. Build an authentic schema v3 database directly (pre-snapshot layout) with real rows.
        createLegacyV3Database(dbFile)

        // 2. Open through the explicit migration chain only — no destructive fallback.
        val migratedDb = openDatabase(context, dbName)
        try {
            assertEquals(4, migratedDb.openHelper.readableDatabase.version)

            val learnerRepo = RoomLearnerProfileRepository(migratedDb.learnerProfileDao())
            val progressRepo = RoomProgressRepository(migratedDb.progressDao())

            // Every pre-existing row survives untouched.
            assertEquals("نیلوفر", learnerRepo.getLearnerById("learner_legacy_3")!!.displayName)
            val sessions = progressRepo.observePracticeSessions("learner_legacy_3").first()
            assertEquals(1, sessions.size)
            val legacySession = sessions.single()
            assertEquals(120, legacySession.durationSeconds)
            assertEquals(4, legacySession.repetitionCount)
            assertEquals("تمرین قبلی محفوظ", legacySession.summaryFa)
            assertEquals("lesson_01_posture", legacySession.lessonId)

            // Legacy rows get the explicit unknown marker instead of an invented profile.
            assertNull(legacySession.instrumentSnapshot)
            val (legacyProfileId, legacyMarker) = rawSnapshotMarker(migratedDb, "ps_legacy_1")
            assertNull(legacyProfileId)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_LEGACY_UNKNOWN, legacyMarker)

            assertEquals(1, progressRepo.observeLessonCompletions("learner_legacy_3").first().size)
            assertEquals(1, progressRepo.observeLearningHistory("learner_legacy_3").first().size)
            assertEquals(1, progressRepo.observeMilestones("learner_legacy_3").first().size)

            // Instrument profile rows from v3 are preserved and the migrated table accepts new writes.
            val cursor = migratedDb.openHelper.readableDatabase
                .query("SELECT COUNT(*) FROM instrument_profiles WHERE profileId = 'iranian_santur_9_kharak'")
            val profileCount = cursor.use {
                assertTrue(it.moveToFirst())
                it.getInt(0)
            }
            assertEquals(1, profileCount)

            val engine = ProgressEngine(progressRepo)
            engine.recordGuidedPracticeSession(
                learnerId = "learner_legacy_3",
                lessonId = "lesson_01_posture",
                durationSeconds = 45,
                repetitionCount = 2,
                summaryFa = "تمرین پس از مهاجرت",
                instrumentSnapshot = genericSnapshot,
                nowEpochMs = 1_800_000_000_000L
            )
            val afterMigration = progressRepo.observePracticeSessions("learner_legacy_3").first()
            assertEquals(2, afterMigration.size)
            val newSession = afterMigration.single { it.summaryFa == "تمرین پس از مهاجرت" }
            val newSnapshot = newSession.instrumentSnapshot!!
            assertEquals("iranian_santur_9_kharak", newSnapshot.profileId)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_V1, newSnapshot.schemaVersion)
            // The migrated legacy row is still untouched by the new write.
            assertNull(
                progressRepo.observePracticeSessions("learner_legacy_3").first()
                    .single { it.sessionId == "ps_legacy_1" }.instrumentSnapshot
            )
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `editing or deleting the instrument profile after saving never rewrites the session snapshot`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase4c_snapshot_immutability_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val learnerId: String
        val sessionId: String

        val db1 = openDatabase(context, dbName)
        try {
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val learner = learnerRepo.createLearner("آوا", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            learnerId = learner.learnerId

            // A real profile row exists for this snapshot.
            db1.openHelper.writableDatabase.execSQL(
                """
                INSERT INTO instrument_profiles (
                    profileId, ownerLearnerId, nameFa, creatorNameFa, category, version, isSystemProfile,
                    structuralSpecJson, structuralValidationStatus, structuralProvenanceJson,
                    musicalMappingJson, overallValidationStatus, overallProvenanceJson,
                    createdAtEpochMs, updatedAtEpochMs
                ) VALUES (
                    'user_custom_11', ?, 'سنتور شخصی ۱۱ خرک', 'آوا', 'USER_CUSTOM', 1, 0,
                    '{}', 'DRAFT', NULL, NULL, 'DRAFT', NULL, 1000, 1000
                )
                """.trimIndent(),
                arrayOf(learnerId)
            )
            val customSnapshot = InstrumentSnapshotRecord(
                profileId = "user_custom_11",
                profileNameFa = "سنتور شخصی ۱۱ خرک",
                profileVersion = 1,
                category = "USER_CUSTOM",
                validationStatus = "DRAFT"
            )
            ProgressEngine(progressRepo).recordGuidedPracticeSession(
                learnerId = learnerId,
                lessonId = null,
                durationSeconds = 60,
                repetitionCount = 3,
                summaryFa = "تمرین با پروفایل شخصی",
                instrumentSnapshot = customSnapshot,
                nowEpochMs = 7_000L
            )
            sessionId = progressRepo.observePracticeSessions(learnerId).first().single().sessionId
        } finally {
            db1.close()
        }

        // The profile is edited to a new name/version and then deleted entirely.
        val db2 = openDatabase(context, dbName)
        try {
            db2.openHelper.writableDatabase.execSQL(
                "UPDATE instrument_profiles SET nameFa = 'نام تغییریافته', version = 9 WHERE profileId = 'user_custom_11'"
            )
            db2.openHelper.writableDatabase.execSQL(
                "DELETE FROM instrument_profiles WHERE profileId = 'user_custom_11'"
            )
        } finally {
            db2.close()
        }

        // Process recreation: the saved record still reports the snapshot captured at session start.
        val db3 = openDatabase(context, dbName)
        try {
            val progressRepo = RoomProgressRepository(db3.progressDao())
            val session = progressRepo.observePracticeSessions(learnerId).first().single { it.sessionId == sessionId }
            val snapshot = session.instrumentSnapshot
            assertNotNull(snapshot)
            assertEquals("user_custom_11", snapshot!!.profileId)
            assertEquals("سنتور شخصی ۱۱ خرک", snapshot.profileNameFa)
            assertEquals(1, snapshot.profileVersion)
            assertEquals("USER_CUSTOM", snapshot.category)
            assertEquals("DRAFT", snapshot.validationStatus)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_V1, snapshot.schemaVersion)
        } finally {
            db3.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `snapshot records stay owned by their learner across learner switching and progress clearing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase4c_snapshot_learner_isolation_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val learnerAId: String
        val learnerBId: String

        val db1 = openDatabase(context, dbName)
        try {
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val engine = ProgressEngine(progressRepo)

            val learnerA = learnerRepo.createLearner("الف", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val learnerB = learnerRepo.createLearner("ب", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            learnerAId = learnerA.learnerId
            learnerBId = learnerB.learnerId

            engine.recordGuidedPracticeSession(
                learnerId = learnerAId,
                lessonId = "lesson_a",
                durationSeconds = 75,
                repetitionCount = 5,
                summaryFa = "تمرین الف",
                instrumentSnapshot = genericSnapshot.copy(profileId = "profile_of_learner_a", profileVersion = 1),
                nowEpochMs = 8_000L
            )
            engine.recordGuidedPracticeSession(
                learnerId = learnerBId,
                lessonId = "lesson_b",
                durationSeconds = 125,
                repetitionCount = 8,
                summaryFa = "تمرین ب",
                instrumentSnapshot = genericSnapshot.copy(profileId = "profile_of_learner_b", profileVersion = 2),
                nowEpochMs = 9_000L
            )

            // Rapid learner switching while a session is configured must not leak snapshots.
            learnerRepo.setActiveLearner(learnerBId)
            assertEquals(learnerBId, learnerRepo.activeLearnerId.first())
            learnerRepo.setActiveLearner(learnerAId)
            assertEquals(learnerAId, learnerRepo.activeLearnerId.first())
        } finally {
            db1.close()
        }

        val db2 = openDatabase(context, dbName)
        try {
            val learnerRepo = RoomLearnerProfileRepository(db2.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db2.progressDao())

            assertEquals(learnerAId, learnerRepo.activeLearnerId.first())
            val sessionsA = progressRepo.observePracticeSessions(learnerAId).first()
            val sessionsB = progressRepo.observePracticeSessions(learnerBId).first()
            assertEquals("profile_of_learner_a", sessionsA.single().instrumentSnapshot!!.profileId)
            assertEquals("profile_of_learner_b", sessionsB.single().instrumentSnapshot!!.profileId)

            // Clearing learner A is scoped: B's session and snapshot stay untouched.
            progressRepo.clearProgressForLearner(learnerAId)
            assertTrue(progressRepo.observePracticeSessions(learnerAId).first().isEmpty())
            val sessionsBAgain = progressRepo.observePracticeSessions(learnerBId).first()
            assertEquals(1, sessionsBAgain.size)
            assertEquals("profile_of_learner_b", sessionsBAgain.single().instrumentSnapshot!!.profileId)
            assertEquals(2, learnerRepo.getAllLearnersSnapshot().size)
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }

    /**
     * Creates a genuine schema v3 SQLite file (the layout produced by `MIGRATION_1_2` +
     * `MIGRATION_2_3`, before the Phase 4-C snapshot columns existed) with representative rows.
     */
    private fun createLegacyV3Database(dbFile: File) {
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE `learner_profiles` (
                `learnerId` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `track` TEXT NOT NULL,
                `selectedInstrumentProfileId` TEXT NOT NULL,
                `dailyGoalMinutes` INTEGER NOT NULL,
                `simplifiedLanguageEnabled` INTEGER NOT NULL,
                `visualStepGuideEnabled` INTEGER NOT NULL,
                `showTechnicalMetadata` INTEGER NOT NULL,
                `showPracticeMetronomeControls` INTEGER NOT NULL,
                `parentSummaryShortcutEnabled` INTEGER NOT NULL,
                `progressReferenceId` TEXT NOT NULL,
                `createdAtEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`learnerId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE `device_state` (
                `id` INTEGER NOT NULL,
                `activeLearnerId` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE `lesson_completions` (
                `recordId` TEXT NOT NULL,
                `learnerId` TEXT NOT NULL,
                `courseId` TEXT NOT NULL,
                `lessonId` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `completedAtEpochMs` INTEGER,
                `notesFa` TEXT NOT NULL,
                PRIMARY KEY(`recordId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX `index_lesson_completions_learnerId` ON `lesson_completions` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE `lesson_runtime_progress` (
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
        sqlite.execSQL("CREATE INDEX `index_lesson_runtime_progress_learnerId` ON `lesson_runtime_progress` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE `practice_sessions` (
                `sessionId` TEXT NOT NULL,
                `learnerId` TEXT NOT NULL,
                `lessonId` TEXT,
                `startedAtEpochMs` INTEGER NOT NULL,
                `durationSeconds` INTEGER NOT NULL,
                `isPlaceholderSession` INTEGER NOT NULL,
                `summaryFa` TEXT NOT NULL,
                `repetitionCount` INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(`sessionId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX `index_practice_sessions_learnerId` ON `practice_sessions` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE `learning_history` (
                `entryId` TEXT NOT NULL,
                `learnerId` TEXT NOT NULL,
                `eventType` TEXT NOT NULL,
                `titleFa` TEXT NOT NULL,
                `detailFa` TEXT NOT NULL,
                `timestampEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`entryId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX `index_learning_history_learnerId` ON `learning_history` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE `learner_milestones` (
                `milestoneId` TEXT NOT NULL,
                `learnerId` TEXT NOT NULL,
                `code` TEXT NOT NULL,
                `titleFa` TEXT NOT NULL,
                `descriptionFa` TEXT NOT NULL,
                `achievedAtEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`milestoneId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            "CREATE UNIQUE INDEX `index_learner_milestones_learnerId_code` ON `learner_milestones` (`learnerId`, `code`)"
        )
        sqlite.execSQL(
            """
            CREATE TABLE `instrument_profiles` (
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
        sqlite.execSQL(
            "CREATE INDEX `index_instrument_profiles_ownerLearnerId` ON `instrument_profiles` (`ownerLearnerId`)"
        )
        sqlite.execSQL(
            """
            CREATE TABLE `instrument_validation_audits` (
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
        sqlite.execSQL(
            "CREATE INDEX `index_instrument_validation_audits_profileId` ON `instrument_validation_audits` (`profileId`)"
        )
        sqlite.execSQL(
            """
            CREATE TABLE `instrument_selection_state` (
                `id` INTEGER NOT NULL,
                `selectedProfileId` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )

        sqlite.execSQL(
            "INSERT INTO learner_profiles VALUES ('learner_legacy_3', 'نیلوفر', 'ADULT', 'iranian_santur_9_kharak', 20, 0, 1, 1, 1, 0, 'progress_legacy_3', 1700000000000)"
        )
        sqlite.execSQL("INSERT INTO device_state VALUES (1, 'learner_legacy_3')")
        sqlite.execSQL(
            "INSERT INTO lesson_completions VALUES ('comp_legacy_1', 'learner_legacy_3', 'santura_beginner_v1', 'lesson_01_posture', 'COMPLETED', 1700000050000, 'تکمیل شد')"
        )
        sqlite.execSQL(
            "INSERT INTO practice_sessions VALUES ('ps_legacy_1', 'learner_legacy_3', 'lesson_01_posture', 1700000010000, 120, 0, 'تمرین قبلی محفوظ', 4)"
        )
        sqlite.execSQL(
            "INSERT INTO learning_history VALUES ('hist_legacy_1', 'learner_legacy_3', 'PROFILE_CREATED', 'ساخت نمایه', 'ثبت شد', 1700000000000)"
        )
        sqlite.execSQL(
            "INSERT INTO learner_milestones VALUES ('ms_legacy_1', 'learner_legacy_3', 'milestone_welcome', 'آغاز', 'توضیح', 1700000000000)"
        )
        sqlite.execSQL(
            "INSERT INTO instrument_profiles VALUES ('iranian_santur_9_kharak', NULL, 'سنتور ایرانی ۹ خرک', 'SANTURA', 'GENERIC', 1, 1, '{}', 'DRAFT', NULL, NULL, 'DRAFT', NULL, 1700000000000, 1700000000000)"
        )
        sqlite.version = 3
        sqlite.close()
    }
}
