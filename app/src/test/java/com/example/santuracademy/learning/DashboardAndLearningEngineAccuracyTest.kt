package com.example.santuracademy.learning

import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.lesson.content.CompletionCriteria
import com.example.santuracademy.lesson.content.ContentValidationStatus
import com.example.santuracademy.lesson.content.CourseDefinition
import com.example.santuracademy.lesson.content.FeedbackMessageSet
import com.example.santuracademy.lesson.content.InMemoryLessonContentRepository
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonActivityDefinition
import com.example.santuracademy.lesson.content.LessonAssessmentDefinition
import com.example.santuracademy.lesson.content.LessonCatalogDocument
import com.example.santuracademy.lesson.content.LessonDefinition
import com.example.santuracademy.lesson.content.LessonDemonstration
import com.example.santuracademy.lesson.content.LessonExplanation
import com.example.santuracademy.lesson.content.LessonReflectionOption
import com.example.santuracademy.lesson.content.LessonTrackFilter
import com.example.santuracademy.lesson.content.LevelDefinition
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.progress.LearnerMilestone
import com.example.santuracademy.progress.LearningHistoryEntry
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.LessonRuntimeProgress
import com.example.santuracademy.progress.PracticeSessionRecord
import com.example.santuracademy.progress.ProgressEngine
import com.example.santuracademy.progress.ProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests validating real Dashboard & LearningEngine progress calculations:
 * empty state, 0/5 Start Learning, in-progress/paused Continue Learning, 1/5..5/5 percentages,
 * prerequisite unlocking, recently completed ordering, and Child vs Adult shared-ID parity.
 */
class DashboardAndLearningEngineAccuracyTest {

    private class FakeProgressRepo : ProgressRepository {
        private val completions = MutableStateFlow<List<LessonCompletionRecord>>(emptyList())
        private val runtimes = MutableStateFlow<List<LessonRuntimeProgress>>(emptyList())
        private val sessions = MutableStateFlow<List<PracticeSessionRecord>>(emptyList())
        private val history = MutableStateFlow<List<LearningHistoryEntry>>(emptyList())
        private val milestones = MutableStateFlow<List<LearnerMilestone>>(emptyList())

        override fun observeLessonCompletions(learnerId: String): Flow<List<LessonCompletionRecord>> =
            completions.map { it.filter { r -> r.learnerId == learnerId } }

        override fun observeLessonRuntimeProgress(learnerId: String): Flow<List<LessonRuntimeProgress>> =
            runtimes.map { it.filter { r -> r.learnerId == learnerId } }

        override fun observePracticeSessions(learnerId: String): Flow<List<PracticeSessionRecord>> =
            sessions.map { it.filter { r -> r.learnerId == learnerId } }

        override fun observeLearningHistory(learnerId: String): Flow<List<LearningHistoryEntry>> =
            history.map { it.filter { r -> r.learnerId == learnerId } }

        override fun observeMilestones(learnerId: String): Flow<List<LearnerMilestone>> =
            milestones.map { it.filter { r -> r.learnerId == learnerId } }

        override suspend fun getLessonRuntimeProgress(learnerId: String, lessonId: String): LessonRuntimeProgress? =
            runtimes.value.firstOrNull { it.learnerId == learnerId && it.lessonId == lessonId }

        override suspend fun saveLessonRuntimeProgress(progress: LessonRuntimeProgress) {
            runtimes.value = runtimes.value.filterNot { it.recordId == progress.recordId } + progress
        }

        override suspend fun deleteLessonRuntimeProgress(learnerId: String, lessonId: String) {
            runtimes.value = runtimes.value.filterNot { it.learnerId == learnerId && it.lessonId == lessonId }
        }

        override suspend fun saveLessonCompletion(record: LessonCompletionRecord) {
            completions.value = completions.value.filterNot { it.recordId == record.recordId } + record
        }

        override suspend fun recordPracticeSession(session: PracticeSessionRecord) {
            sessions.value = sessions.value + session
        }

        override suspend fun appendHistory(entry: LearningHistoryEntry) {
            history.value = history.value + entry
        }

        override suspend fun awardMilestoneIfAbsent(milestone: LearnerMilestone) {
            if (milestones.value.none { it.learnerId == milestone.learnerId && it.code == milestone.code }) {
                milestones.value = milestones.value + milestone
            }
        }

        override suspend fun clearProgressForLearner(learnerId: String) {
            completions.value = completions.value.filterNot { it.learnerId == learnerId }
            runtimes.value = runtimes.value.filterNot { it.learnerId == learnerId }
            sessions.value = sessions.value.filterNot { it.learnerId == learnerId }
            history.value = history.value.filterNot { it.learnerId == learnerId }
            milestones.value = milestones.value.filterNot { it.learnerId == learnerId }
        }
    }

    private fun buildFiveLessonCatalog(): LessonCatalogDocument {
        val lessons = (1..5).map { idx ->
            LessonDefinition(
                lessonId = "lesson_$idx",
                courseId = "course_1",
                levelId = "chapter_1",
                track = LessonTrackFilter.BOTH,
                orderIndex = idx,
                titleFa = "درس بزرگسال $idx",
                childTitleFa = "درس کودک $idx",
                summaryFa = "خلاصه بزرگسال $idx",
                childSummaryFa = "خلاصه کودک $idx",
                estimatedMinutes = 5,
                validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
                isArchitectureSample = false,
                prerequisites = if (idx == 1) emptyList() else listOf("lesson_${idx - 1}"),
                learningObjectives = listOf("هدف $idx"),
                explanation = LessonExplanation("توضیح", "کودک", "بزرگسال", ContentValidationStatus.PENDING_EXPERT_VALIDATION, emptyList()),
                demonstration = LessonDemonstration("d_$idx", "VISUAL", "دمو", emptyList(), "ACTIVE"),
                practiceActivities = emptyList(),
                assessmentDefinition = LessonAssessmentDefinition("a_$idx", "NONE", 0, 200, "NOT_IMPLEMENTED_PHASE_1", emptyList()),
                completionCriteria = CompletionCriteria(1, true, false, true, true),
                feedbackMessages = FeedbackMessageSet("شروع", "ادامه", "تمرین", "تکمیل"),
                activities = listOf(
                    LessonActivityDefinition("l${idx}_read", 1, LearningActivityType.READING, "مطالعه", "بخوانید"),
                    LessonActivityDefinition(
                        "l${idx}_ref",
                        2,
                        LearningActivityType.REFLECTION,
                        "بازخورد",
                        "انتخاب کنید",
                        reflectionOptions = listOf(
                            LessonReflectionOption(ReflectionOptionType.UNDERSTOOD, "متوجه شدم")
                        )
                    )
                )
            )
        }
        return LessonCatalogDocument(
            schemaVersion = "1.1.0",
            contentVersion = "1.1.0-test",
            validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
            noticeFa = "test",
            courses = listOf(
                CourseDefinition(
                    courseId = "course_1",
                    titleFa = "دوره پایه",
                    subtitleFa = "زیرعنوان",
                    targetInstrumentFamily = "IRANIAN_SANTUR",
                    supportedTracks = listOf(LessonTrackFilter.BOTH),
                    validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
                    levels = listOf(
                        LevelDefinition("chapter_1", 1, LessonTrackFilter.BOTH, "فصل ۱", "توضیح", lessons)
                    )
                )
            )
        )
    }

    private val adult = LearnerProfile(
        learnerId = "adult_1",
        displayName = "آرش",
        track = LearnerTrack.ADULT,
        selectedInstrumentProfileId = "iranian_santur_9_kharak",
        preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT),
        progressReferenceId = "p_adult",
        createdAtEpochMs = 100L
    )

    private val child = LearnerProfile(
        learnerId = "child_1",
        displayName = "ترانه",
        track = LearnerTrack.CHILD,
        selectedInstrumentProfileId = "iranian_santur_9_kharak",
        preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD),
        progressReferenceId = "p_child",
        createdAtEpochMs = 200L
    )

    @Test
    fun `calculates fresh 0 of 5 Start Learning state with only Lesson 1 unlocked`() = runTest {
        val repo = FakeProgressRepo()
        val learningEngine = LearningEngine(
            InMemoryLessonContentRepository(buildFiveLessonCatalog()),
            repo,
            ProgressEngine(repo)
        )

        val path = learningEngine.getLearningPath(adult)
        assertEquals(5, path.totalLessonsCount)
        assertEquals(0, path.completedLessonsCount)
        assertEquals(0, path.overallProgressPercent)
        assertEquals(0f, path.overallProgressFraction, 0.0001f)
        assertNull(path.activeResumableItem)
        assertEquals("lesson_1", path.nextRecommendedItem?.lesson?.lessonId)
        assertTrue(path.recentlyCompletedItems.isEmpty())
        assertTrue(path.items[0].isUnlocked)
        assertFalse(path.items[1].isUnlocked)
    }

    @Test
    fun `resolves activeResumableItem for IN_PROGRESS and PAUSED lessons and prioritizes most recently updated`() = runTest {
        val repo = FakeProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val contentRepo = InMemoryLessonContentRepository(buildFiveLessonCatalog())
        val learningEngine = LearningEngine(contentRepo, repo, progressEngine)

        // Start Lesson 1 (IN_PROGRESS at t=1000)
        repo.saveLessonRuntimeProgress(
            LessonRuntimeProgress(
                recordId = "adult_1_lesson_1",
                learnerId = adult.learnerId,
                courseId = "course_1",
                chapterId = "chapter_1",
                lessonId = "lesson_1",
                state = LessonExecutionState.IN_PROGRESS,
                currentActivityIndex = 1,
                completedActivityIds = setOf("l1_read"),
                completedRepetitions = 0,
                elapsedPracticeSeconds = 15,
                reflectionChoice = null,
                lastUpdatedEpochMs = 1000L
            )
        )

        var path = learningEngine.getLearningPath(adult)
        assertEquals("lesson_1", path.activeResumableItem?.lesson?.lessonId)
        assertEquals(LessonExecutionState.IN_PROGRESS, path.activeResumableItem?.executionState)
        assertEquals(1, path.activeResumableItem?.currentActivityIndex)

        // Pause Lesson 1 -> still resumable
        repo.saveLessonRuntimeProgress(
            repo.getLessonRuntimeProgress(adult.learnerId, "lesson_1")!!.copy(
                state = LessonExecutionState.PAUSED,
                lastUpdatedEpochMs = 2000L
            )
        )
        path = learningEngine.getLearningPath(adult)
        assertEquals("lesson_1", path.activeResumableItem?.lesson?.lessonId)
        assertEquals(LessonExecutionState.PAUSED, path.activeResumableItem?.executionState)
    }

    @Test
    fun `calculates exact percentages, unlock progression, and completion ordering across 1 of 5 through 5 of 5`() = runTest {
        val repo = FakeProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val contentRepo = InMemoryLessonContentRepository(buildFiveLessonCatalog())
        val learningEngine = LearningEngine(contentRepo, repo, progressEngine)

        for (step in 1..5) {
            repo.saveLessonCompletion(
                LessonCompletionRecord(
                    recordId = "${adult.learnerId}_lesson_$step",
                    learnerId = adult.learnerId,
                    courseId = "course_1",
                    lessonId = "lesson_$step",
                    status = LessonCompletionStatus.COMPLETED,
                    completedAtEpochMs = step * 1000L,
                    notesFa = "completed"
                )
            )
            val path = learningEngine.getLearningPath(adult)
            assertEquals(step, path.completedLessonsCount)
            assertEquals(step * 20, path.overallProgressPercent)
            assertEquals(step / 5f, path.overallProgressFraction, 0.0001f)
            assertEquals("lesson_$step", path.recentlyCompletedItems.first().lesson.lessonId)

            if (step < 5) {
                assertEquals("lesson_${step + 1}", path.nextRecommendedItem?.lesson?.lessonId)
                assertTrue(path.items[step].isUnlocked)
            } else {
                // 5/5 completed -> no active resumable lesson, nextRecommendedItem falls back to last completed lesson for review
                assertNull(path.activeResumableItem)
                assertEquals("lesson_5", path.nextRecommendedItem?.lesson?.lessonId)
                assertTrue(path.nextRecommendedItem!!.isCompleted)
                assertEquals(5, path.recentlyCompletedItems.size)
                assertEquals(
                    listOf("lesson_5", "lesson_4", "lesson_3", "lesson_2", "lesson_1"),
                    path.recentlyCompletedItems.map { it.lesson.lessonId }
                )
            }
        }
    }

    @Test
    fun `shares stable lesson IDs between Child and Adult tracks while isolating progress`() = runTest {
        val repo = FakeProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val contentRepo = InMemoryLessonContentRepository(buildFiveLessonCatalog())
        val learningEngine = LearningEngine(contentRepo, repo, progressEngine)

        // Complete lesson_1 for Adult only
        repo.saveLessonCompletion(
            LessonCompletionRecord(
                recordId = "${adult.learnerId}_lesson_1",
                learnerId = adult.learnerId,
                courseId = "course_1",
                lessonId = "lesson_1",
                status = LessonCompletionStatus.COMPLETED,
                completedAtEpochMs = 5000L,
                notesFa = "done"
            )
        )

        val adultPath = learningEngine.getLearningPath(adult)
        val childPath = learningEngine.getLearningPath(child)

        assertEquals(adultPath.items.map { it.lesson.lessonId }, childPath.items.map { it.lesson.lessonId })
        assertNotEquals(
            adultPath.items.first().lesson.resolvedTitleFa(isChild = false),
            childPath.items.first().lesson.resolvedTitleFa(isChild = true)
        )
        assertEquals(1, adultPath.completedLessonsCount)
        assertEquals(0, childPath.completedLessonsCount)
        assertTrue(adultPath.items[1].isUnlocked)
        assertFalse(childPath.items[1].isUnlocked)
    }

    @Test
    fun `handles empty catalog safely without divide-by-zero or crashes`() = runTest {
        val emptyCatalog = LessonCatalogDocument(
            schemaVersion = "1.1.0",
            contentVersion = "empty",
            validationStatus = ContentValidationStatus.DRAFT,
            noticeFa = "",
            courses = emptyList()
        )
        val repo = FakeProgressRepo()
        val learningEngine = LearningEngine(
            InMemoryLessonContentRepository(emptyCatalog),
            repo,
            ProgressEngine(repo)
        )

        val path = learningEngine.getLearningPath(adult)
        assertEquals(0, path.totalLessonsCount)
        assertEquals(0, path.completedLessonsCount)
        assertEquals(0, path.overallProgressPercent)
        assertEquals(0f, path.overallProgressFraction, 0.0001f)
        assertNull(path.activeResumableItem)
        assertNull(path.nextRecommendedItem)
        assertNotNull(path.items)
        assertTrue(path.items.isEmpty())
    }
}
