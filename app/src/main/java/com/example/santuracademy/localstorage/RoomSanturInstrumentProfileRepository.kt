package com.example.santuracademy.localstorage

import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InstrumentStructuralSettings
import com.example.santuracademy.instrument.profile.InstrumentStructuralSpec
import com.example.santuracademy.instrument.profile.ProfileDeleteResult
import com.example.santuracademy.instrument.profile.ProfileOperationResult
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationAuditRecord
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.instrument.profile.ValidationScope
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

/**
 * Local offline Room-backed implementation of [SanturInstrumentProfileRepository].
 * Strictly avoids any audio imports or network dependencies and isolates custom user
 * profiles per learner while protecting built-in system profiles from deletion.
 */
class RoomSanturInstrumentProfileRepository(
    private val dao: InstrumentProfileDao,
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : SanturInstrumentProfileRepository {

    private val structuralAdapter = moshi.adapter(InstrumentStructuralSpec::class.java)
    private val mappingAdapter = moshi.adapter(InstrumentMusicalMapping::class.java)
    private val provenanceAdapter = moshi.adapter(ValidationProvenance::class.java)

    override suspend fun ensureSystemProfilesSeeded() {
        val builtIns = BuiltInSanturProfiles.createBuiltInSystemProfiles()
        builtIns.forEach { profile ->
            dao.insertProfileIfAbsent(profile.toEntity())
            if (profile.validationHistory.isNotEmpty()) {
                dao.insertAuditRecordsIfAbsent(profile.validationHistory.map { it.toEntity() })
            }
        }
        if (dao.getSelectedProfileId() == null) {
            dao.upsertSelectionState(
                InstrumentSelectionStateEntity(selectedProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID)
            )
        }
    }

    override fun observeVisibleProfiles(learnerId: String?): Flow<List<SanturInstrumentProfile>> =
        combine(
            dao.observeAllProfiles(),
            dao.observeAllAuditRecords()
        ) { profileEntities, auditEntities ->
            val auditsByProfile = auditEntities
                .map { it.toDomain() }
                .groupBy { it.profileId }
            profileEntities
                .filter { entity ->
                    entity.isSystemProfile || (learnerId != null && entity.ownerLearnerId == learnerId)
                }
                .mapNotNull { entity ->
                    entity.toDomainOrNull(auditsByProfile[entity.profileId].orEmpty())
                }
        }

    override suspend fun getVisibleProfiles(learnerId: String?): List<SanturInstrumentProfile> {
        ensureSystemProfilesSeeded()
        val entities = dao.getAllProfiles().filter { entity ->
            entity.isSystemProfile || (learnerId != null && entity.ownerLearnerId == learnerId)
        }
        return entities.mapNotNull { entity ->
            val history = dao.getAuditRecordsForProfile(entity.profileId).map { it.toDomain() }
            entity.toDomainOrNull(history)
        }
    }

    override suspend fun getProfileById(profileId: String): SanturInstrumentProfile? {
        val entity = dao.getProfileById(profileId) ?: return null
        val history = dao.getAuditRecordsForProfile(profileId).map { it.toDomain() }
        return entity.toDomainOrNull(history)
    }

    override suspend fun getDefaultSystemProfile(): SanturInstrumentProfile {
        ensureSystemProfilesSeeded()
        return getProfileById(BuiltInSanturProfiles.GENERIC_9_KHARAK_ID)
            ?: BuiltInSanturProfiles.genericNineKharakProfile(clockMs())
    }

    override suspend fun createUserCustomProfile(
        ownerLearnerId: String,
        nameFa: String,
        creatorNameFa: String,
        kharakCount: Int,
        stringsPerGroup: Int,
        notesFa: String,
        musicalMapping: InstrumentMusicalMapping?
    ): ProfileOperationResult {
        if (ownerLearnerId.isBlank()) {
            return ProfileOperationResult.Failure("شناسه هنرجوی مالک پروفایل نامعتبر است.")
        }
        val structuralSpec = try {
            SanturStructuralSpecFactory.buildStandardDualSideLayout(
                kharakCount = kharakCount,
                stringsPerGroup = stringsPerGroup,
                structuralSettings = InstrumentStructuralSettings(additionalNotesFa = notesFa.trim())
            )
        } catch (e: IllegalArgumentException) {
            return ProfileOperationResult.Failure(e.message ?: "ساختار ساز نامعتبر است.")
        }

        val errors = InstrumentProfileValidationService.validateProfileInput(
            nameFa = nameFa,
            creatorNameFa = creatorNameFa,
            structuralSpec = structuralSpec,
            musicalMapping = musicalMapping
        )
        if (errors.isNotEmpty()) {
            return ProfileOperationResult.Failure(errors.first())
        }

        val now = clockMs()
        val profileId = "custom_santur_${UUID.randomUUID().toString().take(8)}"
        // Enforce Phase 3-G safety rule: newly created user profiles and mappings are NEVER pre-validated.
        val sanitizedMapping = musicalMapping?.copy(
            sections = musicalMapping.sections.map { section ->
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
        val created = SanturInstrumentProfile(
            profileId = profileId,
            nameFa = nameFa.trim(),
            creatorNameFa = creatorNameFa.trim(),
            ownerLearnerId = ownerLearnerId,
            category = InstrumentProfileCategory.USER_CUSTOM,
            version = 1,
            isSystemProfile = false,
            structuralSpec = structuralSpec,
            structuralValidationStatus = ExpertValidationStatus.DRAFT,
            structuralProvenance = null,
            musicalMapping = sanitizedMapping,
            overallValidationStatus = ExpertValidationStatus.DRAFT,
            overallProvenance = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            validationHistory = listOf(
                ValidationAuditRecord(
                    recordId = "audit_${UUID.randomUUID()}",
                    profileId = profileId,
                    profileVersion = 1,
                    previousStatus = null,
                    newStatus = ExpertValidationStatus.DRAFT,
                    scope = ValidationScope.STRUCTURAL_SPEC,
                    reasonFa = "پروفایل شخصی جدید توسط ${creatorNameFa.trim()} ایجاد شد (تأییدنشده).",
                    timestampEpochMs = now
                )
            )
        )
        dao.upsertProfile(created.toEntity())
        dao.upsertAuditRecords(created.validationHistory.map { it.toEntity() })
        return ProfileOperationResult.Success(created)
    }

    override suspend fun updateUserProfile(
        profileId: String,
        requestingLearnerId: String?,
        newNameFa: String,
        newCreatorNameFa: String,
        newStructuralSpec: InstrumentStructuralSpec,
        newMusicalMapping: InstrumentMusicalMapping?,
        editReasonFa: String
    ): ProfileOperationResult {
        val existing = getProfileById(profileId)
            ?: return ProfileOperationResult.Failure("پروفایل مورد نظر یافت نشد.")
        if (existing.isSystemProfile) {
            return ProfileOperationResult.Failure("پروفایل‌های سیستمی قابل ویرایش مستقیم نیستند.")
        }
        if (existing.ownerLearnerId != null && requestingLearnerId != null &&
            existing.ownerLearnerId != requestingLearnerId
        ) {
            return ProfileOperationResult.Failure("دسترسی ویرایش پروفایل متعلق به هنرجوی دیگر مجاز نیست.")
        }

        return when (
            val edited = InstrumentProfileValidationService.applyProfileEdit(
                profile = existing,
                newNameFa = newNameFa,
                newCreatorNameFa = newCreatorNameFa,
                newStructuralSpec = newStructuralSpec,
                newMusicalMapping = newMusicalMapping,
                editReasonFa = editReasonFa,
                nowEpochMs = clockMs()
            )
        ) {
            is ValidationActionResult.Rejected -> ProfileOperationResult.Failure(edited.reasonFa)
            is ValidationActionResult.Success -> {
                dao.upsertProfile(edited.updatedProfile.toEntity())
                dao.upsertAuditRecords(edited.updatedProfile.validationHistory.map { it.toEntity() })
                ProfileOperationResult.Success(edited.updatedProfile)
            }
        }
    }

    override suspend fun saveGovernedProfile(profile: SanturInstrumentProfile): ProfileOperationResult {
        val errors = InstrumentProfileValidationService.validateProfileInput(
            nameFa = profile.nameFa,
            creatorNameFa = profile.creatorNameFa,
            structuralSpec = profile.structuralSpec,
            musicalMapping = profile.musicalMapping
        )
        if (errors.isNotEmpty()) {
            return ProfileOperationResult.Failure(errors.first())
        }
        dao.upsertProfile(profile.toEntity())
        if (profile.validationHistory.isNotEmpty()) {
            dao.upsertAuditRecords(profile.validationHistory.map { it.toEntity() })
        }
        return ProfileOperationResult.Success(profile)
    }

    override suspend fun deleteUserProfile(
        profileId: String,
        requestingLearnerId: String?
    ): ProfileDeleteResult {
        val existing = getProfileById(profileId)
            ?: return ProfileDeleteResult.Blocked("پروفایل مورد نظر یافت نشد.")
        if (existing.isSystemProfile) {
            return ProfileDeleteResult.Blocked("پروفایل‌های سیستمی غیرقابل حذف هستند.")
        }
        if (existing.ownerLearnerId != null && requestingLearnerId != null &&
            existing.ownerLearnerId != requestingLearnerId
        ) {
            return ProfileDeleteResult.Blocked("حذف پروفایل متعلق به هنرجوی دیگر مجاز نیست.")
        }

        val deletedRows = dao.deleteUserProfileById(profileId)
        if (deletedRows <= 0) {
            return ProfileDeleteResult.Blocked("پروفایل سیستمی یا محافظت‌شده قابل حذف نیست.")
        }
        dao.deleteAuditRecordsForProfile(profileId)
        if (dao.getSelectedProfileId() == profileId) {
            dao.upsertSelectionState(
                InstrumentSelectionStateEntity(selectedProfileId = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID)
            )
        }
        return ProfileDeleteResult.Deleted
    }

    override suspend fun deleteAllUserProfilesForLearner(learnerId: String) {
        val owned = dao.getAllProfiles().filter { !it.isSystemProfile && it.ownerLearnerId == learnerId }
        owned.forEach { entity ->
            dao.deleteAuditRecordsForProfile(entity.profileId)
        }
        dao.deleteUserProfilesForLearner(learnerId)
    }

    override suspend fun getValidationHistory(profileId: String): List<ValidationAuditRecord> =
        dao.getAuditRecordsForProfile(profileId).map { it.toDomain() }

    override suspend fun getPersistedSelectedProfileId(): String? = dao.getSelectedProfileId()

    override suspend fun setPersistedSelectedProfileId(profileId: String) {
        dao.upsertSelectionState(InstrumentSelectionStateEntity(selectedProfileId = profileId))
    }

    private fun SanturInstrumentProfile.toEntity(): InstrumentProfileEntity = InstrumentProfileEntity(
        profileId = profileId,
        ownerLearnerId = ownerLearnerId,
        nameFa = nameFa,
        creatorNameFa = creatorNameFa,
        category = category.name,
        version = version,
        isSystemProfile = isSystemProfile,
        structuralSpecJson = structuralAdapter.toJson(structuralSpec),
        structuralValidationStatus = structuralValidationStatus.name,
        structuralProvenanceJson = structuralProvenance?.let { provenanceAdapter.toJson(it) },
        musicalMappingJson = musicalMapping?.let { mappingAdapter.toJson(it) },
        overallValidationStatus = overallValidationStatus.name,
        overallProvenanceJson = overallProvenance?.let { provenanceAdapter.toJson(it) },
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun InstrumentProfileEntity.toDomainOrNull(
        history: List<ValidationAuditRecord>
    ): SanturInstrumentProfile? {
        val structural = runCatching { structuralAdapter.fromJson(structuralSpecJson) }.getOrNull()
            ?: return null
        val mapping = musicalMappingJson?.let { raw ->
            runCatching { mappingAdapter.fromJson(raw) }.getOrNull()
        }
        val structuralProv = structuralProvenanceJson?.let { raw ->
            runCatching { provenanceAdapter.fromJson(raw) }.getOrNull()
        }
        val overallProv = overallProvenanceJson?.let { raw ->
            runCatching { provenanceAdapter.fromJson(raw) }.getOrNull()
        }
        return SanturInstrumentProfile(
            profileId = profileId,
            nameFa = nameFa,
            creatorNameFa = creatorNameFa,
            ownerLearnerId = ownerLearnerId,
            category = runCatching { InstrumentProfileCategory.valueOf(category) }
                .getOrDefault(InstrumentProfileCategory.GENERIC),
            version = version.coerceAtLeast(1),
            isSystemProfile = isSystemProfile,
            structuralSpec = structural,
            structuralValidationStatus = runCatching {
                ExpertValidationStatus.valueOf(structuralValidationStatus)
            }.getOrDefault(ExpertValidationStatus.DRAFT),
            structuralProvenance = structuralProv,
            musicalMapping = mapping,
            overallValidationStatus = runCatching {
                ExpertValidationStatus.valueOf(overallValidationStatus)
            }.getOrDefault(ExpertValidationStatus.DRAFT),
            overallProvenance = overallProv,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            validationHistory = history
        )
    }

    private fun ValidationAuditRecord.toEntity(): InstrumentValidationAuditEntity =
        InstrumentValidationAuditEntity(
            recordId = recordId,
            profileId = profileId,
            profileVersion = profileVersion,
            previousStatus = previousStatus?.name,
            newStatus = newStatus.name,
            scope = scope.name,
            targetSectionId = targetSectionId,
            provenanceJson = provenance?.let { provenanceAdapter.toJson(it) },
            reasonFa = reasonFa,
            timestampEpochMs = timestampEpochMs
        )

    private fun InstrumentValidationAuditEntity.toDomain(): ValidationAuditRecord =
        ValidationAuditRecord(
            recordId = recordId,
            profileId = profileId,
            profileVersion = profileVersion,
            previousStatus = previousStatus?.let {
                runCatching { ExpertValidationStatus.valueOf(it) }.getOrNull()
            },
            newStatus = runCatching { ExpertValidationStatus.valueOf(newStatus) }
                .getOrDefault(ExpertValidationStatus.DRAFT),
            scope = runCatching { ValidationScope.valueOf(scope) }
                .getOrDefault(ValidationScope.STRUCTURAL_SPEC),
            targetSectionId = targetSectionId,
            provenance = provenanceJson?.let { raw ->
                runCatching { provenanceAdapter.fromJson(raw) }.getOrNull()
            },
            reasonFa = reasonFa,
            timestampEpochMs = timestampEpochMs
        )
}
