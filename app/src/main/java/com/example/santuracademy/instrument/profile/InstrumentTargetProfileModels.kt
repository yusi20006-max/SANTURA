package com.example.santuracademy.instrument.profile

import com.squareup.moshi.JsonClass

/**
 * Phase 2-D: Explicit validation lifecycle states for instrument target profiles and tuning targets.
 *
 * All initial Santur target definitions MUST remain [PENDING_EXPERT_VALIDATION] until verified
 * by an Iranian Santur specialist. Missing or unverified targets are never silently substituted.
 */
enum class TargetValidationStatus {
    PENDING_EXPERT_VALIDATION,
    VERIFIED,
    REJECTED,
    INCOMPLETE
}

/**
 * Data-driven string group role. Supports the three classical Santur groups
 * ([YELLOW], [WHITE], [POSHT_KHARAK]) as well as arbitrary [CUSTOM] groups for future instruments.
 */
enum class StringGroupRole {
    YELLOW,
    WHITE,
    POSHT_KHARAK,
    CUSTOM
}

/**
 * Metadata describing the tuning system associated with an [InstrumentTargetProfile].
 * Does not assume 12-TET piano tuning.
 */
@JsonClass(generateAdapter = true)
data class TuningSystemMetadata(
    val tuningSystemId: String,
    val displayNameFa: String,
    val displayNameEn: String,
    val descriptionFa: String,
    val referenceFrequencyHz: Double? = null,
    val validationStatus: TargetValidationStatus = TargetValidationStatus.PENDING_EXPERT_VALIDATION,
    val sourceAttribution: String
)

/**
 * Single selectable string position / course target within a string group.
 *
 * [targetFrequencyHz] is strictly optional (`null` when unverified or not yet defined) and MUST
 * never be represented as `0.0` when missing.
 */
@JsonClass(generateAdapter = true)
data class StringPositionTarget(
    val positionId: String,
    val groupId: String,
    val orderIndex: Int,
    val displayLabelFa: String,
    val shortLabelFa: String,
    val targetFrequencyHz: Double? = null,
    val referenceFrequencyHz: Double? = null,
    val validationStatus: TargetValidationStatus = TargetValidationStatus.PENDING_EXPERT_VALIDATION,
    val notesFa: String = ""
)

/**
 * A logical horizontal group of string positions (e.g., Yellow, White, Posht-Kharak on a Santur,
 * or any other grouping on future instruments).
 */
@JsonClass(generateAdapter = true)
data class StringGroupTargetDefinition(
    val groupId: String,
    val role: StringGroupRole,
    val displayNameFa: String,
    val displayNameEn: String,
    val positions: List<StringPositionTarget>
)

/**
 * Versioned, data-driven Instrument Target Profile (Phase 2-D).
 *
 * Separates instrument structure, selectable string positions, optional target frequency data,
 * tuning system metadata, validation status, and source attribution.
 * Strictly decoupled from the audio engine and tuning assessment tolerances.
 */
@JsonClass(generateAdapter = true)
data class InstrumentTargetProfile(
    val schemaVersion: String,
    val dataVersion: String,
    val instrumentId: String,
    val instrumentNameFa: String,
    val instrumentNameEn: String,
    val instrumentFamily: String,
    val kharakOrCourseCount: Int,
    val tuningSystem: TuningSystemMetadata,
    val stringGroups: List<StringGroupTargetDefinition>,
    val validationStatus: TargetValidationStatus,
    val sourceAttribution: String,
    val notesFa: String = ""
) {
    fun allPositions(): List<StringPositionTarget> = stringGroups.flatMap { it.positions }

    fun findPositionById(positionId: String): StringPositionTarget? =
        allPositions().firstOrNull { it.positionId == positionId }

    fun findGroupById(groupId: String): StringGroupTargetDefinition? =
        stringGroups.firstOrNull { it.groupId == groupId }
}

enum class TargetProfileFailureReason {
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    DUPLICATE_GROUP_ID,
    DUPLICATE_POSITION_ID,
    INVALID_FREQUENCY,
    INVALID_STRUCTURE
}

sealed interface InstrumentTargetProfileParseResult {
    data class Success(val profile: InstrumentTargetProfile) : InstrumentTargetProfileParseResult
    data class Failure(
        val reason: TargetProfileFailureReason,
        val messageFa: String
    ) : InstrumentTargetProfileParseResult
}
