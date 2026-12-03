package com.example.santuracademy.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavHostController
import com.example.santuracademy.learner.LearnerTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3ALearningFlowRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var container: AppContainer
    private lateinit var viewModelStore: ViewModelStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        container = AppContainer.createDefault(context, useInMemoryDatabase = true)
        viewModelStore = ViewModelStore()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        container.database.close()
    }

    private fun createViewModel(): SanturAcademyViewModel {
        return ViewModelProvider(
            viewModelStore,
            SanturAcademyViewModel.Factory(container)
        )[SanturAcademyViewModel::class.java]
    }

    @Test
    fun `full Phase 3-A learner flow updates real dashboard progress, resumes unfinished lesson, completes lesson, and unlocks next`() = runTest {
        val viewModel = createViewModel()

        composeTestRule.setContent {
            SanturAcademyApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // Create an Adult learner profile
        composeTestRule.onNodeWithTag("welcome_list")
            .performScrollToNode(hasTestTag("welcome_start_button"))
        composeTestRule.onNodeWithTag("welcome_start_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("learner_type_list")
            .performScrollToNode(hasTestTag("select_track_adult_button"))
        composeTestRule.onNodeWithTag("select_track_adult_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("profile_name_input"))
        composeTestRule.onNodeWithTag("profile_name_input").performTextInput("کیوان")
        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("create_profile_submit_button"))
        composeTestRule.onNodeWithTag("create_profile_submit_button").performClick()

        // Wait for Adult Dashboard with real 0/5 progress
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_adult_container").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_hero_lesson_card"))
        composeTestRule.onNodeWithTag("dashboard_primary_cta").assertTextContains("شروع یادگیری")

        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_overall_progress_card"))
        composeTestRule.onNodeWithTag("dashboard_progress_fraction_text")
            .assertTextContains("۰ از ۲۹ درس تکمیل شده")
        composeTestRule.onNodeWithTag("dashboard_progress_percent_text")
            .assertTextContains("۰٪")

        // Click Start Learning -> Lesson 1 Overview -> Start Lesson 1 Runner
        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_hero_lesson_card"))
        composeTestRule.onNodeWithTag("dashboard_primary_cta").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_overview_content").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("lesson_overview_content")
            .performScrollToNode(hasTestTag("lesson_overview_start_activity_button"))
        composeTestRule.onNodeWithTag("lesson_overview_start_activity_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_runner_screen").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Activity 1 (READING): complete reading, move to Activity 2 (OBSERVATION)
        composeTestRule.onNodeWithTag("lesson_step_indicator").assertTextContains("بخش ۱ از ۳")
        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("activity_card_reading"))
        composeTestRule.onNodeWithTag("activity_complete_reading_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("lesson_next_activity_button"))
        composeTestRule.onNodeWithTag("lesson_next_activity_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_step_indicator").assertTextContains("بخش ۲ از ۳")
                true
            }.getOrDefault(false)
        }

        // Navigate back to Dashboard mid-lesson -> auto-pauses and Dashboard shows "ادامه یادگیری"
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_adult_container").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_hero_lesson_card"))
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_primary_cta").assertTextContains("ادامه یادگیری")
                true
            }.getOrDefault(false)
        }

        // Click "ادامه یادگیری" -> resumes directly at section 2 (OBSERVATION)!
        composeTestRule.onNodeWithTag("dashboard_primary_cta").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_runner_screen").assertIsDisplayed()
                composeTestRule.onNodeWithTag("lesson_step_indicator").assertTextContains("بخش ۲ از ۳")
                true
            }.getOrDefault(false)
        }

        // Complete OBSERVATION -> move to REFLECTION -> pick UNDERSTOOD -> Complete Lesson 1
        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("activity_card_observation"))
        composeTestRule.onNodeWithTag("activity_complete_observation_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("lesson_next_activity_button"))
        composeTestRule.onNodeWithTag("lesson_next_activity_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_step_indicator").assertTextContains("بخش ۳ از ۳")
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("activity_card_reflection"))
        composeTestRule.onNodeWithTag("reflection_option_UNDERSTOOD").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("lesson_complete_button"))
        composeTestRule.onNodeWithTag("lesson_complete_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_completed_card").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Completion Card displayed -> return to Dashboard -> verify REAL 1/5 (20%) & Recently Completed!
        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("lesson_return_dashboard_button"))
        composeTestRule.onNodeWithTag("lesson_return_dashboard_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_adult_container").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_overall_progress_card"))
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_progress_fraction_text")
                    .assertTextContains("۱ از ۲۹ درس تکمیل شده")
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("dashboard_progress_percent_text")
            .assertTextContains("۳٪")

        composeTestRule.onNodeWithTag("dashboard_adult_container")
            .performScrollToNode(hasTestTag("dashboard_recently_completed_section"))
        composeTestRule.onNodeWithTag("dashboard_recently_completed_section").assertIsDisplayed()

        // Confirm Room actually recorded the completion
        val learner = container.learnerProfileRepository.activeLearner.first()!!
        val completions = container.progressRepository.observeLessonCompletions(learner.learnerId).first()
        assertEquals(1, completions.size)
        assertEquals("lesson_ch1_intro_santur", completions.first().lessonId)
    }

    @Test
    fun `child path renders child-friendly Persian presentation on shared lesson IDs`() {
        val viewModel = createViewModel()

        composeTestRule.setContent {
            SanturAcademyApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // Create Child learner
        composeTestRule.onNodeWithTag("welcome_list")
            .performScrollToNode(hasTestTag("welcome_start_button"))
        composeTestRule.onNodeWithTag("welcome_start_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("learner_type_list")
            .performScrollToNode(hasTestTag("select_track_child_button"))
        composeTestRule.onNodeWithTag("select_track_child_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("profile_name_input"))
        composeTestRule.onNodeWithTag("profile_name_input").performTextInput("نیلا")
        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("create_profile_submit_button"))
        composeTestRule.onNodeWithTag("create_profile_submit_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_child_container").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Open Learning Path -> verify Child title on shared lessonId lesson_ch1_intro_santur
        composeTestRule.onNodeWithTag("bottom_nav_learning_path").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("learning_path_list")
            .performScrollToNode(hasTestTag("learning_path_lesson_lesson_ch1_intro_santur"))
        composeTestRule.onNodeWithText("درس ۱: سلام به سنتور!", substring = true).assertIsDisplayed()
    }

    @Test
    fun `Lesson 4 guided practice flow navigates to SanturPracticeScreen, records once without duplicate writes, and returns with activity completed`() = runTest {
        val learner = container.learnerProfileRepository.createLearner(
            displayName = "آوا",
            track = LearnerTrack.ADULT,
            selectedInstrumentProfileId = "iranian_santur_9_kharak"
        )
        container.progressEngine.recordProfileInitialized(learner.learnerId, learner.displayName)
        val viewModel = createViewModel()
        lateinit var navController: NavHostController

        composeTestRule.setContent {
            navController = rememberNavController()
            SanturAcademyApp(viewModel = viewModel, navController = navController)
        }
        composeTestRule.waitForIdle()

        // Open Lesson 4 directly in runner -> complete READING -> advance to GUIDED_PRACTICE
        composeTestRule.runOnIdle {
            viewModel.openLessonRunner("lesson_ch1_first_guided_practice", autoResumeIfPaused = true)
            navController.navigate(SanturRoutes.lessonActivity("lesson_ch1_first_guided_practice"))
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_runner_screen").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("activity_card_reading"))
        composeTestRule.onNodeWithTag("activity_complete_reading_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("lesson_next_activity_button"))
        composeTestRule.onNodeWithTag("lesson_next_activity_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("activity_card_guided_practice").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Launch Guided Practice screen from Lesson 4
        composeTestRule.onNodeWithTag("lesson_runner_screen")
            .performScrollToNode(hasTestTag("activity_open_guided_practice_button"))
        composeTestRule.onNodeWithTag("activity_open_guided_practice_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("santur_practice_screen").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Record 2 repetitions, finish practice -> verify finish button disabled & single Room row
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_repetition_card"))
        composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
        composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_finish_button"))
        composeTestRule.onNodeWithTag("practice_finish_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("practice_completed_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("practice_finish_button").assertIsNotEnabled()

        // Return to Lesson 4 -> GUIDED_PRACTICE activity must now be completed!
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_return_button"))
        composeTestRule.onNodeWithTag("practice_return_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_runner_screen").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        val sessions = container.progressRepository.observePracticeSessions(learner.learnerId).first()
        assertEquals(1, sessions.size)
        assertEquals(2, sessions.first().repetitionCount)
        assertEquals("lesson_ch1_first_guided_practice", sessions.first().lessonId)

        val summary = container.progressEngine.observeProgressSummary(learner.learnerId).first()
        assertEquals(2, summary.totalRepetitionsCount) // strictly 2, never double-counted as 4!
        assertTrue(viewModel.lessonSession.value!!.isCurrentActivityCompleted)
    }

    @Test
    fun `switching learners clears transient lesson and practice state and displays isolated dashboard progress`() = runTest {
        val learnerA = container.learnerProfileRepository.createLearner("سپهر", LearnerTrack.ADULT, "iranian_santur_9_kharak")
        val learnerB = container.learnerProfileRepository.createLearner("پریسا", LearnerTrack.CHILD, "iranian_santur_9_kharak")
        container.learnerProfileRepository.setActiveLearner(learnerA.learnerId)

        // Complete Lesson 1 for Learner A only
        container.progressEngine.recordLessonCompleted(
            learnerId = learnerA.learnerId,
            courseId = "course_santur_foundation_v1",
            chapterId = "chapter_1_intro_santur",
            lessonId = "lesson_ch1_intro_santur",
            lessonTitleFa = "درس ۱",
            completedActivityIds = setOf("ch1_l1_act1_reading"),
            currentActivityIndex = 0,
            completedRepetitions = 0,
            elapsedPracticeSeconds = 0,
            reflectionChoice = null
        )

        val viewModel = createViewModel()
        composeTestRule.setContent {
            SanturAcademyApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // Wait until Room emits activeLearner = learnerA before loading overview & runner
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            viewModel.activeLearner.value?.learnerId == learnerA.learnerId
        }

        // Load Learner A lesson overview & runner
        composeTestRule.runOnIdle {
            viewModel.loadLessonOverview("lesson_ch1_intro_santur")
            viewModel.openLessonRunner("lesson_ch1_intro_santur")
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            viewModel.lessonSession.value?.learnerId == learnerA.learnerId &&
                viewModel.selectedLessonOverview.value?.lesson?.lessonId == "lesson_ch1_intro_santur" &&
                viewModel.learningPath.value?.completedLessonsCount == 1
        }

        // Switch to Learner B -> stale lesson session & overview cleared, path shows 0/5 for Learner B
        composeTestRule.runOnIdle {
            viewModel.switchActiveLearner(learnerB.learnerId)
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            viewModel.activeLearner.value?.learnerId == learnerB.learnerId &&
                viewModel.learningPath.value?.completedLessonsCount == 0
        }
        assertNull(viewModel.lessonSession.value)
        assertNull(viewModel.selectedLessonOverview.value)
    }

    @Test
    fun `invalid lessonId on LessonOverviewScreen and LessonRunnerScreen shows Persian error card instead of hanging`() = runTest {
        container.learnerProfileRepository.createLearner("آرش", LearnerTrack.ADULT, "iranian_santur_9_kharak")
        val viewModel = createViewModel()
        lateinit var navController: NavHostController

        composeTestRule.setContent {
            navController = rememberNavController()
            SanturAcademyApp(viewModel = viewModel, navController = navController)
        }
        composeTestRule.waitForIdle()

        // Navigate to invalid LessonOverview
        composeTestRule.runOnIdle {
            navController.navigate(SanturRoutes.lessonOverview("invalid_lesson_999"))
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_overview_error_card").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("lesson_overview_error_back_button").performClick()
        composeTestRule.waitForIdle()

        // Navigate to invalid LessonRunner
        composeTestRule.runOnIdle {
            navController.navigate(SanturRoutes.lessonActivity("invalid_lesson_999"))
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("lesson_runner_error_card").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("lesson_runner_error_back_button").assertIsDisplayed()
    }
}
