package com.example.santuracademy.instrument.profile

import com.squareup.moshi.JsonClass

enum class ValidationStatus {
    PENDING_EXPERT_VALIDATION,
    DRAFT,
    EXPERT_VERIFIED
}

enum class InstrumentSide {
    RIGHT_ZARD,
    LEFT_SEFID,
    CENTER,
    CUSTOM
}

@JsonClass(generateAdapter = true)
data class InstrumentProfile(
    val schemaVersion: String,
    val profileId: String,
    val profileVersion: String,
    val validationStatus: ValidationStatus,
    val identity: InstrumentIdentity,
    val model: InstrumentModel,
    val registerRange: PlayableRegisterRange,
    val stringGroups: List<StringGroupDefinition>,
    val noteMappings: List<NoteMappingEntry>,
    val tuningConfiguration: TuningConfiguration,
    val alternativeTuningProfiles: List<AlternativeTuningProfile>,
    val calibrationMetadata: CalibrationMetadata
) {
    fun allPlayableSlots(): List<PlayableZone> = stringGroups.flatMap { it.playableZones }

    fun findNoteMapping(slotId: String): NoteMappingEntry? =
        noteMappings.firstOrNull { it.slotId == slotId }
}

@JsonClass(generateAdapter = true)
data class InstrumentIdentity(
    val id: String,
    val family: String,
    val persianName: String,
    val englishName: String,
    val origin: String,
    val descriptionFa: String
)

@JsonClass(generateAdapter = true)
data class InstrumentModel(
    val modelCode: String,
    val kharakCount: Int,
    val sideCount: Int,
    val stringGroupsPerSide: Int,
    val totalStringGroups: Int,
    val stringsPerGroup: Int,
    val estimatedTotalStrings: Int,
    val bridgeArrangementFa: String
)

@JsonClass(generateAdapter = true)
data class PlayableRegisterRange(
    val lowestSlotId: String,
    val highestSlotId: String,
    val validationStatus: ValidationStatus,
    val notesFa: String,
    val registers: List<RegisterDefinition>
)

@JsonClass(generateAdapter = true)
data class RegisterDefinition(
    val registerId: String,
    val titleFa: String,
    val descriptionFa: String,
    val validationStatus: ValidationStatus
)

@JsonClass(generateAdapter = true)
data class StringGroupDefinition(
    val groupId: String,
    val kharakIndex: Int,
    val side: InstrumentSide,
    val stringsPerGroup: Int,
    val labelFa: String,
    val bridgePosition: BridgePosition,
    val stringSpan: StringSpan,
    val playableZones: List<PlayableZone>
)

@JsonClass(generateAdapter = true)
data class BridgePosition(
    val normalizedX: Float,
    val normalizedY: Float,
    val sideLabelFa: String
)

@JsonClass(generateAdapter = true)
data class StringSpan(
    val startX: Float,
    val endX: Float,
    val y: Float
)

@JsonClass(generateAdapter = true)
data class PlayableZone(
    val slotId: String,
    val registerId: String,
    val strikeNormalizedX: Float,
    val labelFa: String
)

@JsonClass(generateAdapter = true)
data class NoteMappingEntry(
    val slotId: String,
    val groupId: String,
    val pitchLabelFa: String,
    val scientificNotation: String?,
    val referenceFrequencyHz: Double?,
    val validationStatus: ValidationStatus,
    val expertReviewNoteFa: String
)

@JsonClass(generateAdapter = true)
data class TuningConfiguration(
    val defaultTuningProfileId: String,
    val referenceStandardA4Hz: Double?,
    val tuningModeLabelFa: String,
    val validationStatus: ValidationStatus,
    val notesFa: String
)

@JsonClass(generateAdapter = true)
data class AlternativeTuningProfile(
    val tuningProfileId: String,
    val nameFa: String,
    val dastgahOrSystemFa: String,
    val adjustmentsSummaryFa: String,
    val validationStatus: ValidationStatus
)

@JsonClass(generateAdapter = true)
data class CalibrationMetadata(
    val recommendedMicDistanceCm: Int,
    val expectedDecayProfileFa: String,
    val noiseFloorNoteFa: String,
    val validationStatus: ValidationStatus
)

sealed interface InstrumentProfileParseResult {
    data class Success(val profile: InstrumentProfile) : InstrumentProfileParseResult
    data class Failure(val reason: ParseFailureReason, val message: String) : InstrumentProfileParseResult
}

enum class ParseFailureReason {
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    INVALID_PROFILE_STRUCTURE
}

data class SemanticVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)

    companion object {
        fun parseOrNull(raw: String): SemanticVersion? {
            val core = raw.substringBefore('-')
            val parts = core.split('.')
            if (parts.size != 3) return null
            val major = parts[0].toIntOrNull() ?: return null
            val minor = parts[1].toIntOrNull() ?: return null
            val patch = parts[2].toIntOrNull() ?: return null
            if (major < 0 || minor < 0 || patch < 0) return null
            return SemanticVersion(major, minor, patch)
        }
    }
}
