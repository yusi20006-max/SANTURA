package com.example.santuracademy.app

import android.content.Context
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.practice.PracticeInstrumentSnapshot
import com.example.santuracademy.progress.InstrumentSnapshotRecord
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Phase 4-C end-to-end persistence proof: the instrument snapshot that is written to Room when a
 * practice session finishes is the one pinned when the session started — not a profile lookup
 * performed at save time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4CPracticeSessionSnapshotPersistenceRobolectricTest {

    private suspend fun awaitMainWork(condition: suspend () -> Boolean) {
        var attempts = 0
        while (!condition() && attempts < 150) {
            delay(20)
            shadowOf(Looper.getMainLooper()).idle()
            attempts++
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `finishing a practice session persists the instrument snapshot pinned when the session started`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(context = context, useInMemoryDatabase = true)
        val store = ViewModelStore()
        try {
            container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
            val learner = container.learnerProfileRepository.createLearner(
                displayName = "نگار",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val viewModel = ViewModelProvider(store, SanturAcademyViewModel.Factory(container))[SanturAcademyViewModel::class.java]

            // Both StateFlows are WhileSubscribed: subscribe first, then pump the main looper.
            var learnerReady = false
            var profileReady = false
            val learnerJob = launch { viewModel.activeLearner.collect { learnerReady = it != null } }
            val profileJob = launch {
                viewModel.activeGovernedInstrumentProfile.collect { profileReady = it != null }
            }
            awaitMainWork { learnerReady && profileReady }
            learnerJob.cancel()
            profileJob.cancel()
            assertTrue("Active learner and instrument profile must resolve", learnerReady && profileReady)

            viewModel.configureStandalonePractice()
            val pinned = container.practiceSessionController.uiState.value.instrumentSnapshot
            assertNotNull("Session must pin the active instrument profile at configure time", pinned)

            viewModel.startPracticeSession()
            viewModel.incrementPracticeRepetition()
            viewModel.finishPracticeSession()
            awaitMainWork {
                container.practiceSessionController.uiState.value.sessionSaved &&
                    container.progressRepository.observePracticeSessions(learner.learnerId).first().isNotEmpty()
            }

            val sessions = container.progressRepository.observePracticeSessions(learner.learnerId).first()
            assertEquals(1, sessions.size)
            val snapshot = sessions.single().instrumentSnapshot
            assertNotNull("Saved session must carry the pinned snapshot", snapshot)
            assertEquals(pinned!!.profileId, snapshot!!.profileId)
            assertEquals(pinned.profileNameFa, snapshot.profileNameFa)
            assertEquals(pinned.profileVersion, snapshot.profileVersion)
            assertEquals(pinned.category.name, snapshot.category)
            assertEquals(pinned.validationStatus.name, snapshot.validationStatus)
            assertEquals(InstrumentSnapshotRecord.SCHEMA_VERSION_V1, snapshot.schemaVersion)
            assertEquals(1, sessions.single().repetitionCount)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }

    @Test
    fun `changing the instrument profile mid-session keeps the original snapshot on the saved record`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(context = context, useInMemoryDatabase = true)
        val store = ViewModelStore()
        try {
            container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
            val learner = container.learnerProfileRepository.createLearner(
                displayName = "آرش",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
            val viewModel = ViewModelProvider(store, SanturAcademyViewModel.Factory(container))[SanturAcademyViewModel::class.java]

            var profileReady = false
            val profileJob = launch {
                viewModel.activeGovernedInstrumentProfile.collect { profileReady = it != null }
            }
            awaitMainWork { profileReady }
            profileJob.cancel()
            assertTrue(profileReady)

            viewModel.configureStandalonePractice()
            val pinnedAtStart = container.practiceSessionController.uiState.value.instrumentSnapshot
            assertNotNull(pinnedAtStart)

            viewModel.startPracticeSession()
            viewModel.incrementPracticeRepetition()

            // An external profile change arrives while the session is RUNNING: the controller must
            // keep the pinned snapshot and only flag the change.
            val replacement = PracticeInstrumentSnapshot(
                profileId = "replacement_profile",
                profileNameFa = "پروفایل جایگزین",
                profileVersion = 9,
                category = InstrumentProfileCategory.USER_CUSTOM,
                validationStatus = ExpertValidationStatus.DRAFT
            )
            container.practiceSessionController.notifyExternalInstrumentProfileChanged(replacement)
            assertTrue(
                container.practiceSessionController.uiState.value.activeProfileChangedMidSession
            )
            assertEquals(
                pinnedAtStart!!.profileId,
                container.practiceSessionController.uiState.value.instrumentSnapshot!!.profileId
            )

            viewModel.finishPracticeSession()
            awaitMainWork {
                container.practiceSessionController.uiState.value.sessionSaved &&
                    container.progressRepository.observePracticeSessions(learner.learnerId).first().isNotEmpty()
            }

            val sessions = container.progressRepository.observePracticeSessions(learner.learnerId).first()
            assertEquals(1, sessions.size)
            val snapshot = sessions.single().instrumentSnapshot
            assertNotNull(snapshot)
            assertEquals(
                "Saved record must keep the snapshot captured at session start",
                pinnedAtStart.profileId,
                snapshot!!.profileId
            )
            assertEquals(pinnedAtStart.profileNameFa, snapshot.profileNameFa)
            assertEquals(pinnedAtStart.profileVersion, snapshot.profileVersion)
            assertTrue(snapshot.profileId != replacement.profileId)
        } finally {
            store.clear()
            container.metronomeEngine.stop()
            container.database.close()
        }
    }
}
