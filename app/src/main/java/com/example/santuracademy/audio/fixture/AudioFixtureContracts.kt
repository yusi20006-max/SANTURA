package com.example.santuracademy.audio.fixture

import com.example.santuracademy.audio.AudioSampleFormat

/**
 * Phase 2-E Task C: Offline, Controlled Audio Test Fixture Infrastructure Contracts.
 *
 * Architectural guarantees:
 * - 100% pure Kotlin (zero Android, Compose, Room, cloud/network, or instrument-specific imports).
 * - Strictly separate from live microphone capture and production learner/Room data.
 * - Produces ONLY immutable diagnostic and analysis metadata; never persists raw audio automatically.
 * - Ready for future field-test analysis of authorized local PCM/WAV Santur recordings without
 *   making unverified musical assumptions.
 */

enum class AudioFixtureValidationErrorCode {
    EMPTY_FILE,
    INVALID_RIFF_HEADER,
    MISSING_FMT_CHUNK,
    MISSING_DATA_CHUNK,
    UNSUPPORTED_ENCODING,
    UNSUPPORTED_BIT_DEPTH,
    UNSUPPORTED_CHANNEL_COUNT,
    UNSUPPORTED_SAMPLE_RATE,
    TRUNCATED_FILE,
    MALFORMED_METADATA,
    ZERO_DURATION,
    DURATION_EXCEEDS_LIMIT
}

/**
 * Validated metadata header for an offline PCM-16 mono WAV test fixture.
 */
data class AudioFixtureMetadata(
    val fixtureName: String,
    val sampleRateHz: Int,
    val channelCount: Int,
    val bitDepth: Int,
    val sampleFormat: AudioSampleFormat,
    val totalSampleCount: Int,
    val durationMs: Double,
    val dataByteLength: Int
) {
    init {
        require(fixtureName.isNotBlank()) { "fixtureName must not be blank" }
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(channelCount > 0) { "channelCount must be positive" }
        require(bitDepth > 0) { "bitDepth must be positive" }
        require(totalSampleCount > 0) { "totalSampleCount must be positive" }
        require(durationMs > 0.0) { "durationMs must be positive" }
    }
}

/**
 * In-memory validated audio test fixture ready for deterministic offline replay.
 * Kept strictly transient in memory and never persisted to Room or disk automatically.
 */
data class LoadedAudioFixture(
    val metadata: AudioFixtureMetadata,
    val pcmSamples: ShortArray
) {
    init {
        require(pcmSamples.size == metadata.totalSampleCount) {
            "pcmSamples length (${pcmSamples.size}) must match metadata.totalSampleCount (${metadata.totalSampleCount})"
        }
    }

    fun copySamples(): ShortArray = pcmSamples.copyOf()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LoadedAudioFixture) return false
        return metadata == other.metadata && pcmSamples.contentEquals(other.pcmSamples)
    }

    override fun hashCode(): Int {
        var result = metadata.hashCode()
        result = 31 * result + pcmSamples.contentHashCode()
        return result
    }
}

sealed interface AudioFixtureLoadResult {
    data class Success(val fixture: LoadedAudioFixture) : AudioFixtureLoadResult
    data class Failure(
        val errorCode: AudioFixtureValidationErrorCode,
        val messageFa: String,
        val technicalDetail: String
    ) : AudioFixtureLoadResult
}

/**
 * Diagnostic-only summary emitted by [DeterministicFixtureAudioAnalyzer].
 * Contains NO raw PCM samples and NO musical note claims.
 */
data class AudioFixtureAnalysisSummary(
    val fixtureName: String,
    val sampleRateHz: Int,
    val channelCount: Int,
    val bitDepth: Int,
    val durationMs: Double,
    val frameSize: Int,
    val hopSize: Int,
    val totalFrames: Int,
    val validFrequencyFrames: Int,
    val medianFrequencyHz: Double?,
    val meanFrequencyHz: Double?,
    val minFrequencyHz: Double?,
    val maxFrequencyHz: Double?,
    val meanConfidence: Float,
    val detectedOnsetCount: Int,
    val detectedOnsetTimestampsMs: List<Long>,
    val completedEventCount: Int,
    val clippingDetected: Boolean,
    val clippedFrameCount: Int,
    val maxRmsDbfs: Float?,
    val maxPeakDbfs: Float?,
    val estimatedNoiseFloorDbfs: Float?,
    val avgProcessingMicros: Double,
    val maxProcessingMicros: Long,
    val scopeNoteFa: String = DEFAULT_SCOPE_NOTE_FA
) {
    companion object {
        const val DEFAULT_SCOPE_NOTE_FA: String =
            "نتیجه صرفاً خلاصه عیب‌یابی و تحلیل متادیتای فایل تست محلی (فقط برای توسعه و آزمون) است؛ صدای خام ذخیره نمی‌شود و این ابزار جایگزین ضبط زنده میکروفون یا ارزیابی موسیقایی نیست."
    }
}
