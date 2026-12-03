package com.example.santuracademy.instrument.profile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

interface InstrumentProfileRepository {
    val profiles: Flow<List<InstrumentProfile>>
    suspend fun loadAllProfiles(): List<InstrumentProfile>
    suspend fun getProfileById(profileId: String): InstrumentProfile?
    suspend fun getDefaultProfile(): InstrumentProfile?
    suspend fun registerProfileJson(json: String): InstrumentProfileParseResult
}

class AssetInstrumentProfileRepository(
    private val context: Context,
    private val parser: InstrumentProfileParser = InstrumentProfileParser(),
    private val assetDirectory: String = DEFAULT_ASSET_DIR
) : InstrumentProfileRepository {

    private val _profiles = MutableStateFlow<List<InstrumentProfile>>(emptyList())
    override val profiles: Flow<List<InstrumentProfile>> = _profiles.asStateFlow()

    override suspend fun loadAllProfiles(): List<InstrumentProfile> = withContext(Dispatchers.IO) {
        val existingCustom = _profiles.value
        val assetFiles = context.assets.list(assetDirectory)
            ?.filter { it.endsWith(".json") }
            ?.sorted()
            .orEmpty()

        val loadedFromAssets = assetFiles.mapNotNull { fileName ->
            val rawJson = context.assets.open("$assetDirectory/$fileName").bufferedReader().use { it.readText() }
            when (val result = parser.parse(rawJson)) {
                is InstrumentProfileParseResult.Success -> result.profile
                is InstrumentProfileParseResult.Failure -> null
            }
        }

        val merged = (loadedFromAssets + existingCustom)
            .associateBy { it.profileId }
            .values
            .toList()
        _profiles.value = merged
        merged
    }

    override suspend fun getProfileById(profileId: String): InstrumentProfile? {
        val current = _profiles.value.ifEmpty { loadAllProfiles() }
        return current.firstOrNull { it.profileId == profileId }
    }

    override suspend fun getDefaultProfile(): InstrumentProfile? {
        val current = _profiles.value.ifEmpty { loadAllProfiles() }
        return current.firstOrNull { it.profileId == DEFAULT_PROFILE_ID } ?: current.firstOrNull()
    }

    override suspend fun registerProfileJson(json: String): InstrumentProfileParseResult {
        val parsed = parser.parse(json)
        if (parsed is InstrumentProfileParseResult.Success) {
            val updated = _profiles.value
                .filterNot { it.profileId == parsed.profile.profileId } + parsed.profile
            _profiles.value = updated
        }
        return parsed
    }

    companion object {
        const val DEFAULT_ASSET_DIR = "instruments"
        const val DEFAULT_PROFILE_ID = "iranian_santur_9_kharak"
    }
}

class InMemoryInstrumentProfileRepository(
    initialProfiles: List<InstrumentProfile> = emptyList(),
    private val parser: InstrumentProfileParser = InstrumentProfileParser()
) : InstrumentProfileRepository {

    private val _profiles = MutableStateFlow(initialProfiles)
    override val profiles: Flow<List<InstrumentProfile>> = _profiles.asStateFlow()

    override suspend fun loadAllProfiles(): List<InstrumentProfile> = _profiles.value

    override suspend fun getProfileById(profileId: String): InstrumentProfile? =
        _profiles.value.firstOrNull { it.profileId == profileId }

    override suspend fun getDefaultProfile(): InstrumentProfile? = _profiles.value.firstOrNull()

    override suspend fun registerProfileJson(json: String): InstrumentProfileParseResult {
        val result = parser.parse(json)
        if (result is InstrumentProfileParseResult.Success) {
            _profiles.value = _profiles.value
                .filterNot { it.profileId == result.profile.profileId } + result.profile
        }
        return result
    }
}
