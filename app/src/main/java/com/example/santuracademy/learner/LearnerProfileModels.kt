package com.example.santuracademy.learner

import kotlinx.coroutines.flow.Flow

enum class LearnerTrack {
    CHILD,
    ADULT
}

/**
 * Independently configurable preferences for Child and Adult learner tracks.
 * Child and Adult tracks start with structurally different defaults and can be customized separately.
 */
data class LearningPreferences(
    val dailyGoalMinutes: Int,
    val simplifiedLanguageEnabled: Boolean,
    val visualStepGuideEnabled: Boolean,
    val showTechnicalMetadata: Boolean,
    val showPracticeMetronomeControls: Boolean,
    val parentSummaryShortcutEnabled: Boolean
) {
    companion object {
        fun defaultsFor(track: LearnerTrack): LearningPreferences = when (track) {
            LearnerTrack.CHILD -> LearningPreferences(
                dailyGoalMinutes = 10,
                simplifiedLanguageEnabled = true,
                visualStepGuideEnabled = true,
                showTechnicalMetadata = false,
                showPracticeMetronomeControls = false,
                parentSummaryShortcutEnabled = true
            )
            LearnerTrack.ADULT -> LearningPreferences(
                dailyGoalMinutes = 25,
                simplifiedLanguageEnabled = false,
                visualStepGuideEnabled = false,
                showTechnicalMetadata = true,
                showPracticeMetronomeControls = true,
                parentSummaryShortcutEnabled = false
            )
        }
    }
}

data class LearnerProfile(
    val learnerId: String,
    val displayName: String,
    val track: LearnerTrack,
    val selectedInstrumentProfileId: String,
    val preferences: LearningPreferences,
    val progressReferenceId: String,
    val createdAtEpochMs: Long
)

interface LearnerProfileRepository {
    val allLearners: Flow<List<LearnerProfile>>
    val activeLearnerId: Flow<String?>
    val activeLearner: Flow<LearnerProfile?>

    suspend fun getAllLearnersSnapshot(): List<LearnerProfile>
    suspend fun getLearnerById(learnerId: String): LearnerProfile?
    suspend fun createLearner(
        displayName: String,
        track: LearnerTrack,
        selectedInstrumentProfileId: String,
        preferences: LearningPreferences = LearningPreferences.defaultsFor(track)
    ): LearnerProfile

    suspend fun updateLearner(profile: LearnerProfile)
    suspend fun updatePreferences(learnerId: String, preferences: LearningPreferences)
    suspend fun updateSelectedInstrument(learnerId: String, instrumentProfileId: String)
    suspend fun setActiveLearner(learnerId: String)
    suspend fun deleteLearner(learnerId: String)
}
