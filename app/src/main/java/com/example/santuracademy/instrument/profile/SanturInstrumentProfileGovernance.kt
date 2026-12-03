package com.example.santuracademy.instrument.profile

import com.squareup.moshi.JsonClass

/**
 * Phase 3-G: Governance category for a Santur instrument profile.
 *
 * Strictly separates generic structural defaults, user-created custom profiles,
 * expert-validated profiles, and non-production demonstration profiles.
 */
enum class InstrumentProfileCategory(
    val labelFa: String,
    val descriptionFa: String
) {
    GENERIC(
        labelFa = "پروفایل عمومی",
        descriptionFa = "ساختار عمومی ساز بدون ادعای نگاشت نت تأییدشده."
    ),
    USER_CUSTOM(
        labelFa = "پروفایل شخصی",
        descriptionFa = "پروفایل ساخته‌شده توسط کاربر با تنظیمات قابل ویرایش."
    ),
    EXPERT_VALIDATED(
        labelFa = "پروفایل تأییدشده توسط متخصص",
        descriptionFa = "پروفایل دارای تأییدیه مستند، منبع و سابقه ممیزی متخصص سنتور."
    ),
    DEMONSTRATION(
        labelFa = "پروفایل نمایشی",
        descriptionFa = "صرفاً برای تست و نمایش آموزشی؛ هرگز برای تشخیص نت واقعی معتبر نیست."
    )
}

/**
 * Phase 3-G: Explicit five-state expert validation lifecycle.
 *
 * Only [VALIDATED] with complete, version-matched, auditable provenance may be
 * treated as valid. All other states are strictly unusable for real musical recognition.
 */
enum class ExpertValidationStatus(
    val labelFa: String,
    val badgeSummaryFa: String
) {
    DRAFT(
        labelFa = "تأییدنشده",
        badgeSummaryFa = "پیش‌نویس محلی — اطلاعات موسیقایی تأیید نشده"
    ),
    PENDING_EXPERT_VALIDATION(
        labelFa = "در انتظار بررسی متخصص",
        badgeSummaryFa = "ارسال‌شده برای بررسی — غیرقابل استفاده در تشخیص نت"
    ),
    VALIDATED(
        labelFa = "تأییدشده توسط متخصص",
        badgeSummaryFa = "مستند و ممیزی‌شده برای همین نسخه پروفایل"
    ),
    REJECTED(
        labelFa = "ردشده",
        badgeSummaryFa = "توسط متخصص رد شده و غیرقابل استفاده است"
    ),
    SUPERSEDED(
        labelFa = "نسخه قدیمی",
        badgeSummaryFa = "منسوخ شده و نباید به‌عنوان نسخه معتبر فعلی استفاده شود"
    )
}

/**
 * Granular scope of a validation record so structural validation and
 * partial/full musical mapping validation are strictly decoupled.
 */
enum class ValidationScope(val labelFa: String) {
    STRUCTURAL_SPEC("ساختار فیزیکی و خرک‌ها"),
    STRING_GROUP_SPEC("گروه‌های سیمی"),
    INDIVIDUAL_STRING_SPEC("مشخصات سیم‌های منفرد"),
    MUSICAL_MAPPING_PARTIAL("نگاشت موسیقایی جزئی"),
    MUSICAL_MAPPING_FULL("نگاشت موسیقایی کامل")
}

/**
 * Auditable provenance proving who validated a specific version of a profile or mapping section
 * and based on what documented musical/technical source.
 */
@JsonClass(generateAdapter = true)
data class ValidationProvenance(
    val sourceTitleFa: String,
    val sourceReference: String,
    val expertName: String,
    val expertRoleFa: String,
    val validatedProfileVersion: Int,
    val validatedAtEpochMs: Long,
    val validationScope: ValidationScope,
    val notesFa: String = ""
) {
    fun isCompleteForVersion(expectedVersion: Int): Boolean =
        sourceTitleFa.isNotBlank() &&
            sourceReference.isNotBlank() &&
            expertName.isNotBlank() &&
            expertRoleFa.isNotBlank() &&
            validatedProfileVersion > 0 &&
            validatedProfileVersion == expectedVersion &&
            validatedAtEpochMs > 0L
}

/**
 * Immutable audit trail entry recorded for every validation or edit-invalidation transition.
 */
@JsonClass(generateAdapter = true)
data class ValidationAuditRecord(
    val recordId: String,
    val profileId: String,
    val profileVersion: Int,
    val previousStatus: ExpertValidationStatus?,
    val newStatus: ExpertValidationStatus,
    val scope: ValidationScope,
    val targetSectionId: String? = null,
    val provenance: ValidationProvenance? = null,
    val reasonFa: String,
    val timestampEpochMs: Long
)

// ---- Structural Data Layer (Strictly separated from Musical Mapping) ----

@JsonClass(generateAdapter = true)
data class KharakPositionSpec(
    val kharakIndex: Int,
    val side: InstrumentSide,
    val orderIndex: Int,
    val normalizedX: Float,
    val normalizedY: Float,
    val labelFa: String
)

@JsonClass(generateAdapter = true)
data class IndividualStringSpec(
    val stringIndexInGroup: Int,
    val gaugeMm: Float? = null,
    val materialFa: String? = null,
    val notesFa: String = ""
)

@JsonClass(generateAdapter = true)
data class SanturStringGroupSpec(
    val groupId: String,
    val kharakIndex: Int,
    val side: InstrumentSide,
    val stringsPerGroup: Int,
    val labelFa: String,
    val kharakPosition: KharakPositionSpec,
    val individualStrings: List<IndividualStringSpec> = emptyList()
)

@JsonClass(generateAdapter = true)
data class InstrumentStructuralSettings(
    val bodyWoodFa: String? = null,
    val scaleLengthNoteFa: String? = null,
    val recommendedMicDistanceCm: Int = 45,
    val additionalNotesFa: String = ""
)

@JsonClass(generateAdapter = true)
data class InstrumentStructuralSpec(
    val kharakCount: Int,
    val kharakPositions: List<KharakPositionSpec>,
    val stringGroups: List<SanturStringGroupSpec>,
    val defaultStringsPerGroup: Int,
    val structuralSettings: InstrumentStructuralSettings = InstrumentStructuralSettings()
) {
    val estimatedTotalStrings: Int
        get() = stringGroups.sumOf { it.stringsPerGroup }
}

// ---- Optional Musical Mapping Layer (Independently & Partially Validatable) ----

@JsonClass(generateAdapter = true)
data class MusicalMappingEntrySpec(
    val entryId: String,
    val groupId: String,
    val slotId: String,
    val expectedFrequencyHz: Double? = null,
    val toleranceCents: Double = DEFAULT_MAPPING_TOLERANCE_CENTS,
    val musicalLabelFa: String? = null,
    val scientificPitchLabel: String? = null,
    val microtonalNoteFa: String? = null,
    val validationStatus: ExpertValidationStatus = ExpertValidationStatus.DRAFT,
    val validatedProfileVersion: Int? = null,
    val provenance: ValidationProvenance? = null
) {
    companion object {
        const val DEFAULT_MAPPING_TOLERANCE_CENTS = 15.0
    }
}

@JsonClass(generateAdapter = true)
data class MusicalMappingSectionSpec(
    val sectionId: String,
    val titleFa: String,
    val scope: ValidationScope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
    val entries: List<MusicalMappingEntrySpec> = emptyList(),
    val validationStatus: ExpertValidationStatus = ExpertValidationStatus.DRAFT,
    val validatedProfileVersion: Int? = null,
    val provenance: ValidationProvenance? = null
)

@JsonClass(generateAdapter = true)
data class InstrumentMusicalMapping(
    val mappingId: String,
    val tuningSystemLabelFa: String,
    val referenceStandardA4Hz: Double? = null,
    val sections: List<MusicalMappingSectionSpec> = emptyList(),
    val notesFa: String = ""
) {
    fun allEntries(): List<MusicalMappingEntrySpec> = sections.flatMap { it.entries }
}

/**
 * Phase 3-G canonical Santur Instrument Profile aggregate.
 *
 * Enforces strict separation between [structuralSpec] and optional [musicalMapping],
 * monotonic integer [version] tracking, learner isolation via [ownerLearnerId],
 * system profile protection via [isSystemProfile], and full [validationHistory].
 */
data class SanturInstrumentProfile(
    val profileId: String,
    val nameFa: String,
    val creatorNameFa: String,
    val ownerLearnerId: String? = null,
    val category: InstrumentProfileCategory,
    val version: Int = 1,
    val isSystemProfile: Boolean = false,
    val structuralSpec: InstrumentStructuralSpec,
    val structuralValidationStatus: ExpertValidationStatus = ExpertValidationStatus.DRAFT,
    val structuralProvenance: ValidationProvenance? = null,
    val musicalMapping: InstrumentMusicalMapping? = null,
    val overallValidationStatus: ExpertValidationStatus = ExpertValidationStatus.DRAFT,
    val overallProvenance: ValidationProvenance? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val validationHistory: List<ValidationAuditRecord> = emptyList()
) {
    /**
     * Converts this governed Phase 3-G profile into the legacy rendering-compatible
     * [InstrumentProfile] consumed by [com.example.santuracademy.instrument.engine.InstrumentEngine],
     * [com.example.santuracademy.app.screens.SanturInstrumentLayoutScreen], and
     * [com.example.santuracademy.app.screens.SanturPracticeScreen].
     */
    fun toEngineInstrumentProfile(): InstrumentProfile {
        val groups = structuralSpec.stringGroups.map { group ->
            val y = group.kharakPosition.normalizedY.coerceIn(0.04f, 0.96f)
            val startX = (0.08f + (1f - y) * 0.16f).coerceIn(0.05f, 0.35f)
            val endX = (1f - startX).coerceIn(0.65f, 0.95f)
            val zones = if (group.side == InstrumentSide.LEFT_SEFID) {
                listOf(
                    PlayableZone(
                        slotId = "${group.groupId}_SEFID",
                        registerId = "SEFID",
                        strikeNormalizedX = (group.kharakPosition.normalizedX + 0.08f).coerceIn(0.35f, 0.55f),
                        labelFa = "ناحیه سفید خرک ${group.kharakIndex}"
                    ),
                    PlayableZone(
                        slotId = "${group.groupId}_POSHT",
                        registerId = "POSHT_KHARAK",
                        strikeNormalizedX = (group.kharakPosition.normalizedX - 0.10f).coerceIn(0.15f, 0.35f),
                        labelFa = "ناحیه پشت‌خرک ${group.kharakIndex}"
                    )
                )
            } else {
                listOf(
                    PlayableZone(
                        slotId = "${group.groupId}_ZARD",
                        registerId = "ZARD",
                        strikeNormalizedX = (group.kharakPosition.normalizedX - 0.08f).coerceIn(0.55f, 0.78f),
                        labelFa = "ناحیه زرد خرک ${group.kharakIndex}"
                    )
                )
            }
            StringGroupDefinition(
                groupId = group.groupId,
                kharakIndex = group.kharakIndex,
                side = group.side,
                stringsPerGroup = group.stringsPerGroup,
                labelFa = group.labelFa,
                bridgePosition = BridgePosition(
                    normalizedX = group.kharakPosition.normalizedX,
                    normalizedY = group.kharakPosition.normalizedY,
                    sideLabelFa = if (group.side == InstrumentSide.RIGHT_ZARD) "خرک راست" else "خرک چپ"
                ),
                stringSpan = StringSpan(startX = startX, endX = endX, y = y),
                playableZones = zones
            )
        }

        val allSlots = groups.flatMap { it.playableZones }
        val lowestSlot = allSlots.firstOrNull()?.slotId ?: "R1_ZARD"
        val highestSlot = allSlots.lastOrNull()?.slotId ?: lowestSlot
        val legacyValidation = overallValidationStatus.toLegacyValidationStatus(category)
        val report = InstrumentProfileValidationService.evaluateProfile(this)

        val mappedNotes = musicalMapping?.allEntries()?.map { entry ->
            val entryVerified = entry.entryId in report.validatedEntryIds
            NoteMappingEntry(
                slotId = entry.slotId,
                groupId = entry.groupId,
                pitchLabelFa = if (entryVerified && !entry.musicalLabelFa.isNullOrBlank()) {
                    entry.musicalLabelFa
                } else {
                    "اطلاعات موسیقایی تأیید نشده"
                },
                scientificNotation = if (entryVerified) entry.scientificPitchLabel else null,
                referenceFrequencyHz = if (entryVerified) entry.expectedFrequencyHz else null,
                validationStatus = if (entryVerified) {
                    ValidationStatus.EXPERT_VERIFIED
                } else {
                    entry.validationStatus.toLegacyValidationStatus(category)
                },
                expertReviewNoteFa = if (entryVerified) {
                    "تأییدشده توسط ${entry.provenance?.expertName.orEmpty()} (نسخه $version)"
                } else {
                    "نگاشت موسیقایی نامعتبر یا در انتظار بررسی متخصص است."
                }
            )
        }.orEmpty()

        val rightCount = groups.count { it.side == InstrumentSide.RIGHT_ZARD }
        val leftCount = groups.count { it.side == InstrumentSide.LEFT_SEFID }
        return InstrumentProfile(
            schemaVersion = "1.1.0",
            profileId = profileId,
            profileVersion = "v$version",
            validationStatus = legacyValidation,
            identity = InstrumentIdentity(
                id = profileId,
                family = "santur",
                persianName = nameFa,
                englishName = "Santur ${structuralSpec.kharakCount}-Kharak ($profileId)",
                origin = "ایران",
                descriptionFa = "${category.labelFa} • سازنده: $creatorNameFa • وضعیت: ${overallValidationStatus.labelFa}"
            ),
            model = InstrumentModel(
                modelCode = "SANTUR_${structuralSpec.kharakCount}K_${category.name}",
                kharakCount = structuralSpec.kharakCount,
                sideCount = if (rightCount > 0 && leftCount > 0) 2 else 1,
                stringGroupsPerSide = maxOf(rightCount, leftCount, 1),
                totalStringGroups = groups.size,
                stringsPerGroup = structuralSpec.defaultStringsPerGroup,
                estimatedTotalStrings = structuralSpec.estimatedTotalStrings,
                bridgeArrangementFa = "$rightCount خرک راست (سیم زرد) و $leftCount خرک چپ (سفید و پشت‌خرک)"
            ),
            registerRange = PlayableRegisterRange(
                lowestSlotId = lowestSlot,
                highestSlotId = highestSlot,
                validationStatus = legacyValidation,
                notesFa = if (report.isMusicalMappingUsable) {
                    "بخش‌های تأییدشده توسط متخصص دارای منبع مستند هستند."
                } else {
                    "اطلاعات موسیقایی تأیید نشده است؛ هیچ فرکانس یا نام نت تأییدنشده معتبر فرض نمی‌شود."
                },
                registers = listOf(
                    RegisterDefinition("ZARD", "ناحیه سیم‌های زرد (سمت راست)", "خرک‌های سمت راست", legacyValidation),
                    RegisterDefinition("SEFID", "ناحیه سیم‌های سفید (سمت چپ)", "خرک‌های سمت چپ", legacyValidation),
                    RegisterDefinition("POSHT_KHARAK", "ناحیه پشت‌خرک (سمت چپ بالا)", "بخش پشت خرک‌های چپ", legacyValidation)
                )
            ),
            stringGroups = groups,
            noteMappings = mappedNotes,
            tuningConfiguration = TuningConfiguration(
                defaultTuningProfileId = musicalMapping?.mappingId ?: "unvalidated_none",
                referenceStandardA4Hz = if (report.isMusicalMappingUsable) musicalMapping?.referenceStandardA4Hz else null,
                tuningModeLabelFa = musicalMapping?.tuningSystemLabelFa
                    ?: "نگاشت موسیقایی نامعتبر (اطلاعات موسیقایی تأیید نشده)",
                validationStatus = legacyValidation,
                notesFa = if (report.isMusicalMappingUsable) {
                    "نگاشت موسیقایی مطابق تأییدیه نسخه $version ثبت شده است."
                } else {
                    "تا پیش از تأیید کارشناس سنتور، هیچ نگاشت نت یا کوکی برای تشخیص صدا معتبر فرض نمی‌شود."
                }
            ),
            alternativeTuningProfiles = emptyList(),
            calibrationMetadata = CalibrationMetadata(
                recommendedMicDistanceCm = structuralSpec.structuralSettings.recommendedMicDistanceCm,
                expectedDecayProfileFa = "طنین سیم سنتور — مستقل از نگاشت نت.",
                noiseFloorNoteFa = "محیط آرام برای اندازه‌گیری دقیق‌تر فرکانس خام پیشنهاد می‌شود.",
                validationStatus = structuralValidationStatus.toLegacyValidationStatus(category)
            )
        )
    }
}

fun ExpertValidationStatus.toLegacyValidationStatus(
    category: InstrumentProfileCategory
): ValidationStatus = when {
    category == InstrumentProfileCategory.DEMONSTRATION -> ValidationStatus.DRAFT
    this == ExpertValidationStatus.VALIDATED -> ValidationStatus.EXPERT_VERIFIED
    this == ExpertValidationStatus.PENDING_EXPERT_VALIDATION -> ValidationStatus.PENDING_EXPERT_VALIDATION
    else -> ValidationStatus.DRAFT
}

/**
 * Factory helpers for building well-formed structural layouts for any kharak count
 * (e.g., 9, 10, 11, 12 kharaks) without hardcoding 9-kharak assumptions.
 */
object SanturStructuralSpecFactory {
    const val MIN_KHARAK_COUNT = 1
    const val MAX_KHARAK_COUNT = 24
    const val MIN_STRINGS_PER_GROUP = 1
    const val MAX_STRINGS_PER_GROUP = 8

    fun buildStandardDualSideLayout(
        kharakCount: Int,
        stringsPerGroup: Int = 4,
        includeSampleIndividualStrings: Boolean = false,
        structuralSettings: InstrumentStructuralSettings = InstrumentStructuralSettings()
    ): InstrumentStructuralSpec {
        require(kharakCount in MIN_KHARAK_COUNT..MAX_KHARAK_COUNT) {
            "تعداد خرک باید بین $MIN_KHARAK_COUNT تا $MAX_KHARAK_COUNT باشد."
        }
        require(stringsPerGroup in MIN_STRINGS_PER_GROUP..MAX_STRINGS_PER_GROUP) {
            "تعداد سیم در هر گروه باید بین $MIN_STRINGS_PER_GROUP تا $MAX_STRINGS_PER_GROUP باشد."
        }

        val yStep = if (kharakCount <= 1) 0f else 0.80f / (kharakCount - 1).toFloat()
        val rightPositions = mutableListOf<KharakPositionSpec>()
        val leftPositions = mutableListOf<KharakPositionSpec>()
        val groups = mutableListOf<SanturStringGroupSpec>()

        for (idx in 1..kharakCount) {
            val yRight = (0.90f - (idx - 1) * yStep).coerceIn(0.08f, 0.92f)
            val xRight = (0.78f - (idx - 1) * (0.08f / kharakCount.coerceAtLeast(1))).coerceIn(0.66f, 0.82f)
            val rightPos = KharakPositionSpec(
                kharakIndex = idx,
                side = InstrumentSide.RIGHT_ZARD,
                orderIndex = idx,
                normalizedX = xRight,
                normalizedY = yRight,
                labelFa = "خرک $idx راست (زرد)"
            )
            rightPositions += rightPos
            groups += SanturStringGroupSpec(
                groupId = "R$idx",
                kharakIndex = idx,
                side = InstrumentSide.RIGHT_ZARD,
                stringsPerGroup = stringsPerGroup,
                labelFa = "خرک $idx راست (سیم زرد)",
                kharakPosition = rightPos,
                individualStrings = if (includeSampleIndividualStrings) {
                    (1..stringsPerGroup).map { s ->
                        IndividualStringSpec(
                            stringIndexInGroup = s,
                            materialFa = "برنجی/زرد (نمونه ساختاری)"
                        )
                    }
                } else {
                    emptyList()
                }
            )
        }

        for (idx in 1..kharakCount) {
            val yLeft = (0.85f - (idx - 1) * yStep).coerceIn(0.05f, 0.89f)
            val xLeft = (0.32f + (idx - 1) * (0.08f / kharakCount.coerceAtLeast(1))).coerceIn(0.28f, 0.44f)
            val leftPos = KharakPositionSpec(
                kharakIndex = idx,
                side = InstrumentSide.LEFT_SEFID,
                orderIndex = kharakCount + idx,
                normalizedX = xLeft,
                normalizedY = yLeft,
                labelFa = "خرک $idx چپ (سفید و پشت‌خرک)"
            )
            leftPositions += leftPos
            groups += SanturStringGroupSpec(
                groupId = "L$idx",
                kharakIndex = idx,
                side = InstrumentSide.LEFT_SEFID,
                stringsPerGroup = stringsPerGroup,
                labelFa = "خرک $idx چپ (سفید و پشت‌خرک)",
                kharakPosition = leftPos,
                individualStrings = if (includeSampleIndividualStrings) {
                    (1..stringsPerGroup).map { s ->
                        IndividualStringSpec(
                            stringIndexInGroup = s,
                            materialFa = "فولادی/سفید (نمونه ساختاری)"
                        )
                    }
                } else {
                    emptyList()
                }
            )
        }

        return InstrumentStructuralSpec(
            kharakCount = kharakCount,
            kharakPositions = rightPositions + leftPositions,
            stringGroups = groups,
            defaultStringsPerGroup = stringsPerGroup,
            structuralSettings = structuralSettings
        )
    }
}

/**
 * Built-in system profiles shipped offline with SANTURA Academy.
 * Neither claims to be an expert-validated musical mapping.
 */
object BuiltInSanturProfiles {
    const val GENERIC_9_KHARAK_ID = "iranian_santur_9_kharak"
    const val DEMO_9_KHARAK_ID = "santura_demo_9_kharak_profile"

    fun createBuiltInSystemProfiles(seedTimestampMs: Long = 1_700_000_000_000L): List<SanturInstrumentProfile> = listOf(
        genericNineKharakProfile(seedTimestampMs),
        demonstrationNineKharakProfile(seedTimestampMs)
    )

    fun genericNineKharakProfile(timestampMs: Long = 1_700_000_000_000L): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(
            kharakCount = 9,
            stringsPerGroup = 4,
            includeSampleIndividualStrings = false,
            structuralSettings = InstrumentStructuralSettings(
                bodyWoodFa = "ساختار عمومی سنتور ۹ خرک",
                scaleLengthNoteFa = "ابعاد و جایگاه‌های نسبی بدون ادعای کوک یا نت قطعی",
                recommendedMicDistanceCm = 45,
                additionalNotesFa = "پروفایل عمومی پایه برای آموزش و تمرین بدون نگاشت نت تأییدشده."
            )
        )
        return SanturInstrumentProfile(
            profileId = GENERIC_9_KHARAK_ID,
            nameFa = "سنتور ایرانی ۹ خرک (پروفایل عمومی)",
            creatorNameFa = "سامانه SANTURA Academy",
            ownerLearnerId = null,
            category = InstrumentProfileCategory.GENERIC,
            version = 1,
            isSystemProfile = true,
            structuralSpec = structural,
            structuralValidationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
            structuralProvenance = null,
            musicalMapping = null,
            overallValidationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
            overallProvenance = null,
            createdAtEpochMs = timestampMs,
            updatedAtEpochMs = timestampMs,
            validationHistory = listOf(
                ValidationAuditRecord(
                    recordId = "audit_builtin_generic_9k_v1",
                    profileId = GENERIC_9_KHARAK_ID,
                    profileVersion = 1,
                    previousStatus = null,
                    newStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
                    scope = ValidationScope.STRUCTURAL_SPEC,
                    reasonFa = "پروفایل عمومی پایه ایجاد شد؛ نگاشت موسیقایی ندارد و در انتظار بررسی متخصص است.",
                    timestampEpochMs = timestampMs
                )
            )
        )
    }

    fun demonstrationNineKharakProfile(timestampMs: Long = 1_700_000_000_000L): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(
            kharakCount = 9,
            stringsPerGroup = 4,
            includeSampleIndividualStrings = true,
            structuralSettings = InstrumentStructuralSettings(
                bodyWoodFa = "پروفایل نمایشی برای تست ساختار",
                scaleLengthNoteFa = "داده‌های نمایشی صرفاً برای بررسی رابط کاربری و جریان اعتبارسنجی",
                recommendedMicDistanceCm = 45,
                additionalNotesFa = "این پروفایل نمایشی است و هرگز نباید به‌عنوان پروفایل معتبر تشخیص نت استفاده شود."
            )
        )
        val demoMapping = InstrumentMusicalMapping(
            mappingId = "demo_mapping_non_authoritative",
            tuningSystemLabelFa = "قالب نمایشی (غیرمعتبر برای تشخیص نت)",
            referenceStandardA4Hz = null,
            sections = listOf(
                MusicalMappingSectionSpec(
                    sectionId = "demo_section_zard",
                    titleFa = "بخش نمایشی سیم‌های زرد (تأییدنشده)",
                    scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                    entries = listOf(
                        MusicalMappingEntrySpec(
                            entryId = "demo_entry_r1",
                            groupId = "R1",
                            slotId = "R1_ZARD",
                            expectedFrequencyHz = null,
                            musicalLabelFa = "اطلاعات موسیقایی تأیید نشده",
                            scientificPitchLabel = null,
                            validationStatus = ExpertValidationStatus.DRAFT
                        )
                    ),
                    validationStatus = ExpertValidationStatus.DRAFT
                )
            ),
            notesFa = "پروفایل نمایشی صرفاً برای آموزش ساختار و تست؛ فاقد اعتبار تخصصی است."
        )
        return SanturInstrumentProfile(
            profileId = DEMO_9_KHARAK_ID,
            nameFa = "سنتور ۹ خرک نمایشی (فقط تست)",
            creatorNameFa = "سامانه SANTURA Academy",
            ownerLearnerId = null,
            category = InstrumentProfileCategory.DEMONSTRATION,
            version = 1,
            isSystemProfile = true,
            structuralSpec = structural,
            structuralValidationStatus = ExpertValidationStatus.DRAFT,
            structuralProvenance = null,
            musicalMapping = demoMapping,
            overallValidationStatus = ExpertValidationStatus.DRAFT,
            overallProvenance = null,
            createdAtEpochMs = timestampMs,
            updatedAtEpochMs = timestampMs,
            validationHistory = listOf(
                ValidationAuditRecord(
                    recordId = "audit_builtin_demo_9k_v1",
                    profileId = DEMO_9_KHARAK_ID,
                    profileVersion = 1,
                    previousStatus = null,
                    newStatus = ExpertValidationStatus.DRAFT,
                    scope = ValidationScope.STRUCTURAL_SPEC,
                    reasonFa = "پروفایل نمایشی صرفاً جهت تست و نمایش ساختار ساخته شد و برای تشخیص نت غیرمجاز است.",
                    timestampEpochMs = timestampMs
                )
            )
        )
    }
}
