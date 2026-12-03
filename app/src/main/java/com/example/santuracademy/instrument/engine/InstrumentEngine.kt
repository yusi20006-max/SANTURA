package com.example.santuracademy.instrument.engine

import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.instrument.profile.InstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentSide
import com.example.santuracademy.instrument.profile.NoteMappingEntry
import com.example.santuracademy.instrument.profile.PlayableZone
import com.example.santuracademy.instrument.profile.StringGroupDefinition
import com.example.santuracademy.instrument.profile.ValidationStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InstrumentLayoutSummary(
    val profileId: String,
    val persianName: String,
    val profileVersion: String,
    val schemaVersion: String,
    val kharakCount: Int,
    val totalStringGroups: Int,
    val stringsPerGroup: Int,
    val totalPlayableSlots: Int,
    val validationStatus: ValidationStatus
)

interface InstrumentEngine {
    val activeProfile: StateFlow<InstrumentProfile?>
    suspend fun loadProfile(profileId: String): InstrumentProfile?
    suspend fun loadDefaultProfile(): InstrumentProfile?
    fun getStringGroupsBySide(side: InstrumentSide): List<StringGroupDefinition>
    fun getAllPlayableZones(): List<PlayableZone>
    fun findStringGroup(groupId: String): StringGroupDefinition?
    fun findPlayableZone(slotId: String): PlayableZone?
    fun findNoteMapping(slotId: String): NoteMappingEntry?
    fun getLayoutSummary(): InstrumentLayoutSummary?
}

/**
 * Purely data-driven Instrument Engine.
 * Contains zero hardcoded kharak counts, layouts, or note tables.
 * Supports 9-Kharak, 11-Kharak, 12-Kharak, or any future schema-compatible JSON profile.
 */
class DataDrivenInstrumentEngine(
    private val profileRepository: InstrumentProfileRepository
) : InstrumentEngine {

    private val _activeProfile = MutableStateFlow<InstrumentProfile?>(null)
    override val activeProfile: StateFlow<InstrumentProfile?> = _activeProfile.asStateFlow()

    override suspend fun loadProfile(profileId: String): InstrumentProfile? {
        val loaded = profileRepository.getProfileById(profileId)
            ?: profileRepository.getDefaultProfile()
        _activeProfile.value = loaded
        return loaded
    }

    override suspend fun loadDefaultProfile(): InstrumentProfile? {
        val loaded = profileRepository.getDefaultProfile()
        _activeProfile.value = loaded
        return loaded
    }

    override fun getStringGroupsBySide(side: InstrumentSide): List<StringGroupDefinition> {
        return _activeProfile.value
            ?.stringGroups
            ?.filter { it.side == side }
            ?.sortedBy { it.kharakIndex }
            .orEmpty()
    }

    override fun getAllPlayableZones(): List<PlayableZone> =
        _activeProfile.value?.allPlayableSlots().orEmpty()

    override fun findStringGroup(groupId: String): StringGroupDefinition? =
        _activeProfile.value?.stringGroups?.firstOrNull { it.groupId == groupId }

    override fun findPlayableZone(slotId: String): PlayableZone? =
        _activeProfile.value?.allPlayableSlots()?.firstOrNull { it.slotId == slotId }

    override fun findNoteMapping(slotId: String): NoteMappingEntry? =
        _activeProfile.value?.findNoteMapping(slotId)

    override fun getLayoutSummary(): InstrumentLayoutSummary? {
        val profile = _activeProfile.value ?: return null
        return InstrumentLayoutSummary(
            profileId = profile.profileId,
            persianName = profile.identity.persianName,
            profileVersion = profile.profileVersion,
            schemaVersion = profile.schemaVersion,
            kharakCount = profile.model.kharakCount,
            totalStringGroups = profile.stringGroups.size,
            stringsPerGroup = profile.model.stringsPerGroup,
            totalPlayableSlots = profile.allPlayableSlots().size,
            validationStatus = profile.validationStatus
        )
    }
}
