package com.example.santuracademy.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Low-level hardware session abstraction around Android's AudioRecord.
 * Enables deterministic JVM unit testing of initialization, read errors, cancellation,
 * and guaranteed resource release without requiring a physical microphone.
 */
data class NegotiatedAudioConfig(
    val sampleRateHz: Int,
    val channelCount: Int,
    val sampleFormat: AudioSampleFormat,
    val minBufferSizeBytes: Int,
    val allocatedBufferSizeBytes: Int,
    val frameSampleCount: Int
)

interface AudioRecordSession {
    val config: NegotiatedAudioConfig
    fun startRecording()
    fun read(destination: ShortArray, offsetInShorts: Int, sizeInShorts: Int): Int
    fun stopAndRelease()
    val isReleased: Boolean
}

interface AudioRecordBackend {
    fun isMicrophoneHardwareAvailable(): Boolean
    fun hasRecordAudioPermission(): Boolean
    fun negotiateConfiguration(preferredSampleRates: List<Int>): NegotiatedAudioConfig?
    fun openSession(config: NegotiatedAudioConfig): AudioRecordSession
}

/**
 * Production Android backend backed by native android.media.AudioRecord.
 * Configures mono 16-bit PCM input, verifies initialization state, and enforces idempotent release.
 */
class AndroidAudioRecordBackend(
    private val context: Context,
    private val targetFrameSamples: Int = DEFAULT_FRAME_SAMPLES
) : AudioRecordBackend {

    override fun isMicrophoneHardwareAvailable(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }

    override fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun negotiateConfiguration(preferredSampleRates: List<Int>): NegotiatedAudioConfig? {
        for (rate in preferredSampleRates) {
            val minBufferBytes = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufferBytes != AudioRecord.ERROR &&
                minBufferBytes != AudioRecord.ERROR_BAD_VALUE &&
                minBufferBytes > 0
            ) {
                val desiredFrameBytes = targetFrameSamples * BYTES_PER_PCM16_SAMPLE
                val allocatedBytes = max(minBufferBytes * 2, desiredFrameBytes * 2)
                return NegotiatedAudioConfig(
                    sampleRateHz = rate,
                    channelCount = 1,
                    sampleFormat = AudioSampleFormat.PCM_16BIT,
                    minBufferSizeBytes = minBufferBytes,
                    allocatedBufferSizeBytes = allocatedBytes,
                    frameSampleCount = targetFrameSamples
                )
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    override fun openSession(config: NegotiatedAudioConfig): AudioRecordSession {
        if (!hasRecordAudioPermission()) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.PERMISSION_DENIED,
                messageFa = "مجوز دسترسی به میکروفون صادر نشده است."
            )
        }

        val audioRecord = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                config.sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                config.allocatedBufferSizeBytes
            )
        } catch (se: SecurityException) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.PERMISSION_DENIED,
                messageFa = "سیستم اندروید اجازه دسترسی به میکروفون را رد کرد.",
                cause = se
            )
        } catch (e: IllegalArgumentException) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                messageFa = "پیکربندی AudioRecord توسط دستگاه پشتیبانی نشد.",
                cause = e
            )
        }

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { audioRecord.release() }
            throw AudioCaptureException(
                errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                messageFa = "مقداردهی اولیه میکروفون (AudioRecord) با خطا مواجه شد."
            )
        }

        return NativeAudioRecordSession(audioRecord, config)
    }

    private class NativeAudioRecordSession(
        private val audioRecord: AudioRecord,
        override val config: NegotiatedAudioConfig
    ) : AudioRecordSession {

        private val released = AtomicBoolean(false)
        private val started = AtomicBoolean(false)

        override val isReleased: Boolean
            get() = released.get()

        override fun startRecording() {
            if (released.get()) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.RECORDING_START_FAILED,
                    messageFa = "منبع میکروفون قبلاً آزاد شده است."
                )
            }
            try {
                audioRecord.startRecording()
                if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw AudioCaptureException(
                        errorCode = AudioErrorCode.RECORDING_START_FAILED,
                        messageFa = "ضبط صدا از میکروفون آغاز نشد."
                    )
                }
                started.set(true)
            } catch (e: IllegalStateException) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.RECORDING_START_FAILED,
                    messageFa = "شروع ضبط صدا با خطای وضعیت AudioRecord مواجه شد.",
                    cause = e
                )
            }
        }

        override fun read(destination: ShortArray, offsetInShorts: Int, sizeInShorts: Int): Int {
            if (released.get()) return AudioRecord.ERROR_INVALID_OPERATION
            return audioRecord.read(destination, offsetInShorts, sizeInShorts)
        }

        override fun stopAndRelease() {
            if (!released.compareAndSet(false, true)) return
            if (started.compareAndSet(true, false)) {
                runCatching {
                    if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        audioRecord.stop()
                    }
                }
            }
            runCatching { audioRecord.release() }
        }
    }

    companion object {
        const val DEFAULT_FRAME_SAMPLES = 2048
        const val BYTES_PER_PCM16_SAMPLE = 2
    }
}

/**
 * Production-oriented [AudioInputSource] producing immutable [AudioFrame] objects
 * over Kotlin Coroutines/Flow on an IO dispatcher.
 *
 * Guarantees:
 * - Single active session enforcement (prevents overlapping recordings).
 * - Safe buffer ownership: reuses one internal scratch buffer for reads, emits an exact-size copy
 *   owned exclusively by each [AudioFrame].
 * - Guaranteed stop + release in `finally` on normal stop, error, or coroutine cancellation.
 */
class AndroidAudioRecordInputSource(
    private val backend: AudioRecordBackend,
    private val captureDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val preferredSampleRates: List<Int> = DEFAULT_SAMPLE_RATES,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() },
    private val sessionIdFactory: () -> String = { "rec_${UUID.randomUUID()}" }
) : AudioInputSource {

    private val sessionMutex = Mutex()
    private val captureActive = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    private var activeSession: AudioRecordSession? = null

    override val descriptor: AudioInputDescriptor
        get() {
            val hwAvailable = backend.isMicrophoneHardwareAvailable()
            val negotiated = if (hwAvailable) {
                backend.negotiateConfiguration(preferredSampleRates)
            } else {
                null
            }
            return AudioInputDescriptor(
                sourceId = SOURCE_ID,
                displayNameFa = if (hwAvailable) {
                    "میکروفون داخلی دستگاه (PCM 16-bit مونو)"
                } else {
                    "میکروفون سخت‌افزاری یافت نشد"
                },
                inputType = if (hwAvailable) AudioInputType.DEVICE_MICROPHONE else AudioInputType.UNAVAILABLE,
                preferredSampleRateHz = negotiated?.sampleRateHz ?: preferredSampleRates.first(),
                channelCount = negotiated?.channelCount ?: 1,
                sampleFormat = AudioSampleFormat.PCM_16BIT,
                isHardwareAvailable = hwAvailable
            )
        }

    override fun isCaptureImplemented(): Boolean = true

    override fun openFrameStream(): Flow<AudioFrame> = flow {
        if (!captureActive.compareAndSet(false, true)) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.SESSION_ALREADY_ACTIVE,
                messageFa = "یک جلسه ضبط میکروفون هم‌اکنون فعال است."
            )
        }
        stopRequested.set(false)

        var session: AudioRecordSession? = null
        try {
            if (!backend.isMicrophoneHardwareAvailable()) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.NO_MICROPHONE_AVAILABLE,
                    messageFa = "میکروفون سخت‌افزاری روی این دستگاه در دسترس نیست.",
                    isRecoverable = false
                )
            }

            if (!backend.hasRecordAudioPermission()) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.PERMISSION_DENIED,
                    messageFa = "برای دریافت صدا، مجوز میکروفون لازم است."
                )
            }

            val config = backend.negotiateConfiguration(preferredSampleRates)
                ?: throw AudioCaptureException(
                    errorCode = AudioErrorCode.UNSUPPORTED_SAMPLE_RATE,
                    messageFa = "نرخ نمونه‌برداری سازگار برای میکروفون روی این دستگاه یافت نشد.",
                    isRecoverable = false
                )

            validateNegotiatedConfig(config)

            if (stopRequested.get() || !currentCoroutineContext().isActive) {
                return@flow
            }

            session = backend.openSession(config)
            val abortedBeforeStart = sessionMutex.withLock {
                if (stopRequested.get()) {
                    true
                } else {
                    activeSession = session
                    false
                }
            }
            if (abortedBeforeStart) {
                session.stopAndRelease()
                return@flow
            }

            session.startRecording()

            // Single internal scratch buffer owned exclusively by this capture loop
            val scratchBuffer = ShortArray(config.frameSampleCount)
            val sessionId = sessionIdFactory()
            var sequence = 0L

            while (currentCoroutineContext().isActive && !stopRequested.get()) {
                val readResult = session.read(scratchBuffer, 0, scratchBuffer.size)
                when {
                    readResult > 0 -> {
                        val stats = SignalDiagnosticsAnalyzer.computeSampleStats(
                            samples = scratchBuffer,
                            sampleCount = readResult
                        )
                        // Exact-size copy ensures immutable ownership for downstream consumers
                        val frameSamples = scratchBuffer.copyOf(readResult)
                        emit(
                            AudioFrame(
                                sequenceNumber = sequence++,
                                timestampMs = timeProviderMs(),
                                sampleRateHz = config.sampleRateHz,
                                pcmSamples = frameSamples,
                                rmsAmplitude = stats.rmsAmplitude,
                                peakAmplitude = stats.peakAmplitude,
                                channelCount = config.channelCount,
                                sampleFormat = config.sampleFormat,
                                sampleCount = readResult,
                                sessionId = sessionId
                            )
                        )
                    }
                    readResult == 0 -> {
                        // Empty non-error read; continue checking cancellation
                    }
                    else -> {
                        if (stopRequested.get() || !currentCoroutineContext().isActive) {
                            break
                        }
                        throw AudioCaptureException(
                            errorCode = AudioErrorCode.RECORDING_READ_FAILED,
                            messageFa = "خواندن داده‌های صوتی از میکروفون با خطا (کد $readResult) متوقف شد."
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            stopRequested.set(true)
            session?.stopAndRelease()
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    if (activeSession === session) {
                        activeSession = null
                    }
                }
                captureActive.set(false)
            }
        }
    }.flowOn(captureDispatcher)

    override suspend fun stop() {
        stopRequested.set(true)
        sessionMutex.withLock {
            activeSession?.stopAndRelease()
            activeSession = null
        }
    }

    private fun validateNegotiatedConfig(config: NegotiatedAudioConfig) {
        if (config.sampleRateHz !in MIN_VALID_SAMPLE_RATE_HZ..MAX_VALID_SAMPLE_RATE_HZ) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.UNSUPPORTED_SAMPLE_RATE,
                messageFa = "نرخ نمونه‌برداری انتخاب‌شده (${config.sampleRateHz} هرتز) پشتیبانی نمی‌شود.",
                isRecoverable = false
            )
        }
        if (config.channelCount != 1) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.UNSUPPORTED_CHANNEL_CONFIG,
                messageFa = "پیکربندی کانال ورودی (${config.channelCount} کانال) پشتیبانی نمی‌شود؛ ورودی مونو (۱ کانال) الزامی است.",
                isRecoverable = false
            )
        }
        if (config.sampleFormat != AudioSampleFormat.PCM_16BIT) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.UNSUPPORTED_AUDIO_FORMAT,
                messageFa = "فرمت نمونه صوتی انتخاب‌شده پشتیبانی نمی‌شود؛ PCM 16-bit الزامی است.",
                isRecoverable = false
            )
        }
        if (config.frameSampleCount <= 0 || config.allocatedBufferSizeBytes <= 0) {
            throw AudioCaptureException(
                errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                messageFa = "اندازه بافر صوتی برای شروع دریافت نامعتبر است.",
                isRecoverable = false
            )
        }
    }

    companion object {
        const val SOURCE_ID = "android_audiorecord_mono_pcm16"
        const val MIN_VALID_SAMPLE_RATE_HZ = 8000
        const val MAX_VALID_SAMPLE_RATE_HZ = 192000
        val DEFAULT_SAMPLE_RATES = listOf(44100, 48000, 22050, 16000)
    }
}
