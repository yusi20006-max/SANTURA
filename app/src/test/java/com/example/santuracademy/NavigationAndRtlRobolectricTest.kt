package com.example.santuracademy

import android.content.Context
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.AppContainer
import com.example.santuracademy.app.SanturAcademyApp
import com.example.santuracademy.app.SanturAcademyViewModel
import com.example.santuracademy.designsystem.SanturAcademyTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationAndRtlRobolectricTest {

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

    @Test
    fun `theme enforces Persian RTL LayoutDirection`() {
        var observedDirection: LayoutDirection? = null
        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                observedDirection = LocalLayoutDirection.current
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, observedDirection)
    }

    @Test
    fun `end-to-end onboarding and core navigation across phase 1 screens`() {
        val viewModel = ViewModelProvider(
            viewModelStore,
            SanturAcademyViewModel.Factory(container)
        )[SanturAcademyViewModel::class.java]

        composeTestRule.setContent {
            SanturAcademyApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // 1. Welcome -> 2. Learner Type Selection
        composeTestRule.onNodeWithTag("welcome_list")
            .performScrollToNode(hasTestTag("welcome_start_button"))
        composeTestRule.onNodeWithTag("welcome_start_button").performClick()
        composeTestRule.waitForIdle()

        // 2. Select Child Track -> 3. Learner Profile Creation
        composeTestRule.onNodeWithTag("learner_type_list")
            .performScrollToNode(hasTestTag("select_track_child_button"))
        composeTestRule.onNodeWithTag("select_track_child_button").performClick()
        composeTestRule.waitForIdle()

        // 3. Enter name and submit -> 4. Main Dashboard (Child Experience)
        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("profile_name_input"))
        composeTestRule.onNodeWithTag("profile_name_input").performTextInput("آریا")
        composeTestRule.onNodeWithTag("profile_creation_list")
            .performScrollToNode(hasTestTag("create_profile_submit_button"))
        composeTestRule.onNodeWithTag("create_profile_submit_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeTestRule.onNodeWithTag("dashboard_child_container").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // 4 -> 8. Santur Instrument Layout via bottom navigation
        composeTestRule.onNodeWithTag("bottom_nav_santur_layout").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("santur_layout_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("santur_layout_screen")
            .performScrollToNode(hasTestTag("santur_layout_canvas"))
        composeTestRule.onNodeWithTag("santur_layout_canvas").assertIsDisplayed()

        // 8 -> 5. Learning Path -> 6. Lesson Overview -> 7. Lesson Runner (Phase 3-A)
        composeTestRule.onNodeWithTag("bottom_nav_learning_path").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("learning_path_list")
            .performScrollToNode(hasTestTag("learning_path_lesson_lesson_ch1_intro_santur"))
        composeTestRule.onNodeWithTag("learning_path_lesson_lesson_ch1_intro_santur").performClick()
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
        composeTestRule.onNodeWithTag("lesson_step_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitForIdle()

        // -> 11. Progress Screen
        composeTestRule.onNodeWithTag("bottom_nav_progress").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("progress_screen_list").assertIsDisplayed()

        // -> 13. Settings -> 9. Microphone Setup & 12. Parent Dashboard Placeholder
        composeTestRule.onNodeWithTag("bottom_nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_screen_list").assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("settings_open_mic_setup"))
        composeTestRule.onNodeWithTag("settings_open_mic_setup").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mic_calibration_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_diagnostics_card"))
        composeTestRule.onNodeWithTag("mic_diagnostics_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_level_meter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_screen_list")
            .performScrollToNode(hasTestTag("settings_open_parent_dashboard"))
        composeTestRule.onNodeWithTag("settings_open_parent_dashboard").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("parent_dashboard_placeholder_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("placeholder_feature_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_back_button").performClick()
        composeTestRule.waitForIdle()

        // -> 4. Dashboard -> 10. Functional Offline Santur Practice Screen (Phase 3-A)
        composeTestRule.onNodeWithTag("bottom_nav_dashboard").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_child_container")
            .performScrollToNode(hasTestTag("dashboard_open_practice"))
        composeTestRule.onNodeWithTag("dashboard_open_practice").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("santur_practice_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("santur_practice_horizontal_board"))
        composeTestRule.onNodeWithTag("santur_practice_horizontal_board").assertIsDisplayed()
    }
}
