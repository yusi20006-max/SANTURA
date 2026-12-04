package com.example.santuracademy.learning

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.ProgressEngine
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationAndProgressPersistenceRobolectricTest {

    @Test
    fun `explicit Room MIGRATION_1_2 preserves all v1 learner and progress data without destructive loss`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v1_to_v2.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // 1. Create an authentic Phase 1 v1 SQLite database and populate rows
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.version = 1
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `learner_profiles` (
                `learnerId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `track` TEXT NOT NULL,
                `selectedInstrumentProfileId` TEXT NOT NULL, `dailyGoalMinutes` INTEGER NOT NULL,
                `simplifiedLanguageEnabled` INTEGER NOT NULL, `visualStepGuideEnabled` INTEGER NOT NULL,
                `showTechnicalMetadata` INTEGER NOT NULL, `showPracticeMetronomeControls` INTEGER NOT NULL,
                `parentSummaryShortcutEnabled` INTEGER NOT NULL, `progressReferenceId` TEXT NOT NULL,
                `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`learnerId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `device_state` (
                `id` INTEGER NOT NULL, `activeLearnerId` TEXT, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `lesson_completions` (
                `recordId` TEXT NOT NULL, `learnerId` TEXT NOT NULL, `courseId` TEXT NOT NULL,
                `lessonId` TEXT NOT NULL, `status` TEXT NOT NULL, `completedAtEpochMs` INTEGER,
                `notesFa` TEXT NOT NULL, PRIMARY KEY(`recordId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_lesson_completions_learnerId` ON `lesson_completions` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `practice_sessions` (
                `sessionId` TEXT NOT NULL, `learnerId` TEXT NOT NULL, `lessonId` TEXT,
                `startedAtEpochMs` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL,
                `isPlaceholderSession` INTEGER NOT NULL, `summaryFa` TEXT NOT NULL, PRIMARY KEY(`sessionId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_practice_sessions_learnerId` ON `practice_sessions` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `learning_history` (
                `entryId` TEXT NOT NULL, `learnerId` TEXT NOT NULL, `eventType` TEXT NOT NULL,
                `titleFa` TEXT NOT NULL, `detailFa` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`entryId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_learning_history_learnerId` ON `learning_history` (`learnerId`)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `learner_milestones` (
                `milestoneId` TEXT NOT NULL, `learnerId` TEXT NOT NULL, `code` TEXT NOT NULL,
                `titleFa` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `achievedAtEpochMs` INTEGER NOT NULL,
                PRIMARY KEY(`milestoneId`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_learner_milestones_learnerId_code` ON `learner_milestones` (`learnerId`, `code`)")

        sqlite.execSQL(
            "INSERT INTO learner_profiles VALUES ('learner_v1', 'نیکا', 'ADULT', 'iranian_santur_9_kharak', 20, 0, 1, 1, 1, 0, 'prog_v1', 1000)"
        )
        sqlite.execSQL("INSERT INTO device_state VALUES (1, 'learner_v1')")
        sqlite.execSQL(
            "INSERT INTO lesson_completions VALUES ('learner_v1_l1', 'learner_v1', 'course_1', 'l1', 'COMPLETED', 2000, 'saved v1')"
        )
        sqlite.execSQL(
            "INSERT INTO practice_sessions VALUES ('sess_v1', 'learner_v1', 'l1', 3000, 180, 0, 'v1 practice')"
        )
        sqlite.execSQL(
            "INSERT INTO learning_history VALUES ('hist_v1', 'learner_v1', 'PROFILE_CREATED', 'ساخت نمایه', 'تست', 1000)"
        )
        sqlite.execSQL(
            "INSERT INTO learner_milestones VALUES ('ms_v1', 'learner_v1', 'milestone_welcome', 'آغاز', 'توضیح', 1000)"
        )
        sqlite.close()

        // 2. Open with the current schema using the explicit migration chain (no destructive migration!)
        val migratedDb = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            val learnerRepo = RoomLearnerProfileRepository(migratedDb.learnerProfileDao())
            val progressRepo = RoomProgressRepository(migratedDb.progressDao())

            val learners = learnerRepo.getAllLearnersSnapshot()
            assertEquals(1, learners.size)
            assertEquals("نیکا", learners.first().displayName)
            assertEquals("learner_v1", learnerRepo.activeLearnerId.first())

            val completions = progressRepo.observeLessonCompletions("learner_v1").first()
            assertEquals(1, completions.size)
            assertEquals(LessonCompletionStatus.COMPLETED, completions.first().status)

            val sessions = progressRepo.observePracticeSessions("learner_v1").first()
            assertEquals(1, sessions.size)
            assertEquals(180, sessions.first().durationSeconds)
            assertEquals(0, sessions.first().repetitionCount) // safely defaulted by MIGRATION_1_2

            val history = progressRepo.observeLearningHistory("learner_v1").first()
            assertEquals(1, history.size)
            val milestones = progressRepo.observeMilestones("learner_v1").first()
            assertEquals(1, milestones.size)

            // Verify newly migrated lesson_runtime_progress table accepts writes & reads
            val progressEngine = ProgressEngine(progressRepo)
            progressEngine.recordLessonStarted(
                learnerId = "learner_v1",
                courseId = "course_santur_foundation_v1",
                chapterId = "chapter_1_intro_santur",
                lessonId = "lesson_ch1_intro_santur",
                lessonTitleFa = "درس ۱"
            )
            val runtime = progressRepo.getLessonRuntimeProgress("learner_v1", "lesson_ch1_intro_santur")
            assertNotNull(runtime)
            assertEquals(LessonExecutionState.IN_PROGRESS, runtime!!.state)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `persists lesson progress across simulated app restart and keeps Child and Adult progress isolated`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_restart_recovery_v2.db"
        val dbFile: File = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        // Session 1: Create Child + Adult learners, progress Child halfway in Lesson 1, complete Lesson 1 for Adult
        val db1 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val childId: String
        val adultId: String
        try {
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val child = learnerRepo.createLearner("آریا", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            val adult = learnerRepo.createLearner("سارا", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            childId = child.learnerId
            adultId = adult.learnerId

            // Child starts Lesson 1, finishes section 0, moves to section 1, and pauses
            lessonEngine.loadLesson(child, "lesson_ch1_intro_santur", autoStartIfNotStarted = true)
            lessonEngine.completeCurrentActivity()
            lessonEngine.nextActivity()
            lessonEngine.pauseLesson()

            // Adult completes Lesson 1 completely
            lessonEngine.loadLesson(adult, "lesson_ch1_intro_santur", autoStartIfNotStarted = true)
            lessonEngine.completeCurrentActivity()
            lessonEngine.nextActivity()
            lessonEngine.completeCurrentActivity()
            lessonEngine.nextActivity()
            lessonEngine.selectReflection(ReflectionOptionType.UNDERSTOOD)
            lessonEngine.completeLesson()
        } finally {
            db1.close()
        }

        // Session 2 (Simulated App Restart): Reopen file-backed DB and verify exact persisted state
        val db2 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            val learnerRepo = RoomLearnerProfileRepository(db2.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db2.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val learningEngine = LearningEngine(contentRepo, progressRepo, progressEngine)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val child = learnerRepo.getLearnerById(childId)!!
            val adult = learnerRepo.getLearnerById(adultId)!!

            // Child path has resumable Lesson 1 at index 1 and Lesson 2 still locked
            val childPath = learningEngine.getLearningPath(child)
            assertEquals(0, childPath.completedLessonsCount)
            assertEquals(29, childPath.totalLessonsCount)
            assertEquals("lesson_ch1_intro_santur", childPath.activeResumableItem?.lesson?.lessonId)
            assertEquals(1, childPath.activeResumableItem?.currentActivityIndex)
            assertFalse(childPath.items[1].isUnlocked)

            // LessonEngine resumes Child cleanly on activity index 1
            lessonEngine.loadLesson(child, "lesson_ch1_intro_santur")
            assertEquals(LessonExecutionState.PAUSED, lessonEngine.sessionState.value!!.state)
            assertEquals(1, lessonEngine.sessionState.value!!.currentActivityIndex)

            // Adult path has 1/29 completed (3%), Lesson 2 unlocked, and reflection stored
            val adultPath = learningEngine.getLearningPath(adult)
            assertEquals(1, adultPath.completedLessonsCount)
            assertEquals(3, adultPath.overallProgressPercent)
            assertTrue(adultPath.items[1].isUnlocked)
            assertEquals("lesson_ch1_santur_components", adultPath.nextRecommendedItem?.lesson?.lessonId)
            assertEquals(LearnerReflectionChoice.UNDERSTOOD, adultPath.items[0].reflectionChoice)
        } finally {
            db2.close()
            dbFile.delete()
        }
    }

    @Test
    fun `prevents repetition double-counting across standalone practice, linked guided practice, and in-lesson repetition`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SanturAcademyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        try {
            val learnerRepo = RoomLearnerProfileRepository(db.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val learner = learnerRepo.createLearner("مهسا", LearnerTrack.ADULT, "iranian_santur_9_kharak")

            // 1. Standalone practice session: 2 repetitions
            progressEngine.recordGuidedPracticeSession(
                learnerId = learner.learnerId,
                lessonId = null,
                durationSeconds = 30,
                repetitionCount = 2,
                summaryFa = "تمرین آزاد"
            )

            // 2. Lesson 4 linked guided practice: 4 repetitions (written to BOTH practice_sessions and LessonRuntimeProgress)
            lessonEngine.loadLesson(learner, "lesson_ch1_first_guided_practice", autoStartIfNotStarted = true)
            lessonEngine.completeCurrentActivity() // READING
            lessonEngine.nextActivity() // GUIDED_PRACTICE
            progressEngine.recordGuidedPracticeSession(
                learnerId = learner.learnerId,
                lessonId = "lesson_ch1_first_guided_practice",
                durationSeconds = 60,
                repetitionCount = 4,
                summaryFa = "تمرین هدایت‌شده درس ۴"
            )
            lessonEngine.recordPracticeContribution(
                activityId = "ch1_l4_act2_guided_practice",
                addedSeconds = 60,
                addedRepetitions = 4,
                markActivityCompleted = true
            )

            // 3. In-lesson REPETITION activity in Lesson 4: 3 additional repetitions
            lessonEngine.nextActivity() // REPETITION
            lessonEngine.recordRepetition(3)

            // Total real repetitions = 2 (standalone) + 4 (guided practice) + 3 (in-lesson) = 9 (NOT 13!)
            val summary = progressEngine.observeProgressSummary(learner.learnerId).first()
            assertEquals(9, summary.totalRepetitionsCount)
            assertEquals(90, summary.totalPracticeSeconds)
            assertEquals(2, summary.practiceSessionsCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun `completes full 10-step lifecycle across simulated app restart and isolates milestones, history, and practice between two learners`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_ten_step_recovery_v2.db"
        val dbFile: File = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        val learnerAId: String
        val learnerBId: String

        // Session 1: Steps 1-6 (start, complete activity, guided practice, pause, persist)
        val db1 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()
        try {
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val learnerA = learnerRepo.createLearner("فرهاد", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val learnerB = learnerRepo.createLearner("باران", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            learnerAId = learnerA.learnerId
            learnerBId = learnerB.learnerId

            progressEngine.recordProfileInitialized(learnerA.learnerId, learnerA.displayName)
            progressEngine.recordProfileInitialized(learnerB.learnerId, learnerB.displayName)

            // Learner A starts Lesson 4, finishes reading, logs guided practice, pauses before reflection
            lessonEngine.loadLesson(learnerA, "lesson_ch1_first_guided_practice", autoStartIfNotStarted = true)
            lessonEngine.completeCurrentActivity()
            lessonEngine.nextActivity()
            progressEngine.recordGuidedPracticeSession(
                learnerId = learnerA.learnerId,
                lessonId = "lesson_ch1_first_guided_practice",
                durationSeconds = 45,
                repetitionCount = 4,
                summaryFa = "تمرین درس ۴"
            )
            lessonEngine.recordPracticeContribution("ch1_l4_act2_guided_practice", 45, 4, true)
            lessonEngine.nextActivity() // REPETITION (index 2)
            lessonEngine.pauseLesson()
        } finally {
            db1.close()
        }

        // Session 2 (App Restart): Steps 7-10 (reopen DB, resume, finish repetition + reflection + complete, verify isolation)
        val db2 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()
        try {
            val learnerRepo = RoomLearnerProfileRepository(db2.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db2.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val learnerA = learnerRepo.getLearnerById(learnerAId)!!
            val learnerB = learnerRepo.getLearnerById(learnerBId)!!

            // Resume Learner A
            lessonEngine.loadLesson(learnerA, "lesson_ch1_first_guided_practice")
            val restoredA = lessonEngine.sessionState.value!!
            assertEquals(LessonExecutionState.PAUSED, restoredA.state)
            assertEquals(2, restoredA.currentActivityIndex)
            assertEquals(4, restoredA.completedRepetitions)
            assertTrue("ch1_l4_act1_reading" in restoredA.completedActivityIds)
            assertTrue("ch1_l4_act2_guided_practice" in restoredA.completedActivityIds)

            lessonEngine.resumeLesson()
            lessonEngine.recordRepetition(3)
            lessonEngine.nextActivity() // REFLECTION
            lessonEngine.selectReflection(ReflectionOptionType.UNDERSTOOD)
            assertTrue(lessonEngine.completeLesson() is LessonTransitionResult.Success)

            // Verify Learner A progress, milestones, and history
            val summaryA = progressEngine.observeProgressSummary(learnerA.learnerId).first()
            assertEquals(1, summaryA.completedLessonsCount)
            assertEquals(45, summaryA.totalPracticeSeconds)
            assertEquals(7, summaryA.totalRepetitionsCount) // 4 guided + 3 in-lesson (no double count!)
            assertEquals(1, summaryA.practiceSessionsCount)
            assertTrue(summaryA.milestonesCount >= 3) // welcome + first practice + first lesson

            // Verify Learner B is 100% untouched / isolated
            val summaryB = progressEngine.observeProgressSummary(learnerB.learnerId).first()
            assertEquals(0, summaryB.completedLessonsCount)
            assertEquals(0, summaryB.totalPracticeSeconds)
            assertEquals(0, summaryB.totalRepetitionsCount)
            assertEquals(0, summaryB.practiceSessionsCount)
            assertEquals(1, summaryB.milestonesCount) // only welcome milestone
            assertTrue(progressRepo.observeLessonRuntimeProgress(learnerB.learnerId).first().isEmpty())
        } finally {
            db2.close()
            dbFile.delete()
        }
    }
}
