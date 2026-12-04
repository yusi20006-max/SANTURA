package com.example.santuracademy.localstorage

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4CDatabaseLifecycleRegressionTest {

    @Test
    fun `learner data survives database reopen and clearing one learner never mutates another`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase4c_lifecycle_${System.nanoTime()}.db"

        val db1 = Room.databaseBuilder(context, SanturAcademyDatabase::class.java, dbName)
            .addMigrations(
                SanturAcademyDatabase.MIGRATION_1_2,
                SanturAcademyDatabase.MIGRATION_2_3,
                SanturAcademyDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val learnerAId: String
        val learnerBId: String
        try {
            val learnerRepo = RoomLearnerProfileRepository(db1.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db1.progressDao())
            val engine = ProgressEngine(progressRepo)

            val learnerA = learnerRepo.createLearner("هنرجوی الف", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val learnerB = learnerRepo.createLearner("هنرجوی ب", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            learnerAId = learnerA.learnerId
            learnerBId = learnerB.learnerId
            assertNotEquals(learnerAId, learnerBId)

            engine.recordLessonStarted(
                learnerId = learnerAId,
                courseId = "course_santur_foundation_v1",
                chapterId = "chapter_1_intro_santur",
                lessonId = "lesson_a",
                lessonTitleFa = "درس الف",
                nowEpochMs = 1_000L
            )
            engine.recordGuidedPracticeSession(
                learnerId = learnerAId,
                lessonId = "lesson_a",
                durationSeconds = 75,
                repetitionCount = 5,
                summaryFa = "تمرین هنرجوی الف",
                nowEpochMs = 2_000L
            )
            progressRepo.saveLessonCompletion(
                LessonCompletionRecord(
                    recordId = "completion_b",
                    learnerId = learnerBId,
                    courseId = "course_santur_foundation_v1",
                    lessonId = "lesson_b",
                    status = LessonCompletionStatus.COMPLETED,
                    completedAtEpochMs = 3_000L,
                    notesFa = "پیشرفت مستقل هنرجوی ب"
                )
            )
            engine.recordGuidedPracticeSession(
                learnerId = learnerBId,
                lessonId = "lesson_b",
                durationSeconds = 125,
                repetitionCount = 8,
                summaryFa = "تمرین هنرجوی ب",
                nowEpochMs = 4_000L
            )

            learnerRepo.setActiveLearner(learnerBId)
            assertEquals(learnerBId, learnerRepo.activeLearnerId.first())
        } finally {
            db1.close()
        }

        // Reopening the same file-backed database simulates process death/recreation.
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

            assertEquals(learnerBId, learnerRepo.activeLearnerId.first())
            assertEquals(setOf(learnerAId, learnerBId), learnerRepo.getAllLearnersSnapshot().map { it.learnerId }.toSet())

            val sessionsA = progressRepo.observePracticeSessions(learnerAId).first()
            val sessionsB = progressRepo.observePracticeSessions(learnerBId).first()
            assertEquals(1, sessionsA.size)
            assertEquals(75, sessionsA.single().durationSeconds)
            assertEquals(5, sessionsA.single().repetitionCount)
            assertEquals(1, sessionsB.size)
            assertEquals(125, sessionsB.single().durationSeconds)
            assertEquals(8, sessionsB.single().repetitionCount)

            assertEquals(1, progressRepo.observeLessonRuntimeProgress(learnerAId).first().size)
            assertTrue(progressRepo.observeLessonCompletions(learnerBId).first().any { it.lessonId == "lesson_b" })

            // Clearing A is intentionally scoped. B's completion, session, and learner profile must remain.
            progressRepo.clearProgressForLearner(learnerAId)
            assertTrue(progressRepo.observePracticeSessions(learnerAId).first().isEmpty())
            assertTrue(progressRepo.observeLessonRuntimeProgress(learnerAId).first().isEmpty())
            assertTrue(progressRepo.observeLearningHistory(learnerAId).first().isEmpty())
            assertTrue(progressRepo.observeMilestones(learnerAId).first().isEmpty())
            assertTrue(progressRepo.observeLessonCompletions(learnerAId).first().isEmpty())

            assertEquals(1, progressRepo.observePracticeSessions(learnerBId).first().size)
            assertEquals(1, progressRepo.observeLessonCompletions(learnerBId).first().size)
            assertEquals(1, progressRepo.observeLearningHistory(learnerBId).first().size)
            assertEquals(2, learnerRepo.getAllLearnersSnapshot().size)
            assertEquals(learnerBId, learnerRepo.activeLearnerId.first())
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }
}
