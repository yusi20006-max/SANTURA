package com.example.santuracademy.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Phase 2-D Tuning Assessment Engine Unit Tests.
 * Pure JVM tests — zero Android or UI dependencies.
 */
class DefaultTuningAssessmentEngineTest {

    private val engine = DefaultTuningAssessmentEngine(
        defaultConfig = TuningAssessmentConfig(
            inTuneToleranceCents = 10.0,
            minConfidence = 0.72f
        )
    )

    @Test
    fun `verified target with matching frequency returns IN_TUNE with near-zero cents`() {
        val result = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 440.5,
                measurementConfidence = 0.94f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED,
                positionId = "synthetic_pos_1"
            )
        )

        assertEquals(TuningAssessmentStatus.IN_TUNE, result.status)
        assertTrue(result.isTargetVerified)
        assertTrue(result.isEvaluatedJudgment)
        assertNotNull(result.deviationCents)
        assertNotNull(result.deviationHz)
        assertEquals(0.5, result.deviationHz!!, 1e-6)
        assertEquals(1.966, result.deviationCents!!, 0.02)
        assertEquals(TuningDiagnosticCode.WITHIN_TOLERANCE, result.diagnosticCode)
    }

    @Test
    fun `verified target with flat frequency returns BELOW_TARGET with exact negative cents`() {
        // Exactly 1 semitone (-100 cents) below 440 Hz
        val oneSemitoneFlat = 440.0 * 2.0.pow(-1.0 / 12.0)
        val result = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = oneSemitoneFlat,
                measurementConfidence = 0.90f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )

        assertEquals(TuningAssessmentStatus.BELOW_TARGET, result.status)
        assertTrue(result.isEvaluatedJudgment)
        assertEquals(-100.0, result.deviationCents!!, 1e-6)
        assertTrue(result.deviationHz!! < 0.0)
        assertEquals(TuningDiagnosticCode.FLAT_BELOW_TOLERANCE, result.diagnosticCode)
    }

    @Test
    fun `verified target with sharp frequency returns ABOVE_TARGET with exact positive cents`() {
        // Exactly 1 octave (+1200 cents) above 220 Hz
        val result = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 440.0,
                measurementConfidence = 0.95f,
                targetFrequencyHz = 220.0,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )

        assertEquals(TuningAssessmentStatus.ABOVE_TARGET, result.status)
        assertTrue(result.isEvaluatedJudgment)
        assertEquals(1200.0, result.deviationCents!!, 1e-6)
        assertEquals(220.0, result.deviationHz!!, 1e-6)
        assertEquals(TuningDiagnosticCode.SHARP_ABOVE_TOLERANCE, result.diagnosticCode)
    }

    @Test
    fun `configurable tolerance window changes classification cleanly`() {
        // +15 cents above 440 Hz
        val sharp15Cents = 440.0 * 2.0.pow(15.0 / 1200.0)
        val input = TuningAssessmentInput(
            measuredFrequencyHz = sharp15Cents,
            measurementConfidence = 0.92f,
            targetFrequencyHz = 440.0,
            targetValidationState = TuningTargetValidationState.VERIFIED
        )

        val strictResult = engine.assess(input, TuningAssessmentConfig(inTuneToleranceCents = 10.0))
        val relaxedResult = engine.assess(input, TuningAssessmentConfig(inTuneToleranceCents = 20.0))

        assertEquals(TuningAssessmentStatus.ABOVE_TARGET, strictResult.status)
        assertEquals(TuningAssessmentStatus.IN_TUNE, relaxedResult.status)
        assertEquals(15.0, strictResult.deviationCents!!, 1e-6)
        assertEquals(15.0, relaxedResult.deviationCents!!, 1e-6)
    }

    @Test
    fun `unverified targets NEVER produce tuning judgment or cents even when numeric target matches exactly`() {
        listOf(
            TuningTargetValidationState.PENDING_EXPERT_VALIDATION to TuningDiagnosticCode.TARGET_PENDING_EXPERT_VALIDATION,
            TuningTargetValidationState.REJECTED to TuningDiagnosticCode.TARGET_REJECTED
        ).forEach { (state, expectedCode) ->
            val result = engine.assess(
                TuningAssessmentInput(
                    measuredFrequencyHz = 440.0,
                    measurementConfidence = 0.99f,
                    targetFrequencyHz = 440.0, // exact match numerically, but UNVERIFIED!
                    targetValidationState = state,
                    positionId = "santur9_yellow_01"
                )
            )
            assertEquals(TuningAssessmentStatus.TARGET_UNVERIFIED, result.status)
            assertFalse(result.isTargetVerified)
            assertFalse(result.isEvaluatedJudgment)
            assertNull("deviationCents must be null for unverified target", result.deviationCents)
            assertNull("deviationHz must be null for unverified target", result.deviationHz)
            assertEquals(expectedCode, result.diagnosticCode)
        }
    }

    @Test
    fun `missing target or INCOMPLETE status returns TARGET_UNAVAILABLE and never substitutes zero`() {
        val missingVerified = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 440.0,
                measurementConfidence = 0.95f,
                targetFrequencyHz = null,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )
        assertEquals(TuningAssessmentStatus.TARGET_UNAVAILABLE, missingVerified.status)
        assertNull(missingVerified.targetFrequencyHz)
        assertNull(missingVerified.deviationCents)
        assertNull(missingVerified.deviationHz)
        assertEquals(TuningDiagnosticCode.TARGET_MISSING, missingVerified.diagnosticCode)

        val incomplete = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 440.0,
                measurementConfidence = 0.95f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.INCOMPLETE
            )
        )
        assertEquals(TuningAssessmentStatus.TARGET_UNAVAILABLE, incomplete.status)
        assertNull(incomplete.deviationCents)
        assertEquals(TuningDiagnosticCode.TARGET_INCOMPLETE, incomplete.diagnosticCode)
    }

    @Test
    fun `low confidence or missing measured frequency returns LOW_CONFIDENCE with null deviations`() {
        val lowConf = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 440.0,
                measurementConfidence = 0.40f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )
        assertEquals(TuningAssessmentStatus.LOW_CONFIDENCE, lowConf.status)
        assertFalse(lowConf.isEvaluatedJudgment)
        assertNull(lowConf.deviationCents)
        assertNull(lowConf.deviationHz)
        assertEquals(TuningDiagnosticCode.MEASUREMENT_LOW_CONFIDENCE, lowConf.diagnosticCode)

        val noMeasurement = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = null,
                measurementConfidence = 0.95f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )
        assertEquals(TuningAssessmentStatus.LOW_CONFIDENCE, noMeasurement.status)
        assertNull(noMeasurement.deviationCents)
        assertEquals(TuningDiagnosticCode.MEASUREMENT_UNAVAILABLE, noMeasurement.diagnosticCode)
    }

    @Test
    fun `zero, negative, NaN, and infinite measured or target frequencies return INVALID_INPUT`() {
        val badFrequencies = listOf(0.0, -440.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)

        badFrequencies.forEach { badMeasured ->
            val res = engine.assess(
                TuningAssessmentInput(
                    measuredFrequencyHz = badMeasured,
                    measurementConfidence = 0.90f,
                    targetFrequencyHz = 440.0,
                    targetValidationState = TuningTargetValidationState.VERIFIED
                )
            )
            assertEquals("Expected INVALID_INPUT for measured=$badMeasured", TuningAssessmentStatus.INVALID_INPUT, res.status)
            assertEquals(TuningDiagnosticCode.INVALID_MEASURED_FREQUENCY, res.diagnosticCode)
            assertNull(res.deviationCents)
            assertNull(res.deviationHz)
        }

        badFrequencies.forEach { badTarget ->
            val res = engine.assess(
                TuningAssessmentInput(
                    measuredFrequencyHz = 440.0,
                    measurementConfidence = 0.90f,
                    targetFrequencyHz = badTarget,
                    targetValidationState = TuningTargetValidationState.VERIFIED
                )
            )
            assertEquals("Expected INVALID_INPUT for target=$badTarget", TuningAssessmentStatus.INVALID_INPUT, res.status)
            assertEquals(TuningDiagnosticCode.INVALID_TARGET_FREQUENCY, res.diagnosticCode)
            assertNull(res.deviationCents)
            assertNull(res.deviationHz)
        }
    }

    @Test
    fun `out-of-range frequency and invalid confidence values return INVALID_INPUT`() {
        val outOfRange = engine.assess(
            TuningAssessmentInput(
                measuredFrequencyHz = 5.0, // below 20 Hz minValidFrequencyHz
                measurementConfidence = 0.95f,
                targetFrequencyHz = 440.0,
                targetValidationState = TuningTargetValidationState.VERIFIED
            )
        )
        assertEquals(TuningAssessmentStatus.INVALID_INPUT, outOfRange.status)
        assertEquals(TuningDiagnosticCode.MEASURED_OUT_OF_RANGE, outOfRange.diagnosticCode)

        listOf(-0.1f, 1.1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { badConf ->
            val res = engine.assess(
                TuningAssessmentInput(
                    measuredFrequencyHz = 440.0,
                    measurementConfidence = badConf,
                    targetFrequencyHz = 440.0,
                    targetValidationState = TuningTargetValidationState.VERIFIED
                )
            )
            assertEquals("Expected INVALID_INPUT for confidence=$badConf", TuningAssessmentStatus.INVALID_INPUT, res.status)
            assertEquals(TuningDiagnosticCode.INVALID_CONFIDENCE, res.diagnosticCode)
            assertNull(res.deviationCents)
        }
    }
}
