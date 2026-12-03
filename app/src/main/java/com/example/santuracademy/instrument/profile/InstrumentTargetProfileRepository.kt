package com.example.santuracademy.instrument.profile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Abstraction for loading and managing versioned [InstrumentTargetProfile] definitions.
 * Keeps tuning target storage decoupled from UI and Room.
 */
interface InstrumentTargetProfileRepository {
    val targetProfiles: Flow<List<InstrumentTargetProfile>>
    suspend fun loadAllProfiles(): List<InstrumentTargetProfile>
    suspend fun getProfileByInstrumentId(instrumentId: String): InstrumentTargetProfile?
    suspend fun getDefaultProfile(): InstrumentTargetProfile?
    suspend fun registerProfileJson(json: String): InstrumentTargetProfileParseResult
}

/**
 * Asset-backed offline repository loading versioned JSON target profiles from `assets/tuning_targets/`.
 */
class AssetInstrumentTargetProfileRepository(
    private val context: Context,
    private val parser: InstrumentTargetProfileParser = InstrumentTargetProfileParser(),
    private val assetDirectory: String = DEFAULT_ASSET_DIR
) : InstrumentTargetProfileRepository {

    private val _targetProfiles = MutableStateFlow<List<InstrumentTargetProfile>>(emptyList())
    override val targetProfiles: Flow<List<InstrumentTargetProfile>> = _targetProfiles.asStateFlow()

    override suspend fun loadAllProfiles(): List<InstrumentTargetProfile> = withContext(Dispatchers.IO) {
        val existingCustom = _targetProfiles.value
        val assetFiles = context.assets.list(assetDirectory)
            ?.filter { it.endsWith(".json") }
            ?.sorted()
            .orEmpty()

        val loadedFromAssets = assetFiles.mapNotNull { fileName ->
            val rawJson = context.assets.open("$assetDirectory/$fileName").bufferedReader().use { it.readText() }
            when (val result = parser.parse(rawJson)) {
                is InstrumentTargetProfileParseResult.Success -> result.profile
                is InstrumentTargetProfileParseResult.Failure -> null
            }
        }

        val merged = (loadedFromAssets + existingCustom)
            .associateBy { it.instrumentId }
            .values
            .toList()
        _targetProfiles.value = merged
        merged
    }

    override suspend fun getProfileByInstrumentId(instrumentId: String): InstrumentTargetProfile? {
        val current = _targetProfiles.value.ifEmpty { loadAllProfiles() }
        return current.firstOrNull { it.instrumentId == instrumentId }
    }

    override suspend fun getDefaultProfile(): InstrumentTargetProfile? {
        val current = _targetProfiles.value.ifEmpty { loadAllProfiles() }
        return current.firstOrNull { it.instrumentId == DEFAULT_INSTRUMENT_ID } ?: current.firstOrNull()
    }

    override suspend fun registerProfileJson(json: String): InstrumentTargetProfileParseResult {
        val parsed = parser.parse(json)
        if (parsed is InstrumentTargetProfileParseResult.Success) {
            val updated = _targetProfiles.value
                .filterNot { it.instrumentId == parsed.profile.instrumentId } + parsed.profile
            _targetProfiles.value = updated
        }
        return parsed
    }

    companion object {
        const val DEFAULT_ASSET_DIR = "tuning_targets"
        const val DEFAULT_INSTRUMENT_ID = "iranian_santur_9_kharak"
    }
}

/**
 * Pure in-memory repository implementation for deterministic unit tests and multi-instrument scenarios.
 */
class InMemoryInstrumentTargetProfileRepository(
    initialProfiles: List<InstrumentTargetProfile> = emptyList(),
    private val parser: InstrumentTargetProfileParser = InstrumentTargetProfileParser()
) : InstrumentTargetProfileRepository {

    private val _targetProfiles = MutableStateFlow(initialProfiles)
    override val targetProfiles: Flow<List<InstrumentTargetProfile>> = _targetProfiles.asStateFlow()

    override suspend fun loadAllProfiles(): List<InstrumentTargetProfile> = _targetProfiles.value

    override suspend fun getProfileByInstrumentId(instrumentId: String): InstrumentTargetProfile? =
        _targetProfiles.value.firstOrNull { it.instrumentId == instrumentId }

    override suspend fun getDefaultProfile(): InstrumentTargetProfile? =
        _targetProfiles.value.firstOrNull()

    override suspend fun registerProfileJson(json: String): InstrumentTargetProfileParseResult {
        val parsed = parser.parse(json)
        if (parsed is InstrumentTargetProfileParseResult.Success) {
            _targetProfiles.value = _targetProfiles.value
                .filterNot { it.instrumentId == parsed.profile.instrumentId } + parsed.profile
        }
        return parsed
    }
}
