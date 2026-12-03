package com.example.santuracademy.instrument.profile

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Versioned JSON serializer, deserializer, and strict structural validator for [InstrumentTargetProfile].
 *
 * Enforces:
 * - Supported semantic schema major version ([SUPPORTED_SCHEMA_MAJOR]).
 * - Non-blank identifiers, names, family, and source attribution.
 * - Positive kharak/course count and non-empty string groups/positions.
 * - Unique group IDs and globally unique stable position IDs.
 * - Strict rejection of zero, negative, NaN, or infinite target/reference frequencies.
 * - Strict rejection of a VERIFIED position that omits targetFrequencyHz (no silent zero substitution).
 */
class InstrumentTargetProfileParser(
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
) {
    private val adapter = moshi.adapter(InstrumentTargetProfile::class.java)

    fun parse(json: String): InstrumentTargetProfileParseResult {
        val profile = try {
            adapter.fromJson(json)
        } catch (e: Exception) {
            return InstrumentTargetProfileParseResult.Failure(
                reason = TargetProfileFailureReason.MALFORMED_JSON,
                messageFa = "خطا در خواندن JSON پروفایل هدف ساز: ${e.message}"
            )
        } ?: return InstrumentTargetProfileParseResult.Failure(
            reason = TargetProfileFailureReason.MALFORMED_JSON,
            messageFa = "پروفایل هدف ساز خالی است."
        )

        return validate(profile)
    }

    fun serialize(profile: InstrumentTargetProfile): String = adapter.toJson(profile)

    fun validate(profile: InstrumentTargetProfile): InstrumentTargetProfileParseResult {
        val parsedSchema = SemanticVersion.parseOrNull(profile.schemaVersion)
            ?: return InstrumentTargetProfileParseResult.Failure(
                reason = TargetProfileFailureReason.UNSUPPORTED_SCHEMA_VERSION,
                messageFa = "نسخه اسکیما نامعتبر است: ${profile.schemaVersion}"
            )

        if (parsedSchema.major != SUPPORTED_SCHEMA_MAJOR) {
            return InstrumentTargetProfileParseResult.Failure(
                reason = TargetProfileFailureReason.UNSUPPORTED_SCHEMA_VERSION,
                messageFa = "نسخه اسکیما ${profile.schemaVersion} پشتیبانی نمی‌شود (نسخه اصلی مجاز: $SUPPORTED_SCHEMA_MAJOR)."
            )
        }

        if (profile.dataVersion.isBlank()) {
            return invalidStructure("نسخه داده (dataVersion) نباید خالی باشد.")
        }
        if (profile.instrumentId.isBlank()) {
            return invalidStructure("شناسه ساز (instrumentId) نباید خالی باشد.")
        }
        if (profile.instrumentNameFa.isBlank() || profile.instrumentFamily.isBlank()) {
            return invalidStructure("نام ساز و خانواده ساز نباید خالی باشند.")
        }
        if (profile.sourceAttribution.isBlank()) {
            return invalidStructure("منبع داده (sourceAttribution) باید به‌صورت شفاف ثبت شود.")
        }
        if (profile.kharakOrCourseCount <= 0) {
            return invalidStructure("تعداد خرک یا دسته‌سیم باید بزرگ‌تر از صفر باشد.")
        }
        if (profile.tuningSystem.tuningSystemId.isBlank() || profile.tuningSystem.sourceAttribution.isBlank()) {
            return invalidStructure("شناسه و منبع سیستم کوک نباید خالی باشند.")
        }

        profile.tuningSystem.referenceFrequencyHz?.let { refHz ->
            if (!isValidPositiveFiniteFrequency(refHz)) {
                return InstrumentTargetProfileParseResult.Failure(
                    reason = TargetProfileFailureReason.INVALID_FREQUENCY,
                    messageFa = "فرکانس مرجع سیستم کوک نامعتبر است: $refHz"
                )
            }
        }

        if (profile.stringGroups.isEmpty()) {
            return invalidStructure("حداقل یک گروه سیمی باید در پروفایل هدف تعریف شود.")
        }

        val seenGroupIds = HashSet<String>()
        val seenPositionIds = HashSet<String>()

        for (group in profile.stringGroups) {
            if (group.groupId.isBlank() || group.displayNameFa.isBlank()) {
                return invalidStructure("شناسه یا عنوان گروه سیمی خالی است.")
            }
            if (!seenGroupIds.add(group.groupId)) {
                return InstrumentTargetProfileParseResult.Failure(
                    reason = TargetProfileFailureReason.DUPLICATE_GROUP_ID,
                    messageFa = "شناسه گروه سیمی تکراری است: ${group.groupId}"
                )
            }
            if (group.positions.isEmpty()) {
                return invalidStructure("گروه سیمی ${group.groupId} هیچ جایگاه سیمی ندارد.")
            }

            for (pos in group.positions) {
                if (pos.positionId.isBlank() || pos.displayLabelFa.isBlank()) {
                    return invalidStructure("شناسه یا برچسب جایگاه سیمی در گروه ${group.groupId} خالی است.")
                }
                if (pos.groupId != group.groupId) {
                    return invalidStructure("شناسه گروه جایگاه ${pos.positionId} با گروه والد (${group.groupId}) همخوانی ندارد.")
                }
                if (pos.orderIndex <= 0) {
                    return invalidStructure("شماره ترتیب جایگاه ${pos.positionId} باید بزرگ‌تر از صفر باشد.")
                }
                if (!seenPositionIds.add(pos.positionId)) {
                    return InstrumentTargetProfileParseResult.Failure(
                        reason = TargetProfileFailureReason.DUPLICATE_POSITION_ID,
                        messageFa = "شناسه جایگاه سیمی تکراری است: ${pos.positionId}"
                    )
                }

                pos.targetFrequencyHz?.let { targetHz ->
                    if (!isValidPositiveFiniteFrequency(targetHz)) {
                        return InstrumentTargetProfileParseResult.Failure(
                            reason = TargetProfileFailureReason.INVALID_FREQUENCY,
                            messageFa = "فرکانس هدف جایگاه ${pos.positionId} نامعتبر است: $targetHz"
                        )
                    }
                }

                pos.referenceFrequencyHz?.let { refHz ->
                    if (!isValidPositiveFiniteFrequency(refHz)) {
                        return InstrumentTargetProfileParseResult.Failure(
                            reason = TargetProfileFailureReason.INVALID_FREQUENCY,
                            messageFa = "فرکانس مرجع جایگاه ${pos.positionId} نامعتبر است: $refHz"
                        )
                    }
                }

                if (pos.validationStatus == TargetValidationStatus.VERIFIED && pos.targetFrequencyHz == null) {
                    return invalidStructure(
                        "جایگاه ${pos.positionId} نمی‌تواند بدون فرکانس هدف معتبر در وضعیت VERIFIED باشد."
                    )
                }
            }
        }

        return InstrumentTargetProfileParseResult.Success(profile)
    }

    private fun isValidPositiveFiniteFrequency(hz: Double): Boolean =
        hz.isFinite() && hz > 0.0

    private fun invalidStructure(messageFa: String): InstrumentTargetProfileParseResult.Failure =
        InstrumentTargetProfileParseResult.Failure(
            reason = TargetProfileFailureReason.INVALID_STRUCTURE,
            messageFa = messageFa
        )

    companion object {
        const val SUPPORTED_SCHEMA_MAJOR = 1
    }
}
