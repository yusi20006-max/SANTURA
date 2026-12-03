package com.example.santuracademy.instrument.profile

import kotlin.math.abs
import kotlin.math.ln

/**
 * Decoupled signal-quality descriptor passed into the Phase 3-G Audio-to-Profile
 * protection contract so the instrument module remains strictly acyclic and
 * never requires modifying the Phase 3-E audio engine.
 */
enum class AudioSignalQualityInput(val labelFa: String, val isUsableForLookup: Boolean) {
    GOOD("کیفیت سیگنال مناسب", true),
    ACCEPTABLE("کیفیت سیگنال قابل قبول", true),
    LOW_SIGNAL("سیگنال ضعیف", false),
    SILENCE("سکوت", false),
    HIGH_NOISE("نویز محیط بالا", false),
    CLIPPING("کلیپینگ و اعوجاج", false),
    UNKNOWN("کیفیت سیگنال نامشخص", false)
}

/**
 * Input to the future Phase 3-H Audio-to-Profile boundary.
 * Carries measured Hz frequency, quality, confidence, and explicit profile identity + version.
 */
data class AudioToProfileMappingRequest(
    val measuredFrequencyHz: Double?,
    val signalQuality: AudioSignalQualityInput,
    val confidence: Float,
    val isMeasurementReliable: Boolean,
    val instrumentProfileId: String,
    val instrumentProfileVersion: Int,
    val profile: SanturInstrumentProfile?,
    val maxCentsDeviationOverride: Double? = null
)

enum class InvalidProfileReason(val labelFa: String) {
    PROFILE_MISSING("پروفایل ساز یافت نشد."),
    PROFILE_ID_MISMATCH("شناسه پروفایل ساز با درخواست مطابقت ندارد."),
    PROFILE_VERSION_MISMATCH("نسخه پروفایل ساز با نسخه درخواستی مطابقت ندارد."),
    DEMONSTRATION_PROFILE_FORBIDDEN("پروفایل نمایشی برای تشخیص نت واقعی مجاز نیست."),
    PROFILE_REJECTED("این پروفایل توسط متخصص رد شده و غیرقابل استفاده است."),
    PROFILE_SUPERSEDED("این نسخه پروفایل منسوخ (نسخه قدیمی) است."),
    PROVENANCE_INCOMPLETE("اطلاعات منبع و ممیزی تأیید تخصصی کامل نیست.")
}

enum class UnknownMappingReason(val labelFa: String) {
    PROFILE_NOT_VALIDATED("پروفایل هنوز توسط متخصص تأیید نشده است."),
    NO_VALIDATED_MUSICAL_MAPPING("نگاشت موسیقایی تأییدشده‌ای برای این پروفایل ثبت نشده است."),
    LOW_SIGNAL_QUALITY("کیفیت سیگنال صوتی برای تطبیق با نگاشت کافی نیست."),
    UNRELIABLE_MEASUREMENT("اندازه‌گیری فرکانس نامطمئن است یا اطمینان کافی ندارد."),
    INVALID_FREQUENCY("فرکانس اندازه‌گیری‌شده معتبر نیست."),
    NO_MATCHING_VALIDATED_ENTRY("فرکانس اندازه‌گیری‌شده با هیچ ورودی تأییدشده‌ای در این پروفایل تطابق ندارد.")
}

/**
 * Strictly typed outcome of the Audio-to-Profile protection contract.
 * Never guesses note names, kharak positions, Koron/Sori, or musical scores.
 */
sealed interface AudioToProfileOutcome {
    data class ValidatedMapping(
        val entryId: String,
        val sectionId: String,
        val groupId: String,
        val slotId: String,
        val expectedFrequencyHz: Double,
        val deviationCents: Double,
        val musicalLabelFa: String?,
        val scientificPitchLabel: String?,
        val provenance: ValidationProvenance
    ) : AudioToProfileOutcome

    data class UnknownMapping(
        val reason: UnknownMappingReason,
        val messageFa: String
    ) : AudioToProfileOutcome

    data class InvalidProfile(
        val reason: InvalidProfileReason,
        val messageFa: String
    ) : AudioToProfileOutcome
}

data class AudioToProfileMappingResult(
    val frequencyMeasurementHz: Double?,
    val signalQuality: AudioSignalQualityInput,
    val profileId: String,
    val profileVersion: Int,
    val mappingValidationStatus: ExpertValidationStatus,
    val outcome: AudioToProfileOutcome
)

/**
 * Phase 3-G Protective Internal Contract between Audio Frequency Measurement (Phase 3-E)
 * and Expert-Validated Santur Instrument Profiles (Phase 3-G / future Phase 3-H).
 *
 * Guarantees:
 * - Zero note guessing when mapping is missing, draft, pending, partial-unvalidated, or low quality.
 * - Rejects Demonstration, Rejected, Superseded, and wrong-version profiles explicitly.
 * - Requires auditable provenance matching the exact profile version before emitting [AudioToProfileOutcome.ValidatedMapping].
 * - Never performs musical performance scoring.
 */
object AudioProfileMappingContract {

    const val MIN_RELIABLE_CONFIDENCE: Float = 0.75f

    fun resolve(request: AudioToProfileMappingRequest): AudioToProfileMappingResult {
        val profile = request.profile
            ?: return invalidResult(
                request = request,
                status = ExpertValidationStatus.DRAFT,
                reason = InvalidProfileReason.PROFILE_MISSING
            )

        if (profile.profileId != request.instrumentProfileId) {
            return invalidResult(
                request = request,
                status = profile.overallValidationStatus,
                reason = InvalidProfileReason.PROFILE_ID_MISMATCH
            )
        }

        if (profile.version != request.instrumentProfileVersion) {
            return invalidResult(
                request = request,
                status = ExpertValidationStatus.SUPERSEDED,
                reason = InvalidProfileReason.PROFILE_VERSION_MISMATCH
            )
        }

        if (profile.category == InstrumentProfileCategory.DEMONSTRATION) {
            return invalidResult(
                request = request,
                status = ExpertValidationStatus.DRAFT,
                reason = InvalidProfileReason.DEMONSTRATION_PROFILE_FORBIDDEN
            )
        }

        if (profile.overallValidationStatus == ExpertValidationStatus.REJECTED) {
            return invalidResult(
                request = request,
                status = ExpertValidationStatus.REJECTED,
                reason = InvalidProfileReason.PROFILE_REJECTED
            )
        }

        if (profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED) {
            return invalidResult(
                request = request,
                status = ExpertValidationStatus.SUPERSEDED,
                reason = InvalidProfileReason.PROFILE_SUPERSEDED
            )
        }

        val validationReport = InstrumentProfileValidationService.evaluateProfile(
            profile = profile,
            requestedVersion = request.instrumentProfileVersion
        )

        // If profile claims VALIDATED overall without complete provenance, fail as InvalidProfile
        if (profile.overallValidationStatus == ExpertValidationStatus.VALIDATED &&
            profile.overallProvenance?.isCompleteForVersion(profile.version) != true
        ) {
            return invalidResult(
                request = request,
                status = ExpertValidationStatus.DRAFT,
                reason = InvalidProfileReason.PROVENANCE_INCOMPLETE
            )
        }

        // Unvalidated / Draft / Pending / Missing validated mapping MUST return UnknownMapping
        if (profile.overallValidationStatus == ExpertValidationStatus.DRAFT ||
            profile.overallValidationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION
        ) {
            return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.PROFILE_NOT_VALIDATED
            )
        }

        if (!validationReport.isMusicalMappingUsable) {
            return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.NO_VALIDATED_MUSICAL_MAPPING
            )
        }

        // Signal quality and measurement reliability gates
        if (!request.signalQuality.isUsableForLookup) {
            return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.LOW_SIGNAL_QUALITY
            )
        }

        if (!request.isMeasurementReliable ||
            !request.confidence.isFinite() ||
            request.confidence < MIN_RELIABLE_CONFIDENCE
        ) {
            return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.UNRELIABLE_MEASUREMENT
            )
        }

        val measuredHz = request.measuredFrequencyHz
        if (measuredHz == null || !measuredHz.isFinite() || measuredHz <= 0.0) {
            return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.INVALID_FREQUENCY
            )
        }

        val mapping = profile.musicalMapping
            ?: return unknownResult(
                request = request,
                status = validationReport.effectiveMappingStatus,
                reason = UnknownMappingReason.NO_VALIDATED_MUSICAL_MAPPING
            )

        // Search strictly among independently validated sections & entries whose provenance matches profile.version
        var bestMatch: AudioToProfileOutcome.ValidatedMapping? = null
        var bestAbsCents = Double.POSITIVE_INFINITY

        mapping.sections.forEach { section ->
            if (section.sectionId !in validationReport.validatedSectionIds) return@forEach
            section.entries.forEach { entry ->
                if (entry.entryId !in validationReport.validatedEntryIds) return@forEach
                val expectedHz = entry.expectedFrequencyHz ?: return@forEach
                val provenance = entry.provenance ?: return@forEach
                if (!provenance.isCompleteForVersion(profile.version)) return@forEach

                val cents = computeCentsDeviation(measuredHz, expectedHz)
                val absCents = abs(cents)
                val tolerance = request.maxCentsDeviationOverride
                    ?.takeIf { it.isFinite() && it > 0.0 }
                    ?: entry.toleranceCents

                if (absCents <= tolerance && absCents < bestAbsCents) {
                    bestAbsCents = absCents
                    bestMatch = AudioToProfileOutcome.ValidatedMapping(
                        entryId = entry.entryId,
                        sectionId = section.sectionId,
                        groupId = entry.groupId,
                        slotId = entry.slotId,
                        expectedFrequencyHz = expectedHz,
                        deviationCents = cents,
                        musicalLabelFa = entry.musicalLabelFa,
                        scientificPitchLabel = entry.scientificPitchLabel,
                        provenance = provenance
                    )
                }
            }
        }

        val resolvedOutcome = bestMatch ?: AudioToProfileOutcome.UnknownMapping(
            reason = UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY,
            messageFa = UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY.labelFa
        )

        return AudioToProfileMappingResult(
            frequencyMeasurementHz = measuredHz,
            signalQuality = request.signalQuality,
            profileId = profile.profileId,
            profileVersion = profile.version,
            mappingValidationStatus = validationReport.effectiveMappingStatus,
            outcome = resolvedOutcome
        )
    }

    fun computeCentsDeviation(measuredHz: Double, referenceHz: Double): Double =
        1200.0 * (ln(measuredHz / referenceHz) / ln(2.0))

    private fun invalidResult(
        request: AudioToProfileMappingRequest,
        status: ExpertValidationStatus,
        reason: InvalidProfileReason
    ): AudioToProfileMappingResult = AudioToProfileMappingResult(
        frequencyMeasurementHz = request.measuredFrequencyHz,
        signalQuality = request.signalQuality,
        profileId = request.instrumentProfileId,
        profileVersion = request.instrumentProfileVersion,
        mappingValidationStatus = status,
        outcome = AudioToProfileOutcome.InvalidProfile(
            reason = reason,
            messageFa = reason.labelFa
        )
    )

    private fun unknownResult(
        request: AudioToProfileMappingRequest,
        status: ExpertValidationStatus,
        reason: UnknownMappingReason
    ): AudioToProfileMappingResult = AudioToProfileMappingResult(
        frequencyMeasurementHz = request.measuredFrequencyHz,
        signalQuality = request.signalQuality,
        profileId = request.instrumentProfileId,
        profileVersion = request.instrumentProfileVersion,
        mappingValidationStatus = status,
        outcome = AudioToProfileOutcome.UnknownMapping(
            reason = reason,
            messageFa = reason.labelFa
        )
    )
}
