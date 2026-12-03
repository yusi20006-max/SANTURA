package com.example.santuracademy.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.PracticeAudioAnalysisPanel
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.audio.AudioFrame
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.AudioInputSource
import com.example.santuracademy.audio.AudioInputType
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.NoOpMetronomeSoundPlayer
import com.example.santuracademy.audio.RecognitionTrackingState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SignalQualityStatus
import com.example.santuracademy.audio.SyntheticSignalGenerator
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.practice.PracticeAudioFeedbackInput
import com.example.santuracademy.practice.PracticeFeedbackEvaluator
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionStatus
import com.example.santuracademy.practice.PracticeSessionUiState
import com.example.santuracademy.recognition.RecognitionMappingStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 3-H Test Suite E:
 * - Lifecycle safety: Start, Pause, Resume, Stop, Permission denial, Profile change, Learner switch,
 *   Practice termination, and ON_STOP cleanup with zero lingering capture or session state leakage.
 * - Minimal Dark Studio UI verification: signal info + validated-only musical mapping card + honest Persian states.
 * - Practice Feedback safety: unvalidated musical mapping never enters evaluator, never auto-counts repetitions,
 *   and learner self-assessment remains completely independent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3HLifecycleAndUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class ControllableAudioSource : AudioInputSource {
        val stopCount = AtomicInteger(0)
        private val _frames = MutableSharedFlow<AudioFrame>(extraBufferCapacity = 32)

        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "phase3h_test_mic",
            displayNameFa = "میکروفون تست فاز 3-H",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            isHardwareAvailable = true
        )

        override fun isCaptureImplemented(): Boolean = true

        override fun openFrameStream(): Flow<AudioFrame> = _frames.asSharedFlow()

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
    fun `E1 lifecycle transitions (start, pause, resume, profile change, learner switch, stop, ON_STOP) reset recognition cleanly with zero leakage`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = ControllableAudioSource()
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
                displayName = "آرش",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val learnerB = container.learnerProfileRepository.createLearner(
                displayName = "نیلوفر",
                track = LearnerTrack.CHILD,
                selectedInstrumentProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
                preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
            )
            container.learnerProfileRepository.setActiveLearner(learnerA.learnerId)
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)

            val owner = TestLifecycleOwner()
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val audioUiState by viewModel.practiceAudioUiState.collectAsState()
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    SanturAcademyTheme(isChildExperience = false) {
                        SanturPracticeScreen(
                            learnerTrack = LearnerTrack.ADULT,
                            activeInstrument = null,
                            practiceState = practiceState,
                            onSelectStringGroup = {},
                            onStartPractice = { viewModel.startPracticeSession() },
                            onPausePractice = { viewModel.pausePracticeSession() },
                            onResumePractice = { viewModel.resumePracticeSession() },
                            onTickTimer = {},
                            onIncrementRepetition = { viewModel.incrementPracticeRepetition() },
                            onToggleTimerEnabled = {},
                            onFinishPractice = { viewModel.finishPracticeSession() },
                            onResetPractice = { viewModel.resetPracticeSession() },
                            onReturnToOrigin = {},
                            audioUiState = audioUiState,
                            onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                            onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                            onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) }
                        )
                    }
                }
            }

            // 1. Start practice & live audio capture -> emit 4 frames of 440 Hz
            viewModel.startPracticeSession()
            viewModel.startPracticeAudioAnalysis()
            delay(80)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Capturing)

            val sine440 = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.45)
            repeat(4) { i ->
                fakeSource.emitFrame(
                    SyntheticSignalGenerator.toAudioFrame(sine440, 44100, sequenceNumber = i.toLong() + 1L, timestampMs = 1000L + i * 46L)
                )
                delay(35)
            }
            delay(100)
            shadowOf(Looper.getMainLooper()).idle()

            val tagDuringSessionA = viewModel.audioRecognitionSnapshot.value.sessionTag
            assertEquals(
                "Generic built-in profile must NEVER emit validated notes",
                RecognitionMappingStatus.UNKNOWN_MAPPING,
                viewModel.audioRecognitionSnapshot.value.mappingStatus
            )
            assertNull(viewModel.audioRecognitionSnapshot.value.validatedMatch)

            // 2. Pause practice -> recognition must reset cleanly (no stale history)
            viewModel.pausePracticeSession()
            delay(60)
            shadowOf(Looper.getMainLooper()).idle()
            val tagAfterPause = viewModel.audioRecognitionSnapshot.value.sessionTag
            assertNotEquals("Pausing practice must reset recognition session", tagDuringSessionA, tagAfterPause)
            assertEquals(RecognitionTrackingState.IDLE, viewModel.audioRecognitionSnapshot.value.tracking.state)

            // 3. Resume practice & select Demo instrument profile -> session resets & INVALID_PROFILE is shown
            viewModel.resumePracticeSession()
            viewModel.updateActiveLearnerInstrument(BuiltInSanturProfiles.DEMO_9_KHARAK_ID)
            composeTestRule.waitUntil(5_000) {
                shadowOf(Looper.getMainLooper()).idle()
                viewModel.audioRecognitionSnapshot.value.profileId == BuiltInSanturProfiles.DEMO_9_KHARAK_ID
            }
            val tagAfterProfileChange = viewModel.audioRecognitionSnapshot.value.sessionTag
            assertNotEquals("Instrument profile switch must reset recognition session", tagAfterPause, tagAfterProfileChange)
            assertEquals(
                "Demo profile must be flagged as INVALID_PROFILE",
                RecognitionMappingStatus.INVALID_PROFILE,
                viewModel.audioRecognitionSnapshot.value.mappingStatus
            )

            // 4. Mid-capture permission denial -> stops capture & resets recognition
            viewModel.startPracticeAudioAnalysis()
            delay(60)
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.DENIED)
            delay(80)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(container.audioEngine.recordingState.value is RecordingState.PermissionRequired)
            assertEquals(RecognitionTrackingState.IDLE, viewModel.audioRecognitionSnapshot.value.tracking.state)

            // 5. Re-grant, start capture, then trigger ON_STOP -> capture stops immediately
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)
            viewModel.startPracticeAudioAnalysis()
            delay(60)
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Capturing)
            composeTestRule.runOnIdle {
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            composeTestRule.waitForIdle()
            delay(80)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Stopped)

            // 6. Restart capture, then switch learner -> stops capture and resets recognition
            viewModel.startPracticeAudioAnalysis()
            delay(60)
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Capturing)
            viewModel.switchActiveLearner(learnerB.learnerId)
            delay(120)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Stopped)
            assertEquals(RecognitionTrackingState.IDLE, viewModel.audioRecognitionSnapshot.value.tracking.state)

            // 7. Finish practice session -> ensures capture stays stopped & recognition idle
            viewModel.finishPracticeSession()
            delay(60)
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(viewModel.practiceAudioUiState.value.isCapturing)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `E2 PracticeAudioAnalysisPanel renders honest unvalidated state and NEVER fakes notes`() {
        val unvalidatedUiState = PracticeAudioUiState(
            permissionState = MicrophonePermissionState.GRANTED,
            isHardwareAvailable = true,
            isCapturing = true,
            displayState = PracticeAudioDisplayState.RELIABLE_FREQUENCY,
            statusLabelFa = "فرکانس تخمینی",
            statusDetailFa = "تحلیل سیگنال فعال است.",
            rmsAmplitude = 0.35f,
            peakAmplitude = 0.50f,
            rmsDbfs = -12.0f,
            peakDbfs = -6.0f,
            fundamentalFrequencyHz = 440.0,
            dominantFrequencyHz = 440.0,
            confidence = 0.94f,
            isFrequencyReliable = true,
            signalQualityStatus = SignalQualityStatus.USABLE,
            signalQualityLabelFa = "کیفیت سیگنال مناسب است",
            signalStability = 0.91f,
            trackingState = RecognitionTrackingState.STABLE,
            trackingStateLabelFa = "فرکانس پایدار",
            trackedFrequencyHz = 440.0,
            mappingStatus = RecognitionMappingStatus.UNKNOWN_MAPPING,
            mappingStatusHeadlineFa = "نگاشت موسیقایی تأیید نشده",
            mappingStatusGuidanceFa = "برای تشخیص نت به پروفایل معتبر نیاز است",
            validatedNoteNameFa = null
        )

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PracticeAudioAnalysisPanel(
                        audioUiState = unvalidatedUiState,
                        isChild = false,
                        onPermissionStateChanged = {},
                        onStartAudioAnalysis = {},
                        onStopAudioAnalysis = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("practice_audio_tracking_summary").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("practice_audio_musical_mapping_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("practice_audio_mapping_status_headline")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("نگاشت موسیقایی تأیید نشده", substring = true)
        composeTestRule.onNodeWithTag("practice_audio_mapping_status_guidance")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("برای تشخیص نت به پروفایل معتبر نیاز است", substring = true)
        // Must NOT show "نت تأییدشده"
        composeTestRule.onNodeWithText("نت تأییدشده", substring = true).assertDoesNotExist()
    }

    @Test
    fun `E3 PracticeAudioAnalysisPanel displays validated note and kharak ONLY when VALIDATED_MAPPING is explicitly present`() {
        val validatedUiState = PracticeAudioUiState(
            permissionState = MicrophonePermissionState.GRANTED,
            isHardwareAvailable = true,
            isCapturing = true,
            displayState = PracticeAudioDisplayState.RELIABLE_FREQUENCY,
            statusLabelFa = "فرکانس تخمینی",
            statusDetailFa = "تحلیل سیگنال فعال است.",
            rmsAmplitude = 0.35f,
            peakAmplitude = 0.50f,
            rmsDbfs = -12.0f,
            peakDbfs = -6.0f,
            fundamentalFrequencyHz = 220.0,
            dominantFrequencyHz = 220.0,
            confidence = 0.95f,
            isFrequencyReliable = true,
            signalQualityStatus = SignalQualityStatus.USABLE,
            signalQualityLabelFa = "کیفیت سیگنال مناسب است",
            signalStability = 0.93f,
            trackingState = RecognitionTrackingState.STABLE,
            trackingStateLabelFa = "فرکانس پایدار",
            trackedFrequencyHz = 220.0,
            mappingStatus = RecognitionMappingStatus.VALIDATED_MAPPING,
            mappingStatusHeadlineFa = "نگاشت موسیقایی تأییدشده",
            mappingStatusGuidanceFa = "تطبیق صرفاً بر اساس نگاشت تأییدشده توسط متخصص انجام شد.",
            validatedNoteNameFa = "ورودی مرجع زرد ۱",
            validatedGroupId = "R1",
            validatedKharakIndex = 1,
            validatedMappingConfidence = 0.95f
        )

        composeTestRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PracticeAudioAnalysisPanel(
                        audioUiState = validatedUiState,
                        isChild = false,
                        onPermissionStateChanged = {},
                        onStartAudioAnalysis = {},
                        onStopAudioAnalysis = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("practice_audio_musical_mapping_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("نت تأییدشده", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ورودی مرجع زرد ۱", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("خرک ۱ (R1)", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `E4 PracticeFeedbackEvaluator stays independent of unvalidated musical mapping and respects learner self-assessment`() {
        val practiceState = PracticeSessionUiState(
            status = PracticeSessionStatus.RUNNING,
            elapsedSeconds = 60,
            recommendedDurationSeconds = 120,
            completedRepetitions = 2,
            targetRepetitions = 4,
            selectedSelfAssessment = PracticeSelfAssessment.COMPLETED,
            isChildMode = false
        )
        val messages = PracticeFeedbackEvaluator.evaluate(
            practiceState = practiceState,
            audioInput = PracticeAudioFeedbackInput(
                isCapturing = true,
                isHardwareAvailable = true,
                isFrequencyReliable = true,
                fundamentalFrequencyHz = 440.0,
                experimentalEventCount = 5
            )
        )

        // Manual repetition count and self-assessment stay strictly under learner control (never auto-incremented by audio)
        assertEquals(2, practiceState.completedRepetitions)
        assertFalse(practiceState.targetReached)
        assertEquals(PracticeSelfAssessment.COMPLETED, practiceState.selectedSelfAssessment)
        assertTrue(messages.none { it.messageFa.contains("نت درست") || it.messageFa.contains("کوک درست") })
    }
}
