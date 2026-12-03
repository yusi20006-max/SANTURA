package com.example.santuracademy.instrument.profile

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

sealed interface ProfileOperationResult {
    data class Success(val profile: SanturInstrumentProfile) : ProfileOperationResult
    data class Failure(val reasonFa: String) : ProfileOperationResult
}

sealed interface ProfileDeleteResult {
    data object Deleted : ProfileDeleteResult
    data class Blocked(val reasonFa: String) : ProfileDeleteResult
}

/**
 * Phase 3-G governed Santur Instrument Profile repository contract.
 * Supports local offline persistence, learner-scoped user custom profiles,
 * protected built-in system profiles, versioned edits, and full validation audit logs.
 */
interface SanturInstrumentProfileRepository {
    suspend fun ensureSystemProfilesSeeded()

    /**
     * Returns all system profiles plus custom profiles belonging to [learnerId]
     * (when [learnerId] is non-null). Ensures user custom profiles never leak between learners.
     */
    fun observeVisibleProfiles(learnerId: String?): Flow<List<SanturInstrumentProfile>>

    suspend fun getVisibleProfiles(learnerId: String?): List<SanturInstrumentProfile>

    suspend fun getProfileById(profileId: String): SanturInstrumentProfile?

    suspend fun getDefaultSystemProfile(): SanturInstrumentProfile

    suspend fun createUserCustomProfile(
        ownerLearnerId: String,
        nameFa: String,
        creatorNameFa: String,
        kharakCount: Int,
        stringsPerGroup: Int = 4,
        notesFa: String = "",
        musicalMapping: InstrumentMusicalMapping? = null
    ): ProfileOperationResult

    suspend fun updateUserProfile(
        profileId: String,
        requestingLearnerId: String?,
        newNameFa: String,
        newCreatorNameFa: String,
        newStructuralSpec: InstrumentStructuralSpec,
        newMusicalMapping: InstrumentMusicalMapping?,
        editReasonFa: String = "ویرایش پروفایل شخصی توسط کاربر"
    ): ProfileOperationResult

    suspend fun saveGovernedProfile(profile: SanturInstrumentProfile): ProfileOperationResult

    suspend fun deleteUserProfile(
        profileId: String,
        requestingLearnerId: String?
    ): ProfileDeleteResult

    suspend fun deleteAllUserProfilesForLearner(learnerId: String)

    suspend fun getValidationHistory(profileId: String): List<ValidationAuditRecord>

    suspend fun getPersistedSelectedProfileId(): String?

    suspend fun setPersistedSelectedProfileId(profileId: String)
}

/**
 * Pure JVM in-memory implementation for fast, deterministic unit tests.
 */
class InMemorySanturInstrumentProfileRepository(
    initialProfiles: List<SanturInstrumentProfile> = BuiltInSanturProfiles.createBuiltInSystemProfiles(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : SanturInstrumentProfileRepository {

    private val _profiles = MutableStateFlow(initialProfiles)
    private val _selectedProfileId = MutableStateFlow<String?>(BuiltInSanturProfiles.GENERIC_9_KHARAK_ID)

    override suspend fun ensureSystemProfilesSeeded() {
        val currentById = _profiles.value.associateBy { it.profileId }.toMutableMap()
        BuiltInSanturProfiles.createBuiltInSystemProfiles(clockMs()).forEach { builtIn ->
            currentById.putIfAbsent(builtIn.profileId, builtIn)
        }
        _profiles.value = currentById.values.sortedBy { it.createdAtEpochMs }
    }

    override fun observeVisibleProfiles(learnerId: String?): Flow<List<SanturInstrumentProfile>> =
        _profiles.map { all -> filterVisible(all, learnerId) }

    override suspend fun getVisibleProfiles(learnerId: String?): List<SanturInstrumentProfile> =
        filterVisible(_profiles.value, learnerId)

    override suspend fun getProfileById(profileId: String): SanturInstrumentProfile? =
        _profiles.value.firstOrNull { it.profileId == profileId }

    override suspend fun getDefaultSystemProfile(): SanturInstrumentProfile {
        ensureSystemProfilesSeeded()
        return _profiles.value.firstOrNull { it.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID }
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
        // Any mapping supplied during user creation MUST start unvalidated (DRAFT)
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
        _profiles.value = _profiles.value + created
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
                _profiles.value = _profiles.value.filterNot { it.profileId == profileId } + edited.updatedProfile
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
        _profiles.value = _profiles.value.filterNot { it.profileId == profile.profileId } + profile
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
        _profiles.value = _profiles.value.filterNot { it.profileId == profileId }
        if (_selectedProfileId.value == profileId) {
            _selectedProfileId.value = BuiltInSanturProfiles.GENERIC_9_KHARAK_ID
        }
        return ProfileDeleteResult.Deleted
    }

    override suspend fun deleteAllUserProfilesForLearner(learnerId: String) {
        _profiles.value = _profiles.value.filterNot { !it.isSystemProfile && it.ownerLearnerId == learnerId }
    }

    override suspend fun getValidationHistory(profileId: String): List<ValidationAuditRecord> =
        getProfileById(profileId)?.validationHistory.orEmpty()

    override suspend fun getPersistedSelectedProfileId(): String? = _selectedProfileId.value

    override suspend fun setPersistedSelectedProfileId(profileId: String) {
        _selectedProfileId.value = profileId
    }

    private fun filterVisible(
        all: List<SanturInstrumentProfile>,
        learnerId: String?
    ): List<SanturInstrumentProfile> = all.filter {
        it.isSystemProfile || (learnerId != null && it.ownerLearnerId == learnerId)
    }.sortedWith(
        compareByDescending<SanturInstrumentProfile> { it.isSystemProfile }
            .thenBy { it.createdAtEpochMs }
    )
}

/**
 * Bridges legacy asset-based [InstrumentProfileRepository] with Phase 3-G governed
 * [SanturInstrumentProfileRepository] so [com.example.santuracademy.instrument.engine.InstrumentEngine]
 * renders both built-in asset profiles and custom user profiles dynamically.
 */
class CompositeInstrumentProfileRepository(
    private val assetRepository: InstrumentProfileRepository,
    private val governedRepository: SanturInstrumentProfileRepository
) : InstrumentProfileRepository {

    override val profiles: Flow<List<InstrumentProfile>> =
        combine(
            assetRepository.profiles,
            governedRepository.observeVisibleProfiles(null)
        ) { assetList, systemGoverned ->
            mergeProfiles(assetList, systemGoverned)
        }

    override suspend fun loadAllProfiles(): List<InstrumentProfile> {
        governedRepository.ensureSystemProfilesSeeded()
        val assets = assetRepository.loadAllProfiles()
        val governed = governedRepository.getVisibleProfiles(null)
        return mergeProfiles(assets, governed)
    }

    override suspend fun getProfileById(profileId: String): InstrumentProfile? {
        // Prefer exact asset profile for built-in generic 9-kharak JSON so existing tests see original JSON fields
        val fromAsset = assetRepository.getProfileById(profileId)
        if (fromAsset != null && profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID) {
            return fromAsset
        }
        val fromGoverned = governedRepository.getProfileById(profileId)
        if (fromGoverned != null) {
            return fromGoverned.toEngineInstrumentProfile()
        }
        return fromAsset
    }

    override suspend fun getDefaultProfile(): InstrumentProfile? {
        return assetRepository.getDefaultProfile()
            ?: governedRepository.getDefaultSystemProfile().toEngineInstrumentProfile()
    }

    override suspend fun registerProfileJson(json: String): InstrumentProfileParseResult =
        assetRepository.registerProfileJson(json)

    private fun mergeProfiles(
        assets: List<InstrumentProfile>,
        governed: List<SanturInstrumentProfile>
    ): List<InstrumentProfile> {
        val byId = linkedMapOf<String, InstrumentProfile>()
        assets.forEach { byId[it.profileId] = it }
        governed.forEach { profile ->
            if (profile.profileId != BuiltInSanturProfiles.GENERIC_9_KHARAK_ID || !byId.containsKey(profile.profileId)) {
                byId[profile.profileId] = profile.toEngineInstrumentProfile()
            }
        }
        return byId.values.toList()
    }
}
