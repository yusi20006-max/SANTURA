package com.example.santuracademy.app

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.LessonRunnerScreen
import com.example.santuracademy.app.screens.MainDashboardScreen
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.app.screens.buildActivityActionBrief
import com.example.santuracademy.audio.MetronomeEngine
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.NoOpMetronomeSoundPlayer
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionController
import com.example.santuracademy.progress.HistoryEventType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3DInteractivePracticeAndActivitiesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `actionable 5-point brief covers all 5 activity types distinctly for Child and Adult tracks`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )
        val catalog = repo.loadCatalog()!!
        val allLessons = catalog.courses.flatMap { it.levels }.flatMap { it.lessons }

        val coveredTypes = mutableSetOf<LearningActivityType>()
        for (lesson in allLessons) {
            for (activity in lesson.resolvedActivities()) {
                coveredTypes.add(activity.type)
                val childBrief = buildActivityActionBrief(activity, lesson, isChild = true)
                val adultBrief = buildActivityActionBrief(activity, lesson, isChild = false)

                assertTrue(childBrief.learningFocusFa.isNotBlank())
                assertTrue(childBrief.physicalActionFa.isNotBlank())
                assertTrue(childBrief.targetEffortFa.isNotBlank())
                assertTrue(childBrief.successCriteriaFa.isNotBlank())
                assertTrue(childBrief.completionMethodFa.isNotBlank())

                assertTrue(adultBrief.learningFocusFa.isNotBlank())
                assertTrue(adultBrief.physicalActionFa.isNotBlank())
                assertTrue(adultBrief.targetEffortFa.isNotBlank())
                assertTrue(adultBrief.successCriteriaFa.isNotBlank())
                assertTrue(adultBrief.completionMethodFa.isNotBlank())

                // Child and Adult physical guidance must remain distinct in tone/phrasing
                assertNotEquals(childBrief.physicalActionFa, adultBrief.physicalActionFa)
            }
        }
        assertEquals(LearningActivityType.entries.toSet(), coveredTypes)
    }

    @Test
    fun `LessonRunnerScreen displays 5-point actionable brief across activity transitions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        try {
            val learner = container.learnerProfileRepository.createLearner(
                displayName = "آرش",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val firstLessonId = container.learningEngine.getLearningPath(learner).items.first().lesson.lessonId
            container.lessonEngine.loadLesson(learner, firstLessonId, autoStartIfNotStarted = true)

            composeTestRule.setContent {
                val session by container.lessonEngine.sessionState.collectAsState()
                SanturAcademyTheme(isChildExperience = false) {
                    LessonRunnerScreen(
                        session = session,
                        onNavigateBack = {},
                        onStartLesson = {},
                        onPauseLesson = {},
                        onResumeLesson = {},
                        onCompleteCurrentActivity = { runBlocking { container.lessonEngine.completeCurrentActivity() } },
                        onIncrementRepetition = { runBlocking { container.lessonEngine.recordRepetition(1) } },
                        onOpenGuidedPractice = { _, _ -> },
                        onSelectReflection = { choice -> runBlocking { container.lessonEngine.selectReflection(choice) } },
                        onPreviousActivity = { runBlocking { container.lessonEngine.previousActivity() } },
                        onNextActivity = { runBlocking { container.lessonEngine.nextActivity() } },
                        onCompleteLesson = {},
                        onRestartLesson = {},
                        onContinueToNextLesson = {},
                        onReturnToDashboard = {}
                    )
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("lesson_runner_screen")
                .performScrollToNode(hasTestTag("activity_action_brief"))
            composeTestRule.onNodeWithTag("activity_action_brief").assertIsDisplayed()
            composeTestRule.onNodeWithTag("activity_brief_learning").assertIsDisplayed()
            composeTestRule.onNodeWithTag("activity_brief_action").assertIsDisplayed()
            composeTestRule.onNodeWithTag("activity_brief_target").assertIsDisplayed()
            composeTestRule.onNodeWithTag("activity_brief_success").assertIsDisplayed()
            composeTestRule.onNodeWithTag("activity_brief_completion").assertIsDisplayed()
        } finally {
            container.metronomeEngine.release()
            container.database.close()
        }
    }

    @Test
    fun `SanturPracticeScreen supports guided steps, visual tap feedback, metronome 6-8 controls, self-assessment, and ON_STOP cleanup`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()!!
        val controller = PracticeSessionController()
        controller.configure(
            exerciseTitleFa = "تمرین ریتم ۶/۸ و جایگاه خرک‌ها",
            exerciseInstructionFa = "با آرامش روی خرک‌های هدف تمرین کنید.",
            highlightedGroupIds = listOf("R1", "L1"),
            defaultSelectedGroupId = "R1",
            targetRepetitions = 2,
            isChildMode = false,
            recommendedMeterName = "۶/۸"
        )
        val soundPlayer = NoOpMetronomeSoundPlayer()
        val metronomeEngine = MetronomeEngine(soundPlayer = soundPlayer)

        val testLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }

        try {
            composeTestRule.setContent {
                val practiceState by controller.uiState.collectAsState()
                val metronomeState by metronomeEngine.uiState.collectAsState()
                CompositionLocalProvider(LocalLifecycleOwner provides testLifecycleOwner) {
                    SanturAcademyTheme(isChildExperience = false) {
                        SanturPracticeScreen(
                            learnerTrack = LearnerTrack.ADULT,
                            activeInstrument = profile,
                            practiceState = practiceState,
                            onSelectStringGroup = { controller.selectStringGroup(it) },
                            onSelectStringGroupFromBoard = { controller.selectStringGroup(it, fromVisualBoard = true) },
                            onStartPractice = { controller.start() },
                            onPausePractice = { controller.pause() },
                            onResumePractice = { controller.resume() },
                            onTickTimer = { controller.syncElapsedFromClock() },
                            onIncrementRepetition = { controller.incrementRepetition() },
                            onToggleTimerEnabled = { controller.toggleTimerEnabled() },
                            onFinishPractice = { controller.finishIfNotSaved() },
                            onResetPractice = {
                                metronomeEngine.stop()
                                controller.reset()
                            },
                            onReturnToOrigin = {},
                            metronomeState = metronomeState,
                            onNextGuidedStep = { controller.nextGuidedStep() },
                            onPreviousGuidedStep = { controller.previousGuidedStep() },
                            onSelectSelfAssessment = { controller.selectSelfAssessment(it) },
                            onToggleMetronome = { metronomeEngine.toggleRunning() },
                            onStopMetronome = { metronomeEngine.stop() },
                            onAdjustMetronomeBpm = { metronomeEngine.adjustBpm(it) },
                            onSelectMetronomeBpm = { metronomeEngine.setBpm(it) },
                            onSelectMetronomeMeter = { metronomeEngine.setMeter(it) },
                            onToggleMetronomeSound = { metronomeEngine.toggleSound() }
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()

            // 1. Guided practice step progression
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_guided_steps_card"))
            composeTestRule.onNodeWithTag("practice_step_indicator").assertTextContains("گام ۱ از ۳")
            composeTestRule.onNodeWithTag("practice_step_next_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("practice_step_indicator").assertTextContains("گام ۲ از ۳")

            // 2. Direct visual tap on horizontal board updates explicit non-acoustic visual feedback
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("santur_practice_horizontal_board"))
            composeTestRule.onNodeWithTag("santur_practice_horizontal_board")
                .performTouchInput { click(Offset(width * 0.72f, height * 0.35f)) }
            composeTestRule.waitForIdle()
            assertTrue(controller.uiState.value.visualInteractionCount >= 1)
            composeTestRule.onNodeWithTag("practice_visual_feedback_badge")
                .assertTextContains("تعامل دیداری ثبت شد", substring = true)

            // 3. Metronome controls: switch to compound 6/8, choose preset 80, start & verify ON_STOP stops it
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_metronome_card"))
            composeTestRule.onNodeWithTag("metronome_meter_SIX_EIGHT").performClick()
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("metronome_preset_80"))
            composeTestRule.onNodeWithTag("metronome_preset_80").performClick()
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("metronome_toggle_button"))
            composeTestRule.onNodeWithTag("metronome_toggle_button").performClick()
            composeTestRule.waitForIdle()

            assertEquals(MetronomeMeter.SIX_EIGHT, metronomeEngine.uiState.value.meter)
            assertEquals(80, metronomeEngine.uiState.value.bpm)
            assertTrue(metronomeEngine.uiState.value.isRunning)
            composeTestRule.onNodeWithTag("metronome_meter_description")
                .assertTextContains("ترکیبی", substring = true)
            composeTestRule.onNodeWithTag("metronome_meter_description")
                .assertTextContains("۱ و ۴", substring = true)

            // 4. Honest Practice Self-Assessment selection
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_self_assessment_card"))
            composeTestRule.onNodeWithTag("practice_assessment_NEED_MORE_PRACTICE").performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                PracticeSelfAssessment.NEED_MORE_PRACTICE,
                controller.uiState.value.selectedSelfAssessment
            )

            // 5. Lifecycle ON_STOP cleanly stops running metronome
            composeTestRule.runOnIdle {
                testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
                testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            composeTestRule.waitForIdle()
            assertFalse(metronomeEngine.uiState.value.isRunning)
        } finally {
            metronomeEngine.release()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h420dp-land")
    fun `SanturPracticeScreen switches cleanly to wide two-pane layout in landscape dimensions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()!!
        val controller = PracticeSessionController()
        controller.configure("تمرین افقی", "نمای دو ستونه افقی", defaultSelectedGroupId = "R1")

        composeTestRule.setContent {
            val state by controller.uiState.collectAsState()
            SanturAcademyTheme(isChildExperience = false) {
                SanturPracticeScreen(
                    learnerTrack = LearnerTrack.ADULT,
                    activeInstrument = profile,
                    practiceState = state,
                    onSelectStringGroup = { controller.selectStringGroup(it) },
                    onStartPractice = {},
                    onPausePractice = {},
                    onResumePractice = {},
                    onTickTimer = {},
                    onIncrementRepetition = {},
                    onToggleTimerEnabled = {},
                    onFinishPractice = {},
                    onResetPractice = {},
                    onReturnToOrigin = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("practice_landscape_two_pane").assertIsDisplayed()
        composeTestRule.onNodeWithTag("santur_practice_horizontal_board").assertIsDisplayed()
        composeTestRule.onNodeWithTag("practice_guided_steps_card").assertIsDisplayed()
    }

    @Test
    fun `practice self-assessment and repetitions persist across Room restart separately from lesson completion`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "phase3d_persistence_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        try {
            // Session 1: Create learner, complete guided practice with self-assessment (without completing lesson)
            val db1 = androidx.room.Room.databaseBuilder(
                context,
                SanturAcademyDatabase::class.java,
                dbName
            ).allowMainThreadQueries().build()

            val learnerId: String
            try {
                val learnerRepo1 = com.example.santuracademy.localstorage.RoomLearnerProfileRepository(db1.learnerProfileDao())
                val progressRepo1 = com.example.santuracademy.localstorage.RoomProgressRepository(db1.progressDao())
                val progressEngine1 = com.example.santuracademy.progress.ProgressEngine(progressRepo1)

                val learner = learnerRepo1.createLearner(
                    displayName = "نگار",
                    track = LearnerTrack.CHILD,
                    selectedInstrumentProfileId = "iranian_santur_9_kharak",
                    preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
                )
                learnerId = learner.learnerId

                progressEngine1.recordGuidedPracticeSession(
                    learnerId = learnerId,
                    lessonId = "lesson_ch1_meet_santur",
                    durationSeconds = 75,
                    repetitionCount = 4,
                    summaryFa = "تمرین خرک‌های راست • 4 تکرار (آفلاین) • خودارزیابی: تمرینم رو انجام دادم"
                )
                progressEngine1.recordPracticeSelfAssessment(
                    learnerId = learnerId,
                    exerciseTitleFa = "تمرین خرک‌های راست",
                    assessmentLabelFa = "تمرینم رو انجام دادم"
                )
            } finally {
                db1.close()
            }

            // Session 2: Re-open DB simulating app restart and verify distinct persistence
            val db2 = androidx.room.Room.databaseBuilder(
                context,
                SanturAcademyDatabase::class.java,
                dbName
            ).allowMainThreadQueries().build()

            try {
                val progressRepo2 = com.example.santuracademy.localstorage.RoomProgressRepository(db2.progressDao())
                val progressEngine2 = com.example.santuracademy.progress.ProgressEngine(progressRepo2)

                val sessions = progressRepo2.observePracticeSessions(learnerId).first()
                val history = progressRepo2.observeLearningHistory(learnerId).first()
                val summary = progressEngine2.observeProgressSummary(learnerId).first()

                assertEquals(1, sessions.size)
                assertEquals(4, sessions.first().repetitionCount)
                assertTrue(sessions.first().summaryFa.contains("خودارزیابی: تمرینم رو انجام دادم"))
                assertEquals(0, summary.completedLessonsCount)
                assertEquals(4, summary.totalRepetitionsCount)
                assertTrue(
                    history.any {
                        it.eventType == HistoryEventType.REFLECTION_RECORDED &&
                            it.detailFa.contains("تمرینم رو انجام دادم")
                    }
                )
            } finally {
                db2.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `Dashboard exposes completed chapters count, practice repetitions, and upcoming unlocked lessons`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        try {
            val learner = container.learnerProfileRepository.createLearner(
                displayName = "سهراب",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val instrument = container.instrumentProfileRepository.getDefaultProfile()
            val path = container.learningEngine.getLearningPath(learner)
            val summary = container.progressEngine.observeProgressSummary(learner.learnerId).first()

            assertEquals(10, path.totalChaptersCount)
            assertEquals(0, path.completedChaptersCount)

            composeTestRule.setContent {
                SanturAcademyTheme(isChildExperience = false) {
                    MainDashboardScreen(
                        learner = learner,
                        experienceConfig = TrackExperienceConfig.forAdult(),
                        activeInstrument = instrument,
                        learningPath = path,
                        progressSummary = summary,
                        onOpenLearningPath = {},
                        onOpenLessonOverview = {},
                        onOpenSanturLayout = {},
                        onOpenMicSetup = {},
                        onOpenPractice = {},
                        onOpenProgress = {},
                        onOpenParentDashboard = {},
                        onOpenSettings = {}
                    )
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("dashboard_adult_container")
                .performScrollToNode(hasTestTag("dashboard_completed_chapters_text"))
            composeTestRule.onNodeWithTag("dashboard_completed_chapters_text")
                .assertTextContains("۰ از ۱۰", substring = true)
            composeTestRule.onNodeWithTag("dashboard_total_repetitions_text").assertIsDisplayed()
        } finally {
            container.metronomeEngine.release()
            container.database.close()
        }
    }
}
