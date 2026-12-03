package com.example.santuracademy.practice

import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.LearningActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3-F Pure JVM Unit Test Suite:
 * - Practice Goals (creation, validation, criteria source separation, lesson & standalone factories)
 * - Practice Session Lifecycle (start, pause, resume, stop, retry, finish, duration, repetitions, 5 self-assessments)
 * - Lightweight Event Timeline (relative timestamps, categories, bounded size, strict non-merging)
 * - Truthful Practice Feedback Evaluator (all verifiable states, zero fabricated musical claims)
 * - Conservative Adaptive Recommendation Engine (deterministic rules, learner always in control)
 */
class Phase3FPracticeFeedbackLoopUnitTest {

    // -----------------------------------------------------------------------
    // 1. Practice Goal Tests
    // -----------------------------------------------------------------------

    @Test
    fun `practice goal factory produces stable lesson IDs child-adult differentiation and clear criterion sources`() {
        val adultGoal = PracticeGoalFactory.forLessonActivity(
            lessonId = "ch03_l01_meter_2_4",
            activityId = "act_guided_1",
            activityTitleFa = "اجرای میزان ۲/۴",
            activityInstructionFa = "با مترونوم آرام بنوازید.",
            activityType = LearningActivityType.GUIDED_PRACTICE,
            targetRepetitions = 4,
            recommendedDurationSeconds = 90,
            suggestedMeter = MetronomeMeter.TWO_FOUR,
            isChild = false
        )
        val childGoal = PracticeGoalFactory.forLessonActivity(
            lessonId = "ch03_l01_meter_2_4",
            activityId = "act_guided_1",
            activityTitleFa = "اجرای میزان ۲/۴",
            activityInstructionFa = "با مترونوم آرام بنواز.",
            activityType = LearningActivityType.GUIDED_PRACTICE,
            targetRepetitions = 3,
            recommendedDurationSeconds = 60,
            suggestedMeter = MetronomeMeter.TWO_FOUR,
            isChild = true
        )

        assertEquals("goal_lesson_ch03_l01_meter_2_4_act_guided_1", adultGoal.goalId)
        assertEquals(adultGoal.goalId, childGoal.goalId)
        assertEquals("ch03_l01_meter_2_4", adultGoal.lessonId)
        assertEquals(LearnerTrack.ADULT, adultGoal.learnerTrack)
        assertEquals(LearnerTrack.CHILD, childGoal.learnerTrack)
        assertEquals(PracticeGoalType.METRONOME_STEADY_TEMPO, adultGoal.goalType)
        assertTrue(adultGoal.criteria.hasLearnerConfirmedCriterion())
        assertTrue(adultGoal.criteria.hasMeasuredCriterion())
        assertNotEquals(adultGoal.resolvedTitleFa(false), childGoal.resolvedTitleFa(true))

        val presets = PracticeGoalFactory.standalonePresets(isChild = false)
        assertEquals(4, presets.size)
        val durationPreset = presets.first { it.goalType == PracticeGoalType.DURATION_TARGET }
        assertTrue(durationPreset.criteria.hasMeasuredCriterion())
        assertFalse(durationPreset.criteria.hasLearnerConfirmedCriterion())
        assertFalse(
            durationPreset.isGoalReached(
                confirmedRepetitions = 10,
                elapsedSeconds = 30,
                currentStepIndex = 2,
                totalSteps = 3,
                hasSelfAssessment = true,
                metronomeUsed = true,
                audioObserved = true
            )
        )
        assertTrue(
            durationPreset.isGoalReached(
                confirmedRepetitions = 0,
                elapsedSeconds = 120,
                currentStepIndex = 0,
                totalSteps = 3,
                hasSelfAssessment = false,
                metronomeUsed = false,
                audioObserved = false
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `practice goal rejects invalid target repetitions`() {
        PracticeGoal(
            goalId = "invalid_goal",
            goalType = PracticeGoalType.REPETITION_TARGET,
            titleFa = "هدف نامعتبر",
            instructionFa = "توضیح",
            targetRepetitions = 0,
            criteria = PracticeGoalCompletionCriteria(targetRepetitions = null)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `practice goal rejects out-of-range suggested metronome BPM`() {
        PracticeGoal(
            goalId = "invalid_bpm_goal",
            goalType = PracticeGoalType.METRONOME_STEADY_TEMPO,
            titleFa = "هدف مترونوم نامعتبر",
            instructionFa = "توضیح",
            suggestedMetronomeBpm = 240,
            criteria = PracticeGoalCompletionCriteria(targetRepetitions = 3)
        )
    }

    // -----------------------------------------------------------------------
    // 2. Practice Session Lifecycle & Retry Tests
    // -----------------------------------------------------------------------

    @Test
    fun `session controller handles start pause resume stop retry repetitions duration and all five self-assessments`() {
        var fakeMono = 1_000L
        var fakeWall = 1_700_000_000_000L
        val controller = PracticeSessionController(
            monotonicClockMs = { fakeMono },
            wallClockMs = { fakeWall }
        )
        controller.configure(
            exerciseTitleFa = "تمرین خرک ۳ زرد",
            exerciseInstructionFa = "آرام تمرین کنید",
            targetRepetitions = 2,
            recommendedDurationSeconds = 60
        )

        controller.start()
        assertEquals(PracticeSessionStatus.RUNNING, controller.uiState.value.status)
        assertNotNull(controller.uiState.value.sessionStartedAtEpochMs)

        fakeMono += 5_000L
        controller.syncElapsedFromClock()
        assertEquals(5, controller.uiState.value.elapsedSeconds)

        controller.pause()
        assertEquals(PracticeSessionStatus.PAUSED, controller.uiState.value.status)
        fakeMono += 10_000L // must not advance while paused
        controller.syncElapsedFromClock()
        assertEquals(5, controller.uiState.value.elapsedSeconds)

        controller.resume()
        assertEquals(PracticeSessionStatus.RUNNING, controller.uiState.value.status)
        fakeMono += 3_000L
        controller.stopSession()
        assertEquals(PracticeSessionStatus.PAUSED, controller.uiState.value.status)
        assertEquals(8, controller.uiState.value.elapsedSeconds)

        // All 5 self-assessment options are selectable
        PracticeSelfAssessment.entries.forEach { option ->
            controller.selectSelfAssessment(option)
            assertEquals(option, controller.uiState.value.selectedSelfAssessment)
        }
        assertEquals(5, PracticeSelfAssessment.entries.size)

        controller.incrementRepetition()
        controller.incrementRepetition()
        assertEquals(2, controller.uiState.value.completedRepetitions)
        assertTrue(controller.uiState.value.isGoalReached)

        fakeWall += 10_000L
        val finished = controller.finishIfNotSaved()
        assertNotNull(finished)
        assertEquals(PracticeSessionStatus.COMPLETED, finished!!.status)
        assertNotNull(finished.sessionEndedAtEpochMs)
        assertTrue(finished.sessionEndedAtEpochMs!! >= finished.sessionStartedAtEpochMs!!)

        // Duplicate finishIfNotSaved returns null
        assertEquals(null, controller.finishIfNotSaved())

        // Retry increments retryCount and resets counters & timeline cleanly
        controller.retrySession()
        val retried = controller.uiState.value
        assertEquals(1, retried.retryCount)
        assertEquals(0, retried.completedRepetitions)
        assertEquals(0, retried.elapsedSeconds)
        assertEquals(PracticeSessionStatus.NOT_STARTED, retried.status)
        assertFalse(retried.sessionSaved)
        assertEquals(1, retried.timelineEvents.size)
        assertEquals(PracticeTimelineEventType.SESSION_RETRIED, retried.timelineEvents.first().type)
    }

    // -----------------------------------------------------------------------
    // 3. Event Timeline & Strict Separation Tests
    // -----------------------------------------------------------------------

    @Test
    fun `timeline separates user confirmed repetitions from experimental audio events and enforces bounded cap`() {
        var fakeMono = 0L
        val controller = PracticeSessionController(monotonicClockMs = { fakeMono })
        controller.configure(
            exerciseTitleFa = "تمرین تفکیک رویدادها",
            exerciseInstructionFa = "توضیح",
            targetRepetitions = 3
        )

        controller.start()
        fakeMono += 1_000L
        controller.recordMetronomeEvent(isRunning = true, bpm = 60, meter = MetronomeMeter.SIX_EIGHT)
        fakeMono += 1_000L

        // Emit 5 experimental audio events -> MUST NOT touch completedRepetitions or reach goal!
        controller.recordAudioSessionObservation(
            isCapturing = true,
            captureStarted = true,
            usableSignal = true,
            newExperimentalEventsDelta = 5
        )
        assertEquals(0, controller.uiState.value.completedRepetitions)
        assertEquals(5, controller.uiState.value.audioSummary.experimentalCandidateEventCount)
        assertFalse("Experimental audio events must NEVER satisfy repetition goal", controller.uiState.value.isGoalReached)

        // Confirm 1 user repetition -> strictly separate counter
        fakeMono += 1_000L
        controller.incrementRepetition()
        assertEquals(1, controller.uiState.value.completedRepetitions)
        assertEquals(5, controller.uiState.value.audioSummary.experimentalCandidateEventCount)

        val events = controller.uiState.value.timelineEvents
        assertTrue(events.any { it.category == PracticeTimelineEventCategory.USER_CONFIRMED && it.type == PracticeTimelineEventType.USER_REPETITION_CONFIRMED })
        assertTrue(events.any { it.category == PracticeTimelineEventCategory.ESTIMATED_AUDIO && it.type == PracticeTimelineEventType.POSSIBLE_AUDIO_EVENT })
        assertTrue(events.any { it.category == PracticeTimelineEventCategory.METRONOME && it.type == PracticeTimelineEventType.METRONOME_STARTED })
        assertTrue(events.any { it.category == PracticeTimelineEventCategory.MEASURED_AUDIO && it.type == PracticeTimelineEventType.AUDIO_INPUT_STARTED })

        // Verify relative timestamps are monotonically non-decreasing
        for (i in 1 until events.size) {
            assertTrue(events[i].relativeTimestampMs >= events[i - 1].relativeTimestampMs)
        }

        // Stress test bounded timeline capacity (MAX_TIMELINE_EVENTS = 64)
        repeat(100) {
            fakeMono += 500L
            controller.recordAudioSessionObservation(
                isCapturing = true,
                newExperimentalEventsDelta = 1
            )
        }
        assertTrue(controller.uiState.value.timelineEvents.size <= PracticeSessionController.MAX_TIMELINE_EVENTS)
        assertEquals(1, controller.uiState.value.completedRepetitions)
        assertEquals(105, controller.uiState.value.audioSummary.experimentalCandidateEventCount)
    }

    // -----------------------------------------------------------------------
    // 4. Truthful Practice Feedback Evaluator Tests
    // -----------------------------------------------------------------------

    @Test
    fun `feedback evaluator reports honest silence noise clipping usable signal unreliable frequency experimental events and goal status`() {
        val baseRunning = PracticeSessionUiState(
            status = PracticeSessionStatus.RUNNING,
            targetRepetitions = 3,
            completedRepetitions = 1,
            recommendedDurationSeconds = 60,
            elapsedSeconds = 20
        )

        // Silence
        val silenceMsgs = PracticeFeedbackEvaluator.evaluate(
            practiceState = baseRunning,
            audioInput = PracticeAudioFeedbackInput(isCapturing = true, silenceDetected = true)
        )
        assertTrue(silenceMsgs.any { it.code == PracticeFeedbackCode.SILENCE_DETECTED })

        // Excessive noise
        val noiseMsgs = PracticeFeedbackEvaluator.evaluate(
            practiceState = baseRunning,
            audioInput = PracticeAudioFeedbackInput(isCapturing = true, excessiveNoiseDetected = true)
        )
        assertTrue(noiseMsgs.any { it.code == PracticeFeedbackCode.EXCESSIVE_NOISE && it.severity == PracticeFeedbackSeverity.WARNING })

        // Clipping
        val clipMsgs = PracticeFeedbackEvaluator.evaluate(
            practiceState = baseRunning,
            audioInput = PracticeAudioFeedbackInput(isCapturing = true, clippingDetected = true)
        )
        assertTrue(clipMsgs.any { it.code == PracticeFeedbackCode.CLIPPING_DETECTED && it.severity == PracticeFeedbackSeverity.WARNING })

        // Usable reliable frequency + experimental event
        val usableMsgs = PracticeFeedbackEvaluator.evaluate(
            practiceState = baseRunning,
            audioInput = PracticeAudioFeedbackInput(
                isCapturing = true,
                isFrequencyReliable = true,
                fundamentalFrequencyHz = 440.0,
                experimentalEventCount = 2
            )
        )
        assertTrue(usableMsgs.any { it.code == PracticeFeedbackCode.AUDIO_USABLE })
        val expMsg = usableMsgs.firstOrNull { it.code == PracticeFeedbackCode.POSSIBLE_AUDIO_EVENT }
        assertNotNull(expMsg)
        assertTrue(expMsg!!.isExperimentalEstimate)
        assertEquals(PracticeGoalCriterionSource.EXPERIMENTAL_AUDIO_ESTIMATE, expMsg.source)

        // Unreliable frequency
        val unreliableMsgs = PracticeFeedbackEvaluator.evaluate(
            practiceState = baseRunning,
            audioInput = PracticeAudioFeedbackInput(
                isCapturing = true,
                isFrequencyReliable = false,
                unreliabilityReason = AudioUnreliabilityReason.WEAK_FUNDAMENTAL
            )
        )
        assertTrue(unreliableMsgs.any { it.code == PracticeFeedbackCode.UNRELIABLE_FREQUENCY })

        // Goal reached without self-assessment -> prompts self-assessment honestly
        val goalReachedState = baseRunning.copy(
            completedRepetitions = 3,
            elapsedSeconds = 65,
            selectedSelfAssessment = null
        )
        val goalMsgs = PracticeFeedbackEvaluator.evaluate(goalReachedState)
        assertTrue(goalMsgs.any { it.code == PracticeFeedbackCode.GOAL_COMPLETED })
        assertTrue(goalMsgs.any { it.code == PracticeFeedbackCode.REPETITION_TARGET_REACHED })
        assertTrue(goalMsgs.any { it.code == PracticeFeedbackCode.TARGET_DURATION_REACHED })
        assertTrue(goalMsgs.any { it.code == PracticeFeedbackCode.SELF_ASSESSMENT_REQUIRED })
    }

    // -----------------------------------------------------------------------
    // 5. Conservative Adaptive Recommendation Engine Tests
    // -----------------------------------------------------------------------

    @Test
    fun `recommendation engine is deterministic conservative and keeps learner in control`() {
        // 1. WANT_TO_PRACTICE_AGAIN always suggests REPEAT_SAME_GOAL
        val repeatRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = true,
                confirmedRepetitions = 4,
                targetRepetitions = 4,
                durationSeconds = 90,
                metronomeUsed = true,
                metronomeBpm = 70,
                selfAssessment = PracticeSelfAssessment.WANT_TO_PRACTICE_AGAIN,
                retryCount = 0,
                hasNextUnlockedLesson = true,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.REPEAT_SAME_GOAL, repeatRec.action)
        assertTrue(repeatRec.learnerControlsChoice)

        // 2. TOO_HARD with metronome >= 50 BPM -> REDUCE_TEMPO by 10 BPM
        val slowerRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = false,
                confirmedRepetitions = 2,
                targetRepetitions = 4,
                durationSeconds = 60,
                metronomeUsed = true,
                metronomeBpm = 70,
                selfAssessment = PracticeSelfAssessment.TOO_HARD,
                retryCount = 0,
                hasNextUnlockedLesson = true,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.REDUCE_TEMPO, slowerRec.action)
        assertEquals(60, slowerRec.suggestedTempoBpm)

        // 3. TOO_HARD without metronome and >= 4 reps -> SHORTEN_EXERCISE
        val shortenRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = false,
                confirmedRepetitions = 1,
                targetRepetitions = 5,
                durationSeconds = 40,
                metronomeUsed = false,
                metronomeBpm = null,
                selfAssessment = PracticeSelfAssessment.TOO_HARD,
                retryCount = 0,
                hasNextUnlockedLesson = false,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.SHORTEN_EXERCISE, shortenRec.action)
        assertEquals(4, shortenRec.suggestedRepetitions)

        // 4. TOO_HARD without metronome and small reps -> RETURN_TO_GUIDED_STEP
        val guidedRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = false,
                confirmedRepetitions = 1,
                targetRepetitions = 2,
                durationSeconds = 40,
                metronomeUsed = false,
                metronomeBpm = null,
                selfAssessment = PracticeSelfAssessment.TOO_HARD,
                retryCount = 0,
                hasNextUnlockedLesson = false,
                isChildMode = true
            )
        )
        assertEquals(AdaptiveRecommendationAction.RETURN_TO_GUIDED_STEP, guidedRec.action)

        // 5. Goal not reached with low repetitions -> REPEAT_SAME_GOAL (never auto-advances)
        val lowRepsRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = false,
                confirmedRepetitions = 1,
                targetRepetitions = 4,
                durationSeconds = 35,
                metronomeUsed = false,
                metronomeBpm = null,
                selfAssessment = PracticeSelfAssessment.COMPLETED,
                retryCount = 0,
                hasNextUnlockedLesson = true,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.REPEAT_SAME_GOAL, lowRepsRec.action)

        // 6. Goal reached + TOO_EASY -> OPTIONAL_INCREASE_REPETITIONS (+1)
        val easyRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = true,
                confirmedRepetitions = 4,
                targetRepetitions = 4,
                durationSeconds = 70,
                metronomeUsed = false,
                metronomeBpm = null,
                selfAssessment = PracticeSelfAssessment.TOO_EASY,
                retryCount = 0,
                hasNextUnlockedLesson = true,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.OPTIONAL_INCREASE_REPETITIONS, easyRec.action)
        assertEquals(5, easyRec.suggestedRepetitions)

        // 7. Goal reached + COMPLETED + next lesson unlocked -> CONTINUE_NEXT_LESSON
        val nextLessonRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = true,
                confirmedRepetitions = 4,
                targetRepetitions = 4,
                durationSeconds = 80,
                metronomeUsed = true,
                metronomeBpm = 60,
                selfAssessment = PracticeSelfAssessment.COMPLETED,
                retryCount = 0,
                hasNextUnlockedLesson = true,
                isChildMode = false
            )
        )
        assertEquals(AdaptiveRecommendationAction.CONTINUE_NEXT_LESSON, nextLessonRec.action)

        // 8. Long session or >= 3 retries -> TAKE_SHORT_BREAK
        val breakRec = AdaptivePracticeRecommendationEngine.recommend(
            AdaptiveRecommendationInput(
                goalReached = false,
                confirmedRepetitions = 2,
                targetRepetitions = 4,
                durationSeconds = 320,
                metronomeUsed = false,
                metronomeBpm = null,
                selfAssessment = PracticeSelfAssessment.NEED_MORE_PRACTICE,
                retryCount = 3,
                hasNextUnlockedLesson = true,
                isChildMode = true
            )
        )
        assertEquals(AdaptiveRecommendationAction.TAKE_SHORT_BREAK, breakRec.action)
    }
}
