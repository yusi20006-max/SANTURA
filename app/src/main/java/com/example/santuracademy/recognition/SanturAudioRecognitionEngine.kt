package com.example.santuracademy.recognition

import com.example.santuracademy.audio.AudioFrame
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyAnalyzer
import com.example.santuracademy.audio.RecognitionFrequencyTracker
import com.example.santuracademy.audio.RecognitionTrackerConfig
import com.example.santuracademy.audio.RecognitionTrackingSnapshot
import com.example.santuracademy.audio.RecognitionTrackingState
import com.example.santuracademy.audio.SignalDiagnostics
import com.example.santuracademy.audio.SignalQualityAnalyzer
import com.example.santuracademy.audio.SignalQualityConfig
import com.example.santuracademy.audio.SignalQualitySnapshot
import com.example.santuracademy.audio.SignalQualityStatus
import com.example.santuracademy.audio.YinFrequencyAnalyzer
import com.example.santuracademy.instrument.profile.AudioProfileMappingContract
import com.example.santuracademy.instrument.profile.AudioSignalQualityInput
import com.example.santuracademy.instrument.profile.AudioToProfileMappingRequest
import com.example.santuracademy.instrument.profile.AudioToProfileOutcome
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InvalidProfileReason
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.UnknownMappingReason
import com.example.santuracademy.instrument.profile.ValidationProvenance

/**
 * Phase 3-H Layer 4: Explicit musical mapping gate outcome.
 * Strictly prohibits exposing unvalidated notes, kharaks, or fabricated confidence.
 */
enum class RecognitionMappingStatus(val labelFa: String) {
    VALIDATED_MAPPING("نگاشت موسیقایی تأییدشده"),
    UNKNOWN_MAPPING("نگاشت موسیقایی تأیید نشده"),
    INVALID_PROFILE("پروفایل ساز معتبر نیست")
}

/**
 * Validated musical recognition result — constructed ONLY when Layer 1..3 quality/stability gates
 * AND Phase 3-G [AudioProfileMappingContract] expert-validation + provenance + version checks ALL pass.
 */
data class ValidatedMusicalMatch(
    val entryId: String,
    val sectionId: String,
    val groupId: String,
    val kharakIndex: Int?,
    val slotId: String,
    val noteNameFa: String?,
    val scientificPitchLabel: String?,
    val expectedFrequencyHz: Double,
    val measuredFrequencyHz: Double,
    val deviationCents: Double,
    val confidence: Float,
    val provenance: ValidationProvenance
)

/**
 * Immutable 4-layer recognition result published by [SanturAudioRecognitionEngine].
 *
 * Guarantees:
 * - Layer 1 ([signalQuality]), Layer 2 ([frequencyAnalysis]), Layer 3 ([tracking]), and
 *   Layer 4 ([mappingStatus] / [validatedMatch]) remain cleanly separated and inspectable.
 * - [validatedMatch] is strictly `null` unless [mappingStatus] == [RecognitionMappingStatus.VALIDATED_MAPPING].
 * - Never guesses Santur notes, kharaks, Koron/Sori, or musical accuracy scores.
 */
data class AudioRecognitionSnapshot(
    val sessionTag: String,
    val profileId: String?,
    val profileVersion: Int?,
    val signalQuality: SignalQualitySnapshot,
    val frequencyAnalysis: FrequencyAnalysisResult,
    val tracking: RecognitionTrackingSnapshot,
    val mappingStatus: RecognitionMappingStatus,
    val validatedMatch: ValidatedMusicalMatch?,
    val unknownReason: UnknownMappingReason? = null,
    val invalidProfileReason: InvalidProfileReason? = null,
    val mappingStatusHeadlineFa: String,
    val mappingStatusGuidanceFa: String,
    val processingDurationMicros: Long = 0L
) {
    init {
        if (mappingStatus == RecognitionMappingStatus.VALIDATED_MAPPING) {
            require(validatedMatch != null) {
                "validatedMatch must be non-null when mappingStatus is VALIDATED_MAPPING"
            }
        } else {
            require(validatedMatch == null) {
                "validatedMatch must be null when mappingStatus is $mappingStatus (zero unvalidated note guessing)"
            }
        }
    }

    val isNoteRecognitionAvailable: Boolean
        get() = mappingStatus == RecognitionMappingStatus.VALIDATED_MAPPING && validatedMatch != null

    val measuredFrequencyHz: Double?
        get() = tracking.trackedFrequencyHz ?: frequencyAnalysis.estimatedFrequencyHz

    companion object {
        fun inactive(
            sessionTag: String = "inactive",
            profile: SanturInstrumentProfile? = null
        ): AudioRecognitionSnapshot {
            val isDemoOrInvalid = profile == null ||
                profile.category == InstrumentProfileCategory.DEMONSTRATION ||
                profile.overallValidationStatus == ExpertValidationStatus.REJECTED ||
                profile.overallValidationStatus == ExpertValidationStatus.SUPERSEDED
            val mappingStatus = if (isDemoOrInvalid && profile != null) {
                RecognitionMappingStatus.INVALID_PROFILE
            } else {
                RecognitionMappingStatus.UNKNOWN_MAPPING
            }
            val headline = if (mappingStatus == RecognitionMappingStatus.INVALID_PROFILE) {
                "پروفایل ساز معتبر نیست"
            } else {
                "نگاشت موسیقایی تأیید نشده"
            }
            val guidance = if (mappingStatus == RecognitionMappingStatus.INVALID_PROFILE) {
                "تشخیص نت در دسترس نیست"
            } else {
                "برای تشخیص نت به پروفایل معتبر نیاز است"
            }
            return AudioRecognitionSnapshot(
                sessionTag = sessionTag,
                profileId = profile?.profileId,
                profileVersion = profile?.version,
                signalQuality = SignalQualitySnapshot.inactive(),
                frequencyAnalysis = FrequencyAnalysisResult.inactive(),
                tracking = RecognitionTrackingSnapshot.idle(sessionTag),
                mappingStatus = mappingStatus,
                validatedMatch = null,
                unknownReason = if (mappingStatus == RecognitionMappingStatus.UNKNOWN_MAPPING) {
                    UnknownMappingReason.NO_VALIDATED_MUSICAL_MAPPING
                } else {
                    null
                },
                invalidProfileReason = if (profile?.category == InstrumentProfileCategory.DEMONSTRATION) {
                    InvalidProfileReason.DEMONSTRATION_PROFILE_FORBIDDEN
                } else {
                    null
                },
                mappingStatusHeadlineFa = headline,
                mappingStatusGuidanceFa = guidance
            )
        }
    }
}

/**
 * Phase 3-H Four-Layer Audio Recognition Engine & Validated Mapping Integrator.
 *
 * Strictly coordinates:
 * 1. Layer 1: [SignalQualityAnalyzer] (RMS, Peak, dBFS, Noise Floor, reliable SNR, Clipping, Silence, Stability)
 * 2. Layer 2: [FrequencyAnalyzer] (FFT-accelerated YIN with harmonic & transient guards)
 * 3. Layer 3: [RecognitionFrequencyTracker] (Bounded median + outlier rejection + transition & decay tracking)
 * 4. Layer 4: [AudioProfileMappingContract] (Phase 3-G Expert Validation + Provenance + Scope + Version Gate)
 *
 * Lives in `com.example.santuracademy.recognition` so `audio` stays 100% instrument-agnostic and
 * `instrument` stays 100% audio-agnostic (acyclic architecture preserved).
 */
class SanturAudioRecognitionEngine(
    private val signalQualityAnalyzer: SignalQualityAnalyzer = SignalQualityAnalyzer(SignalQualityConfig()),
    private val frequencyAnalyzer: FrequencyAnalyzer = YinFrequencyAnalyzer(),
    private val frequencyTracker: RecognitionFrequencyTracker = RecognitionFrequencyTracker(RecognitionTrackerConfig())
) {
    private val lock = Any()
    private var currentSessionTag: String = "initial"
    private var boundProfileId: String? = null
    private var boundProfileVersion: Int? = null
    private var lastSnapshot: AudioRecognitionSnapshot = AudioRecognitionSnapshot.inactive(currentSessionTag)

    fun currentSnapshot(): AudioRecognitionSnapshot = synchronized(lock) { lastSnapshot }

    /**
     * Safely resets all 3 stateful analysis/tracking layers and binds a new session tag.
     * Must be invoked on Start, Stop, Pause, Learner Switch, Profile Change, and Session Termination
     * so zero audio history ever leaks across sessions.
     */
    fun resetSession(
        newSessionTag: String = "session_${System.nanoTime()}",
        activeProfile: SanturInstrumentProfile? = null
    ): AudioRecognitionSnapshot = synchronized(lock) {
        currentSessionTag = newSessionTag
        boundProfileId = activeProfile?.profileId
        boundProfileVersion = activeProfile?.version
        signalQualityAnalyzer.reset()
        frequencyTracker.reset(newSessionTag)
        val inactive = AudioRecognitionSnapshot.inactive(
            sessionTag = newSessionTag,
            profile = activeProfile
        )
        lastSnapshot = inactive
        inactive
    }

    /**
     * End-to-end 4-layer processing starting directly from raw PCM-16 samples (ideal for offline
     * synthetic testing, benchmarks, and standalone recognition pipelines).
     */
    fun processSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long,
        profile: SanturInstrumentProfile?,
        requestedProfileId: String? = profile?.profileId,
        requestedProfileVersion: Int? = profile?.version,
        sampleCount: Int = samples.size,
        channelCount: Int = 1,
        sequenceNumber: Long? = null
    ): AudioRecognitionSnapshot = synchronized(lock) {
        val startNanos = System.nanoTime()
        resetIfProfileChangedLocked(profile)

        val freqResult = frequencyAnalyzer.analyzeSamples(
            samples = samples,
            sampleRateHz = sampleRateHz,
            sampleCount = sampleCount,
            channelCount = channelCount,
            sequenceNumber = sequenceNumber,
            timestampMs = timestampMs
        )
        val signalQuality = signalQualityAnalyzer.analyzeSamples(
            samples = samples,
            sampleCount = sampleCount,
            frequencyResult = freqResult
        )
        val tracking = frequencyTracker.update(
            signalQuality = signalQuality,
            frequencyResult = freqResult
        )

        val result = resolveLayer4Locked(
            signalQuality = signalQuality,
            frequencyResult = freqResult,
            tracking = tracking,
            profile = profile,
            requestedProfileId = requestedProfileId,
            requestedProfileVersion = requestedProfileVersion,
            processingMicros = ((System.nanoTime() - startNanos).coerceAtLeast(0L)) / 1000L
        )
        lastSnapshot = result
        result
    }

    fun processFrame(
        frame: AudioFrame,
        profile: SanturInstrumentProfile?,
        requestedProfileId: String? = profile?.profileId,
        requestedProfileVersion: Int? = profile?.version
    ): AudioRecognitionSnapshot = processSamples(
        samples = frame.pcmSamples,
        sampleRateHz = frame.sampleRateHz,
        timestampMs = frame.timestampMs,
        profile = profile,
        requestedProfileId = requestedProfileId,
        requestedProfileVersion = requestedProfileVersion,
        sampleCount = frame.sampleCount,
        channelCount = frame.channelCount,
        sequenceNumber = frame.sequenceNumber
    )

    /**
     * Live pipeline integration path: reuses already-computed [SignalDiagnostics] and
     * [FrequencyAnalysisResult] from [com.example.santuracademy.audio.LiveAudioEngine]
     * so PCM frames are never analyzed twice on the device CPU.
     */
    fun processLiveFrameOutputs(
        diagnostics: SignalDiagnostics,
        frequencyResult: FrequencyAnalysisResult,
        profile: SanturInstrumentProfile?,
        requestedProfileId: String? = profile?.profileId,
        requestedProfileVersion: Int? = profile?.version
    ): AudioRecognitionSnapshot = synchronized(lock) {
        val startNanos = System.nanoTime()
        resetIfProfileChangedLocked(profile)

        val signalQuality = signalQualityAnalyzer.analyzeDiagnostics(
            diagnostics = diagnostics,
            frequencyResult = frequencyResult
        )
        val tracking = frequencyTracker.update(
            signalQuality = signalQuality,
            frequencyResult = frequencyResult
        )

        val result = resolveLayer4Locked(
            signalQuality = signalQuality,
            frequencyResult = frequencyResult,
            tracking = tracking,
            profile = profile,
            requestedProfileId = requestedProfileId,
            requestedProfileVersion = requestedProfileVersion,
            processingMicros = frequencyResult.processingDurationMicros +
                (((System.nanoTime() - startNanos).coerceAtLeast(0L)) / 1000L)
        )
        lastSnapshot = result
        result
    }

    private fun resetIfProfileChangedLocked(profile: SanturInstrumentProfile?) {
        val nextId = profile?.profileId
        val nextVer = profile?.version
        if ((boundProfileId != null || boundProfileVersion != null) &&
            (boundProfileId != nextId || boundProfileVersion != nextVer)
        ) {
            currentSessionTag = "profile_switch_${System.nanoTime()}"
            signalQualityAnalyzer.reset()
            frequencyTracker.reset(currentSessionTag)
        }
        boundProfileId = nextId
        boundProfileVersion = nextVer
    }

    private fun resolveLayer4Locked(
        signalQuality: SignalQualitySnapshot,
        frequencyResult: FrequencyAnalysisResult,
        tracking: RecognitionTrackingSnapshot,
        profile: SanturInstrumentProfile?,
        requestedProfileId: String?,
        requestedProfileVersion: Int?,
        processingMicros: Long
    ): AudioRecognitionSnapshot {
        val effectiveProfileId = requestedProfileId ?: profile?.profileId.orEmpty()
        val effectiveProfileVersion = requestedProfileVersion ?: profile?.version ?: -1

        // 1. Always enforce profile validity & governance checks first via AudioProfileMappingContract
        //    so DEMO, REJECTED, SUPERSEDED, wrong-ID, wrong-version, or incomplete provenance
        //    always report INVALID_PROFILE honestly even during silence.
        if (profile == null) {
            return AudioRecognitionSnapshot(
                sessionTag = currentSessionTag,
                profileId = effectiveProfileId.ifBlank { null },
                profileVersion = if (effectiveProfileVersion > 0) effectiveProfileVersion else null,
                signalQuality = signalQuality,
                frequencyAnalysis = frequencyResult,
                tracking = tracking,
                mappingStatus = RecognitionMappingStatus.INVALID_PROFILE,
                validatedMatch = null,
                invalidProfileReason = InvalidProfileReason.PROFILE_MISSING,
                mappingStatusHeadlineFa = "پروفایل ساز معتبر نیست",
                mappingStatusGuidanceFa = "تشخیص نت در دسترس نیست — برای تشخیص نت به پروفایل معتبر نیاز است.",
                processingDurationMicros = processingMicros
            )
        }

        // Map Layer 1 signal quality into Phase 3-G AudioSignalQualityInput
        val contractQuality = mapSignalQualityToContractInput(signalQuality, tracking)

        // Gate Layer 4 strictly on BOTH Layer 1 USABLE quality AND Layer 3 STABLE tracking
        val stableHz = if (signalQuality.isUsable && tracking.isStableForMapping) {
            tracking.trackedFrequencyHz
        } else {
            null
        }
        val measurementReliable = signalQuality.isUsable &&
            tracking.isStableForMapping &&
            stableHz != null &&
            stableHz.isFinite() &&
            stableHz > 0.0

        val contractResult = AudioProfileMappingContract.resolve(
            AudioToProfileMappingRequest(
                measuredFrequencyHz = stableHz,
                signalQuality = contractQuality,
                confidence = if (measurementReliable) tracking.confidence else 0f,
                isMeasurementReliable = measurementReliable,
                instrumentProfileId = effectiveProfileId,
                instrumentProfileVersion = effectiveProfileVersion,
                profile = profile
            )
        )

        return when (val outcome = contractResult.outcome) {
            is AudioToProfileOutcome.InvalidProfile -> {
                AudioRecognitionSnapshot(
                    sessionTag = currentSessionTag,
                    profileId = profile.profileId,
                    profileVersion = profile.version,
                    signalQuality = signalQuality,
                    frequencyAnalysis = frequencyResult,
                    tracking = tracking,
                    mappingStatus = RecognitionMappingStatus.INVALID_PROFILE,
                    validatedMatch = null,
                    invalidProfileReason = outcome.reason,
                    mappingStatusHeadlineFa = "پروفایل ساز معتبر نیست",
                    mappingStatusGuidanceFa = "تشخیص نت در دسترس نیست — ${outcome.messageFa}",
                    processingDurationMicros = processingMicros
                )
            }

            is AudioToProfileOutcome.UnknownMapping -> {
                val report = InstrumentProfileValidationService.evaluateProfile(profile, effectiveProfileVersion)
                val headline = if (!report.isMusicalMappingUsable) {
                    "نگاشت موسیقایی تأیید نشده"
                } else {
                    when (outcome.reason) {
                        UnknownMappingReason.LOW_SIGNAL_QUALITY -> signalQuality.status.labelFa
                        UnknownMappingReason.UNRELIABLE_MEASUREMENT -> tracking.state.labelFa
                        UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY -> "نگاشت موسیقایی تأیید نشده"
                        else -> "نگاشت موسیقایی تأیید نشده"
                    }
                }
                val guidance = if (!report.isMusicalMappingUsable) {
                    "برای تشخیص نت به پروفایل معتبر نیاز است"
                } else {
                    when (outcome.reason) {
                        UnknownMappingReason.LOW_SIGNAL_QUALITY -> signalQuality.guidanceMessageFa
                        UnknownMappingReason.UNRELIABLE_MEASUREMENT ->
                            if (tracking.state == RecognitionTrackingState.IDLE) {
                                "در حال شنیدن"
                            } else {
                                "صدای ساز را واضح‌تر اجرا کنید"
                            }
                        else -> outcome.messageFa
                    }
                }
                AudioRecognitionSnapshot(
                    sessionTag = currentSessionTag,
                    profileId = profile.profileId,
                    profileVersion = profile.version,
                    signalQuality = signalQuality,
                    frequencyAnalysis = frequencyResult,
                    tracking = tracking,
                    mappingStatus = RecognitionMappingStatus.UNKNOWN_MAPPING,
                    validatedMatch = null,
                    unknownReason = outcome.reason,
                    mappingStatusHeadlineFa = headline,
                    mappingStatusGuidanceFa = guidance,
                    processingDurationMicros = processingMicros
                )
            }

            is AudioToProfileOutcome.ValidatedMapping -> {
                // Double-check kharak index ONLY from the validated profile's structural spec
                val kharakIndex = profile.structuralSpec.stringGroups
                    .firstOrNull { it.groupId == outcome.groupId }
                    ?.kharakIndex
                val match = ValidatedMusicalMatch(
                    entryId = outcome.entryId,
                    sectionId = outcome.sectionId,
                    groupId = outcome.groupId,
                    kharakIndex = kharakIndex,
                    slotId = outcome.slotId,
                    noteNameFa = outcome.musicalLabelFa,
                    scientificPitchLabel = outcome.scientificPitchLabel,
                    expectedFrequencyHz = outcome.expectedFrequencyHz,
                    measuredFrequencyHz = stableHz!!,
                    deviationCents = outcome.deviationCents,
                    confidence = tracking.confidence,
                    provenance = outcome.provenance
                )
                AudioRecognitionSnapshot(
                    sessionTag = currentSessionTag,
                    profileId = profile.profileId,
                    profileVersion = profile.version,
                    signalQuality = signalQuality,
                    frequencyAnalysis = frequencyResult,
                    tracking = tracking,
                    mappingStatus = RecognitionMappingStatus.VALIDATED_MAPPING,
                    validatedMatch = match,
                    mappingStatusHeadlineFa = "نگاشت موسیقایی تأییدشده",
                    mappingStatusGuidanceFa = "تطبیق صرفاً بر اساس نگاشت تأییدشده توسط متخصص انجام شد.",
                    processingDurationMicros = processingMicros
                )
            }
        }
    }

    private fun mapSignalQualityToContractInput(
        signalQuality: SignalQualitySnapshot,
        tracking: RecognitionTrackingSnapshot
    ): AudioSignalQualityInput = when (signalQuality.status) {
        SignalQualityStatus.USABLE -> {
            if (tracking.isStableForMapping && signalQuality.signalStability >= 0.75f) {
                AudioSignalQualityInput.GOOD
            } else if (tracking.isStableForMapping) {
                AudioSignalQualityInput.ACCEPTABLE
            } else {
                AudioSignalQualityInput.UNKNOWN
            }
        }
        SignalQualityStatus.SILENT -> AudioSignalQualityInput.SILENCE
        SignalQualityStatus.TOO_QUIET -> AudioSignalQualityInput.LOW_SIGNAL
        SignalQualityStatus.NOISY -> AudioSignalQualityInput.HIGH_NOISE
        SignalQualityStatus.CLIPPING -> AudioSignalQualityInput.CLIPPING
        SignalQualityStatus.UNSTABLE,
        SignalQualityStatus.ANALYZING -> AudioSignalQualityInput.UNKNOWN
    }
}
