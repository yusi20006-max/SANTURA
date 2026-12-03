package com.example.santuracademy

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.instrument.engine.DataDrivenInstrumentEngine
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentSide
import com.example.santuracademy.instrument.profile.ValidationStatus
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.ContentValidationStatus
import com.example.santuracademy.lesson.content.LessonContentParseResult
import com.example.santuracademy.lesson.content.LessonContentParser
import com.example.santuracademy.lesson.content.LessonParseFailureReason
import com.example.santuracademy.lesson.content.LessonTrackFilter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NineKharakAssetAndLessonParsingRobolectricTest {

    @Test
    fun `loads bundled 9-kharak santur profile via repository without invented tuning frequencies`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = AssetInstrumentProfileRepository(context)
        val engine = DataDrivenInstrumentEngine(repository)

        val profiles = repository.loadAllProfiles()
        assertEquals(1, profiles.size)

        val profile = engine.loadDefaultProfile()
        assertNotNull(profile)
        profile!!

        assertEquals("iranian_santur_9_kharak", profile.profileId)
        assertEquals("1.0.0", profile.schemaVersion)
        assertEquals(9, profile.model.kharakCount)
        assertEquals(18, profile.stringGroups.size)
        assertEquals(4, profile.model.stringsPerGroup)
        assertEquals(9, engine.getStringGroupsBySide(InstrumentSide.RIGHT_ZARD).size)
        assertEquals(9, engine.getStringGroupsBySide(InstrumentSide.LEFT_SEFID).size)
        assertEquals(27, engine.getAllPlayableZones().size)

        // Verify unverified musical info is explicitly marked PENDING_EXPERT_VALIDATION
        assertEquals(ValidationStatus.PENDING_EXPERT_VALIDATION, profile.validationStatus)
        assertEquals(ValidationStatus.PENDING_EXPERT_VALIDATION, profile.tuningConfiguration.validationStatus)
        assertNull(profile.tuningConfiguration.referenceStandardA4Hz)
        assertTrue(profile.noteMappings.all { it.validationStatus == ValidationStatus.PENDING_EXPERT_VALIDATION })
        assertTrue(profile.noteMappings.all { it.referenceFrequencyHz == null && it.scientificNotation == null })
    }

    @Test
    fun `loads and validates bundled sample lesson json with child and adult tracks`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AssetLessonContentRepository(context)

        val catalog = repo.loadCatalog()
        assertNotNull(catalog)
        catalog!!

        assertEquals("1.0.0", catalog.schemaVersion)
        assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, catalog.validationStatus)
        assertEquals(1, catalog.courses.size)

        val childCourses = repo.getCoursesForTrack(LessonTrackFilter.CHILD)
        val adultCourses = repo.getCoursesForTrack(LessonTrackFilter.ADULT)

        assertEquals(1, childCourses.size)
        assertEquals(1, adultCourses.size)

        val childLesson = childCourses.first().levels.first().lessons.first()
        val adultLesson = adultCourses.first().levels.first().lessons.first()

        assertEquals("lesson_child_sample_1", childLesson.lessonId)
        assertEquals("lesson_adult_sample_1", adultLesson.lessonId)
        assertTrue(childLesson.isArchitectureSample)
        assertTrue(adultLesson.isArchitectureSample)
        assertTrue(childLesson.learningObjectives.isNotEmpty())
        assertTrue(adultLesson.learningObjectives.isNotEmpty())
        assertTrue(childLesson.explanation.sections.isNotEmpty())
        assertTrue(adultLesson.practiceActivities.isNotEmpty())
        assertEquals("NOT_IMPLEMENTED_PHASE_1", adultLesson.assessmentDefinition.evaluationStatus)
        assertTrue(adultLesson.feedbackMessages.onCompleteFa.isNotBlank())
    }

    @Test
    fun `lesson parser rejects unsupported schema version`() {
        val parser = LessonContentParser()
        val unsupportedJson = """
        {
          "schemaVersion": "3.0.0",
          "contentVersion": "1.0.0",
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "noticeFa": "test",
          "courses": []
        }
        """.trimIndent()

        val result = parser.parse(unsupportedJson)
        assertTrue(result is LessonContentParseResult.Failure)
        assertEquals(
            LessonParseFailureReason.UNSUPPORTED_SCHEMA_VERSION,
            (result as LessonContentParseResult.Failure).reason
        )
    }
}
