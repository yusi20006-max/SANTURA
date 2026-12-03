package com.example.santuracademy

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.designsystem.ExperienceMode
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.parent.LocalParentDashboardService
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalPersistenceAndLearnerSeparationRobolectricTest {

    private lateinit var database: SanturAcademyDatabase
    private lateinit var learnerRepo: RoomLearnerProfileRepository
    private lateinit var progressRepo: RoomProgressRepository
    private lateinit var progressEngine: ProgressEngine
    private lateinit var parentService: LocalParentDashboardService

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = SanturAcademyDatabase.createInMemory(context)
        learnerRepo = RoomLearnerProfileRepository(database.learnerProfileDao())
        progressRepo = RoomProgressRepository(database.progressDao())
        progressEngine = ProgressEngine(progressRepo)
        parentService = LocalParentDashboardService(learnerRepo, progressEngine)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `child and adult profiles persist independently with separate preferences and progress`() = runTest {
        val child = learnerRepo.createLearner(
            displayName = "آریا",
            track = LearnerTrack.CHILD,
            selectedInstrumentProfileId = "iranian_santur_9_kharak"
        )
        val adult = learnerRepo.createLearner(
            displayName = "مهسا",
            track = LearnerTrack.ADULT,
            selectedInstrumentProfileId = "iranian_santur_9_kharak"
        )

        // Distinct IDs and progress references
        assertNotEquals(child.learnerId, adult.learnerId)
        assertNotEquals(child.progressReferenceId, adult.progressReferenceId)

        // Independent default preferences per track
        assertTrue(child.preferences.simplifiedLanguageEnabled)
        assertTrue(child.preferences.parentSummaryShortcutEnabled)
        assertFalse(child.preferences.showTechnicalMetadata)
        assertEquals(10, child.preferences.dailyGoalMinutes)

        assertFalse(adult.preferences.simplifiedLanguageEnabled)
        assertFalse(adult.preferences.parentSummaryShortcutEnabled)
        assertTrue(adult.preferences.showTechnicalMetadata)
        assertEquals(25, adult.preferences.dailyGoalMinutes)

        // Updating Child preferences does NOT affect Adult preferences
        learnerRepo.updatePreferences(
            child.learnerId,
            child.preferences.copy(dailyGoalMinutes = 15)
        )
        val reloadedChild = learnerRepo.getLearnerById(child.learnerId)!!
        val reloadedAdult = learnerRepo.getLearnerById(adult.learnerId)!!
        assertEquals(15, reloadedChild.preferences.dailyGoalMinutes)
        assertEquals(25, reloadedAdult.preferences.dailyGoalMinutes)

        // Distinct structural ExperienceConfig (not just colors/fonts)
        val childConfig = TrackExperienceConfig.forChild()
        val adultConfig = TrackExperienceConfig.forAdult()
        assertEquals(ExperienceMode.CHILD_GUIDED_ADVENTURE, childConfig.mode)
        assertEquals(ExperienceMode.ADULT_CONSERVATORY_STUDIO, adultConfig.mode)
        assertTrue(childConfig.showParentShortcutOnDashboard)
        assertFalse(adultConfig.showParentShortcutOnDashboard)
        assertTrue(adultConfig.showTechnicalProfileMetadata)
        assertFalse(childConfig.showTechnicalProfileMetadata)

        // Record progress ONLY for Child and confirm Adult remains unaffected
        progressEngine.recordProfileInitialized(child.learnerId, child.displayName)
        progressEngine.recordSampleLessonStudied(
            learnerId = child.learnerId,
            courseId = "course_santur_foundation_sample",
            lessonId = "lesson_child_sample_1",
            lessonTitleFa = "درس نمونه ۱"
        )
        progressEngine.recordPlaceholderPracticeVisit(
            learnerId = child.learnerId,
            lessonId = "lesson_child_sample_1",
            durationSeconds = 120,
            noteFa = "نشست آزمایشی"
        )

        val childSummary = progressEngine.observeProgressSummary(child.learnerId).first()
        val adultSummary = progressEngine.observeProgressSummary(adult.learnerId).first()

        assertEquals(1, childSummary.completedLessonsCount)
        assertEquals(1, childSummary.practiceSessionsCount)
        assertEquals(2, childSummary.totalPracticeMinutes)
        assertEquals(2, childSummary.milestonesCount)

        assertEquals(0, adultSummary.completedLessonsCount)
        assertEquals(0, adultSummary.practiceSessionsCount)
        assertEquals(0, adultSummary.milestonesCount)

        // Parent dashboard only aggregates Child profiles
        val parentState = parentService.observeParentDashboard().first()
        assertEquals(1, parentState.childSnapshots.size)
        assertEquals(child.learnerId, parentState.childSnapshots.first().profile.learnerId)
        assertFalse(parentState.isAdvancedControlsImplemented)

        // Switching active learner persists in Room device_state
        learnerRepo.setActiveLearner(child.learnerId)
        assertEquals(child.learnerId, learnerRepo.activeLearner.first()?.learnerId)
        learnerRepo.setActiveLearner(adult.learnerId)
        assertEquals(adult.learnerId, learnerRepo.activeLearner.first()?.learnerId)
    }

    @Test
    fun `deleting active learner falls back cleanly to remaining profile`() = runTest {
        val first = learnerRepo.createLearner(
            displayName = "کاربر اول",
            track = LearnerTrack.ADULT,
            selectedInstrumentProfileId = "iranian_santur_9_kharak",
            preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
        )
        val second = learnerRepo.createLearner(
            displayName = "کاربر دوم",
            track = LearnerTrack.CHILD,
            selectedInstrumentProfileId = "iranian_santur_9_kharak",
            preferences = LearningPreferences.defaultsFor(LearnerTrack.CHILD)
        )

        assertEquals(second.learnerId, learnerRepo.activeLearner.first()?.learnerId)
        learnerRepo.deleteLearner(second.learnerId)
        assertEquals(1, learnerRepo.getAllLearnersSnapshot().size)
        assertEquals(first.learnerId, learnerRepo.activeLearner.first()?.learnerId)
    }
}
