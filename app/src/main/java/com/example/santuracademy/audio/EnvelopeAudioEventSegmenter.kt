package com.example.santuracademy.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Phase 2-C: Envelope-driven, instrument-independent Audio Event Segmenter.
 *
 * Consumes [OnsetDetectionResult] + optional [FrequencyAnalysisResult] per frame and manages the
 * complete sound event lifecycle:
 * `IDLE -> ATTACK -> DECAY / SUSTAIN -> RELEASE -> COMPLETED` (or `INVALID` on severe clipping).
 *
 * Key design properties:
 * - Does NOT force a `SUSTAIN` phase for percussive/decaying sounds (`sustainedDurationMs = 0.0`).
 * - Bridges brief signal dips shorter than [AudioEventSegmenterConfig.minSilenceGapMs] without
 *   fragmenting one event into multiple spurious events (`SHORT_INTERRUPTION_BRIDGED`).
 * - Discards ultra-short transient blips shorter than [AudioEventSegmenterConfig.minEventDurationMs].
 * - Finalizes overlapping events cleanly on `RE_ATTACK` (`SUPERSEDED_BY_NEW_ONSET`, `OVERLAPPING_RE_ATTACK`)
 *   and isolates each event's [TemporalFrequencyTracker] so frequency history never leaks across events.
 * - Marks severely clipped events as [EventLifecycleState.INVALID] with `reliability.isReliable = false`.
 * - Bounded memory (`maxRecentCompletedEvents`, `maxEnvelopeSamplesPerEvent`) and pure Kotlin.
 */
class EnvelopeAudioEventSegmenter(
    override val config: AudioEventSegmenterConfig = AudioEventSegmenterConfig(),
    private val trackerFactory: () -> TemporalFrequencyTracker = { AdaptiveTemporalFrequencyTracker() }
) : AudioEventSegmenter {

    override val segmenterId: String = "envelope_audio_event_segmenter_v1"

    private class ActiveEventBuilder(
        val eventId: String,
        val startTimestampMs: Long,
        val attackTimestampMs: Long,
        val tracker: TemporalFrequencyTracker,
        val maxEnvelopeSamples: Int
    ) {
        var lifecycleState: EventLifecycleState = EventLifecycleState.ATTACK
        var peakTimestampMs: Long = attackTimestampMs
        var peakAmplitude: Float = 0f
        var peakRmsAmplitude: Float = 0f
        var peakRmsDbfs: Float = -96f
        var lastFrameTimestampMs: Long = attackTimestampMs
        var lastActiveTimestampMs: Long = attackTimestampMs
        var lastActiveRmsDbfs: Float = -96f
        var lastFrameDurationMs: Double = 0.0

        var attackDurationMs: Double = 0.0
        var attackEnded: Boolean = false
        var releaseTimestampMs: Long? = null
        var continuousSilenceMs: Double = 0.0
        var sustainedDurationMs: Double = 0.0
        var consecutiveSteadyFrames: Int = 0
        var decayStartTimestampMs: Long? = null
        var decayStartRmsDbfs: Float? = null
        var lastDecayTimestampMs: Long? = null
        var lastDecayRmsDbfs: Float? = null

        var totalFrameCount: Int = 0
        var clippedFrameCount: Int = 0
        var severelyClippedFrameCount: Int = 0
        var validFrequencyFrameCount: Int = 0
        var clippingDetected: Boolean = false
        var forcedInvalidByClipping: Boolean = false

        val rmsEnvelope = ArrayList<Float>(min(maxEnvelopeSamples, 64))
        val diagnosticCodes = LinkedHashSet<EventDiagnosticCode>()

        fun appendRmsSample(rms: Float) {
            if (rmsEnvelope.size < maxEnvelopeSamples) {
                rmsEnvelope.add(rms.coerceIn(0f, 1f))
            } else {
                // Downsample in-place by averaging adjacent pairs to stay strictly bounded
                val half = rmsEnvelope.size / 2
                for (i in 0 until half) {
                    rmsEnvelope[i] = 0.5f * (rmsEnvelope[i * 2] + rmsEnvelope[i * 2 + 1])
                }
                while (rmsEnvelope.size > half) {
                    rmsEnvelope.removeAt(rmsEnvelope.lastIndex)
                }
                rmsEnvelope.add(rms.coerceIn(0f, 1f))
            }
        }

        fun computeDecayRateDbPerSec(): Float? {
            val startTs = decayStartTimestampMs ?: return null
            val startDb = decayStartRmsDbfs ?: return null
            val endTs = lastDecayTimestampMs ?: return null
            val endDb = lastDecayRmsDbfs ?: return null
            val dtSec = (endTs - startTs) / 1000.0
            if (dtSec < 0.015) return null
            val dropDb = startDb - endDb
            return if (dropDb > 0.25f) (dropDb / dtSec).toFloat() else null
        }

        fun buildSnapshot(
            finalState: EventLifecycleState = lifecycleState,
            completionReason: EventCompletionReason = EventCompletionReason.IN_PROGRESS,
            endTimestampMs: Long? = null,
            maxAllowedClippedRatio: Float
        ): AudioEvent {
            val resolvedEndTs = endTimestampMs
            val effectiveEnd = resolvedEndTs ?: (lastFrameTimestampMs + lastFrameDurationMs.toLong())
            val durationMs = max(0.0, (effectiveEnd - startTimestampMs).toDouble())
            val tracking = tracker.currentSnapshot()

            val clippedRatio = if (totalFrameCount > 0) {
                severelyClippedFrameCount.toFloat() / totalFrameCount.toFloat()
            } else {
                0f
            }
            val isSeverelyClipped = forcedInvalidByClipping || clippedRatio >= maxAllowedClippedRatio

            val resolvedCodes = LinkedHashSet(diagnosticCodes)
            if (isSeverelyClipped) {
                resolvedCodes.add(EventDiagnosticCode.SEVERE_CLIPPING)
            }
            if (validFrequencyFrameCount == 0 && (finalState == EventLifecycleState.COMPLETED || finalState == EventLifecycleState.INVALID)) {
                resolvedCodes.add(EventDiagnosticCode.NO_RELIABLE_FREQUENCY_IN_EVENT)
            }

            val resolvedLifecycle = if (isSeverelyClipped) EventLifecycleState.INVALID else finalState
            val resolvedReason = if (isSeverelyClipped && completionReason != EventCompletionReason.IN_PROGRESS) {
                EventCompletionReason.INVALID_SIGNAL
            } else {
                completionReason
            }

            val isReliable = resolvedLifecycle != EventLifecycleState.INVALID && !isSeverelyClipped
            val reliabilityScore = if (!isReliable) {
                0f
            } else {
                val clipPenalty = if (totalFrameCount > 0) {
                    (clippedFrameCount.toFloat() / totalFrameCount.toFloat()) * 0.5f
                } else {
                    0f
                }
                val freqBonus = if (validFrequencyFrameCount > 0) 0.15f else 0f
                (0.85f - clipPenalty + freqBonus).coerceIn(0.1f, 1f)
            }

            return AudioEvent(
                eventId = eventId,
                startTimestampMs = startTimestampMs,
                endTimestampMs = resolvedEndTs,
                durationMs = durationMs,
                attackTimestampMs = attackTimestampMs,
                attackDurationMs = max(0.0, attackDurationMs),
                peakAmplitude = peakAmplitude.coerceIn(0f, 1f),
                peakRmsAmplitude = peakRmsAmplitude.coerceIn(0f, 1f),
                rmsEnvelopeSummary = rmsEnvelope.toList(),
                decayRateDbPerSec = computeDecayRateDbPerSec(),
                sustainedDurationMs = max(0.0, sustainedDurationMs),
                releaseTimestampMs = releaseTimestampMs,
                lifecycleState = resolvedLifecycle,
                completionReason = resolvedReason,
                frequencyObservations = tracker.getObservationsSnapshot(),
                currentFrequencyHz = tracking.trackedFrequencyHz,
                stableFrequencyHz = tracking.stableFrequencyHz,
                frequencyTrackingState = tracking.state,
                trackingConfidence = tracking.trackingConfidence,
                frequencyStabilityScore = tracking.stabilityScore,
                reliability = EventReliability(
                    isReliable = isReliable,
                    reliabilityScore = reliabilityScore,
                    clippingDetected = clippingDetected,
                    clippedFrameCount = clippedFrameCount,
                    totalFrameCount = totalFrameCount,
                    validFrequencyFrameCount = validFrequencyFrameCount
                ),
                diagnosticCodes = resolvedCodes.toSet()
            )
        }
    }

    private val lock = Any()
    private val recentCompleted = ArrayDeque<AudioEvent>(config.maxRecentCompletedEvents + 1)
    private var activeBuilder: ActiveEventBuilder? = null
    private var eventSequenceCounter: Long = 0L
    private var totalValidEventCount: Int = 0
    private var totalInvalidEventCount: Int = 0

    override fun processFrame(
        onsetResult: OnsetDetectionResult,
        frequencyResult: FrequencyAnalysisResult?
    ): EventSegmentationStep = synchronized(lock) {
        if (onsetResult.status == OnsetDetectionStatus.INACTIVE || onsetResult.status == OnsetDetectionStatus.INVALID_INPUT) {
            return@synchronized buildStep(newlyCompleted = null)
        }

        var newlyCompleted: AudioEvent? = null

        // Case A: Explicit onset detected (INITIAL_ATTACK or RE_ATTACK)
        if (onsetResult.isOnset) {
            val current = activeBuilder
            if (current != null) {
                current.diagnosticCodes.add(EventDiagnosticCode.OVERLAPPING_RE_ATTACK)
                val endTs = onsetResult.onsetTimestampMs ?: onsetResult.frameTimestampMs
                newlyCompleted = finalizeBuilder(
                    builder = current,
                    reason = EventCompletionReason.SUPERSEDED_BY_NEW_ONSET,
                    endTimestampMs = endTs
                )
                activeBuilder = null
            }

            val newBuilder = createBuilder(
                onsetTimestampMs = onsetResult.onsetTimestampMs ?: onsetResult.frameTimestampMs,
                forcedInvalid = false
            )
            ingestFrameIntoBuilder(newBuilder, onsetResult, frequencyResult, isFirstFrame = true)
            activeBuilder = newBuilder
            return@synchronized buildStep(newlyCompleted = newlyCompleted)
        }

        // Case B: Severely clipped active frame when no event is currently open -> track as INVALID event
        if (activeBuilder == null && onsetResult.status == OnsetDetectionStatus.UNRELIABLE_CLIPPING) {
            val invalidBuilder = createBuilder(
                onsetTimestampMs = onsetResult.frameTimestampMs,
                forcedInvalid = true
            )
            invalidBuilder.lifecycleState = EventLifecycleState.INVALID
            invalidBuilder.diagnosticCodes.add(EventDiagnosticCode.SEVERE_CLIPPING)
            ingestFrameIntoBuilder(invalidBuilder, onsetResult, frequencyResult, isFirstFrame = true)
            activeBuilder = invalidBuilder
            return@synchronized buildStep(newlyCompleted = null)
        }

        // Case C: No active event and no onset -> stay IDLE
        val current = activeBuilder ?: return@synchronized buildStep(newlyCompleted = null)

        // Case D: Active event exists; evaluate active vs silence/release frame
        if (onsetResult.isSignalActive) {
            // If we were in RELEASE during a short interruption (< minSilenceGapMs), bridge back cleanly!
            if (current.lifecycleState == EventLifecycleState.RELEASE) {
                current.diagnosticCodes.add(EventDiagnosticCode.SHORT_INTERRUPTION_BRIDGED)
                current.continuousSilenceMs = 0.0
                current.releaseTimestampMs = null
                current.lifecycleState = if (current.sustainedDurationMs > 0.0) {
                    EventLifecycleState.SUSTAIN
                } else {
                    EventLifecycleState.DECAY
                }
            }
            ingestFrameIntoBuilder(current, onsetResult, frequencyResult, isFirstFrame = false)
        } else {
            // Signal dropped below release threshold -> RELEASE phase & accumulate silence gap.
            // Do NOT feed trailing silence-gap confirmation frames into current.tracker, otherwise
            // silence after the sound has already ended would overwrite the event's valid tracked Hz.
            if (current.releaseTimestampMs == null) {
                current.releaseTimestampMs = onsetResult.frameTimestampMs
            }
            if (!current.forcedInvalidByClipping) {
                current.lifecycleState = EventLifecycleState.RELEASE
            }
            current.continuousSilenceMs += onsetResult.frameDurationMs
            current.lastFrameTimestampMs = onsetResult.frameTimestampMs
            current.lastFrameDurationMs = onsetResult.frameDurationMs

            if (current.continuousSilenceMs >= config.minSilenceGapMs) {
                val endTs = current.releaseTimestampMs ?: onsetResult.frameTimestampMs
                newlyCompleted = finalizeBuilder(
                    builder = current,
                    reason = EventCompletionReason.SILENCE_GAP_REACHED,
                    endTimestampMs = endTs
                )
                activeBuilder = null
            }
        }

        return@synchronized buildStep(newlyCompleted = newlyCompleted)
    }

    override fun flushActiveEvent(reason: EventCompletionReason): AudioEvent? = synchronized(lock) {
        val current = activeBuilder ?: return@synchronized null
        activeBuilder = null
        val endTs = current.releaseTimestampMs ?: (current.lastActiveTimestampMs + current.lastFrameDurationMs.toLong())
        finalizeBuilder(
            builder = current,
            reason = reason,
            endTimestampMs = endTs
        )
    }

    override fun reset() = synchronized(lock) {
        activeBuilder?.tracker?.reset()
        activeBuilder = null
        recentCompleted.clear()
        eventSequenceCounter = 0L
        totalValidEventCount = 0
        totalInvalidEventCount = 0
    }

    private fun createBuilder(onsetTimestampMs: Long, forcedInvalid: Boolean): ActiveEventBuilder {
        eventSequenceCounter += 1L
        val id = "evt_${eventSequenceCounter.toString().padStart(4, '0')}"
        val tracker = trackerFactory().apply { reset() }
        return ActiveEventBuilder(
            eventId = id,
            startTimestampMs = onsetTimestampMs,
            attackTimestampMs = onsetTimestampMs,
            tracker = tracker,
            maxEnvelopeSamples = config.maxEnvelopeSamplesPerEvent
        ).apply {
            forcedInvalidByClipping = forcedInvalid
        }
    }

    private fun ingestFrameIntoBuilder(
        builder: ActiveEventBuilder,
        onset: OnsetDetectionResult,
        frequencyResult: FrequencyAnalysisResult?,
        isFirstFrame: Boolean
    ) {
        val prevRmsDb = builder.lastActiveRmsDbfs
        val frameDtMs = max(0.0, onset.frameDurationMs)

        builder.totalFrameCount += 1
        builder.lastFrameTimestampMs = onset.frameTimestampMs
        builder.lastActiveTimestampMs = onset.frameTimestampMs
        builder.lastFrameDurationMs = frameDtMs
        builder.continuousSilenceMs = 0.0

        if (onset.clippingDetected) {
            builder.clippingDetected = true
            builder.clippedFrameCount += 1
        }
        if (onset.status == OnsetDetectionStatus.UNRELIABLE_CLIPPING) {
            builder.severelyClippedFrameCount += 1
            builder.diagnosticCodes.add(EventDiagnosticCode.SEVERE_CLIPPING)
        }

        if (onset.peakAmplitude > builder.peakAmplitude) {
            builder.peakAmplitude = onset.peakAmplitude
        }
        if (onset.rmsAmplitude >= builder.peakRmsAmplitude) {
            builder.peakRmsAmplitude = onset.rmsAmplitude
            builder.peakRmsDbfs = onset.rmsDbfs
            builder.peakTimestampMs = onset.frameTimestampMs
        }
        builder.appendRmsSample(onset.rmsAmplitude)

        // Feed frequency observation into this event's isolated tracker
        if (frequencyResult != null) {
            val snap = builder.tracker.update(frequencyResult)
            if (frequencyResult.status == FrequencyAnalysisStatus.VALID &&
                snap.trackedFrequencyHz != null
            ) {
                builder.validFrequencyFrameCount += 1
            }
        }

        // Check severe clipping ratio immediately
        val severeRatio = builder.severelyClippedFrameCount.toFloat() / builder.totalFrameCount.toFloat()
        if (builder.forcedInvalidByClipping || severeRatio >= config.maxAllowedClippedFrameRatio) {
            builder.forcedInvalidByClipping = true
            builder.lifecycleState = EventLifecycleState.INVALID
            builder.lastActiveRmsDbfs = onset.rmsDbfs
            return
        }

        val elapsedSinceAttackMs = max(0.0, (onset.frameTimestampMs - builder.attackTimestampMs).toDouble())

        if (isFirstFrame) {
            builder.lifecycleState = EventLifecycleState.ATTACK
            builder.attackDurationMs = max(onset.subFrameOffsetMs, min(frameDtMs, 15.0))
            builder.lastActiveRmsDbfs = onset.rmsDbfs
            return
        }

        val deltaDb = onset.rmsDbfs - prevRmsDb

        // Phase transitions: ATTACK -> DECAY or SUSTAIN
        if (!builder.attackEnded) {
            val stillRising = deltaDb > 0.8f && elapsedSinceAttackMs < config.maxAttackDurationMs
            if (stillRising) {
                builder.lifecycleState = EventLifecycleState.ATTACK
                builder.attackDurationMs = elapsedSinceAttackMs
            } else {
                builder.attackEnded = true
                builder.attackDurationMs = max(
                    builder.attackDurationMs,
                    max(0.0, (builder.peakTimestampMs - builder.attackTimestampMs).toDouble())
                )
                classifyPostAttackFrame(builder, onset, deltaDb, frameDtMs)
            }
        } else {
            classifyPostAttackFrame(builder, onset, deltaDb, frameDtMs)
        }

        builder.lastActiveRmsDbfs = onset.rmsDbfs
    }

    private fun classifyPostAttackFrame(
        builder: ActiveEventBuilder,
        onset: OnsetDetectionResult,
        deltaDb: Float,
        frameDtMs: Double
    ) {
        val isSteadyAmplitude = abs(deltaDb) <= config.sustainStabilityToleranceDb &&
            (builder.peakRmsDbfs - onset.rmsDbfs) < 6.0f

        if (isSteadyAmplitude) {
            builder.consecutiveSteadyFrames += 1
            if (builder.consecutiveSteadyFrames >= config.minFramesForSustain) {
                builder.lifecycleState = EventLifecycleState.SUSTAIN
                builder.sustainedDurationMs += frameDtMs
                return
            }
        } else {
            builder.consecutiveSteadyFrames = 0
        }

        // Decaying (percussive) envelope: never force SUSTAIN!
        builder.lifecycleState = EventLifecycleState.DECAY
        if (builder.decayStartTimestampMs == null) {
            builder.decayStartTimestampMs = builder.peakTimestampMs
            builder.decayStartRmsDbfs = builder.peakRmsDbfs
        }
        builder.lastDecayTimestampMs = onset.frameTimestampMs
        builder.lastDecayRmsDbfs = onset.rmsDbfs
    }

    private fun finalizeBuilder(
        builder: ActiveEventBuilder,
        reason: EventCompletionReason,
        endTimestampMs: Long
    ): AudioEvent? {
        val safeEndTs = max(endTimestampMs, builder.startTimestampMs)
        val durationMs = (safeEndTs - builder.startTimestampMs).toDouble()

        val clippedRatio = if (builder.totalFrameCount > 0) {
            builder.severelyClippedFrameCount.toFloat() / builder.totalFrameCount.toFloat()
        } else {
            0f
        }
        val isSeverelyClipped = builder.forcedInvalidByClipping || clippedRatio >= config.maxAllowedClippedFrameRatio

        // Discard ultra-short transient blips below minEventDurationMs unless they were severely clipped
        if (!isSeverelyClipped && durationMs < config.minEventDurationMs) {
            builder.diagnosticCodes.add(EventDiagnosticCode.BELOW_MIN_DURATION)
            builder.tracker.reset()
            return null
        }

        val finalState = if (isSeverelyClipped) EventLifecycleState.INVALID else EventLifecycleState.COMPLETED
        val completed = builder.buildSnapshot(
            finalState = finalState,
            completionReason = if (isSeverelyClipped) EventCompletionReason.INVALID_SIGNAL else reason,
            endTimestampMs = safeEndTs,
            maxAllowedClippedRatio = config.maxAllowedClippedFrameRatio
        )

        if (completed.lifecycleState == EventLifecycleState.INVALID) {
            totalInvalidEventCount += 1
        } else {
            totalValidEventCount += 1
        }

        if (recentCompleted.size >= config.maxRecentCompletedEvents) {
            recentCompleted.removeFirst()
        }
        recentCompleted.addLast(completed)
        builder.tracker.reset()
        return completed
    }

    private fun buildStep(newlyCompleted: AudioEvent?): EventSegmentationStep {
        val activeSnapshot = activeBuilder?.buildSnapshot(
            maxAllowedClippedRatio = config.maxAllowedClippedFrameRatio
        )
        val currentState = activeSnapshot?.lifecycleState
            ?: newlyCompleted?.lifecycleState
            ?: EventLifecycleState.IDLE

        return EventSegmentationStep(
            activeEvent = activeSnapshot,
            newlyCompletedEvent = newlyCompleted,
            recentCompletedEvents = recentCompleted.toList(),
            totalValidEventCount = totalValidEventCount,
            totalInvalidEventCount = totalInvalidEventCount,
            currentState = currentState
        )
    }
}

/**
 * Coordinates Phase 2-C onset detection, audio event segmentation, and per-event temporal
 * frequency tracking into one immutable [AudioEventEngineState] per audio frame.
 *
 * Pure Kotlin, thread-safe, and independent of Android APIs, UI, or Santur musical assumptions.
 */
class AudioEventProcessor(
    val onsetDetector: OnsetDetector = HybridSpectralEnergyOnsetDetector(),
    val eventSegmenter: AudioEventSegmenter = EnvelopeAudioEventSegmenter()
) {
    private val lock = Any()
    private var lastState: AudioEventEngineState = AudioEventEngineState.inactive()

    fun processFrame(
        frame: AudioFrame,
        frequencyResult: FrequencyAnalysisResult?
    ): AudioEventEngineState = synchronized(lock) {
        val startNanos = System.nanoTime()
        val onset = onsetDetector.processFrame(frame)
        val step = eventSegmenter.processFrame(onset, frequencyResult)
        val elapsedMicros = max(0L, (System.nanoTime() - startNanos) / 1000L)

        val activeEvent = step.activeEvent
        val lastCompleted = step.newlyCompletedEvent ?: step.recentCompletedEvents.lastOrNull()
        val displayedEvent = activeEvent ?: lastCompleted

        val trackingSnapshot = if (activeEvent != null) {
            TemporalFrequencySnapshot(
                trackedFrequencyHz = activeEvent.currentFrequencyHz,
                rawFrequencyHz = frequencyResult?.estimatedFrequencyHz,
                stableFrequencyHz = activeEvent.stableFrequencyHz,
                trackingConfidence = activeEvent.trackingConfidence,
                stabilityScore = activeEvent.frequencyStabilityScore,
                state = activeEvent.frequencyTrackingState,
                jumpDetected = false,
                outlierRejected = false,
                validObservationCount = activeEvent.frequencyObservations.size,
                missingObservationCount = 0,
                rejectedObservationCount = 0,
                lastValidTimestampMs = activeEvent.frequencyObservations.lastOrNull()?.timestampMs,
                diagnosticMessageFa = buildTrackingNoteFa(activeEvent.frequencyTrackingState)
            )
        } else if (lastCompleted != null) {
            TemporalFrequencySnapshot(
                trackedFrequencyHz = if (lastCompleted.frequencyTrackingState == FrequencyTrackingState.IDLE ||
                    lastCompleted.frequencyTrackingState == FrequencyTrackingState.UNRELIABLE
                ) {
                    null
                } else {
                    lastCompleted.stableFrequencyHz ?: lastCompleted.currentFrequencyHz
                },
                rawFrequencyHz = frequencyResult?.estimatedFrequencyHz,
                stableFrequencyHz = lastCompleted.stableFrequencyHz,
                trackingConfidence = lastCompleted.trackingConfidence,
                stabilityScore = lastCompleted.frequencyStabilityScore,
                state = lastCompleted.frequencyTrackingState,
                jumpDetected = false,
                outlierRejected = false,
                validObservationCount = lastCompleted.frequencyObservations.size,
                missingObservationCount = 0,
                rejectedObservationCount = 0,
                lastValidTimestampMs = lastCompleted.frequencyObservations.lastOrNull()?.timestampMs,
                diagnosticMessageFa = buildTrackingNoteFa(lastCompleted.frequencyTrackingState)
            )
        } else {
            TemporalFrequencySnapshot.idle()
        }

        val statusMessageFa = buildStatusMessageFa(onset, activeEvent, step.newlyCompletedEvent, displayedEvent)

        val next = AudioEventEngineState(
            isActive = true,
            lifecycleState = step.currentState,
            latestOnset = onset,
            activeEvent = activeEvent,
            lastCompletedEvent = lastCompleted,
            recentCompletedEvents = step.recentCompletedEvents,
            totalDetectedEvents = step.totalValidEventCount,
            trackingSnapshot = trackingSnapshot,
            totalProcessingDurationMicros = elapsedMicros,
            statusMessageFa = statusMessageFa
        )
        lastState = next
        next
    }

    fun flushAndDeactivate(
        messageFa: String = "تشخیص رویداد صوتی متوقف شد."
    ): AudioEventEngineState = synchronized(lock) {
        eventSegmenter.flushActiveEvent(EventCompletionReason.STREAM_STOPPED)
        onsetDetector.reset()
        eventSegmenter.reset()
        val inactive = AudioEventEngineState.inactive(messageFa = messageFa)
        lastState = inactive
        inactive
    }

    fun reset(
        messageFa: String = "وضعیت تشخیص رویداد صوتی و ردیابی زمانی بازنشانی شد."
    ): AudioEventEngineState = synchronized(lock) {
        onsetDetector.reset()
        eventSegmenter.reset()
        val inactive = AudioEventEngineState.inactive(messageFa = messageFa)
        lastState = inactive
        inactive
    }

    fun currentState(): AudioEventEngineState = synchronized(lock) { lastState }

    private fun buildTrackingNoteFa(state: FrequencyTrackingState): String = when (state) {
        FrequencyTrackingState.IDLE -> "ردیابی فرکانس در حالت انتظار است."
        FrequencyTrackingState.STABLE -> "فرکانس ردیابی‌شده در این رویداد پایدار است."
        FrequencyTrackingState.CHANGING -> "فرکانس در حال تغییر تدریجی یا انتقال است."
        FrequencyTrackingState.MISSING_OBSERVATION -> "وقفه کوتاه در مشاهده فرکانس (مقدار قبلی موقتاً حفظ شده است)."
        FrequencyTrackingState.UNRELIABLE -> "ردیابی فرکانس در این رویداد نامطمئن است."
    }

    private fun buildStatusMessageFa(
        onset: OnsetDetectionResult,
        activeEvent: AudioEvent?,
        newlyCompleted: AudioEvent?,
        displayedEvent: AudioEvent?
    ): String = when {
        onset.status == OnsetDetectionStatus.UNRELIABLE_CLIPPING ->
            "کلیپینگ شدید در سیگنال وجود دارد؛ رویداد صوتی نامعتبر علامت‌گذاری شد."
        onset.status == OnsetDetectionStatus.REJECTED_SPIKE ->
            "جهش لحظه‌ای نویز (اسپایک) رد شد و به‌عنوان رویداد ثبت نگردید."
        onset.status == OnsetDetectionStatus.REJECTED_NOISE ->
            "نویز پهن‌باند محیطی شناسایی شد و به‌عنوان رویداد ثبت نگردید."
        onset.isOnset && onset.onsetType == OnsetType.RE_ATTACK ->
            "ضربه یا حمله مجدد حین طنین تشخیص داده شد؛ رویداد جدید آغاز گردید."
        onset.isOnset ->
            "شروع رویداد صوتی جدید تشخیص داده شد."
        activeEvent != null -> when (activeEvent.lifecycleState) {
            EventLifecycleState.ATTACK -> "رویداد در مرحله حمله (Attack) است."
            EventLifecycleState.DECAY -> "رویداد در مرحله افت طنین (Decay) است."
            EventLifecycleState.SUSTAIN -> "رویداد در مرحله پایداری (Sustain) است."
            EventLifecycleState.RELEASE -> "رویداد در مرحله رهاسازی (Release) است."
            EventLifecycleState.INVALID -> "رویداد جاری به دلیل اعوجاج شدید نامعتبر است."
            else -> "رویداد صوتی فعال است."
        }
        newlyCompleted != null -> if (newlyCompleted.lifecycleState == EventLifecycleState.INVALID) {
            "رویداد قبلی به دلیل کلیپینگ شدید نامعتبر ثبت شد."
        } else {
            "رویداد صوتی با موفقیت تکمیل و ثبت شد."
        }
        displayedEvent != null -> "آماده تشخیص رویداد بعدی (آخرین رویداد ثبت شده است)."
        else -> "در حال شنیدن سیگنال؛ آماده تشخیص شروع رویداد صوتی..."
    }
}
