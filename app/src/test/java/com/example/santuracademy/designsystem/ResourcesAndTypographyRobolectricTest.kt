package com.example.santuracademy.designsystem

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import com.example.santuracademy.app.TuningFoundationUiState
import com.example.santuracademy.app.screens.MicrophoneCalibrationScreen
import com.example.santuracademy.app.screens.TuningFoundationScreen
import com.example.santuracademy.audio.AudioEngineCapabilityReport
import com.example.santuracademy.audio.AudioEventEngineState
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.AudioInputType
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SignalDiagnostics
import com.example.santuracademy.audio.SignalQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase 2-E Task H: Resources, Translations, Typography, RTL & Developer Diagnostics UI Tests.
 *
 * Verifies:
 * - Official Dastkhat font assets, weights, and bundled SIL OFL license
 * - All 15 Material 3 typography slots unified under [SanturAppFontFamily]
 * - 100% string resource key parity between default Persian (`res/values/strings.xml`) and English (`res/values-en/strings.xml`)
 * - RTL layout direction and mixed Persian/Latin rendering across calibration & tuning screens
 * - Developer-only diagnostics panel collapsed by default and expandable on demand
 * - `PERMANENTLY_DENIED` Settings CTA consistency on `TuningFoundationScreen`
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResourcesAndTypographyRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `official Dastkhat assets are bundled and all 15 M3 styles use the unified family`() {
        assertTrue(
            "Official Dastkhat font must be bundled",
            SanturTypographyConfig.IS_OFFICIAL_DASTKHAT_BUNDLED
        )
        assertEquals("Dastkhat", SanturTypographyConfig.TARGET_OFFICIAL_FONT_NAME)
        assertEquals("Dastkhat", SanturTypographyConfig.ACTIVE_FONT_NAME)
        assertEquals("SIL Open Font License 1.1", SanturTypographyConfig.FONT_LICENSE)
        assertEquals("app/src/main/res/font/dastkhat_regular.ttf", SanturTypographyConfig.REQUIRED_LOCAL_FONT_PATH)

        val resourceCandidates = listOf(File("src/main/res/font"), File("app/src/main/res/font"))
        val fontDir = resourceCandidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate font resource directory")
        listOf(
            "dastkhat_light.ttf",
            "dastkhat_regular.ttf",
            "dastkhat_medium.ttf",
            "dastkhat_semibold.ttf",
            "dastkhat_bold.ttf",
            "dastkhat_extrabold.ttf"
        ).forEach { fontName ->
            assertTrue("Missing bundled font: $fontName", File(fontDir, fontName).isFile)
        }

        val licenseCandidates = listOf(
            File("src/main/assets/fonts/OFL.txt"),
            File("app/src/main/assets/fonts/OFL.txt")
        )
        assertTrue("Dastkhat OFL license must ship with the app source", licenseCandidates.any { it.isFile })

        for (isChild in listOf(false, true)) {
            val typo = buildSanturTypography(isChildMode = isChild)
            val allStyles = listOf(
                typo.displayLarge, typo.displayMedium, typo.displaySmall,
                typo.headlineLarge, typo.headlineMedium, typo.headlineSmall,
                typo.titleLarge, typo.titleMedium, typo.titleSmall,
                typo.bodyLarge, typo.bodyMedium, typo.bodySmall,
                typo.labelLarge, typo.labelMedium, typo.labelSmall
            )
            allStyles.forEach { style ->
                assertEquals(
                    "Every M3 typography slot must use SanturAppFontFamily (childMode=$isChild)",
                    SanturAppFontFamily,
                    style.fontFamily
                )
            }
        }
    }

    @Test
    fun `all Persian strings have matching English translations with zero MissingTranslation gaps`() {
        val candidates = listOf(File("src/main/res"), File("app/src/main/res"))
        val resDir = candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate res directory")

        val defaultXml = File(resDir, "values/strings.xml")
        val enXml = File(resDir, "values-en/strings.xml")
        assertTrue(defaultXml.exists())
        assertTrue(enXml.exists())

        fun parseStringKeys(file: File): Set<String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val keys = LinkedHashSet<String>()
            for (i in 0 until nodes.length) {
                val elem = nodes.item(i)
                val name = elem.attributes.getNamedItem("name")?.nodeValue
                if (!name.isNullOrBlank()) keys.add(name)
            }
            return keys
        }

        val defaultKeys = parseStringKeys(defaultXml)
        val enKeys = parseStringKeys(enXml)
        val missingInEn = defaultKeys - enKeys
        assertTrue(
            "Missing English translations for keys: $missingInEn",
            missingInEn.isEmpty()
        )
        assertTrue("Expected at least 25 localized string resources", defaultKeys.size >= 25)
    }

    @Test
    fun `developer diagnostics panel is collapsed by default and expands to show full technical telemetry in RTL`() {
        var observedDirection: LayoutDirection? = null

        composeRule.setContent {
            SanturAcademyTheme {
                observedDirection = LocalLayoutDirection.current
                MicrophoneCalibrationScreen(
                    recordingState = RecordingState.Idle,
                    signalDiagnostics = SignalDiagnostics(
                        rmsDb = -24.5f,
                        peakDb = -12.0f,
                        clippingDetected = false,
                        noiseFloorEstimateDb = -52.0f,
                        signalQuality = SignalQuality.OPTIMAL,
                        statusNoteFa = "سطح ورودی مناسب است."
                    ),
                    permissionState = MicrophonePermissionState.GRANTED,
                    capabilityReport = AudioEngineCapabilityReport(
                        microphoneContractDefined = true,
                        liveCaptureImplemented = true,
                        signalDiagnosticsImplemented = true,
                        frequencyAnalysisImplemented = true,
                        onsetAndEventTrackingImplemented = true,
                        pitchDetectionImplemented = false,
                        summaryFa = "خلاصه موتور صدا"
                    ),
                    inputSources = listOf(
                        AudioInputDescriptor(
                            sourceId = "test_mic",
                            displayNameFa = "میکروفون آزمایشی",
                            inputType = AudioInputType.DEVICE_MICROPHONE
                        )
                    ),
                    onPermissionStateChanged = {},
                    onStartCapture = {},
                    onStopCapture = {},
                    onRetryCalibration = {},
                    onNavigateBack = {},
                    frequencyAnalysis = FrequencyAnalysisResult.inactive(),
                    eventEngineState = AudioEventEngineState.inactive()
                )
            }
        }

        assertEquals(LayoutDirection.Rtl, observedDirection)

        // Panel body should NOT exist before user expands it
        composeRule.onNodeWithTag("dev_diagnostics_panel").assertDoesNotExist()

        // Scroll LazyColumn to toggle button and expand developer panel
        composeRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("dev_diagnostics_toggle_button"))
        composeRule.onNodeWithTag("dev_diagnostics_toggle_button")
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithTag("dev_diagnostics_panel").assertExists()
        composeRule.onNodeWithTag("dev_load_wav_fixture_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `tuning foundation screen displays settings CTA when microphone permission is permanently denied`() {
        composeRule.setContent {
            SanturAcademyTheme {
                TuningFoundationScreen(
                    uiState = TuningFoundationUiState(
                        permissionState = MicrophonePermissionState.PERMANENTLY_DENIED,
                        recordingState = RecordingState.PermissionRequired(permanentlyDenied = true)
                    ),
                    onSelectPosition = {},
                    onPermissionStateChanged = {},
                    onStartCapture = {},
                    onStopCapture = {},
                    onOpenMicCalibration = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("tuning_foundation_screen")
            .performScrollToNode(hasTestTag("tuning_open_settings_button"))
        composeRule.onNodeWithTag("tuning_open_settings_button")
            .assertIsDisplayed()
    }
}
