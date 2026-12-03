package com.example.santuracademy.learning

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.ContentValidationStatus
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonContentParseResult
import com.example.santuracademy.lesson.content.LessonContentParser
import com.example.santuracademy.lesson.content.LessonParseFailureReason
import com.example.santuracademy.lesson.content.LessonTrackFilter
import com.example.santuracademy.lesson.content.ReflectionOptionType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LessonContentParserAndCatalogTest {

    @Test
    fun `loads bundled Phase 3-C book-based foundation course with 10 chapters and 29 shared-ID lessons`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        val catalog = repo.loadCatalog()
        assertNotNull(catalog)
        catalog!!

        assertEquals("1.1.0", catalog.schemaVersion)
        assertEquals("2.0.0-phase3c-kamkar-aligned", catalog.contentVersion)
        assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, catalog.validationStatus)
        assertEquals(1, catalog.courses.size)
        assertEquals(10, catalog.courses.first().levels.size)

        val childLessons = repo.getCoursesForTrack(LessonTrackFilter.CHILD)
            .flatMap { it.levels }
            .flatMap { it.lessons }
        val adultLessons = repo.getCoursesForTrack(LessonTrackFilter.ADULT)
            .flatMap { it.levels }
            .flatMap { it.lessons }

        assertEquals(29, childLessons.size)
        assertEquals(29, adultLessons.size)

        // Chapter 1 preserves stable IDs across Child & Adult tracks
        assertEquals(
            listOf(
                "lesson_ch1_intro_santur",
                "lesson_ch1_santur_components",
                "lesson_ch1_first_listening",
                "lesson_ch1_first_guided_practice"
            ),
            adultLessons.take(4).map { it.lessonId }
        )
        assertEquals(adultLessons.map { it.lessonId }, childLessons.map { it.lessonId })

        // Distinct age-appropriate Child vs Adult presentations on every lesson
        adultLessons.forEach { lesson ->
            assertFalse(lesson.isArchitectureSample)
            assertNotEquals(lesson.resolvedTitleFa(isChild = false), lesson.resolvedTitleFa(isChild = true))
            assertNotEquals(lesson.resolvedSummaryFa(isChild = false), lesson.resolvedSummaryFa(isChild = true))
            assertTrue(lesson.resolvedObjectives(isChild = true).isNotEmpty())
            assertTrue(lesson.resolvedObjectives(isChild = false).isNotEmpty())
            assertTrue(lesson.resolvedActivities().size >= 3)
        }

        // All 5 required reusable activity types exist across the curriculum
        val allActivityTypes = adultLessons.flatMap { it.resolvedActivities() }.map { it.type }.toSet()
        assertTrue(LearningActivityType.READING in allActivityTypes)
        assertTrue(LearningActivityType.OBSERVATION in allActivityTypes)
        assertTrue(LearningActivityType.GUIDED_PRACTICE in allActivityTypes)
        assertTrue(LearningActivityType.REPETITION in allActivityTypes)
        assertTrue(LearningActivityType.REFLECTION in allActivityTypes)

        // Every reflection activity offers all 3 standard choices
        val reflectionActivities = adultLessons.flatMap { it.resolvedActivities() }
            .filter { it.type == LearningActivityType.REFLECTION }
        assertEquals(29, reflectionActivities.size)
        reflectionActivities.forEach { reflection ->
            val types = reflection.reflectionOptions.map { it.optionType }.toSet()
            assertEquals(
                setOf(
                    ReflectionOptionType.UNDERSTOOD,
                    ReflectionOptionType.NEED_MORE_PRACTICE,
                    ReflectionOptionType.REPEAT_LESSON
                ),
                types
            )
        }
    }

    @Test
    fun `rejects malformed json, unsupported schema version, duplicate IDs, and dangling prerequisites`() {
        val parser = LessonContentParser()

        val malformed = parser.parse("{ invalid json")
        assertTrue(malformed is LessonContentParseResult.Failure)
        assertEquals(LessonParseFailureReason.MALFORMED_JSON, (malformed as LessonContentParseResult.Failure).reason)

        val unsupportedVersion = parser.parse(
            """{"schemaVersion":"2.0.0","contentVersion":"1.0","validationStatus":"DRAFT","noticeFa":"","courses":[]}"""
        )
        assertTrue(unsupportedVersion is LessonContentParseResult.Failure)
        assertEquals(
            LessonParseFailureReason.UNSUPPORTED_SCHEMA_VERSION,
            (unsupportedVersion as LessonContentParseResult.Failure).reason
        )

        val danglingPrereqJson = """
        {
          "schemaVersion": "1.1.0",
          "contentVersion": "1.0.0",
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "noticeFa": "test",
          "courses": [
            {
              "courseId": "c1",
              "titleFa": "دوره",
              "subtitleFa": "زیرعنوان",
              "targetInstrumentFamily": "IRANIAN_SANTUR",
              "supportedTracks": ["BOTH"],
              "validationStatus": "PENDING_EXPERT_VALIDATION",
              "levels": [
                {
                  "levelId": "ch1",
                  "orderIndex": 1,
                  "track": "BOTH",
                  "titleFa": "فصل ۱",
                  "descriptionFa": "توضیح",
                  "lessons": [
                    {
                      "lessonId": "l1",
                      "courseId": "c1",
                      "levelId": "ch1",
                      "track": "BOTH",
                      "orderIndex": 1,
                      "titleFa": "درس ۱",
                      "summaryFa": "خلاصه",
                      "estimatedMinutes": 5,
                      "validationStatus": "PENDING_EXPERT_VALIDATION",
                      "isArchitectureSample": false,
                      "prerequisites": ["non_existent_lesson"],
                      "learningObjectives": ["هدف ۱"],
                      "explanation": {
                        "summaryFa": "توضیح",
                        "childFriendlyNoteFa": "کودک",
                        "adultTechnicalNoteFa": "بزرگسال",
                        "validationStatus": "PENDING_EXPERT_VALIDATION",
                        "sections": []
                      },
                      "demonstration": {
                        "demonstrationId": "d1",
                        "mode": "VISUAL",
                        "descriptionFa": "دمو",
                        "symbolicCueIds": [],
                        "status": "ACTIVE"
                      },
                      "practiceActivities": [],
                      "assessmentDefinition": {
                        "assessmentId": "a1",
                        "mode": "NONE",
                        "requiredAccuracyPercent": 0,
                        "maxTimingToleranceMs": 200,
                        "evaluationStatus": "NOT_IMPLEMENTED_PHASE_1",
                        "expectedCues": []
                      },
                      "completionCriteria": {
                        "minPracticeAttempts": 0,
                        "requireExplanationRead": true,
                        "requireAssessmentPass": false
                      },
                      "feedbackMessages": {
                        "onStartFa": "شروع",
                        "onEncouragementFa": "ادامه",
                        "onNeedsPracticeFa": "تمرین",
                        "onCompleteFa": "پایان"
                      }
                    }
                  ]
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val danglingResult = parser.parse(danglingPrereqJson)
        assertTrue(danglingResult is LessonContentParseResult.Failure)
        assertEquals(
            LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
            (danglingResult as LessonContentParseResult.Failure).reason
        )

        val duplicateActivityJson = danglingPrereqJson
            .replace(""""prerequisites": ["non_existent_lesson"]""", """"prerequisites": []""")
            .replace(
                """"practiceActivities": [],""",
                """"practiceActivities": [],
                "activities": [
                  {"activityId":"dup","orderIndex":1,"type":"READING","titleFa":"۱","instructionFa":"بخوان"},
                  {"activityId":"dup","orderIndex":2,"type":"OBSERVATION","titleFa":"۲","instructionFa":"ببین"}
                ],"""
            )
        val duplicateActResult = parser.parse(duplicateActivityJson)
        assertTrue(duplicateActResult is LessonContentParseResult.Failure)
        assertEquals(
            LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
            (duplicateActResult as LessonContentParseResult.Failure).reason
        )
    }

    @Test
    fun `loads legacy Phase 1 v1_0_0 sample catalog with full backward compatibility`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.DEFAULT_ASSET_PATH
        )

        val result = repo.loadCatalogResult()
        assertTrue(result is LessonContentParseResult.Success)
        val catalog = (result as LessonContentParseResult.Success).catalog
        assertEquals("1.0.0", catalog.schemaVersion)
        assertTrue(catalog.courses.isNotEmpty())
        val childLessons = repo.getCoursesForTrack(LessonTrackFilter.CHILD).flatMap { it.levels }.flatMap { it.lessons }
        val adultLessons = repo.getCoursesForTrack(LessonTrackFilter.ADULT).flatMap { it.levels }.flatMap { it.lessons }
        assertTrue(childLessons.isNotEmpty())
        assertTrue(adultLessons.isNotEmpty())
        // Legacy lessons synthesize reading + reflection fallback activities seamlessly
        assertTrue(childLessons.first().resolvedActivities().size >= 2)
    }

    @Test
    fun `detects self-prerequisites and 2-node and 3-node circular prerequisites`() {
        val parser = LessonContentParser()

        fun catalogWithLessons(lessonsJson: String): String = """
        {
          "schemaVersion": "1.1.0",
          "contentVersion": "1.0.0",
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "noticeFa": "test",
          "courses": [{
            "courseId": "c1",
            "titleFa": "دوره",
            "subtitleFa": "زیرعنوان",
            "targetInstrumentFamily": "IRANIAN_SANTUR",
            "supportedTracks": ["BOTH"],
            "validationStatus": "PENDING_EXPERT_VALIDATION",
            "levels": [{
              "levelId": "ch1",
              "orderIndex": 1,
              "track": "BOTH",
              "titleFa": "فصل ۱",
              "descriptionFa": "توضیح",
              "lessons": [$lessonsJson]
            }]
          }]
        }
        """.trimIndent()

        fun lessonJson(id: String, order: Int, prereqs: String): String = """
        {
          "lessonId": "$id",
          "courseId": "c1",
          "levelId": "ch1",
          "track": "BOTH",
          "orderIndex": $order,
          "titleFa": "درس $order",
          "summaryFa": "خلاصه $order",
          "estimatedMinutes": 5,
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "isArchitectureSample": false,
          "prerequisites": [$prereqs],
          "learningObjectives": ["هدف ۱"],
          "explanation": {
            "summaryFa": "توضیح",
            "childFriendlyNoteFa": "کودک",
            "adultTechnicalNoteFa": "بزرگسال",
            "validationStatus": "PENDING_EXPERT_VALIDATION",
            "sections": []
          },
          "demonstration": {"demonstrationId": "d_$id", "mode": "VISUAL", "descriptionFa": "دمو", "symbolicCueIds": [], "status": "ACTIVE"},
          "practiceActivities": [],
          "assessmentDefinition": {"assessmentId": "a_$id", "mode": "NONE", "requiredAccuracyPercent": 0, "maxTimingToleranceMs": 200, "evaluationStatus": "NOT_IMPLEMENTED_PHASE_1", "expectedCues": []},
          "completionCriteria": {"minPracticeAttempts": 0, "requireExplanationRead": true, "requireAssessmentPass": false},
          "feedbackMessages": {"onStartFa": "شروع", "onEncouragementFa": "ادامه", "onNeedsPracticeFa": "تمرین", "onCompleteFa": "پایان"}
        }
        """.trimIndent()

        // Self-prerequisite: A -> A
        val selfCycle = parser.parse(catalogWithLessons(lessonJson("A", 1, "\"A\"")))
        assertTrue(selfCycle is LessonContentParseResult.Failure)
        assertEquals(LessonParseFailureReason.INVALID_CONTENT_STRUCTURE, (selfCycle as LessonContentParseResult.Failure).reason)

        // 2-node cycle: A -> B -> A
        val twoNodeCycle = parser.parse(
            catalogWithLessons("${lessonJson("A", 1, "\"B\"")}, ${lessonJson("B", 2, "\"A\"")}")
        )
        assertTrue(twoNodeCycle is LessonContentParseResult.Failure)
        assertEquals(LessonParseFailureReason.INVALID_CONTENT_STRUCTURE, (twoNodeCycle as LessonContentParseResult.Failure).reason)

        // 3-node cycle: A -> B -> C -> A
        val threeNodeCycle = parser.parse(
            catalogWithLessons(
                "${lessonJson("A", 1, "\"B\"")}, ${lessonJson("B", 2, "\"C\"")}, ${lessonJson("C", 3, "\"A\"")}"
            )
        )
        assertTrue(threeNodeCycle is LessonContentParseResult.Failure)
        assertEquals(LessonParseFailureReason.INVALID_CONTENT_STRUCTURE, (threeNodeCycle as LessonContentParseResult.Failure).reason)
    }

    @Test
    fun `rejects invalid schema formats, empty chapters, invalid REPETITION or REFLECTION payloads, and unknown activity types`() {
        val parser = LessonContentParser()

        val validBase = """
        {
          "schemaVersion": "1.1.0",
          "contentVersion": "1.0.0",
          "validationStatus": "PENDING_EXPERT_VALIDATION",
          "noticeFa": "test",
          "courses": [{
            "courseId": "c1",
            "titleFa": "دوره",
            "subtitleFa": "زیرعنوان",
            "targetInstrumentFamily": "IRANIAN_SANTUR",
            "supportedTracks": ["BOTH"],
            "validationStatus": "PENDING_EXPERT_VALIDATION",
            "levels": [{
              "levelId": "ch1",
              "orderIndex": 1,
              "track": "BOTH",
              "titleFa": "فصل ۱",
              "descriptionFa": "توضیح",
              "lessons": [{
                "lessonId": "l1",
                "courseId": "c1",
                "levelId": "ch1",
                "track": "BOTH",
                "orderIndex": 1,
                "titleFa": "درس ۱",
                "summaryFa": "خلاصه",
                "estimatedMinutes": 5,
                "validationStatus": "PENDING_EXPERT_VALIDATION",
                "isArchitectureSample": false,
                "prerequisites": [],
                "learningObjectives": ["هدف ۱"],
                "explanation": {
                  "summaryFa": "توضیح",
                  "childFriendlyNoteFa": "کودک",
                  "adultTechnicalNoteFa": "بزرگسال",
                  "validationStatus": "PENDING_EXPERT_VALIDATION",
                  "sections": []
                },
                "demonstration": {"demonstrationId": "d1", "mode": "VISUAL", "descriptionFa": "دمو", "symbolicCueIds": [], "status": "ACTIVE"},
                "practiceActivities": [],
                "activities": [
                  {"activityId":"a1","orderIndex":1,"type":"REPETITION","titleFa":"تکرار","instructionFa":"انجام دهید","targetRepetitions":2,"recommendedDurationSeconds":30},
                  {"activityId":"a2","orderIndex":2,"type":"REFLECTION","titleFa":"بازخورد","instructionFa":"انتخاب کنید","reflectionOptions":[{"optionType":"UNDERSTOOD","labelFa":"متوجه شدم"}]}
                ],
                "assessmentDefinition": {"assessmentId": "a1", "mode": "NONE", "requiredAccuracyPercent": 0, "maxTimingToleranceMs": 200, "evaluationStatus": "NOT_IMPLEMENTED_PHASE_1", "expectedCues": []},
                "completionCriteria": {"minPracticeAttempts": 0, "requireExplanationRead": true, "requireAssessmentPass": false},
                "feedbackMessages": {"onStartFa": "شروع", "onEncouragementFa": "ادامه", "onNeedsPracticeFa": "تمرین", "onCompleteFa": "پایان"}
              }]
            }]
          }]
        }
        """.trimIndent()

        // Sanity check: base JSON parses cleanly
        assertTrue(parser.parse(validBase) is LessonContentParseResult.Success)

        // Invalid schema versions
        listOf("1.-1.0", "1.0.bad", "1.0.0.1", "0.9.0", "2.1.0").forEach { badVersion ->
            val res = parser.parse(validBase.replace(""""schemaVersion": "1.1.0"""", """"schemaVersion": "$badVersion""""))
            assertTrue("Expected failure for schema $badVersion", res is LessonContentParseResult.Failure)
            assertEquals(LessonParseFailureReason.UNSUPPORTED_SCHEMA_VERSION, (res as LessonContentParseResult.Failure).reason)
        }

        // Negative estimatedMinutes
        val badMinutes = parser.parse(validBase.replace(""""estimatedMinutes": 5""", """"estimatedMinutes": 0"""))
        assertTrue(badMinutes is LessonContentParseResult.Failure)

        // REPETITION with targetRepetitions = 0
        val zeroReps = parser.parse(validBase.replace(""""targetRepetitions":2""", """"targetRepetitions":0"""))
        assertTrue(zeroReps is LessonContentParseResult.Failure)

        // Negative recommendedDurationSeconds
        val negDuration = parser.parse(validBase.replace(""""recommendedDurationSeconds":30""", """"recommendedDurationSeconds":-5"""))
        assertTrue(negDuration is LessonContentParseResult.Failure)

        // Blank reflection labelFa
        val blankReflection = parser.parse(validBase.replace(""""labelFa":"متوجه شدم"""", """"labelFa":"   """"))
        assertTrue(blankReflection is LessonContentParseResult.Failure)

        // Duplicate reflection optionType
        val dupReflection = parser.parse(
            validBase.replace(
                """[{"optionType":"UNDERSTOOD","labelFa":"متوجه شدم"}]""",
                """[{"optionType":"UNDERSTOOD","labelFa":"الف"},{"optionType":"UNDERSTOOD","labelFa":"ب"}]"""
            )
        )
        assertTrue(dupReflection is LessonContentParseResult.Failure)

        // Unknown activity type -> MALFORMED_JSON
        val unknownType = parser.parse(validBase.replace(""""type":"REPETITION"""", """"type":"UNSUPPORTED_TYPE""""))
        assertTrue(unknownType is LessonContentParseResult.Failure)
        assertEquals(LessonParseFailureReason.MALFORMED_JSON, (unknownType as LessonContentParseResult.Failure).reason)
    }

    @Test
    fun `AssetLessonContentRepository handles missing asset file gracefully without crashing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missingRepo = AssetLessonContentRepository(
            context = context,
            assetPath = "lessons/does_not_exist_v99.json"
        )

        val result = missingRepo.loadCatalogResult()
        assertTrue(result is LessonContentParseResult.Failure)
        assertEquals(null, missingRepo.loadCatalog())
        assertTrue(missingRepo.getCoursesForTrack(LessonTrackFilter.ADULT).isEmpty())
        assertEquals(null, missingRepo.getLessonById("lesson_ch1_intro_santur"))
    }
}
