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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SanturTopBar
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.learning.LessonSessionSnapshot
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonActivityDefinition
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.progress.LearnerReflectionChoice
import com.example.santuracademy.progress.LessonExecutionState

/**
 * Screen 7 (Phase 3-A): Reusable Data-Driven Lesson Runner & Learning Activity Framework.
 *
 * Renders any JSON-defined lesson across all 5 reusable activity types:
 * READING, OBSERVATION, GUIDED_PRACTICE, REPETITION, and REFLECTION.
 * Zero hardcoded per-lesson screens, zero fabricated musical scoring.
 */
@Composable
fun LessonRunnerScreen(
    session: LessonSessionSnapshot?,
    errorMessageFa: String? = null,
    onNavigateBack: () -> Unit,
    onStartLesson: () -> Unit,
    onPauseLesson: () -> Unit,
    onResumeLesson: () -> Unit,
    onCompleteCurrentActivity: () -> Unit,
    onIncrementRepetition: () -> Unit,
    onOpenGuidedPractice: (lessonId: String, activityId: String) -> Unit,
    onSelectReflection: (ReflectionOptionType) -> Unit,
    onPreviousActivity: () -> Unit,
    onNextActivity: () -> Unit,
    onCompleteLesson: () -> Unit,
    onRestartLesson: () -> Unit,
    onContinueToNextLesson: (String) -> Unit,
    onReturnToDashboard: () -> Unit
) {
    // Automatically pause and persist lesson state when app goes to background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, session?.state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && session?.state == LessonExecutionState.IN_PROGRESS) {
                onPauseLesson()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isChild = session?.isChildTrack == true
    val lessonTitle = session?.lesson?.resolvedTitleFa(isChild) ?: "اجرای درس"

    Scaffold(
        topBar = {
            SanturTopBar(
                title = lessonTitle,
                subtitle = session?.chapterTitleFa,
                onNavigateBack = {
                    if (session?.state == LessonExecutionState.IN_PROGRESS) {
                        onPauseLesson()
                    }
                    onNavigateBack()
                },
                actions = {
                    if (session != null &&
                        (session.state == LessonExecutionState.IN_PROGRESS || session.state == LessonExecutionState.PAUSED)
                    ) {
                        IconButton(
                            onClick = {
                                if (session.state == LessonExecutionState.IN_PROGRESS) {
                                    onPauseLesson()
                                } else {
                                    onResumeLesson()
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lesson_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (session.state == LessonExecutionState.IN_PROGRESS) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = if (session.state == LessonExecutionState.IN_PROGRESS) {
                                    "توقف موقت درس"
                                } else {
                                    "ادامه درس"
                                }
                            )
                        }
                    }
                }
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
            if (session == null && !errorMessageFa.isNullOrBlank()) {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .testTag("lesson_runner_error_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "خطا در بارگذاری درس",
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
                                .testTag("lesson_runner_error_back_button")
                        ) {
                            Text("بازگشت")
                        }
                    }
                }
            } else if (session == null) {
                Text(
                    text = "در حال بارگذاری درس...",
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(session.lesson.lessonId, session.currentActivityIndex, session.state) {
                    listState.scrollToItem(0)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .testTag("lesson_runner_screen"),
                    contentPadding = PaddingValues(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Lesson Execution Header & Progress Strip
                    item {
                        LessonProgressHeaderCard(session = session)
                    }

                    // Paused State Banner
                    if (session.state == LessonExecutionState.PAUSED) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = SanturColors.PlaceholderAmberBg,
                                border = BorderStroke(1.dp, SanturColors.PlaceholderAmberBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lesson_paused_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "درس به صورت موقت متوقف شده است",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = SanturColors.PlaceholderAmberText,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "جایگاه فعلی شما ذخیره شده است و هر زمان می‌توانید ادامه دهید.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SanturColors.PlaceholderAmberText
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = onResumeLesson,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("lesson_resume_banner_button")
                                    ) {
                                        Text("ادامه")
                                    }
                                }
                            }
                        }
                    }

                    // Validation/Transition Error Feedback if any
                    if (!session.lastTransitionErrorFa.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = session.lastTransitionErrorFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    // Main Content: Completion Card OR Active Activity Card
                    if (session.state == LessonExecutionState.COMPLETED) {
                        item {
                            LessonCompletedCard(session = session)
                        }
                        if (session.nextLessonId != null) {
                            item {
                                Button(
                                    onClick = { onContinueToNextLesson(session.nextLessonId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("lesson_continue_next_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("ادامه به درس بعدی")
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onRestartLesson,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lesson_restart_completed_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("مرور و تکرار دوباره این درس")
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onReturnToDashboard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lesson_return_dashboard_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("بازگشت به پیشخوان")
                            }
                        }
                    } else if (session.state == LessonExecutionState.NOT_STARTED) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = session.lesson.resolvedIntroductionFa(isChild),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Button(
                                        onClick = onStartLesson,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("lesson_start_now_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("شروع درس")
                                    }
                                }
                            }
                        }
                    } else {
                        val currentActivity = session.currentActivity
                        if (currentActivity != null) {
                            item(key = currentActivity.activityId) {
                                ReusableActivityCard(
                                    activity = currentActivity,
                                    session = session,
                                    onCompleteCurrentActivity = onCompleteCurrentActivity,
                                    onIncrementRepetition = onIncrementRepetition,
                                    onOpenGuidedPractice = {
                                        onOpenGuidedPractice(session.lesson.lessonId, currentActivity.activityId)
                                    },
                                    onSelectReflection = onSelectReflection,
                                    onRestartLesson = onRestartLesson
                                )
                            }
                            item(key = "${currentActivity.activityId}_action_brief") {
                                val actionBrief = buildActivityActionBrief(
                                    activity = currentActivity,
                                    lesson = session.lesson,
                                    isChild = isChild,
                                    activityIndex = session.currentActivityIndex
                                )
                                LessonActivityActionBriefPanel(
                                    brief = actionBrief,
                                    isChild = isChild
                                )
                            }
                        }

                        // Section Navigation & Complete Lesson Controls
                        item {
                            LessonNavigationFooter(
                                session = session,
                                onPreviousActivity = onPreviousActivity,
                                onNextActivity = onNextActivity,
                                onCompleteLesson = onCompleteLesson
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonProgressHeaderCard(session: LessonSessionSnapshot) {
    val total = session.activities.size.coerceAtLeast(1)
    val stepNumber = (session.currentActivityIndex + 1).coerceIn(1, total)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "بخش ${PersianDigits.format(stepNumber)} از ${PersianDigits.format(total)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("lesson_step_indicator")
                )
                StatusChip(
                    text = when (session.state) {
                        LessonExecutionState.NOT_STARTED -> "شروع‌نشده"
                        LessonExecutionState.IN_PROGRESS -> "در حال یادگیری"
                        LessonExecutionState.PAUSED -> "متوقف‌شده"
                        LessonExecutionState.COMPLETED -> "تکمیل‌شده"
                    },
                    containerColor = when (session.state) {
                        LessonExecutionState.COMPLETED -> SanturColors.SuccessJadeBg
                        LessonExecutionState.PAUSED -> SanturColors.PlaceholderAmberBg
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = when (session.state) {
                        LessonExecutionState.COMPLETED -> SanturColors.SuccessJadeText
                        LessonExecutionState.PAUSED -> SanturColors.PlaceholderAmberText
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }

            LinearProgressIndicator(
                progress = { session.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics {
                        contentDescription = "پیشرفت درس: ${PersianDigits.format(session.completedActivityIds.size)} از ${PersianDigits.format(total)} فعالیت تکمیل شده"
                    }
            )

            Text(
                text = "${PersianDigits.format(session.completedActivityIds.size)} از ${PersianDigits.format(total)} فعالیت تکمیل شده",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReusableActivityCard(
    activity: LessonActivityDefinition,
    session: LessonSessionSnapshot,
    onCompleteCurrentActivity: () -> Unit,
    onIncrementRepetition: () -> Unit,
    onOpenGuidedPractice: () -> Unit,
    onSelectReflection: (ReflectionOptionType) -> Unit,
    onRestartLesson: () -> Unit
) {
    val isChild = session.isChildTrack
    val isCompleted = session.isCurrentActivityCompleted

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isCompleted) {
                SanturColors.SuccessJadeText.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_card_${activity.type.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = activityIcon(activity.type),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = activityTypeLabelFa(activity.type),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (isCompleted) {
                    StatusChip(
                        text = "انجام شد",
                        containerColor = SanturColors.SuccessJadeBg,
                        contentColor = SanturColors.SuccessJadeText,
                        icon = Icons.Rounded.CheckCircle
                    )
                }
            }

            Text(
                text = activity.resolvedTitleFa(isChild),
                style = MaterialTheme.typography.headlineSmall
            )

            Text(
                text = activity.resolvedInstructionFa(isChild),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val bodyText = activity.resolvedBodyFa(isChild)
            if (bodyText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            when (activity.type) {
                LearningActivityType.READING -> {
                    Button(
                        onClick = onCompleteCurrentActivity,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("activity_complete_reading_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isCompleted) "مطالعه ثبت شد" else "مطالعه این بخش را کامل کردم")
                    }
                }

                LearningActivityType.OBSERVATION -> {
                    val prompt = activity.resolvedObservationPromptFa(isChild)
                    if (!prompt.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    Button(
                        onClick = onCompleteCurrentActivity,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("activity_complete_observation_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Visibility, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isCompleted) "مشاهده ثبت شد" else "مشاهده را انجام دادم")
                    }
                }

                LearningActivityType.GUIDED_PRACTICE -> {
                    if (activity.targetStringGroupIds.isNotEmpty()) {
                        Text(
                            text = "جایگاه‌های پیشنهادی روی نمای افقی: ${formatTargetStringGroupsFa(activity.targetStringGroupIds, isChild)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "تکرارهای ثبت‌شده: ${PersianDigits.format(session.completedRepetitions)} از هدف ${PersianDigits.format(activity.targetRepetitions)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenGuidedPractice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("activity_open_guided_practice_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.GraphicEq, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ورود به صفحه تمرین هدایت‌شده سنتور")
                    }
                    OutlinedButton(
                        onClick = onCompleteCurrentActivity,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("activity_complete_guided_practice_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            if (isCompleted) {
                                "تمرین این بخش ثبت شد"
                            } else {
                                "روی ساز خود تمرین کردم و آماده ادامه‌ام"
                            }
                        )
                    }
                }

                LearningActivityType.REPETITION -> {
                    val target = activity.targetRepetitions.coerceAtLeast(1)
                    val progress = (session.completedRepetitions.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activity.targetStringGroupIds.isNotEmpty()) {
                            Text(
                                text = "جایگاه‌های تمرینی روی سنتور: ${formatTargetStringGroupsFa(activity.targetStringGroupIds, isChild)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "تکرارهای انجام‌شده",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${PersianDigits.format(session.completedRepetitions)} از ${PersianDigits.format(target)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("activity_repetition_counter_text")
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Button(
                            onClick = onIncrementRepetition,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("activity_increment_repetition_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ثبت ۱ تکرار")
                        }
                        OutlinedButton(
                            onClick = onOpenGuidedPractice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("activity_open_metronome_practice_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(imageVector = Icons.Rounded.GraphicEq, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (isChild) {
                                    "تمرین با نقشه سنتور و مترونوم آرام"
                                } else {
                                    "تمرین در اتاق سنتور با مترونوم آفلاین"
                                }
                            )
                        }
                    }
                }

                LearningActivityType.REFLECTION -> {
                    val options = activity.reflectionOptions.ifEmpty {
                        com.example.santuracademy.lesson.content.LessonDefinition.defaultReflectionOptions()
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        options.forEach { option ->
                            val mappedChoice = when (option.optionType) {
                                ReflectionOptionType.UNDERSTOOD -> LearnerReflectionChoice.UNDERSTOOD
                                ReflectionOptionType.NEED_MORE_PRACTICE -> LearnerReflectionChoice.NEED_MORE_PRACTICE
                                ReflectionOptionType.REPEAT_LESSON -> LearnerReflectionChoice.REPEAT_LESSON
                            }
                            val selected = session.reflectionChoice == mappedChoice
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reflection_option_${option.optionType.name}")
                                    .clickable { onSelectReflection(option.optionType) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = option.resolvedLabelFa(isChild),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    val guidance = option.resolvedGuidanceFa(isChild)
                                    if (selected && guidance.isNotBlank()) {
                                        Text(
                                            text = guidance,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        if (session.reflectionChoice == LearnerReflectionChoice.REPEAT_LESSON) {
                            OutlinedButton(
                                onClick = onRestartLesson,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("lesson_repeat_from_start_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("شروع مجدد درس از بخش اول")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonNavigationFooter(
    session: LessonSessionSnapshot,
    onPreviousActivity: () -> Unit,
    onNextActivity: () -> Unit,
    onCompleteLesson: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPreviousActivity,
                enabled = session.canMovePrevious,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("lesson_prev_activity_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("بخش قبلی")
            }

            if (session.canMoveNext) {
                Button(
                    onClick = onNextActivity,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("lesson_next_activity_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("بخش بعدی")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                }
            } else {
                Button(
                    onClick = onCompleteLesson,
                    enabled = session.canCompleteLesson,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("lesson_complete_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تکمیل درس")
                }
            }
        }

        if (!session.canMoveNext && !session.canCompleteLesson) {
            Text(
                text = "برای تکمیل درس، ابتدا تمام بخش‌های الزامی و بازخورد یادگیری را تکمیل کنید.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LessonCompletedCard(
    session: LessonSessionSnapshot
) {
    val isChild = session.isChildTrack
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = SanturColors.SuccessJadeBg),
        border = BorderStroke(1.5.dp, SanturColors.SuccessJadeText.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_completed_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SanturColors.SuccessJadeText,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = if (isChild) "آفرین! درس تمام شد" else "درس با موفقیت تکمیل شد",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SanturColors.SuccessJadeText
                )
            }

            Text(
                text = session.lesson.feedbackMessages.resolvedOnCompleteFa(isChild),
                style = MaterialTheme.typography.bodyLarge,
                color = SanturColors.InkPrimary
            )

            Text(
                text = if (session.nextLessonId != null) {
                    if (isChild) {
                        "گام بعدی مسیر برایت باز شد؛ هر وقت آماده‌ای دکمه «ادامه به درس بعدی» را بزن!"
                    } else {
                        "درس بعدی در مسیر یادگیری شما باز شد و از همین‌جا قابل ادامه است."
                    }
                } else {
                    if (isChild) {
                        "تمام ۱۰ فصل سفر مقدماتی سنتور را به پایان رساندی؛ می‌توانی هر درس را دوباره مرور یا تمرین کنی!"
                    } else {
                        "همه ۲۹ درس دوره ۱۰ فصلی تکمیل شد؛ برای تثبیت می‌توانید دروس یا اتاق تمرین را مرور کنید."
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.SuccessJadeText
            )

            Text(
                text = "پیشرفت شما در حافظه محلی ثبت شد (بدون امتیازدهی صوتی ساختگی).",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.InkMuted
            )
        }
    }
}

private fun activityIcon(type: LearningActivityType): ImageVector = when (type) {
    LearningActivityType.READING -> Icons.AutoMirrored.Rounded.MenuBook
    LearningActivityType.OBSERVATION -> Icons.Rounded.Visibility
    LearningActivityType.GUIDED_PRACTICE -> Icons.Rounded.GraphicEq
    LearningActivityType.REPETITION -> Icons.Rounded.Repeat
    LearningActivityType.REFLECTION -> Icons.Rounded.Psychology
}

private fun activityTypeLabelFa(type: LearningActivityType): String = when (type) {
    LearningActivityType.READING -> "بخش مطالعه"
    LearningActivityType.OBSERVATION -> "بخش مشاهده"
    LearningActivityType.GUIDED_PRACTICE -> "تمرین هدایت‌شده"
    LearningActivityType.REPETITION -> "بخش تکرار"
    LearningActivityType.REFLECTION -> "بازخورد یادگیری"
}
