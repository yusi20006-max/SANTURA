package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.app.LessonActivityUiState
import com.example.santuracademy.assessment.AssessmentExecutionStatus
import com.example.santuracademy.designsystem.ExperienceMode
import com.example.santuracademy.designsystem.PendingExpertValidationChip
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.PlaceholderFeatureBanner
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SanturTopBar
import com.example.santuracademy.designsystem.SectionHeader
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learning.LearningPathSnapshot
import com.example.santuracademy.learning.TrackTailoredLessonOverview
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonDifficulty
import com.example.santuracademy.progress.LessonExecutionState

/**
 * Screen 5: Learning Path (مسیر یادگیری — Phase 3-A)
 * Displays chapter-level real progress and track-adapted Child/Adult lesson presentations
 * backed by shared stable lesson IDs.
 */
@Composable
fun LearningPathScreen(
    experienceConfig: TrackExperienceConfig,
    learningPath: LearningPathSnapshot?,
    onOpenLessonOverview: (String) -> Unit
) {
    val isChild = experienceConfig.mode == ExperienceMode.CHILD_GUIDED_ADVENTURE

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .testTag("learning_path_list"),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val allLevels = learningPath?.courses
                .orEmpty()
                .flatMap { it.levels.sortedBy { lvl -> lvl.orderIndex } }
            val chaptersCount = allLevels.size

            item {
                SectionHeader(
                    title = experienceConfig.learningPathHeaderFa,
                    subtitle = if (learningPath != null) {
                        val chaptersPart = if (chaptersCount > 0) "${PersianDigits.format(chaptersCount)} فصل • " else ""
                        "$chaptersPart${PersianDigits.format(learningPath.completedLessonsCount)} از ${PersianDigits.format(learningPath.totalLessonsCount)} درس تکمیل شده"
                    } else {
                        "بارگذاری داده‌محور از JSON نسخه‌بندی‌شده"
                    }
                )
            }

            if (learningPath != null && learningPath.totalLessonsCount > 0) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learning_path_chapter_progress_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = learningPath.currentChapterTitleFa ?: "فصل ۱: آشنایی با سنتور",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${PersianDigits.format(learningPath.overallProgressPercent)}٪",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { learningPath.overallProgressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "فصل‌های کامل‌شده: ${PersianDigits.format(learningPath.completedChaptersCount)} از ${PersianDigits.format(learningPath.totalChaptersCount)} • نسخه اسکیما ${learningPath.catalogSchemaVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("learning_path_completed_chapters_text")
                            )
                        }
                    }
                }
            }

            val noticeText = learningPath?.noticeFa
            if (!noticeText.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = SanturColors.PendingValidationBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PendingExpertValidationChip()
                            Text(
                                text = noticeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = SanturColors.PendingValidationText
                            )
                        }
                    }
                }
            }

            val pathItems = learningPath?.items.orEmpty()
            if (pathItems.isEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "محتوای آموزشی در حال بارگذاری است",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "درس‌ها از فایل JSON محلی خوانده می‌شوند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                val itemsByChapter = pathItems.groupBy { it.chapterId }
                val chapterEntries = if (allLevels.isNotEmpty()) {
                    allLevels.mapNotNull { level ->
                        val chapterItems = itemsByChapter[level.levelId].orEmpty()
                        if (chapterItems.isEmpty()) null else Triple(level.levelId, level, chapterItems)
                    }
                } else {
                    itemsByChapter.entries.map { (chId, chItems) -> Triple(chId, null, chItems) }
                }

                chapterEntries.forEach { (chapterId, levelDef, chapterItems) ->
                    val chapterCompletedCount = chapterItems.count { it.isCompleted }
                    val chapterTitle = levelDef?.resolvedTitleFa(isChild)
                        ?: chapterItems.first().levelTitleFa
                    val chapterDescription = levelDef?.resolvedDescriptionFa(isChild).orEmpty()

                    item(key = "chapter_header_$chapterId") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("learning_path_chapter_header_$chapterId")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = chapterTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusChip(
                                        text = "${PersianDigits.format(chapterCompletedCount)} از ${PersianDigits.format(chapterItems.size)}",
                                        containerColor = if (chapterCompletedCount >= chapterItems.size) {
                                            SanturColors.SuccessJadeBg
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        contentColor = if (chapterCompletedCount >= chapterItems.size) {
                                            SanturColors.SuccessJadeText
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    )
                                }
                                if (chapterDescription.isNotBlank()) {
                                    Text(
                                        text = chapterDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    items(chapterItems, key = { it.lesson.lessonId }) { item ->
                        val isCompleted = item.isCompleted
                        val isPaused = item.executionState == LessonExecutionState.PAUSED
                        val isInProgress = item.executionState == LessonExecutionState.IN_PROGRESS

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("learning_path_lesson_${item.lesson.lessonId}")
                                .clickable(enabled = item.isUnlocked) {
                                    onOpenLessonOverview(item.lesson.lessonId)
                                },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (isInProgress || isPaused) 1.5.dp else 1.dp,
                            color = when {
                                isCompleted -> SanturColors.SuccessJadeText.copy(alpha = 0.5f)
                                isInProgress || isPaused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.levelTitleFa,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StatusChip(
                                    text = when {
                                        !item.isUnlocked -> "قفل (پیش‌نیاز)"
                                        isCompleted -> "تکمیل‌شده"
                                        isPaused -> "متوقف (بخش ${PersianDigits.format(item.currentActivityIndex + 1)})"
                                        isInProgress -> "در حال یادگیری"
                                        else -> "آماده شروع"
                                    },
                                    containerColor = when {
                                        !item.isUnlocked -> MaterialTheme.colorScheme.surfaceVariant
                                        isCompleted -> SanturColors.SuccessJadeBg
                                        isPaused -> SanturColors.PlaceholderAmberBg
                                        isInProgress -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    contentColor = when {
                                        !item.isUnlocked -> MaterialTheme.colorScheme.onSurfaceVariant
                                        isCompleted -> SanturColors.SuccessJadeText
                                        isPaused -> SanturColors.PlaceholderAmberText
                                        isInProgress -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    icon = when {
                                        !item.isUnlocked -> Icons.Rounded.Lock
                                        isCompleted -> Icons.Rounded.CheckCircle
                                        isPaused -> Icons.Rounded.PauseCircle
                                        isInProgress -> Icons.Rounded.PlayCircle
                                        else -> Icons.AutoMirrored.Rounded.MenuBook
                                    }
                                )
                            }

                            Text(
                                text = item.lesson.resolvedTitleFa(isChild),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = item.lesson.resolvedSummaryFa(isChild),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${PersianDigits.format(item.lesson.estimatedMinutes)} دقیقه",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${PersianDigits.format(item.totalActivitiesCount)} فعالیت",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = difficultyLabelFa(item.lesson.difficulty),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/**
 * Screen 6: Lesson Overview (نمای کلی درس)
 */
@Composable
fun LessonOverviewScreen(
    overview: TrackTailoredLessonOverview?,
    errorMessageFa: String? = null,
    onNavigateBack: () -> Unit,
    onOpenLessonActivity: (String) -> Unit,
    onOpenSanturLayout: () -> Unit
) {
    val isChild = overview?.learnerTrack == LearnerTrack.CHILD

    Scaffold(
        topBar = {
            SanturTopBar(
                title = "نمای کلی درس",
                subtitle = overview?.lesson?.resolvedTitleFa(isChild),
                onNavigateBack = onNavigateBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (overview == null && !errorMessageFa.isNullOrBlank()) {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .testTag("lesson_overview_error_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "درس یافت نشد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = errorMessageFa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        OutlinedButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("lesson_overview_error_back_button")
                        ) {
                            Text("بازگشت")
                        }
                    }
                }
            } else if (overview == null) {
                Text(
                    text = "در حال بارگذاری اطلاعات درس...",
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                val lesson = overview.lesson
                val activities = lesson.resolvedActivities()
                val ctaLabel = when (overview.executionState) {
                    LessonExecutionState.IN_PROGRESS,
                    LessonExecutionState.PAUSED -> "ادامه درس (بخش ${PersianDigits.format(overview.currentActivityIndex + 1)} از ${PersianDigits.format(overview.totalActivitiesCount.coerceAtLeast(1))})"
                    LessonExecutionState.COMPLETED -> "مرور مجدد درس"
                    LessonExecutionState.NOT_STARTED -> if (isChild) "شروع این درس" else "شروع درس"
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 620.dp)
                        .testTag("lesson_overview_content"),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PendingExpertValidationChip()
                                    StatusChip(
                                        text = "${PersianDigits.format(lesson.estimatedMinutes)} دقیقه",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = lesson.resolvedTitleFa(isChild),
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = lesson.resolvedIntroductionFa(isChild),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = overview.primaryNoteFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isChild) {
                                        "در این درس چه چیزهایی یاد می‌گیری؟"
                                    } else {
                                        "اهداف آموزشی و پیش‌نیازها"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                lesson.resolvedObjectives(isChild).forEach { objective ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.TaskAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                        )
                                        Text(text = objective, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                if (overview.showTechnicalDetails || overview.prerequisiteTitlesFa.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (overview.prerequisiteTitlesFa.isEmpty()) {
                                            if (isChild) "پیش‌نیاز: ندارد (شروع مسیر)" else "پیش‌نیاز: ندارد (درس آغازین دوره)"
                                        } else {
                                            "پیش‌نیاز: ${overview.prerequisiteTitlesFa.joinToString("، ")}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("lesson_overview_prerequisites")
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isChild) "گام‌های این درس" else "ساختار و فعالیت‌های درس",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                activities.forEachIndexed { idx, activity ->
                                    val typeBadge = when (activity.type) {
                                        LearningActivityType.READING -> "مطالعه"
                                        LearningActivityType.OBSERVATION -> "مشاهده"
                                        LearningActivityType.GUIDED_PRACTICE -> "تمرین هدایت‌شده"
                                        LearningActivityType.REPETITION -> "تکرار (${PersianDigits.format(activity.targetRepetitions.coerceAtLeast(1))} بار)"
                                        LearningActivityType.REFLECTION -> "بازخورد"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${PersianDigits.format(idx + 1)}. ${activity.resolvedTitleFa(isChild)}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = typeBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = activity.resolvedInstructionFa(isChild),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                val maxRepGoal = activities
                                    .filter { it.type == LearningActivityType.REPETITION || it.type == LearningActivityType.GUIDED_PRACTICE }
                                    .maxOfOrNull { it.targetRepetitions }
                                    ?.coerceAtLeast(lesson.completionCriteria.minPracticeAttempts)
                                    ?: lesson.completionCriteria.minPracticeAttempts
                                val completionSummaryFa = buildString {
                                    append("تکمیل هر ${PersianDigits.format(activities.size)} گام درس")
                                    if (maxRepGoal > 0) {
                                        append("، ثبت دست‌کم ${PersianDigits.format(maxRepGoal)} تکرار آرام")
                                    }
                                    if (lesson.completionCriteria.requireReflectionSelection) {
                                        append(" و انتخاب بازخورد پایانی")
                                    }
                                    append(
                                        if (isChild) {
                                            " (بدون نمره صوتی خودکار)."
                                        } else {
                                            "؛ ارزیابی صوتی خودکار غیرفعال است و پیشرفت بر پایه اجرای واقعی و خودارزیابی ثبت می‌شود."
                                        }
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lesson_overview_completion_criteria")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (isChild) "چطور این درس تمام می‌شود؟" else "معیار تکمیل درس:",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = completionSummaryFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onOpenLessonActivity(lesson.lessonId) },
                                enabled = overview.prerequisitesSatisfied,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("lesson_overview_start_activity_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(imageVector = Icons.Rounded.PlayCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(ctaLabel)
                            }
                            OutlinedButton(
                                onClick = onOpenSanturLayout,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lesson_overview_open_layout_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("مشاهده روی چیدمان ساز سنتور")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun difficultyLabelFa(difficulty: LessonDifficulty): String = when (difficulty) {
    LessonDifficulty.BEGINNER -> "مقدماتی"
    LessonDifficulty.FOUNDATION -> "پایه"
    LessonDifficulty.INTERMEDIATE -> "میانی"
}

/**
 * Retained legacy composable wrapper for source compatibility with any older callers.
 * Active navigation routes use [LessonRunnerScreen].
 */
@Composable
fun LessonActivityPlaceholderScreen(
    state: LessonActivityUiState,
    onNavigateBack: () -> Unit,
    onMarkSampleStudied: (String) -> Unit,
    onOpenMicSetup: () -> Unit
) {
    val lesson = state.overview?.lesson
    val assessment = state.assessmentCheck

    Scaffold(
        topBar = {
            SanturTopBar(
                title = "فعالیت درس",
                subtitle = lesson?.titleFa,
                onNavigateBack = onNavigateBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .testTag("lesson_activity_placeholder_screen"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    PlaceholderFeatureBanner(
                        titleFa = "صفحه نمای قدیمی فعالیت درس",
                        descriptionFa = "در فاز ۳-الف اجرای درس از طریق صفحه جدید LessonRunnerScreen انجام می‌شود."
                    )
                }

                if (lesson != null) {
                    if (assessment != null) {
                        item {
                            Text(
                                text = when (assessment.status) {
                                    AssessmentExecutionStatus.NOT_IMPLEMENTED_PHASE_1 -> "ارزیابی صوتی غیرفعال"
                                    AssessmentExecutionStatus.INSTRUMENT_MISMATCH -> "ناهمخوانی پروفایل"
                                    AssessmentExecutionStatus.EVALUATED -> "ارزیابی شد"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    item {
                        Button(
                            onClick = { onMarkSampleStudied(lesson.lessonId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("lesson_activity_mark_studied_button")
                        ) {
                            Text("ثبت مطالعه درس")
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = onOpenMicSetup,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("تنظیم میکروفون")
                        }
                    }
                }
            }
        }
    }
}
