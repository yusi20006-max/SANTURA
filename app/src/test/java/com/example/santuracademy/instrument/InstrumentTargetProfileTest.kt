package com.example.santuracademy.instrument

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.instrument.profile.AssetInstrumentTargetProfileRepository
import com.example.santuracademy.instrument.profile.InMemoryInstrumentTargetProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentTargetProfile
import com.example.santuracademy.instrument.profile.InstrumentTargetProfileParseResult
import com.example.santuracademy.instrument.profile.InstrumentTargetProfileParser
import com.example.santuracademy.instrument.profile.StringGroupRole
import com.example.santuracademy.instrument.profile.StringGroupTargetDefinition
import com.example.santuracademy.instrument.profile.StringPositionTarget
import com.example.santuracademy.instrument.profile.TargetProfileFailureReason
import com.example.santuracademy.instrument.profile.TargetValidationStatus
import com.example.santuracademy.instrument.profile.TuningSystemMetadata
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 2-D Instrument Target Profile Tests:
 * - Valid 9-kharak Santur JSON loading and serialization round-trip
 * - Explicit unverified state & null targets (zero fabricated Santur frequencies)
 * - Duplicate group/position ID rejection
 * - Missing target (null) allowed for unverified, rejected when marked VERIFIED
 * - Invalid frequency values (0, negative, NaN, Infinity)
 * - Multiple string groups & arbitrary instrument structures (11-kharak Santur & 4-course custom)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstrumentTargetProfileTest {

    private val parser = InstrumentTargetProfileParser()

    @Test
    fun `initial 9-kharak Santur asset loads with 3 groups, 27 unique positions, and all targets pending expert validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AssetInstrumentTargetProfileRepository(context, parser)
        val profiles = repo.loadAllProfiles()

        assertTrue("Expected at least one target profile asset", profiles.isNotEmpty())
        val santur = repo.getProfileByInstrumentId("iranian_santur_9_kharak")
        assertNotNull("Expected 9-kharak Santur target profile", santur)
        santur!!

        assertEquals("1.0.0", santur.schemaVersion)
        assertEquals(9, santur.kharakOrCourseCount)
        assertEquals(TargetValidationStatus.PENDING_EXPERT_VALIDATION, santur.validationStatus)
        assertEquals(TargetValidationStatus.PENDING_EXPERT_VALIDATION, santur.tuningSystem.validationStatus)
        assertNull("Reference frequency must not be fabricated", santur.tuningSystem.referenceFrequencyHz)

        // Exactly 3 groups: Yellow, White, Posht-Kharak, each with 9 positions = 27 unique IDs
        assertEquals(3, santur.stringGroups.size)
        assertEquals(
            listOf(StringGroupRole.YELLOW, StringGroupRole.WHITE, StringGroupRole.POSHT_KHARAK),
            santur.stringGroups.map { it.role }
        )
        santur.stringGroups.forEach { group ->
            assertEquals("Expected 9 positions in ${group.groupId}", 9, group.positions.size)
        }

        val allPositions = santur.allPositions()
        assertEquals(27, allPositions.size)
        assertEquals(27, allPositions.map { it.positionId }.toSet().size)
        allPositions.forEach { pos ->
            assertNull("Unverified Santur target must be null, not fabricated: ${pos.positionId}", pos.targetFrequencyHz)
            assertEquals(TargetValidationStatus.PENDING_EXPERT_VALIDATION, pos.validationStatus)
        }

        // Round-trip serialization preserves complete structure
        val reserialized = parser.serialize(santur)
        val reparsed = parser.parse(reserialized)
        assertTrue(reparsed is InstrumentTargetProfileParseResult.Success)
        assertEquals(santur, (reparsed as InstrumentTargetProfileParseResult.Success).profile)
    }

    @Test
    fun `parser rejects duplicate position IDs across string groups`() {
        val base = buildSyntheticProfile(
            instrumentId = "dup_pos_instrument",
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "group_a",
                    role = StringGroupRole.YELLOW,
                    displayNameFa = "گروه الف",
                    displayNameEn = "Group A",
                    positions = listOf(
                        StringPositionTarget("shared_id", "group_a", 1, "یک", "۱", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    )
                ),
                StringGroupTargetDefinition(
                    groupId = "group_b",
                    role = StringGroupRole.WHITE,
                    displayNameFa = "گروه ب",
                    displayNameEn = "Group B",
                    positions = listOf(
                        StringPositionTarget("shared_id", "group_b", 1, "دو", "۲", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    )
                )
            )
        )
        val result = parser.validate(base)
        assertTrue(result is InstrumentTargetProfileParseResult.Failure)
        assertEquals(
            TargetProfileFailureReason.DUPLICATE_POSITION_ID,
            (result as InstrumentTargetProfileParseResult.Failure).reason
        )
    }

    @Test
    fun `parser rejects duplicate group IDs`() {
        val base = buildSyntheticProfile(
            instrumentId = "dup_group_instrument",
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "dup_group",
                    role = StringGroupRole.YELLOW,
                    displayNameFa = "گروه ۱",
                    displayNameEn = "Group 1",
                    positions = listOf(
                        StringPositionTarget("p1", "dup_group", 1, "یک", "۱", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    )
                ),
                StringGroupTargetDefinition(
                    groupId = "dup_group",
                    role = StringGroupRole.WHITE,
                    displayNameFa = "گروه ۲",
                    displayNameEn = "Group 2",
                    positions = listOf(
                        StringPositionTarget("p2", "dup_group", 1, "دو", "۲", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    )
                )
            )
        )
        val result = parser.validate(base)
        assertTrue(result is InstrumentTargetProfileParseResult.Failure)
        assertEquals(
            TargetProfileFailureReason.DUPLICATE_GROUP_ID,
            (result as InstrumentTargetProfileParseResult.Failure).reason
        )
    }

    @Test
    fun `parser rejects zero, negative, NaN, and infinite target frequencies`() {
        val invalidValues = listOf(0.0, -220.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        invalidValues.forEach { badHz ->
            val profile = buildSyntheticProfile(
                instrumentId = "invalid_freq_test",
                groups = listOf(
                    StringGroupTargetDefinition(
                        groupId = "g1",
                        role = StringGroupRole.CUSTOM,
                        displayNameFa = "گروه",
                        displayNameEn = "Group",
                        positions = listOf(
                            StringPositionTarget(
                                positionId = "p1",
                                groupId = "g1",
                                orderIndex = 1,
                                displayLabelFa = "سیم ۱",
                                shortLabelFa = "۱",
                                targetFrequencyHz = badHz,
                                validationStatus = TargetValidationStatus.VERIFIED
                            )
                        )
                    )
                )
            )
            val result = parser.validate(profile)
            assertTrue("Expected failure for targetFrequencyHz=$badHz", result is InstrumentTargetProfileParseResult.Failure)
            assertEquals(
                TargetProfileFailureReason.INVALID_FREQUENCY,
                (result as InstrumentTargetProfileParseResult.Failure).reason
            )
        }
    }

    @Test
    fun `parser rejects VERIFIED position with missing null target frequency while permitting null for unverified states`() {
        val verifiedWithNull = buildSyntheticProfile(
            instrumentId = "verified_null_target",
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "g1",
                    role = StringGroupRole.CUSTOM,
                    displayNameFa = "گروه",
                    displayNameEn = "Group",
                    positions = listOf(
                        StringPositionTarget(
                            positionId = "p1",
                            groupId = "g1",
                            orderIndex = 1,
                            displayLabelFa = "سیم ۱",
                            shortLabelFa = "۱",
                            targetFrequencyHz = null,
                            validationStatus = TargetValidationStatus.VERIFIED
                        )
                    )
                )
            ),
            profileStatus = TargetValidationStatus.VERIFIED
        )
        val verifiedResult = parser.validate(verifiedWithNull)
        assertTrue(verifiedResult is InstrumentTargetProfileParseResult.Failure)
        assertEquals(
            TargetProfileFailureReason.INVALID_STRUCTURE,
            (verifiedResult as InstrumentTargetProfileParseResult.Failure).reason
        )

        listOf(
            TargetValidationStatus.PENDING_EXPERT_VALIDATION,
            TargetValidationStatus.REJECTED,
            TargetValidationStatus.INCOMPLETE
        ).forEach { nonVerifiedStatus ->
            val nonVerified = verifiedWithNull.copy(
                validationStatus = nonVerifiedStatus,
                stringGroups = listOf(
                    verifiedWithNull.stringGroups.first().copy(
                        positions = listOf(
                            verifiedWithNull.stringGroups.first().positions.first().copy(
                                validationStatus = nonVerifiedStatus
                            )
                        )
                    )
                )
            )
            val res = parser.validate(nonVerified)
            assertTrue("Null target must be valid for $nonVerifiedStatus", res is InstrumentTargetProfileParseResult.Success)
        }
    }

    @Test
    fun `parser rejects unsupported schema major version and malformed JSON`() {
        val badJson = parser.parse("{ invalid json")
        assertTrue(badJson is InstrumentTargetProfileParseResult.Failure)
        assertEquals(
            TargetProfileFailureReason.MALFORMED_JSON,
            (badJson as InstrumentTargetProfileParseResult.Failure).reason
        )

        val futureMajor = buildSyntheticProfile(
            instrumentId = "future_schema",
            schemaVersion = "2.0.0",
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "g1",
                    role = StringGroupRole.CUSTOM,
                    displayNameFa = "گروه",
                    displayNameEn = "Group",
                    positions = listOf(
                        StringPositionTarget("p1", "g1", 1, "یک", "۱", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    )
                )
            )
        )
        val versionResult = parser.validate(futureMajor)
        assertTrue(versionResult is InstrumentTargetProfileParseResult.Failure)
        assertEquals(
            TargetProfileFailureReason.UNSUPPORTED_SCHEMA_VERSION,
            (versionResult as InstrumentTargetProfileParseResult.Failure).reason
        )
    }

    @Test
    fun `repository supports different instrument structures such as 11-kharak Santur and custom 4-course instruments`() = runTest {
        val elevenKharak = buildSyntheticProfile(
            instrumentId = "iranian_santur_11_kharak",
            kharakOrCourseCount = 11,
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "yellow_11",
                    role = StringGroupRole.YELLOW,
                    displayNameFa = "سیم‌های زرد (۱۱ خرک)",
                    displayNameEn = "Yellow (11)",
                    positions = (1..11).map { idx ->
                        StringPositionTarget("s11_y_$idx", "yellow_11", idx, "زرد $idx", "خرک $idx", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    }
                ),
                StringGroupTargetDefinition(
                    groupId = "white_11",
                    role = StringGroupRole.WHITE,
                    displayNameFa = "سیم‌های سفید (۱۱ خرک)",
                    displayNameEn = "White (11)",
                    positions = (1..11).map { idx ->
                        StringPositionTarget("s11_w_$idx", "white_11", idx, "سفید $idx", "خرک $idx", null, null, TargetValidationStatus.PENDING_EXPERT_VALIDATION)
                    }
                )
            )
        )

        val fourCourse = buildSyntheticProfile(
            instrumentId = "synthetic_4_course_test",
            kharakOrCourseCount = 4,
            profileStatus = TargetValidationStatus.VERIFIED,
            groups = listOf(
                StringGroupTargetDefinition(
                    groupId = "main_courses",
                    role = StringGroupRole.CUSTOM,
                    displayNameFa = "سیم‌های اصلی آزمایشی",
                    displayNameEn = "Main Test Courses",
                    positions = listOf(
                        StringPositionTarget("c1", "main_courses", 1, "سیم ۱", "۱", 200.0, 440.0, TargetValidationStatus.VERIFIED),
                        StringPositionTarget("c2", "main_courses", 2, "سیم ۲", "۲", 300.0, 440.0, TargetValidationStatus.VERIFIED),
                        StringPositionTarget("c3", "main_courses", 3, "سیم ۳", "۳", 400.0, 440.0, TargetValidationStatus.VERIFIED),
                        StringPositionTarget("c4", "main_courses", 4, "سیم ۴", "۴", 500.0, 440.0, TargetValidationStatus.VERIFIED)
                    )
                )
            )
        )

        val repo = InMemoryInstrumentTargetProfileRepository()
        val res1 = repo.registerProfileJson(parser.serialize(elevenKharak))
        val res2 = repo.registerProfileJson(parser.serialize(fourCourse))

        assertTrue(res1 is InstrumentTargetProfileParseResult.Success)
        assertTrue(res2 is InstrumentTargetProfileParseResult.Success)
        assertEquals(2, repo.loadAllProfiles().size)
        assertEquals(22, repo.getProfileByInstrumentId("iranian_santur_11_kharak")?.allPositions()?.size)
        assertEquals(4, repo.getProfileByInstrumentId("synthetic_4_course_test")?.allPositions()?.size)
        assertEquals(300.0, repo.getProfileByInstrumentId("synthetic_4_course_test")?.findPositionById("c2")?.targetFrequencyHz)
    }

    private fun buildSyntheticProfile(
        instrumentId: String,
        groups: List<StringGroupTargetDefinition>,
        schemaVersion: String = "1.0.0",
        kharakOrCourseCount: Int = 9,
        profileStatus: TargetValidationStatus = TargetValidationStatus.PENDING_EXPERT_VALIDATION
    ): InstrumentTargetProfile = InstrumentTargetProfile(
        schemaVersion = schemaVersion,
        dataVersion = "1.0.0-test",
        instrumentId = instrumentId,
        instrumentNameFa = "ساز آزمایشی",
        instrumentNameEn = "Test Instrument",
        instrumentFamily = "TEST",
        kharakOrCourseCount = kharakOrCourseCount,
        tuningSystem = TuningSystemMetadata(
            tuningSystemId = "test_tuning",
            displayNameFa = "کوک آزمایشی",
            displayNameEn = "Test Tuning",
            descriptionFa = "داده آزمایشی بدون فرض پیانو",
            referenceFrequencyHz = null,
            validationStatus = profileStatus,
            sourceAttribution = "Unit Test Fixture"
        ),
        stringGroups = groups,
        validationStatus = profileStatus,
        sourceAttribution = "Unit Test Fixture"
    )
}
