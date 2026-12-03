package com.example.santuracademy.audio

/**
 * Phase 2-C Contracts: Onset Detection, Audio Event Segmentation & Temporal Frequency Tracking.
 *
 * Strictly instrument-independent, pure Kotlin, and UI-independent:
 * - Operates exclusively on PCM measurements, timestamps (ms), energy envelopes, spectral flux,
 *   and Hz frequency estimates from Phase 2-B [FrequencyAnalysisResult].
 * - Contains ZERO musical note names, Santur string mappings, tuning detection, Dastgah logic,
 *   Mizrab right/left classification, or rhythm scoring (PENDING_EXPERT_VALIDATION).
 */

// ---------------------------------------------------------------------------
// A. Onset Detection Contracts
// ---------------------------------------------------------------------------

enum class OnsetDetectionStatus {
    INACTIVE,
    NO_ONSET,
    ONSET_DETECTED,
    REJECTED_SPIKE,
    REJECTED_NOISE,
    UNRELIABLE_CLIPPING,
    INVALID_INPUT
}

enum class OnsetType {
    NONE,
    INITIAL_ATTACK,
    RE_ATTACK
}

/**
 * Configurable parameters for [HybridSpectralEnergyOnsetDetector].
 *
 * All thresholds are relative to an adaptive noise floor or normalized energy/spectral changes
 * rather than fixed single-amplitude constants.
 */
data class OnsetDetectorConfig(
    val minSupportedSampleRateHz: Int = 8000,
    val maxSupportedSampleRateHz: Int = 192000,
    val minSampleCount: Int = 64,
    val floorDbMin: Float = -96.0f,
    val initialNoiseFloorDbfs: Float = -65.0f,
    val absoluteSilenceFloorDbfs: Float = -56.0f,
    /** dB above adaptive noise floor required to enter active signal / trigger initial attack. */
    val onsetAboveFloorDb: Float = 10.0f,
    /** dB above adaptive noise floor below which signal exits active state (hysteresis < onsetAboveFloorDb). */
    val releaseAboveFloorDb: Float = 5.0f,
    /** Minimum refractory interval between consecutive detected onsets in milliseconds. */
    val minInterOnsetIntervalMs: Double = 80.0,
    /** Single-frame or post-decay energy rise (dB) needed for a re-attack during active resonance. */
    val reOnsetEnergyJumpDb: Float = 5.5f,
    /** Minimum energy drop below prior peak (dB) to recognize decay before a gentler re-attack. */
    val minDecayBeforeReOnsetDb: Float = 4.5f,
    /** Relative positive log-spectral flux surge needed for a spectral re-attack (e.g., sudden pitch change). */
    val reOnsetSpectralFluxRatio: Float = 0.45f,
    /** Minimum normalized positive spectral flux magnitude to avoid triggering on numerical floor noise. */
    val minReOnsetSpectralFlux: Float = 0.025f,
    /** Crest factor (peak / RMS) above which a frame is classified as an isolated impulsive noise spike. */
    val maxImpulseCrestFactor: Float = 10.0f,
    /** Hann-windowed spectral flatness above which broadband white noise is rejected. */
    val maxNoiseSpectralFlatness: Float = 0.42f,
    /** Raw PCM-16 clipping sample threshold (~99% full scale). */
    val clippingPcm16Threshold: Int = 32440,
    /** Clipped sample ratio above which the frame is marked severely clipped / unreliable. */
    val severeClippingRatio: Float = 0.15f
) {
    init {
        require(minSupportedSampleRateHz > 0 && maxSupportedSampleRateHz >= minSupportedSampleRateHz)
        require(minSampleCount >= 32)
        require(onsetAboveFloorDb > releaseAboveFloorDb && releaseAboveFloorDb >= 1.0f) {
            "Hysteresis requires onsetAboveFloorDb > releaseAboveFloorDb >= 1.0 dB"
        }
        require(minInterOnsetIntervalMs >= 0.0)
        require(reOnsetEnergyJumpDb > 0f)
        require(maxImpulseCrestFactor > 2.0f)
        require(maxNoiseSpectralFlatness in 0.1f..0.95f)
        require(severeClippingRatio in 0.01f..1f)
    }
}

data class OnsetDetectionResult(
    val isOnset: Boolean,
    val onsetType: OnsetType,
    val status: OnsetDetectionStatus,
    val onsetTimestampMs: Long?,
    val subFrameOffsetMs: Double,
    val frameTimestampMs: Long,
    val frameDurationMs: Double,
    val rmsAmplitude: Float,
    val peakAmplitude: Float,
    val rmsDbfs: Float,
    val adaptiveNoiseFloorDbfs: Float,
    val energyDeltaDb: Float,
    val positiveSpectralFlux: Float,
    val spectralFluxRatio: Float,
    val spectralFlatness: Float,
    val crestFactor: Float,
    val onsetStrength: Float,
    val isSignalActive: Boolean,
    val clippingDetected: Boolean,
    val clippedSampleRatio: Float,
    val isReliable: Boolean,
    val processingDurationMicros: Long,
    val diagnosticMessageFa: String
) {
    init {
        require(onsetStrength in 0f..1f && !onsetStrength.isNaN())
        require(rmsAmplitude in 0f..1f && !rmsAmplitude.isNaN())
        require(peakAmplitude in 0f..1f && !peakAmplitude.isNaN())
        if (isOnset) {
            require(onsetTimestampMs != null) { "onsetTimestampMs must be present when isOnset is true" }
        }
    }

    companion object {
        fun inactive(): OnsetDetectionResult = OnsetDetectionResult(
            isOnset = false,
            onsetType = OnsetType.NONE,
            status = OnsetDetectionStatus.INACTIVE,
            onsetTimestampMs = null,
            subFrameOffsetMs = 0.0,
            frameTimestampMs = 0L,
            frameDurationMs = 0.0,
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            rmsDbfs = -96f,
            adaptiveNoiseFloorDbfs = -65f,
            energyDeltaDb = 0f,
            positiveSpectralFlux = 0f,
            spectralFluxRatio = 0f,
            spectralFlatness = 0f,
            crestFactor = 0f,
            onsetStrength = 0f,
            isSignalActive = false,
            clippingDetected = false,
            clippedSampleRatio = 0f,
            isReliable = false,
            processingDurationMicros = 0L,
            diagnosticMessageFa = "تشخیص شروع رویداد صوتی غیرفعال است."
        )
    }
}

interface OnsetDetector {
    val detectorId: String
    val config: OnsetDetectorConfig

    fun processFrame(frame: AudioFrame): OnsetDetectionResult

    fun processSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long,
        sampleCount: Int = samples.size,
        channelCount: Int = 1
    ): OnsetDetectionResult

    fun reset()
}

// ---------------------------------------------------------------------------
// B. Temporal Frequency Tracking Contracts
// ---------------------------------------------------------------------------

enum class FrequencyTrackingState {
    IDLE,
    STABLE,
    CHANGING,
    MISSING_OBSERVATION,
    UNRELIABLE
}

/**
 * Configurable parameters for [AdaptiveTemporalFrequencyTracker].
 */
data class TemporalTrackerConfig(
    /** Sliding median window length (odd integer >= 3) for frame-to-frame jitter reduction. */
    val medianWindowSize: Int = 3,
    /** Minimum Phase 2-B confidence required to accept an observation into the tracker. */
    val minObservationConfidence: Float = 0.72f,
    /** Base exponential smoothing factor in steady state (lower = smoother, higher = faster). */
    val baseSmoothingAlpha: Double = 0.35,
    /** Elevated smoothing factor when consistent frequency change (glide/trend) is detected. */
    val changingSmoothingAlpha: Double = 0.70,
    /** Relative jump threshold (fraction of tracked Hz) separating normal jitter from jump/outlier candidate. */
    val jumpThresholdRatio: Double = 0.06,
    /** Relative agreement tolerance between two consecutive candidate frames to confirm a real jump. */
    val jumpConfirmationToleranceRatio: Double = 0.035,
    /** Maximum relative spread across recent observations to classify the frequency as STABLE. */
    val stableSpreadRatio: Double = 0.015,
    /** Relative drift across recent window above which the state is classified as CHANGING. */
    val changingDriftRatio: Double = 0.012,
    /** Consecutive missing/unreliable frames allowed while holding previous estimate with decayed confidence. */
    val maxMissingFramesHold: Int = 2,
    /** Confidence multiplier applied per consecutive missing frame while holding. */
    val missingConfidenceDecay: Float = 0.75f,
    /** Maximum bounded observation history retained per active event. */
    val maxHistorySize: Int = 128
) {
    init {
        require(medianWindowSize >= 3 && medianWindowSize % 2 == 1) {
            "medianWindowSize must be an odd integer >= 3"
        }
        require(minObservationConfidence in 0f..1f)
        require(baseSmoothingAlpha in 0.05..1.0 && changingSmoothingAlpha in baseSmoothingAlpha..1.0)
        require(jumpThresholdRatio in 0.01..0.5)
        require(maxMissingFramesHold >= 0)
        require(maxHistorySize >= 8)
    }
}

data class FrequencyObservation(
    val timestampMs: Long,
    val rawFrequencyHz: Double,
    val trackedFrequencyHz: Double,
    val confidence: Float
)

data class TemporalFrequencySnapshot(
    val trackedFrequencyHz: Double?,
    val rawFrequencyHz: Double?,
    val stableFrequencyHz: Double?,
    val trackingConfidence: Float,
    val stabilityScore: Float,
    val state: FrequencyTrackingState,
    val jumpDetected: Boolean,
    val outlierRejected: Boolean,
    val validObservationCount: Int,
    val missingObservationCount: Int,
    val rejectedObservationCount: Int,
    val lastValidTimestampMs: Long?,
    val diagnosticMessageFa: String
) {
    init {
        require(trackingConfidence in 0f..1f && !trackingConfidence.isNaN())
        require(stabilityScore in 0f..1f && !stabilityScore.isNaN())
        if (state == FrequencyTrackingState.IDLE || state == FrequencyTrackingState.UNRELIABLE) {
            require(trackedFrequencyHz == null) {
                "trackedFrequencyHz must be null when tracking state is $state"
            }
        }
    }

    companion object {
        fun idle(): TemporalFrequencySnapshot = TemporalFrequencySnapshot(
            trackedFrequencyHz = null,
            rawFrequencyHz = null,
            stableFrequencyHz = null,
            trackingConfidence = 0f,
            stabilityScore = 0f,
            state = FrequencyTrackingState.IDLE,
            jumpDetected = false,
            outlierRejected = false,
            validObservationCount = 0,
            missingObservationCount = 0,
            rejectedObservationCount = 0,
            lastValidTimestampMs = null,
            diagnosticMessageFa = "ردیابی زمانی فرکانس غیرفعال است."
        )
    }
}

interface TemporalFrequencyTracker {
    val trackerId: String
    val config: TemporalTrackerConfig

    fun update(result: FrequencyAnalysisResult): TemporalFrequencySnapshot
    fun getObservationsSnapshot(): List<FrequencyObservation>
    fun currentSnapshot(): TemporalFrequencySnapshot
    fun reset()
}

// ---------------------------------------------------------------------------
// C. Audio Event Segmentation & Unified Event Contracts
// ---------------------------------------------------------------------------

enum class EventLifecycleState {
    IDLE,
    ATTACK,
    DECAY,
    SUSTAIN,
    RELEASE,
    COMPLETED,
    INVALID
}

enum class EventCompletionReason {
    IN_PROGRESS,
    SILENCE_GAP_REACHED,
    SUPERSEDED_BY_NEW_ONSET,
    STREAM_STOPPED,
    INVALID_SIGNAL
}

enum class EventDiagnosticCode {
    NONE,
    BELOW_MIN_DURATION,
    SEVERE_CLIPPING,
    INVALID_AUDIO_INPUT,
    NO_RELIABLE_FREQUENCY_IN_EVENT,
    SHORT_INTERRUPTION_BRIDGED,
    OVERLAPPING_RE_ATTACK
}

data class EventReliability(
    val isReliable: Boolean,
    val reliabilityScore: Float,
    val clippingDetected: Boolean,
    val clippedFrameCount: Int,
    val totalFrameCount: Int,
    val validFrequencyFrameCount: Int
) {
    init {
        require(reliabilityScore in 0f..1f && !reliabilityScore.isNaN())
    }
}

/**
 * Immutable unified Phase 2-C Audio Event model.
 * Exposes purely physical/temporal audio metrics and Hz observations — zero musical note claims.
 */
data class AudioEvent(
    val eventId: String,
    val startTimestampMs: Long,
    val endTimestampMs: Long?,
    val durationMs: Double,
    val attackTimestampMs: Long,
    val attackDurationMs: Double,
    val peakAmplitude: Float,
    val peakRmsAmplitude: Float,
    val rmsEnvelopeSummary: List<Float>,
    val decayRateDbPerSec: Float?,
    val sustainedDurationMs: Double,
    val releaseTimestampMs: Long?,
    val lifecycleState: EventLifecycleState,
    val completionReason: EventCompletionReason,
    val frequencyObservations: List<FrequencyObservation>,
    val currentFrequencyHz: Double?,
    val stableFrequencyHz: Double?,
    val frequencyTrackingState: FrequencyTrackingState,
    val trackingConfidence: Float,
    val frequencyStabilityScore: Float,
    val reliability: EventReliability,
    val diagnosticCodes: Set<EventDiagnosticCode>
) {
    init {
        require(eventId.isNotBlank())
        require(durationMs >= 0.0)
        require(trackingConfidence in 0f..1f && !trackingConfidence.isNaN())
        require(frequencyStabilityScore in 0f..1f && !frequencyStabilityScore.isNaN())
        if (lifecycleState == EventLifecycleState.INVALID) {
            require(!reliability.isReliable) {
                "INVALID events must have reliability.isReliable == false"
            }
        }
    }

    val isCompleted: Boolean
        get() = lifecycleState == EventLifecycleState.COMPLETED

    val isValid: Boolean
        get() = lifecycleState != EventLifecycleState.INVALID && reliability.isReliable
}

data class AudioEventSegmenterConfig(
    /** Minimum active duration (ms) for a segmented sound to qualify as a completed event. */
    val minEventDurationMs: Double = 40.0,
    /** Minimum continuous silence duration (ms) required before closing an active event. */
    val minSilenceGapMs: Double = 100.0,
    /** Maximum duration (ms) during which a rising envelope stays in ATTACK state. */
    val maxAttackDurationMs: Double = 160.0,
    /** Max frame-to-frame RMS change (dB) considered steady enough for SUSTAIN classification. */
    val sustainStabilityToleranceDb: Float = 1.4f,
    /** Consecutive steady frames required to enter SUSTAIN state. */
    val minFramesForSustain: Int = 2,
    /** Ratio of severely clipped frames at or above which an event is marked INVALID. */
    val maxAllowedClippedFrameRatio: Float = 0.45f,
    /** Bounded count of completed events retained in memory. */
    val maxRecentCompletedEvents: Int = 16,
    /** Bounded RMS envelope summary samples stored per event. */
    val maxEnvelopeSamplesPerEvent: Int = 64
) {
    init {
        require(minEventDurationMs >= 0.0)
        require(minSilenceGapMs >= 0.0)
        require(maxAttackDurationMs > 0.0)
        require(maxRecentCompletedEvents >= 1)
        require(maxEnvelopeSamplesPerEvent >= 8)
    }
}

data class EventSegmentationStep(
    val activeEvent: AudioEvent?,
    val newlyCompletedEvent: AudioEvent?,
    val recentCompletedEvents: List<AudioEvent>,
    val totalValidEventCount: Int,
    val totalInvalidEventCount: Int,
    val currentState: EventLifecycleState
)

interface AudioEventSegmenter {
    val segmenterId: String
    val config: AudioEventSegmenterConfig

    fun processFrame(
        onsetResult: OnsetDetectionResult,
        frequencyResult: FrequencyAnalysisResult?
    ): EventSegmentationStep

    fun flushActiveEvent(reason: EventCompletionReason = EventCompletionReason.STREAM_STOPPED): AudioEvent?
    fun reset()
}

/**
 * Unified immutable UI/engine snapshot published by [LiveAudioEngine] on each frame (Phase 2-C).
 */
data class AudioEventEngineState(
    val isActive: Boolean,
    val lifecycleState: EventLifecycleState,
    val latestOnset: OnsetDetectionResult,
    val activeEvent: AudioEvent?,
    val lastCompletedEvent: AudioEvent?,
    val recentCompletedEvents: List<AudioEvent>,
    val totalDetectedEvents: Int,
    val trackingSnapshot: TemporalFrequencySnapshot,
    val totalProcessingDurationMicros: Long,
    val statusMessageFa: String
) {
    val displayedEvent: AudioEvent?
        get() = activeEvent ?: lastCompletedEvent

    companion object {
        fun inactive(
            messageFa: String = "تشخیص رویداد صوتی و ردیابی زمانی غیرفعال است. برای شروع، تست میکروفون را فعال کنید."
        ): AudioEventEngineState = AudioEventEngineState(
            isActive = false,
            lifecycleState = EventLifecycleState.IDLE,
            latestOnset = OnsetDetectionResult.inactive(),
            activeEvent = null,
            lastCompletedEvent = null,
            recentCompletedEvents = emptyList(),
            totalDetectedEvents = 0,
            trackingSnapshot = TemporalFrequencySnapshot.idle(),
            totalProcessingDurationMicros = 0L,
            statusMessageFa = messageFa
        )
    }
}
