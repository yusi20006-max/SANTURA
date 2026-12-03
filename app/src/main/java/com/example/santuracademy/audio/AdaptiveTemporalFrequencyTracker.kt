package com.example.santuracademy.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Phase 2-C: Instrument-independent adaptive temporal frequency tracker.
 *
 * Consumes frame-by-frame [FrequencyAnalysisResult] outputs from Phase 2-B and applies:
 * 1. Confidence & validity gating (rejecting non-VALID or low-confidence estimates).
 * 2. Two-frame jump confirmation + single-frame outlier rejection (suppressing isolated octave/noise spikes
 *    while preserving immediate responsiveness on genuine sustained frequency transitions).
 * 3. Sliding odd-length median filtering + confidence-weighted adaptive exponential smoothing
 *    (higher responsiveness during consistent directional glides, stronger jitter suppression when steady).
 * 4. Bounded short-gap hold with decaying confidence (`MISSING_OBSERVATION`), transitioning cleanly
 *    to `UNRELIABLE` (`trackedFrequencyHz = null`) on prolonged missing or noisy observations.
 *
 * Pure Kotlin, thread-safe (`synchronized`), bounded memory, zero musical/Santur assumptions.
 */
class AdaptiveTemporalFrequencyTracker(
    override val config: TemporalTrackerConfig = TemporalTrackerConfig()
) : TemporalFrequencyTracker {

    override val trackerId: String = "adaptive_temporal_frequency_tracker_v1"

    private data class JumpCandidate(
        val frequencyHz: Double,
        val confidence: Float,
        val timestampMs: Long
    )

    private val lock = Any()

    // Fixed-size ring buffer for sliding median (zero per-frame list allocations)
    private val medianRing = DoubleArray(config.medianWindowSize)
    private val medianSortScratch = DoubleArray(config.medianWindowSize)
    private var medianCount: Int = 0
    private var medianWriteIndex: Int = 0

    // Bounded ring buffer of recent tracked frequencies in the current continuous segment
    // for spread/stability & directional drift detection
    private val segmentWindowSize = 8
    private val segmentWindow = DoubleArray(segmentWindowSize)
    private val segmentSortScratch = DoubleArray(segmentWindowSize)
    private var segmentCount: Int = 0
    private var segmentWriteIndex: Int = 0

    // Bounded observation history for the current active event
    private val observations = ArrayDeque<FrequencyObservation>(config.maxHistorySize + 1)

    private var trackedFrequencyHz: Double? = null
    private var stableFrequencyHz: Double? = null
    private var trackingConfidence: Float = 0f
    private var stabilityScore: Float = 0f
    private var trackingState: FrequencyTrackingState = FrequencyTrackingState.IDLE

    private var pendingJumpCandidate: JumpCandidate? = null
    private var consecutiveMissingFrames: Int = 0
    private var validObservationCount: Int = 0
    private var missingObservationCount: Int = 0
    private var rejectedObservationCount: Int = 0
    private var lastValidTimestampMs: Long? = null
    private var lastSnapshot: TemporalFrequencySnapshot = TemporalFrequencySnapshot.idle()

    override fun update(result: FrequencyAnalysisResult): TemporalFrequencySnapshot = synchronized(lock) {
        if (result.status == FrequencyAnalysisStatus.INACTIVE) {
            return@synchronized lastSnapshot
        }

        val rawHz = result.estimatedFrequencyHz
        val isObservationAcceptable = result.status == FrequencyAnalysisStatus.VALID &&
            rawHz != null &&
            rawHz.isFinite() &&
            rawHz > 0.0 &&
            result.confidence >= config.minObservationConfidence

        if (!isObservationAcceptable) {
            return@synchronized handleNonValidObservation(result)
        }

        val validHz = rawHz
        val confidence = result.confidence.coerceIn(0f, 1f)
        val timestampMs = result.timestampMs

        // First valid observation initializes the track immediately
        val currentTracked = trackedFrequencyHz
        if (currentTracked == null) {
            initializeTrack(validHz, confidence, timestampMs)
            return@synchronized publishSnapshot(
                rawFrequencyHz = validHz,
                jumpDetected = false,
                outlierRejected = false,
                diagnosticMessageFa = "ردیابی زمانی فرکانس با مشاهده معتبر آغاز شد."
            )
        }

        val relativeDiffFromTrack = abs(validHz - currentTracked) / currentTracked

        // Case 1: Incoming observation is outside normal jitter threshold -> candidate jump or outlier
        if (relativeDiffFromTrack > config.jumpThresholdRatio) {
            val pending = pendingJumpCandidate
            if (pending == null) {
                // Hold as unconfirmed jump candidate; do NOT contaminate trackedFrequencyHz yet
                pendingJumpCandidate = JumpCandidate(
                    frequencyHz = validHz,
                    confidence = confidence,
                    timestampMs = timestampMs
                )
                consecutiveMissingFrames = 0
                return@synchronized publishSnapshot(
                    rawFrequencyHz = validHz,
                    jumpDetected = false,
                    outlierRejected = false,
                    diagnosticMessageFa = "تغییر ناگهانی فرکانس مشاهده شد؛ در انتظار تأیید در فریم بعدی."
                )
            } else {
                val agreementWithPending = abs(validHz - pending.frequencyHz) / pending.frequencyHz
                if (agreementWithPending <= config.jumpConfirmationToleranceRatio) {
                    // Two consecutive frames agree on the new frequency -> confirmed real jump!
                    confirmFrequencyJump(pending, validHz, confidence, timestampMs)
                    return@synchronized publishSnapshot(
                        rawFrequencyHz = validHz,
                        jumpDetected = true,
                        outlierRejected = false,
                        diagnosticMessageFa = "پرش واقعی فرکانس تأیید و ردیابی با مقدار جدید همگام شد."
                    )
                } else {
                    // Prior candidate was an isolated outlier; replace with new candidate
                    rejectedObservationCount += 1
                    pendingJumpCandidate = JumpCandidate(
                        frequencyHz = validHz,
                        confidence = confidence,
                        timestampMs = timestampMs
                    )
                    consecutiveMissingFrames = 0
                    return@synchronized publishSnapshot(
                        rawFrequencyHz = validHz,
                        jumpDetected = false,
                        outlierRejected = true,
                        diagnosticMessageFa = "مشاهده پرت تک‌فریمی رد شد؛ مقدار جدید در انتظار تأیید است."
                    )
                }
            }
        }

        // Case 2: Incoming observation is close to current track.
        // If there was a pending jump candidate, it was an isolated single-frame outlier -> reject it cleanly.
        var rejectedPendingOutlier = false
        if (pendingJumpCandidate != null) {
            pendingJumpCandidate = null
            rejectedObservationCount += 1
            rejectedPendingOutlier = true
        }

        consecutiveMissingFrames = 0
        validObservationCount += 1
        lastValidTimestampMs = timestampMs

        // Sliding odd-length median filter over raw observations
        pushMedianSample(validHz)
        val medianHz = computeMedianOfRing()

        // Detect consistent directional drift (glide) vs steady jitter before choosing smoothing alpha
        val driftRatio = computeDirectionalDriftRatio(medianHz)
        val isChangingTrend = abs(driftRatio) >= config.changingDriftRatio

        val baseAlpha = if (isChangingTrend) config.changingSmoothingAlpha else config.baseSmoothingAlpha
        // Confidence-weighted adaptive alpha:
        // Observations with higher confidence influence the track more; lower-confidence frames near
        // minObservationConfidence are attenuated so they cannot drag a strong established track.
        val confRange = max(1f - config.minObservationConfidence, 0.05f)
        val normalizedConf = ((confidence - config.minObservationConfidence) / confRange).coerceIn(0f, 1f)
        val confidenceWeight = 0.35 + 0.65 * normalizedConf.toDouble()
        val effectiveAlpha = (baseAlpha * confidenceWeight).coerceIn(0.08, 0.92)

        val nextTracked = currentTracked + effectiveAlpha * (medianHz - currentTracked)
        trackedFrequencyHz = nextTracked

        pushSegmentSample(nextTracked)
        val spreadRatio = computeSegmentSpreadRatio()
        val postDriftRatio = computeDirectionalDriftRatio(nextTracked)

        // Blend confidence smoothly with observation confidence
        trackingConfidence = (trackingConfidence * 0.65f + confidence * 0.35f).coerceIn(0f, 1f)

        // Compute stability score (0..1) from relative dispersion
        stabilityScore = computeStabilityScore(spreadRatio, postDriftRatio)

        trackingState = when {
            abs(postDriftRatio) >= config.changingDriftRatio -> FrequencyTrackingState.CHANGING
            spreadRatio <= config.stableSpreadRatio -> FrequencyTrackingState.STABLE
            else -> FrequencyTrackingState.CHANGING
        }

        stableFrequencyHz = if (trackingState == FrequencyTrackingState.STABLE || segmentCount >= 2) {
            computeSegmentMedian()
        } else {
            nextTracked
        }

        recordObservation(
            FrequencyObservation(
                timestampMs = timestampMs,
                rawFrequencyHz = validHz,
                trackedFrequencyHz = nextTracked,
                confidence = confidence
            )
        )

        val messageFa = when {
            rejectedPendingOutlier -> "جهش پرت تک‌فریمی حذف شد و ردیابی پایدار ادامه دارد."
            trackingState == FrequencyTrackingState.CHANGING -> "تغییر تدریجی فرکانس در حال ردیابی است."
            else -> "فرکانس ردیابی‌شده پایدار است."
        }

        return@synchronized publishSnapshot(
            rawFrequencyHz = validHz,
            jumpDetected = false,
            outlierRejected = rejectedPendingOutlier,
            diagnosticMessageFa = messageFa
        )
    }

    override fun getObservationsSnapshot(): List<FrequencyObservation> = synchronized(lock) {
        observations.toList()
    }

    override fun currentSnapshot(): TemporalFrequencySnapshot = synchronized(lock) {
        lastSnapshot
    }

    override fun reset() = synchronized(lock) {
        medianCount = 0
        medianWriteIndex = 0
        segmentCount = 0
        segmentWriteIndex = 0
        observations.clear()
        trackedFrequencyHz = null
        stableFrequencyHz = null
        trackingConfidence = 0f
        stabilityScore = 0f
        trackingState = FrequencyTrackingState.IDLE
        pendingJumpCandidate = null
        consecutiveMissingFrames = 0
        validObservationCount = 0
        missingObservationCount = 0
        rejectedObservationCount = 0
        lastValidTimestampMs = null
        lastSnapshot = TemporalFrequencySnapshot.idle()
    }

    private fun initializeTrack(hz: Double, confidence: Float, timestampMs: Long) {
        clearSegmentBuffers()
        pendingJumpCandidate = null
        consecutiveMissingFrames = 0
        validObservationCount += 1
        lastValidTimestampMs = timestampMs

        pushMedianSample(hz)
        pushSegmentSample(hz)

        trackedFrequencyHz = hz
        stableFrequencyHz = hz
        trackingConfidence = confidence
        stabilityScore = min(1f, 0.70f + 0.30f * confidence)
        trackingState = FrequencyTrackingState.STABLE

        recordObservation(
            FrequencyObservation(
                timestampMs = timestampMs,
                rawFrequencyHz = hz,
                trackedFrequencyHz = hz,
                confidence = confidence
            )
        )
    }

    private fun confirmFrequencyJump(
        pending: JumpCandidate,
        currentHz: Double,
        currentConfidence: Float,
        timestampMs: Long
    ) {
        clearSegmentBuffers()
        pendingJumpCandidate = null
        consecutiveMissingFrames = 0
        validObservationCount += 2
        lastValidTimestampMs = timestampMs

        val totalWeight = max(pending.confidence + currentConfidence, 1e-4f)
        val confirmedHz = (pending.frequencyHz * pending.confidence + currentHz * currentConfidence) / totalWeight

        pushMedianSample(pending.frequencyHz)
        pushMedianSample(currentHz)
        pushSegmentSample(pending.frequencyHz)
        pushSegmentSample(confirmedHz)

        trackedFrequencyHz = confirmedHz
        stableFrequencyHz = confirmedHz
        trackingConfidence = ((pending.confidence + currentConfidence) * 0.5f).coerceIn(0f, 1f)
        stabilityScore = 0.55f
        trackingState = FrequencyTrackingState.CHANGING

        recordObservation(
            FrequencyObservation(
                timestampMs = pending.timestampMs,
                rawFrequencyHz = pending.frequencyHz,
                trackedFrequencyHz = pending.frequencyHz,
                confidence = pending.confidence
            )
        )
        recordObservation(
            FrequencyObservation(
                timestampMs = timestampMs,
                rawFrequencyHz = currentHz,
                trackedFrequencyHz = confirmedHz,
                confidence = currentConfidence
            )
        )
    }

    private fun handleNonValidObservation(result: FrequencyAnalysisResult): TemporalFrequencySnapshot {
        // Any pending unconfirmed jump candidate does not survive across missing/invalid frames
        if (pendingJumpCandidate != null) {
            pendingJumpCandidate = null
            rejectedObservationCount += 1
        }

        val isSevereInvalid = result.status == FrequencyAnalysisStatus.NOISY_SIGNAL ||
            result.status == FrequencyAnalysisStatus.INVALID_INPUT

        val isLowConfidenceRejected = result.status == FrequencyAnalysisStatus.VALID &&
            result.confidence < config.minObservationConfidence

        if (isLowConfidenceRejected || isSevereInvalid) {
            rejectedObservationCount += 1
        } else {
            missingObservationCount += 1
        }

        val currentTracked = trackedFrequencyHz
        if (currentTracked == null) {
            // No established track yet
            trackingState = if (isSevereInvalid || isLowConfidenceRejected || result.status == FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY) {
                FrequencyTrackingState.UNRELIABLE
            } else {
                FrequencyTrackingState.IDLE
            }
            trackingConfidence = 0f
            stabilityScore = 0f
            stableFrequencyHz = null
            return publishSnapshot(
                rawFrequencyHz = result.estimatedFrequencyHz,
                jumpDetected = false,
                outlierRejected = isLowConfidenceRejected,
                diagnosticMessageFa = if (trackingState == FrequencyTrackingState.UNRELIABLE) {
                    "مشاهده فرکانسی معتبر برای آغاز ردیابی در دسترس نیست."
                } else {
                    "در انتظار سیگنال معتبر برای ردیابی فرکانس..."
                }
            )
        }

        consecutiveMissingFrames += 1
        // Allow short hold only for brief non-severe gaps (<= maxMissingFramesHold)
        if (!isSevereInvalid && consecutiveMissingFrames <= config.maxMissingFramesHold) {
            trackingConfidence = (trackingConfidence * config.missingConfidenceDecay).coerceIn(0f, 1f)
            stabilityScore = (stabilityScore * 0.85f).coerceIn(0f, 1f)
            trackingState = FrequencyTrackingState.MISSING_OBSERVATION
            return publishSnapshot(
                rawFrequencyHz = result.estimatedFrequencyHz,
                jumpDetected = false,
                outlierRejected = isLowConfidenceRejected,
                diagnosticMessageFa = "وقفه کوتاه در مشاهده فرکانس؛ مقدار قبلی با افت اطمینان حفظ شد."
            )
        }

        // Prolonged missing frames or severe noisy/invalid signal -> drop to UNRELIABLE (never fabricate Hz)
        trackedFrequencyHz = null
        stableFrequencyHz = null
        trackingConfidence = 0f
        stabilityScore = 0f
        clearSegmentBuffers()
        trackingState = FrequencyTrackingState.UNRELIABLE

        return publishSnapshot(
            rawFrequencyHz = null,
            jumpDetected = false,
            outlierRejected = isLowConfidenceRejected,
            diagnosticMessageFa = "به دلیل فقدان طولانی یا نویز شدید، ردیابی فرکانس نامطمئن شد."
        )
    }

    private fun clearSegmentBuffers() {
        medianCount = 0
        medianWriteIndex = 0
        segmentCount = 0
        segmentWriteIndex = 0
    }

    private fun pushMedianSample(value: Double) {
        medianRing[medianWriteIndex] = value
        medianWriteIndex = (medianWriteIndex + 1) % medianRing.size
        if (medianCount < medianRing.size) {
            medianCount += 1
        }
    }

    private fun computeMedianOfRing(): Double {
        for (i in 0 until medianCount) {
            medianSortScratch[i] = medianRing[i]
        }
        medianSortScratch.sort(0, medianCount)
        val mid = medianCount / 2
        return if (medianCount % 2 == 1) {
            medianSortScratch[mid]
        } else {
            0.5 * (medianSortScratch[mid - 1] + medianSortScratch[mid])
        }
    }

    private fun pushSegmentSample(value: Double) {
        segmentWindow[segmentWriteIndex] = value
        segmentWriteIndex = (segmentWriteIndex + 1) % segmentWindowSize
        if (segmentCount < segmentWindowSize) {
            segmentCount += 1
        }
    }

    private fun computeSegmentMedian(): Double {
        if (segmentCount == 0) return trackedFrequencyHz ?: 0.0
        for (i in 0 until segmentCount) {
            segmentSortScratch[i] = segmentWindow[i]
        }
        segmentSortScratch.sort(0, segmentCount)
        val mid = segmentCount / 2
        return if (segmentCount % 2 == 1) {
            segmentSortScratch[mid]
        } else {
            0.5 * (segmentSortScratch[mid - 1] + segmentSortScratch[mid])
        }
    }

    /**
     * Computes relative standard deviation (CV) of the recent segment window.
     */
    private fun computeSegmentSpreadRatio(): Double {
        if (segmentCount < 2) return 0.0
        var sum = 0.0
        for (i in 0 until segmentCount) {
            sum += segmentWindow[i]
        }
        val mean = sum / segmentCount.toDouble()
        if (mean <= 1e-6) return 0.0
        var varSum = 0.0
        for (i in 0 until segmentCount) {
            val d = segmentWindow[i] - mean
            varSum += d * d
        }
        val stdDev = sqrt(varSum / segmentCount.toDouble())
        return stdDev / mean
    }

    /**
     * Computes signed relative directional drift from oldest retained sample to [candidateLatestHz],
     * verifying whether recent steps are mostly monotonic (glide) rather than zero-mean jitter.
     */
    private fun computeDirectionalDriftRatio(candidateLatestHz: Double): Double {
        if (segmentCount < 2) return 0.0
        val oldestIndex = if (segmentCount < segmentWindowSize) 0 else segmentWriteIndex
        val oldest = segmentWindow[oldestIndex]
        if (oldest <= 1e-6) return 0.0

        val totalDelta = candidateLatestHz - oldest
        val totalAbsPath = run {
            var path = 0.0
            var prev = oldest
            for (k in 1 until segmentCount) {
                val idx = (oldestIndex + k) % segmentWindowSize
                val v = segmentWindow[idx]
                path += abs(v - prev)
                prev = v
            }
            path += abs(candidateLatestHz - prev)
            path
        }

        // Monotonicity coherence: 1.0 for pure directional glide, near 0 for back-and-forth jitter
        val coherence = if (totalAbsPath > 1e-6) abs(totalDelta) / totalAbsPath else 0.0
        if (coherence < 0.60) return 0.0
        return totalDelta / oldest
    }

    private fun computeStabilityScore(spreadRatio: Double, driftRatio: Double): Float {
        val penalty = (spreadRatio / max(config.stableSpreadRatio * 2.5, 1e-4)) +
            (abs(driftRatio) / max(config.changingDriftRatio * 3.0, 1e-4)) * 0.5
        return (1.0 - penalty).toFloat().coerceIn(0f, 1f)
    }

    private fun recordObservation(obs: FrequencyObservation) {
        if (observations.size >= config.maxHistorySize) {
            observations.removeFirst()
        }
        observations.addLast(obs)
    }

    private fun publishSnapshot(
        rawFrequencyHz: Double?,
        jumpDetected: Boolean,
        outlierRejected: Boolean,
        diagnosticMessageFa: String
    ): TemporalFrequencySnapshot {
        val exposedTrackedHz = if (trackingState == FrequencyTrackingState.IDLE || trackingState == FrequencyTrackingState.UNRELIABLE) {
            null
        } else {
            trackedFrequencyHz
        }
        val exposedStableHz = if (exposedTrackedHz == null) null else stableFrequencyHz

        val snapshot = TemporalFrequencySnapshot(
            trackedFrequencyHz = exposedTrackedHz,
            rawFrequencyHz = rawFrequencyHz,
            stableFrequencyHz = exposedStableHz,
            trackingConfidence = trackingConfidence,
            stabilityScore = stabilityScore,
            state = trackingState,
            jumpDetected = jumpDetected,
            outlierRejected = outlierRejected,
            validObservationCount = validObservationCount,
            missingObservationCount = missingObservationCount,
            rejectedObservationCount = rejectedObservationCount,
            lastValidTimestampMs = lastValidTimestampMs,
            diagnosticMessageFa = diagnosticMessageFa
        )
        lastSnapshot = snapshot
        return snapshot
    }
}
