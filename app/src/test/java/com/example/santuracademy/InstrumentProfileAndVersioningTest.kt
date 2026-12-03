package com.example.santuracademy

import com.example.santuracademy.assessment.AssessmentExecutionStatus
import com.example.santuracademy.assessment.ExpectedMusicalEvent
import com.example.santuracademy.assessment.LessonAssessmentSpec
import com.example.santuracademy.assessment.Phase1AssessmentEngine
import com.example.santuracademy.instrument.engine.DataDrivenInstrumentEngine
import com.example.santuracademy.instrument.profile.InMemoryInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentProfileParseResult
import com.example.santuracademy.instrument.profile.InstrumentProfileParser
import com.example.santuracademy.instrument.profile.InstrumentSide
import com.example.santuracademy.instrument.profile.ParseFailureReason
import com.example.santuracademy.instrument.profile.ValidationStatus
import com.example.santuracademy.practice.InstrumentProfileAssessmentAdapter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentProfileAndVersioningTest {

    private val parser = InstrumentProfileParser()

    @Test
    fun `parser accepts valid v1_x minor and patch schema versions`() {
        val json = buildSyntheticProfileJson(
            schemaVersion = "1.2.4",
            profileId = "synthetic_11_kharak",
            kharakCount = 11
        )

        val result = parser.parse(json)
        assertTrue(result is InstrumentProfileParseResult.Success)
        val profile = (result as InstrumentProfileParseResult.Success).profile
        assertEquals("1.2.4", profile.schemaVersion)
        assertEquals(11, profile.model.kharakCount)
        assertEquals(ValidationStatus.PENDING_EXPERT_VALIDATION, profile.validationStatus)
    }

    @Test
    fun `parser rejects unsupported major schema version`() {
        val json = buildSyntheticProfileJson(
            schemaVersion = "2.0.0",
            profileId = "future_v2_profile",
            kharakCount = 12
        )

        val result = parser.parse(json)
        assertTrue(result is InstrumentProfileParseResult.Failure)
        val failure = result as InstrumentProfileParseResult.Failure
        assertEquals(ParseFailureReason.UNSUPPORTED_SCHEMA_VERSION, failure.reason)
    }

    @Test
    fun `parser rejects malformed json and invalid structure`() {
        val malformed = parser.parse("{ invalid json }")
        assertTrue(malformed is InstrumentProfileParseResult.Failure)
        assertEquals(
            ParseFailureReason.MALFORMED_JSON,
            (malformed as InstrumentProfileParseResult.Failure).reason
        )

        val zeroKharakJson = buildSyntheticProfileJson(
            schemaVersion = "1.0.0",
            profileId = "invalid_zero",
            kharakCount = 0
        )
        val invalidStructure = parser.parse(zeroKharakJson)
        assertTrue(invalidStructure is InstrumentProfileParseResult.Failure)
        assertEquals(
            ParseFailureReason.INVALID_PROFILE_STRUCTURE,
            (invalidStructure as InstrumentProfileParseResult.Failure).reason
        )
    }

    @Test
    fun `core engines support future 11-kharak and 12-kharak profiles without code changes`() = runTest {
        val repo = InMemoryInstrumentProfileRepository(parser = parser)
        val engine = DataDrivenInstrumentEngine(repo)
        val assessmentEngine = Phase1AssessmentEngine()

        val elevenJson = buildSyntheticProfileJson("1.0.0", "iranian_santur_11_kharak", 11)
        val twelveJson = buildSyntheticProfileJson("1.0.0", "iranian_santur_12_kharak", 12)

        assertTrue(repo.registerProfileJson(elevenJson) is InstrumentProfileParseResult.Success)
        assertTrue(repo.registerProfileJson(twelveJson) is InstrumentProfileParseResult.Success)

        // Load 11-Kharak profile dynamically
        val loaded11 = engine.loadProfile("iranian_santur_11_kharak")!!
        assertEquals(11, engine.getLayoutSummary()?.kharakCount)
        assertEquals(22, engine.getLayoutSummary()?.totalStringGroups)
        assertEquals(11, engine.getStringGroupsBySide(InstrumentSide.RIGHT_ZARD).size)
        assertEquals(11, engine.getStringGroupsBySide(InstrumentSide.LEFT_SEFID).size)
        assertEquals(33, engine.getAllPlayableZones().size)

        // Load 12-Kharak profile dynamically
        val loaded12 = engine.loadProfile("iranian_santur_12_kharak")!!
        assertEquals(12, engine.getLayoutSummary()?.kharakCount)
        assertEquals(24, engine.getLayoutSummary()?.totalStringGroups)
        assertEquals(36, engine.getAllPlayableZones().size)

        // Verify AssessmentEngine evaluates compatibility against 12-Kharak's 12th kharak slot
        val lessonTargeting12thKharak = object : LessonAssessmentSpec {
            override val lessonId: String = "future_12k_lesson"
            override val assessmentId: String = "assess_12k"
            override val maxTimingToleranceMs: Long = 250
            override val expectedEvents: List<ExpectedMusicalEvent> = listOf(
                ExpectedMusicalEvent("e1", "R12_ZARD", 1000, 400, "خرک ۱۲ راست"),
                ExpectedMusicalEvent("e2", "L12_POSHT", 2000, 400, "پشت‌خرک ۱۲ چپ")
            )
        }

        val evalOn12 = assessmentEngine.evaluate(
            instrument = InstrumentProfileAssessmentAdapter(loaded12),
            lesson = lessonTargeting12thKharak,
            detectedEvents = emptyList()
        )
        assertEquals(AssessmentExecutionStatus.NOT_IMPLEMENTED_PHASE_1, evalOn12.status)
        assertTrue(evalOn12.missingSlotReferences.isEmpty())
        assertNull(evalOn12.scorePercent)

        // Same lesson targeting 12th kharak cleanly reports INSTRUMENT_MISMATCH on 11-Kharak profile
        val evalOn11 = assessmentEngine.evaluate(
            instrument = InstrumentProfileAssessmentAdapter(loaded11),
            lesson = lessonTargeting12thKharak,
            detectedEvents = emptyList()
        )
        assertEquals(AssessmentExecutionStatus.INSTRUMENT_MISMATCH, evalOn11.status)
        assertEquals(listOf("R12_ZARD", "L12_POSHT"), evalOn11.missingSlotReferences)
    }

    private fun buildSyntheticProfileJson(
        schemaVersion: String,
        profileId: String,
        kharakCount: Int
    ): String {
        val count = kharakCount.coerceAtLeast(1)
        val rightGroups = (1..count).joinToString(",") { idx ->
            val y = (1.0f - idx * (0.85f / count)).coerceIn(0.05f, 0.95f)
            """
            {
              "groupId": "R$idx",
              "kharakIndex": $idx,
              "side": "RIGHT_ZARD",
              "stringsPerGroup": 4,
              "labelFa": "خرک $idx راست",
              "bridgePosition": { "normalizedX": 0.75, "normalizedY": $y, "sideLabelFa": "راست" },
              "stringSpan": { "startX": 0.1, "endX": 0.9, "y": $y },
              "playableZones": [
                { "slotId": "R${idx}_ZARD", "registerId": "ZARD", "strikeNormalizedX": 0.65, "labelFa": "زرد $idx" }
              ]
            }
            """.trimIndent()
        }
        val leftGroups = (1..count).joinToString(",") { idx ->
            val y = (1.0f - idx * (0.85f / count) - 0.02f).coerceIn(0.03f, 0.93f)
            """
            {
              "groupId": "L$idx",
              "kharakIndex": $idx,
              "side": "LEFT_SEFID",
              "stringsPerGroup": 4,
              "labelFa": "خرک $idx چپ",
              "bridgePosition": { "normalizedX": 0.35, "normalizedY": $y, "sideLabelFa": "چپ" },
              "stringSpan": { "startX": 0.1, "endX": 0.9, "y": $y },
              "playableZones": [
                { "slotId": "L${idx}_SEFID", "registerId": "SEFID", "strikeNormalizedX": 0.42, "labelFa": "سفید $idx" },
                { "slotId": "L${idx}_POSHT", "registerId": "POSHT_KHARAK", "strikeNormalizedX": 0.25, "labelFa": "پشت‌خرک $idx" }
              ]
            }
            """.trimIndent()
        }

        return """
        {
          "schemaVersion": "$schemaVersion",
          "profileId": "$profileId",
          "profileVersion": "1.0.0-test",
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "identity": {
            "id": "$profileId",
            "family": "santur",
            "persianName": "سنتور $kharakCount خرک آزمایشی",
            "englishName": "Synthetic $kharakCount-Kharak Santur",
            "origin": "ایران",
            "descriptionFa": "پروفایل آزمایشی برای اثبات عدم وابستگی موتورها به مدل ۹ خرک"
          },
          "model": {
            "modelCode": "SANTUR_${kharakCount}K_TEST",
            "kharakCount": $kharakCount,
            "sideCount": 2,
            "stringGroupsPerSide": $kharakCount,
            "totalStringGroups": ${kharakCount * 2},
            "stringsPerGroup": 4,
            "estimatedTotalStrings": ${kharakCount * 8},
            "bridgeArrangementFa": "چیدمان آزمایشی $kharakCount خرک"
          },
          "registerRange": {
            "lowestSlotId": "R1_ZARD",
            "highestSlotId": "L${count}_POSHT",
            "validationStatus": "PENDING_EXPERT_VALIDATION",
            "notesFa": "در انتظار تأیید کارشناسی",
            "registers": [
              { "registerId": "ZARD", "titleFa": "زرد", "descriptionFa": "بم", "validationStatus": "PENDING_EXPERT_VALIDATION" }
            ]
          },
          "stringGroups": [$rightGroups,$leftGroups],
          "noteMappings": [],
          "tuningConfiguration": {
            "defaultTuningProfileId": "pending",
            "referenceStandardA4Hz": null,
            "tuningModeLabelFa": "تعریف نشده",
            "validationStatus": "PENDING_EXPERT_VALIDATION",
            "notesFa": "در انتظار تأیید"
          },
          "alternativeTuningProfiles": [],
          "calibrationMetadata": {
            "recommendedMicDistanceCm": 45,
            "expectedDecayProfileFa": "آزمایشی",
            "noiseFloorNoteFa": "آزمایشی",
            "validationStatus": "PENDING_EXPERT_VALIDATION"
          }
        }
        """.trimIndent()
    }
}
