package com.example.santuracademy.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.SanturInstrumentLayoutScreen
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.practice.PracticeSessionController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 4-D accessibility regression suite (issue #5).
 *
 * Locks in the audited fixes:
 *  - every audited interactive control exposes a click action and a >= 48dp touch target;
 *  - the flat horizontal santur board is announced as an image with a Persian description, while
 *    string-group selection stays reachable through the fully accessible chip row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4DAccessibilityAndTouchTargetRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Asserts the measured (layout) size of the tagged control, which is never clipped by an
     * ancestor scroll container, so the assertion stays stable regardless of scroll position.
     */
    private fun assertMinimumTouchTarget(tag: String, density: Float) {
        val interaction: SemanticsNodeInteraction = composeTestRule.onNodeWithTag(tag)
        interaction.assertExists()
        interaction.assertHasClickAction()
        val node = interaction.fetchSemanticsNode("expected a node for $tag")
        val widthDp = node.size.width / density
        val heightDp = node.size.height / density
        assertTrue("$tag touch width is ${widthDp}dp, smaller than 48dp", widthDp >= 48f)
        assertTrue("$tag touch height is ${heightDp}dp, smaller than 48dp", heightDp >= 48f)
    }

    @Test
    fun `instrument layout kharak chips expose a click action and a 48dp touch target`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()
        assertNotNull("Default instrument profile must be available", profile)
        val groupId = profile!!.stringGroups.first().groupId
        var density = 1f

        composeTestRule.setContent {
            density = LocalDensity.current.density
            SanturAcademyTheme(isChildExperience = false) {
                SanturInstrumentLayoutScreen(activeInstrument = profile)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("santur_layout_screen")
            .performScrollToNode(hasTestTag("kharak_chip_$groupId"))
        composeTestRule.waitForIdle()

        assertMinimumTouchTarget("kharak_chip_$groupId", density)
    }

    @Test
    fun `santur board is announced as a described image and group chips remain 48dp touch targets`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = AssetInstrumentProfileRepository(context).getDefaultProfile()
        assertNotNull("Default instrument profile must be available", profile)
        var density = 1f

        val controller = PracticeSessionController()
        controller.configure(
            exerciseTitleFa = "نخستین تمرین هدایت‌شده",
            exerciseInstructionFa = "جایگاه‌های R1 و L1 را انتخاب کنید.",
            highlightedGroupIds = listOf("R1", "L1"),
            defaultSelectedGroupId = "R1",
            targetRepetitions = 2
        )

        composeTestRule.setContent {
            density = LocalDensity.current.density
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
                    onFinishPractice = { controller.finish() },
                    onResetPractice = { controller.reset() },
                    onReturnToOrigin = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // The board is a touch-only surface: it must be announced as a described image, never as an
        // unlabelled control; selecting a string group stays reachable through the chip row.
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("santur_practice_horizontal_board"))
        composeTestRule.waitForIdle()
        val boardNode = composeTestRule.onNodeWithTag("santur_practice_horizontal_board")
            .fetchSemanticsNode("santur board must be present")
        assertEquals(
            "Santur board must be announced with Role.Image",
            Role.Image,
            boardNode.config[SemanticsProperties.Role]
        )
        val descriptions = boardNode.config[SemanticsProperties.ContentDescription]
        assertTrue("Santur board must expose a Persian content description", descriptions.isNotEmpty())
        assertTrue(
            "Santur board description must mention the santur",
            descriptions.any { it.contains("سنتور") }
        )

        // Group selection stays reachable through chips that meet the 48dp touch target floor.
        composeTestRule.onNodeWithTag("santur_practice_screen")
            .performScrollToNode(hasTestTag("practice_string_group_selector"))
        composeTestRule.onNodeWithTag("practice_string_group_selector")
            .performScrollToNode(hasTestTag("practice_group_chip_R2"))
        composeTestRule.waitForIdle()
        assertMinimumTouchTarget("practice_group_chip_R2", density)
    }
}
