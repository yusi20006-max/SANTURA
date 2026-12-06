package com.example.santuracademy.instrument

import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InMemorySanturInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InstrumentStructuralSettings
import com.example.santuracademy.instrument.profile.MusicalMappingEntrySpec
import com.example.santuracademy.instrument.profile.MusicalMappingSectionSpec
import com.example.santuracademy.instrument.profile.ProfileDeleteResult
import com.example.santuracademy.instrument.profile.ProfileOperationResult
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.instrument.profile.ValidationScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3GInstrumentProfileModelAndValidationTest {

    private fun validProvenance(
        version: Int,
        scope: ValidationScope,
        expertName: String = "استاد نمونه سنتور"
    ): ValidationProvenance = ValidationProvenance(
        sourceTitleFa = "صورت‌جلسه اندازه‌گیری آکوستیک سنتور",
        sourceReference = "SANTURA-EXP-2026-001",
        expertName = expertName,
        expertRoleFa = "متخصص و مدرس سنتور ایرانی",
        validatedProfileVersion = version,
        validatedAtEpochMs = 1_750_000_000_000L,
        validationScope = scope,
        notesFa = "بررسی میدانی و ثبت‌شده"
    )

    private fun createDraftProfileWithTwoSections(): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(
            kharakCount = 9,
            stringsPerGroup = 4,
            includeSampleIndividualStrings = true,
            structuralSettings = InstrumentStructuralSettings(
                bodyWoodFa = "چوب گردو",
                recommendedMicDistanceCm = 45
            )
        )
        val mapping = InstrumentMusicalMapping(
            mappingId = "map_custom_1",
            tuningSystemLabelFa = "پیش‌نویس کوک آزمایشی",
            referenceStandardA4Hz = 440.0,
            sections = listOf(
                MusicalMappingSectionSpec(
                    sectionId = "sec_zard",
                    titleFa = "بخش زرد",
                    scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "e_r1",
                            groupId = "R1",
                            slotId = "R1_ZARD",
                            expectedFrequencyHz = 196.0,
                            musicalLabelFa = "سل بم (پیشنهادی)",
                            validationStatus = ExpertValidationStatus.DRAFT
                        )
                    ),
                    validationStatus = ExpertValidationStatus.DRAFT
                ),
                MusicalMappingSectionSpec(
                    sectionId = "sec_sefid",
                    titleFa = "بخش سفید",
                    scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "e_l1",
                            groupId = "L1",
                            slotId = "L1_SEFID",
                            expectedFrequencyHz = 392.0,
                            musicalLabelFa = "سل میانی (پیشنهادی)",
                            validationStatus = ExpertValidationStatus.DRAFT
                        )
                    ),
                    validationStatus = ExpertValidationStatus.DRAFT
                )
            )
        )
        return SanturInstrumentProfile(
            profileId = "profile_stable_001",
            nameFa = "سنتور شخصی ۹ خرک",
            creatorNameFa = "سارا",
            ownerLearnerId = "learner_1",
            category = InstrumentProfileCategory.USER_CUSTOM,
            version = 1,
            isSystemProfile = false,
            structuralSpec = structural,
            structuralValidationStatus = ExpertValidationStatus.DRAFT,
            musicalMapping = mapping,
            overallValidationStatus = ExpertValidationStatus.DRAFT,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )
    }

    @Test
    fun `built-in generic and demonstration profiles separate structure from musical validity`() {
        val generic = BuiltInSanturProfiles.genericNineKharakProfile()
        val demo = BuiltInSanturProfiles.demonstrationNineKharakProfile()

        assertEquals(InstrumentProfileCategory.GENERIC, generic.category)
        assertTrue(generic.isSystemProfile)
        assertNull(generic.musicalMapping)
        assertEquals(9, generic.structuralSpec.kharakCount)
        assertEquals(18, generic.structuralSpec.stringGroups.size)

        val genericReport = InstrumentProfileValidationService.evaluateProfile(generic)
        assertFalse(genericReport.isStructuralValidated)
        assertFalse(genericReport.isMusicalMappingUsable)
        assertEquals(ExpertValidationStatus.PENDING_EXPERT_VALIDATION, genericReport.effectiveMappingStatus)

        assertEquals(InstrumentProfileCategory.DEMONSTRATION, demo.category)
        assertTrue(demo.isSystemProfile)
        val demoReport = InstrumentProfileValidationService.evaluateProfile(demo)
        assertFalse(demoReport.isStructuralValidated)
        assertFalse(demoReport.isMusicalMappingUsable)
    }

    @Test
    fun `invalid structural and mapping inputs are rejected cleanly`() {
        val validStructural = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4)

        val blankNameErrors = InstrumentProfileValidationService.validateProfileInput(
            nameFa = "   ",
            creatorNameFa = "کاربر",
            structuralSpec = validStructural,
            musicalMapping = null
        )
        assertTrue(blankNameErrors.isNotEmpty())

        val invalidMapping = InstrumentMusicalMapping(
            mappingId = "m1",
            tuningSystemLabelFa = "نامعتبر",
            sections = listOf(
                MusicalMappingSectionSpec(
                    sectionId = "s1",
                    titleFa = "بخش ۱",
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "e_bad_group",
                            groupId = "NON_EXISTENT_GROUP",
                            slotId = "X_SLOT",
                            expectedFrequencyHz = -50.0
                        )
                    )
                )
            )
        )
        val mappingErrors = InstrumentProfileValidationService.validateProfileInput(
            nameFa = "سنتور معتبر",
            creatorNameFa = "کاربر",
            structuralSpec = validStructural,
            musicalMapping = invalidMapping
        )
        assertTrue(mappingErrors.size >= 2)
    }

    @Test
    fun `draft and pending_expert_validation profiles are never usable for musical recognition`() {
        val draft = createDraftProfileWithTwoSections()
        val draftReport = InstrumentProfileValidationService.evaluateProfile(draft)
        assertFalse(draftReport.isMusicalMappingUsable)
        assertEquals(ExpertValidationStatus.DRAFT, draftReport.effectiveMappingStatus)

        val pendingResult = InstrumentProfileValidationService.submitForExpertValidation(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_FULL
        )
        assertTrue(pendingResult is ValidationActionResult.Success)
        val pendingProfile = (pendingResult as ValidationActionResult.Success).updatedProfile
        assertEquals(ExpertValidationStatus.PENDING_EXPERT_VALIDATION, pendingProfile.overallValidationStatus)

        val pendingReport = InstrumentProfileValidationService.evaluateProfile(pendingProfile)
        assertFalse(pendingReport.isMusicalMappingUsable)
        assertEquals(ExpertValidationStatus.PENDING_EXPERT_VALIDATION, pendingReport.effectiveMappingStatus)
    }

    @Test
    fun `structural validation NEVER implies musical mapping validation`() {
        val draft = createDraftProfileWithTwoSections()
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = draft,
            scope = ValidationScope.STRUCTURAL_SPEC,
            provenance = validProvenance(version = 1, scope = ValidationScope.STRUCTURAL_SPEC)
        )
        assertTrue(result is ValidationActionResult.Success)
        val updated = (result as ValidationActionResult.Success).updatedProfile

        val report = InstrumentProfileValidationService.evaluateProfile(updated)
        assertTrue("Structural spec should be validated", report.isStructuralValidated)
        assertFalse("Musical mapping MUST remain unusable after structural-only validation", report.isMusicalMappingUsable)
        assertTrue(report.validatedEntryIds.isEmpty())
    }

    @Test
    fun `partial musical mapping validation validates only the approved section and leaves others unvalidated`() {
        val draft = createDraftProfileWithTwoSections()
        val partialResult = InstrumentProfileValidationService.applyExpertValidation(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = validProvenance(version = 1, scope = ValidationScope.MUSICAL_MAPPING_PARTIAL),
            targetSectionId = "sec_zard"
        )
        assertTrue(partialResult is ValidationActionResult.Success)
        val partiallyValidated = (partialResult as ValidationActionResult.Success).updatedProfile

        val report = InstrumentProfileValidationService.evaluateProfile(partiallyValidated)
        assertTrue(report.isMusicalMappingUsable)
        assertTrue(report.hasPartialMappingValidation)
        assertEquals(setOf("sec_zard"), report.validatedSectionIds)
        assertEquals(setOf("sec_sefid"), report.unvalidatedSectionIds)
        assertEquals(setOf("e_r1"), report.validatedEntryIds)
        assertEquals(setOf("e_l1"), report.unvalidatedEntryIds)
    }

    @Test
    fun `validated status without complete version-matched provenance is rejected`() {
        val draft = createDraftProfileWithTwoSections()
        val incompleteProvenance = ValidationProvenance(
            sourceTitleFa = "",
            sourceReference = "",
            expertName = "",
            expertRoleFa = "",
            validatedProfileVersion = 1,
            validatedAtEpochMs = 0L,
            validationScope = ValidationScope.MUSICAL_MAPPING_FULL
        )
        val rejected = InstrumentProfileValidationService.applyExpertValidation(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = incompleteProvenance
        )
        assertTrue(rejected is ValidationActionResult.Rejected)

        // Even if someone forcibly constructs a VALIDATED profile without provenance, evaluator blocks it
        val forged = draft.copy(
            overallValidationStatus = ExpertValidationStatus.VALIDATED,
            overallProvenance = null,
            musicalMapping = draft.musicalMapping?.let { mapping ->
                mapping.copy(
                    sections = mapping.sections.map { sec ->
                        sec.copy(
                            validationStatus = ExpertValidationStatus.VALIDATED,
                            validatedProfileVersion = 1,
                            provenance = null,
                            entries = sec.entries.map {
                                it.copy(
                                    validationStatus = ExpertValidationStatus.VALIDATED,
                                    validatedProfileVersion = 1,
                                    provenance = null
                                )
                            }
                        )
                    }
                )
            }
        )
        val report = InstrumentProfileValidationService.evaluateProfile(forged)
        assertFalse(report.isMusicalMappingUsable)
        assertTrue(report.validatedEntryIds.isEmpty())
    }

    @Test
    fun `editing a validated profile increments version and invalidates prior validation`() {
        val draft = createDraftProfileWithTwoSections()
        val validated = (InstrumentProfileValidationService.applyExpertValidation(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = validProvenance(version = 1, scope = ValidationScope.MUSICAL_MAPPING_FULL)
        ) as ValidationActionResult.Success).updatedProfile

        assertTrue(InstrumentProfileValidationService.evaluateProfile(validated).isMusicalMappingUsable)
        assertEquals(1, validated.version)

        val editedResult = InstrumentProfileValidationService.applyProfileEdit(
            profile = validated,
            newNameFa = "سنتور شخصی ۹ خرک ویرایش‌شده",
            nowEpochMs = 1_760_000_000_000L
        )
        assertTrue(editedResult is ValidationActionResult.Success)
        val edited = (editedResult as ValidationActionResult.Success).updatedProfile

        assertEquals(validated.profileId, edited.profileId)
        assertEquals(2, edited.version)
        assertEquals(ExpertValidationStatus.DRAFT, edited.overallValidationStatus)
        assertNull(edited.overallProvenance)
        assertTrue(edited.validationHistory.any { it.profileVersion == 1 && it.newStatus == ExpertValidationStatus.SUPERSEDED })
        assertTrue(edited.validationHistory.any { it.profileVersion == 2 && it.newStatus == ExpertValidationStatus.DRAFT })

        val reportV2 = InstrumentProfileValidationService.evaluateProfile(edited)
        assertFalse("Validation from v1 must NEVER carry over to v2", reportV2.isMusicalMappingUsable)
        assertTrue(reportV2.validatedEntryIds.isEmpty())
    }

    @Test
    fun `partial rejection affects only its section and leaves other sections reviewable`() {
        val draft = createDraftProfileWithTwoSections()
        val rejected = (InstrumentProfileValidationService.rejectProfileOrSection(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            expertName = "استاد بررسی‌کننده",
            reasonFa = "نیازمند اندازه‌گیری مجدد",
            targetSectionId = "sec_zard"
        ) as ValidationActionResult.Success).updatedProfile

        assertEquals(ExpertValidationStatus.DRAFT, rejected.structuralValidationStatus)
        assertEquals(ExpertValidationStatus.PENDING_EXPERT_VALIDATION, rejected.overallValidationStatus)
        assertEquals(
            ExpertValidationStatus.REJECTED,
            rejected.musicalMapping?.sections?.first { it.sectionId == "sec_zard" }?.validationStatus
        )
        assertEquals(
            ExpertValidationStatus.DRAFT,
            rejected.musicalMapping?.sections?.first { it.sectionId == "sec_sefid" }?.validationStatus
        )

        val otherSectionApproval = InstrumentProfileValidationService.applyExpertValidation(
            profile = rejected,
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = validProvenance(version = 1, scope = ValidationScope.MUSICAL_MAPPING_PARTIAL),
            targetSectionId = "sec_sefid"
        )
        assertTrue(
            "A rejected partial section must not block approval of a different section.",
            otherSectionApproval is ValidationActionResult.Success
        )
    }

    @Test
    fun `rejected, superseded, and demonstration profiles are strictly unusable`() {
        val draft = createDraftProfileWithTwoSections()
        val rejected = (InstrumentProfileValidationService.rejectProfileOrSection(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            expertName = "استاد بررسی‌کننده",
            reasonFa = "مقادیر فرکانسی با استاندارد سنتور تطابق ندارد"
        ) as ValidationActionResult.Success).updatedProfile

        assertEquals(ExpertValidationStatus.REJECTED, rejected.overallValidationStatus)
        assertEquals(
            ExpertValidationStatus.DRAFT,
            rejected.structuralValidationStatus,
            "Rejecting the musical mapping must not reject the independent structural specification."
        )
        assertTrue(rejected.musicalMapping?.sections?.all {
            it.validationStatus == ExpertValidationStatus.REJECTED
        } == true)
        assertFalse(InstrumentProfileValidationService.evaluateProfile(rejected).isMusicalMappingUsable)

        val structuralApproval = InstrumentProfileValidationService.applyExpertValidation(
            profile = rejected,
            scope = ValidationScope.STRUCTURAL_SPEC,
            provenance = validProvenance(version = 1, scope = ValidationScope.STRUCTURAL_SPEC)
        )
        assertTrue(
            "Rejecting musical mapping must not block an independent structural review.",
            structuralApproval is ValidationActionResult.Success
        )
        val structurallyReviewed = (structuralApproval as ValidationActionResult.Success).updatedProfile
        assertEquals(ExpertValidationStatus.VALIDATED, structurallyReviewed.structuralValidationStatus)
        assertEquals(ExpertValidationStatus.REJECTED, structurallyReviewed.overallValidationStatus)
        assertFalse(InstrumentProfileValidationService.evaluateProfile(structurallyReviewed).isMusicalMappingUsable)

        val validated = (InstrumentProfileValidationService.applyExpertValidation(
            profile = draft,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = validProvenance(version = 1, scope = ValidationScope.MUSICAL_MAPPING_FULL)
        ) as ValidationActionResult.Success).updatedProfile
        val superseded = InstrumentProfileValidationService.markSuperseded(validated)
        assertEquals(ExpertValidationStatus.SUPERSEDED, superseded.overallValidationStatus)
        assertFalse(InstrumentProfileValidationService.evaluateProfile(superseded).isMusicalMappingUsable)

        val demo = BuiltInSanturProfiles.demonstrationNineKharakProfile()
        val demoValidationAttempt = InstrumentProfileValidationService.applyExpertValidation(
            profile = demo,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = validProvenance(version = 1, scope = ValidationScope.MUSICAL_MAPPING_FULL)
        )
        assertTrue(demoValidationAttempt is ValidationActionResult.Rejected)
    }

    @Test
    fun `in-memory repository blocks deleting system profiles and isolates custom profiles`() = runTest {
        val repo = InMemorySanturInstrumentProfileRepository()
        val deleteGeneric = repo.deleteUserProfile(BuiltInSanturProfiles.GENERIC_9_KHARAK_ID, "learner_a")
        assertTrue(deleteGeneric is ProfileDeleteResult.Blocked)

        val created = repo.createUserCustomProfile(
            ownerLearnerId = "learner_a",
            nameFa = "سنتور ۱۱ خرک من",
            creatorNameFa = "آرش",
            kharakCount = 11,
            stringsPerGroup = 4
        )
        assertTrue(created is ProfileOperationResult.Success)
        val createdProfile = (created as ProfileOperationResult.Success).profile
        assertNotNull(repo.getProfileById(createdProfile.profileId))

        // Learner B cannot see or delete Learner A's custom profile
        val visibleToB = repo.getVisibleProfiles("learner_b")
        assertTrue(visibleToB.none { it.profileId == createdProfile.profileId })
        val crossDelete = repo.deleteUserProfile(createdProfile.profileId, "learner_b")
        assertTrue(crossDelete is ProfileDeleteResult.Blocked)
    }
}
