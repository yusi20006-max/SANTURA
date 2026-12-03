package com.example.santuracademy.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.TuningFoundationScreen
import com.example.santuracademy.assessment.DefaultTuningAssessmentEngine
import com.example.santuracademy.assessment.TuningAssessmentInput
import com.example.santuracademy.assessment.TuningTargetValidationState
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.AssetInstrumentTargetProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentTargetProfile
import com.example.santuracademy.instrument.profile.StringGroupRole
import com.example.santuracademy.instrument.profile.StringGroupTargetDefinition
import com.example.santuracademy.instrument.profile.StringPositionTarget
import com.example.santuracademy.instrument.profile.TargetValidationStatus
import com.example.santuracademy.instrument.profile.TuningSystemMetadata
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TuningFoundationScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val engine = DefaultTuningAssessmentEngine()

    @Test
    fun `unverified 9-kharak Santur profile renders all 3 horizontal string groups, hides deviation meter, and supports selection`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = runBlocking {
            AssetInstrumentTargetProfileRepository(context).getDefaultProfile()!!
        }

        var selectedId by mutableStateOf(profile.allPositions().first().positionId)
        val stateBuilder: (String) -> TuningFoundationUiState = { posId ->
            val pos = profile.findPositionById(posId)!!
            val grp = profile.findGroupById(pos.groupId)!!
            val assessment = engine.assess(
                TuningAssessmentInput(
                    measuredFrequencyHz = 440.0,
                    measurementConfidence = 0.91f,
                    targetFrequencyHz = pos.targetFrequencyHz,
                    targetValidationState = SanturAcademyViewModel.resolveEffectiveValidationState(
                        profile.validationStatus,
                        pos.validationStatus
                    ),
                    positionId = pos.positionId
                )
            )
            TuningFoundationUiState(
                targetProfile = profile,
                selectedPositionId = pos.positionId,
                selectedGroup = grp,
                selectedPosition = pos,
                measuredFrequencyHz = 440.0,
                measurementConfidence = 0.91f,
                measurementSourceLabelFa = "تحلیل‌گر فرکانس پایه",
                toleranceCents = 10.0,
                assessment = assessment,
                recordingState = RecordingState.Capturing(
                    activeSourceId = "test_mic",
                    startedAtMs = 1000L,
                    sampleRateHz = 44100
                ),
                permissionState = MicrophonePermissionState.GRANTED
            )
        }

        composeTestRule.setContent {
            SanturAcademyTheme {
                TuningFoundationScreen(
                    uiState = stateBuilder(selectedId),
                    onSelectPosition = { selectedId = it },
                    onPermissionStateChanged = {},
                    onStartCapture = {},
                    onStopCapture = {},
                    onOpenMicCalibration = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Target Hz MUST display dash (—), NEVER 0.0, and deviation meter MUST NOT exist
        composeTestRule.onNodeWithTag("tuning_target_hz_value").assertTextContains("—")
        composeTestRule.onNodeWithTag("tuning_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tuning_deviation_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tuning_deviation_unavailable_notice")
            .performScrollTo()
            .assertIsDisplayed()

        // All 3 string groups exist and positions can be selected
        composeTestRule.onNodeWithTag("tuning_foundation_screen")
            .performScrollToNode(hasTestTag("tuning_group_yellow_strings"))
        composeTestRule.onNodeWithTag("tuning_group_yellow_strings").assertIsDisplayed()

        composeTestRule.onNodeWithTag("tuning_foundation_screen")
            .performScrollToNode(hasTestTag("tuning_group_white_strings"))
        composeTestRule.onNodeWithTag("tuning_pos_santur9_white_01").performClick()
        composeTestRule.waitForIdle()
        assertEquals("santur9_white_01", selectedId)

        composeTestRule.onNodeWithTag("tuning_foundation_screen")
            .performScrollToNode(hasTestTag("tuning_group_posht_kharak_strings"))
        composeTestRule.onNodeWithTag("tuning_pos_santur9_posht_01").performClick()
        composeTestRule.waitForIdle()
        assertEquals("santur9_posht_01", selectedId)
    }

    @Test
    fun `verified synthetic target renders deviation meter cleanly and stops capture on navigation back`() {
        val syntheticPos = StringPositionTarget(
            positionId = "test_verified_pos_1",
            groupId = "test_group",
            orderIndex = 1,
            displayLabelFa = "سیم آزمایشی تأییدشده",
            shortLabelFa = "آزمایش ۱",
            targetFrequencyHz = 440.0,
            referenceFrequencyHz = 440.0,
            validationStatus = TargetValidationStatus.VERIFIED
        )
        val syntheticGroup = StringGroupTargetDefinition(
            groupId = "test_group",
            role = StringGroupRole.CUSTOM,
            displayNameFa = "گروه آزمایشی",
            displayNameEn = "Test Group",
            positions = listOf(syntheticPos)
        )
        val syntheticProfile = InstrumentTargetProfile(
            schemaVersion = "1.0.0",
            dataVersion = "1.0.0-test",
            instrumentId = "synthetic_verified_test",
            instrumentNameFa = "ساز آزمایشی تأییدشده",
            instrumentNameEn = "Synthetic Verified",
            instrumentFamily = "TEST",
            kharakOrCourseCount = 1,
            tuningSystem = TuningSystemMetadata(
                tuningSystemId = "synthetic_ref",
                displayNameFa = "مرجع آزمایشی",
                displayNameEn = "Synthetic Reference",
                descriptionFa = "فقط برای آزمون UI",
                referenceFrequencyHz = 440.0,
                validationStatus = TargetValidationStatus.VERIFIED,
                sourceAttribution = "Unit Test"
            ),
            stringGroups = listOf(syntheticGroup),
            validationStatus = TargetValidationStatus.VERIFIED,
            sourceAttribution = "Unit Test"
        )

        val assessment = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 442.0,
                measurementConfidence = 0.94f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED,
                positionId = syntheticPos.positionId
            )
        )

        var stopCaptureCalled = false
        var navigatedBack = false

        composeTestRule.setContent {
            SanturAcademyTheme {
                TuningFoundationScreen(
                    uiState = TuningFoundationUiState(
                        targetProfile = syntheticProfile,
                        selectedPositionId = syntheticPos.positionId,
                        selectedGroup = syntheticGroup,
                        selectedPosition = syntheticPos,
                        measuredFrequencyHz = 442.0,
                        measurementConfidence = 0.94f,
                        measurementSourceLabelFa = "ردیاب زمانی فرکانس",
                        toleranceCents = 10.0,
                        assessment = assessment,
                        recordingState = RecordingState.Capturing(
                            activeSourceId = "test_mic",
                            startedAtMs = 1000L,
                            sampleRateHz = 44100
                        ),
                        permissionState = MicrophonePermissionState.GRANTED
                    ),
                    onSelectPosition = {},
                    onPermissionStateChanged = {},
                    onStartCapture = {},
                    onStopCapture = { stopCaptureCalled = true },
                    onOpenMicCalibration = {},
                    onNavigateBack = { navigatedBack = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tuning_deviation_panel")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("tuning_deviation_unavailable_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tuning_back_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue("Navigating back must stop audio capture", stopCaptureCalled)
        assertTrue("Back button must trigger navigation callback", navigatedBack)
    }
}
