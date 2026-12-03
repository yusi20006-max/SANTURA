package com.example.santuracademy.audio

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.AppContainer
import com.example.santuracademy.app.screens.FrequencyAnalysisCard
import com.example.santuracademy.app.screens.MicrophoneCalibrationScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Phase 2-B Integration & UI Tests:
 * - LiveAudioEngine streaming frequency analysis, transitions, and stop/lifecycle cleanup.
 * - AppContainer DI wiring and PitchDetector adapter bridge.
 * - Minimal Persian RTL FrequencyAnalysisCard UI rendering (Hz-only, zero musical note names).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveFrequencyAnalysisIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class SyntheticToneStreamInputSource(
        private val frequencyProvider: (seq: Int) -> Double?,
        private val sampleRateHz: Int = 44100,
        private val frameSamples: Int = 2048
    ) : AudioInputSource {
        val stopCount = AtomicInteger(0)

        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "synthetic_tone_mic",
            displayNameFa = "منبع سیگنال آزمایشی",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = sampleRateHz,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            isHardwareAvailable = true
        )

        override fun isCaptureImplemented(): Boolean = true

        override fun openFrameStream(): Flow<AudioFrame> = flow {
            var seq = 0
            while (true) {
                val freq = frequencyProvider(seq)
                val samples = if (freq == null) {
                    ShortArray(frameSamples) { 0 }
                } else {
                    SyntheticSignalGenerator.sineWave(
                        frequencyHz = freq,
                        sampleRateHz = sampleRateHz,
                        sampleCount = frameSamples,
                        amplitude = 0.45
                    )
                }
                emit(
                    SyntheticSignalGenerator.toAudioFrame(
                        samples = samples,
                        sampleRateHz = sampleRateHz,
                        sequenceNumber = seq.toLong(),
                        timestampMs = 1000L + seq * 46L,
                        sessionId = "phase2b_live_session"
                    )
                )
                seq += 1
                delay(20)
            }
        }

        override suspend fun stop() {
            stopCount.incrementAndGet()
        }
    }

    @Test
    fun `LiveAudioEngine streams Hz frequency estimates and resets cleanly when capture stops`() = runBlocking {
        var currentFreqHz: Double? = 220.0
        val source = SyntheticToneStreamInputSource(frequencyProvider = { currentFreqHz })
        val analyzer = YinFrequencyAnalyzer()
        val engine = LiveAudioEngine(
            inputSource = source,
            frequencyAnalyzer = analyzer,
            pitchDetector = FrequencyAnalyzerPitchDetector(analyzer)
        )

        // Capability report reflects Phase 2-B without breaking Phase 2-A
        val report = engine.getCapabilityReport()
        assertTrue(report.liveCaptureImplemented)
        assertTrue(report.signalDiagnosticsImplemented)
        assertTrue(report.frequencyAnalysisImplemented)
        assertTrue(report.pitchDetectionImplemented)
        assertEquals(FrequencyAnalysisStatus.INACTIVE, engine.frequencyAnalysis.value.status)

        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        engine.requestStartCapture()

        // 1. Observe 220 Hz estimate
        withTimeout(4000) {
            while (engine.frequencyAnalysis.value.status != FrequencyAnalysisStatus.VALID) {
                delay(15)
            }
        }
        val firstEstimate = engine.frequencyAnalysis.value
        assertEquals(FrequencyAnalysisStatus.VALID, firstEstimate.status)
        assertTrue(abs(firstEstimate.estimatedFrequencyHz!! - 220.0) <= 0.6)
        assertTrue(firstEstimate.confidence >= 0.95f)

        // 2. Switch frequency to 440 Hz live
        currentFreqHz = 440.0
        withTimeout(4000) {
            while (abs((engine.frequencyAnalysis.value.estimatedFrequencyHz ?: 0.0) - 440.0) > 1.0) {
                delay(15)
            }
        }
        assertEquals(FrequencyAnalysisStatus.VALID, engine.frequencyAnalysis.value.status)

        // 3. Switch to silence -> status becomes SILENCE and Hz becomes null
        currentFreqHz = null
        withTimeout(4000) {
            while (engine.frequencyAnalysis.value.status != FrequencyAnalysisStatus.SILENCE) {
                delay(15)
            }
        }
        assertNull(engine.frequencyAnalysis.value.estimatedFrequencyHz)

        // 4. Stop capture -> immediately resets to INACTIVE and releases input source
        engine.stopCapture(lifecycleInterrupted = true)
        assertEquals(FrequencyAnalysisStatus.INACTIVE, engine.frequencyAnalysis.value.status)
        assertNull(engine.frequencyAnalysis.value.estimatedFrequencyHz)
        assertTrue(source.stopCount.get() >= 1)
    }

    @Test
    fun `AppContainer wires YinFrequencyAnalyzer and PitchDetector adapter without Santur assumptions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(context, useInMemoryDatabase = true)
        try {
            assertEquals(YinFrequencyAnalyzer.ANALYZER_ID, container.frequencyAnalyzer.analyzerId)
            assertTrue(container.audioEngine.getCapabilityReport().frequencyAnalysisImplemented)
            assertTrue(container.audioEngine.pitchDetector.isImplemented)

            val toneFrame = SyntheticSignalGenerator.toAudioFrame(
                SyntheticSignalGenerator.sineWave(329.63, 44100, 2048, amplitude = 0.45)
            )
            val pitchRes = container.audioEngine.pitchDetector.analyzeFrame(toneFrame)
            assertTrue(pitchRes is PitchDetectionResult.Estimated)
            val est = pitchRes as PitchDetectionResult.Estimated
            assertTrue(abs(est.frequencyHz - 329.63) <= 0.6)
            assertTrue(est.confidence >= 0.95f)

            val silenceFrame = SyntheticSignalGenerator.toAudioFrame(ShortArray(2048) { 0 })
            assertEquals(PitchDetectionResult.NoPitchDetected, container.audioEngine.pitchDetector.analyzeFrame(silenceFrame))
        } finally {
            container.database.close()
        }
    }

    @Test
    fun `FrequencyAnalysisCard renders Hz, confidence, and insufficient input status in Persian RTL without note names`() {
        val validResult = YinFrequencyAnalyzer().analyzeSamples(
            SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.5),
            44100
        )
        val insufficientResult = YinFrequencyAnalyzer().analyzeSamples(
            SyntheticSignalGenerator.sineWave(440.0, 44100, 128, amplitude = 0.5),
            44100
        )

        var shownResult by mutableStateOf(validResult)

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                FrequencyAnalysisCard(result = shownResult)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("mic_frequency_analysis_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_frequency_hz_value").assertTextContains("۴۴۰.۰ هرتز", substring = true)
        composeTestRule.onNodeWithTag("mic_frequency_status_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_frequency_confidence_value").assertIsDisplayed()

        // Ensure no musical note or Santur Dastgah strings are displayed
        val hzSemantics = composeTestRule.onNodeWithTag("mic_frequency_hz_value").fetchSemanticsNode().config
        val hzText = hzSemantics.toString()
        assertFalse(hzText.contains("A4"))
        assertFalse(hzText.contains("لا"))
        assertFalse(hzText.contains("شور"))

        // Switch to INSUFFICIENT_SAMPLES -> must display dash (no fabricated Hz)
        shownResult = insufficientResult
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mic_frequency_hz_value").assertTextContains("— هرتز", substring = true)
        composeTestRule.onNodeWithTag("mic_frequency_diagnostic_note").assertIsDisplayed()
    }

    @Test
    fun `MicrophoneCalibrationScreen displays live Hz readout from LiveAudioEngine and stops on disposal`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        val source = SyntheticToneStreamInputSource(frequencyProvider = { 330.0 })
        val engine = LiveAudioEngine(
            inputSource = source,
            frequencyAnalyzer = YinFrequencyAnalyzer()
        )
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        var showScreen by mutableStateOf(true)
        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                if (showScreen) {
                    val rec by engine.recordingState.collectAsState()
                    val diag by engine.signalDiagnostics.collectAsState()
                    val freq by engine.frequencyAnalysis.collectAsState()
                    val perm by engine.permissionState.collectAsState()

                    MicrophoneCalibrationScreen(
                        recordingState = rec,
                        signalDiagnostics = diag,
                        frequencyAnalysis = freq,
                        permissionState = perm,
                        capabilityReport = engine.getCapabilityReport(),
                        inputSources = engine.getAvailableInputSources(),
                        onPermissionStateChanged = { engine.updatePermissionState(it) },
                        onStartCapture = { runBlocking { engine.requestStartCapture() } },
                        onStopCapture = { interrupted ->
                            runBlocking { engine.stopCapture(lifecycleInterrupted = interrupted) }
                        },
                        onRetryCalibration = {},
                        onNavigateBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("mic_start_stop_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            engine.frequencyAnalysis.value.status == FrequencyAnalysisStatus.VALID &&
                abs((engine.frequencyAnalysis.value.estimatedFrequencyHz ?: 0.0) - 330.0) <= 1.0
        }

        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_frequency_analysis_card"))
        composeTestRule.onNodeWithTag("mic_frequency_analysis_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_frequency_hz_value").assertTextContains("۳۳۰.", substring = true)

        // Disposal must stop live analysis and reset status to INACTIVE
        showScreen = false
        composeTestRule.waitForIdle()
        assertEquals(FrequencyAnalysisStatus.INACTIVE, engine.frequencyAnalysis.value.status)
        assertTrue(source.stopCount.get() >= 1)
    }
}
