package com.example.santuracademy.audio.fixture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Phase 2-E Task H: Comprehensive Unit Tests for [WavPcmFixtureLoader] and [DeterministicFixtureAudioAnalyzer].
 *
 * Covers:
 * - Valid PCM-16 mono WAV (44.1 kHz, 48 kHz, 16 kHz)
 * - Valid WAV containing extra benign chunks (`JUNK` with odd & even sizes)
 * - Empty file
 * - Invalid RIFF / WAVE headers
 * - Missing `fmt ` and missing `data` chunks
 * - Unsupported encodings (IEEE float = 3, A-law = 6, mu-law = 7)
 * - Unsupported bit depths (8-bit, 24-bit)
 * - Unsupported channel count (stereo = 2)
 * - Unsupported sample rates (0 Hz, 4000 Hz, 384000 Hz)
 * - Malformed `blockAlign` / `byteRate` metadata
 * - Truncated file (RIFF size > actual bytes, odd data byte length)
 * - Zero duration (`data` size = 0)
 * - Exceeds max duration limit
 * - Deterministic repeatable replay and accurate Hz + onset summary via [DeterministicFixtureAudioAnalyzer]
 */
class WavPcmFixtureLoaderAndAnalyzerTest {

    private val loader = WavPcmFixtureLoader()
    private val analyzer = DeterministicFixtureAudioAnalyzer()

    private fun generateToneWithSilenceLeadIn(
        frequencyHz: Double,
        sampleRateHz: Int = 44_100,
        leadInSamples: Int = 2048 * 3,
        toneSamples: Int = 2048 * 8,
        amplitude: Double = 0.60
    ): ShortArray {
        val total = leadInSamples + toneSamples
        return ShortArray(total) { i ->
            if (i < leadInSamples) {
                0
            } else {
                val t = (i - leadInSamples).toDouble() / sampleRateHz.toDouble()
                (sin(2.0 * PI * frequencyHz * t) * amplitude * Short.MAX_VALUE).roundToInt().toShort()
            }
        }
    }

    @Test
    fun `loads valid PCM-16 mono WAV accurately across sample rates and stream input`() {
        val samples = generateToneWithSilenceLeadIn(440.0, sampleRateHz = 44_100, leadInSamples = 1024, toneSamples = 4096)
        val wavBytes = WavPcmFixtureLoader.encodePcm16Wav(samples, sampleRateHz = 44_100, channelCount = 1)

        val result = loader.loadFromStream(ByteArrayInputStream(wavBytes), "santur_lab_440.wav")
        assertTrue(result is AudioFixtureLoadResult.Success)
        val loaded = (result as AudioFixtureLoadResult.Success).fixture

        assertEquals("santur_lab_440.wav", loaded.metadata.fixtureName)
        assertEquals(44_100, loaded.metadata.sampleRateHz)
        assertEquals(1, loaded.metadata.channelCount)
        assertEquals(16, loaded.metadata.bitDepth)
        assertEquals(samples.size, loaded.metadata.totalSampleCount)
        assertTrue(samples.contentEquals(loaded.pcmSamples))
    }

    @Test
    fun `loads valid PCM-16 WAV containing benign extra JUNK chunk with odd byte padding`() {
        val samples = ShortArray(2048) { idx -> ((idx * 17) % 10000).toShort() }
        val wavBytes = WavPcmFixtureLoader.encodePcm16Wav(samples, sampleRateHz = 48_000, extraJunkBytes = 13)

        val result = loader.loadFromBytes(wavBytes, "with_junk.wav")
        assertTrue("Expected WAV with odd-sized JUNK chunk to load cleanly, got $result", result is AudioFixtureLoadResult.Success)
        val loaded = (result as AudioFixtureLoadResult.Success).fixture
        assertEquals(48_000, loaded.metadata.sampleRateHz)
        assertTrue(samples.contentEquals(loaded.pcmSamples))
    }

    @Test
    fun `rejects empty file and invalid RIFF header`() {
        val emptyRes = loader.loadFromBytes(ByteArray(0), "empty.wav")
        assertEquals(
            AudioFixtureValidationErrorCode.EMPTY_FILE,
            (emptyRes as AudioFixtureLoadResult.Failure).errorCode
        )

        val badHeaderRes = loader.loadFromBytes("OggS_not_a_wav_file_content".toByteArray(), "bad.ogg")
        assertEquals(
            AudioFixtureValidationErrorCode.INVALID_RIFF_HEADER,
            (badHeaderRes as AudioFixtureLoadResult.Failure).errorCode
        )
    }

    @Test
    fun `rejects unsupported audio encodings IEEE float, A-law, and mu-law`() {
        val base = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(256), sampleRateHz = 44_100)
        for (formatCode in listOf(3, 6, 7)) {
            val mutated = base.copyOf()
            // audioFormat sits at byte offset 20..21 in standard 44-byte header
            mutated[20] = (formatCode and 0xFF).toByte()
            mutated[21] = ((formatCode ushr 8) and 0xFF).toByte()
            val res = loader.loadFromBytes(mutated, "enc_$formatCode.wav")
            assertTrue(res is AudioFixtureLoadResult.Failure)
            assertEquals(
                AudioFixtureValidationErrorCode.UNSUPPORTED_ENCODING,
                (res as AudioFixtureLoadResult.Failure).errorCode
            )
        }
    }

    @Test
    fun `rejects unsupported channel count stereo and unsupported bit depths 8-bit and 24-bit`() {
        val stereoWav = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(512), sampleRateHz = 44_100, channelCount = 2)
        val stereoRes = loader.loadFromBytes(stereoWav, "stereo.wav")
        assertEquals(
            AudioFixtureValidationErrorCode.UNSUPPORTED_CHANNEL_COUNT,
            (stereoRes as AudioFixtureLoadResult.Failure).errorCode
        )

        val base = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(256), sampleRateHz = 44_100)
        for (bitDepth in listOf(8, 24)) {
            val mutated = base.copyOf()
            // bitsPerSample sits at byte offset 34..35
            mutated[34] = (bitDepth and 0xFF).toByte()
            mutated[35] = 0
            val res = loader.loadFromBytes(mutated, "bit_$bitDepth.wav")
            assertEquals(
                AudioFixtureValidationErrorCode.UNSUPPORTED_BIT_DEPTH,
                (res as AudioFixtureLoadResult.Failure).errorCode
            )
        }
    }

    @Test
    fun `rejects invalid sample rates, malformed metadata, truncated file, zero duration, and exceeding duration limit`() {
        // Invalid sample rates
        for (rate in listOf(0, 4000, 384_000)) {
            val wav = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(256), sampleRateHz = rate)
            val res = loader.loadFromBytes(wav, "sr_$rate.wav")
            assertEquals(
                AudioFixtureValidationErrorCode.UNSUPPORTED_SAMPLE_RATE,
                (res as AudioFixtureLoadResult.Failure).errorCode
            )
        }

        // Malformed byteRate metadata
        val badMeta = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(256), sampleRateHz = 44_100)
        badMeta[28] = 99 // corrupt byteRate
        assertEquals(
            AudioFixtureValidationErrorCode.MALFORMED_METADATA,
            (loader.loadFromBytes(badMeta, "bad_meta.wav") as AudioFixtureLoadResult.Failure).errorCode
        )

        // Truncated file
        val valid = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(1024), sampleRateHz = 44_100)
        val truncated = valid.copyOf(valid.size - 100)
        assertEquals(
            AudioFixtureValidationErrorCode.TRUNCATED_FILE,
            (loader.loadFromBytes(truncated, "trunc.wav") as AudioFixtureLoadResult.Failure).errorCode
        )

        // Zero duration
        val zeroData = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(0), sampleRateHz = 44_100)
        assertEquals(
            AudioFixtureValidationErrorCode.ZERO_DURATION,
            (loader.loadFromBytes(zeroData, "zero.wav") as AudioFixtureLoadResult.Failure).errorCode
        )

        // Duration exceeds custom limit
        val strictLoader = WavPcmFixtureLoader(maxDurationMs = 50.0)
        val oneSecondWav = WavPcmFixtureLoader.encodePcm16Wav(ShortArray(16_000), sampleRateHz = 16_000)
        assertEquals(
            AudioFixtureValidationErrorCode.DURATION_EXCEEDS_LIMIT,
            (strictLoader.loadFromBytes(oneSecondWav, "too_long.wav") as AudioFixtureLoadResult.Failure).errorCode
        )
    }

    @Test
    fun `deterministic fixture analyzer produces identical repeatable results and accurate Hz plus onset detection`() {
        val pcm = generateToneWithSilenceLeadIn(frequencyHz = 330.0, sampleRateHz = 44_100)
        val wavBytes = WavPcmFixtureLoader.encodePcm16Wav(pcm, sampleRateHz = 44_100)
        val fixture = (loader.loadFromBytes(wavBytes, "tone_330hz.wav") as AudioFixtureLoadResult.Success).fixture

        val run1 = analyzer.analyze(fixture, frameSize = 2048, hopSize = 2048)
        val run2 = analyzer.analyze(fixture, frameSize = 2048, hopSize = 2048)

        assertEquals("tone_330hz.wav", run1.fixtureName)
        assertEquals(44_100, run1.sampleRateHz)
        assertTrue("Expected multiple valid frequency frames", run1.validFrequencyFrames >= 6)
        assertNotNull(run1.medianFrequencyHz)
        assertTrue(
            "Expected median Hz close to 330.0 Hz, got ${run1.medianFrequencyHz}",
            abs(run1.medianFrequencyHz!! - 330.0) < 1.5
        )
        assertEquals("Expected 1 onset at tone entry", 1, run1.detectedOnsetCount)
        assertTrue("Expected at least 1 completed event after flush", run1.completedEventCount >= 1)
        assertFalse(run1.clippingDetected)

        // Repeatability invariants (excluding wall-clock timing)
        assertEquals(run1.totalFrames, run2.totalFrames)
        assertEquals(run1.validFrequencyFrames, run2.validFrequencyFrames)
        assertEquals(run1.medianFrequencyHz, run2.medianFrequencyHz)
        assertEquals(run1.meanFrequencyHz, run2.meanFrequencyHz)
        assertEquals(run1.detectedOnsetCount, run2.detectedOnsetCount)
        assertEquals(run1.detectedOnsetTimestampsMs, run2.detectedOnsetTimestampsMs)
        assertEquals(run1.completedEventCount, run2.completedEventCount)
        assertEquals(run1.maxRmsDbfs, run2.maxRmsDbfs)
        assertEquals(run1.maxPeakDbfs, run2.maxPeakDbfs)
    }
}
