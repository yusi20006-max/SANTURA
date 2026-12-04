package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.santuracademy.designsystem.ExperienceMode
import com.example.santuracademy.designsystem.MetricStatCard
import com.example.santuracademy.designsystem.PendingExpertValidationChip
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.QuickActionTile
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SectionHeader
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learning.LearningPathItem
import com.example.santuracademy.learning.LearningPathSnapshot
import com.example.santuracademy.progress.ProgressSummary

/**
 * Screen 4: Main Dashboard (پیشخوان اصلی — Phase 3-A)
 * Displays real stored learner progress from Room (zero hardcoded percentages):
 * Start Learning vs Continue Learning, current chapter, current/next recommended lesson,
 * overall progress bar, recently completed lessons, Practice shortcut, and Learning Path shortcut.
 */
@Composable
fun MainDashboardScreen(
    learner: LearnerProfile,
    experienceConfig: TrackExperienceConfig,
    activeInstrument: InstrumentProfile?,
    learningPath: LearningPathSnapshot?,
    progressSummary: ProgressSummary?,
    onOpenLearningPath: () -> Unit,
    onOpenLessonOverview: (String) -> Unit,
    onResumeLesson: (String) -> Unit = onOpenLessonOverview,
    onOpenSanturLayout: () -> Unit,
    onOpenMicSetup: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenParentDashboard: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTuningFoundation: () -> Unit = {}
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (experienceConfig.mode == ExperienceMode.CHILD_GUIDED_ADVENTURE) {
            ChildAdventureDashboard(
                learner = learner,
                config = experienceConfig,
                activeInstrument = activeInstrument,
                learningPath = learningPath,
                progressSummary = progressSummary,
                onOpenLearningPath = onOpenLearningPath,
                onOpenLessonOverview = onOpenLessonOverview,
                onResumeLesson = onResumeLesson,
                onOpenSanturLayout = onOpenSanturLayout,
                onOpenMicSetup = onOpenMicSetup,
                onOpenTuningFoundation = onOpenTuningFoundation,
                onOpenPractice = onOpenPractice,
                onOpenProgress = onOpenProgress,
                onOpenParentDashboard = onOpenParentDashboard,
                onOpenSettings = onOpenSettings
            )
        } else {
            AdultConservatoryDashboard(
                learner = learner,
                config = experienceConfig,
                activeInstrument = activeInstrument,
                learningPath = learningPath,
                progressSummary = progressSummary,
                onOpenLearningPath = onOpenLearningPath,
                onOpenLessonOverview = onOpenLessonOverview,
                onResumeLesson = onResumeLesson,
                onOpenSanturLayout = onOpenSanturLayout,
                onOpenMicSetup = onOpenMicSetup,
                onOpenTuningFoundation = onOpenTuningFoundation,
                onOpenPractice = onOpenPractice,
                onOpenProgress = onOpenProgress,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

private data class DashboardPrimaryActionModel(
    val headerLabelFa: String,
    val chapterTitleFa: String,
    val lessonTitleFa: String,
    val subtitleFa: String,
    val buttonLabelFa: String,
    val targetLessonId: String?,
    val isResumingActiveLesson: Boolean
)

private fun buildPrimaryActionModel(
    learningPath: LearningPathSnapshot?,
    isChild: Boolean
): DashboardPrimaryActionModel {
    val resumable = learningPath?.activeResumableItem
    val recommended = learningPath?.nextRecommendedItem
    val chapterTitle = learningPath?.currentChapterTitleFa ?: "فصل ۱: آشنایی با سنتور"
    val completedCount = learningPath?.completedLessonsCount ?: 0
    val totalCount = learningPath?.totalLessonsCount ?: 0

    return when {
        resumable != null -> DashboardPrimaryActionModel(
            headerLabelFa = if (isChild) "ادامه درس ناتمام تو" else "ادامه درس فعال",
            chapterTitleFa = resumable.levelTitleFa,
            lessonTitleFa = resumable.lesson.resolvedTitleFa(isChild),
            subtitleFa = "بخش ${PersianDigits.format(resumable.currentActivityIndex + 1)} از ${PersianDigits.format(resumable.totalActivitiesCount.coerceAtLeast(1))} • ذخیره شده در حافظه محلی",
            buttonLabelFa = "ادامه یادگیری",
            targetLessonId = resumable.lesson.lessonId,
            isResumingActiveLesson = true
        )
        completedCount == 0 && recommended != null -> DashboardPrimaryActionModel(
            headerLabelFa = if (isChild) "شروع سفر سنتور" else "نخستین درس دوره",
            chapterTitleFa = recommended.levelTitleFa,
            lessonTitleFa = recommended.lesson.resolvedTitleFa(isChild),
            subtitleFa = recommended.lesson.resolvedSummaryFa(isChild),
            buttonLabelFa = "شروع یادگیری",
            targetLessonId = recommended.lesson.lessonId,
            isResumingActiveLesson = false
        )
        totalCount > 0 && completedCount >= totalCount -> DashboardPrimaryActionModel(
            headerLabelFa = if (isChild) "دوره مقدماتی تمام شد!" else "دوره مقدماتی با موفقیت تکمیل شد",
            chapterTitleFa = chapterTitle,
            lessonTitleFa = recommended?.lesson?.resolvedTitleFa(isChild) ?: "مرور دوره مقدماتی",
            subtitleFa = "تمامی ${PersianDigits.format(totalCount)} درس دوره مقدماتی تکمیل شده‌اند؛ هر زمان می‌توانید مرور یا تمرین کنید.",
            buttonLabelFa = "مرور مسیر یادگیری",
            targetLessonId = null,
            isResumingActiveLesson = false
        )
        recommended != null -> DashboardPrimaryActionModel(
            headerLabelFa = if (isChild) "درس پیشنهادی بعدی تو" else "درس پیشنهادی بعدی",
            chapterTitleFa = recommended.levelTitleFa,
            lessonTitleFa = recommended.lesson.resolvedTitleFa(isChild),
            subtitleFa = recommended.lesson.resolvedSummaryFa(isChild),
            buttonLabelFa = "ادامه یادگیری",
            targetLessonId = recommended.lesson.lessonId,
            isResumingActiveLesson = false
        )
        else -> DashboardPrimaryActionModel(
            headerLabelFa = "مسیر یادگیری سنتور",
            chapterTitleFa = chapterTitle,
            lessonTitleFa = "آشنایی با سنتور",
            subtitleFa = "درس‌های آفلاین دوره مقدماتی آماده مطالعه هستند.",
            buttonLabelFa = "شروع یادگیری",
            targetLessonId = null,
            isResumingActiveLesson = false
        )
    }
}

@Composable
private fun ChildAdventureDashboard(
    learner: LearnerProfile,
    config: TrackExperienceConfig,
    activeInstrument: InstrumentProfile?,
    learningPath: LearningPathSnapshot?,
    progressSummary: ProgressSummary?,
    onOpenLearningPath: () -> Unit,
    onOpenLessonOverview: (String) -> Unit,
    onResumeLesson: (String) -> Unit,
    onOpenSanturLayout: () -> Unit,
    onOpenMicSetup: () -> Unit,
    onOpenTuningFoundation: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenParentDashboard: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val primaryAction = buildPrimaryActionModel(learningPath, isChild = true)
    val milestoneCount = progressSummary?.milestonesCount ?: 0
    val completedCount = learningPath?.completedLessonsCount ?: (progressSummary?.completedLessonsCount ?: 0)
    val totalLessons = learningPath?.totalLessonsCount ?: 0
    val completedChapters = learningPath?.completedChaptersCount ?: 0
    val totalChapters = learningPath?.totalChaptersCount ?: 0
    val totalRepetitions = progressSummary?.totalRepetitionsCount ?: 0
    val recentlyCompleted = learningPath?.recentlyCompletedItems.orEmpty()
    val upcomingUnlocked = learningPath?.upcomingUnlockedItems
        .orEmpty()
        .filter { it.lesson.lessonId != primaryAction.targetLessonId }
        .take(2)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .testTag("dashboard_child_container"),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(config.cardSpacing)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(SanturColors.ChildSkyTeal, Color(0xFF1A9A8A))
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusChip(
                                text = "مسیر کودک • هدف ${PersianDigits.format(learner.preferences.dailyGoalMinutes)} دقیقه",
                                containerColor = Color.White.copy(alpha = 0.2f),
                                contentColor = Color.White
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "نشان‌ها",
                                    tint = Color(0xFFFFE07D)
                                )
                                Text(
                                    text = "${PersianDigits.format(milestoneCount)} نشان",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = "${config.greetingPrefixFa} ${learner.displayName}!",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Text(
                            text = config.dashboardSubtitleFa,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }

        // Real Start / Continue / Next Recommended Lesson Hero Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = SanturColors.ChildPeachTint),
                border = BorderStroke(1.5.dp, SanturColors.ChildApricotCoral.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("dashboard_hero_lesson_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SanturColors.ChildApricotCoral),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = null,
                                tint = Color.White
                            )
                        }
                        Column {
                            Text(
                                text = "${primaryAction.headerLabelFa} • ${primaryAction.chapterTitleFa}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF6B280C)
                            )
                            Text(
                                text = primaryAction.lessonTitleFa,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = primaryAction.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val targetId = primaryAction.targetLessonId
                            when {
                                targetId != null && primaryAction.isResumingActiveLesson -> onResumeLesson(targetId)
                                targetId != null -> onOpenLessonOverview(targetId)
                                else -> onOpenLearningPath()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(config.primaryButtonMinHeight)
                            .testTag("dashboard_primary_cta"),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = primaryAction.buttonLabelFa, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // Real Stored Overall Progress Card
        item {
            DashboardOverallProgressCard(
                chapterTitleFa = learningPath?.currentChapterTitleFa ?: "فصل ۱: آشنایی با ساز سنتور",
                completedLessonsCount = completedCount,
                totalLessonsCount = totalLessons,
                completedChaptersCount = completedChapters,
                totalChaptersCount = totalChapters,
                totalRepetitionsCount = totalRepetitions,
                progressFraction = learningPath?.overallProgressFraction ?: 0f,
                progressPercent = learningPath?.overallProgressPercent ?: 0,
                onOpenLearningPath = onOpenLearningPath
            )
        }

        // Visual progress strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricStatCard(
                    label = "درس‌های تکمیل‌شده",
                    value = PersianDigits.format(completedCount),
                    icon = Icons.Rounded.AutoStories,
                    accentColor = SanturColors.ChildSkyTeal,
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    label = "نشست‌های تمرین",
                    value = PersianDigits.format(progressSummary?.practiceSessionsCount ?: 0),
                    icon = Icons.Rounded.GraphicEq,
                    accentColor = SanturColors.ChildSunnySaffron,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (upcomingUnlocked.isNotEmpty()) {
            item {
                UpcomingUnlockedLessonsCard(
                    items = upcomingUnlocked,
                    isChild = true,
                    onOpenLessonOverview = onOpenLessonOverview
                )
            }
        }

        if (recentlyCompleted.isNotEmpty()) {
            item {
                RecentlyCompletedLessonsCard(
                    items = recentlyCompleted.take(3),
                    isChild = true,
                    onOpenLessonOverview = onOpenLessonOverview
                )
            }
        }

        item {
            SectionHeader(title = "کارهای هیجان‌انگیز با سنتور")
        }

        item {
            QuickActionTile(
                title = config.practiceCardTitleFa,
                subtitle = "نمای افقی سنتور، مترونوم آرام (۲/۴ تا ۶/۸) و شمارنده تکرار آفلاین",
                icon = Icons.Rounded.GraphicEq,
                testTag = "dashboard_open_practice",
                isPlaceholder = false,
                accentColor = SanturColors.ChildApricotCoral,
                onClick = onOpenPractice
            )
        }

        item {
            val chaptersCount = learningPath?.courses?.sumOf { it.levels.size } ?: 0
            QuickActionTile(
                title = if (chaptersCount > 1) {
                    "مسیر یادگیری (${PersianDigits.format(chaptersCount)} فصل)"
                } else {
                    "مسیر یادگیری دوره"
                },
                subtitle = if (totalLessons > 0) {
                    "${PersianDigits.format(completedCount)} از ${PersianDigits.format(totalLessons)} درس تکمیل شده"
                } else {
                    "در حال بارگذاری مسیر یادگیری..."
                },
                icon = Icons.Rounded.AutoStories,
                testTag = "dashboard_open_learning_path",
                isPlaceholder = false,
                accentColor = SanturColors.ChildSkyTeal,
                onClick = onOpenLearningPath
            )
        }

        item {
            QuickActionTile(
                title = "نقشه ساز سنتور من",
                subtitle = activeInstrument?.identity?.persianName ?: "تماشای خرک‌ها و سیم‌های رنگی",
                iconPainter = painterResource(id = R.drawable.ic_santur_nav),
                testTag = "dashboard_open_santur_layout",
                accentColor = SanturColors.ChildSkyTeal,
                onClick = onOpenSanturLayout
            )
        }

        item {
            QuickActionTile(
                title = "تنظیم و تست میکروفون",
                subtitle = "کالیبراسیون و بررسی زنده سطح سیگنال میکروفون",
                icon = Icons.Rounded.Mic,
                testTag = "dashboard_open_mic_setup",
                isPlaceholder = false,
                accentColor = SanturColors.ChildSunnySaffron,
                onClick = onOpenMicSetup
            )
        }

        item {
            QuickActionTile(
                title = "پایه کوک‌سنجی سنتور",
                subtitle = "انتخاب سیم‌های زرد، سفید و پشت‌خرک و مشاهده فرکانس زنده (اهداف در انتظار تأیید)",
                icon = Icons.Rounded.Tune,
                testTag = "dashboard_open_tuning_foundation",
                isPlaceholder = false,
                accentColor = SanturColors.StudioDeepTeal,
                onClick = onOpenTuningFoundation
            )
        }

        if (learner.preferences.parentSummaryShortcutEnabled) {
            item {
                QuickActionTile(
                    title = "داشبورد والدین",
                    subtitle = "مشاهده پیشرفت کودک و وضعیت امکانات والدین (پیش‌نمایش فاز ۱)",
                    icon = Icons.Rounded.SupervisorAccount,
                    testTag = "dashboard_open_parent_dashboard",
                    isPlaceholder = true,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = onOpenParentDashboard
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProgress,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_progress_btn")
                ) { Text("پیشرفت من") }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_settings_btn")
                ) { Text("تنظیمات و تغییر کاربر") }
            }
        }
    }
}

@Composable
private fun AdultConservatoryDashboard(
    learner: LearnerProfile,
    config: TrackExperienceConfig,
    activeInstrument: InstrumentProfile?,
    learningPath: LearningPathSnapshot?,
    progressSummary: ProgressSummary?,
    onOpenLearningPath: () -> Unit,
    onOpenLessonOverview: (String) -> Unit,
    onResumeLesson: (String) -> Unit,
    onOpenSanturLayout: () -> Unit,
    onOpenMicSetup: () -> Unit,
    onOpenTuningFoundation: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val primaryAction = buildPrimaryActionModel(learningPath, isChild = false)
    val completedCount = learningPath?.completedLessonsCount ?: (progressSummary?.completedLessonsCount ?: 0)
    val totalLessons = learningPath?.totalLessonsCount ?: 0
    val completedChapters = learningPath?.completedChaptersCount ?: 0
    val totalChapters = learningPath?.totalChaptersCount ?: 0
    val totalRepetitions = progressSummary?.totalRepetitionsCount ?: 0
    val recentlyCompleted = learningPath?.recentlyCompletedItems.orEmpty()
    val upcomingUnlocked = learningPath?.upcomingUnlockedItems
        .orEmpty()
        .filter { it.lesson.lessonId != primaryAction.targetLessonId }
        .take(2)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .testTag("dashboard_adult_container"),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(config.cardSpacing)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = SanturColors.DeepTurquoiseDark)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            text = "مسیر بزرگسال",
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        )
                        Text(
                            text = "هدف روزانه: ${PersianDigits.format(learner.preferences.dailyGoalMinutes)} دقیقه",
                            style = MaterialTheme.typography.labelMedium,
                            color = SanturColors.SoftGoldTint
                        )
                    }
                    Text(
                        text = "${config.greetingPrefixFa} ${learner.displayName}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = config.dashboardSubtitleFa,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Structured Start / Continue / Next Recommended Lesson Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("dashboard_hero_lesson_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${primaryAction.headerLabelFa} • ${primaryAction.chapterTitleFa}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = primaryAction.lessonTitleFa,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = primaryAction.subtitleFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val targetId = primaryAction.targetLessonId
                                when {
                                    targetId != null && primaryAction.isResumingActiveLesson -> onResumeLesson(targetId)
                                    targetId != null -> onOpenLessonOverview(targetId)
                                    else -> onOpenLearningPath()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(config.primaryButtonMinHeight)
                                .testTag("dashboard_primary_cta"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = primaryAction.buttonLabelFa)
                        }
                        OutlinedButton(
                            onClick = onOpenLearningPath,
                            modifier = Modifier
                                .height(config.primaryButtonMinHeight)
                                .testTag("dashboard_open_learning_path"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("فهرست فصل‌ها")
                        }
                    }
                }
            }
        }

        // Real Stored Overall Progress Card
        item {
            DashboardOverallProgressCard(
                chapterTitleFa = learningPath?.currentChapterTitleFa ?: "فصل ۱: آشنایی با سنتور",
                completedLessonsCount = completedCount,
                totalLessonsCount = totalLessons,
                completedChaptersCount = completedChapters,
                totalChaptersCount = totalChapters,
                totalRepetitionsCount = totalRepetitions,
                progressFraction = learningPath?.overallProgressFraction ?: 0f,
                progressPercent = learningPath?.overallProgressPercent ?: 0,
                onOpenLearningPath = onOpenLearningPath
            )
        }

        // Analytical metrics row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricStatCard(
                    label = "درس‌های تکمیل‌شده",
                    value = PersianDigits.format(completedCount),
                    icon = Icons.Rounded.AutoStories,
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    label = "نشست‌های تمرین",
                    value = PersianDigits.format(progressSummary?.practiceSessionsCount ?: 0),
                    icon = Icons.Rounded.GraphicEq,
                    accentColor = SanturColors.WalnutAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    label = "دستاوردها",
                    value = PersianDigits.format(progressSummary?.milestonesCount ?: 0),
                    icon = Icons.Rounded.EmojiEvents,
                    accentColor = SanturColors.BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (upcomingUnlocked.isNotEmpty()) {
            item {
                UpcomingUnlockedLessonsCard(
                    items = upcomingUnlocked,
                    isChild = false,
                    onOpenLessonOverview = onOpenLessonOverview
                )
            }
        }

        if (recentlyCompleted.isNotEmpty()) {
            item {
                RecentlyCompletedLessonsCard(
                    items = recentlyCompleted.take(3),
                    isChild = false,
                    onOpenLessonOverview = onOpenLessonOverview
                )
            }
        }

        // Technical instrument profile summary card (Adult specific)
        if (learner.preferences.showTechnicalMetadata && activeInstrument != null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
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
                                text = "پروفایل فعال ساز: ${activeInstrument.identity.persianName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusChip(
                                text = "${PersianDigits.format(activeInstrument.model.kharakCount)} خرک",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "مدل: ${activeInstrument.model.modelCode} • نسخه پروفایل: ${activeInstrument.profileVersion} • اسکیما: ${activeInstrument.schemaVersion} • نواحی ساختاری: ${PersianDigits.format(activeInstrument.allPlayableSlots().size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PendingExpertValidationChip()
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "تمرین و ابزارهای ساز",
                subtitle = "اتاق تمرین هدایت‌شده و مترونوم آفلاین بدون نیاز به میکروفون در دسترس هستند."
            )
        }

        item {
            QuickActionTile(
                title = config.practiceCardTitleFa,
                subtitle = "نمای افقی تخت سنتور، مترونوم آفلاین (۲/۴، ۳/۴، ۴/۴، ۶/۸) و ثبت تکرار و خودارزیابی",
                icon = Icons.Rounded.GraphicEq,
                testTag = "dashboard_open_practice",
                isPlaceholder = false,
                accentColor = SanturColors.StudioDeepTeal,
                onClick = onOpenPractice
            )
        }

        item {
            QuickActionTile(
                title = "چیدمان و مشخصات ساز سنتور",
                subtitle = "مشاهده داده‌محور خرک‌ها، دسته‌سیم‌ها و پروفایل ساز",
                iconPainter = painterResource(id = R.drawable.ic_santur_nav),
                testTag = "dashboard_open_santur_layout",
                onClick = onOpenSanturLayout
            )
        }

        item {
            QuickActionTile(
                title = "تنظیم و کالیبراسیون میکروفون",
                subtitle = "دریافت زنده میکروفون و عیب‌یابی سطح سیگنال، نویز محیط و کلیپینگ",
                icon = Icons.Rounded.Mic,
                testTag = "dashboard_open_mic_setup",
                isPlaceholder = false,
                accentColor = SanturColors.BurnishedGold,
                onClick = onOpenMicSetup
            )
        }

        item {
            QuickActionTile(
                title = "پایه کوک‌سنجی و پروفایل هدف ساز",
                subtitle = "ساختار ۳ گروه سیمی سنتور، اندازه‌گیری زنده هرتز و موتور ارزیابی با گیت اعتبارسنجی",
                icon = Icons.Rounded.Tune,
                testTag = "dashboard_open_tuning_foundation",
                isPlaceholder = false,
                accentColor = SanturColors.StudioDeepTeal,
                onClick = onOpenTuningFoundation
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProgress,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_progress_btn")
                ) { Text("گزارش پیشرفت") }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_settings_btn")
                ) { Text("تنظیمات و نمایه‌ها") }
            }
        }
    }
}

@Composable
private fun DashboardOverallProgressCard(
    chapterTitleFa: String,
    completedLessonsCount: Int,
    totalLessonsCount: Int,
    completedChaptersCount: Int = 0,
    totalChaptersCount: Int = 0,
    totalRepetitionsCount: Int = 0,
    progressFraction: Float,
    progressPercent: Int,
    onOpenLearningPath: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_overall_progress_card")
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
                    text = "پیشرفت کلی • $chapterTitleFa",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${PersianDigits.format(progressPercent)}٪",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("dashboard_progress_percent_text")
                )
            }
            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics {
                        contentDescription = "پیشرفت کلی ${PersianDigits.format(progressPercent)} درصد، ${PersianDigits.format(completedLessonsCount)} از ${PersianDigits.format(totalLessonsCount)} درس تکمیل شده"
                    }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${PersianDigits.format(completedLessonsCount)} از ${PersianDigits.format(totalLessonsCount)} درس تکمیل شده",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("dashboard_progress_fraction_text")
                )
                Box(
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_view_path_link")
                        .clickable(onClick = onOpenLearningPath),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "مشاهده مسیر",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
            if (totalChaptersCount > 0 || totalRepetitionsCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalChaptersCount > 0) {
                        Text(
                            text = "فصل‌های کامل‌شده: ${PersianDigits.format(completedChaptersCount)} از ${PersianDigits.format(totalChaptersCount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("dashboard_completed_chapters_text")
                        )
                    }
                    Text(
                        text = "مجموع تکرار تمرین: ${PersianDigits.format(totalRepetitionsCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("dashboard_total_repetitions_text")
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingUnlockedLessonsCard(
    items: List<LearningPathItem>,
    isChild: Boolean,
    onOpenLessonOverview: (String) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_upcoming_lessons_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isChild) "درس‌های باز و آماده بعدی" else "درس‌های بازشده پیشِ رو",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            items.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("dashboard_upcoming_lesson_${item.lesson.lessonId}")
                        .clickable { onOpenLessonOverview(item.lesson.lessonId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.lesson.resolvedTitleFa(isChild),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = item.levelTitleFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentlyCompletedLessonsCard(
    items: List<LearningPathItem>,
    isChild: Boolean,
    onOpenLessonOverview: (String) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, SanturColors.SuccessJadeText.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_recently_completed_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isChild) "درس‌هایی که تازه تمام کردی" else "درس‌های تکمیل‌شده اخیر",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            items.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.SuccessJadeBg.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenLessonOverview(item.lesson.lessonId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SanturColors.SuccessJadeText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.lesson.resolvedTitleFa(isChild),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SanturColors.InkPrimary
                        )
                    }
                }
            }
        }
    }
}
