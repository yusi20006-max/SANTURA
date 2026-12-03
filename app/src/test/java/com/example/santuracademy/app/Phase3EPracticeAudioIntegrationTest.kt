package com.example.santuracademy.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.audio.AudioFrame
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.AudioInputSource
import com.example.santuracademy.audio.AudioInputType
import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.LiveAudioEngine
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.NoOpMetronomeSoundPlayer
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SyntheticSignalGenerator
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3EPracticeAudioIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class ControllableAudioInputSource(
        private val hardwareAvailable: Boolean = true
    ) : AudioInputSource {
        val openCount = AtomicInteger(0)
        val stopCount = AtomicInteger(0)
        private val _frames = MutableSharedFlow<AudioFrame>(extraBufferCapacity = 32)

        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "fake_test_mic",
            displayNameFa = "میکروفون آزمایشی کنترل‌پذیر",
            inputType = if (hardwareAvailable) AudioInputType.DEVICE_MICROPHONE else AudioInputType.UNAVAILABLE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            isHardwareAvailable = hardwareAvailable
        )

        override fun isCaptureImplemented(): Boolean = true

        override fun openFrameStream(): Flow<AudioFrame> {
            openCount.incrementAndGet()
            return _frames.asSharedFlow()
        }

        suspend fun emitFrame(frame: AudioFrame) {
            _frames.emit(frame)
        }

        override suspend fun stop() {
            stopCount.incrementAndGet()
        }
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `permission denial and permanent denial never crash and normal practice plus 6-8 metronome continue working`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = ControllableAudioInputSource()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = fakeSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.DENIED)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val metronomeState by viewModel.metronomeUiState.collectAsState()
                val audioUiState by viewModel.practiceAudioUiState.collectAsState()
                SanturAcademyTheme(isChildExperience = false) {
                    SanturPracticeScreen(
                        learnerTrack = LearnerTrack.ADULT,
                        activeInstrument = null,
                        practiceState = practiceState,
                        onSelectStringGroup = { viewModel.selectPracticeStringGroup(it) },
                        onStartPractice = { viewModel.startPracticeSession() },
                        onPausePractice = { viewModel.pausePracticeSession() },
                        onResumePractice = { viewModel.resumePracticeSession() },
                        onTickTimer = { viewModel.syncPracticeTimer() },
                        onIncrementRepetition = { viewModel.incrementPracticeRepetition() },
                        onToggleTimerEnabled = { viewModel.togglePracticeTimerEnabled() },
                        onFinishPractice = { viewModel.finishPracticeSession() },
                        onResetPractice = { viewModel.resetPracticeSession() },
                        onReturnToOrigin = {},
                        metronomeState = metronomeState,
                        onToggleMetronome = { viewModel.toggleMetronome() },
                        onStopMetronome = { viewModel.stopMetronome() },
                        onSelectMetronomeMeter = { viewModel.setMetronomeMeter(it) },
                        audioUiState = audioUiState,
                        onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                        onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                        onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) }
                    )
                }
            }

            // 1. Practice repetition works completely without microphone permission
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_increment_repetition_button"))
            composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
            assertEquals(1, viewModel.practiceUiState.value.completedRepetitions)

            // 2. Offline 6/8 metronome works without microphone permission
            viewModel.setMetronomeMeter(MetronomeMeter.SIX_EIGHT)
            assertEquals(MetronomeMeter.SIX_EIGHT, viewModel.metronomeUiState.value.meter)

            // 3. Optional audio panel shows privacy notice & retry permission button cleanly
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_permission_button"))
            composeTestRule.onNodeWithTag("practice_audio_privacy_notice").assertIsDisplayed()
            composeTestRule.onNodeWithTag("practice_audio_permission_button").assertIsDisplayed()

            // 4. Permanently denied switches cleanly to Settings button without crashing
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.PERMANENTLY_DENIED)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_open_settings_button"))
            composeTestRule.onNodeWithTag("practice_audio_open_settings_button").assertIsDisplayed()
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `optional audio panel displays live level reliable 440 Hz unreliable noise reason clipping warning and experimental diagnostics`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = ControllableAudioInputSource()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = fakeSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val audioUiState by viewModel.practiceAudioUiState.collectAsState()
                SanturAcademyTheme(isChildExperience = false) {
                    SanturPracticeScreen(
                        learnerTrack = LearnerTrack.ADULT,
                        activeInstrument = null,
                        practiceState = practiceState,
                        onSelectStringGroup = {},
                        onStartPractice = {},
                        onPausePractice = {},
                        onResumePractice = {},
                        onTickTimer = {},
                        onIncrementRepetition = {},
                        onToggleTimerEnabled = {},
                        onFinishPractice = {},
                        onResetPractice = {},
                        onReturnToOrigin = {},
                        audioUiState = audioUiState,
                        onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                        onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                        onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) }
                    )
                }
            }

            // Start live capture
            val startState = container.audioEngine.requestStartCapture()
            assertTrue(startState is RecordingState.Capturing)
            delay(50)

            // Emit clean 440 Hz sine wave frame
            val sine440 = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.55)
            fakeSource.emitFrame(
                SyntheticSignalGenerator.toAudioFrame(sine440, 44100, sequenceNumber = 1L, timestampMs = 1000L)
            )
            delay(80)
            composeTestRule.waitForIdle()

            // Verify reliable frequency readout and level meter in UI
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_frequency_card"))
            composeTestRule.onNodeWithTag("practice_audio_level_meter").assertIsDisplayed()
            composeTestRule.onNodeWithTag("practice_audio_fundamental_hz")
                .assertIsDisplayed()
                .assertTextContains("۴۴۰", substring = true)

            // Expand technical diagnostics and verify experimental transient telemetry is displayed
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_diagnostics_toggle"))
            composeTestRule.onNodeWithTag("practice_audio_diagnostics_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("practice_audio_diagnostics_details").assertIsDisplayed()
            // Collapse again so live warning cards below remain easily reachable
            composeTestRule.onNodeWithTag("practice_audio_diagnostics_toggle").performClick()
            composeTestRule.waitForIdle()

            // Emit broadband noise -> must hide reliable frequency card and show honest unreliability reason
            val whiteNoise = SyntheticSignalGenerator.whiteNoise(2048, rmsAmplitude = 0.25, seed = 42L)
            fakeSource.emitFrame(
                SyntheticSignalGenerator.toAudioFrame(whiteNoise, 44100, sequenceNumber = 2L, timestampMs = 1050L)
            )
            delay(80)
            composeTestRule.waitForIdle()

            val noiseUiState = viewModel.practiceAudioUiState.first { !it.isFrequencyReliable && it.isCapturing }
            assertNull("Broadband noise must not produce a fabricated fundamental Hz", noiseUiState.fundamentalFrequencyHz)
            assertEquals(AudioUnreliabilityReason.EXCESSIVE_NOISE, noiseUiState.unreliabilityReason)

            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_unreliable_reason"))
            composeTestRule.onNodeWithTag("practice_audio_unreliable_reason").assertIsDisplayed()

            // Emit severe clipping -> must display clipping warning badge
            val clipped = ShortArray(2048) { i -> if ((i / 20) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
            fakeSource.emitFrame(
                SyntheticSignalGenerator.toAudioFrame(clipped, 44100, sequenceNumber = 3L, timestampMs = 1100L)
            )
            delay(80)
            composeTestRule.waitForIdle()

            val clipUiState = viewModel.practiceAudioUiState.first { it.clippingDetected }
            assertEquals(PracticeAudioDisplayState.CLIPPING, clipUiState.displayState)
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_audio_warning_badge"))
            composeTestRule.onNodeWithTag("practice_audio_warning_badge").assertIsDisplayed()

            container.audioEngine.stopCapture()
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `mid-session permission revocation duplicate start and repeated start-stop handle resources safely`() = runBlocking {
        val fakeSource = ControllableAudioInputSource()
        val engine = LiveAudioEngine(inputSource = fakeSource)

        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        val first = engine.requestStartCapture()
        assertTrue(first is RecordingState.Capturing)
        delay(50)
        assertEquals(1, fakeSource.openCount.get())

        // Duplicate start while already capturing must NOT create an overlapping capture session
        val duplicate = engine.requestStartCapture()
        assertTrue(duplicate is RecordingState.Capturing)
        delay(30)
        assertEquals("Duplicate start must not open a second stream", 1, fakeSource.openCount.get())

        // Mid-session permission revocation immediately stops capture and calls inputSource.stop()
        engine.updatePermissionState(MicrophonePermissionState.DENIED)
        delay(80)
        assertTrue(engine.recordingState.value is RecordingState.PermissionRequired)
        assertTrue("Revocation must stop underlying AudioInputSource", fakeSource.stopCount.get() >= 1)

        // Repeated start/stop cycles after re-granting permission cleanly release resources
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        val stopsBefore = fakeSource.stopCount.get()
        for (cycle in 1..3) {
            assertTrue(engine.requestStartCapture() is RecordingState.Capturing)
            engine.stopCapture(lifecycleInterrupted = false)
            assertTrue(engine.recordingState.value is RecordingState.Stopped)
        }
        assertEquals(stopsBefore + 3, fakeSource.stopCount.get())
    }

    @Test
    fun `ON_STOP lifecycle event and learner profile switch immediately stop active audio capture`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = ControllableAudioInputSource()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = fakeSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            val learnerA = container.learnerProfileRepository.createLearner(
                displayName = "سارا",
                track = LearnerTrack.CHILD,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
            )
            val learnerB = container.learnerProfileRepository.createLearner(
                displayName = "کیان",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            container.learnerProfileRepository.setActiveLearner(learnerA.learnerId)
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)

            val owner = TestLifecycleOwner()
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val audioUiState by viewModel.practiceAudioUiState.collectAsState()
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    SanturAcademyTheme(isChildExperience = true) {
                        SanturPracticeScreen(
                            learnerTrack = LearnerTrack.CHILD,
                            activeInstrument = null,
                            practiceState = practiceState,
                            onSelectStringGroup = {},
                            onStartPractice = {},
                            onPausePractice = {},
                            onResumePractice = {},
                            onTickTimer = {},
                            onIncrementRepetition = {},
                            onToggleTimerEnabled = {},
                            onFinishPractice = {},
                            onResetPractice = {},
                            onReturnToOrigin = {},
                            audioUiState = audioUiState,
                            onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                            onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                            onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) }
                        )
                    }
                }
            }

            // 1. Start capture, then trigger ON_STOP -> capture must stop immediately
            assertTrue(container.audioEngine.requestStartCapture() is RecordingState.Capturing)
            composeTestRule.runOnIdle {
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            composeTestRule.waitForIdle()
            delay(80)
            composeTestRule.waitForIdle()
            assertTrue(
                "ON_STOP must stop active capture cleanly (actual=${container.audioEngine.recordingState.value})",
                container.audioEngine.recordingState.value is RecordingState.Stopped
            )

            // 2. Restart capture, then switch learner profile -> capture must stop (zero cross-profile leak)
            assertTrue(container.audioEngine.requestStartCapture() is RecordingState.Capturing)
            viewModel.switchActiveLearner(learnerB.learnerId)
            composeTestRule.waitForIdle()
            delay(100)
            composeTestRule.waitForIdle()
            assertTrue(
                "Switching learner profile must stop active microphone capture (actual=${container.audioEngine.recordingState.value})",
                container.audioEngine.recordingState.value is RecordingState.Stopped
            )
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `hardware unavailable state is handled cleanly and manifest declares no INTERNET permission`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val unavailableSource = ControllableAudioInputSource(hardwareAvailable = false)
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = unavailableSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        try {
            val uiState = SanturAcademyViewModel.buildPracticeAudioUiState(
                recordingState = RecordingState.Idle,
                permissionState = MicrophonePermissionState.GRANTED,
                diagnostics = container.audioEngine.signalDiagnostics.value,
                frequency = container.audioEngine.frequencyAnalysis.value,
                events = container.audioEngine.eventEngineState.value,
                isHardwareAvailable = false
            )
            assertEquals(PracticeAudioDisplayState.AUDIO_UNAVAILABLE, uiState.displayState)
            assertFalse(uiState.isHardwareAvailable)

            // Verify privacy boundary: AndroidManifest declares RECORD_AUDIO and ZERO INTERNET permission
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS
            )
            val requestedPermissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
            assertTrue("RECORD_AUDIO must be declared", Manifest.permission.RECORD_AUDIO in requestedPermissions)
            assertFalse("INTERNET permission must NOT be declared (strict local-only privacy)", Manifest.permission.INTERNET in requestedPermissions)
            assertNotNull(uiState.statusDetailFa)
        } finally {
            container.database.close()
        }
    }
}
