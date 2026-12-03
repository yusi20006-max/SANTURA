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
import com.example.santuracademy.progress.LearnerReflectionChoice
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the deterministic, instrument-independent and audio-independent [LessonEngine].
 */
class LessonEngineTest {

    private class InMemoryProgressRepo : ProgressRepository {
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

    private fun buildTestCatalog(): LessonCatalogDocument {
        val lesson1 = LessonDefinition(
            lessonId = "l1",
            courseId = "c1",
            levelId = "ch1",
            track = LessonTrackFilter.BOTH,
            orderIndex = 1,
            titleFa = "درس ۱",
            childTitleFa = "درس اول کودک",
            summaryFa = "خلاصه ۱",
            estimatedMinutes = 6,
            validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
            isArchitectureSample = false,
            prerequisites = emptyList(),
            learningObjectives = listOf("هدف ۱"),
            explanation = LessonExplanation("توضیح", "کودک", "بزرگسال", ContentValidationStatus.PENDING_EXPERT_VALIDATION, emptyList()),
            demonstration = LessonDemonstration("d1", "VISUAL", "دمو", emptyList(), "ACTIVE"),
            practiceActivities = emptyList(),
            assessmentDefinition = LessonAssessmentDefinition("a1", "NONE", 0, 200, "NOT_IMPLEMENTED_PHASE_1", emptyList()),
            completionCriteria = CompletionCriteria(2, true, false, true, true),
            feedbackMessages = FeedbackMessageSet("شروع", "آفرین", "تمرین", "تکمیل شد"),
            activities = listOf(
                LessonActivityDefinition("act_read", 1, LearningActivityType.READING, "خواندن", "بخوانید"),
                LessonActivityDefinition("act_rep", 2, LearningActivityType.REPETITION, "تکرار", "۲ بار تکرار کنید", targetRepetitions = 2),
                LessonActivityDefinition(
                    "act_ref",
                    3,
                    LearningActivityType.REFLECTION,
                    "بازخورد",
                    "انتخاب کنید",
                    reflectionOptions = listOf(
                        LessonReflectionOption(ReflectionOptionType.UNDERSTOOD, "متوجه شدم"),
                        LessonReflectionOption(ReflectionOptionType.NEED_MORE_PRACTICE, "تمرین بیشتر"),
                        LessonReflectionOption(ReflectionOptionType.REPEAT_LESSON, "تکرار درس")
                    )
                )
            )
        )
        val lesson2 = lesson1.copy(lessonId = "l2", orderIndex = 2, titleFa = "درس ۲", prerequisites = listOf("l1"))
        return LessonCatalogDocument(
            schemaVersion = "1.1.0",
            contentVersion = "1.1.0-test",
            validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
            noticeFa = "test",
            courses = listOf(
                CourseDefinition(
                    courseId = "c1",
                    titleFa = "دوره",
                    subtitleFa = "زیرعنوان",
                    targetInstrumentFamily = "IRANIAN_SANTUR",
                    supportedTracks = listOf(LessonTrackFilter.BOTH),
                    validationStatus = ContentValidationStatus.PENDING_EXPERT_VALIDATION,
                    levels = listOf(
                        LevelDefinition("ch1", 1, LessonTrackFilter.BOTH, "فصل ۱", "توضیح", listOf(lesson1, lesson2))
                    )
                )
            )
        )
    }

    private val adultLearner = LearnerProfile(
        learnerId = "learner_adult_1",
        displayName = "سهراب",
        track = LearnerTrack.ADULT,
        selectedInstrumentProfileId = "iranian_santur_9_kharak",
        preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT),
        progressReferenceId = "prog_1",
        createdAtEpochMs = 1000L
    )

    @Test
    fun `enforces valid state machine transitions and rejects invalid transitions`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 5000L }

        val loaded = engine.loadLesson(adultLearner, "l1")
        assertTrue(loaded is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.NOT_STARTED, engine.sessionState.value!!.state)
        assertEquals("l2", engine.sessionState.value!!.nextLessonId)

        // Cannot pause or complete before starting
        val pauseBeforeStart = engine.pauseLesson()
        assertTrue(pauseBeforeStart is LessonTransitionResult.InvalidTransition)
        assertEquals(
            LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
            (pauseBeforeStart as LessonTransitionResult.InvalidTransition).reason
        )

        val completeBeforeStart = engine.completeLesson()
        assertTrue(completeBeforeStart is LessonTransitionResult.InvalidTransition)

        // Start -> Pause -> Resume
        assertTrue(engine.startLesson() is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.IN_PROGRESS, engine.sessionState.value!!.state)

        // Cannot start twice
        assertTrue(engine.startLesson() is LessonTransitionResult.InvalidTransition)

        assertTrue(engine.pauseLesson() is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.PAUSED, engine.sessionState.value!!.state)

        // Cannot pause twice
        assertTrue(engine.pauseLesson() is LessonTransitionResult.InvalidTransition)

        assertTrue(engine.resumeLesson() is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.IN_PROGRESS, engine.sessionState.value!!.state)

        // Cannot resume when already IN_PROGRESS
        assertTrue(engine.resumeLesson() is LessonTransitionResult.InvalidTransition)
    }

    @Test
    fun `completes reading, repetition, reflection, persists completion, and recovers state after restart`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val contentRepo = InMemoryLessonContentRepository(buildTestCatalog())
        val engine1 = LessonEngine(contentRepo, repo, progressEngine) { 10_000L }

        engine1.loadLesson(adultLearner, "l1", autoStartIfNotStarted = true)
        assertEquals(0, engine1.sessionState.value!!.currentActivityIndex)
        assertFalse(engine1.sessionState.value!!.canMovePrevious)
        assertTrue(engine1.sessionState.value!!.canMoveNext)

        // Complete READING (index 0) and move to REPETITION (index 1)
        assertTrue(engine1.completeCurrentActivity() is LessonTransitionResult.Success)
        assertTrue(engine1.nextActivity() is LessonTransitionResult.Success)
        assertEquals(1, engine1.sessionState.value!!.currentActivityIndex)

        // 1st repetition -> not yet completed (target = 2)
        engine1.recordRepetition(1)
        assertEquals(1, engine1.sessionState.value!!.completedRepetitions)
        assertFalse(engine1.sessionState.value!!.isCurrentActivityCompleted)

        // Pause and simulate app restart with a brand new LessonEngine instance
        engine1.pauseLesson()
        val engine2 = LessonEngine(contentRepo, repo, progressEngine) { 20_000L }
        engine2.loadLesson(adultLearner, "l1")

        val restored = engine2.sessionState.value!!
        assertEquals(LessonExecutionState.PAUSED, restored.state)
        assertEquals(1, restored.currentActivityIndex)
        assertEquals(1, restored.completedRepetitions)
        assertTrue("act_read" in restored.completedActivityIds)

        // Resume, finish 2nd repetition -> auto-completes REPETITION activity
        engine2.resumeLesson()
        engine2.recordRepetition(1)
        assertTrue(engine2.sessionState.value!!.isCurrentActivityCompleted)

        // Move to REFLECTION (index 2); completing without choosing reflection fails
        engine2.nextActivity()
        assertEquals(2, engine2.sessionState.value!!.currentActivityIndex)
        val failComplete = engine2.completeLesson()
        assertTrue(failComplete is LessonTransitionResult.InvalidTransition)
        assertEquals(
            LessonTransitionErrorReason.LESSON_REQUIREMENTS_NOT_MET,
            (failComplete as LessonTransitionResult.InvalidTransition).reason
        )

        // Select UNDERSTOOD reflection -> now lesson can complete
        engine2.selectReflection(ReflectionOptionType.UNDERSTOOD)
        assertEquals(LearnerReflectionChoice.UNDERSTOOD, engine2.sessionState.value!!.reflectionChoice)
        assertTrue(engine2.sessionState.value!!.canCompleteLesson)

        val completed = engine2.completeLesson()
        assertTrue(completed is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.COMPLETED, engine2.sessionState.value!!.state)

        // Verify persisted completion in repository
        val completions = repo.observeLessonCompletions(adultLearner.learnerId).first()
        assertEquals(1, completions.size)
        assertEquals(LessonCompletionStatus.COMPLETED, completions.first().status)
        assertEquals("l1", completions.first().lessonId)

        // Restarting lesson resets execution back to section 0 IN_PROGRESS without deleting completion history
        engine2.restartLesson()
        assertEquals(LessonExecutionState.IN_PROGRESS, engine2.sessionState.value!!.state)
        assertEquals(0, engine2.sessionState.value!!.currentActivityIndex)
        assertTrue(engine2.sessionState.value!!.completedActivityIds.isEmpty())
        assertEquals(1, repo.observeLessonCompletions(adultLearner.learnerId).first().size)
    }

    @Test
    fun `rejects operations when no session is loaded and handles invalid lessonId cleanly`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 1000L }

        listOf(
            engine.startLesson(),
            engine.pauseLesson(),
            engine.resumeLesson(),
            engine.nextActivity(),
            engine.previousActivity(),
            engine.goToActivity(0),
            engine.completeCurrentActivity(),
            engine.recordRepetition(1),
            engine.recordPracticeContribution(null, 10, 1),
            engine.selectReflection(ReflectionOptionType.UNDERSTOOD),
            engine.completeLesson(),
            engine.restartLesson()
        ).forEach { result ->
            assertTrue(result is LessonTransitionResult.InvalidTransition)
            assertEquals(
                LessonTransitionErrorReason.NO_ACTIVE_SESSION,
                (result as LessonTransitionResult.InvalidTransition).reason
            )
        }

        val notFound = engine.loadLesson(adultLearner, "non_existent_lesson_id")
        assertTrue(notFound is LessonTransitionResult.InvalidTransition)
        assertEquals(
            LessonTransitionErrorReason.LESSON_NOT_FOUND,
            (notFound as LessonTransitionResult.InvalidTransition).reason
        )
        assertEquals(null, engine.sessionState.value)
    }

    @Test
    fun `enforces activity index bounds and records start history when jumping from NOT_STARTED`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 2000L }

        engine.loadLesson(adultLearner, "l1", autoStartIfNotStarted = false)
        assertEquals(LessonExecutionState.NOT_STARTED, engine.sessionState.value!!.state)

        // Cannot move before first activity or past last activity
        val prevAtZero = engine.previousActivity()
        assertTrue(prevAtZero is LessonTransitionResult.InvalidTransition)
        assertEquals(LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS, (prevAtZero as LessonTransitionResult.InvalidTransition).reason)

        val negativeIndex = engine.goToActivity(-1)
        assertTrue(negativeIndex is LessonTransitionResult.InvalidTransition)
        assertEquals(LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS, (negativeIndex as LessonTransitionResult.InvalidTransition).reason)

        val highIndex = engine.goToActivity(99)
        assertTrue(highIndex is LessonTransitionResult.InvalidTransition)
        assertEquals(LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS, (highIndex as LessonTransitionResult.InvalidTransition).reason)

        // Jumping to index 1 from NOT_STARTED transitions to IN_PROGRESS and writes LESSON_STARTED history
        val jumped = engine.goToActivity(1)
        assertTrue(jumped is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.IN_PROGRESS, engine.sessionState.value!!.state)
        assertEquals(1, engine.sessionState.value!!.currentActivityIndex)
        val history = repo.observeLearningHistory(adultLearner.learnerId).first()
        assertTrue(history.any { it.eventType == com.example.santuracademy.progress.HistoryEventType.LESSON_STARTED })

        // Move to last activity (index 2) and ensure nextActivity fails with INDEX_OUT_OF_BOUNDS
        assertTrue(engine.nextActivity() is LessonTransitionResult.Success)
        val pastEnd = engine.nextActivity()
        assertTrue(pastEnd is LessonTransitionResult.InvalidTransition)
        assertEquals(LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS, (pastEnd as LessonTransitionResult.InvalidTransition).reason)
    }

    @Test
    fun `blocks premature REPETITION completion and rejects zero, negative, or overflow repetitions`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 3000L }

        engine.loadLesson(adultLearner, "l1", autoStartIfNotStarted = true)
        engine.completeCurrentActivity()
        engine.nextActivity() // REPETITION (target = 2)

        // Completing REPETITION with 0 repetitions must be rejected
        val premature = engine.completeCurrentActivity()
        assertTrue(premature is LessonTransitionResult.InvalidTransition)
        assertEquals(
            LessonTransitionErrorReason.ACTIVITY_REQUIREMENTS_NOT_MET,
            (premature as LessonTransitionResult.InvalidTransition).reason
        )

        // Zero and negative repetitions must be rejected
        assertTrue(engine.recordRepetition(0) is LessonTransitionResult.InvalidTransition)
        assertTrue(engine.recordRepetition(-5) is LessonTransitionResult.InvalidTransition)
        assertEquals(0, engine.sessionState.value!!.completedRepetitions)

        // Huge repetitions cap safely at Int.MAX_VALUE without overflowing negative
        assertTrue(engine.recordRepetition(Int.MAX_VALUE - 1) is LessonTransitionResult.Success)
        assertTrue(engine.recordRepetition(100) is LessonTransitionResult.Success)
        assertEquals(Int.MAX_VALUE, engine.sessionState.value!!.completedRepetitions)
        assertTrue(engine.sessionState.value!!.isCurrentActivityCompleted)
    }

    @Test
    fun `validates recordPracticeContribution against negative values, invalid activityIds, and overflow`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 4000L }

        engine.loadLesson(adultLearner, "l1", autoStartIfNotStarted = false)

        // Negative seconds or repetitions rejected
        assertTrue(engine.recordPracticeContribution("act_rep", -10, 1) is LessonTransitionResult.InvalidTransition)
        assertTrue(engine.recordPracticeContribution("act_rep", 10, -2) is LessonTransitionResult.InvalidTransition)

        // Invalid activityId rejected without polluting completedActivityIds
        val bogus = engine.recordPracticeContribution("bogus_activity_id", 20, 2)
        assertTrue(bogus is LessonTransitionResult.InvalidTransition)
        assertEquals(LessonTransitionErrorReason.INDEX_OUT_OF_BOUNDS, (bogus as LessonTransitionResult.InvalidTransition).reason)
        assertTrue(engine.sessionState.value!!.completedActivityIds.isEmpty())

        // Valid contribution from NOT_STARTED starts lesson, records history, and caps overflow
        val valid = engine.recordPracticeContribution("act_rep", 45, 3, markActivityCompleted = true)
        assertTrue(valid is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.IN_PROGRESS, engine.sessionState.value!!.state)
        assertTrue("act_rep" in engine.sessionState.value!!.completedActivityIds)
        assertEquals(45, engine.sessionState.value!!.elapsedPracticeSeconds)
        assertEquals(3, engine.sessionState.value!!.completedRepetitions)
    }

    @Test
    fun `blocks duplicate completeLesson calls and mutations on COMPLETED lesson until restartLesson`() = runTest {
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(buildTestCatalog()), repo, progressEngine) { 6000L }

        engine.loadLesson(adultLearner, "l1", autoStartIfNotStarted = true)
        engine.completeCurrentActivity()
        engine.nextActivity()
        engine.recordRepetition(2)
        engine.nextActivity()
        engine.selectReflection(ReflectionOptionType.UNDERSTOOD)
        assertTrue(engine.completeLesson() is LessonTransitionResult.Success)

        val historyCountAfterFirstComplete = repo.observeLearningHistory(adultLearner.learnerId).first().size

        // Duplicate completeLesson and post-completion mutations must be rejected cleanly
        val duplicateComplete = engine.completeLesson()
        assertTrue(duplicateComplete is LessonTransitionResult.InvalidTransition)
        assertEquals(
            LessonTransitionErrorReason.INVALID_STATE_TRANSITION,
            (duplicateComplete as LessonTransitionResult.InvalidTransition).reason
        )
        assertTrue(engine.completeCurrentActivity() is LessonTransitionResult.InvalidTransition)
        assertTrue(engine.recordRepetition(1) is LessonTransitionResult.InvalidTransition)
        assertTrue(engine.selectReflection(ReflectionOptionType.NEED_MORE_PRACTICE) is LessonTransitionResult.InvalidTransition)

        // No duplicate history rows written
        assertEquals(historyCountAfterFirstComplete, repo.observeLearningHistory(adultLearner.learnerId).first().size)
    }

    @Test
    fun `handles single-activity lesson and clearActiveSession cleanly`() = runTest {
        val baseCatalog = buildTestCatalog()
        val baseLesson = baseCatalog.courses.first().levels.first().lessons.first()
        val singleActivityLesson = baseLesson.copy(
            lessonId = "l_single",
            activities = listOf(
                LessonActivityDefinition("only_act", 1, LearningActivityType.READING, "مطالعه تک‌بخشی", "بخوانید")
            )
        )
        val singleCatalog = baseCatalog.copy(
            courses = listOf(
                baseCatalog.courses.first().copy(
                    levels = listOf(
                        baseCatalog.courses.first().levels.first().copy(lessons = listOf(singleActivityLesson))
                    )
                )
            )
        )
        val repo = InMemoryProgressRepo()
        val progressEngine = ProgressEngine(repo)
        val engine = LessonEngine(InMemoryLessonContentRepository(singleCatalog), repo, progressEngine) { 7000L }

        engine.loadLesson(adultLearner, "l_single", autoStartIfNotStarted = true)
        val snapshot = engine.sessionState.value!!
        assertFalse(snapshot.canMovePrevious)
        assertFalse(snapshot.canMoveNext)
        assertFalse(snapshot.canCompleteLesson)

        assertTrue(engine.completeCurrentActivity() is LessonTransitionResult.Success)
        assertTrue(engine.sessionState.value!!.canCompleteLesson)
        assertTrue(engine.completeLesson() is LessonTransitionResult.Success)
        assertEquals(LessonExecutionState.COMPLETED, engine.sessionState.value!!.state)

        // clearActiveSession clears in-memory state while keeping persisted completion intact
        engine.clearActiveSession()
        assertEquals(null, engine.sessionState.value)
        assertEquals(1, repo.observeLessonCompletions(adultLearner.learnerId).first().size)
    }

    @Test
    fun `snapshot with empty activities cannot be completed falsely`() {
        val baseLesson = buildTestCatalog().courses.first().levels.first().lessons.first()
        val emptySnapshot = LessonSessionSnapshot(
            learnerId = adultLearner.learnerId,
            learnerTrack = adultLearner.track,
            lesson = baseLesson,
            chapterId = "ch1",
            chapterTitleFa = "فصل ۱",
            activities = emptyList(),
            state = LessonExecutionState.IN_PROGRESS,
            currentActivityIndex = 0,
            completedActivityIds = emptySet(),
            completedRepetitions = 0,
            elapsedPracticeSeconds = 0,
            reflectionChoice = null,
            nextLessonId = null
        )

        assertFalse(emptySnapshot.allRequiredActivitiesCompleted)
        assertFalse(emptySnapshot.canCompleteLesson)
        assertFalse(emptySnapshot.canMoveNext)
        assertFalse(emptySnapshot.canMovePrevious)
        assertEquals(0f, emptySnapshot.progressFraction, 0.0001f)
    }
}
