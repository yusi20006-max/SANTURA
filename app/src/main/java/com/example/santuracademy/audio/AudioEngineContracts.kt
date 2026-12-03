package com.example.santuracademy.audio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Audio Engine Contracts (Phase 1 + Phase 2-A + Phase 2-B + Phase 2-C).
 * Strictly independent of instrument profiles, note mappings, tuning tables, and lesson content.
 * Phase 2-B adds instrument-independent fundamental frequency estimation in Hz;
 * Phase 2-C adds instrument-independent onset detection, event segmentation, and temporal frequency tracking.
 * Santur musical note mapping, Mizrab recognition, and performance scoring remain deferred (PENDING_EXPERT_VALIDATION).
 */

enum class AudioInputType {
    DEVICE_MICROPHONE,
    EXTERNAL_USB_MIC,
    UNAVAILABLE
}

enum class AudioSampleFormat(val bitDepth: Int) {
    PCM_16BIT(bitDepth = 16)
}

enum class MicrophonePermissionState {
    NOT_REQUESTED,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED
}

enum class AudioErrorCode {
    PERMISSION_DENIED,
    PERMISSION_PERMANENTLY_DENIED,
    NO_MICROPHONE_AVAILABLE,
    UNSUPPORTED_SAMPLE_RATE,
    UNSUPPORTED_CHANNEL_CONFIG,
    UNSUPPORTED_AUDIO_FORMAT,
    AUDIO_RECORD_INIT_FAILED,
    RECORDING_START_FAILED,
    RECORDING_READ_FAILED,
    SESSION_ALREADY_ACTIVE,
    LIFECYCLE_INTERRUPTED
}

class AudioCaptureException(
    val errorCode: AudioErrorCode,
    val messageFa: String,
    val isRecoverable: Boolean = true,
    cause: Throwable? = null
) : Exception(messageFa, cause)

data class AudioInputDescriptor(
    val sourceId: String,
    val displayNameFa: String,
    val inputType: AudioInputType,
    val preferredSampleRateHz: Int = 44100,
    val channelCount: Int = 1,
    val sampleFormat: AudioSampleFormat = AudioSampleFormat.PCM_16BIT,
    val isHardwareAvailable: Boolean = true
)

interface AudioInputSource {
    val descriptor: AudioInputDescriptor
    fun isCaptureImplemented(): Boolean
    fun openFrameStream(): Flow<AudioFrame>
    suspend fun stop()
}

sealed interface RecordingState {
    data object Idle : RecordingState
    data class PermissionRequired(val permanentlyDenied: Boolean = false) : RecordingState
    data object Preparing : RecordingState
    data class Capturing(
        val activeSourceId: String,
        val startedAtMs: Long,
        val sessionId: String = "",
        val sampleRateHz: Int = 44100,
        val channelCount: Int = 1,
        val sampleFormat: AudioSampleFormat = AudioSampleFormat.PCM_16BIT
    ) : RecordingState
    data class Stopped(
        val reasonFa: String,
        val wasLifecycleInterrupted: Boolean = false
    ) : RecordingState
    data class PlaceholderNotImplemented(val reasonFa: String) : RecordingState
    data class Error(
        val messageFa: String,
        val errorCode: AudioErrorCode = AudioErrorCode.RECORDING_READ_FAILED,
        val isRecoverable: Boolean = true
    ) : RecordingState
}

/**
 * Immutable audio frame delivered to downstream signal diagnostics and future DSP stages.
 *
 * Buffer ownership contract:
 * - Each emitted [AudioFrame] owns its own [pcmSamples] snapshot containing exactly [sampleCount]
 *   valid PCM samples. The capture source may reuse an internal read buffer across reads, but MUST
 *   copy valid samples into a dedicated array before emitting an [AudioFrame], ensuring consumers
 *   never observe torn or overwritten buffers.
 */
data class AudioFrame(
    val sequenceNumber: Long,
    val timestampMs: Long,
    val sampleRateHz: Int,
    val pcmSamples: ShortArray,
    val rmsAmplitude: Float,
    val peakAmplitude: Float,
    val channelCount: Int = 1,
    val sampleFormat: AudioSampleFormat = AudioSampleFormat.PCM_16BIT,
    val sampleCount: Int = pcmSamples.size,
    val sessionId: String = "default_session"
) {
    init {
        require(sequenceNumber >= 0L) { "sequenceNumber must be non-negative" }
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(channelCount > 0) { "channelCount must be positive" }
        require(sampleCount > 0 && sampleCount <= pcmSamples.size) {
            "sampleCount ($sampleCount) must be in 1..${pcmSamples.size}"
        }
        require(sessionId.isNotBlank()) { "sessionId must not be blank" }
        require(rmsAmplitude in 0f..1f && !rmsAmplitude.isNaN()) {
            "rmsAmplitude must be within [0, 1]"
        }
        require(peakAmplitude in 0f..1f && !peakAmplitude.isNaN()) {
            "peakAmplitude must be within [0, 1]"
        }
    }

    val bitDepth: Int
        get() = sampleFormat.bitDepth

    val durationMs: Double
        get() = (sampleCount.toDouble() / channelCount.toDouble()) * 1000.0 / sampleRateHz.toDouble()

    /**
     * Returns a defensive copy when a consumer needs an isolated mutable array.
     */
    fun copySamples(): ShortArray = pcmSamples.copyOf(sampleCount)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioFrame) return false
        return sequenceNumber == other.sequenceNumber &&
            timestampMs == other.timestampMs &&
            sampleRateHz == other.sampleRateHz &&
            channelCount == other.channelCount &&
            sampleFormat == other.sampleFormat &&
            sampleCount == other.sampleCount &&
            sessionId == other.sessionId &&
            pcmSamples.contentEquals(other.pcmSamples) &&
            rmsAmplitude == other.rmsAmplitude &&
            peakAmplitude == other.peakAmplitude
    }

    override fun hashCode(): Int {
        var result = sequenceNumber.hashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + channelCount
        result = 31 * result + sampleFormat.hashCode()
        result = 31 * result + sampleCount
        result = 31 * result + sessionId.hashCode()
        result = 31 * result + pcmSamples.contentHashCode()
        result = 31 * result + rmsAmplitude.hashCode()
        result = 31 * result + peakAmplitude.hashCode()
        return result
    }
}

enum class SignalActivityState {
    INACTIVE,
    SILENCE,
    LOW_INPUT,
    NORMAL_INPUT,
    HIGH_NOISE,
    CLIPPING
}

enum class SignalQuality {
    NO_SIGNAL_PHASE_1,
    INACTIVE,
    SILENCE,
    TOO_QUIET,
    OPTIMAL,
    HIGH_NOISE,
    CLIPPING
}

enum class CalibrationStatus {
    NOT_STARTED,
    CALIBRATING,
    READY,
    NEEDS_ADJUSTMENT
}

/**
 * Digital signal diagnostics computed strictly from captured PCM samples.
 * All decibel values are digital full-scale (dBFS, 0 dBFS = maximum PCM16 amplitude),
 * NOT calibrated physical sound pressure levels (dB SPL).
 */
data class SignalDiagnostics(
    val rmsDb: Float?,
    val peakDb: Float?,
    val clippingDetected: Boolean,
    val noiseFloorEstimateDb: Float?,
    val signalQuality: SignalQuality,
    val statusNoteFa: String,
    val rmsAmplitude: Float = 0f,
    val peakAmplitude: Float = 0f,
    val clippedSampleCount: Int = 0,
    val consecutiveSilentFrames: Int = 0,
    val unexpectedSilenceDetected: Boolean = false,
    val highNoiseDetected: Boolean = false,
    val activityState: SignalActivityState = SignalActivityState.INACTIVE,
    val isInputUsable: Boolean = false,
    val usableFrameCount: Int = 0,
    val totalAnalyzedFrames: Int = 0,
    val calibrationStatus: CalibrationStatus = CalibrationStatus.NOT_STARTED,
    val placementGuidanceFa: String = "گوشی را در فاصله ۴۰ تا ۵۰ سانتی‌متری سنتور و روی سطح ثابت قرار دهید.",
    val measurementScaleNoteFa: String = "مقیاس اندازه‌گیری: سطح سیگنال دیجیتال (dBFS) — این مقدار فشار صوتی کالیبره‌شده (dB SPL) نیست.",
    val nearClippingDetected: Boolean = false,
    val estimatedSnrDb: Float? = null
)

sealed interface PitchDetectionResult {
    data class Estimated(
        val frequencyHz: Double,
        val confidence: Float,
        val timestampMs: Long
    ) : PitchDetectionResult

    data object NoPitchDetected : PitchDetectionResult

    data class NotImplementedPhase1(val messageFa: String) : PitchDetectionResult
}

interface PitchDetector {
    val detectorId: String
    val isImplemented: Boolean
    fun analyzeFrame(frame: AudioFrame): PitchDetectionResult
}

class Phase1DeferredPitchDetector : PitchDetector {
    override val detectorId: String = "deferred_pitch_detector"
    override val isImplemented: Boolean = false

    override fun analyzeFrame(frame: AudioFrame): PitchDetectionResult {
        return PitchDetectionResult.NotImplementedPhase1(
            messageFa = "تشخیص فرکانس و نت سنتور در فاز ۲-الف پیاده‌سازی نشده است و به فازهای بعدی موکول شده است."
        )
    }
}

data class AudioEngineCapabilityReport(
    val microphoneContractDefined: Boolean,
    val liveCaptureImplemented: Boolean,
    val signalDiagnosticsImplemented: Boolean = false,
    val frequencyAnalysisImplemented: Boolean = false,
    val onsetAndEventTrackingImplemented: Boolean = false,
    val pitchDetectionImplemented: Boolean,
    val summaryFa: String
)

interface AudioEngine {
    val recordingState: StateFlow<RecordingState>
    val signalDiagnostics: StateFlow<SignalDiagnostics>
    val frequencyAnalysis: StateFlow<FrequencyAnalysisResult>
    val eventEngineState: StateFlow<AudioEventEngineState>
    val permissionState: StateFlow<MicrophonePermissionState>
    val audioFrames: Flow<AudioFrame>
    val pitchDetector: PitchDetector

    fun getAvailableInputSources(): List<AudioInputDescriptor>
    fun getCapabilityReport(): AudioEngineCapabilityReport
    fun updatePermissionGranted(granted: Boolean)
    fun updatePermissionState(state: MicrophonePermissionState)
    suspend fun requestStartCapture(): RecordingState
    suspend fun stopCapture(lifecycleInterrupted: Boolean = false)
    fun resetDiagnostics()
}

/**
 * Retained Phase 1 stub implementation for backward compatibility and lightweight tests.
 */
class Phase1AudioEngine(
    override val pitchDetector: PitchDetector = Phase1DeferredPitchDetector()
) : AudioEngine {

    private var hasRecordPermission: Boolean = false

    private val _permissionState = MutableStateFlow(MicrophonePermissionState.NOT_REQUESTED)
    override val permissionState: StateFlow<MicrophonePermissionState> = _permissionState.asStateFlow()

    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    override val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _signalDiagnostics = MutableStateFlow(
        SignalDiagnostics(
            rmsDb = null,
            peakDb = null,
            clippingDetected = false,
            noiseFloorEstimateDb = null,
            signalQuality = SignalQuality.NO_SIGNAL_PHASE_1,
            statusNoteFa = "پایش زنده سیگنال و تشخیص نت در این موتور نمونه فعال نیست."
        )
    )
    override val signalDiagnostics: StateFlow<SignalDiagnostics> = _signalDiagnostics.asStateFlow()

    private val _frequencyAnalysis = MutableStateFlow(
        FrequencyAnalysisResult.inactive(
            analyzerId = "phase1_stub_inactive",
            messageFa = "تحلیل فرکانس در موتور نمونه غیرفعال است."
        )
    )
    override val frequencyAnalysis: StateFlow<FrequencyAnalysisResult> = _frequencyAnalysis.asStateFlow()

    private val _eventEngineState = MutableStateFlow(
        AudioEventEngineState.inactive(
            messageFa = "تشخیص رویداد صوتی و ردیابی زمانی در موتور نمونه غیرفعال است."
        )
    )
    override val eventEngineState: StateFlow<AudioEventEngineState> = _eventEngineState.asStateFlow()

    private val _audioFrames = MutableSharedFlow<AudioFrame>(extraBufferCapacity = 1)
    override val audioFrames: Flow<AudioFrame> = _audioFrames.asSharedFlow()

    override fun getAvailableInputSources(): List<AudioInputDescriptor> = listOf(
        AudioInputDescriptor(
            sourceId = "android_default_mic",
            displayNameFa = "میکروفون داخلی گوشی",
            inputType = AudioInputType.DEVICE_MICROPHONE,
            preferredSampleRateHz = 44100,
            channelCount = 1,
            isHardwareAvailable = true
        )
    )

    override fun getCapabilityReport(): AudioEngineCapabilityReport = AudioEngineCapabilityReport(
        microphoneContractDefined = true,
        liveCaptureImplemented = false,
        signalDiagnosticsImplemented = false,
        frequencyAnalysisImplemented = false,
        onsetAndEventTrackingImplemented = false,
        pitchDetectionImplemented = pitchDetector.isImplemented,
        summaryFa = "قراردادهای ورودی صدا تعریف شده‌اند."
    )

    override fun updatePermissionGranted(granted: Boolean) {
        updatePermissionState(
            if (granted) MicrophonePermissionState.GRANTED else MicrophonePermissionState.DENIED
        )
    }

    override fun updatePermissionState(state: MicrophonePermissionState) {
        _permissionState.value = state
        hasRecordPermission = state == MicrophonePermissionState.GRANTED
        _recordingState.value = when (state) {
            MicrophonePermissionState.GRANTED -> RecordingState.Idle
            MicrophonePermissionState.PERMANENTLY_DENIED -> RecordingState.PermissionRequired(permanentlyDenied = true)
            MicrophonePermissionState.DENIED -> RecordingState.PermissionRequired(permanentlyDenied = false)
            MicrophonePermissionState.NOT_REQUESTED -> RecordingState.Idle
        }
    }

    override suspend fun requestStartCapture(): RecordingState {
        val next = if (!hasRecordPermission) {
            RecordingState.PermissionRequired(
                permanentlyDenied = _permissionState.value == MicrophonePermissionState.PERMANENTLY_DENIED
            )
        } else {
            RecordingState.PlaceholderNotImplemented(
                reasonFa = "ضبط زنده در این نسخه نمونه غیرفعال است."
            )
        }
        _recordingState.value = next
        return next
    }

    override suspend fun stopCapture(lifecycleInterrupted: Boolean) {
        _recordingState.value = if (hasRecordPermission) {
            RecordingState.Idle
        } else {
            RecordingState.PermissionRequired(
                permanentlyDenied = _permissionState.value == MicrophonePermissionState.PERMANENTLY_DENIED
            )
        }
    }

    override fun resetDiagnostics() {
        // No-op in stub
    }
}
