package com.example.santuracademy.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.InstrumentProfileManagementScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3GInstrumentProfileUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `instrument profile screen displays validation labels, creates, edits, selects, and deletes user profile while protecting system profiles`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer.createDefault(context = context, useInMemoryDatabase = true)
        runBlocking {
            container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
            container.learnerProfileRepository.createLearner(
                displayName = "آوا",
                track = LearnerTrack.ADULT,
                selectedInstrumentProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID,
                preferences = LearningPreferences.defaultsFor(LearnerTrack.ADULT)
            )
        }
        val viewModel = SanturAcademyViewModel(container)

        composeRule.setContent {
            val profiles by viewModel.governedInstrumentProfiles.collectAsStateWithLifecycle()
            val active by viewModel.activeGovernedInstrumentProfile.collectAsStateWithLifecycle()
            val learner by viewModel.activeLearner.collectAsStateWithLifecycle()

            SanturAcademyTheme(isChildExperience = false) {
                InstrumentProfileManagementScreen(
                    profiles = profiles,
                    activeProfile = active,
                    defaultCreatorNameFa = learner?.displayName.orEmpty(),
                    onSelectProfile = { viewModel.updateActiveLearnerInstrument(it) },
                    onCreateCustomProfile = { name, creator, kharaks, strings, notes ->
                        viewModel.createCustomInstrumentProfile(name, creator, kharaks, strings, notes)
                    },
                    onEditUserProfile = { id, name, creator, kharaks, strings, notes ->
                        viewModel.editUserInstrumentProfile(id, name, creator, kharaks, strings, notes)
                    },
                    onDeleteUserProfile = { viewModel.deleteUserInstrumentProfile(it) },
                    onAddDraftMappingEntry = { id, groupId, label, freq ->
                        viewModel.addOrUpdateDraftMappingEntry(id, groupId, label, freq)
                    },
                    onSubmitForExpertValidation = { viewModel.submitInstrumentProfileForExpertValidation(it) },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            ShadowLooper.idleMainLooper()
            viewModel.activeLearner.value != null &&
                composeRule.onAllNodesWithText("پروفایل عمومی", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // 1. Verify clear Persian validation & invalid mapping warnings on built-in Generic profile
        composeRule.onNodeWithTag("active_instrument_profile_card").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("نگاشت موسیقایی نامعتبر", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithText("اطلاعات موسیقایی تأیید نشده", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // System profiles must NOT expose delete buttons
        assertTrue(
            composeRule.onAllNodes(hasTestTag("instrument_profile_delete_${BuiltInSanturProfiles.GENERIC_9_KHARAK_ID}"))
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodes(hasTestTag("instrument_profile_delete_${BuiltInSanturProfiles.DEMO_9_KHARAK_ID}"))
                .fetchSemanticsNodes().isEmpty()
        )

        // 2. Create a custom 11-kharak profile via UI dialog
        composeRule.onNodeWithTag("instrument_profiles_screen_list")
            .performScrollToNode(hasTestTag("create_custom_profile_button"))
        composeRule.onNodeWithTag("create_custom_profile_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_name_input").performScrollTo().performTextReplacement("سنتور شخصی ۱۱ خرک")
        composeRule.onNodeWithTag("kharak_option_11").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_custom_profile_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            viewModel.governedInstrumentProfiles.value.any { it.nameFa == "سنتور شخصی ۱۱ خرک" }
        }
        composeRule.waitForIdle()

        val createdProfile = viewModel.governedInstrumentProfiles.value.first { it.nameFa == "سنتور شخصی ۱۱ خرک" }
        assertEquals(11, createdProfile.structuralSpec.kharakCount)
        assertEquals(1, createdProfile.version)

        // 3. Edit user profile via UI and verify version increments to 2
        composeRule.onNodeWithTag("instrument_profiles_screen_list")
            .performScrollToNode(hasTestTag("instrument_profile_card_${createdProfile.profileId}"))
        composeRule.onNodeWithTag("instrument_profile_edit_${createdProfile.profileId}").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("edit_profile_name_input").performScrollTo().performTextReplacement("سنتور ۱۱ خرک نسخه دوم")
        composeRule.onNodeWithTag("save_edit_profile_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            viewModel.governedInstrumentProfiles.value.any {
                it.profileId == createdProfile.profileId && it.version == 2 && it.nameFa == "سنتور ۱۱ خرک نسخه دوم"
            }
        }
        composeRule.waitForIdle()

        // 4. Select built-in Generic profile and verify active selection changes
        composeRule.onNodeWithTag("instrument_profiles_screen_list")
            .performScrollToNode(hasTestTag("instrument_profile_card_${BuiltInSanturProfiles.GENERIC_9_KHARAK_ID}"))
        composeRule.onNodeWithTag("instrument_profile_select_${BuiltInSanturProfiles.GENERIC_9_KHARAK_ID}").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            viewModel.activeGovernedInstrumentProfile.value?.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID
        }
        composeRule.waitForIdle()

        // 5. Delete custom profile with confirmation dialog
        composeRule.onNodeWithTag("instrument_profiles_screen_list")
            .performScrollToNode(hasTestTag("instrument_profile_card_${createdProfile.profileId}"))
        composeRule.onNodeWithTag("instrument_profile_delete_${createdProfile.profileId}").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("delete_profile_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_profile_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            viewModel.governedInstrumentProfiles.value.none { it.profileId == createdProfile.profileId }
        }
        composeRule.waitForIdle()

        assertFalse(
            viewModel.governedInstrumentProfiles.value.any { it.profileId == createdProfile.profileId }
        )
        assertTrue(
            viewModel.governedInstrumentProfiles.value.any { it.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID }
        )
    }
}
