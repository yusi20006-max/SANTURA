package com.example.santuracademy.instrument.profile

import java.util.UUID

/**
 * Result of auditing a [SanturInstrumentProfile] against Phase 3-G validation rules.
 */
data class ProfileValidationReport(
    val profileId: String,
    val profileVersion: Int,
    val category: InstrumentProfileCategory,
    val overallStatus: ExpertValidationStatus,
    val isStructuralValidated: Boolean,
    val isMusicalMappingUsable: Boolean,
    val hasPartialMappingValidation: Boolean,
    val totalMappingEntries: Int,
    val validatedSectionIds: Set<String>,
    val unvalidatedSectionIds: Set<String>,
    val validatedEntryIds: Set<String>,
    val unvalidatedEntryIds: Set<String>,
    val effectiveMappingStatus: ExpertValidationStatus,
    val mappingStatusLabelFa: String,
    val rejectionReasonsFa: List<String>
)

sealed interface ValidationActionResult {
    data class Success(val updatedProfile: SanturInstrumentProfile) : ValidationActionResult
    data class Rejected(val reasonFa: String) : ValidationActionResult
}

/**
 * Pure, deterministic Expert Validation Framework for SANTURA Academy (Phase 3-G).
 *
 * Enforces all safety & musicological integrity invariants:
 * - DRAFT, PENDING_EXPERT_VALIDATION, REJECTED, SUPERSEDED, and DEMONSTRATION profiles
 *   are NEVER treated as valid for musical note recognition.
 * - VALIDATED is honored ONLY when auditable [ValidationProvenance] is complete AND matches
 *   the exact active [SanturInstrumentProfile.version].
 * - Structural validation NEVER implies musical mapping validation.
 * - Partial mapping validation is evaluated independently per section and entry.
 * - Editing a profile ALWAYS increments [SanturInstrumentProfile.version] and invalidates
 *   prior validation so approvals never silently carry over to modified versions.
 */
object InstrumentProfileValidationService {

    /**
     * Validates structural and optional mapping integrity before saving a new or edited profile.
     * Returns a list of Persian validation error messages (empty list means structurally valid).
     */
    fun validateProfileInput(
        nameFa: String,
        creatorNameFa: String,
        structuralSpec: InstrumentStructuralSpec,
        musicalMapping: InstrumentMusicalMapping?
    ): List<String> {
        val errors = mutableListOf<String>()
        if (nameFa.isBlank()) {
            errors += "نام پروفایل ساز نمی‌تواند خالی باشد."
        }
        if (creatorNameFa.isBlank()) {
            errors += "نام سازنده پروفایل نمی‌تواند خالی باشد."
        }
        if (structuralSpec.kharakCount !in SanturStructuralSpecFactory.MIN_KHARAK_COUNT..SanturStructuralSpecFactory.MAX_KHARAK_COUNT) {
            errors += "تعداد خرک باید بین ${SanturStructuralSpecFactory.MIN_KHARAK_COUNT} تا ${SanturStructuralSpecFactory.MAX_KHARAK_COUNT} باشد."
        }
        if (structuralSpec.defaultStringsPerGroup !in SanturStructuralSpecFactory.MIN_STRINGS_PER_GROUP..SanturStructuralSpecFactory.MAX_STRINGS_PER_GROUP) {
            errors += "تعداد سیم در هر گروه باید بین ${SanturStructuralSpecFactory.MIN_STRINGS_PER_GROUP} تا ${SanturStructuralSpecFactory.MAX_STRINGS_PER_GROUP} باشد."
        }
        if (structuralSpec.stringGroups.isEmpty()) {
            errors += "حداقل یک گروه سیمی باید در ساختار ساز تعریف شود."
        }
        val groupIds = structuralSpec.stringGroups.map { it.groupId }
        if (groupIds.any { it.isBlank() } || groupIds.size != groupIds.toSet().size) {
            errors += "شناسه گروه‌های سیمی باید غیرخالی و یکتا باشد."
        }
        if (structuralSpec.stringGroups.any {
                it.stringsPerGroup !in SanturStructuralSpecFactory.MIN_STRINGS_PER_GROUP..SanturStructuralSpecFactory.MAX_STRINGS_PER_GROUP
            }
        ) {
            errors += "تعداد سیم هر گروه باید عددی معتبر باشد."
        }
        if (structuralSpec.kharakPositions.any {
                it.normalizedX !in 0f..1f || it.normalizedY !in 0f..1f || it.kharakIndex <= 0
            }
        ) {
            errors += "مختصات نسبی و شماره خرک‌ها باید در بازه مجاز باشد."
        }

        if (musicalMapping != null) {
            val sectionIds = musicalMapping.sections.map { it.sectionId }
            if (sectionIds.any { it.isBlank() } || sectionIds.size != sectionIds.toSet().size) {
                errors += "شناسه بخش‌های نگاشت موسیقایی باید یکتا و غیرخالی باشد."
            }
            val allEntries = musicalMapping.allEntries()
            val entryIds = allEntries.map { it.entryId }
            if (entryIds.any { it.isBlank() } || entryIds.size != entryIds.toSet().size) {
                errors += "شناسه ورودی‌های نگاشت موسیقایی باید یکتا و غیرخالی باشد."
            }
            val validGroupIdSet = groupIds.toSet()
            allEntries.forEach { entry ->
                if (entry.groupId !in validGroupIdSet) {
                    errors += "گروه سیمی ${entry.groupId} در نگاشت موسیقایی با ساختار ساز همخوانی ندارد."
                }
                val freq = entry.expectedFrequencyHz
                if (freq != null && (!freq.isFinite() || freq <= 0.0 || freq > 20_000.0)) {
                    errors += "فرکانس ثبت‌شده برای ${entry.entryId} نامعتبر است."
                }
                if (!entry.toleranceCents.isFinite() || entry.toleranceCents <= 0.0 || entry.toleranceCents > 200.0) {
                    errors += "تلورانس سنت برای ${entry.entryId} خارج از بازه مجاز است."
                }
            }
        }
        return errors
    }

    /**
     * Evaluates a profile's true usability and provenance integrity for a specific expected version.
     */
    fun evaluateProfile(
        profile: SanturInstrumentProfile,
        requestedVersion: Int = profile.version
    ): ProfileValidationReport {
        val reasons = mutableListOf<String>()

        if (requestedVersion != profile.version) {
            reasons += "نسخه درخواستی ($requestedVersion) با نسخه فعلی پروفایل (${profile.version}) مطابقت ندارد."
        }
        if (profile.category == InstrumentProfileCategory.DEMONSTRATION) {
            reasons += "پروفایل نمایشی هرگز برای تشخیص نت واقعی معتبر نیست."
        }
        if (profile.overallValidationStatus == ExpertValidationStatus.REJECTED) {
            reasons += "این پروفایل توسط متخصص رد شده و غیرقابل استفاده است."
        }
        if (profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED) {
            reasons += "این نسخه پروفایل منسوخ (نسخه قدیمی) است و نباید به‌عنوان نسخه معتبر استفاده شود."
        }

        val versionMatches = requestedVersion == profile.version
        val isProfileBlocked = !versionMatches ||
            profile.category == InstrumentProfileCategory.DEMONSTRATION ||
            profile.overallValidationStatus == ExpertValidationStatus.REJECTED ||
            profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED

        val isStructuralValidated = !isProfileBlocked &&
            profile.structuralValidationStatus == ExpertValidationStatus.VALIDATED &&
            profile.structuralProvenance?.isCompleteForVersion(profile.version) == true

        if (profile.structuralValidationStatus == ExpertValidationStatus.VALIDATED &&
            profile.structuralProvenance?.isCompleteForVersion(profile.version) != true
        ) {
            reasons += "وضعیت ساختار به‌عنوان تأییدشده ثبت شده اما منبع یا شناسنامه ممیزی معتبر برای نسخه فعلی ندارد."
        }

        val validatedSectionIds = mutableSetOf<String>()
        val unvalidatedSectionIds = mutableSetOf<String>()
        val validatedEntryIds = mutableSetOf<String>()
        val unvalidatedEntryIds = mutableSetOf<String>()

        val mapping = profile.musicalMapping
        val allEntries = mapping?.allEntries().orEmpty()

        if (mapping == null || mapping.sections.isEmpty() || allEntries.isEmpty()) {
            reasons += "اطلاعات موسیقایی تأیید نشده یا نگاشت موسیقایی ثبت نشده است."
        } else {
            mapping.sections.forEach { section ->
                val sectionProvenanceValid = !isProfileBlocked &&
                    section.validationStatus == ExpertValidationStatus.VALIDATED &&
                    section.validatedProfileVersion == profile.version &&
                    section.provenance?.isCompleteForVersion(profile.version) == true &&
                    section.scope in setOf(
                        ValidationScope.MUSICAL_MAPPING_PARTIAL,
                        ValidationScope.MUSICAL_MAPPING_FULL
                    )

                if (sectionProvenanceValid) {
                    validatedSectionIds += section.sectionId
                } else {
                    unvalidatedSectionIds += section.sectionId
                }

                section.entries.forEach { entry ->
                    val entryProvenanceValid = !isProfileBlocked &&
                        sectionProvenanceValid &&
                        entry.validationStatus == ExpertValidationStatus.VALIDATED &&
                        entry.validatedProfileVersion == profile.version &&
                        entry.provenance?.isCompleteForVersion(profile.version) == true &&
                        entry.expectedFrequencyHz != null &&
                        entry.expectedFrequencyHz.isFinite() &&
                        entry.expectedFrequencyHz > 0.0

                    if (entryProvenanceValid) {
                        validatedEntryIds += entry.entryId
                    } else {
                        unvalidatedEntryIds += entry.entryId
                    }
                }
            }
        }

        val isMusicalMappingUsable = !isProfileBlocked &&
            profile.overallValidationStatus != ExpertValidationStatus.DRAFT &&
            profile.overallValidationStatus != ExpertValidationStatus.PENDING_EXPERT_VALIDATION &&
            validatedEntryIds.isNotEmpty()

        val hasPartialMappingValidation = validatedEntryIds.isNotEmpty() && unvalidatedEntryIds.isNotEmpty()

        val effectiveMappingStatus = when {
            profile.overallValidationStatus == ExpertValidationStatus.REJECTED -> ExpertValidationStatus.REJECTED
            profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED || !versionMatches ->
                ExpertValidationStatus.SUPERSEDED
            profile.category == InstrumentProfileCategory.DEMONSTRATION -> ExpertValidationStatus.DRAFT
            isMusicalMappingUsable -> ExpertValidationStatus.VALIDATED
            mapping?.sections?.any { it.validationStatus == ExpertValidationStatus.REJECTED } == true ->
                ExpertValidationStatus.REJECTED
            profile.overallValidationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ||
                mapping?.sections?.any { it.validationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION } == true ->
                ExpertValidationStatus.PENDING_EXPERT_VALIDATION
            else -> ExpertValidationStatus.DRAFT
        }

        val mappingStatusLabelFa = when {
            isMusicalMappingUsable && hasPartialMappingValidation ->
                "تأییدشده توسط متخصص (اعتبارسنجی جزئی)"
            isMusicalMappingUsable ->
                "تأییدشده توسط متخصص"
            effectiveMappingStatus == ExpertValidationStatus.REJECTED ->
                "ردشده — نگاشت موسیقایی نامعتبر"
            effectiveMappingStatus == ExpertValidationStatus.SUPERSEDED ->
                "نسخه قدیمی — نگاشت موسیقایی نامعتبر"
            effectiveMappingStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ->
                "در انتظار بررسی متخصص — اطلاعات موسیقایی تأیید نشده"
            else ->
                "نگاشت موسیقایی نامعتبر — اطلاعات موسیقایی تأیید نشده"
        }

        if (!isMusicalMappingUsable && reasons.none { it.contains("نگاشت") || it.contains("اطلاعات موسیقایی") }) {
            reasons += "نگاشت موسیقایی این پروفایل تأیید تخصصی معتبر برای نسخه ${profile.version} ندارد."
        }

        return ProfileValidationReport(
            profileId = profile.profileId,
            profileVersion = profile.version,
            category = profile.category,
            overallStatus = profile.overallValidationStatus,
            isStructuralValidated = isStructuralValidated,
            isMusicalMappingUsable = isMusicalMappingUsable,
            hasPartialMappingValidation = hasPartialMappingValidation,
            totalMappingEntries = allEntries.size,
            validatedSectionIds = validatedSectionIds,
            unvalidatedSectionIds = unvalidatedSectionIds,
            validatedEntryIds = validatedEntryIds,
            unvalidatedEntryIds = unvalidatedEntryIds,
            effectiveMappingStatus = effectiveMappingStatus,
            mappingStatusLabelFa = mappingStatusLabelFa,
            rejectionReasonsFa = reasons.distinct()
        )
    }

    /**
     * Submits a profile or specific mapping section for expert review.
     * Transitioning to [ExpertValidationStatus.PENDING_EXPERT_VALIDATION] never makes it usable for recognition.
     */
    fun submitForExpertValidation(
        profile: SanturInstrumentProfile,
        scope: ValidationScope,
        targetSectionId: String? = null,
        noteFa: String = "ارسال پروفایل برای بررسی تخصصی استاد سنتور",
        nowEpochMs: Long = System.currentTimeMillis()
    ): ValidationActionResult {
        if (profile.category == InstrumentProfileCategory.DEMONSTRATION) {
            return ValidationActionResult.Rejected("پروفایل نمایشی برای تأیید تخصصی قابل ارسال نیست.")
        }
        if (profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED) {
            return ValidationActionResult.Rejected("نسخه قدیمی (منسوخ) قابل ارسال برای بررسی نیست.")
        }

        val audit = ValidationAuditRecord(
            recordId = "audit_${UUID.randomUUID()}",
            profileId = profile.profileId,
            profileVersion = profile.version,
            previousStatus = profile.overallValidationStatus,
            newStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
            scope = scope,
            targetSectionId = targetSectionId,
            provenance = null,
            reasonFa = noteFa.ifBlank { "ارسال برای بررسی متخصص" },
            timestampEpochMs = nowEpochMs
        )

        val updatedMapping = if (
            scope == ValidationScope.MUSICAL_MAPPING_PARTIAL ||
            scope == ValidationScope.MUSICAL_MAPPING_FULL
        ) {
            profile.musicalMapping?.let { mapping ->
                mapping.copy(
                    sections = mapping.sections.map { section ->
                        if (targetSectionId == null || section.sectionId == targetSectionId) {
                            section.copy(
                                validationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION,
                                entries = section.entries.map { entry ->
                                    if (entry.validationStatus == ExpertValidationStatus.DRAFT) {
                                        entry.copy(validationStatus = ExpertValidationStatus.PENDING_EXPERT_VALIDATION)
                                    } else {
                                        entry
                                    }
                                }
                            )
                        } else {
                            section
                        }
                    }
                )
            }
        } else {
            profile.musicalMapping
        }

        val updatedStructuralStatus = if (
            scope == ValidationScope.STRUCTURAL_SPEC ||
            scope == ValidationScope.STRING_GROUP_SPEC ||
            scope == ValidationScope.INDIVIDUAL_STRING_SPEC
        ) {
            ExpertValidationStatus.PENDING_EXPERT_VALIDATION
        } else {
            profile.structuralValidationStatus
        }

        val updatedOverallStatus = if (profile.overallValidationStatus == ExpertValidationStatus.VALIDATED) {
            profile.overallValidationStatus
        } else {
            ExpertValidationStatus.PENDING_EXPERT_VALIDATION
        }

        return ValidationActionResult.Success(
            profile.copy(
                structuralValidationStatus = updatedStructuralStatus,
                musicalMapping = updatedMapping,
                overallValidationStatus = updatedOverallStatus,
                updatedAtEpochMs = nowEpochMs,
                validationHistory = profile.validationHistory + audit
            )
        )
    }

    /**
     * Records an auditable expert validation for either structural data OR a musical mapping scope
     * (partial section or full mapping).
     *
     * Structural validation NEVER marks musical mapping as validated.
     */
    fun applyExpertValidation(
        profile: SanturInstrumentProfile,
        scope: ValidationScope,
        provenance: ValidationProvenance,
        targetSectionId: String? = null,
        targetEntryIds: Set<String>? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ValidationActionResult {
        if (profile.category == InstrumentProfileCategory.DEMONSTRATION) {
            return ValidationActionResult.Rejected("پروفایل نمایشی هرگز نمی‌تواند تأیید تخصصی دریافت کند.")
        }
        val isMusicalMappingScope = scope == ValidationScope.MUSICAL_MAPPING_PARTIAL ||
            scope == ValidationScope.MUSICAL_MAPPING_FULL
        if (isMusicalMappingScope && profile.overallValidationStatus == ExpertValidationStatus.REJECTED) {
            return ValidationActionResult.Rejected("نگاشت موسیقایی ردشده تا پیش از ویرایش و ایجاد نسخه جدید قابل تأیید نیست.")
        }
        if (profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED) {
            return ValidationActionResult.Rejected("نسخه قدیمی (منسوخ) قابل تأیید نیست.")
        }
        if (!provenance.isCompleteForVersion(profile.version)) {
            return ValidationActionResult.Rejected(
                "اطلاعات شناسنامه و منبع تأیید تخصصی ناقص است یا با نسخه فعلی پروفایل (${profile.version}) تطابق ندارد."
            )
        }
        if (provenance.validationScope != scope) {
            return ValidationActionResult.Rejected("حوزه اعتبارسنجی در شناسنامه با حوزه درخواستی مطابقت ندارد.")
        }
        if (nowEpochMs <= 0L || provenance.validatedAtEpochMs > nowEpochMs) {
            return ValidationActionResult.Rejected("زمان ثبت تأیید معتبر نیست یا در آینده قرار دارد.")
        }

        val structuralErrors = validateProfileInput(
            nameFa = profile.nameFa,
            creatorNameFa = profile.creatorNameFa,
            structuralSpec = profile.structuralSpec,
            musicalMapping = null
        )
        if (structuralErrors.isNotEmpty()) {
            return ValidationActionResult.Rejected(structuralErrors.first())
        }

        when (scope) {
            ValidationScope.STRUCTURAL_SPEC,
            ValidationScope.STRING_GROUP_SPEC,
            ValidationScope.INDIVIDUAL_STRING_SPEC -> {
                if (targetSectionId != null || targetEntryIds != null) {
                    return ValidationActionResult.Rejected("دامنه بخش یا ورودی فقط برای تأیید نگاشت موسیقایی مجاز است.")
                }
            }
            ValidationScope.MUSICAL_MAPPING_PARTIAL -> {
                if (targetSectionId.isNullOrBlank()) {
                    return ValidationActionResult.Rejected("برای تأیید جزئی باید شناسه دقیق بخش مشخص شود.")
                }
                if (targetEntryIds != null && targetEntryIds.isEmpty()) {
                    return ValidationActionResult.Rejected("فهرست ورودی‌های تأیید جزئی نمی‌تواند خالی باشد.")
                }
            }
            ValidationScope.MUSICAL_MAPPING_FULL -> {
                if (targetSectionId != null || targetEntryIds != null) {
                    return ValidationActionResult.Rejected("تأیید کامل نمی‌تواند به بخش یا ورودی محدود شود؛ از دامنه تأیید جزئی استفاده کنید.")
                }
            }
        }

        return when (scope) {
            ValidationScope.STRUCTURAL_SPEC,
            ValidationScope.STRING_GROUP_SPEC,
            ValidationScope.INDIVIDUAL_STRING_SPEC -> {
                val audit = ValidationAuditRecord(
                    recordId = "audit_${UUID.randomUUID()}",
                    profileId = profile.profileId,
                    profileVersion = profile.version,
                    previousStatus = profile.structuralValidationStatus,
                    newStatus = ExpertValidationStatus.VALIDATED,
                    scope = scope,
                    targetSectionId = null,
                    provenance = provenance,
                    reasonFa = "تأیید تخصصی ساختار ساز (مستقل از نگاشت موسیقایی) توسط ${provenance.expertName}",
                    timestampEpochMs = nowEpochMs
                )
                // IMPORTANT: Structural validation NEVER alters musical mapping validation status
                // and NEVER upgrades a profile with unvalidated mapping to full musical validity.
                ValidationActionResult.Success(
                    profile.copy(
                        structuralValidationStatus = ExpertValidationStatus.VALIDATED,
                        structuralProvenance = provenance,
                        updatedAtEpochMs = nowEpochMs,
                        validationHistory = profile.validationHistory + audit
                    )
                )
            }

            ValidationScope.MUSICAL_MAPPING_PARTIAL,
            ValidationScope.MUSICAL_MAPPING_FULL -> {
                val mapping = profile.musicalMapping
                    ?: return ValidationActionResult.Rejected("این پروفایل فاقد نگاشت موسیقایی برای اعتبارسنجی است.")
                if (mapping.sections.isEmpty()) {
                    return ValidationActionResult.Rejected("هیچ بخش نگاشت موسیقایی در این پروفایل ثبت نشده است.")
                }
                val mappingErrors = validateProfileInput(
                    nameFa = profile.nameFa,
                    creatorNameFa = profile.creatorNameFa,
                    structuralSpec = profile.structuralSpec,
                    musicalMapping = mapping
                )
                if (mappingErrors.isNotEmpty()) {
                    return ValidationActionResult.Rejected(mappingErrors.first())
                }
                if (targetSectionId != null && mapping.sections.none { it.sectionId == targetSectionId }) {
                    return ValidationActionResult.Rejected("بخش نگاشت با شناسه $targetSectionId یافت نشد.")
                }
                if (scope == ValidationScope.MUSICAL_MAPPING_FULL &&
                    (mapping.sections.any { it.entries.isEmpty() } ||
                        mapping.allEntries().any { entry ->
                            entry.expectedFrequencyHz == null ||
                                !entry.expectedFrequencyHz.isFinite() ||
                                entry.expectedFrequencyHz <= 0.0
                        })
                ) {
                    return ValidationActionResult.Rejected("تأیید کامل نیازمند حداقل یک ورودی و فرکانس معتبر برای تمام بخش‌ها و ورودی‌های نگاشت است.")
                }
                if (scope == ValidationScope.MUSICAL_MAPPING_PARTIAL) {
                    val section = mapping.sections.first { it.sectionId == targetSectionId }
                    val selectedIds = targetEntryIds ?: section.entries.map { it.entryId }.toSet()
                    val sectionIds = section.entries.map { it.entryId }.toSet()
                    if (!sectionIds.containsAll(selectedIds)) {
                        return ValidationActionResult.Rejected("فهرست ورودی‌های انتخاب‌شده شامل شناسه‌ای خارج از بخش تعیین‌شده است.")
                    }
                    val selectedEntries = section.entries.filter { it.entryId in selectedIds }
                    if (selectedEntries.isEmpty() || selectedEntries.any { entry ->
                            entry.expectedFrequencyHz == null ||
                                !entry.expectedFrequencyHz.isFinite() ||
                                entry.expectedFrequencyHz <= 0.0
                        }
                    ) {
                        return ValidationActionResult.Rejected("تمام ورودی‌های انتخاب‌شده باید فرکانس معتبر داشته باشند.")
                    }
                }

                var validatedAtLeastOneEntry = false
                val updatedSections = mapping.sections.map { section ->
                    val shouldValidateSection = targetSectionId == null || section.sectionId == targetSectionId
                    if (!shouldValidateSection) {
                        section
                    } else {
                        val updatedEntries = section.entries.map { entry ->
                            val shouldValidateEntry = targetEntryIds == null || entry.entryId in targetEntryIds
                            if (shouldValidateEntry && entry.expectedFrequencyHz != null &&
                                entry.expectedFrequencyHz.isFinite() && entry.expectedFrequencyHz > 0.0
                            ) {
                                validatedAtLeastOneEntry = true
                                entry.copy(
                                    validationStatus = ExpertValidationStatus.VALIDATED,
                                    validatedProfileVersion = profile.version,
                                    provenance = provenance
                                )
                            } else {
                                entry
                            }
                        }
                        val hasValidatedEntryInSection = updatedEntries.any {
                            it.validationStatus == ExpertValidationStatus.VALIDATED &&
                                it.validatedProfileVersion == profile.version
                        }
                        if (hasValidatedEntryInSection) {
                            section.copy(
                                entries = updatedEntries,
                                validationStatus = ExpertValidationStatus.VALIDATED,
                                validatedProfileVersion = profile.version,
                                provenance = provenance
                            )
                        } else {
                            section
                        }
                    }
                }

                if (!validatedAtLeastOneEntry) {
                    return ValidationActionResult.Rejected(
                        "هیچ ورودی معتبر با فرکانس مشخص برای تأیید تخصصی در بخش انتخاب‌شده وجود ندارد."
                    )
                }

                val audit = ValidationAuditRecord(
                    recordId = "audit_${UUID.randomUUID()}",
                    profileId = profile.profileId,
                    profileVersion = profile.version,
                    previousStatus = profile.overallValidationStatus,
                    newStatus = ExpertValidationStatus.VALIDATED,
                    scope = scope,
                    targetSectionId = targetSectionId,
                    provenance = provenance,
                    reasonFa = "تأیید تخصصی نگاشت موسیقایی (${scope.labelFa}) توسط ${provenance.expertName}",
                    timestampEpochMs = nowEpochMs
                )

                val promotedCategory = if (profile.category == InstrumentProfileCategory.GENERIC) {
                    InstrumentProfileCategory.EXPERT_VALIDATED
                } else {
                    profile.category
                }

                ValidationActionResult.Success(
                    profile.copy(
                        category = promotedCategory,
                        musicalMapping = mapping.copy(sections = updatedSections),
                        overallValidationStatus = ExpertValidationStatus.VALIDATED,
                        overallProvenance = provenance,
                        updatedAtEpochMs = nowEpochMs,
                        validationHistory = profile.validationHistory + audit
                    )
                )
            }
        }
    }

    /**
     * Marks a profile or a specific mapping section as [ExpertValidationStatus.REJECTED].
     */
    fun rejectProfileOrSection(
        profile: SanturInstrumentProfile,
        scope: ValidationScope,
        expertName: String,
        reasonFa: String,
        targetSectionId: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ValidationActionResult {
        if (expertName.isBlank() || reasonFa.isBlank()) {
            return ValidationActionResult.Rejected("نام متخصص و علت رد اعتبارسنجی باید مشخص باشد.")
        }
        if (nowEpochMs <= 0L) {
            return ValidationActionResult.Rejected("زمان ثبت رد اعتبارسنجی معتبر نیست.")
        }

        val isMappingScope = scope == ValidationScope.MUSICAL_MAPPING_PARTIAL ||
            scope == ValidationScope.MUSICAL_MAPPING_FULL
        if (scope == ValidationScope.MUSICAL_MAPPING_PARTIAL) {
            if (targetSectionId.isNullOrBlank()) {
                return ValidationActionResult.Rejected("برای رد جزئی باید شناسه دقیق بخش مشخص شود.")
            }
            if (profile.musicalMapping?.sections?.none { it.sectionId == targetSectionId } != false) {
                return ValidationActionResult.Rejected("بخش نگاشت برای رد جزئی یافت نشد.")
            }
        } else if (targetSectionId != null) {
            return ValidationActionResult.Rejected("شناسه بخش فقط برای رد جزئی نگاشت موسیقایی مجاز است.")
        }

        val previousStatus = when {
            scope == ValidationScope.STRUCTURAL_SPEC ||
                scope == ValidationScope.STRING_GROUP_SPEC ||
                scope == ValidationScope.INDIVIDUAL_STRING_SPEC -> profile.structuralValidationStatus
            scope == ValidationScope.MUSICAL_MAPPING_PARTIAL ->
                profile.musicalMapping?.sections?.firstOrNull { it.sectionId == targetSectionId }?.validationStatus
            else -> profile.overallValidationStatus
        }

        val updatedMapping = if (!isMappingScope) {
            profile.musicalMapping
        } else {
            profile.musicalMapping?.let { mapping ->
                mapping.copy(
                    sections = mapping.sections.map { section ->
                        val shouldReject = scope == ValidationScope.MUSICAL_MAPPING_FULL ||
                            section.sectionId == targetSectionId
                        if (!shouldReject) {
                            section
                        } else {
                            section.copy(
                                validationStatus = ExpertValidationStatus.REJECTED,
                                validatedProfileVersion = null,
                                provenance = null,
                                entries = section.entries.map { entry ->
                                    entry.copy(
                                        validationStatus = ExpertValidationStatus.REJECTED,
                                        validatedProfileVersion = null,
                                        provenance = null
                                    )
                                }
                            )
                        }
                    }
                )
            }
        }

        val updatedOverall = when (scope) {
            ValidationScope.STRUCTURAL_SPEC,
            ValidationScope.STRING_GROUP_SPEC,
            ValidationScope.INDIVIDUAL_STRING_SPEC -> {
                if (profile.musicalMapping?.sections?.any {
                        it.validationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ||
                            it.validationStatus == ExpertValidationStatus.VALIDATED ||
                            it.validationStatus == ExpertValidationStatus.DRAFT
                    } == true
                ) profile.overallValidationStatus else ExpertValidationStatus.REJECTED
            }
            ValidationScope.MUSICAL_MAPPING_FULL -> ExpertValidationStatus.REJECTED
            ValidationScope.MUSICAL_MAPPING_PARTIAL -> {
                val remainingSections = updatedMapping?.sections.orEmpty().filter {
                    it.sectionId != targetSectionId
                }
                when {
                    remainingSections.any { it.validationStatus == ExpertValidationStatus.VALIDATED } ->
                        profile.overallValidationStatus
                    remainingSections.any {
                        it.validationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ||
                            it.validationStatus == ExpertValidationStatus.DRAFT
                    } -> ExpertValidationStatus.PENDING_EXPERT_VALIDATION
                    else -> ExpertValidationStatus.REJECTED
                }
            }
        }

        val audit = ValidationAuditRecord(
            recordId = "audit_${UUID.randomUUID()}",
            profileId = profile.profileId,
            profileVersion = profile.version,
            previousStatus = previousStatus,
            newStatus = ExpertValidationStatus.REJECTED,
            scope = scope,
            targetSectionId = targetSectionId,
            provenance = null,
            reasonFa = "ردشده توسط $expertName: $reasonFa",
            timestampEpochMs = nowEpochMs
        )

        val isStructuralScope = scope == ValidationScope.STRUCTURAL_SPEC ||
            scope == ValidationScope.STRING_GROUP_SPEC ||
            scope == ValidationScope.INDIVIDUAL_STRING_SPEC
        return ValidationActionResult.Success(
            profile.copy(
                structuralValidationStatus = if (isStructuralScope) {
                    ExpertValidationStatus.REJECTED
                } else {
                    profile.structuralValidationStatus
                },
                structuralProvenance = if (isStructuralScope) null else profile.structuralProvenance,
                musicalMapping = updatedMapping,
                overallValidationStatus = updatedOverall,
                overallProvenance = if (updatedOverall == ExpertValidationStatus.REJECTED) {
                    null
                } else {
                    profile.overallProvenance
                },
                updatedAtEpochMs = nowEpochMs,
                validationHistory = profile.validationHistory + audit
            )
        )
    }

    /**
     * Marks a profile version as [ExpertValidationStatus.SUPERSEDED] so it can never be used
     * as the active validated version.
     */
    fun markSuperseded(
        profile: SanturInstrumentProfile,
        reasonFa: String = "نسخه جدیدتر جایگزین این نسخه شد.",
        nowEpochMs: Long = System.currentTimeMillis()
    ): SanturInstrumentProfile {
        val audit = ValidationAuditRecord(
            recordId = "audit_${UUID.randomUUID()}",
            profileId = profile.profileId,
            profileVersion = profile.version,
            previousStatus = profile.overallValidationStatus,
            newStatus = ExpertValidationStatus.SUPERSEDED,
            scope = ValidationScope.STRUCTURAL_SPEC,
            reasonFa = reasonFa,
            timestampEpochMs = nowEpochMs
        )
        val supersededMapping = profile.musicalMapping?.copy(
            sections = profile.musicalMapping.sections.map { section ->
                section.copy(
                    validationStatus = ExpertValidationStatus.SUPERSEDED,
                    entries = section.entries.map { entry ->
                        entry.copy(validationStatus = ExpertValidationStatus.SUPERSEDED)
                    }
                )
            }
        )
        return profile.copy(
            structuralValidationStatus = ExpertValidationStatus.SUPERSEDED,
            musicalMapping = supersededMapping,
            overallValidationStatus = ExpertValidationStatus.SUPERSEDED,
            updatedAtEpochMs = nowEpochMs,
            validationHistory = profile.validationHistory + audit
        )
    }

    /**
     * Applies an edit to a profile:
     * 1. Validates input structure & optional mapping.
     * 2. Increments [SanturInstrumentProfile.version] by 1.
     * 3. Strictly invalidates ANY prior [ExpertValidationStatus.VALIDATED] status so prior
     *    expert approval NEVER carries over to a modified version.
     * 4. Records an auditable [ExpertValidationStatus.SUPERSEDED] entry for the previous version
     *    (when previously validated) plus a [ExpertValidationStatus.DRAFT] entry for the new version.
     */
    fun applyProfileEdit(
        profile: SanturInstrumentProfile,
        newNameFa: String = profile.nameFa,
        newCreatorNameFa: String = profile.creatorNameFa,
        newStructuralSpec: InstrumentStructuralSpec = profile.structuralSpec,
        newMusicalMapping: InstrumentMusicalMapping? = profile.musicalMapping,
        editReasonFa: String = "ویرایش پروفایل توسط کاربر؛ اعتبار نسخه قبلی باطل شد.",
        nowEpochMs: Long = System.currentTimeMillis()
    ): ValidationActionResult {
        val errors = validateProfileInput(
            nameFa = newNameFa,
            creatorNameFa = newCreatorNameFa,
            structuralSpec = newStructuralSpec,
            musicalMapping = newMusicalMapping
        )
        if (errors.isNotEmpty()) {
            return ValidationActionResult.Rejected(errors.first())
        }

        val previousVersion = profile.version
        val nextVersion = previousVersion + 1
        val hadPreviousValidation = profile.overallValidationStatus == ExpertValidationStatus.VALIDATED ||
            profile.structuralValidationStatus == ExpertValidationStatus.VALIDATED ||
            profile.musicalMapping?.sections?.any { it.validationStatus == ExpertValidationStatus.VALIDATED } == true

        val newAudits = mutableListOf<ValidationAuditRecord>()
        if (hadPreviousValidation) {
            newAudits += ValidationAuditRecord(
                recordId = "audit_${UUID.randomUUID()}",
                profileId = profile.profileId,
                profileVersion = previousVersion,
                previousStatus = profile.overallValidationStatus,
                newStatus = ExpertValidationStatus.SUPERSEDED,
                scope = ValidationScope.MUSICAL_MAPPING_FULL,
                reasonFa = "اعتبار نسخه $previousVersion به دلیل ویرایش پروفایل باطل و منسوخ شد.",
                timestampEpochMs = nowEpochMs
            )
        }
        newAudits += ValidationAuditRecord(
            recordId = "audit_${UUID.randomUUID()}",
            profileId = profile.profileId,
            profileVersion = nextVersion,
            previousStatus = profile.overallValidationStatus,
            newStatus = ExpertValidationStatus.DRAFT,
            scope = ValidationScope.STRUCTURAL_SPEC,
            reasonFa = editReasonFa,
            timestampEpochMs = nowEpochMs
        )

        val invalidatedMapping = newMusicalMapping?.copy(
            sections = newMusicalMapping.sections.map { section ->
                section.copy(
                    validationStatus = ExpertValidationStatus.DRAFT,
                    validatedProfileVersion = null,
                    provenance = null,
                    entries = section.entries.map { entry ->
                        entry.copy(
                            validationStatus = ExpertValidationStatus.DRAFT,
                            validatedProfileVersion = null,
                            provenance = null
                        )
                    }
                )
            }
        )

        val updatedCategory = if (profile.category == InstrumentProfileCategory.EXPERT_VALIDATED) {
            InstrumentProfileCategory.USER_CUSTOM
        } else {
            profile.category
        }

        return ValidationActionResult.Success(
            profile.copy(
                nameFa = newNameFa.trim(),
                creatorNameFa = newCreatorNameFa.trim(),
                category = updatedCategory,
                version = nextVersion,
                structuralSpec = newStructuralSpec,
                structuralValidationStatus = ExpertValidationStatus.DRAFT,
                structuralProvenance = null,
                musicalMapping = invalidatedMapping,
                overallValidationStatus = ExpertValidationStatus.DRAFT,
                overallProvenance = null,
                updatedAtEpochMs = nowEpochMs,
                validationHistory = profile.validationHistory + newAudits
            )
        )
    }
}
