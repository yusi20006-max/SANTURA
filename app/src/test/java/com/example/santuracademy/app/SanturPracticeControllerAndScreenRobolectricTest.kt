package com.example.santuracademy.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.practice.PracticeSessionController
import com.example.santuracademy.practice.PracticeSessionStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SanturPracticeControllerAndScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `practice controller handles timer start, pause, resume, repetitions, and completion without microphone`() {
        val controller = PracticeSessionController()
        controller.configure(
            exerciseTitleFa = "تمرین جایگاه خرک‌ها",
            exerciseInstructionFa = "۳ بار آرام تمرین کنید",
            highlightedGroupIds = listOf("R1", "L1"),
            defaultSelectedGroupId = "R1",
            targetRepetitions = 3,
            recommendedDurationSeconds = 90
        )

        assertFalse(controller.uiState.value.microphoneRequired)
        assertEquals(PracticeSessionStatus.NOT_STARTED, controller.uiState.value.status)
        assertEquals("R1", controller.uiState.value.selectedGroupId)

        controller.selectStringGroup("L1")
        assertEquals("L1", controller.uiState.value.selectedGroupId)

        // Start & tick
        controller.start()
        assertEquals(PracticeSessionStatus.RUNNING, controller.uiState.value.status)
        controller.tickOneSecond()
        controller.tickOneSecond()
        assertEquals(2, controller.uiState.value.elapsedSeconds)

        // Pause freezes timer
        controller.pause()
        assertEquals(PracticeSessionStatus.PAUSED, controller.uiState.value.status)
        controller.tickOneSecond()
        assertEquals(2, controller.uiState.value.elapsedSeconds)

        // Resume continues timer
        controller.resume()
        controller.tickOneSecond()
        assertEquals(3, controller.uiState.value.elapsedSeconds)

        // Repetition tracking
        controller.incrementRepetition()
        controller.incrementRepetition()
        assertFalse(controller.uiState.value.targetReached)
        controller.incrementRepetition()
        assertTrue(controller.uiState.value.targetReached)
        assertEquals(3, controller.uiState.value.completedRepetitions)

        // Finish
        val finished = controller.finish()
        assertEquals(PracticeSessionStatus.COMPLETED, finished.status)
        assertTrue(finished.sessionSaved)
    }

    @Test
    fun `SanturPracticeScreen renders horizontal board from InstrumentProfile and records repetitions with zero mic permission`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentRepo = AssetInstrumentProfileRepository(context)
        val profile = instrumentRepo.getDefaultProfile()!!

        val controller = PracticeSessionController()
        controller.configure(
            exerciseTitleFa = "نخستین تمرین هدایت‌شده",
            exerciseInstructionFa = "جایگاه‌های R1 و L1 را انتخاب کنید.",
            linkedLessonId = "lesson_ch1_first_guided_practice",
            highlightedGroupIds = listOf("R1", "L1"),
            defaultSelectedGroupId = "R1",
            targetRepetitions = 2
        )

        var finishCount = 0
        var returnCount = 0

        composeTestRule.setContent {
            val state by controller.uiState.collectAsState()
            SanturAcademyTheme(isChildExperience = false) {
                SanturPracticeScreen(
                    learnerTrack = LearnerTrack.ADULT,
                    activeInstrument = profile,
                    practiceState = state,
                    onSelectStringGroup = { controller.selectStringGroup(it) },
                    onStartPractice = { controller.start() },
                    onPausePractice = { controller.pause() },
                    onResumePractice = { controller.resume() },
                    onTickTimer = { controller.tickOneSecond() },
                    onIncrementRepetition = { controller.incrementRepetition() },
                    onToggleTimerEnabled = { controller.toggleTimerEnabled() },
                    onFinishPractice = {
                        controller.finish()
                        finishCount++
                    },
                    onResetPractice = { controller.reset() },
                    onReturnToOrigin = { returnCount++ }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("santur_practice_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("practice_no_mic_notice").assertIsDisplayed()

        // Horizontal board & group selection
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("santur_practice_horizontal_board"))
        composeTestRule.onNodeWithTag("santur_practice_horizontal_board").assertIsDisplayed()

        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_string_group_selector"))
        composeTestRule.onNodeWithTag("practice_string_group_selector")
            .performScrollToNode(hasTestTag("practice_group_chip_R2"))
        composeTestRule.onNodeWithTag("practice_group_chip_R2").performClick()
        composeTestRule.waitForIdle()
        assertEquals("R2", controller.uiState.value.selectedGroupId)

        // Increment repetitions
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_repetition_card"))
        composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
        composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("practice_repetition_count_text")
            .assertTextContains("۲ از ۲ تکرار")

        // Finish practice & return to lesson
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_finish_button"))
        composeTestRule.onNodeWithTag("practice_finish_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, finishCount)
        composeTestRule.onNodeWithTag("practice_completed_banner").assertIsDisplayed()

        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_return_button"))
        composeTestRule.onNodeWithTag("practice_return_button").performClick()
        assertEquals(1, returnCount)
    }

    @Test
    fun `monotonic clock tracks drift-free elapsed duration across start, pause, resume, timer toggle, and clean restart`() {
        var fakeMonotonicMs = 10_000L
        val controller = PracticeSessionController(monotonicClockMs = { fakeMonotonicMs })
        controller.configure(
            exerciseTitleFa = "تمرین زمان‌دار",
            exerciseInstructionFa = "توضیح",
            targetRepetitions = 2
        )

        controller.start()
        fakeMonotonicMs += 3_400L
        controller.syncElapsedFromClock()
        assertEquals(3, controller.uiState.value.elapsedSeconds)

        // Pause freezes clock even as monotonic time advances by 60 seconds
        controller.pause()
        fakeMonotonicMs += 60_000L
        controller.syncElapsedFromClock()
        assertEquals(3, controller.uiState.value.elapsedSeconds)

        // Resume preserves the prior 400ms fractional remainder + new 2_700ms = 6_100ms -> 6s (zero drift!)
        controller.resume()
        fakeMonotonicMs += 2_700L
        controller.syncElapsedFromClock()
        assertEquals(6, controller.uiState.value.elapsedSeconds)

        // Disable timer mid-run pauses elapsed accumulation
        controller.toggleTimerEnabled()
        assertFalse(controller.uiState.value.timerEnabled)
        fakeMonotonicMs += 15_000L
        controller.syncElapsedFromClock()
        assertEquals(6, controller.uiState.value.elapsedSeconds)

        // Finish is strictly idempotent via finishIfNotSaved and blocks post-completion repetition increments
        val firstSave = controller.finishIfNotSaved()
        assertNotNull(firstSave)
        assertEquals(6, firstSave!!.elapsedSeconds)
        assertNull(controller.finishIfNotSaved())

        controller.incrementRepetition()
        assertEquals(0, controller.uiState.value.completedRepetitions)

        // Starting again after COMPLETED resets to a fresh clean session
        controller.start()
        assertEquals(PracticeSessionStatus.RUNNING, controller.uiState.value.status)
        assertFalse(controller.uiState.value.sessionSaved)
        assertEquals(0, controller.uiState.value.elapsedSeconds)
        assertEquals(0, controller.uiState.value.completedRepetitions)
    }

    @Test
    fun `SanturPracticeScreen supports side filtering, direct touch selection on Santur canvas, and disables duplicate finish`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()!!
        val controller = PracticeSessionController()
        controller.configure(
            exerciseTitleFa = "تمرین لمسی سنتور",
            exerciseInstructionFa = "مستقیم روی خرک‌ها لمس کنید",
            defaultSelectedGroupId = "R1",
            targetRepetitions = 1
        )

        var saveCalls = 0
        composeTestRule.setContent {
            val state by controller.uiState.collectAsState()
            SanturAcademyTheme(isChildExperience = false) {
                SanturPracticeScreen(
                    learnerTrack = LearnerTrack.ADULT,
                    activeInstrument = profile,
                    practiceState = state,
                    onSelectStringGroup = { controller.selectStringGroup(it) },
                    onStartPractice = { controller.start() },
                    onPausePractice = { controller.pause() },
                    onResumePractice = { controller.resume() },
                    onTickTimer = { controller.syncElapsedFromClock() },
                    onIncrementRepetition = { controller.incrementRepetition() },
                    onToggleTimerEnabled = { controller.toggleTimerEnabled() },
                    onFinishPractice = {
                        if (controller.finishIfNotSaved() != null) saveCalls++
                    },
                    onResetPractice = { controller.reset() },
                    onReturnToOrigin = {}
                )
            }
        }

        // Direct tap near the top-left of the horizontal Santur board selects a string group dynamically
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("santur_practice_horizontal_board"))
        composeTestRule.onNodeWithTag("santur_practice_horizontal_board")
            .performTouchInput { click(Offset(width * 0.30f, height * 0.25f)) }
        composeTestRule.waitForIdle()
        assertNotNull(controller.uiState.value.selectedGroupId)

        // Filter to LEFT_SEFID -> L1 chip is selectable
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_filter_left"))
        composeTestRule.onNodeWithTag("practice_filter_left").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("practice_string_group_selector")
            .performScrollToNode(hasTestTag("practice_group_chip_L1"))
        composeTestRule.onNodeWithTag("practice_group_chip_L1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("L1", controller.uiState.value.selectedGroupId)

        // Finish once -> button becomes disabled so repeated finish cannot duplicate persistence
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_finish_button"))
        composeTestRule.onNodeWithTag("practice_finish_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, saveCalls)
        composeTestRule.onNodeWithTag("practice_finish_button").assertIsNotEnabled()
    }

    @Test
    fun `SanturPracticeScreen pauses on lifecycle ON_STOP without marking session completed or saved`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()!!
        val controller = PracticeSessionController()
        controller.configure("تمرین چرخه حیات", "توضیح", defaultSelectedGroupId = "R1")
        controller.start()

        val testLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }

        composeTestRule.setContent {
            val state by controller.uiState.collectAsState()
            CompositionLocalProvider(LocalLifecycleOwner provides testLifecycleOwner) {
                SanturAcademyTheme(isChildExperience = false) {
                    SanturPracticeScreen(
                        learnerTrack = LearnerTrack.ADULT,
                        activeInstrument = profile,
                        practiceState = state,
                        onSelectStringGroup = { controller.selectStringGroup(it) },
                        onStartPractice = { controller.start() },
                        onPausePractice = { controller.pause() },
                        onResumePractice = { controller.resume() },
                        onTickTimer = { controller.syncElapsedFromClock() },
                        onIncrementRepetition = { controller.incrementRepetition() },
                        onToggleTimerEnabled = { controller.toggleTimerEnabled() },
                        onFinishPractice = { controller.finishIfNotSaved() },
                        onResetPractice = { controller.reset() },
                        onReturnToOrigin = {}
                    )
                }
            }
        }

        composeTestRule.runOnIdle {
            testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            testLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        composeTestRule.waitForIdle()

        assertEquals(PracticeSessionStatus.PAUSED, controller.uiState.value.status)
        assertFalse(controller.uiState.value.sessionSaved)
    }
}
