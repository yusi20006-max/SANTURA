package com.example.santuracademy.instrument.profile

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class InstrumentProfileParser(
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
) {
    private val adapter = moshi.adapter(InstrumentProfile::class.java)

    fun parse(json: String): InstrumentProfileParseResult {
        val profile = try {
            adapter.fromJson(json)
        } catch (e: Exception) {
            return InstrumentProfileParseResult.Failure(
                reason = ParseFailureReason.MALFORMED_JSON,
                message = "خطا در خواندن JSON پروفایل ساز: ${e.message}"
            )
        } ?: return InstrumentProfileParseResult.Failure(
            reason = ParseFailureReason.MALFORMED_JSON,
            message = "پروفایل ساز خالی است."
        )

        val parsedVersion = SemanticVersion.parseOrNull(profile.schemaVersion)
            ?: return InstrumentProfileParseResult.Failure(
                reason = ParseFailureReason.UNSUPPORTED_SCHEMA_VERSION,
                message = "نسخه اسکیما نامعتبر است: ${profile.schemaVersion}"
            )

        if (parsedVersion.major != SUPPORTED_SCHEMA_MAJOR) {
            return InstrumentProfileParseResult.Failure(
                reason = ParseFailureReason.UNSUPPORTED_SCHEMA_VERSION,
                message = "نسخه اسکیما ${profile.schemaVersion} پشتیبانی نمی‌شود (نسخه اصلی مجاز: $SUPPORTED_SCHEMA_MAJOR)."
            )
        }

        val validationError = validateStructure(profile)
        if (validationError != null) {
            return InstrumentProfileParseResult.Failure(
                reason = ParseFailureReason.INVALID_PROFILE_STRUCTURE,
                message = validationError
            )
        }

        return InstrumentProfileParseResult.Success(profile)
    }

    private fun validateStructure(profile: InstrumentProfile): String? {
        if (profile.profileId.isBlank()) return "شناسه پروفایل ساز خالی است."
        if (profile.model.kharakCount <= 0) return "تعداد خرک‌ها باید بزرگ‌تر از صفر باشد."
        if (profile.model.stringsPerGroup <= 0) return "تعداد سیم در هر گروه باید بزرگ‌تر از صفر باشد."
        if (profile.stringGroups.isEmpty()) return "حداقل یک گروه سیمی باید در پروفایل تعریف شود."
        if (profile.stringGroups.any { it.playableZones.isEmpty() }) {
            return "هر گروه سیمی باید حداقل یک ناحیه قابل اجرا داشته باشد."
        }
        val groupIds = profile.stringGroups.map { it.groupId }
        if (groupIds.size != groupIds.toSet().size) {
            return "شناسه گروه‌های سیمی نباید تکراری باشد."
        }
        val slotIds = profile.allPlayableSlots().map { it.slotId }
        if (slotIds.size != slotIds.toSet().size) {
            return "شناسه نواحی قابل اجرا نباید تکراری باشد."
        }
        val slotSet = slotIds.toSet()
        if (profile.registerRange.lowestSlotId !in slotSet || profile.registerRange.highestSlotId !in slotSet) {
            return "محدوده پایین‌ترین یا بالاترین ناحیه قابل اجرا در گروه‌های سیمی یافت نشد."
        }
        return null
    }

    companion object {
        const val SUPPORTED_SCHEMA_MAJOR = 1
    }
}
