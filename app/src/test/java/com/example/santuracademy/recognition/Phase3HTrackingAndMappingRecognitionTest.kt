package com.example.santuracademy.recognition

import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyAnalysisStatus
import com.example.santuracademy.audio.FrequencyDiagnosticCode
import com.example.santuracademy.audio.FrequencyReliabilityIndicators
import com.example.santuracademy.audio.RecognitionFrequencyTracker
import com.example.santuracademy.audio.RecognitionTrackerConfig
import com.example.santuracademy.audio.RecognitionTrackingState
import com.example.santuracademy.audio.SignalQualitySnapshot
import com.example.santuracademy.audio.SignalQualityStatus
import com.example.santuracademy.audio.SyntheticSignalGenerator
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InvalidProfileReason
import com.example.santuracademy.instrument.profile.MusicalMappingEntrySpec
import com.example.santuracademy.instrument.profile.MusicalMappingSectionSpec
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.UnknownMappingReason
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.instrument.profile.ValidationScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Phase 3-H Test Suites C & D:
 * - C. Layer 3 Frequency Tracking & Confidence Stabilizer tests
 * - D. Layer 4 Validated Musical Mapping Gate tests (full 4-layer engine integration)
 */
class Phase3HTrackingAndMappingRecognitionTest {

    private val sampleRate = 44100
    private val frameSize = 2048

    // =========================================================================
    // Helpers
    // =========================================================================

    private fun usableQuality(rmsDbfs: Float = -14.0f, stability: Float = 0.90f): SignalQualitySnapshot =
        SignalQualitySnapshot(
            status = SignalQualityStatus.USABLE,
            rmsAmplitude = 0.20f,
            peakAmplitude = 0.30f,
            rmsDbfs = rmsDbfs,
            peakDbfs = rmsDbfs + 3.0f,
            noiseFloorDbfs = -52.0f,
            snrDb = 38.0f,
            isSnrReliable = true,
            clippingDetected = false,
            nearClippingDetected = false,
            clippedSampleCount = 0,
            silenceDetected = false,
            signalStability = stability,
            isFrequencyReliable = true,
            isUsable = true,
            analyzedFrameCount = 5,
            guidanceMessageFa = "کیفیت سیگنال مناسب است"
        )

    private fun silentQuality(): SignalQualitySnapshot = SignalQualitySnapshot.inactive()

    private fun validFreqResult(
        hz: Double,
        confidence: Float = 0.93f,
        timestampMs: Long = 1000L,
        rmsDbfs: Float = -14.0f
    ): FrequencyAnalysisResult = FrequencyAnalysisResult(
        estimatedFrequencyHz = hz,
        confidence = confidence,
        rmsAmplitude = 0.20f,
        peakAmplitude = 0.30f,
        rmsDbfs = rmsDbfs,
        peakDbfs = rmsDbfs + 3.0f,
        status = FrequencyAnalysisStatus.VALID,
        reliability = FrequencyReliabilityIndicators(
            isReliable = true,
            periodicityScore = 0.95f,
            spectralFlatness = 0.02f
        ),
        sampleRateHz = sampleRate,
        sampleCount = frameSize,
        frameDurationMs = (frameSize.toDouble() / sampleRate.toDouble()) * 1000.0,
        processingDurationMicros = 800L,
        diagnosticCode = FrequencyDiagnosticCode.NONE,
        diagnosticMessageFa = "تخمین معتبر",
        timestampMs = timestampMs,
        dominantFrequencyHz = hz,
        unreliabilityReason = AudioUnreliabilityReason.NONE
    )

    private fun silenceFreqResult(timestampMs: Long = 1300L): FrequencyAnalysisResult =
        FrequencyAnalysisResult(
            estimatedFrequencyHz = null,
            confidence = 0f,
            rmsAmplitude = 0f,
            peakAmplitude = 0f,
            rmsDbfs = -96.0f,
            peakDbfs = -96.0f,
            status = FrequencyAnalysisStatus.SILENCE,
            reliability = FrequencyReliabilityIndicators(isReliable = false),
            sampleRateHz = sampleRate,
            sampleCount = frameSize,
            frameDurationMs = (frameSize.toDouble() / sampleRate.toDouble()) * 1000.0,
            processingDurationMicros = 120L,
            diagnosticCode = FrequencyDiagnosticCode.BELOW_SILENCE_THRESHOLD,
            diagnosticMessageFa = "سکوت",
            timestampMs = timestampMs,
            dominantFrequencyHz = null,
            unreliabilityReason = AudioUnreliabilityReason.SILENCE
        )

    private fun buildValidatedProfile(
        partialOnly: Boolean = false,
        profileId: String = "expert_santur_9k_h_test"
    ): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4)
        val base = SanturInstrumentProfile(
            profileId = profileId,
            nameFa = "سنتور ۹ خرک تاییدشده آزمایشی",
            creatorNameFa = "تیم کارشناسی",
            category = InstrumentProfileCategory.EXPERT_VALIDATED,
            version = 1,
            structuralSpec = structural,
            musicalMapping = InstrumentMusicalMapping(
                mappingId = "map_3h_1",
                tuningSystemLabelFa = "نگاشت آزمایشی تأییدشده",
                referenceStandardA4Hz = 440.0,
                sections = listOf(
                    MusicalMappingSectionSpec(
                        sectionId = "sec_zard",
                        titleFa = "بخش زرد",
                        scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                        entries = listOf(
                            MusicalMappingEntrySpec(
                                entryId = "e_r1",
                                groupId = "R1",
                                slotId = "R1_ZARD",
                                expectedFrequencyHz = 220.0,
                                toleranceCents = 15.0,
                                musicalLabelFa = "ورودی مرجع زرد ۱",
                                scientificPitchLabel = "A3"
                            )
                        )
                    ),
                    MusicalMappingSectionSpec(
                        sectionId = "sec_sefid",
                        titleFa = "بخش سفید",
                        scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                        entries = listOf(
                            MusicalMappingEntrySpec(
                                entryId = "e_l1",
                                groupId = "L1",
                                slotId = "L1_SEFID",
                                expectedFrequencyHz = 440.0,
                                toleranceCents = 15.0,
                                musicalLabelFa = "ورودی مرجع سفید ۱",
                                scientificPitchLabel = "A4"
                            )
                        )
                    )
                )
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )
        val scope = if (partialOnly) ValidationScope.MUSICAL_MAPPING_PARTIAL else ValidationScope.MUSICAL_MAPPING_FULL
        val provenance = ValidationProvenance(
            sourceTitleFa = "سند آزمایشی ممیزی فاز 3-H",
            sourceReference = "EXP-3H-220",
            expertName = "استاد سنتور",
            expertRoleFa = "متخصص سنتور",
            validatedProfileVersion = 1,
            validatedAtEpochMs = 1_760_000_000_000L,
            validationScope = scope
        )
        return (InstrumentProfileValidationService.applyExpertValidation(
            profile = base,
            scope = scope,
            provenance = provenance,
            targetSectionId = if (partialOnly) "sec_zard" else null
        ) as ValidationActionResult.Success).updatedProfile
    }

    private fun buildDraftOrPendingProfile(status: ExpertValidationStatus): SanturInstrumentProfile {
        val structural = SanturStructuralSpecFactory.buildStandardDualSideLayout(9, 4)
        return SanturInstrumentProfile(
            profileId = "profile_${status.name.lowercase()}",
            nameFa = "پروفایل ${status.labelFa}",
            creatorNameFa = "کاربر آزمایشی",
            category = InstrumentProfileCategory.USER_CUSTOM,
            version = 1,
            structuralSpec = structural,
            musicalMapping = InstrumentMusicalMapping(
                mappingId = "map_unval",
                tuningSystemLabelFa = "تأییدنشده",
                sections = listOf(
                    MusicalMappingSectionSpec(
                        sectionId = "sec_1",
                        titleFa = "بخش ۱",
                        scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                        validationStatus = status,
                        entries = listOf(
                            MusicalMappingEntrySpec(
                                entryId = "e_1",
                                groupId = "R1",
                                slotId = "R1_ZARD",
                                expectedFrequencyHz = 220.0,
                                toleranceCents = 15.0,
                                musicalLabelFa = "نت تأییدنشده",
                                validationStatus = status
                            )
                        )
                    )
                )
            ),
            overallValidationStatus = status,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L
        )
    }

    private fun feedCleanTone(
        engine: SanturAudioRecognitionEngine,
        hz: Double,
        profile: SanturInstrumentProfile?,
        frames: Int = 5,
        requestedProfileId: String? = profile?.profileId,
        requestedProfileVersion: Int? = profile?.version
    ): AudioRecognitionSnapshot {
        // First prime low ambient floor so SNR is positive and reliable
        val quietAmbient = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.001, seed = 55L)
        repeat(2) { idx ->
            engine.processSamples(
                samples = quietAmbient,
                sampleRateHz = sampleRate,
                timestampMs = 100L + idx * 46L,
                profile = profile,
                requestedProfileId = requestedProfileId,
                requestedProfileVersion = requestedProfileVersion
            )
        }
        val tone = SyntheticSignalGenerator.sineWave(hz, sampleRate, frameSize, amplitude = 0.45)
        var snapshot = engine.currentSnapshot()
        for (i in 0 until frames) {
            snapshot = engine.processSamples(
                samples = tone,
                sampleRateHz = sampleRate,
                timestampMs = 500L + i * 46L,
                profile = profile,
                requestedProfileId = requestedProfileId,
                requestedProfileVersion = requestedProfileVersion
            )
        }
        return snapshot
    }

    // =========================================================================
    // C. Tracking Tests (Layer 3)
    // =========================================================================

    @Test
    fun `C1 stable frequency reaches STABLE and isStableForMapping after configured coherent frames`() {
        val tracker = RecognitionFrequencyTracker(RecognitionTrackerConfig(minStableFramesForMapping = 3))

        val s1 = tracker.update(usableQuality(), validFreqResult(220.1, timestampMs = 1000L))
        assertEquals(RecognitionTrackingState.NEW_SOUND, s1.state)
        assertTrue(s1.newSoundDetected)
        assertFalse(s1.isStableForMapping)

        val s2 = tracker.update(usableQuality(), validFreqResult(220.0, timestampMs = 1046L))
        assertEquals(RecognitionTrackingState.ANALYZING, s2.state)
        assertFalse(s2.isStableForMapping)

        val s3 = tracker.update(usableQuality(), validFreqResult(219.9, timestampMs = 1092L))
        assertEquals(RecognitionTrackingState.STABLE, s3.state)
        assertTrue(s3.isStableForMapping)
        assertNotNull(s3.trackedFrequencyHz)
        assertTrue(abs(s3.trackedFrequencyHz!! - 220.0) <= 0.5)
    }

    @Test
    fun `C2 gradual frequency drift transitions to CHANGING and blocks mapping until restabilized`() {
        val tracker = RecognitionFrequencyTracker()

        // Stabilize at 220 Hz
        repeat(4) { i ->
            tracker.update(usableQuality(), validFreqResult(220.0, timestampMs = 1000L + i * 46L))
        }
        assertEquals(RecognitionTrackingState.STABLE, tracker.currentSnapshot().state)

        // Gradually glide upward by ~1.5% per frame
        val glideFreqs = listOf(222.5, 225.5, 229.0, 233.0, 237.0)
        var sawChanging = false
        glideFreqs.forEachIndexed { idx, hz ->
            val snap = tracker.update(usableQuality(), validFreqResult(hz, timestampMs = 1300L + idx * 46L))
            if (snap.state == RecognitionTrackingState.CHANGING) {
                sawChanging = true
                assertFalse("CHANGING pitch must not pass isStableForMapping", snap.isStableForMapping)
            }
        }
        assertTrue("Expected CHANGING state during gradual glide", sawChanging)
    }

    @Test
    fun `C3 single-frame sudden outlier jump is rejected without corrupting tracked pitch`() {
        val tracker = RecognitionFrequencyTracker()

        repeat(4) { i ->
            tracker.update(usableQuality(), validFreqResult(293.66, timestampMs = 1000L + i * 46L))
        }
        assertEquals(RecognitionTrackingState.STABLE, tracker.currentSnapshot().state)

        // Single wild noise spike at 612 Hz
        val spikeSnap = tracker.update(usableQuality(), validFreqResult(612.0, timestampMs = 1250L))
        assertFalse(spikeSnap.jumpConfirmed)
        assertTrue(
            "Single outlier spike must not shift tracked frequency to 612 Hz (was ${spikeSnap.trackedFrequencyHz})",
            abs(spikeSnap.trackedFrequencyHz!! - 293.66) <= 1.0
        )

        // Next frame returns to 293.66 Hz -> spike explicitly marked rejected
        val recoverySnap = tracker.update(usableQuality(), validFreqResult(293.7, timestampMs = 1300L))
        assertTrue("Returning to active pitch must flag pending spike as outlierRejected", recoverySnap.outlierRejected)
        assertTrue(abs(recoverySnap.trackedFrequencyHz!! - 293.66) <= 1.0)
    }

    @Test
    fun `C4 genuine two-frame frequency jump transitions cleanly to NEW_SOUND and then STABLE at new frequency`() {
        val tracker = RecognitionFrequencyTracker()

        repeat(4) { i ->
            tracker.update(usableQuality(), validFreqResult(220.0, timestampMs = 1000L + i * 46L))
        }
        assertEquals(RecognitionTrackingState.STABLE, tracker.currentSnapshot().state)

        // Genuine new strike at 440 Hz -> frame 1 holds pending, frame 2 confirms NEW_SOUND, frame 3 reaches STABLE
        tracker.update(usableQuality(), validFreqResult(440.0, timestampMs = 1300L))
        val confirmSnap = tracker.update(usableQuality(), validFreqResult(440.2, timestampMs = 1346L))
        assertEquals(RecognitionTrackingState.NEW_SOUND, confirmSnap.state)
        assertTrue(confirmSnap.jumpConfirmed)
        assertTrue(confirmSnap.newSoundDetected)
        assertTrue(abs(confirmSnap.trackedFrequencyHz!! - 440.1) <= 1.0)

        val stableNew = tracker.update(usableQuality(), validFreqResult(440.0, timestampMs = 1392L))
        assertEquals(RecognitionTrackingState.STABLE, stableNew.state)
        assertTrue(stableNew.isStableForMapping)
        assertTrue(abs(stableNew.trackedFrequencyHz!! - 440.0) <= 1.0)
    }

    @Test
    fun `C5 decay and silence transition cleanly through DECAYING to ENDED and IDLE`() {
        val tracker = RecognitionFrequencyTracker(RecognitionTrackerConfig(framesToEndSound = 2, framesAfterEndToIdle = 2))

        repeat(4) { i ->
            tracker.update(usableQuality(rmsDbfs = -12f), validFreqResult(220.0, timestampMs = 1000L + i * 46L, rmsDbfs = -12f))
        }
        assertEquals(RecognitionTrackingState.STABLE, tracker.currentSnapshot().state)

        // First silent frame -> DECAYING (never STABLE for mapping)
        val silentResult = silenceFreqResult(timestampMs = 1300L)
        val decaySnap = tracker.update(silentQuality(), silentResult)
        assertEquals(RecognitionTrackingState.DECAYING, decaySnap.state)
        assertFalse(decaySnap.isStableForMapping)

        // Second silent frame -> ENDED with null trackedFrequencyHz
        val endSnap = tracker.update(silentQuality(), silentResult)
        assertEquals(RecognitionTrackingState.ENDED, endSnap.state)
        assertNull(endSnap.trackedFrequencyHz)
        assertFalse(endSnap.isStableForMapping)

        // Subsequent silent frames -> IDLE
        tracker.update(silentQuality(), silentResult)
        val idleSnap = tracker.update(silentQuality(), silentResult)
        assertEquals(RecognitionTrackingState.IDLE, idleSnap.state)
        assertNull(idleSnap.trackedFrequencyHz)
    }

    @Test
    fun `C6 tracker history remains strictly bounded and reset isolates sessions completely`() {
        val maxHistory = 12
        val tracker = RecognitionFrequencyTracker(RecognitionTrackerConfig(maxHistorySize = maxHistory))
        tracker.reset("session_alpha")

        repeat(40) { i ->
            tracker.update(usableQuality(), validFreqResult(330.0, timestampMs = 1000L + i * 46L))
        }
        assertEquals(maxHistory, tracker.currentSnapshot().historySize)
        assertEquals(maxHistory, tracker.getHistorySnapshot().size)
        assertEquals("session_alpha", tracker.currentSnapshot().sessionTag)

        val afterReset = tracker.reset("session_beta")
        assertEquals("session_beta", afterReset.sessionTag)
        assertEquals(RecognitionTrackingState.IDLE, afterReset.state)
        assertEquals(0, afterReset.historySize)
        assertNull(afterReset.trackedFrequencyHz)
        assertFalse(afterReset.isStableForMapping)
        assertTrue(tracker.getHistorySnapshot().isEmpty())
    }

    // =========================================================================
    // D. Mapping Gate Tests (Layer 4 SanturAudioRecognitionEngine)
    // =========================================================================

    @Test
    fun `D1 valid expert-validated profile with stable usable 220 Hz tone returns VALIDATED_MAPPING`() {
        val profile = buildValidatedProfile(partialOnly = false)
        val engine = SanturAudioRecognitionEngine()
        engine.resetSession("session_valid", profile)

        val snap = feedCleanTone(engine, hz = 220.0, profile = profile, frames = 5)

        assertEquals(SignalQualityStatus.USABLE, snap.signalQuality.status)
        assertEquals(RecognitionTrackingState.STABLE, snap.tracking.state)
        assertEquals(RecognitionMappingStatus.VALIDATED_MAPPING, snap.mappingStatus)
        assertTrue(snap.isNoteRecognitionAvailable)
        assertNotNull(snap.validatedMatch)
        val match = snap.validatedMatch!!
        assertEquals("e_r1", match.entryId)
        assertEquals("R1", match.groupId)
        assertEquals(1, match.kharakIndex)
        assertEquals("ورودی مرجع زرد ۱", match.noteNameFa)
        assertEquals("EXP-3H-220", match.provenance.sourceReference)
    }

    @Test
    fun `D2 unvalidated profiles (GENERIC, USER_CUSTOM, DRAFT, PENDING) ALWAYS return UNKNOWN_MAPPING with null match`() {
        val unvalidatedProfiles = listOf(
            BuiltInSanturProfiles.genericNineKharakProfile(),
            buildDraftOrPendingProfile(ExpertValidationStatus.DRAFT),
            buildDraftOrPendingProfile(ExpertValidationStatus.PENDING_EXPERT_VALIDATION)
        )

        for (profile in unvalidatedProfiles) {
            val engine = SanturAudioRecognitionEngine()
            engine.resetSession("unval_${profile.profileId}", profile)
            val snap = feedCleanTone(engine, hz = 220.0, profile = profile, frames = 5)

            assertEquals(
                "Profile ${profile.profileId} (${profile.overallValidationStatus}) must return UNKNOWN_MAPPING",
                RecognitionMappingStatus.UNKNOWN_MAPPING,
                snap.mappingStatus
            )
            assertNull("Unvalidated profile must NEVER emit a musical match", snap.validatedMatch)
            assertFalse(snap.isNoteRecognitionAvailable)
            assertEquals(UnknownMappingReason.PROFILE_NOT_VALIDATED, snap.unknownReason)
        }
    }

    @Test
    fun `D3 DEMO, REJECTED, SUPERSEDED, missing, ID mismatch, version mismatch, and incomplete provenance return INVALID_PROFILE`() {
        val valid = buildValidatedProfile()

        val demo = BuiltInSanturProfiles.demonstrationNineKharakProfile()
        val rejected = (InstrumentProfileValidationService.rejectProfileOrSection(
            profile = valid,
            scope = ValidationScope.MUSICAL_MAPPING_FULL,
            expertName = "استاد",
            reasonFa = "خطای کوک"
        ) as ValidationActionResult.Success).updatedProfile
        val superseded = InstrumentProfileValidationService.markSuperseded(valid)
        val incompleteProvenance = valid.copy(overallProvenance = null)

        val cases: List<Triple<SanturInstrumentProfile?, Pair<String?, Int?>, InvalidProfileReason>> = listOf(
            Triple(null, Pair("missing_id", 1), InvalidProfileReason.PROFILE_MISSING),
            Triple(demo, Pair(demo.profileId, demo.version), InvalidProfileReason.DEMONSTRATION_PROFILE_FORBIDDEN),
            Triple(rejected, Pair(rejected.profileId, rejected.version), InvalidProfileReason.PROFILE_REJECTED),
            Triple(superseded, Pair(superseded.profileId, superseded.version), InvalidProfileReason.PROFILE_SUPERSEDED),
            Triple(valid, Pair("wrong_id", valid.version), InvalidProfileReason.PROFILE_ID_MISMATCH),
            Triple(valid, Pair(valid.profileId, valid.version + 1), InvalidProfileReason.PROFILE_VERSION_MISMATCH),
            Triple(incompleteProvenance, Pair(incompleteProvenance.profileId, incompleteProvenance.version), InvalidProfileReason.PROVENANCE_INCOMPLETE)
        )

        for ((profile, req, expectedReason) in cases) {
            val engine = SanturAudioRecognitionEngine()
            val snap = feedCleanTone(
                engine = engine,
                hz = 220.0,
                profile = profile,
                frames = 5,
                requestedProfileId = req.first,
                requestedProfileVersion = req.second
            )
            assertEquals("Expected INVALID_PROFILE for $expectedReason", RecognitionMappingStatus.INVALID_PROFILE, snap.mappingStatus)
            assertEquals(expectedReason, snap.invalidProfileReason)
            assertNull("Invalid profile must NEVER emit a validatedMatch", snap.validatedMatch)
            assertFalse(snap.isNoteRecognitionAvailable)
        }
    }

    @Test
    fun `D4 partial validation matches validated section and returns UNKNOWN_MAPPING for unvalidated section or out-of-tolerance Hz`() {
        val partial = buildValidatedProfile(partialOnly = true)
        val engine = SanturAudioRecognitionEngine()

        // 220 Hz is in validated section sec_zard -> VALIDATED_MAPPING
        val hit = feedCleanTone(engine, hz = 220.0, profile = partial, frames = 5)
        assertEquals(RecognitionMappingStatus.VALIDATED_MAPPING, hit.mappingStatus)
        assertEquals("e_r1", hit.validatedMatch?.entryId)

        // 440 Hz is in UNVALIDATED section sec_sefid -> UNKNOWN_MAPPING
        engine.resetSession("partial_unvalidated_sec", partial)
        val missSection = feedCleanTone(engine, hz = 440.0, profile = partial, frames = 5)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, missSection.mappingStatus)
        assertEquals(UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY, missSection.unknownReason)
        assertNull(missSection.validatedMatch)

        // 260 Hz is outside +-15 cents tolerance of 220 Hz -> UNKNOWN_MAPPING
        engine.resetSession("partial_out_of_tolerance", partial)
        val missTolerance = feedCleanTone(engine, hz = 260.0, profile = partial, frames = 5)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, missTolerance.mappingStatus)
        assertEquals(UnknownMappingReason.NO_MATCHING_VALIDATED_ENTRY, missTolerance.unknownReason)
        assertNull(missTolerance.validatedMatch)
    }

    @Test
    fun `D5 low-quality audio (TOO_QUIET, NOISY, CLIPPING) and unstable tracking block mapping even on expert-validated profile`() {
        val valid = buildValidatedProfile()

        // 1. TOO_QUIET
        val engineQuiet = SanturAudioRecognitionEngine()
        val quietTone = SyntheticSignalGenerator.sineWave(220.0, sampleRate, frameSize, amplitude = 0.003)
        val quietSnap = engineQuiet.processSamples(quietTone, sampleRate, 1000L, valid)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, quietSnap.mappingStatus)
        assertNull(quietSnap.validatedMatch)

        // 2. NOISY
        val engineNoisy = SanturAudioRecognitionEngine()
        val noisy = SyntheticSignalGenerator.whiteNoise(frameSize, rmsAmplitude = 0.25, seed = 919L)
        var noisySnap = engineNoisy.processSamples(noisy, sampleRate, 1000L, valid)
        repeat(4) { i ->
            noisySnap = engineNoisy.processSamples(noisy, sampleRate, 1050L + i * 46L, valid)
        }
        assertEquals(SignalQualityStatus.NOISY, noisySnap.signalQuality.status)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, noisySnap.mappingStatus)
        assertNull(noisySnap.validatedMatch)

        // 3. CLIPPING
        val engineClip = SanturAudioRecognitionEngine()
        val clipped = ShortArray(frameSize) { i -> if ((i / 18) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val clipSnap = engineClip.processSamples(clipped, sampleRate, 1000L, valid)
        assertEquals(SignalQualityStatus.CLIPPING, clipSnap.signalQuality.status)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, clipSnap.mappingStatus)
        assertNull(clipSnap.validatedMatch)

        // 4. Single frame only (NEW_SOUND, not yet STABLE) -> must NOT prematurely emit mapping
        val engineSingle = SanturAudioRecognitionEngine()
        val tone = SyntheticSignalGenerator.sineWave(220.0, sampleRate, frameSize, amplitude = 0.45)
        val singleSnap = engineSingle.processSamples(tone, sampleRate, 1000L, valid)
        assertNotEquals(RecognitionTrackingState.STABLE, singleSnap.tracking.state)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, singleSnap.mappingStatus)
        assertNull(singleSnap.validatedMatch)
    }

    @Test
    fun `D6 switching instrument profile automatically resets recognition session with zero history leakage`() {
        val valid = buildValidatedProfile(profileId = "expert_a")
        val generic = BuiltInSanturProfiles.genericNineKharakProfile()
        val engine = SanturAudioRecognitionEngine()
        engine.resetSession("sess_initial", valid)

        val beforeSwitch = feedCleanTone(engine, hz = 220.0, profile = valid, frames = 5)
        assertEquals(RecognitionMappingStatus.VALIDATED_MAPPING, beforeSwitch.mappingStatus)
        val oldSessionTag = beforeSwitch.sessionTag

        // Switch profile -> engine must auto-reset session tag & tracking history immediately
        val tone = SyntheticSignalGenerator.sineWave(220.0, sampleRate, frameSize, amplitude = 0.45)
        val afterSwitch = engine.processSamples(tone, sampleRate, 2000L, generic)

        assertNotEquals("Profile switch must generate a new sessionTag", oldSessionTag, afterSwitch.sessionTag)
        assertEquals(RecognitionMappingStatus.UNKNOWN_MAPPING, afterSwitch.mappingStatus)
        assertNull(afterSwitch.validatedMatch)
        assertTrue("History must have been reset on profile change (was ${afterSwitch.tracking.historySize})", afterSwitch.tracking.historySize <= 1)
    }
}
