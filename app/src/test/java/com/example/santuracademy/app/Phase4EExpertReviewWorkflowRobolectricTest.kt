package com.example.santuracademy.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import com.example.santuracademy.app.screens.ExpertValidationReviewDialog
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.ValidationScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4EExpertReviewWorkflowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun pendingCustomProfile() = BuiltInSanturProfiles.genericNineKharakProfile().copy(
        profileId = "expert-review-fixture",
        nameFa = "پروفایل آزمایشی بررسی",
        category = InstrumentProfileCategory.USER_CUSTOM,
        isSystemProfile = false,
        structuralValidationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
        overallValidationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION
    )

    @Test
    fun `expert approval form captures provenance and exact review scope`() {
        val profile = pendingCustomProfile()
        var approvedScope: ValidationScope? = null
        var approvedIdentity: List<String>? = null

        composeRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                ExpertValidationReviewDialog(
                    profile = profile,
                    onDismiss = {},
                    onApprove = { scope, name, role, source, reference, notes, sectionId ->
                        approvedScope = scope
                        approvedIdentity = listOf(name, role, source, reference, notes, sectionId.orEmpty())
                    },
                    onReject = { _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("expert_validation_review_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("expert_name_input").performScrollTo().performTextInput("استاد آزمایشی")
        composeRule.onNodeWithTag("expert_role_input").performScrollTo().performTextInput("مدرس سنتور")
        composeRule.onNodeWithTag("expert_source_title_input").performScrollTo().performTextInput("جلسه بررسی ساختار")
        composeRule.onNodeWithTag("expert_source_reference_input").performScrollTo().performTextInput("fixture-session-01")
        composeRule.onNodeWithTag("expert_validation_notes_input").performScrollTo().performTextInput("یادداشت آزمایشی")
        composeRule.onNodeWithTag("record_expert_approval_button").performClick()

        assertEquals(ValidationScope.STRUCTURAL_SPEC, approvedScope)
        assertNotNull(approvedIdentity)
        assertEquals(
            listOf("استاد آزمایشی", "مدرس سنتور", "جلسه بررسی ساختار", "fixture-session-01", "یادداشت آزمایشی", ""),
            approvedIdentity
        )
    }

    @Test
    fun `expert rejection requires a named reviewer and a reason`() {
        val profile = pendingCustomProfile()
        var rejected: List<String>? = null

        composeRule.setContent {
            SanturAcademyTheme(isChildExperience = false) {
                ExpertValidationReviewDialog(
                    profile = profile,
                    onDismiss = {},
                    onApprove = { _, _, _, _, _, _, _ -> },
                    onReject = { scope, name, reason, sectionId ->
                        rejected = listOf(scope.name, name, reason, sectionId.orEmpty())
                    }
                )
            }
        }

        composeRule.onNodeWithTag("expert_name_input").performTextInput("استاد بررسی‌کننده")
        composeRule.onNodeWithTag("expert_rejection_reason_input").performScrollTo().performTextInput("مدرک کافی نیست")
        composeRule.onNodeWithTag("record_expert_rejection_button").performClick()

        assertEquals(
            listOf("STRUCTURAL_SPEC", "استاد بررسی‌کننده", "مدرک کافی نیست", ""),
            rejected
        )
    }
}
