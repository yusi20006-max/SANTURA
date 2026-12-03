package com.example.santuracademy.audio

import android.Manifest
import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.MicrophoneCalibrationScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 2-A Compose UI & Robolectric Tests for MicrophoneCalibrationScreen.
 * Covers permission states, RTL layout, live signal level/clipping/usability rendering,
 * error recovery, and automatic cleanup on screen exit/disposal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MicrophoneCalibrationScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class ScriptedFakeAudioInputSource(
        private val sampleAmplitudeProvider: (Int) -> Short
    ) : AudioInputSource {
        val stopCallCount = AtomicInteger(0)

        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "fake_test_mic",
            displayNameFa = "میکروفون تست خودکار",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            isHardwareAvailable = true
        )

        override fun isCaptureImplemented(): Boolean = true

        override fun openFrameStream(): Flow<AudioFrame> = flow {
            var seq = 0L
            while (true) {
                val amp = sampleAmplitudeProvider(seq.toInt())
                val samples = ShortArray(256) { if (it % 2 == 0) amp else (-amp).toShort() }
                val stats = SignalDiagnosticsAnalyzer.computeSampleStats(samples)
                emit(
                    AudioFrame(
                        sequenceNumber = seq++,
                        timestampMs = 1000L + seq * 20L,
                        sampleRateHz = 44100,
                        pcmSamples = samples,
                        rmsAmplitude = stats.rmsAmplitude,
                        peakAmplitude = stats.peakAmplitude,
                        channelCount = 1,
                        sampleFormat = AudioSampleFormat.PCM_16BIT,
                        sampleCount = samples.size,
                        sessionId = "fake_ui_session"
                    )
                )
                delay(20)
            }
        }

        override suspend fun stop() {
            stopCallCount.incrementAndGet()
        }
    }

    @Test
    fun `renders RTL permission states for NOT_REQUESTED, DENIED, and PERMANENTLY_DENIED`() {
        var observedDirection: LayoutDirection? = null
        var permState by mutableStateOf(MicrophonePermissionState.NOT_REQUESTED)

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                observedDirection = LocalLayoutDirection.current
                MicrophoneCalibrationScreen(
                    recordingState = RecordingState.Idle,
                    signalDiagnostics = SignalDiagnosticsAnalyzer().inactiveDiagnostics(),
                    permissionState = permState,
                    capabilityReport = AudioEngineCapabilityReport(
                        microphoneContractDefined = true,
                        liveCaptureImplemented = true,
                        signalDiagnosticsImplemented = true,
                        pitchDetectionImplemented = false,
                        summaryFa = "تست"
                    ),
                    inputSources = emptyList(),
                    onPermissionStateChanged = { /* controlled by test */ },
                    onStartCapture = {},
                    onStopCapture = {},
                    onRetryCalibration = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, observedDirection)
        composeTestRule.onNodeWithTag("mic_request_permission_button").assertIsDisplayed()

        // Switch to DENIED state
        permState = MicrophonePermissionState.DENIED
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mic_permission_denied_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_retry_permission_button").assertIsDisplayed()

        // Switch to PERMANENTLY_DENIED state
        permState = MicrophonePermissionState.PERMANENTLY_DENIED
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mic_permission_permanently_denied_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_open_settings_button").assertIsDisplayed()
    }

    @Test
    fun `granted live capture updates diagnostics, shows completion card, and stops on disposal`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        val fakeSource = ScriptedFakeAudioInputSource { seq ->
            if (seq < 2) 70.toShort() else 4500.toShort()
        }
        val engine = LiveAudioEngine(
            inputSource = fakeSource,
            diagnosticsAnalyzer = SignalDiagnosticsAnalyzer(
                DiagnosticsThresholds(requiredUsableFramesForReady = 2)
            )
        )
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        var showScreen by mutableStateOf(true)

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                if (showScreen) {
                    val recState by engine.recordingState.collectAsState()
                    val diag by engine.signalDiagnostics.collectAsState()
                    val perm by engine.permissionState.collectAsState()
                    MicrophoneCalibrationScreen(
                        recordingState = recState,
                        signalDiagnostics = diag,
                        permissionState = perm,
                        capabilityReport = engine.getCapabilityReport(),
                        inputSources = engine.getAvailableInputSources(),
                        onPermissionStateChanged = { engine.updatePermissionState(it) },
                        onStartCapture = { runBlocking { engine.requestStartCapture() } },
                        onStopCapture = { interrupted ->
                            runBlocking { engine.stopCapture(lifecycleInterrupted = interrupted) }
                        },
                        onRetryCalibration = {
                            runBlocking {
                                engine.stopCapture(false)
                                engine.resetDiagnostics()
                                engine.requestStartCapture()
                            }
                        },
                        onNavigateBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Start microphone test via primary button
        composeTestRule.onNodeWithTag("mic_start_stop_button").assertIsDisplayed().performClick()

        // Wait for live usable frames to trigger CalibrationStatus.READY completion card
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            engine.signalDiagnostics.value.calibrationStatus == CalibrationStatus.READY
        }

        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_calibration_completion_card"))
        composeTestRule.onNodeWithTag("mic_calibration_completion_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_complete_button").assertIsDisplayed()

        // Disposing the screen must automatically stop capture and release input source
        showScreen = false
        composeTestRule.waitForIdle()
        assertTrue(fakeSource.stopCallCount.get() >= 1)
        assertTrue(engine.recordingState.value !is RecordingState.Capturing)
    }

    @Test
    fun `renders clipping alert and recoverable error banner when signal clips or capture fails`() {
        val clippingDiag = SignalDiagnosticsAnalyzer().analyzeSamples(
            ShortArray(256) { 32700 }
        )
        var retryClicks = 0

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                MicrophoneCalibrationScreen(
                    recordingState = RecordingState.Error(
                        messageFa = "مقداردهی AudioRecord ناموفق بود.",
                        errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                        isRecoverable = true
                    ),
                    signalDiagnostics = clippingDiag,
                    permissionState = MicrophonePermissionState.GRANTED,
                    capabilityReport = AudioEngineCapabilityReport(
                        microphoneContractDefined = true,
                        liveCaptureImplemented = true,
                        signalDiagnosticsImplemented = true,
                        pitchDetectionImplemented = false,
                        summaryFa = "خلاصه"
                    ),
                    inputSources = emptyList(),
                    onPermissionStateChanged = {},
                    onStartCapture = { retryClicks += 1 },
                    onStopCapture = {},
                    onRetryCalibration = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_error_banner"))
        composeTestRule.onNodeWithTag("mic_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_error_retry_button").performClick()
        assertEquals(1, retryClicks)

        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_diagnostics_card"))
        composeTestRule.onNodeWithTag("mic_clipping_alert").assertIsDisplayed()
    }
}
