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
import com.example.santuracademy.app.screens.AudioEventMonitorCard
import com.example.santuracademy.app.screens.MicrophoneCalibrationScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import kotlin.math.roundToInt

/**
 * Phase 2-C Automated Verification: Integration, Lifecycle, Cancellation & UI Rendering (Scenarios 29–33).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveAudioEventIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class ScriptedFrameAudioInputSource(
        private val frames: List<AudioFrame>,
        private val frameDelayMs: Long = 8L,
        private val loopSilenceAtEnd: Boolean = true
    ) : AudioInputSource {
        val stopCount = AtomicInteger(0)

        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "scripted_phase2c_mic",
            displayNameFa = "منبع سیگنال آزمایشی فاز ۲-ج",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            isHardwareAvailable = true
        )

        override fun isCaptureImplemented(): Boolean = true

        override fun openFrameStream(): Flow<AudioFrame> = flow {
            for (frame in frames) {
                emit(frame)
                if (frameDelayMs > 0L) delay(frameDelayMs)
            }
            if (loopSilenceAtEnd) {
                var seq = frames.size.toLong()
                var ts = (frames.lastOrNull()?.timestampMs ?: 1000L) + 23L
                while (true) {
                    emit(
                        SyntheticSignalGenerator.toAudioFrame(
                            samples = ShortArray(1024) { 0 },
                            sampleRateHz = 44100,
                            sequenceNumber = seq,
                            timestampMs = ts,
                            sessionId = "scripted_phase2c_session"
                        )
                    )
                    seq += 1L
                    ts += 23L
                    delay(20L)
                }
            }
        }

        override suspend fun stop() {
            stopCount.incrementAndGet()
        }
    }

    private fun buildTwoEventStreamFrames(): List<AudioFrame> {
        val sr = 44100
        fun ms(v: Double) = ((v / 1000.0) * sr).roundToInt()
        val gap = SyntheticSignalGenerator.silence(ms(220.0))
        val ev1 = SyntheticSignalGenerator.percussiveDecayTone(330.0, sr, 260.0, peakAmplitude = 0.68)
        val ev2 = SyntheticSignalGenerator.percussiveDecayTone(440.0, sr, 260.0, peakAmplitude = 0.68)
        val stream = SyntheticSignalGenerator.concat(gap, ev1, gap, ev2, gap)
        return SyntheticSignalGenerator.sliceIntoFrames(stream, sr, frameSize = 1024, startTimestampMs = 1000L)
    }

    // Scenario 29: LiveAudioEngine integrates AudioEventProcessor end-to-end with AudioFrame stream
    @Test
    fun `scenario 29 - LiveAudioEngine processes frame stream into detected events and tracked Hz`() = runBlocking {
        val frames = buildTwoEventStreamFrames()
        val source = ScriptedFrameAudioInputSource(frames = frames, frameDelayMs = 2L, loopSilenceAtEnd = true)
        val analyzer = YinFrequencyAnalyzer()
        val engine = LiveAudioEngine(
            inputSource = source,
            frequencyAnalyzer = analyzer,
            eventProcessor = AudioEventProcessor(),
            pitchDetector = FrequencyAnalyzerPitchDetector(analyzer)
        )

        val report = engine.getCapabilityReport()
        assertTrue(report.liveCaptureImplemented)
        assertTrue(report.frequencyAnalysisImplemented)
        assertTrue(report.onsetAndEventTrackingImplemented)
        assertFalse(engine.eventEngineState.value.isActive)

        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        engine.requestStartCapture()

        withTimeout(6000) {
            while (engine.eventEngineState.value.totalDetectedEvents < 2) {
                delay(15)
            }
        }

        val state = engine.eventEngineState.value
        assertTrue(state.isActive)
        assertEquals(2, state.totalDetectedEvents)
        assertEquals(2, state.recentCompletedEvents.size)

        val first = state.recentCompletedEvents[0]
        val second = state.recentCompletedEvents[1]
        assertTrue("Event 1 Hz (${first.stableFrequencyHz}) near 330 Hz", abs((first.stableFrequencyHz ?: 0.0) - 330.0) <= 3.0)
        assertTrue("Event 2 Hz (${second.stableFrequencyHz}) near 440 Hz", abs((second.stableFrequencyHz ?: 0.0) - 440.0) <= 3.0)

        engine.stopCapture(lifecycleInterrupted = false)
        assertFalse(engine.eventEngineState.value.isActive)
        assertEquals(EventLifecycleState.IDLE, engine.eventEngineState.value.lifecycleState)
        assertEquals(0, engine.eventEngineState.value.totalDetectedEvents)
    }

    // Scenario 30: AppContainer wires AudioEventProcessor + FrequencyAnalyzer cleanly without Santur assumptions
    @Test
    fun `scenario 30 - AppContainer integrates AudioEventProcessor with FrequencyAnalyzer end-to-end`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(context, useInMemoryDatabase = true)
        try {
            assertTrue(container.audioEngine.getCapabilityReport().onsetAndEventTrackingImplemented)
            val frames = buildTwoEventStreamFrames()
            var lastState = AudioEventEngineState.inactive()
            for (frame in frames) {
                val freq = container.frequencyAnalyzer.analyzeFrame(frame)
                lastState = container.audioEventProcessor.processFrame(frame, freq)
            }
            assertEquals(2, lastState.totalDetectedEvents)
            val lastCompleted = lastState.lastCompletedEvent
            assertNotNull(lastCompleted)
            assertTrue(lastCompleted!!.reliability.isReliable)
            assertTrue(abs((lastCompleted.stableFrequencyHz ?: 0.0) - 440.0) <= 3.0)

            val afterReset = container.audioEventProcessor.reset()
            assertFalse(afterReset.isActive)
            assertEquals(0, afterReset.totalDetectedEvents)
        } finally {
            container.database.close()
        }
    }

    // Scenario 31: Lifecycle stop & reset clear active events, trackers, and state cleanly
    @Test
    fun `scenario 31 - stopCapture and resetDiagnostics clear active event state cleanly across restarts`() = runBlocking {
        val sr = 44100
        val sustainedFrames = SyntheticSignalGenerator.sliceIntoFrames(
            SyntheticSignalGenerator.concat(
                SyntheticSignalGenerator.silence(4410),
                SyntheticSignalGenerator.sineWave(440.0, sr, sr * 2, amplitude = 0.55)
            ),
            sr,
            frameSize = 1024
        )
        val source = ScriptedFrameAudioInputSource(frames = sustainedFrames, frameDelayMs = 4L, loopSilenceAtEnd = true)
        val engine = LiveAudioEngine(inputSource = source)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        engine.requestStartCapture()
        withTimeout(4000) {
            while (engine.eventEngineState.value.activeEvent == null) {
                delay(15)
            }
        }
        assertNotNull(engine.eventEngineState.value.activeEvent)

        // Stop mid-event (lifecycle interrupted) -> must flush & deactivate cleanly
        engine.stopCapture(lifecycleInterrupted = true)
        val stopped = engine.eventEngineState.value
        assertFalse(stopped.isActive)
        assertNull(stopped.activeEvent)
        assertEquals(EventLifecycleState.IDLE, stopped.lifecycleState)
        assertEquals(FrequencyTrackingState.IDLE, stopped.trackingSnapshot.state)
        assertNull(stopped.trackingSnapshot.trackedFrequencyHz)
        assertTrue(source.stopCount.get() >= 1)

        // Reset diagnostics keeps clean inactive baseline
        engine.resetDiagnostics()
        assertFalse(engine.eventEngineState.value.isActive)
        assertEquals(0, engine.eventEngineState.value.totalDetectedEvents)
    }

    // Scenario 32: Coroutine scope cancellation shuts down stream safely without leaks or crashes
    @Test
    fun `scenario 32 - coroutine scope cancellation terminates event tracking cleanly without exceptions`() = runBlocking {
        val frames = buildTwoEventStreamFrames()
        val source = ScriptedFrameAudioInputSource(frames = frames, frameDelayMs = 5L, loopSilenceAtEnd = true)
        val customScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = LiveAudioEngine(
            inputSource = source,
            engineScope = customScope
        )
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        engine.requestStartCapture()

        withTimeout(4000) {
            while (!engine.eventEngineState.value.isActive) {
                delay(10)
            }
        }
        // Cancel external coroutine scope abruptly
        customScope.cancel()
        delay(50)
        // Subsequent stopCapture must succeed cleanly without throwing
        engine.stopCapture(lifecycleInterrupted = true)
        assertFalse(engine.eventEngineState.value.isActive)
        assertTrue(source.stopCount.get() >= 1)
    }

    // Scenario 33: Minimal Persian RTL AudioEventMonitorCard & MicrophoneCalibrationScreen integration + disposal cleanup
    @Test
    fun `scenario 33 - AudioEventMonitorCard and MicrophoneCalibrationScreen render Phase 2-C telemetry without note names and stop on disposal`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        // Part A: Direct card verification (valid event vs inactive, zero note/Santur claims)
        val processor = AudioEventProcessor()
        val analyzer = YinFrequencyAnalyzer()
        var eventState = AudioEventEngineState.inactive()
        for (frame in buildTwoEventStreamFrames()) {
            eventState = processor.processFrame(frame, analyzer.analyzeFrame(frame))
        }

        var shownState by mutableStateOf(eventState)
        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                AudioEventMonitorCard(state = shownState)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("mic_event_monitor_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_count_value").assertTextContains("۲", substring = true)
        composeTestRule.onNodeWithTag("mic_event_tracked_hz_value").assertTextContains("۴۴۰.", substring = true)
        composeTestRule.onNodeWithTag("mic_event_lifecycle_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_attack_status").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_start_time_value").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_duration_value").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_stability_value").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_event_reliability_value").assertIsDisplayed()

        // Ensure zero musical note names or Santur Dastgah strings leak into tracked Hz readout
        val trackedText = composeTestRule.onNodeWithTag("mic_event_tracked_hz_value").fetchSemanticsNode().config.toString()
        assertFalse(trackedText.contains("A4"))
        assertFalse(trackedText.contains("لا"))
        assertFalse(trackedText.contains("شور"))

        // Switch to inactive -> must display "— هرتز"
        shownState = AudioEventEngineState.inactive()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mic_event_tracked_hz_value").assertTextContains("— هرتز", substring = true)
    }

    @Test
    fun `scenario 33b - MicrophoneCalibrationScreen shows AudioEventMonitorCard live and cleans up on disposal`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        val source = ScriptedFrameAudioInputSource(
            frames = buildTwoEventStreamFrames(),
            frameDelayMs = 3L,
            loopSilenceAtEnd = true
        )
        val engine = LiveAudioEngine(inputSource = source)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        var showScreen by mutableStateOf(true)
        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                if (showScreen) {
                    val rec by engine.recordingState.collectAsState()
                    val diag by engine.signalDiagnostics.collectAsState()
                    val freq by engine.frequencyAnalysis.collectAsState()
                    val ev by engine.eventEngineState.collectAsState()
                    val perm by engine.permissionState.collectAsState()

                    MicrophoneCalibrationScreen(
                        recordingState = rec,
                        signalDiagnostics = diag,
                        frequencyAnalysis = freq,
                        eventEngineState = ev,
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

        composeTestRule.waitUntil(timeoutMillis = 6000) {
            engine.eventEngineState.value.totalDetectedEvents >= 1
        }

        composeTestRule.onNodeWithTag("mic_calibration_screen")
            .performScrollToNode(hasTestTag("mic_event_monitor_card"))
        composeTestRule.onNodeWithTag("mic_event_monitor_card").assertIsDisplayed()

        // Disposal must immediately stop capture and deactivate Phase 2-C state
        showScreen = false
        composeTestRule.waitForIdle()
        assertFalse(engine.eventEngineState.value.isActive)
        assertEquals(EventLifecycleState.IDLE, engine.eventEngineState.value.lifecycleState)
        assertTrue(source.stopCount.get() >= 1)
    }
}
