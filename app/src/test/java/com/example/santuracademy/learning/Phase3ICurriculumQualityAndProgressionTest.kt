package com.example.santuracademy.learning

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.santuracademy.app.screens.LessonOverviewScreen
import com.example.santuracademy.app.screens.buildActivityActionBrief
import com.example.santuracademy.app.screens.formatTargetStringGroupsFa
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.ContentValidationStatus
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonContentParseResult
import com.example.santuracademy.lesson.content.LessonDifficulty
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.practice.PracticeGoalFactory
import com.example.santuracademy.practice.PracticeSessionController
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonCompletionStatus
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.LessonRuntimeProgress
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3ICurriculumQualityAndProgressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val expectedStableLessonIds = listOf(
        "lesson_ch1_intro_santur",
        "lesson_ch1_santur_components",
        "lesson_ch1_first_listening",
        "lesson_ch1_first_guided_practice",
        "lesson_ch2_resonance_box",
        "lesson_ch2_kharaks_and_strings",
        "lesson_ch2_visual_string_orientation",
        "lesson_ch3_sitting_posture",
        "lesson_ch3_mizrab_grip",
        "lesson_ch3_relaxation_habits",
        "lesson_ch4_wrist_rebound",
        "lesson_ch4_striking_zone",
        "lesson_ch4_alternation_and_hands",
        "lesson_ch5_notes_staff_clef",
        "lesson_ch5_note_durations",
        "lesson_ch5_rests_and_symbols",
        "lesson_ch5_meters_and_metronome",
        "lesson_ch6_soft_surface_drills",
        "lesson_ch6_zard_sefid_control",
        "lesson_ch6_balanced_alternation",
        "lesson_ch7_whole_quarter_pulse",
        "lesson_ch7_rests_and_simple_meters",
        "lesson_ch7_compound_6_8_tempo",
        "lesson_ch8_conjunct_disjunct_motion",
        "lesson_ch8_connected_phrases",
        "lesson_ch9_piece_roadmap_dynamics",
        "lesson_ch9_structured_piece_practice",
        "lesson_ch10_ornaments_and_forms",
        "lesson_ch10_bridge_to_radif"
    )

    @Test
    fun `curriculum integrity preserves all 29 stable lesson IDs, eliminates raw book page citations, and keeps expert validation honesty`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        val parseResult = contentRepo.loadCatalogResult()
        assertTrue(parseResult is LessonContentParseResult.Success)
        val catalog = (parseResult as LessonContentParseResult.Success).catalog

        assertEquals("1.1.0", catalog.schemaVersion)
        assertEquals(ContentValidationStatus.PENDING_EXPERT_VALIDATION, catalog.validationStatus)

        val orderedLessons = catalog.courses.single().levels
            .sortedBy { it.orderIndex }
            .flatMap { it.lessons.sortedBy { l -> l.orderIndex } }

        assertEquals(29, orderedLessons.size)
        assertEquals(expectedStableLessonIds, orderedLessons.map { it.lessonId })

        val rawPageCitationRegex = Regex("""(ص\s*\d+|صفحه\s*\d+|کتاب\s+شیوه|فصل\s+پایانی\s+کتاب)""")
        val forbiddenHzRegex = Regex("""\b\d{2,4}(\.\d+)?\s*(Hz|hz|هرتز)\b""")

        catalog.courses.single().levels.forEach { level ->
            assertFalse(
                "Raw book citation found in level ${level.levelId} description",
                rawPageCitationRegex.containsMatchIn(level.descriptionFa)
            )
        }

        orderedLessons.forEach { lesson ->
            val activities = lesson.resolvedActivities()
            assertEquals((1..activities.size).toList(), activities.map { it.orderIndex })
            assertEquals(LearningActivityType.REFLECTION, activities.last().type)
            assertEquals("NONE", lesson.assessmentDefinition.mode)

            val allLessonText = buildString {
                append(lesson.titleFa).append(' ')
                append(lesson.summaryFa).append(' ')
                append(lesson.introductionFa).append(' ')
                append(lesson.explanation.summaryFa).append(' ')
                append(lesson.explanation.adultTechnicalNoteFa).append(' ')
                lesson.explanation.sections.forEach { append(it.headingFa).append(' ').append(it.bodyFa).append(' ') }
                activities.forEach { append(it.titleFa).append(' ').append(it.instructionFa).append(' ').append(it.bodyFa).append(' ') }
            }

            assertFalse(
                "Raw external book/page citation found in ${lesson.lessonId}",
                rawPageCitationRegex.containsMatchIn(allLessonText)
            )
            assertFalse(
                "Fabricated Hz claim found in ${lesson.lessonId}",
                forbiddenHzRegex.containsMatchIn(allLessonText)
            )
        }
    }

    @Test
    fun `learning progression enforces monotonic difficulty, active practical drills, and non-colliding cumulative repetition targets`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )
        val catalog = contentRepo.loadCatalog()!!
        val orderedLessons = catalog.courses.single().levels
            .sortedBy { it.orderIndex }
            .flatMap { it.lessons.sortedBy { l -> l.orderIndex } }

        // Monotonic difficulty ladder: BEGINNER <= FOUNDATION <= INTERMEDIATE
        val difficultyRank = mapOf(
            LessonDifficulty.BEGINNER to 0,
            LessonDifficulty.FOUNDATION to 1,
            LessonDifficulty.INTERMEDIATE to 2
        )
        var maxRankSeen = 0
        orderedLessons.forEach { lesson ->
            val rank = difficultyRank.getValue(lesson.difficulty)
            assertTrue(
                "Difficulty regressed at ${lesson.lessonId}: ${lesson.difficulty}",
                rank >= maxRankSeen
            )
            maxRankSeen = rank
        }

        // Chapters 4, 6, 7, 8, 9 (all active skill execution chapters) plus Ch5 L3 & Ch9 L1 must have active practice/repetition
        val practicalChapterIds = setOf(
            "chapter_4_basic_mizrab_technique",
            "chapter_6_basic_mizrab_exercises",
            "chapter_7_rhythmic_practice",
            "chapter_8_intro_musical_exercises",
            "chapter_9_beginner_pieces"
        )
        orderedLessons.filter { it.levelId in practicalChapterIds }.forEach { lesson ->
            val types = lesson.resolvedActivities().map { it.type }
            assertTrue(
                "Practical lesson ${lesson.lessonId} must include GUIDED_PRACTICE or REPETITION",
                LearningActivityType.GUIDED_PRACTICE in types || LearningActivityType.REPETITION in types
            )
        }

        // Ch5 L3 and Ch9 L1 gained active REPETITION activities in Phase 3-I while preserving original reflection activity IDs
        val ch5L3 = orderedLessons.first { it.lessonId == "lesson_ch5_rests_and_symbols" }
        assertTrue(ch5L3.resolvedActivities().any { it.type == LearningActivityType.REPETITION && it.targetRepetitions == 3 })
        assertTrue(ch5L3.resolvedActivities().any { it.activityId == "ch5_l3_act3_reflection" })

        val ch9L1 = orderedLessons.first { it.lessonId == "lesson_ch9_piece_roadmap_dynamics" }
        assertTrue(ch9L1.resolvedActivities().any { it.type == LearningActivityType.REPETITION && it.targetRepetitions == 3 })
        assertTrue(ch9L1.resolvedActivities().any { it.activityId == "ch9_l1_act3_reflection" })

        // Every lesson combining GUIDED_PRACTICE + REPETITION must require more cumulative reps in REPETITION than GUIDED_PRACTICE
        orderedLessons.forEach { lesson ->
            val acts = lesson.resolvedActivities()
            val gp = acts.firstOrNull { it.type == LearningActivityType.GUIDED_PRACTICE }
            val rep = acts.firstOrNull { it.type == LearningActivityType.REPETITION }
            if (gp != null && rep != null) {
                assertTrue(
                    "Repetition target (${rep.targetRepetitions}) must exceed Guided Practice target (${gp.targetRepetitions}) in ${lesson.lessonId}",
                    rep.targetRepetitions > gp.targetRepetitions
                )
            }
            if (rep != null) {
                assertEquals(
                    "completionCriteria.minPracticeAttempts must align with REPETITION target in ${lesson.lessonId}",
                    rep.targetRepetitions,
                    lesson.completionCriteria.minPracticeAttempts
                )
            }
        }
    }

    @Test
    fun `Child and Adult paths remain distinct, avoid raw kharak or lesson IDs in Child and Overview UI, and format activity briefs cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SanturAcademyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val contentRepo = AssetLessonContentRepository(
            context = context,
            assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
        )

        try {
            val catalog = contentRepo.loadCatalog()!!
            val orderedLessons = catalog.courses.single().levels.flatMap { it.lessons }

            // Zero raw R1..R9 / L1..L9 / A-B-A / Fine codes inside Child track copy
            val forbiddenChildCodes = Regex("""\b([RL][1-9]|A-B-A|Fine)\b""")
            orderedLessons.forEach { lesson ->
                val childBlob = buildString {
                    append(lesson.resolvedTitleFa(true)).append(' ')
                    append(lesson.resolvedSummaryFa(true)).append(' ')
                    append(lesson.resolvedIntroductionFa(true)).append(' ')
                    lesson.resolvedObjectives(true).forEach { append(it).append(' ') }
                    append(lesson.explanation.childFriendlyNoteFa).append(' ')
                    lesson.explanation.sections.forEach { append(it.resolvedBodyFa(true)).append(' ') }
                    lesson.resolvedActivities().forEach {
                        append(it.resolvedTitleFa(true)).append(' ')
                        append(it.resolvedInstructionFa(true)).append(' ')
                        append(it.resolvedBodyFa(true)).append(' ')
                    }
                }
                assertFalse(
                    "Raw technical code found in Child copy of ${lesson.lessonId}",
                    forbiddenChildCodes.containsMatchIn(childBlob)
                )
            }

            // ActionBrief formats R3/L3 cleanly and differentiates activity step focus
            val sampleLesson = orderedLessons.first { it.lessonId == "lesson_ch6_zard_sefid_control" }
            val childLabels = formatTargetStringGroupsFa(listOf("R3", "L3"), isChild = true)
            assertTrue(childLabels.contains("خرک ۳ راست") || childLabels.contains("خرک ۳ سمت راست"))
            assertFalse(childLabels.contains("R3"))

            val step1Brief = buildActivityActionBrief(sampleLesson.resolvedActivities()[0], sampleLesson, isChild = false, activityIndex = 0)
            val step2Brief = buildActivityActionBrief(sampleLesson.resolvedActivities()[1], sampleLesson, isChild = false, activityIndex = 1)
            assertNotEquals(step1Brief.learningFocusFa, step2Brief.learningFocusFa)
            assertTrue(step2Brief.physicalActionFa.contains("خرک ۳ راست/زرد"))

            // LearningEngine resolves human-readable Persian prerequisite titles (not raw lesson IDs)
            val learnerRepo = RoomLearnerProfileRepository(db.learnerProfileDao())
            val progressRepo = RoomProgressRepository(db.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val learningEngine = LearningEngine(contentRepo, progressRepo, progressEngine)

            val childLearner = learnerRepo.createLearner("باران", LearnerTrack.CHILD, "iranian_santur_9_kharak")
            val childOverview = learningEngine.getLessonOverview(childLearner, "lesson_ch4_alternation_and_hands")!!
            assertEquals(listOf("درس ۱۲: دقیقاً کجای سیم بزنیم؟"), childOverview.prerequisiteTitlesFa)

            val adultLearner = learnerRepo.createLearner("آرش", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val adultOverview = learningEngine.getLessonOverview(adultLearner, "lesson_ch4_alternation_and_hands")!!
            assertTrue(adultOverview.prerequisiteTitlesFa.single().contains("نقطه برخورد"))
            assertFalse(adultOverview.prerequisiteTitlesFa.single().contains("lesson_ch4_striking_zone"))

            // LessonOverviewScreen renders Persian prerequisites and completion criteria card cleanly
            composeTestRule.setContent {
                SanturAcademyTheme(isChildExperience = false) {
                    LessonOverviewScreen(
                        overview = adultOverview,
                        onNavigateBack = {},
                        onOpenLessonActivity = {},
                        onOpenSanturLayout = {}
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("lesson_overview_content")
                .performScrollToNode(hasTestTag("lesson_overview_prerequisites"))
            composeTestRule.onNodeWithTag("lesson_overview_prerequisites")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("نقطه برخورد", substring = true)
            composeTestRule.onNodeWithTag("lesson_overview_content")
                .performScrollToNode(hasTestTag("lesson_overview_completion_criteria"))
            composeTestRule.onNodeWithTag("lesson_overview_completion_criteria")
                .performScrollTo()
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("معیار تکمیل درس", substring = true)
                .assertIsDisplayed()
        } finally {
            db.close()
        }
    }

    @Test
    fun `guided practice bridge preserves consolidation repetition requirement and works without microphone or acoustic grading`() = runTest {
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
            val lessonEngine = LessonEngine(contentRepo, progressRepo, progressEngine) { 10_000L }

            val learner = learnerRepo.createLearner("کیان", LearnerTrack.ADULT, "iranian_santur_9_kharak")
            val lessonId = "lesson_ch7_whole_quarter_pulse"

            assertTrue(lessonEngine.loadLesson(learner, lessonId, autoStartIfNotStarted = true) is LessonTransitionResult.Success)
            val activities = lessonEngine.sessionState.value!!.activities
            val guided = activities.first { it.type == LearningActivityType.GUIDED_PRACTICE }
            val repetition = activities.first { it.type == LearningActivityType.REPETITION }

            // 1. Configure PracticeSessionController with PracticeGoal without microphone or audio grading
            val controller = PracticeSessionController()
            val goal = PracticeGoalFactory.forLessonActivity(
                lessonId = lessonId,
                activityId = guided.activityId,
                activityTitleFa = guided.resolvedTitleFa(false),
                activityInstructionFa = guided.resolvedInstructionFa(false),
                activityType = guided.type,
                targetRepetitions = guided.targetRepetitions,
                recommendedDurationSeconds = guided.recommendedDurationSeconds,
                suggestedMeter = MetronomeMeter.FOUR_FOUR,
                isChild = false
            )
            controller.configure(
                exerciseTitleFa = guided.resolvedTitleFa(false),
                exerciseInstructionFa = guided.resolvedInstructionFa(false),
                linkedLessonId = lessonId,
                linkedActivityId = guided.activityId,
                highlightedGroupIds = guided.targetStringGroupIds,
                defaultSelectedGroupId = guided.targetStringGroupIds.firstOrNull(),
                targetRepetitions = guided.targetRepetitions,
                recommendedDurationSeconds = guided.recommendedDurationSeconds,
                isChildMode = false,
                recommendedMeterName = MetronomeMeter.FOUR_FOUR.displayFa,
                goal = goal
            )
            controller.start()
            repeat(guided.targetRepetitions) { controller.incrementRepetition() }
            val finishedPractice = controller.finishIfNotSaved()!!
            assertTrue(finishedPractice.isGoalReached)

            // 2. Record practice contribution back into LessonEngine
            assertTrue(lessonEngine.completeCurrentActivity() is LessonTransitionResult.Success) // READING
            assertTrue(lessonEngine.nextActivity() is LessonTransitionResult.Success) // GUIDED_PRACTICE
            assertTrue(
                lessonEngine.recordPracticeContribution(
                    activityId = guided.activityId,
                    addedSeconds = 40,
                    addedRepetitions = finishedPractice.completedRepetitions,
                    markActivityCompleted = true
                ) is LessonTransitionResult.Success
            )
            assertTrue(lessonEngine.sessionState.value!!.isCurrentActivityCompleted)

            // 3. Move to REPETITION: cumulative target (5) must NOT already be exhausted by Guided Practice (2)!
            assertTrue(lessonEngine.nextActivity() is LessonTransitionResult.Success)
            assertEquals(repetition.activityId, lessonEngine.sessionState.value!!.currentActivity?.activityId)
            assertEquals(2, lessonEngine.sessionState.value!!.completedRepetitions)
            assertFalse(lessonEngine.sessionState.value!!.isCurrentActivityCompleted)

            val prematureRepComplete = lessonEngine.completeCurrentActivity()
            assertTrue(prematureRepComplete is LessonTransitionResult.InvalidTransition)

            // Complete remaining 3 consolidation repetitions -> now REPETITION finishes cleanly
            assertTrue(lessonEngine.recordRepetition(3) is LessonTransitionResult.Success)
            assertEquals(5, lessonEngine.sessionState.value!!.completedRepetitions)
            assertTrue(lessonEngine.sessionState.value!!.isCurrentActivityCompleted)

            // 4. Select reflection & complete lesson without audio involvement
            assertTrue(lessonEngine.nextActivity() is LessonTransitionResult.Success)
            assertTrue(lessonEngine.selectReflection(ReflectionOptionType.UNDERSTOOD) is LessonTransitionResult.Success)
            assertTrue(lessonEngine.completeLesson() is LessonTransitionResult.Success)
            assertEquals(LessonExecutionState.COMPLETED, lessonEngine.sessionState.value!!.state)
        } finally {
            db.close()
        }
    }

    @Test
    fun `regression preserves pre-existing Room lesson completions and runtime progress after Phase 3-I catalog updates`() = runTest {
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

            val learner = learnerRepo.createLearner("مهتاب", LearnerTrack.ADULT, "iranian_santur_9_kharak")

            // Simulate pre-Phase-3-I persisted progress (completed Ch1 L1 & runtime progress on Ch5 L3)
            progressRepo.saveLessonCompletion(
                LessonCompletionRecord(
                    recordId = "${learner.learnerId}_lesson_ch1_intro_santur",
                    learnerId = learner.learnerId,
                    courseId = "course_santur_foundation_v1",
                    lessonId = "lesson_ch1_intro_santur",
                    status = LessonCompletionStatus.COMPLETED,
                    completedAtEpochMs = 5000L,
                    notesFa = "پیش از ارتقای فاز ۳-I"
                )
            )
            progressRepo.saveLessonRuntimeProgress(
                LessonRuntimeProgress(
                    recordId = "${learner.learnerId}_lesson_ch5_rests_and_symbols",
                    learnerId = learner.learnerId,
                    courseId = "course_santur_foundation_v1",
                    chapterId = "chapter_5_basic_music_concepts",
                    lessonId = "lesson_ch5_rests_and_symbols",
                    state = LessonExecutionState.PAUSED,
                    currentActivityIndex = 1,
                    completedActivityIds = setOf("ch5_l3_act1_reading", "ch5_l3_act3_reflection"),
                    completedRepetitions = 0,
                    elapsedPracticeSeconds = 75,
                    reflectionChoice = LearnerReflectionChoice.UNDERSTOOD,
                    lastUpdatedEpochMs = 8000L
                )
            )

            val path = learningEngine.getLearningPath(learner)
            assertEquals(1, path.completedLessonsCount)
            assertTrue(path.items.first { it.lesson.lessonId == "lesson_ch1_santur_components" }.isUnlocked)

            // Verify runtime progress referencing preserved activity IDs restores cleanly in LessonEngine
            val loaded = lessonEngine.loadLesson(learner, "lesson_ch5_rests_and_symbols")
            assertTrue(loaded is LessonTransitionResult.Success)
            val snapshot = (loaded as LessonTransitionResult.Success).snapshot
            assertEquals(LessonExecutionState.PAUSED, snapshot.state)
            assertTrue("ch5_l3_act1_reading" in snapshot.completedActivityIds)
            assertTrue("ch5_l3_act3_reflection" in snapshot.completedActivityIds)
            assertNotNull(progressRepo.observeLessonCompletions(learner.learnerId).first().firstOrNull())
        } finally {
            db.close()
        }
    }
}
