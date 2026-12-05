package com.example.santuracademy.instrument

import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InstrumentStructuralSpec
import com.example.santuracademy.instrument.profile.MusicalMappingEntrySpec
import com.example.santuracademy.instrument.profile.MusicalMappingSectionSpec
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.instrument.profile.ValidationScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for Phase 4-E approval boundaries.
 *
 * All identities, source references and frequencies in this class are synthetic test fixtures.
 * They are not santur reference data and must never be shipped as expert-approved content.
 */
class Phase4EExpertApprovalGuardTest {

    private val approvalTime = 1_760_000_000_000L

    private fun profile(
        structuralSpec: InstrumentStructuralSpec = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4),
        includeMissingFrequency: Boolean = false
    ): SanturInstrumentProfile {
        val mapping = InstrumentMusicalMapping(
            mappingId = "fixture_mapping",
            tuningSystemLabelFa = "TEST ONLY",
            sections = listOf(
                MusicalMappingSectionSpec(
                    sectionId = "section_a",
                    titleFa = "Fixture section A",
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "entry_a",
                            groupId = "R1",
                            slotId = "R1_ZARD",
                            expectedFrequencyHz = 220.0
                        )
                    )
                ),
                MusicalMappingSectionSpec(
                    sectionId = "section_b",
                    titleFa = "Fixture section B",
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "entry_b",
                            groupId = "L1",
                            slotId = "L1_SEFID",
                            expectedFrequencyHz = if (includeMissingFrequency) null else 440.0
                        )
                    )
                )
            )
        )
        return SanturInstrumentProfile(
            profileId = "phase4e_fixture",
            nameFa = "پروفایل آزمایشی تست",
            creatorNameFa = "Fixture",
            category = InstrumentProfileCategory.USER_CUSTOM,
            version = 1,
            structuralSpec = structuralSpec,
            musicalMapping = mapping,
            createdAtEpochMs = 1_750_000_000_000L,
            updatedAtEpochMs = 1_750_000_000_000L
        )
    }

    private fun provenance(
        scope: ValidationScope,
        validatedAt: Long = 1_750_000_000_000L
    ) = ValidationProvenance(
        sourceTitleFa = "Synthetic test fixture only",
        sourceReference = "TEST-FIXTURE-NOT-REAL",
        expertName = "Fixture Reviewer",
        expertRoleFa = "Test only, not an actual expert",
        validatedProfileVersion = 1,
        validatedAtEpochMs = validatedAt,
        validationScope = scope
    )

    @Test
    fun `partial approval requires an explicit section`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(),
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_PARTIAL),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `full approval cannot be silently narrowed to one section`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(),
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_FULL),
            targetSectionId = "section_a",
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `partial approval rejects entry ids outside the selected section`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(),
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_PARTIAL),
            targetSectionId = "section_a",
            targetEntryIds = setOf("entry_b"),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `full approval requires a frequency for every mapping entry`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(includeMissingFrequency = true),
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_FULL),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `full approval rejects an empty mapping section`() {
        val base = profile()
        val withEmptySection = base.copy(
            musicalMapping = base.musicalMapping!!.copy(
                sections = base.musicalMapping.sections + MusicalMappingSectionSpec(
                    sectionId = "empty_section",
                    titleFa = "Empty fixture section",
                    entries = emptyList()
                )
            )
        )
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = withEmptySection,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_FULL),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `approval provenance cannot be dated in the future`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(),
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = provenance(
                ValidationScope.MUSICAL_MAPPING_PARTIAL,
                validatedAt = approvalTime + 60_000L
            ),
            targetSectionId = "section_a",
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `structural approval rejects invalid structural data`() {
        val invalid = profile(
            structuralSpec = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4)
                .copy(stringGroups = emptyList())
        )
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = invalid,
            scope = ValidationScope.STRUCTURAL_SPEC,
            provenance = provenance(ValidationScope.STRUCTURAL_SPEC),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Rejected)
    }

    @Test
    fun `valid partial approval validates only the requested section and remains partial`() {
        val result = InstrumentProfileValidationService.applyExpertValidation(
            profile = profile(),
            scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
            provenance = provenance(ValidationScope.MUSICAL_MAPPING_PARTIAL),
            targetSectionId = "section_a",
            targetEntryIds = setOf("entry_a"),
            nowEpochMs = approvalTime
        )

        assertTrue(result is ValidationActionResult.Success)
        val updated = (result as ValidationActionResult.Success).updatedProfile
        val report = InstrumentProfileValidationService.evaluateProfile(updated)

        assertEquals(setOf("section_a"), report.validatedSectionIds)
        assertEquals(setOf("section_b"), report.unvalidatedSectionIds)
        assertTrue(report.isMusicalMappingUsable)
        assertTrue(report.hasPartialMappingValidation)
        assertFalse(report.unvalidatedEntryIds.isEmpty())
        assertEquals(ExpertValidationStatus.VALIDATED, updated.overallValidationStatus)
    }
}
