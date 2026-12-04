package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.practice.AdaptiveRecommendationAction
import com.example.santuracademy.practice.PracticeFeedbackMessage
import com.example.santuracademy.practice.PracticeFeedbackSeverity
import com.example.santuracademy.practice.PracticeGoal
import com.example.santuracademy.practice.PracticeSessionSummary
import com.example.santuracademy.practice.PracticeSessionUiState
import com.example.santuracademy.practice.PracticeTimelineEventCategory

/**
 * Phase 3-F Studio UI Components for the Practice Feedback & Adaptive Exercise Loop:
 * 1. [PracticeGoalCard]: Displays active practice goal, separate User-Confirmed vs Experimental
 *    Audio Event counters, and optional standalone goal preset chips.
 * 2. [PracticeFeedbackBannerCard]: Shows prioritized, strictly verifiable feedback messages
 *    with transparent source tags (User-Confirmed / Measured Signal / Experimental Estimate).
 * 3. [PracticeTimelineCard]: Collapsible lightweight timeline of relative session events
 *    with distinct visual category badges.
 * 4. [PracticeCompletionSummaryCard]: Complete truthful completion summary + conservative
 *    adaptive recommendation card where the learner always stays in control.
 */

@Composable
fun PracticeGoalCard(
    practiceState: PracticeSessionUiState,
    standalonePresets: List<PracticeGoal>,
    isChild: Boolean,
    onSelectGoal: (PracticeGoal) -> Unit,
    modifier: Modifier = Modifier
) {
    val goal = practiceState.activeGoal
    val goalReached = practiceState.isGoalReached

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(
            width = if (goalReached) 1.5.dp else 1.dp,
            color = if (goalReached) SanturColors.StudioBrightTeal else SanturColors.StudioDeepBlue.copy(alpha = 0.8f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_goal_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = if (goalReached) SanturColors.StudioBrightTeal else SanturColors.StudioAccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = goal.resolvedTitleFa(isChild),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SanturColors.StudioTextPrimary,
                        maxLines = 2,
                        modifier = Modifier.testTag("practice_goal_title")
                    )
                }
                StatusChip(
                    text = if (goalReached) "هدف تکمیل شد" else "هدف فعال",
                    containerColor = if (goalReached) SanturColors.StudioDeepTeal else SanturColors.StudioSurfaceElevated,
                    contentColor = if (goalReached) SanturColors.StudioTextPrimary else SanturColors.StudioAccentBlue,
                    modifier = Modifier.testTag("practice_goal_status_chip")
                )
            }

            // Strictly separated counters: Learner-Confirmed Repetitions vs Experimental Audio Events
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioDeepTeal.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("practice_goal_confirmed_reps_badge")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = "تکرار تأییدشده (اصلی)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "${PersianDigits.format(practiceState.completedRepetitions)} از ${PersianDigits.format(practiceState.targetRepetitions)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SanturColors.StudioBrightTeal
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("practice_goal_experimental_events_badge")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = "رویداد صوتی آزمایشی",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "${PersianDigits.format(practiceState.audioSummary.experimentalCandidateEventCount)} (تخمینی)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SanturColors.StudioAccentBlue
                        )
                    }
                }
            }

            // Criteria transparency row
            val criteriaParts = buildList {
                goal.criteria.targetRepetitions?.let {
                    add("${PersianDigits.format(it)} تکرار تأییدشده")
                }
                goal.criteria.targetDurationSeconds?.let {
                    add("مدت ${formatRelativeDurationFa(it * 1000L)}")
                }
                if (goal.criteria.requireMetronomeUsed) {
                    add("همراه با مترونوم")
                }
                if (practiceState.retryCount > 0) {
                    add("تلاش مجدد: ${PersianDigits.format(practiceState.retryCount)}")
                }
            }
            if (criteriaParts.isNotEmpty()) {
                Text(
                    text = "معیار هدف: ${criteriaParts.joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioTextMuted
                )
            }

            // Standalone Goal Preset Selector (only when practicing standalone)
            if (practiceState.linkedLessonId == null && standalonePresets.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_goal_presets_row")
                ) {
                    items(standalonePresets, key = { it.goalId }) { preset ->
                        val isSelected = preset.goalType == goal.goalType
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) SanturColors.StudioDeepTeal else SanturColors.StudioSurfaceElevated,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
                            ),
                            modifier = Modifier
                                .widthIn(min = 48.dp)
                                .heightIn(min = 48.dp)
                                .testTag("practice_goal_preset_${preset.goalType.name}")
                                .clickable { onSelectGoal(preset) }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.goalType.labelFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = SanturColors.StudioTextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticeFeedbackBannerCard(
    messages: List<PracticeFeedbackMessage>,
    isChild: Boolean,
    modifier: Modifier = Modifier
) {
    if (messages.isEmpty()) return

    // Prioritize warnings, positive milestones, then info (cap to 3 concise rows)
    val prioritized = messages
        .sortedBy { msg ->
            when (msg.severity) {
                PracticeFeedbackSeverity.WARNING -> 0
                PracticeFeedbackSeverity.POSITIVE -> 1
                PracticeFeedbackSeverity.INFO -> 2
            }
        }
        .take(3)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_feedback_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isChild) "بازخورد زنده تمرین تو" else "بازخورد صادقانه و زنده تمرین",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = SanturColors.StudioTextPrimary
            )

            prioritized.forEach { msg ->
                val bgColor = when (msg.severity) {
                    PracticeFeedbackSeverity.WARNING -> SanturColors.StudioWarningSurface
                    PracticeFeedbackSeverity.POSITIVE -> SanturColors.StudioDeepTeal.copy(alpha = 0.45f)
                    PracticeFeedbackSeverity.INFO -> SanturColors.StudioSurfaceElevated
                }
                val accentColor = when (msg.severity) {
                    PracticeFeedbackSeverity.WARNING -> SanturColors.StudioAmberWarning
                    PracticeFeedbackSeverity.POSITIVE -> SanturColors.StudioBrightTeal
                    PracticeFeedbackSeverity.INFO -> SanturColors.StudioAccentBlue
                }
                val icon = when (msg.severity) {
                    PracticeFeedbackSeverity.WARNING -> Icons.Rounded.WarningAmber
                    PracticeFeedbackSeverity.POSITIVE -> Icons.Rounded.CheckCircle
                    PracticeFeedbackSeverity.INFO -> Icons.Rounded.Info
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_feedback_item_${msg.code.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = msg.messageFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioTextPrimary
                            )
                            Text(
                                text = "منبع: ${msg.source.labelFa}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticeTimelineCard(
    practiceState: PracticeSessionUiState,
    isChild: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val events = practiceState.timelineEvents
    val visibleEvents = events.takeLast(10)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_timeline_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("practice_timeline_toggle"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = SanturColors.StudioTextPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = SanturColors.StudioAccentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isChild) {
                        "کارهای انجام‌شده در این تمرین (${PersianDigits.format(events.size)})"
                    } else {
                        "خط زمانی رویدادهای نشست (${PersianDigits.format(events.size)})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "بستن خط زمانی" else "باز کردن خط زمانی",
                    modifier = Modifier.size(18.dp)
                )
            }

            if (expanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_timeline_list")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (visibleEvents.isEmpty()) {
                            Text(
                                text = "هنوز رویدادی ثبت نشده است؛ با شروع تمرین یا ثبت تکرار، خط زمانی به‌روز می‌شود.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioTextMuted
                            )
                        } else {
                            if (events.size > visibleEvents.size) {
                                Text(
                                    text = "نمایش ${PersianDigits.format(visibleEvents.size)} رویداد اخیر از ${PersianDigits.format(events.size)} رویداد:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioTextMuted
                                )
                            }
                            visibleEvents.forEach { event ->
                                val dotColor = when (event.category) {
                                    PracticeTimelineEventCategory.USER_CONFIRMED -> SanturColors.StudioBrightTeal
                                    PracticeTimelineEventCategory.MEASURED_AUDIO -> SanturColors.StudioAccentBlue
                                    PracticeTimelineEventCategory.ESTIMATED_AUDIO -> SanturColors.StudioAmberWarning
                                    PracticeTimelineEventCategory.METRONOME -> Color(0xFF9CDAD4)
                                    PracticeTimelineEventCategory.SESSION_LIFECYCLE -> SanturColors.StudioTextMuted
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("practice_timeline_event_${event.type.name}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = formatRelativeDurationFa(event.relativeTimestampMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SanturColors.StudioTextMuted
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = event.labelFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SanturColors.StudioTextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = event.category.labelFa,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dotColor
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "رویدادهای «تخمین آزمایشی» صرفاً تغییرات گذرای سیگنال هستند و هرگز معادل ضربه سنتور یا تکرار تأییدشده نیستند.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticeCompletionSummaryCard(
    summary: PracticeSessionSummary,
    isChild: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.5.dp, SanturColors.StudioBrightTeal.copy(alpha = 0.8f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_completion_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isChild) "خلاصه تمرین انجام‌شده" else "خلاصه صادقانه نشست تمرین",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SanturColors.StudioBrightTeal
                )
                StatusChip(
                    text = if (summary.goalReached) "هدف تکمیل شد" else "ثبت شد",
                    containerColor = if (summary.goalReached) SanturColors.StudioDeepTeal else SanturColors.StudioDeepBlue,
                    contentColor = SanturColors.StudioTextPrimary
                )
            }

            // Strictly separated factual rows
            SummaryFactRow(
                label = "تکرارهای تأییدشده هنرجو",
                value = "${PersianDigits.format(summary.confirmedRepetitions)} از ${PersianDigits.format(summary.targetRepetitions)}",
                valueTag = "practice_summary_confirmed_reps"
            )
            SummaryFactRow(
                label = "رویداد صوتی آزمایشی (تخمینی)",
                value = PersianDigits.format(summary.experimentalAudioEventCount),
                valueTag = "practice_summary_experimental_events"
            )
            SummaryFactRow(
                label = "مدت نشست",
                value = formatRelativeDurationFa(summary.durationSeconds * 1000L)
            )
            SummaryFactRow(
                label = "مترونوم",
                value = if (summary.metronomeUsed && summary.metronomeBpm != null && summary.metronomeMeter != null) {
                    "${summary.metronomeMeter.displayFa} • ${PersianDigits.format(summary.metronomeBpm)} ضرب"
                } else {
                    "استفاده نشد"
                }
            )
            SummaryFactRow(
                label = "خودارزیابی",
                value = summary.selfAssessment?.resolvedLabelFa(isChild) ?: "انتخاب نشده"
            )
            Text(
                text = "مشاهده صوتی: ${summary.audioSummary.buildConciseObservationFa()}",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "بدون نمره یا درصد دقت موسیقی ساختگی؛ فقط داده‌های واقعی ثبت‌شده.",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioAccentBlue
            )
        }
    }
}

@Composable
fun PracticeAdaptiveRecommendationCard(
    summary: PracticeSessionSummary,
    nextUnlockedLessonId: String?,
    onApplyRecommendation: (AdaptiveRecommendationAction) -> Unit,
    onRetryPractice: () -> Unit,
    onOpenNextUnlockedLesson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceElevated,
        border = BorderStroke(1.dp, SanturColors.StudioDeepTeal),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_recommendation_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = SanturColors.StudioBrightTeal,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "پیشنهاد گام بعدی (انتخاب با شماست): ${summary.recommendation.titleFa}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SanturColors.StudioTextPrimary,
                    modifier = Modifier.testTag("practice_recommendation_title")
                )
            }
            Text(
                text = summary.recommendation.explanationFa,
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )

            if (summary.recommendation.action == AdaptiveRecommendationAction.CONTINUE_NEXT_LESSON &&
                nextUnlockedLessonId != null
            ) {
                Button(
                    onClick = { onOpenNextUnlockedLesson(nextUnlockedLessonId) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("practice_next_lesson_button")
                ) {
                    Text("ادامه به درس بعدی بازشده")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Button(
                    onClick = { onApplyRecommendation(summary.recommendation.action) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("practice_recommendation_apply_button")
                ) {
                    Text(summary.recommendation.action.buttonLabelFa)
                }

                if (nextUnlockedLessonId != null) {
                    OutlinedButton(
                        onClick = { onOpenNextUnlockedLesson(nextUnlockedLessonId) },
                        border = BorderStroke(1.dp, SanturColors.StudioAccentBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = SanturColors.StudioAccentBlue
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("practice_next_lesson_button")
                    ) {
                        Text("رفتن به درس بعدی بازشده")
                    }
                }
            }

            OutlinedButton(
                onClick = onRetryPractice,
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = SanturColors.StudioTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("practice_summary_retry_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("تلاش مجدد روی همین تمرین")
            }
        }
    }
}

@Composable
private fun SummaryFactRow(
    label: String,
    value: String,
    valueTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SanturColors.StudioTextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SanturColors.StudioTextPrimary,
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
        )
    }
}

private fun formatRelativeDurationFa(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val formatted = "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    return PersianDigits.format(formatted)
}
