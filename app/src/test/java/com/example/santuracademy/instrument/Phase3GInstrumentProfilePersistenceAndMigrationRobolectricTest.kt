package com.example.santuracademy.instrument

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.ProfileDeleteResult
import com.example.santuracademy.instrument.profile.ProfileOperationResult
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.RoomSanturInstrumentProfileRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.practice.PracticeInstrumentSnapshot
import com.example.santuracademy.practice.PracticeSessionController
import com.example.santuracademy.practice.PracticeSessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3GInstrumentProfilePersistenceAndMigrationRobolectricTest {

    @Test
    fun `room persists custom profiles, version edits, selected profile across reopen, and isolates learners`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase3g_persistence_${System.nanoTime()}.db"

        val db1 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val repo1 = RoomSanturInstrumentProfileRepository(db1.instrumentProfileDao())
        repo1.ensureSystemProfilesSeeded()

        val createdRes = repo1.createUserCustomProfile(
            ownerLearnerId = "learner_a",
            nameFa = "سنتور ۱۲ خرک استادکار",
            creatorNameFa = "مهراد",
            kharakCount = 12,
            stringsPerGroup = 4,
            notesFa = "چوب گردوی کهنه"
        )
        assertTrue(createdRes is ProfileOperationResult.Success)
        val created = (createdRes as ProfileOperationResult.Success).profile
        assertEquals(1, created.version)
        assertEquals(InstrumentProfileCategory.USER_CUSTOM, created.category)
        assertEquals(ExpertValidationStatus.DRAFT, created.overallValidationStatus)

        // Edit profile -> increments version to 2
        val updatedRes = repo1.updateUserProfile(
            profileId = created.profileId,
            requestingLearnerId = "learner_a",
            newNameFa = "سنتور ۱۲ خرک ویرایش‌شده",
            newCreatorNameFa = "مهراد",
            newStructuralSpec = SanturStructuralSpecFactory.buildStandardDualSideLayout(12, 4),
            newMusicalMapping = null
        )
        assertTrue(updatedRes is ProfileOperationResult.Success)
        assertEquals(2, (updatedRes as ProfileOperationResult.Success).profile.version)

        // Persist selected instrument profile
        repo1.setPersistedSelectedProfileId(created.profileId)

        // System profiles cannot be deleted
        val blockedSystemDelete = repo1.deleteUserProfile(BuiltInSanturProfiles.GENERIC_9_KHARAK_ID, "learner_a")
        assertTrue(blockedSystemDelete is ProfileDeleteResult.Blocked)

        db1.close()

        // Reopen database simulating full app restart
        val db2 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()
        val repo2 = RoomSanturInstrumentProfileRepository(db2.instrumentProfileDao())

        assertEquals(created.profileId, repo2.getPersistedSelectedProfileId())
        val reloaded = repo2.getProfileById(created.profileId)
        assertNotNull(reloaded)
        assertEquals(2, reloaded!!.version)
        assertEquals("سنتور ۱۲ خرک ویرایش‌شده", reloaded.nameFa)
        assertTrue(reloaded.validationHistory.size >= 2)

        // Learner isolation check
        val visibleForA = repo2.getVisibleProfiles("learner_a")
        val visibleForB = repo2.getVisibleProfiles("learner_b")
        assertTrue(visibleForA.any { it.profileId == created.profileId })
        assertTrue(visibleForB.none { it.profileId == created.profileId })
        assertTrue(visibleForB.any { it.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID })

        db2.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `explicit migration v2 to v4 preserves all existing learner, completion, progress, and practice rows`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase3g_migration_v2_v3_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. Construct a genuine schema v2 SQLite database directly and populate existing user data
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
        sqlite.execSQL("CREATE UNIQUE INDEX `index_learner_milestones_learnerId_code` ON `learner_milestones` (`learnerId`, `code`)")

        sqlite.execSQL(
            """
            INSERT INTO `learner_profiles` VALUES (
                'learner_legacy_1', 'نیلوفر', 'ADULT', 'iranian_santur_9_kharak',
                20, 0, 1, 1, 1, 0, 'progress_learner_legacy_1', 1700000000000
            )
            """.trimIndent()
        )
        sqlite.execSQL("INSERT INTO `device_state` VALUES (1, 'learner_legacy_1')")
        sqlite.execSQL(
            """
            INSERT INTO `lesson_completions` VALUES (
                'comp_1', 'learner_legacy_1', 'santura_beginner_v1', 'lesson_01_posture',
                'COMPLETED', 1700000050000, 'تکمیل شد'
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO `practice_sessions` VALUES (
                'ps_legacy_1', 'learner_legacy_1', 'lesson_01_posture',
                1700000010000, 120, 0, 'تمرین قبلی محفوظ', 4
            )
            """.trimIndent()
        )
        sqlite.version = 2
        sqlite.close()

        // 2. Open with the current schema through the explicit migration chain (NO destructive fallback)
        val migratedDb = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val learnerRepo = RoomLearnerProfileRepository(migratedDb.learnerProfileDao())
        val progressRepo = RoomProgressRepository(migratedDb.progressDao())
        val instrumentRepo = RoomSanturInstrumentProfileRepository(migratedDb.instrumentProfileDao())

        // Verify ALL v2 user data survived untouched
        val learners = learnerRepo.getAllLearnersSnapshot()
        assertEquals(1, learners.size)
        assertEquals("نیلوفر", learners.first().displayName)
        assertEquals("learner_legacy_1", learnerRepo.activeLearnerId.first())

        val completions = progressRepo.observeLessonCompletions("learner_legacy_1").first()
        assertEquals(1, completions.size)
        assertEquals("lesson_01_posture", completions.first().lessonId)

        val sessions = progressRepo.observePracticeSessions("learner_legacy_1").first()
        assertEquals(1, sessions.size)
        assertEquals(4, sessions.first().repetitionCount)

        // Verify new v3 tables are ready and operational
        instrumentRepo.ensureSystemProfilesSeeded()
        val seededProfiles = instrumentRepo.getVisibleProfiles("learner_legacy_1")
        assertTrue(seededProfiles.any { it.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID })
        assertTrue(seededProfiles.any { it.profileId == BuiltInSanturProfiles.DEMO_9_KHARAK_ID })

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `switching instrument profile mid-practice session preserves active session snapshot safely`() {
        val controller = PracticeSessionController()
        val initialSnapshot = PracticeInstrumentSnapshot(
            profileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
            profileNameFa = "سنتور ۹ خرک عمومی",
            profileVersion = 1,
            category = InstrumentProfileCategory.GENERIC,
            validationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION
        )
        val newSnapshot = PracticeInstrumentSnapshot(
            profileId = "custom_santur_11k",
            profileNameFa = "سنتور ۱۱ خرک شخصی",
            profileVersion = 2,
            category = InstrumentProfileCategory.USER_CUSTOM,
            validationStatus = ExpertValidationStatus.DRAFT
        )

        controller.configure(
            exerciseTitleFa = "تمرین ساختارمند",
            exerciseInstructionFa = "اجرا",
            instrumentSnapshot = initialSnapshot
        )
        controller.start()
        assertEquals(PracticeSessionStatus.RUNNING, controller.uiState.value.status)

        // Switching instrument mid-session MUST NOT mutate the running session's pinned snapshot
        controller.notifyExternalInstrumentProfileChanged(newSnapshot)
        assertEquals(initialSnapshot, controller.uiState.value.instrumentSnapshot)
        assertTrue(controller.uiState.value.activeProfileChangedMidSession)

        // After finishing the session, notifying updates the idle/completed state cleanly
        controller.finish()
        controller.notifyExternalInstrumentProfileChanged(newSnapshot)
        assertEquals(newSnapshot, controller.uiState.value.instrumentSnapshot)
        assertFalse(controller.uiState.value.activeProfileChangedMidSession)
    }
}
