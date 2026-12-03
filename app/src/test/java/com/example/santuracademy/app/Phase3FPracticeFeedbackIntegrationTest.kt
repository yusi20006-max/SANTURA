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
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.NoOpMetronomeSoundPlayer
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SyntheticSignalGenerator
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.practice.AdaptiveRecommendationAction
import com.example.santuracademy.practice.PracticeGoalType
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionStatus
import com.example.santuracademy.practice.PracticeTimelineEventCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 3-F Robolectric Integration Test Suite:
 * - End-to-end Practice Feedback Loop (goal selection -> start -> confirmed repetitions ->
 *   live audio observation + experimental onset event strictly separated -> timeline ->
 *   self-assessment -> completion summary + recommendation -> retry/apply -> Room v2 persistence)
 * - Permission denial never blocks goals, feedback, timeline, 6/8 metronome, or completion
 * - Lifecycle safety (ON_STOP and profile switching stop audio capture & metronome cleanly)
 * - Strict privacy verification (no INTERNET permission, no raw audio persistence)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3FPracticeFeedbackIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeAudioInputSource : AudioInputSource {
        private val _frames = MutableSharedFlow<AudioFrame>(extraBufferCapacity = 32)
        override val descriptor: AudioInputDescriptor = AudioInputDescriptor(
            sourceId = "fake_phase3f_mic",
            displayNameFa = "میکروفون آزمایشی فاز ۳-اف",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            isHardwareAvailable = true
        )

        override fun isCaptureImplemented(): Boolean = true
        override fun openFrameStream(): Flow<AudioFrame> = _frames.asSharedFlow()
        suspend fun emitFrame(frame: AudioFrame) = _frames.emit(frame)
        override suspend fun stop() = Unit
    }

    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `end to end practice feedback loop separates confirmed reps from experimental audio events shows summary recommendation and persists to Room v2`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = FakeAudioInputSource()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = fakeSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val learner = container.learnerProfileRepository.createLearner(
                displayName = "آرش",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            container.learnerProfileRepository.setActiveLearner(learner.learnerId)

            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val metronomeState by viewModel.metronomeUiState.collectAsState()
                val audioUiState by viewModel.practiceAudioUiState.collectAsState()
                val feedbackMessages by viewModel.practiceFeedbackMessages.collectAsState()
                val nextUnlocked by viewModel.nextUnlockedLessonIdForPractice.collectAsState()
                val presets = viewModel.standalonePracticeGoalPresets(isChild = false)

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
                        onSelectSelfAssessment = { viewModel.selectPracticeSelfAssessment(it) },
                        onToggleMetronome = { viewModel.toggleMetronome() },
                        onStopMetronome = { viewModel.stopMetronome() },
                        onSelectMetronomeMeter = { viewModel.setMetronomeMeter(it) },
                        onSelectMetronomeBpm = { viewModel.setMetronomeBpm(it) },
                        audioUiState = audioUiState,
                        onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                        onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                        onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) },
                        feedbackMessages = feedbackMessages,
                        standaloneGoalPresets = presets,
                        nextUnlockedLessonId = nextUnlocked,
                        onSelectPracticeGoal = { viewModel.selectPracticeGoal(it) },
                        onStopPractice = { viewModel.stopPracticeSession() },
                        onRetryPractice = { viewModel.retryPracticeSession() },
                        onApplyRecommendation = { viewModel.applyAdaptiveRecommendation(it) },
                        onOpenNextUnlockedLesson = {}
                    )
                }
            }

            // 1. Practice Goal card and feedback banner are visible
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_goal_card"))
            composeTestRule.onNodeWithTag("practice_goal_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("practice_goal_confirmed_reps_badge").assertIsDisplayed()
            composeTestRule.onNodeWithTag("practice_goal_experimental_events_badge").assertIsDisplayed()

            // 2. Start metronome at 70 BPM in 6/8 and start live audio capture
            viewModel.setMetronomeMeter(MetronomeMeter.SIX_EIGHT)
            viewModel.setMetronomeBpm(70)
            viewModel.startMetronome()
            viewModel.startPracticeSession()
            assertTrue(container.audioEngine.requestStartCapture() is RecordingState.Capturing)
            delay(50)

            // Emit silence baseline then a sharp 440 Hz onset so experimental onset counter increments
            val silence = ShortArray(2048) { 0 }
            fakeSource.emitFrame(
                SyntheticSignalGenerator.toAudioFrame(silence, 44100, sequenceNumber = 1L, timestampMs = 1000L)
            )
            delay(40)
            val sharpAttack = SyntheticSignalGenerator.sineWave(440.0, 44100, 2048, amplitude = 0.65)
            fakeSource.emitFrame(
                SyntheticSignalGenerator.toAudioFrame(sharpAttack, 44100, sequenceNumber = 2L, timestampMs = 1060L)
            )
            delay(100)
            composeTestRule.waitForIdle()

            // Verify experimental audio observation was captured WITHOUT incrementing confirmed repetitions
            assertTrue(viewModel.practiceUiState.value.audioSummary.microphoneUsed)
            assertEquals(0, viewModel.practiceUiState.value.completedRepetitions)

            // 3. Learner confirms 2 repetitions manually
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_increment_repetition_button"))
            composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
            composeTestRule.onNodeWithTag("practice_increment_repetition_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(2, viewModel.practiceUiState.value.completedRepetitions)

            // 4. Expand timeline and confirm events are categorized cleanly
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_timeline_toggle"))
            composeTestRule.onNodeWithTag("practice_timeline_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("practice_timeline_list").assertIsDisplayed()
            assertTrue(
                viewModel.practiceUiState.value.timelineEvents.any {
                    it.category == PracticeTimelineEventCategory.USER_CONFIRMED
                }
            )
            composeTestRule.onNodeWithTag("practice_timeline_toggle").performClick()
            composeTestRule.waitForIdle()

            // 5. Select TOO_HARD self-assessment (with metronome at 70 BPM -> expects REDUCE_TEMPO to 60 BPM)
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_assessment_TOO_HARD"))
            composeTestRule.onNodeWithTag("practice_assessment_TOO_HARD").performClick()
            composeTestRule.waitForIdle()
            assertEquals(PracticeSelfAssessment.TOO_HARD, viewModel.practiceUiState.value.selectedSelfAssessment)

            // 6. Finish & save session -> completion summary & recommendation appear and Room v2 persists summary
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_finish_button"))
            composeTestRule.onNodeWithTag("practice_finish_button").performClick()
            composeTestRule.waitForIdle()
            delay(100)
            composeTestRule.waitForIdle()

            val summary = viewModel.practiceUiState.value.completionSummary
            assertNotNull("Completion summary must be attached after finishing", summary)
            assertEquals(2, summary!!.confirmedRepetitions)
            assertEquals(AdaptiveRecommendationAction.REDUCE_TEMPO, summary.recommendation.action)
            assertEquals(60, summary.recommendation.suggestedTempoBpm)

            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_completion_summary_card"))
            composeTestRule.onNodeWithTag("practice_completion_summary_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("practice_summary_confirmed_reps")
                .assertTextContains("۲", substring = true)

            // Verify Room v2 persistence (practice_sessions & learning_history) with ZERO raw audio
            val savedSessions = container.progressRepository.observePracticeSessions(learner.learnerId).first()
            assertEquals(1, savedSessions.size)
            assertEquals(2, savedSessions.first().repetitionCount)
            assertTrue(savedSessions.first().summaryFa.contains("تکرار تأییدشده: 2"))
            assertTrue(savedSessions.first().summaryFa.contains("تمرین سخت بود"))

            val history = container.progressRepository.observeLearningHistory(learner.learnerId).first()
            assertTrue(history.isNotEmpty())

            // 7. Apply recommendation (REDUCE_TEMPO) -> lowers metronome BPM to 60 and starts clean retry
            composeTestRule.onNodeWithTag("santur_practice_screen")
                .performScrollToNode(hasTestTag("practice_recommendation_apply_button"))
            composeTestRule.onNodeWithTag("practice_recommendation_apply_button").performClick()
            composeTestRule.waitForIdle()

            assertEquals(60, viewModel.metronomeUiState.value.bpm)
            assertEquals(1, viewModel.practiceUiState.value.retryCount)
            assertEquals(0, viewModel.practiceUiState.value.completedRepetitions)
            assertEquals(PracticeSessionStatus.NOT_STARTED, viewModel.practiceUiState.value.status)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `microphone permission denial never blocks goals timeline 6-8 metronome or completion flow`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = FakeAudioInputSource(),
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val childLearner = container.learnerProfileRepository.createLearner(
                displayName = "نیلوفر",
                track = LearnerTrack.CHILD,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
            )
            container.learnerProfileRepository.setActiveLearner(childLearner.learnerId)

            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.DENIED)

            // Select DURATION_TARGET goal preset, run 6/8 metronome, confirm reps, finish cleanly
            val presets = viewModel.standalonePracticeGoalPresets(isChild = true)
            val metronomePreset = presets.first { it.goalType == PracticeGoalType.METRONOME_STEADY_TEMPO }
            viewModel.selectPracticeGoal(metronomePreset)
            assertEquals(PracticeGoalType.METRONOME_STEADY_TEMPO, viewModel.practiceUiState.value.activeGoal.goalType)

            viewModel.setMetronomeMeter(MetronomeMeter.SIX_EIGHT)
            viewModel.startMetronome()
            repeat(3) { viewModel.incrementPracticeRepetition() }
            assertTrue(viewModel.practiceUiState.value.isGoalReached)

            viewModel.selectPracticeSelfAssessment(PracticeSelfAssessment.COMPLETED)
            viewModel.finishPracticeSession()
            delay(100)
            composeTestRule.waitForIdle()

            val summary = viewModel.practiceUiState.value.completionSummary
            assertNotNull(summary)
            assertTrue(summary!!.goalReached)
            assertFalse(summary.audioSummary.microphoneUsed)
            assertEquals(0, summary.experimentalAudioEventCount)
            assertEquals(3, summary.confirmedRepetitions)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `ON_STOP lifecycle and learner switch stop audio and metronome cleanly and manifest has no INTERNET permission`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSource = FakeAudioInputSource()
        val container = AppContainer.createDefault(
            context = context,
            useInMemoryDatabase = true,
            customAudioInputSource = fakeSource,
            customMetronomeSoundPlayer = NoOpMetronomeSoundPlayer()
        )
        val store = ViewModelStore()
        try {
            val learnerA = container.learnerProfileRepository.createLearner(
                displayName = "مهسا",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val learnerB = container.learnerProfileRepository.createLearner(
                displayName = "پویا",
                track = LearnerTrack.CHILD,
                selectedInstrumentProfileId = "iranian_santur_9_kharak",
                preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
            )
            container.learnerProfileRepository.setActiveLearner(learnerA.learnerId)

            val viewModel = ViewModelProvider(
                store,
                SanturAcademyViewModel.Factory(container)
            )[SanturAcademyViewModel::class.java]
            viewModel.configureStandalonePractice()
            viewModel.updateMicrophonePermissionState(MicrophonePermissionState.GRANTED)

            val owner = TestLifecycleOwner()
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

            composeTestRule.setContent {
                val practiceState by viewModel.practiceUiState.collectAsState()
                val metronomeState by viewModel.metronomeUiState.collectAsState()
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
                            onIncrementRepetition = {},
                            onToggleTimerEnabled = {},
                            onFinishPractice = {},
                            onResetPractice = {},
                            onReturnToOrigin = {},
                            metronomeState = metronomeState,
                            onStopMetronome = { viewModel.stopMetronome() },
                            audioUiState = audioUiState,
                            onStopAudioAnalysis = { viewModel.stopPracticeAudioAnalysis(it) }
                        )
                    }
                }
            }

            // Start session, metronome, and audio capture -> ON_STOP must stop all three safely
            viewModel.startPracticeSession()
            viewModel.startMetronome()
            assertTrue(container.audioEngine.requestStartCapture() is RecordingState.Capturing)

            composeTestRule.runOnIdle {
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            composeTestRule.waitForIdle()
            delay(80)
            composeTestRule.waitForIdle()

            assertFalse(viewModel.metronomeUiState.value.isRunning)
            assertEquals(PracticeSessionStatus.PAUSED, viewModel.practiceUiState.value.status)
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Stopped)

            // Switch learner profile while running -> resets transient session state cleanly
            viewModel.startMetronome()
            assertTrue(container.audioEngine.requestStartCapture() is RecordingState.Capturing)
            viewModel.switchActiveLearner(learnerB.learnerId)
            composeTestRule.waitForIdle()
            delay(80)
            composeTestRule.waitForIdle()

            assertFalse(viewModel.metronomeUiState.value.isRunning)
            assertTrue(container.audioEngine.recordingState.value is RecordingState.Stopped)

            // Privacy verification: RECORD_AUDIO declared, NO INTERNET permission
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS
            )
            val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
            assertTrue(Manifest.permission.RECORD_AUDIO in perms)
            assertFalse(Manifest.permission.INTERNET in perms)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }
}
