package com.example.santuracademy.instrument

import com.example.santuracademy.instrument.profile.AudioProfileMappingContract
import com.example.santuracademy.instrument.profile.AudioSignalQualityInput
import com.example.santuracademy.instrument.profile.AudioToProfileMappingRequest
import com.example.santuracademy.instrument.profile.AudioToProfileOutcome
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InvalidProfileReason
import com.example.santuracademy.instrument.profile.MusicalMappingEntrySpec
import com.example.santuracademy.instrument.profile.MusicalMappingSectionSpec
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.UnknownMappingReason
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.instrument.profile.ValidationScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3GAudioProfileContractTest {

    private fun buildValidatedProfile(partialOnly: Boolean = false): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4)
        val base = SanturInstrumentProfile(
            profileId = "expert_santur_9k_test",
            nameFa = "سنتور ۹ خرک تاییدشده تست",
            creatorNameFa = "تیم کارشناسی",
            category = InstrumentProfileCategory.EXPERT_VALIDATED,
            version = 1,
            structuralSpec = structural,
            musicalMapping = InstrumentMusicalMapping(
                mappingId = "map_exp_1",
                tuningSystemLabelFa = "نگاشت آزمایشی تأییدشده",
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
                                expectedFrequencyHz = 220.0,
                                toleranceCents = 15.0,
                                musicalLabelFa = "ورودی مرجع تست ۱"
                            )
                        )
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
                                expectedFrequencyHz = 440.0,
                                toleranceCents = 15.0,
                                musicalLabelFa = "ورودی مرجع تست ۲"
                            )
                        )
                    )
                )
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )
        val scope = if (partialOnly) ValidationScope.MUSICAL_MAPPING_PARTIAL else ValidationScope.MUSICAL_MAPPING_FULL
        val provenance = ValidationProvenance(
            sourceTitleFa = "سند آزمایشی اعتبارسنجی",
            sourceReference = "EXP-REF-440",
            expertName = "استاد سنتور",
            expertRoleFa = "متخصص سنتور",
            validatedProfileVersion = 1,
            validatedAtEpochMs = 1_750_000_000_000L,
            validationScope = scope
        )
        return (InstrumentProfileValidationService.applyExpertValidation(
            profile = base,
            scope = scope,
            provenance = provenance,
            targetSectionId = if (partialOnly) "sec_zard" else null
        ) as ValidationActionResult.Success).updatedProfile
    }

    @Test
    fun `valid expert-validated mapping with reliable audio returns ValidatedMapping`() {
        val profile = buildValidatedProfile(partialOnly = false)
        val result = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.5,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.94f,
                isMeasurementReliable = true,
                instrumentProfileId = profile.profileId,
                instrumentProfileVersion = profile.version,
                profile = profile
            )
        )

        assertEquals(ExpertValidationStatus.VALIDATED, result.mappingValidationStatus)
        assertTrue(result.outcome is AudioToProfileOutcome.ValidatedMapping)
        val match = result.outcome as AudioToProfileOutcome.ValidatedMapping
        assertEquals("e_r1", match.entryId)
        assertEquals("R1", match.groupId)
        assertEquals("EXP-REF-440", match.provenance.sourceReference)
    }

    @Test
    fun `generic unvalidated profile always returns UnknownMapping and never guesses notes`() {
        val generic = BuiltInSanturProfiles.genericNineKharakProfile()
        val result = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 440.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.98f,
                isMeasurementReliable = true,
                instrumentProfileId = generic.profileId,
                instrumentProfileVersion = generic.version,
                profile = generic
            )
        )

        assertTrue(result.outcome is AudioToProfileOutcome.UnknownMapping)
        val unknown = result.outcome as AudioToProfileOutcome.UnknownMapping
        assertEquals(UnknownMappingReason.PROFILE_NOT_VALIDATED, unknown.reason)
    }

    @Test
    fun `demonstration, rejected, superseded, and wrong-version profiles return InvalidProfile`() {
        val demo = BuiltInSanturProfiles.demonstrationNineKharakProfile()
        val demoRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 440.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = demo.profileId,
                instrumentProfileVersion = demo.version,
                profile = demo
            )
        )
        assertTrue(demoRes.outcome is AudioToProfileOutcome.InvalidProfile)
        assertEquals(
            InvalidProfileReason.DEMONSTRATION_PROFILE_FORBIDDEN,
            (demoRes.outcome as AudioToProfileOutcome.InvalidProfile).reason
        )

        val valid = buildValidatedProfile()
        val wrongVersionRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = valid.profileId,
                instrumentProfileVersion = valid.version + 1,
                profile = valid
            )
        )
        assertTrue(wrongVersionRes.outcome is AudioToProfileOutcome.InvalidProfile)
        assertEquals(
            InvalidProfileReason.PROFILE_VERSION_MISMATCH,
            (wrongVersionRes.outcome as AudioToProfileOutcome.InvalidProfile).reason
        )

        val superseded = InstrumentProfileValidationService.markSuperseded(valid)
        val supersededRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = superseded.profileId,
                instrumentProfileVersion = superseded.version,
                profile = superseded
            )
        )
        assertTrue(supersededRes.outcome is AudioToProfileOutcome.InvalidProfile)
        assertEquals(
            InvalidProfileReason.PROFILE_SUPERSEDED,
            (supersededRes.outcome as AudioToProfileOutcome.InvalidProfile).reason
        )

        val rejected = (InstrumentProfileValidationService.rejectProfileOrSection(
            profile = valid,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            expertName = "استاد",
            reasonFa = "خطای کوک"
        ) as ValidationActionResult.Success).updatedProfile
        val rejectedRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = rejected.profileId,
                instrumentProfileVersion = rejected.version,
                profile = rejected
            )
        )
        assertTrue(rejectedRes.outcome is AudioToProfileOutcome.InvalidProfile)
        assertEquals(
            InvalidProfileReason.PROFILE_REJECTED,
            (rejectedRes.outcome as AudioToProfileOutcome.InvalidProfile).reason
        )
    }

    @Test
    fun `low signal quality or unreliable confidence returns UnknownMapping even with validated profile`() {
        val valid = buildValidatedProfile()

        val noisyRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.HIGH_NOISE,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = valid.profileId,
                instrumentProfileVersion = valid.version,
                profile = valid
            )
        )
        assertTrue(noisyRes.outcome is AudioToProfileOutcome.UnknownMapping)
        assertEquals(
            UnknownMappingReason.LOW_SIGNAL_QUALITY,
            (noisyRes.outcome as AudioToProfileOutcome.UnknownMapping).reason
        )

        val lowConfidenceRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.42f,
                isMeasurementReliable = true,
                instrumentProfileId = valid.profileId,
                instrumentProfileVersion = valid.version,
                profile = valid
            )
        )
        assertTrue(lowConfidenceRes.outcome is AudioToProfileOutcome.UnknownMapping)
        assertEquals(
            UnknownMappingReason.UNRELIABLE_MEASUREMENT,
            (lowConfidenceRes.outcome as AudioToProfileOutcome.UnknownMapping).reason
        )
    }

    @Test
    fun `partial validation never emits notes for unvalidated sections and edit invalidates old validation`() {
        val partial = buildValidatedProfile(partialOnly = true)

        // 220 Hz is in validated section sec_zard -> allowed
        val hitValidated = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = partial.profileId,
                instrumentProfileVersion = partial.version,
                profile = partial
            )
        )
        assertTrue(hitValidated.outcome is AudioToProfileOutcome.ValidatedMapping)

        // 440 Hz is in UNVALIDATED section sec_sefid -> MUST return UnknownMapping
        val hitUnvalidated = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 440.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = partial.profileId,
                instrumentProfileVersion = partial.version,
                profile = partial
            )
        )
        assertTrue(hitUnvalidated.outcome is AudioToProfileOutcome.UnknownMapping)
        assertEquals(
            UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY,
            (hitUnvalidated.outcome as AudioToProfileOutcome.UnknownMapping).reason
        )

        // After edit -> version becomes 2 and prior validation is invalidated
        val edited = (InstrumentProfileValidationService.applyProfileEdit(
            profile = partial,
            newNameFa = "پروفایل ویرایش‌شده"
        ) as ValidationActionResult.Success).updatedProfile

        val afterEditRes = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = 220.0,
                signalQuality = AudioSignalQualityInput.GOOD,
                confidence = 0.95f,
                isMeasurementReliable = true,
                instrumentProfileId = edited.profileId,
                instrumentProfileVersion = edited.version,
                profile = edited
            )
        )
        assertTrue(afterEditRes.outcome is AudioToProfileOutcome.UnknownMapping)
        assertEquals(
            UnknownMappingReason.PROFILE_NOT_VALIDATED,
            (afterEditRes.outcome as AudioToProfileOutcome.UnknownMapping).reason
        )
    }
}
