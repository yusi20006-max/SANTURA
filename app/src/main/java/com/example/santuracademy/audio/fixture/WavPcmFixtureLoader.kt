package com.example.santuracademy.audio.fixture

import com.example.santuracademy.audio.AudioSampleFormat
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Phase 2-E Task C: Deterministic, Pure-Kotlin RIFF/WAVE PCM-16 Mono Fixture Loader & Validator.
 *
 * Strictly validates:
 * - Non-empty input and bounded byte size to avoid OOM on oversized files.
 * - Valid RIFF / WAVE container header and consistent RIFF length.
 * - Presence of both `fmt ` and `data` chunks (safely skipping benign extra chunks like `JUNK`/`LIST`/`fact`).
 * - Uncompressed linear PCM (`audioFormat == 1`) — rejects IEEE float (3), A-law (6), mu-law (7), ADPCM, etc.
 * - Mono channel count (`channelCount == 1`).
 * - 16-bit signed little-endian PCM (`bitsPerSample == 16`).
 * - Supported sample rate (`8_000..192_000 Hz`).
 * - Consistent `blockAlign` and `byteRate` metadata.
 * - Exact truncation check (`dataSize` must fit within remaining bytes and be even for 16-bit PCM).
 * - Non-zero duration and upper duration bound (`maxDurationMs`, default 60 seconds).
 */
class WavPcmFixtureLoader(
    private val minSampleRateHz: Int = MIN_SUPPORTED_SAMPLE_RATE_HZ,
    private val maxSampleRateHz: Int = MAX_SUPPORTED_SAMPLE_RATE_HZ,
    private val maxDurationMs: Double = MAX_SUPPORTED_DURATION_MS,
    private val maxInputBytes: Int = MAX_INPUT_BYTES
) {

    fun loadFromStream(
        inputStream: InputStream,
        fixtureName: String
    ): AudioFixtureLoadResult {
        val safeName = fixtureName.trim().ifEmpty { "unnamed_fixture.wav" }
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var totalRead = 0
        while (true) {
            val read = inputStream.read(chunk)
            if (read <= 0) break
            totalRead += read
            if (totalRead > maxInputBytes) {
                return AudioFixtureLoadResult.Failure(
                    errorCode = AudioFixtureValidationErrorCode.DURATION_EXCEEDS_LIMIT,
                    messageFa = "حجم فایل تست بیش از حد مجاز (${maxInputBytes / (1024 * 1024)} مگابایت) است.",
                    technicalDetail = "Input stream exceeded maxInputBytes=$maxInputBytes"
                )
            }
            buffer.write(chunk, 0, read)
        }
        return loadFromBytes(buffer.toByteArray(), safeName)
    }

    fun loadFromBytes(
        bytes: ByteArray,
        fixtureName: String = "fixture.wav"
    ): AudioFixtureLoadResult {
        val safeName = fixtureName.trim().ifEmpty { "unnamed_fixture.wav" }

        if (bytes.isEmpty()) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.EMPTY_FILE,
                messageFa = "فایل صوتی انتخاب‌شده خالی است.",
                technicalDetail = "Input ByteArray has length 0"
            )
        }

        if (bytes.size > maxInputBytes) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.DURATION_EXCEEDS_LIMIT,
                messageFa = "حجم فایل تست بیش از سقف مجاز (${maxInputBytes / (1024 * 1024)} مگابایت) است.",
                technicalDetail = "Byte length ${bytes.size} exceeds maxInputBytes=$maxInputBytes"
            )
        }

        if (bytes.size < RIFF_HEADER_SIZE) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.INVALID_RIFF_HEADER,
                messageFa = "ساختار هدر فایل WAV معتبر نیست (فایل بسیار کوتاه است).",
                technicalDetail = "Byte length ${bytes.size} is shorter than 12-byte RIFF/WAVE header"
            )
        }

        val riffMagic = readAscii(bytes, 0, 4)
        val waveMagic = readAscii(bytes, 8, 4)
        if (riffMagic != "RIFF" || waveMagic != "WAVE") {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.INVALID_RIFF_HEADER,
                messageFa = "فایل انتخاب‌شده یک فایل استاندارد RIFF/WAVE نیست.",
                technicalDetail = "Expected RIFF/WAVE header, got '$riffMagic'/'$waveMagic'"
            )
        }

        val declaredRiffChunkSize = readUInt32LE(bytes, 4)
        if (declaredRiffChunkSize < 4L) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                messageFa = "اندازه ثبت‌شده در هدر RIFF نامعتبر است.",
                technicalDetail = "Declared RIFF chunk size=$declaredRiffChunkSize is invalid"
            )
        }
        if (declaredRiffChunkSize + 8L > bytes.size.toLong()) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.TRUNCATED_FILE,
                messageFa = "فایل WAV ناقص (بریده‌شده) است؛ اندازه واقعی کمتر از هدر RIFF است.",
                technicalDetail = "Declared RIFF total=${declaredRiffChunkSize + 8L} bytes, actual=${bytes.size} bytes"
            )
        }

        var fmtFound = false
        var audioFormat = -1
        var channelCount = -1
        var sampleRateHz = -1
        var byteRate = -1L
        var blockAlign = -1
        var bitsPerSample = -1

        var dataOffset = -1
        var dataSizeBytes = -1L

        var cursor = RIFF_HEADER_SIZE
        val riffLimit = minOf(bytes.size.toLong(), declaredRiffChunkSize + 8L).toInt()

        while (cursor < riffLimit) {
            if (cursor + 8 > riffLimit) {
                return AudioFixtureLoadResult.Failure(
                    errorCode = AudioFixtureValidationErrorCode.TRUNCATED_FILE,
                    messageFa = "هدر یکی از بخش‌های (Chunk) فایل WAV ناقص است.",
                    technicalDetail = "Truncated chunk header at byte offset $cursor"
                )
            }
            val chunkId = readAscii(bytes, cursor, 4)
            val chunkSize = readUInt32LE(bytes, cursor + 4)
            val chunkDataStart = cursor + 8
            val chunkDataEndLong = chunkDataStart.toLong() + chunkSize

            if (chunkDataEndLong > bytes.size.toLong()) {
                return AudioFixtureLoadResult.Failure(
                    errorCode = AudioFixtureValidationErrorCode.TRUNCATED_FILE,
                    messageFa = "داده‌های بخش '$chunkId' در فایل WAV ناقص (بریده‌شده) است.",
                    technicalDetail = "Chunk '$chunkId' claims $chunkSize bytes at offset $chunkDataStart, exceeding file length ${bytes.size}"
                )
            }

            when (chunkId) {
                "fmt " -> {
                    if (chunkSize < 16L) {
                        return AudioFixtureLoadResult.Failure(
                            errorCode = AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                            messageFa = "بخش مشخصات فرمت (fmt) در فایل WAV ناقص است.",
                            technicalDetail = "fmt chunk size $chunkSize < 16 bytes"
                        )
                    }
                    audioFormat = readUInt16LE(bytes, chunkDataStart)
                    channelCount = readUInt16LE(bytes, chunkDataStart + 2)
                    sampleRateHz = readUInt32LE(bytes, chunkDataStart + 4).toInt()
                    byteRate = readUInt32LE(bytes, chunkDataStart + 8)
                    blockAlign = readUInt16LE(bytes, chunkDataStart + 12)
                    bitsPerSample = readUInt16LE(bytes, chunkDataStart + 14)
                    fmtFound = true
                }
                "data" -> {
                    if (dataOffset == -1) {
                        dataOffset = chunkDataStart
                        dataSizeBytes = chunkSize
                    }
                }
                else -> {
                    // Safely skip benign RIFF sub-chunks (JUNK, LIST, INFO, fact, bext, etc.)
                }
            }

            // RIFF chunks are word-aligned (odd chunk sizes have 1 pad byte)
            val paddedSize = chunkSize + (chunkSize and 1L)
            val nextCursor = chunkDataStart.toLong() + paddedSize
            if (nextCursor > bytes.size.toLong() && chunkDataEndLong == bytes.size.toLong()) {
                cursor = bytes.size
            } else if (nextCursor > Int.MAX_VALUE.toLong()) {
                return AudioFixtureLoadResult.Failure(
                    errorCode = AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                    messageFa = "اندازه بخش داخلی فایل WAV نامعتبر است.",
                    technicalDetail = "Chunk '$chunkId' size overflow"
                )
            } else {
                cursor = nextCursor.toInt()
            }
        }

        if (!fmtFound) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.MISSING_FMT_CHUNK,
                messageFa = "بخش فرمت صوتی (fmt) در فایل WAV یافت نشد.",
                technicalDetail = "No 'fmt ' chunk found"
            )
        }

        if (audioFormat != WAV_FORMAT_PCM) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.UNSUPPORTED_ENCODING,
                messageFa = "فقط فرمت PCM خطی فشرده‌نشده (کد ۱) پشتیبانی می‌شود؛ کد فرمت فایل: $audioFormat.",
                technicalDetail = "Unsupported WAV audioFormat=$audioFormat (expected 1 = PCM)"
            )
        }

        if (channelCount != 1) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.UNSUPPORTED_CHANNEL_COUNT,
                messageFa = "فقط فایل مونو (۱ کانال) پشتیبانی می‌شود؛ فایل انتخاب‌شده $channelCount کانال دارد.",
                technicalDetail = "Unsupported channelCount=$channelCount (expected 1)"
            )
        }

        if (bitsPerSample != 16) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.UNSUPPORTED_BIT_DEPTH,
                messageFa = "فقط عمق بیت ۱۶ بیتی (PCM-16) پشتیبانی می‌شود؛ فایل انتخاب‌شده $bitsPerSample بیتی است.",
                technicalDetail = "Unsupported bitsPerSample=$bitsPerSample (expected 16)"
            )
        }

        if (sampleRateHz !in minSampleRateHz..maxSampleRateHz) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.UNSUPPORTED_SAMPLE_RATE,
                messageFa = "نرخ نمونه‌برداری ($sampleRateHz هرتز) خارج از بازه مجاز ($minSampleRateHz تا $maxSampleRateHz هرتز) است.",
                technicalDetail = "Unsupported sampleRateHz=$sampleRateHz"
            )
        }

        val expectedBlockAlign = channelCount * (bitsPerSample / 8)
        val expectedByteRate = sampleRateHz.toLong() * expectedBlockAlign.toLong()
        if (blockAlign != expectedBlockAlign || byteRate != expectedByteRate) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                messageFa = "متادیتای نرخ بایت یا هم‌ترازی بلوک در هدر WAV ناسازگار است.",
                technicalDetail = "Expected blockAlign=$expectedBlockAlign (got $blockAlign), byteRate=$expectedByteRate (got $byteRate)"
            )
        }

        if (dataOffset < 0 || dataSizeBytes < 0L) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.MISSING_DATA_CHUNK,
                messageFa = "بخش داده‌های صوتی (data) در فایل WAV یافت نشد.",
                technicalDetail = "No 'data' chunk found"
            )
        }

        if (dataSizeBytes == 0L) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.ZERO_DURATION,
                messageFa = "بخش داده‌های صوتی فایل خالی است (مدت‌زمان صفر).",
                technicalDetail = "data chunk has 0 bytes"
            )
        }

        if (dataSizeBytes % expectedBlockAlign.toLong() != 0L) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.TRUNCATED_FILE,
                messageFa = "تعداد بایت‌های داده PCM با عمق ۱۶ بیت هم‌تراز نیست (احتمال بریدگی فایل).",
                technicalDetail = "dataSizeBytes=$dataSizeBytes is not divisible by blockAlign=$expectedBlockAlign"
            )
        }

        val sampleCountLong = dataSizeBytes / 2L
        if (sampleCountLong <= 0L || sampleCountLong > Int.MAX_VALUE.toLong()) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                messageFa = "تعداد نمونه‌های صوتی فایل نامعتبر است.",
                technicalDetail = "Invalid sampleCountLong=$sampleCountLong"
            )
        }
        val sampleCount = sampleCountLong.toInt()
        val durationMs = (sampleCount.toDouble() / sampleRateHz.toDouble()) * 1000.0
        if (durationMs > maxDurationMs) {
            return AudioFixtureLoadResult.Failure(
                errorCode = AudioFixtureValidationErrorCode.DURATION_EXCEEDS_LIMIT,
                messageFa = "مدت‌زمان فایل تست (${(durationMs / 1000.0).toInt()} ثانیه) بیش از سقف مجاز (${(maxDurationMs / 1000.0).toInt()} ثانیه) است.",
                technicalDetail = "durationMs=$durationMs exceeds maxDurationMs=$maxDurationMs"
            )
        }

        val samples = ShortArray(sampleCount)
        var bytePos = dataOffset
        for (i in 0 until sampleCount) {
            val lo = bytes[bytePos].toInt() and 0xFF
            val hi = bytes[bytePos + 1].toInt()
            samples[i] = ((hi shl 8) or lo).toShort()
            bytePos += 2
        }

        val metadata = AudioFixtureMetadata(
            fixtureName = safeName,
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            bitDepth = bitsPerSample,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            totalSampleCount = sampleCount,
            durationMs = durationMs,
            dataByteLength = dataSizeBytes.toInt()
        )
        return AudioFixtureLoadResult.Success(
            LoadedAudioFixture(
                metadata = metadata,
                pcmSamples = samples
            )
        )
    }

    private fun readAscii(bytes: ByteArray, offset: Int, length: Int): String {
        val chars = CharArray(length) { idx -> (bytes[offset + idx].toInt() and 0xFF).toChar() }
        return String(chars)
    }

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        return b0 or (b1 shl 8)
    }

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long {
        val b0 = (bytes[offset].toInt() and 0xFF).toLong()
        val b1 = (bytes[offset + 1].toInt() and 0xFF).toLong()
        val b2 = (bytes[offset + 2].toInt() and 0xFF).toLong()
        val b3 = (bytes[offset + 3].toInt() and 0xFF).toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    companion object {
        const val RIFF_HEADER_SIZE = 12
        const val WAV_FORMAT_PCM = 1
        const val MIN_SUPPORTED_SAMPLE_RATE_HZ = 8_000
        const val MAX_SUPPORTED_SAMPLE_RATE_HZ = 192_000
        const val MAX_SUPPORTED_DURATION_MS = 60_000.0
        const val MAX_INPUT_BYTES = 24 * 1024 * 1024 // 24 MB safety cap

        /**
         * Deterministic PCM-16 WAV encoder utility for unit tests, synthetic fixtures,
         * and repeatable local verification.
         */
        fun encodePcm16Wav(
            samples: ShortArray,
            sampleRateHz: Int = 44_100,
            channelCount: Int = 1,
            extraJunkBytes: Int = 0
        ): ByteArray {
            val bitsPerSample = 16
            val blockAlign = channelCount * (bitsPerSample / 8)
            val byteRate = sampleRateHz * blockAlign
            val dataSize = samples.size * 2
            val junkSectionSize = if (extraJunkBytes > 0) 8 + extraJunkBytes + (extraJunkBytes and 1) else 0
            val riffChunkSize = 4 + (8 + 16) + junkSectionSize + (8 + dataSize)

            val out = ByteArrayOutputStream(8 + riffChunkSize)
            fun writeAscii(text: String) {
                for (c in text) out.write(c.code and 0xFF)
            }
            fun writeUInt16LE(v: Int) {
                out.write(v and 0xFF)
                out.write((v ushr 8) and 0xFF)
            }
            fun writeUInt32LE(v: Int) {
                out.write(v and 0xFF)
                out.write((v ushr 8) and 0xFF)
                out.write((v ushr 16) and 0xFF)
                out.write((v ushr 24) and 0xFF)
            }

            writeAscii("RIFF")
            writeUInt32LE(riffChunkSize)
            writeAscii("WAVE")

            writeAscii("fmt ")
            writeUInt32LE(16)
            writeUInt16LE(WAV_FORMAT_PCM)
            writeUInt16LE(channelCount)
            writeUInt32LE(sampleRateHz)
            writeUInt32LE(byteRate)
            writeUInt16LE(blockAlign)
            writeUInt16LE(bitsPerSample)

            if (extraJunkBytes > 0) {
                writeAscii("JUNK")
                writeUInt32LE(extraJunkBytes)
                repeat(extraJunkBytes) { out.write(0) }
                if ((extraJunkBytes and 1) != 0) out.write(0)
            }

            writeAscii("data")
            writeUInt32LE(dataSize)
            for (s in samples) {
                val iv = s.toInt()
                out.write(iv and 0xFF)
                out.write((iv ushr 8) and 0xFF)
            }

            return out.toByteArray()
        }
    }
}
