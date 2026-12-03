package com.example.santuracademy.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Phase 3-H Layer 3: Explicit frequency tracking states distinguishing stable pitch,
 * genuine pitch change, new sound onset, signal decay, sound end, noise, weak signal,
 * and unreliable/unknown measurements.
 */
enum class RecognitionTrackingState(val labelFa: String) {
    IDLE("در حال شنیدن"),
    ANALYZING("در حال تحلیل"),
    STABLE("فرکانس پایدار"),
    CHANGING("فرکانس در حال تغییر"),
    NEW_SOUND("شروع صدای جدید"),
    DECAYING("افت سیگنال"),
    ENDED("پایان صدا"),
    NOISY("محیط پرنویز است"),
    WEAK_SIGNAL("سیگنال ضعیف است"),
    UNRELIABLE("فرکانس ناپایدار")
}

/**
 * Configurable, unit-testable parameters for Layer 3 [RecognitionFrequencyTracker].
 */
data class RecognitionTrackerConfig(
    /** Bounded odd-length sliding median window (>= 3) for outlier-resistant smoothing. */
    val medianWindowSize: Int = 5,
    /** Maximum bounded observation history entries retained in memory. */
    val maxHistorySize: Int = 32,
    /** Minimum Layer 2 confidence required to admit a frequency observation. */
    val minObservationConfidence: Float = 0.72f,
    /** Minimum consecutive coherent frames required to declare STABLE and eligible for mapping. */
    val minStableFramesForMapping: Int = 3,
    /** Minimum stability score [0, 1] required before allowing Layer 4 mapping. */
    val minStabilityScoreForMapping: Float = 0.72f,
    /** Minimum tracked confidence [0, 1] required before allowing Layer 4 mapping. */
    val minConfidenceForMapping: Float = 0.75f,
    /** Relative frequency difference defining a sudden jump / new-note candidate (e.g. 4.5% ~ 76 cents). */
    val jumpThresholdRatio: Double = 0.045,
    /** Relative agreement tolerance between two consecutive candidate frames to confirm a real jump. */
    val jumpConfirmationToleranceRatio: Double = 0.025,
    /** Maximum relative spread (CV) in recent segment to consider frequency STABLE. */
    val stableSpreadRatio: Double = 0.012,
    /** Minimum directional drift ratio to classify gradual pitch movement as CHANGING. */
    val changingDriftRatio: Double = 0.010,
    /** Consecutive decaying frames (dB drop) to label DECAYING while signal remains valid. */
    val decayDropDbThreshold: Float = 4.5f,
    /** Energy rise (dB) above recent envelope that flags a re-attack / NEW_SOUND even near same pitch. */
    val newSoundEnergyRiseDb: Float = 8.0f,
    /** Consecutive silent/missing frames required to transition from active sound to ENDED. */
    val framesToEndSound: Int = 2,
    /** Consecutive silent frames after ENDED to return cleanly to IDLE. */
    val framesAfterEndToIdle: Int = 3
) {
    init {
        require(medianWindowSize >= 3 && medianWindowSize % 2 == 1) {
            "medianWindowSize must be an odd integer >= 3"
        }
        require(maxHistorySize in 8..256) {
            "maxHistorySize must be bounded within 8..256"
        }
        require(minObservationConfidence in 0f..1f)
        require(minStableFramesForMapping >= 1)
        require(minStabilityScoreForMapping in 0f..1f)
        require(minConfidenceForMapping in 0f..1f)
        require(jumpThresholdRatio in 0.01..0.5)
        require(jumpConfirmationToleranceRatio in 0.005..0.25)
        require(framesToEndSound >= 1)
    }
}

data class TrackedFrequencyPoint(
    val timestampMs: Long,
    val rawFrequencyHz: Double,
    val filteredFrequencyHz: Double,
    val confidence: Float,
    val rmsDbfs: Float?
)

/**
 * Immutable Layer 3 snapshot consumed by Layer 4 (Validated Musical Mapping) and UI.
 *
 * Invariant:
 * - [trackedFrequencyHz] is strictly `null` when state is IDLE, ENDED, NOISY, WEAK_SIGNAL, or UNRELIABLE.
 * - [isStableForMapping] is strictly `true` ONLY when tracked frequency is non-null, state is STABLE,
 *   and consecutive frame count, stability score, and confidence all satisfy configured gates.
 */
data class RecognitionTrackingSnapshot(
    val sessionTag: String,
    val state: RecognitionTrackingState,
    val trackedFrequencyHz: Double?,
    val rawFrequencyHz: Double?,
    val stabilityScore: Float,
    val confidence: Float,
    val stableFrameCount: Int,
    val isStableForMapping: Boolean,
    val newSoundDetected: Boolean,
    val jumpConfirmed: Boolean,
    val outlierRejected: Boolean,
    val historySize: Int,
    val statusMessageFa: String
) {
    init {
        require(stabilityScore in 0f..1f && !stabilityScore.isNaN())
        require(confidence in 0f..1f && !confidence.isNaN())
        if (state == RecognitionTrackingState.IDLE ||
            state == RecognitionTrackingState.ENDED ||
            state == RecognitionTrackingState.NOISY ||
            state == RecognitionTrackingState.WEAK_SIGNAL ||
            state == RecognitionTrackingState.UNRELIABLE
        ) {
            require(trackedFrequencyHz == null) {
                "trackedFrequencyHz must be null when tracking state is $state"
            }
        }
        if (isStableForMapping) {
            require(trackedFrequencyHz != null && state == RecognitionTrackingState.STABLE) {
                "isStableForMapping requires STABLE state and non-null trackedFrequencyHz"
            }
        }
    }

    companion object {
        fun idle(sessionTag: String = "default"): RecognitionTrackingSnapshot =
            RecognitionTrackingSnapshot(
                sessionTag = sessionTag,
                state = RecognitionTrackingState.IDLE,
                trackedFrequencyHz = null,
                rawFrequencyHz = null,
                stabilityScore = 0f,
                confidence = 0f,
                stableFrameCount = 0,
                isStableForMapping = false,
                newSoundDetected = false,
                jumpConfirmed = false,
                outlierRejected = false,
                historySize = 0,
                statusMessageFa = "در حال شنیدن"
            )
    }
}

/**
 * Phase 3-H Layer 3: Independent, pure-Kotlin Frequency Tracker & Confidence Stabilizer.
 *
 * Key engineering guarantees:
 * - Uses fixed primitive ring buffers for median filtering & dispersion statistics (minimal per-frame GC).
 * - Rejects isolated single-frame spikes/outliers cleanly without contaminating the tracked pitch.
 * - Confirms genuine 2-frame pitch transitions (`NEW_SOUND` / `CHANGING`) without freezing stale pitch.
 * - Detects signal decay (`DECAYING`) and sound termination (`ENDED` -> `IDLE`).
 * - Supports deterministic `reset(sessionTag)` so zero state leaks between sessions, profiles, or learners.
 */
class RecognitionFrequencyTracker(
    val config: RecognitionTrackerConfig = RecognitionTrackerConfig()
) {
    private data class PendingJump(
        val frequencyHz: Double,
        val confidence: Float,
        val rmsDbfs: Float?,
        val timestampMs: Long
    )

    private val lock = Any()

    // Fixed primitive ring buffer for sliding median
    private val medianRing = DoubleArray(config.medianWindowSize)
    private val medianScratch = DoubleArray(config.medianWindowSize)
    private var medianCount: Int = 0
    private var medianWriteIndex: Int = 0

    // Fixed primitive ring buffer for recent segment stability & drift check
    private val segmentCapacity = 6
    private val segmentRing = DoubleArray(segmentCapacity)
    private var segmentCount: Int = 0
    private var segmentWriteIndex: Int = 0

    // Bounded history deque
    private val history = ArrayDeque<TrackedFrequencyPoint>(config.maxHistorySize + 1)

    private var sessionTag: String = "default"
    private var trackedHz: Double? = null
    private var trackedConfidence: Float = 0f
    private var stabilityScore: Float = 0f
    private var stableFrameCount: Int = 0
    private var state: RecognitionTrackingState = RecognitionTrackingState.IDLE

    private var pendingJump: PendingJump? = null
    private var peakSegmentRmsDbfs: Float? = null
    private var lastRmsDbfs: Float? = null
    private var consecutiveSilentFrames: Int = 0
    private var consecutiveUnreliableFrames: Int = 0
    private var lastSnapshot: RecognitionTrackingSnapshot = RecognitionTrackingSnapshot.idle(sessionTag)

    fun reset(newSessionTag: String = "session_${System.nanoTime()}"): RecognitionTrackingSnapshot =
        synchronized(lock) {
            sessionTag = newSessionTag
            clearSegmentLocked()
            history.clear()
            trackedHz = null
            trackedConfidence = 0f
            stabilityScore = 0f
            stableFrameCount = 0
            state = RecognitionTrackingState.IDLE
            pendingJump = null
            peakSegmentRmsDbfs = null
            lastRmsDbfs = null
            consecutiveSilentFrames = 0
            consecutiveUnreliableFrames = 0
            lastSnapshot = RecognitionTrackingSnapshot.idle(sessionTag)
            lastSnapshot
        }

    fun currentSnapshot(): RecognitionTrackingSnapshot = synchronized(lock) { lastSnapshot }

    fun getHistorySnapshot(): List<TrackedFrequencyPoint> = synchronized(lock) { history.toList() }

    /**
     * Updates tracking state from Layer 1 [SignalQualitySnapshot] and Layer 2 [FrequencyAnalysisResult].
     */
    fun update(
        signalQuality: SignalQualitySnapshot,
        frequencyResult: FrequencyAnalysisResult
    ): RecognitionTrackingSnapshot = synchronized(lock) {
        val rawHz = frequencyResult.estimatedFrequencyHz

        // 1. Silence / end-of-sound handling
        if (signalQuality.status == SignalQualityStatus.SILENT ||
            frequencyResult.status == FrequencyAnalysisStatus.SILENCE
        ) {
            return@synchronized handleSilenceLocked()
        }

        // 2. Weak signal handling
        if (signalQuality.status == SignalQualityStatus.TOO_QUIET ||
            frequencyResult.status == FrequencyAnalysisStatus.LOW_SIGNAL
        ) {
            return@synchronized handleWeakSignalLocked()
        }

        // 3. Noisy or clipped signal handling
        if (signalQuality.status == SignalQualityStatus.NOISY ||
            signalQuality.status == SignalQualityStatus.CLIPPING ||
            frequencyResult.status == FrequencyAnalysisStatus.NOISY_SIGNAL
        ) {
            return@synchronized handleNoisySignalLocked(signalQuality.status)
        }

        // 4. Gate Layer 2 frequency validity & confidence
        val validObservation = frequencyResult.isValid &&
            rawHz != null &&
            rawHz.isFinite() &&
            rawHz > 0.0 &&
            frequencyResult.reliability.isReliable &&
            frequencyResult.confidence >= config.minObservationConfidence &&
            signalQuality.status != SignalQualityStatus.UNSTABLE

        if (!validObservation) {
            return@synchronized handleUnreliableLocked(rawHz)
        }

        // Valid pitched frame arrived
        val validHz = rawHz
        val conf = frequencyResult.confidence.coerceIn(0f, 1f)
        val rmsDbfs = signalQuality.rmsDbfs ?: frequencyResult.rmsDbfs
        val timestampMs = frequencyResult.timestampMs

        consecutiveSilentFrames = 0
        consecutiveUnreliableFrames = 0

        val currentTrack = trackedHz
        // Case A: Starting a fresh sound after IDLE / ENDED / NOISY / WEAK / UNRELIABLE
        if (currentTrack == null) {
            startNewSoundLocked(validHz, conf, rmsDbfs, timestampMs)
            return@synchronized publishLocked(
                rawFrequencyHz = validHz,
                newSoundDetected = true,
                jumpConfirmed = false,
                outlierRejected = false,
                statusMessageFa = "شروع صدای جدید"
            )
        }

        val relativeDiff = abs(validHz - currentTrack) / currentTrack

        // Case B: Significant frequency departure -> either single-frame noise spike or genuine new note
        if (relativeDiff > config.jumpThresholdRatio) {
            val pending = pendingJump
            if (pending == null) {
                // Hold pending candidate without corrupting active track
                pendingJump = PendingJump(validHz, conf, rmsDbfs, timestampMs)
                // Do not let an unconfirmed spike stay eligible for mapping if stability drops
                return@synchronized publishLocked(
                    rawFrequencyHz = validHz,
                    newSoundDetected = false,
                    jumpConfirmed = false,
                    outlierRejected = false,
                    statusMessageFa = "در حال تحلیل"
                )
            } else {
                val agreement = abs(validHz - pending.frequencyHz) / pending.frequencyHz
                if (agreement <= config.jumpConfirmationToleranceRatio) {
                    // Genuine 2-frame transition to a new frequency -> switch cleanly!
                    confirmNewFrequencyTransitionLocked(pending, validHz, conf, rmsDbfs, timestampMs)
                    return@synchronized publishLocked(
                        rawFrequencyHz = validHz,
                        newSoundDetected = true,
                        jumpConfirmed = true,
                        outlierRejected = false,
                        statusMessageFa = "شروع صدای جدید"
                    )
                } else {
                    // Previous jump candidate was a noise spike; replace with new candidate
                    pendingJump = PendingJump(validHz, conf, rmsDbfs, timestampMs)
                    stableFrameCount = 0
                    state = RecognitionTrackingState.ANALYZING
                    return@synchronized publishLocked(
                        rawFrequencyHz = validHz,
                        newSoundDetected = false,
                        jumpConfirmed = false,
                        outlierRejected = true,
                        statusMessageFa = "فرکانس ناپایدار"
                    )
                }
            }
        }

        // Case C: Observation agrees with active track; if a pending spike existed, reject it cleanly!
        var rejectedOutlier = false
        if (pendingJump != null) {
            pendingJump = null
            rejectedOutlier = true
        }

        // Check for sharp energy re-attack on the same pitch (e.g., repeated strike on same string)
        val prevRms = lastRmsDbfs
        val isEnergyReAttack = rmsDbfs != null &&
            prevRms != null &&
            (rmsDbfs - prevRms) >= config.newSoundEnergyRiseDb

        if (isEnergyReAttack) {
            startNewSoundLocked(validHz, conf, rmsDbfs, timestampMs)
            return@synchronized publishLocked(
                rawFrequencyHz = validHz,
                newSoundDetected = true,
                jumpConfirmed = false,
                outlierRejected = rejectedOutlier,
                statusMessageFa = "شروع صدای جدید"
            )
        }

        // Update envelope tracking for decay detection
        if (rmsDbfs != null) {
            val peak = peakSegmentRmsDbfs
            peakSegmentRmsDbfs = if (peak == null) rmsDbfs else max(peak, rmsDbfs)
            lastRmsDbfs = rmsDbfs
        }

        // Median filter suppresses small frame jitter without sluggishly smearing transitions
        pushMedianLocked(validHz)
        val medianHz = computeMedianLocked()

        val medianDriftRatio = computeDirectionalDriftLocked(medianHz)
        val rawDriftRatio = computeDirectionalDriftLocked(validHz)
        val effectiveDriftRatio = if (abs(rawDriftRatio) > abs(medianDriftRatio)) rawDriftRatio else medianDriftRatio
        val isGradualChange = abs(effectiveDriftRatio) >= config.changingDriftRatio

        // Adaptive smoothing: faster response on genuine pitch change, steady filtering on stable hold
        val targetHz = if (isGradualChange) validHz else medianHz
        val alpha = if (isGradualChange) 0.72 else 0.38
        val nextTracked = currentTrack + alpha * (targetHz - currentTrack)
        trackedHz = nextTracked

        pushSegmentLocked(nextTracked)
        val spreadRatio = computeSegmentSpreadLocked()
        val postDriftRatio = computeDirectionalDriftLocked(nextTracked)
        val worstDriftRatio = max(abs(postDriftRatio), abs(effectiveDriftRatio))

        trackedConfidence = (trackedConfidence * 0.60f + conf * 0.40f).coerceIn(0f, 1f)
        stabilityScore = computeStabilityScoreLocked(spreadRatio, worstDriftRatio)

        val isDecaying = rmsDbfs != null &&
            peakSegmentRmsDbfs != null &&
            (peakSegmentRmsDbfs!! - rmsDbfs) >= config.decayDropDbThreshold

        when {
            worstDriftRatio >= config.changingDriftRatio -> {
                stableFrameCount = 0
                state = RecognitionTrackingState.CHANGING
            }
            spreadRatio <= config.stableSpreadRatio && stabilityScore >= config.minStabilityScoreForMapping -> {
                stableFrameCount += 1
                state = when {
                    isDecaying && stableFrameCount < config.minStableFramesForMapping -> RecognitionTrackingState.DECAYING
                    stableFrameCount >= config.minStableFramesForMapping -> RecognitionTrackingState.STABLE
                    else -> RecognitionTrackingState.ANALYZING
                }
            }
            isDecaying -> {
                stableFrameCount = 0
                state = RecognitionTrackingState.DECAYING
            }
            else -> {
                stableFrameCount = 0
                state = RecognitionTrackingState.CHANGING
            }
        }

        appendHistoryLocked(
            TrackedFrequencyPoint(
                timestampMs = timestampMs,
                rawFrequencyHz = validHz,
                filteredFrequencyHz = nextTracked,
                confidence = conf,
                rmsDbfs = rmsDbfs
            )
        )

        val msg = when (state) {
            RecognitionTrackingState.STABLE -> "فرکانس پایدار"
            RecognitionTrackingState.CHANGING -> "فرکانس در حال تغییر"
            RecognitionTrackingState.DECAYING -> "افت سیگنال"
            else -> "در حال تحلیل"
        }

        return@synchronized publishLocked(
            rawFrequencyHz = validHz,
            newSoundDetected = false,
            jumpConfirmed = false,
            outlierRejected = rejectedOutlier,
            statusMessageFa = msg
        )
    }

    private fun startNewSoundLocked(
        hz: Double,
        conf: Float,
        rmsDbfs: Float?,
        timestampMs: Long
    ) {
        clearSegmentLocked()
        pendingJump = null
        pushMedianLocked(hz)
        pushSegmentLocked(hz)
        trackedHz = hz
        trackedConfidence = conf
        stabilityScore = min(0.75f, 0.50f + 0.25f * conf)
        stableFrameCount = 1
        peakSegmentRmsDbfs = rmsDbfs
        lastRmsDbfs = rmsDbfs
        state = if (config.minStableFramesForMapping <= 1 &&
            stabilityScore >= config.minStabilityScoreForMapping &&
            conf >= config.minConfidenceForMapping
        ) {
            RecognitionTrackingState.STABLE
        } else {
            RecognitionTrackingState.NEW_SOUND
        }
        appendHistoryLocked(
            TrackedFrequencyPoint(
                timestampMs = timestampMs,
                rawFrequencyHz = hz,
                filteredFrequencyHz = hz,
                confidence = conf,
                rmsDbfs = rmsDbfs
            )
        )
    }

    private fun confirmNewFrequencyTransitionLocked(
        pending: PendingJump,
        currentHz: Double,
        currentConf: Float,
        currentRmsDbfs: Float?,
        timestampMs: Long
    ) {
        clearSegmentLocked()
        pendingJump = null
        val totalWeight = max(pending.confidence + currentConf, 1e-4f)
        val mergedHz = (pending.frequencyHz * pending.confidence + currentHz * currentConf) / totalWeight
        pushMedianLocked(pending.frequencyHz)
        pushMedianLocked(currentHz)
        pushSegmentLocked(pending.frequencyHz)
        pushSegmentLocked(mergedHz)
        trackedHz = mergedHz
        trackedConfidence = ((pending.confidence + currentConf) * 0.5f).coerceIn(0f, 1f)
        val spread = computeSegmentSpreadLocked()
        stabilityScore = computeStabilityScoreLocked(spread, 0.0).coerceAtMost(0.85f)
        stableFrameCount = 2
        peakSegmentRmsDbfs = currentRmsDbfs ?: pending.rmsDbfs
        lastRmsDbfs = currentRmsDbfs
        state = RecognitionTrackingState.NEW_SOUND
        appendHistoryLocked(
            TrackedFrequencyPoint(
                timestampMs = pending.timestampMs,
                rawFrequencyHz = pending.frequencyHz,
                filteredFrequencyHz = pending.frequencyHz,
                confidence = pending.confidence,
                rmsDbfs = pending.rmsDbfs
            )
        )
        appendHistoryLocked(
            TrackedFrequencyPoint(
                timestampMs = timestampMs,
                rawFrequencyHz = currentHz,
                filteredFrequencyHz = mergedHz,
                confidence = currentConf,
                rmsDbfs = currentRmsDbfs
            )
        )
    }

    private fun handleSilenceLocked(): RecognitionTrackingSnapshot {
        pendingJump = null
        consecutiveSilentFrames += 1
        consecutiveUnreliableFrames = 0

        if (trackedHz != null) {
            if (consecutiveSilentFrames < config.framesToEndSound) {
                // Brief transition frame while sound dies out -> DECAYING (never STABLE for mapping)
                stableFrameCount = 0
                trackedConfidence = (trackedConfidence * 0.6f).coerceIn(0f, 1f)
                stabilityScore = (stabilityScore * 0.6f).coerceIn(0f, 1f)
                state = RecognitionTrackingState.DECAYING
                return publishLocked(
                    rawFrequencyHz = null,
                    newSoundDetected = false,
                    jumpConfirmed = false,
                    outlierRejected = false,
                    statusMessageFa = "افت سیگنال"
                )
            }
            // Sound ended cleanly
            clearSegmentLocked()
            trackedHz = null
            trackedConfidence = 0f
            stabilityScore = 0f
            stableFrameCount = 0
            peakSegmentRmsDbfs = null
            lastRmsDbfs = null
            state = RecognitionTrackingState.ENDED
            return publishLocked(
                rawFrequencyHz = null,
                newSoundDetected = false,
                jumpConfirmed = false,
                outlierRejected = false,
                statusMessageFa = "پایان صدا"
            )
        }

        // Already inactive/ended -> return to IDLE after short hold
        if (state == RecognitionTrackingState.ENDED && consecutiveSilentFrames < config.framesToEndSound + config.framesAfterEndToIdle) {
            return publishLocked(
                rawFrequencyHz = null,
                newSoundDetected = false,
                jumpConfirmed = false,
                outlierRejected = false,
                statusMessageFa = "پایان صدا"
            )
        }

        state = RecognitionTrackingState.IDLE
        trackedConfidence = 0f
        stabilityScore = 0f
        stableFrameCount = 0
        return publishLocked(
            rawFrequencyHz = null,
            newSoundDetected = false,
            jumpConfirmed = false,
            outlierRejected = false,
            statusMessageFa = "در حال شنیدن"
        )
    }

    private fun handleWeakSignalLocked(): RecognitionTrackingSnapshot {
        pendingJump = null
        clearSegmentLocked()
        trackedHz = null
        trackedConfidence = 0f
        stabilityScore = 0f
        stableFrameCount = 0
        peakSegmentRmsDbfs = null
        lastRmsDbfs = null
        consecutiveSilentFrames = 0
        state = RecognitionTrackingState.WEAK_SIGNAL
        return publishLocked(
            rawFrequencyHz = null,
            newSoundDetected = false,
            jumpConfirmed = false,
            outlierRejected = false,
            statusMessageFa = "سیگنال ضعیف است"
        )
    }

    private fun handleNoisySignalLocked(qualityStatus: SignalQualityStatus): RecognitionTrackingSnapshot {
        pendingJump = null
        clearSegmentLocked()
        trackedHz = null
        trackedConfidence = 0f
        stabilityScore = 0f
        stableFrameCount = 0
        peakSegmentRmsDbfs = null
        lastRmsDbfs = null
        consecutiveSilentFrames = 0
        state = RecognitionTrackingState.NOISY
        return publishLocked(
            rawFrequencyHz = null,
            newSoundDetected = false,
            jumpConfirmed = false,
            outlierRejected = true,
            statusMessageFa = if (qualityStatus == SignalQualityStatus.CLIPPING) {
                "اعوجاج و کلیپینگ ورودی"
            } else {
                "محیط پرنویز است"
            }
        )
    }

    private fun handleUnreliableLocked(rawHz: Double?): RecognitionTrackingSnapshot {
        pendingJump = null
        consecutiveUnreliableFrames += 1
        consecutiveSilentFrames = 0
        clearSegmentLocked()
        trackedHz = null
        trackedConfidence = 0f
        stabilityScore = 0f
        stableFrameCount = 0
        peakSegmentRmsDbfs = null
        lastRmsDbfs = null
        state = RecognitionTrackingState.UNRELIABLE
        return publishLocked(
            rawFrequencyHz = rawHz,
            newSoundDetected = false,
            jumpConfirmed = false,
            outlierRejected = rawHz != null,
            statusMessageFa = "فرکانس ناپایدار"
        )
    }

    private fun clearSegmentLocked() {
        medianCount = 0
        medianWriteIndex = 0
        segmentCount = 0
        segmentWriteIndex = 0
    }

    private fun pushMedianLocked(value: Double) {
        medianRing[medianWriteIndex] = value
        medianWriteIndex = (medianWriteIndex + 1) % medianRing.size
        if (medianCount < medianRing.size) {
            medianCount += 1
        }
    }

    private fun computeMedianLocked(): Double {
        for (i in 0 until medianCount) {
            medianScratch[i] = medianRing[i]
        }
        medianScratch.sort(0, medianCount)
        val mid = medianCount / 2
        return if (medianCount % 2 == 1) {
            medianScratch[mid]
        } else {
            0.5 * (medianScratch[mid - 1] + medianScratch[mid])
        }
    }

    private fun pushSegmentLocked(value: Double) {
        segmentRing[segmentWriteIndex] = value
        segmentWriteIndex = (segmentWriteIndex + 1) % segmentCapacity
        if (segmentCount < segmentCapacity) {
            segmentCount += 1
        }
    }

    private fun computeSegmentSpreadLocked(): Double {
        if (segmentCount < 2) return 0.0
        var sum = 0.0
        for (i in 0 until segmentCount) sum += segmentRing[i]
        val mean = sum / segmentCount.toDouble()
        if (mean <= 1e-6) return 0.0
        var sq = 0.0
        for (i in 0 until segmentCount) {
            val d = segmentRing[i] - mean
            sq += d * d
        }
        return sqrt(sq / segmentCount.toDouble()) / mean
    }

    private fun computeDirectionalDriftLocked(latestHz: Double): Double {
        if (segmentCount < 2) return 0.0
        val oldestIdx = if (segmentCount < segmentCapacity) 0 else segmentWriteIndex
        val oldest = segmentRing[oldestIdx]
        if (oldest <= 1e-6) return 0.0
        val totalDelta = latestHz - oldest
        var path = 0.0
        var prev = oldest
        for (k in 1 until segmentCount) {
            val idx = (oldestIdx + k) % segmentCapacity
            val v = segmentRing[idx]
            path += abs(v - prev)
            prev = v
        }
        path += abs(latestHz - prev)
        val coherence = if (path > 1e-6) abs(totalDelta) / path else 0.0
        if (coherence < 0.65) return 0.0
        return totalDelta / oldest
    }

    private fun computeStabilityScoreLocked(spreadRatio: Double, driftRatio: Double): Float {
        val spreadPenalty = spreadRatio / max(config.stableSpreadRatio * 2.5, 1e-4)
        val driftPenalty = (abs(driftRatio) / max(config.changingDriftRatio * 3.0, 1e-4)) * 0.5
        return (1.0 - spreadPenalty - driftPenalty).toFloat().coerceIn(0f, 1f)
    }

    private fun appendHistoryLocked(point: TrackedFrequencyPoint) {
        if (history.size >= config.maxHistorySize) {
            history.removeFirst()
        }
        history.addLast(point)
    }

    private fun publishLocked(
        rawFrequencyHz: Double?,
        newSoundDetected: Boolean,
        jumpConfirmed: Boolean,
        outlierRejected: Boolean,
        statusMessageFa: String
    ): RecognitionTrackingSnapshot {
        val exposedTrackedHz = when (state) {
            RecognitionTrackingState.IDLE,
            RecognitionTrackingState.ENDED,
            RecognitionTrackingState.NOISY,
            RecognitionTrackingState.WEAK_SIGNAL,
            RecognitionTrackingState.UNRELIABLE -> null
            else -> trackedHz
        }
        val stableForMapping = exposedTrackedHz != null &&
            state == RecognitionTrackingState.STABLE &&
            stableFrameCount >= config.minStableFramesForMapping &&
            stabilityScore >= config.minStabilityScoreForMapping &&
            trackedConfidence >= config.minConfidenceForMapping

        val snapshot = RecognitionTrackingSnapshot(
            sessionTag = sessionTag,
            state = state,
            trackedFrequencyHz = exposedTrackedHz,
            rawFrequencyHz = rawFrequencyHz,
            stabilityScore = stabilityScore,
            confidence = trackedConfidence,
            stableFrameCount = stableFrameCount,
            isStableForMapping = stableForMapping,
            newSoundDetected = newSoundDetected,
            jumpConfirmed = jumpConfirmed,
            outlierRejected = outlierRejected,
            historySize = history.size,
            statusMessageFa = statusMessageFa
        )
        lastSnapshot = snapshot
        return snapshot
    }
}
