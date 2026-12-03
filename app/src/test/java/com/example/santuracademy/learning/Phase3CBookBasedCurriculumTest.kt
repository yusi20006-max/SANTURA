package com.example.santuracademy.learning

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.LearningPathScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.ContentValidationStatus
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonContentParseResult
import com.example.santuracademy.lesson.content.LessonDifficulty
import com.example.santuracademy.lesson.content.LessonTrackFilter
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3CBookBasedCurriculumTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `validates complete 10-chapter 29-lesson Kamkar-based curriculum structure, string IDs, Child-Adult duality, and expert-validation honesty`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )
        val instrumentRepo = AssetInstrumentProfileRepository(context)
        val profile = instrumentRepo.getDefaultProfile()!!
        val validStringGroupIds = profile.stringGroups.map { it.groupId }.toSet()

        val parseResult = contentRepo.loadCatalogResult()
        assertTrue(
            "Expected clean parse success, got: $parseResult",
            parseResult is LessonContentParseResult.Success
        )
        val catalog = (parseResult as LessonContentParseResult.Success).catalog
        assertEquals("1.1.0", catalog.schemaVersion)
        assertEquals("2.0.0-phase3c-kamkar-aligned", catalog.contentVersion)
        assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, catalog.validationStatus)
        assertTrue(catalog.noticeFa.contains("PENDING_EXPERT_VALIDATION"))

        val course = catalog.courses.single()
        val levels = course.levels.sortedBy { it.orderIndex }
        assertEquals(10, levels.size)
        assertEquals(
            listOf(
                "chapter_1_intro_santur",
                "chapter_2_santur_construction",
                "chapter_3_posture_preparation",
                "chapter_4_basic_mizrab_technique",
                "chapter_5_basic_music_concepts",
                "chapter_6_basic_mizrab_exercises",
                "chapter_7_rhythmic_practice",
                "chapter_8_intro_musical_exercises",
                "chapter_9_beginner_pieces",
                "chapter_10_iranian_musical_context"
            ),
            levels.map { it.levelId }
        )

        // Every chapter has sequential orderIndex (1..10) and distinct Child vs Adult titles/descriptions
        levels.forEachIndexed { idx, level ->
            assertEquals(idx + 1, level.orderIndex)
            assertNotEquals(level.resolvedTitleFa(false), level.resolvedTitleFa(true))
            assertNotEquals(level.resolvedDescriptionFa(false), level.resolvedDescriptionFa(true))
            assertTrue(level.lessons.isNotEmpty())
        }

        val orderedLessons = levels.flatMap { lvl -> lvl.lessons.sortedBy { it.orderIndex } }
        assertEquals(29, orderedLessons.size)

        // Unique IDs everywhere
        assertEquals(29, orderedLessons.map { it.lessonId }.toSet().size)
        val allActivities = orderedLessons.flatMap { it.resolvedActivities() }
        assertEquals(allActivities.size, allActivities.map { it.activityId }.toSet().size)

        // Strict sequential prerequisite chain with zero gaps and zero cycles
        assertTrue(orderedLessons.first().prerequisites.isEmpty())
        for (i in 1 until orderedLessons.size) {
            assertEquals(
                "Lesson ${orderedLessons[i].lessonId} must depend on ${orderedLessons[i - 1].lessonId}",
                listOf(orderedLessons[i - 1].lessonId),
                orderedLessons[i].prerequisites
            )
        }

        // Progressive difficulty across chapters
        assertTrue(orderedLessons.any { it.difficulty == LessonDifficulty.BEGINNER })
        assertTrue(orderedLessons.any { it.difficulty == LessonDifficulty.FOUNDATION })
        assertTrue(orderedLessons.any { it.difficulty == LessonDifficulty.INTERMEDIATE })

        // Validate every lesson's pedagogy, references, and musicological honesty
        val forbiddenHzRegex = Regex("""\b\d{2,4}(\.\d+)?\s*(Hz|hz|هرتز)\b""")
        orderedLessons.forEach { lesson ->
            assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, lesson.validationStatus)
            assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, lesson.explanation.validationStatus)
            assertFalse(lesson.isArchitectureSample)
            assertEquals("NONE", lesson.assessmentDefinition.mode)
            assertEquals("NOT_IMPLEMENTED_PHASE_1", lesson.assessmentDefinition.evaluationStatus)

            // Distinct Child & Adult copy
            assertNotEquals(lesson.resolvedTitleFa(false), lesson.resolvedTitleFa(true))
            assertNotEquals(lesson.resolvedSummaryFa(false), lesson.resolvedSummaryFa(true))
            assertNotEquals(lesson.resolvedIntroductionFa(false), lesson.resolvedIntroductionFa(true))
            assertTrue(lesson.resolvedObjectives(false).isNotEmpty())
            assertTrue(lesson.resolvedObjectives(true).isNotEmpty())
            assertTrue(lesson.explanation.childFriendlyNoteFa.isNotBlank())
            assertTrue(lesson.explanation.adultTechnicalNoteFa.isNotBlank())
            assertNotEquals(
                lesson.feedbackMessages.resolvedOnCompleteFa(false),
                lesson.feedbackMessages.resolvedOnCompleteFa(true)
            )

            // No fabricated Hz tuning claims anywhere in lesson content
            val combinedText = buildString {
                append(lesson.titleFa).append(' ')
                append(lesson.summaryFa).append(' ')
                append(lesson.introductionFa).append(' ')
                append(lesson.explanation.summaryFa).append(' ')
                append(lesson.explanation.adultTechnicalNoteFa).append(' ')
                lesson.explanation.sections.forEach { append(it.bodyFa).append(' ') }
                lesson.resolvedActivities().forEach {
                    append(it.instructionFa).append(' ').append(it.bodyFa).append(' ')
                }
            }
            assertFalse(
                "Fabricated Hz claim found in lesson ${lesson.lessonId}",
                forbiddenHzRegex.containsMatchIn(combinedText)
            )

            // Valid string group IDs matching 9-kharak Santur profile
            lesson.demonstration.symbolicCueIds.forEach { cueId ->
                assertTrue(
                    "Invalid cueId '$cueId' in ${lesson.lessonId}",
                    cueId in validStringGroupIds
                )
            }

            val activities = lesson.resolvedActivities()
            assertTrue("Lesson ${lesson.lessonId} must have >= 3 activities", activities.size >= 3)
            assertEquals(
                "Lesson ${lesson.lessonId} must end with REFLECTION",
                LearningActivityType.REFLECTION,
                activities.last().type
            )
            activities.forEach { act ->
                assertNotEquals(act.resolvedTitleFa(false), act.resolvedTitleFa(true))
                assertNotEquals(act.resolvedInstructionFa(false), act.resolvedInstructionFa(true))
                act.targetStringGroupIds.forEach { groupId ->
                    assertTrue(
                        "Invalid targetStringGroupId '$groupId' in ${act.activityId}",
                        groupId in validStringGroupIds
                    )
                }
                if (act.type == LearningActivityType.REFLECTION) {
                    assertEquals(
                        setOf(
                            ReflectionOptionType.UNDERSTOOD,
                            ReflectionOptionType.NEED_MORE_PRACTICE,
                            ReflectionOptionType.REPEAT_LESSON
                        ),
                        act.reflectionOptions.map { it.optionType }.toSet()
                    )
                }
            }
        }

        // All 5 activity types represented across the 10-chapter course
        val allTypes = allActivities.map { it.type }.toSet()
        assertEquals(LearningActivityType.entries.toSet(), allTypes)
    }

    @Test
    fun `completing Chapter 1 unlocks Chapter 2 Lesson 1, updates chapter pointer, and awards distinct chapter milestones`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SanturAcademyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        try {
            val learnerRepo = RoomLearnerProfileRepository(db.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val learningEngine = LearningEngine(contentRepo, progressRepo, progressEngine)
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine)

            val learner = learnerRepo.createLearner("سروش", LearnerTrack.ADULT, "iranian_santur_9_kharak")

            suspend fun finishLessonCleanly(lessonId: String) {
                val loaded = lessonEngine.loadLesson(learner, lessonId, autoStartIfNotStarted = true)
                assertTrue(loaded is LessonTransitionResult.Success)
                val activities = lessonEngine.sessionState.value!!.activities
                activities.forEachIndexed { idx, act ->
                    if (idx > 0) lessonEngine.nextActivity()
                    when (act.type) {
                        LearningActivityType.READING, LearningActivityType.OBSERVATION -> {
                            assertTrue(lessonEngine.completeCurrentActivity() is LessonTransitionResult.Success)
                        }
                        LearningActivityType.GUIDED_PRACTICE -> {
                            assertTrue(
                                lessonEngine.recordPracticeContribution(
                                    activityId = act.activityId,
                                    addedSeconds = 30,
                                    addedRepetitions = act.targetRepetitions.coerceAtLeast(1),
                                    markActivityCompleted = true
                                ) is LessonTransitionResult.Success
                            )
                        }
                        LearningActivityType.REPETITION -> {
                            assertTrue(
                                lessonEngine.recordRepetition(act.targetRepetitions.coerceAtLeast(1))
                                    is LessonTransitionResult.Success
                            )
                        }
                        LearningActivityType.REFLECTION -> {
                            assertTrue(
                                lessonEngine.selectReflection(ReflectionOptionType.UNDERSTOOD)
                                    is LessonTransitionResult.Success
                            )
                        }
                    }
                }
                assertTrue(lessonEngine.completeLesson() is LessonTransitionResult.Success)
            }

            // Initially Chapter 2 Lesson 1 is locked
            val initialPath = learningEngine.getLearningPath(learner)
            assertEquals(29, initialPath.totalLessonsCount)
            assertFalse(initialPath.items.first { it.lesson.lessonId == "lesson_ch2_resonance_box" }.isUnlocked)

            // Complete all 4 lessons of Chapter 1
            listOf(
                "lesson_ch1_intro_santur",
                "lesson_ch1_santur_components",
                "lesson_ch1_first_listening",
                "lesson_ch1_first_guided_practice"
            ).forEach { finishLessonCleanly(it) }

            val afterCh1Path = learningEngine.getLearningPath(learner)
            assertEquals(4, afterCh1Path.completedLessonsCount)
            assertEquals(13, afterCh1Path.overallProgressPercent)
            assertEquals("فصل ۲: ساختمان سنتور", afterCh1Path.currentChapterTitleFa)
            assertEquals("lesson_ch2_resonance_box", afterCh1Path.nextRecommendedItem?.lesson?.lessonId)
            assertTrue(afterCh1Path.items.first { it.lesson.lessonId == "lesson_ch2_resonance_box" }.isUnlocked)
            assertFalse(afterCh1Path.items.first { it.lesson.lessonId == "lesson_ch3_sitting_posture" }.isUnlocked)

            val ch1Milestones = progressRepo.observeMilestones(learner.learnerId).first().map { it.code }.toSet()
            assertTrue(ProgressEngine.MILESTONE_CHAPTER_1_COMPLETED in ch1Milestones)

            // Complete all 3 lessons of Chapter 2 -> unlocks Chapter 3 Lesson 1 & awards Chapter 2 milestone
            listOf(
                "lesson_ch2_resonance_box",
                "lesson_ch2_kharaks_and_strings",
                "lesson_ch2_visual_string_orientation"
            ).forEach { finishLessonCleanly(it) }

            val afterCh2Path = learningEngine.getLearningPath(learner)
            assertEquals(7, afterCh2Path.completedLessonsCount)
            assertEquals("فصل ۳: نشستن، استقرار و به دست گرفتن مضراب", afterCh2Path.currentChapterTitleFa)
            assertEquals("lesson_ch3_sitting_posture", afterCh2Path.nextRecommendedItem?.lesson?.lessonId)
            assertTrue(afterCh2Path.items.first { it.lesson.lessonId == "lesson_ch3_sitting_posture" }.isUnlocked)

            val ch2Milestones = progressRepo.observeMilestones(learner.learnerId).first().map { it.code }.toSet()
            assertTrue("milestone_chapter_completed_chapter_2_santur_construction" in ch2Milestones)
        } finally {
            db.close()
        }
    }

    @Test
    fun `LearningPathScreen renders grouped chapter headers from Chapter 1 through Chapter 10`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SanturAcademyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        try {
            val learnerRepo = RoomLearnerProfileRepository(db.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val learningEngine = LearningEngine(contentRepo, progressRepo, progressEngine)
            val adult = learnerRepo.createLearner("نیما", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val snapshot = learningEngine.getLearningPath(adult)
            assertEquals(10, snapshot.courses.first().levels.size)

            composeTestRule.setContent {
                SanturAcademyTheme(isChildExperience = false) {
                    LearningPathScreen(
                        experienceConfig = TrackExperienceConfig.forAdult(),
                        learningPath = snapshot,
                        onOpenLessonOverview = {}
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Verify Chapter 1, Chapter 5, and Chapter 10 headers & final lesson are reachable in grouped path
            composeTestRule.onNodeWithTag("learning_path_list")
                .performScrollToNode(hasTestTag("learning_path_chapter_header_chapter_1_intro_santur"))
            composeTestRule.onNodeWithTag("learning_path_chapter_header_chapter_1_intro_santur")
                .assertIsDisplayed()

            composeTestRule.onNodeWithTag("learning_path_list")
                .performScrollToNode(hasTestTag("learning_path_chapter_header_chapter_5_basic_music_concepts"))
            composeTestRule.onNodeWithTag("learning_path_chapter_header_chapter_5_basic_music_concepts")
                .assertIsDisplayed()

            composeTestRule.onNodeWithTag("learning_path_list")
                .performScrollToNode(hasTestTag("learning_path_chapter_header_chapter_10_iranian_musical_context"))
            composeTestRule.onNodeWithTag("learning_path_chapter_header_chapter_10_iranian_musical_context")
                .assertIsDisplayed()

            composeTestRule.onNodeWithTag("learning_path_list")
                .performScrollToNode(hasTestTag("learning_path_lesson_lesson_ch10_bridge_to_radif"))
            composeTestRule.onNodeWithTag("learning_path_lesson_lesson_ch10_bridge_to_radif")
                .assertIsDisplayed()
        } finally {
            db.close()
        }
    }
}
