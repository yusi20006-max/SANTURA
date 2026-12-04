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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.santuracademy.designsystem.MetricStatCard
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.QuickActionTile
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SectionHeader
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.progress.LearnerMilestone
import com.example.santuracademy.progress.LearningHistoryEntry
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.PracticeSessionRecord
import com.example.santuracademy.progress.ProgressSummary

/**
 * Screen 11: Progress Screen (پیشرفت یادگیری)
 * Backed by local Room storage and completely independent of the instrument model.
 */
@Composable
fun ProgressScreen(
    learner: LearnerProfile,
    summary: ProgressSummary?,
    completions: List<LessonCompletionRecord>,
    sessions: List<PracticeSessionRecord>,
    milestones: List<LearnerMilestone>,
    history: List<LearningHistoryEntry>,
    lessonTitlesById: Map<String, String> = emptyMap()
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .testTag("progress_screen_list"),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "پیشرفت یادگیری ${learner.displayName}",
                    subtitle = "ذخیره‌سازی محلی Room (مستقل از مدل ساز و تعداد خرک‌ها)"
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        label = "درس‌های تکمیل‌شده",
                        value = PersianDigits.format(summary?.completedLessonsCount ?: 0),
                        icon = Icons.Rounded.AutoStories,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        label = "نشست‌های تمرین",
                        value = PersianDigits.format(summary?.practiceSessionsCount ?: 0),
                        icon = Icons.Rounded.GraphicEq,
                        accentColor = SanturColors.WalnutAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        label = "تکرارهای ثبت‌شده",
                        value = PersianDigits.format(summary?.totalRepetitionsCount ?: 0),
                        icon = Icons.Rounded.EmojiEvents,
                        accentColor = SanturColors.BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                SectionHeader(title = "نقاط عطف و دستاوردها")
            }

            if (milestones.isEmpty()) {
                item {
                    EmptySectionCard("هنوز نقطه عطفی ثبت نشده است.")
                }
            } else {
                items(milestones, key = { it.milestoneId }) { milestone ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = SanturColors.BurnishedGold
                            )
                            Column {
                                Text(
                                    text = milestone.titleFa,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = milestone.descriptionFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "درس‌های ثبت‌شده (${PersianDigits.format(completions.size)})")
            }

            if (completions.isEmpty()) {
                item {
                    EmptySectionCard("هنوز درسی تکمیل نشده است. از بخش مسیر یادگیری نخستین درس خود را آغاز کنید.")
                }
            } else {
                items(completions, key = { it.recordId }) { record ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SanturColors.SuccessJadeText
                            )
                            Column {
                                Text(
                                    text = lessonTitlesById[record.lessonId] ?: record.lessonId,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = record.notesFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "تاریخچه یادگیری و نشست‌ها (${PersianDigits.format(history.size + sessions.size)})")
            }

            if (history.isEmpty()) {
                item {
                    EmptySectionCard("تاریخچه‌ای ثبت نشده است.")
                }
            } else {
                items(history.take(12), key = { it.entryId }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = entry.titleFa,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = entry.detailFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun EmptySectionCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

/**
 * Screen 13: Settings Screen (تنظیمات)
 * Multi-learner profile switcher, independent Child/Adult preference controls,
 * instrument profile selector, and shortcuts to Phase 1 placeholders.
 */
@Composable
fun SettingsScreen(
    activeLearner: LearnerProfile,
    allLearners: List<LearnerProfile>,
    availableInstruments: List<InstrumentProfile>,
    onSwitchLearner: (String) -> Unit,
    onAddNewLearner: () -> Unit,
    onUpdatePreferences: (LearningPreferences) -> Unit,
    onUpdateInstrument: (String) -> Unit,
    onDeleteLearner: (String) -> Unit,
    onOpenMicSetup: () -> Unit,
    onOpenParentDashboard: () -> Unit,
    onOpenInstrumentProfiles: () -> Unit = {}
) {
    val prefs = activeLearner.preferences

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .testTag("settings_screen_list"),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = "نمایه‌های هنرجو روی این دستگاه (${PersianDigits.format(allLearners.size)})",
                    subtitle = "هر هنرجو تنظیمات، مسیر یادگیری و پیشرفت کاملاً مستقل دارد."
                )
            }

            items(allLearners, key = { it.learnerId }) { learner ->
                val isCurrent = learner.learnerId == activeLearner.learnerId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_learner_row_${learner.learnerId}")
                        .clickable { onSwitchLearner(learner.learnerId) },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        width = if (isCurrent) 2.dp else 1.dp,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (learner.track == LearnerTrack.CHILD) {
                                Icons.Rounded.ChildCare
                            } else {
                                Icons.Rounded.School
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = learner.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${if (learner.track == LearnerTrack.CHILD) "مسیر کودک" else "مسیر بزرگسال"} • هدف ${PersianDigits.format(learner.preferences.dailyGoalMinutes)} دقیقه",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isCurrent) {
                            StatusChip(
                                text = "فعال",
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        } else if (allLearners.size > 1) {
                            IconButton(
                                onClick = { onDeleteLearner(learner.learnerId) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف نمایه ${learner.displayName}"
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onAddNewLearner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_add_learner_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.PersonAdd, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("افزودن نمایه هنرجوی جدید")
                }
            }

            item {
                SectionHeader(
                    title = "تنظیمات مستقل مسیر «${activeLearner.displayName}»",
                    subtitle = "تغییرات فقط روی همین هنرجو اعمال می‌شود."
                )
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "هدف روزانه: ${PersianDigits.format(prefs.dailyGoalMinutes)} دقیقه",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onUpdatePreferences(
                                            prefs.copy(dailyGoalMinutes = (prefs.dailyGoalMinutes - 5).coerceAtLeast(5))
                                        )
                                    }
                                ) { Text("−") }
                                OutlinedButton(
                                    onClick = {
                                        onUpdatePreferences(
                                            prefs.copy(dailyGoalMinutes = (prefs.dailyGoalMinutes + 5).coerceAtMost(90))
                                        )
                                    }
                                ) { Text("+") }
                            }
                        }

                        PreferenceSwitchRow(
                            title = "زبان ساده در راهنمای درس",
                            subtitle = "نمایش توضیحات کوتاه‌تر و ساده‌تر",
                            checked = prefs.simplifiedLanguageEnabled,
                            onCheckedChange = { onUpdatePreferences(prefs.copy(simplifiedLanguageEnabled = it)) }
                        )
                        PreferenceSwitchRow(
                            title = "نمایش جزئیات فنی و معماری ساز",
                            subtitle = "نمایش نسخه اسکیما، کد مدل و وضعیت اعتبارسنجی",
                            checked = prefs.showTechnicalMetadata,
                            onCheckedChange = { onUpdatePreferences(prefs.copy(showTechnicalMetadata = it)) }
                        )
                        if (activeLearner.track == LearnerTrack.CHILD) {
                            PreferenceSwitchRow(
                                title = "میانبر داشبورد والدین در پیشخوان",
                                subtitle = "نمایش دسترسی سریع بخش والدین",
                                checked = prefs.parentSummaryShortcutEnabled,
                                onCheckedChange = {
                                    onUpdatePreferences(prefs.copy(parentSummaryShortcutEnabled = it))
                                }
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "پروفایل ساز فعال")
            }

            items(availableInstruments, key = { it.profileId }) { instrument ->
                val isSelected = instrument.profileId == activeLearner.selectedInstrumentProfileId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_instrument_picker_row_${instrument.profileId}")
                        .clickable { onUpdateInstrument(instrument.profileId) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = instrument.identity.persianName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${PersianDigits.format(instrument.model.kharakCount)} خرک • نسخه ${instrument.profileVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            StatusChip(
                                text = "انتخاب‌شده",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "ابزارهای صوتی و بخش‌های پیش‌نمایش")
            }

            item {
                QuickActionTile(
                    title = "مدیریت پروفایل‌های ساز و اعتبارسنجی",
                    subtitle = "ساخت پروفایل شخصی، بررسی وضعیت اعتبارسنجی متخصص و مشاهده نگاشت",
                    icon = Icons.Rounded.VerifiedUser,
                    testTag = "settings_open_instrument_profiles",
                    isPlaceholder = false,
                    onClick = onOpenInstrumentProfiles
                )
            }

            item {
                QuickActionTile(
                    title = "تنظیم و کالیبراسیون میکروفون",
                    subtitle = "بررسی مجوز، دریافت زنده صدا و عیب‌یابی سطح سیگنال (dBFS)",
                    icon = Icons.Rounded.Mic,
                    testTag = "settings_open_mic_setup",
                    isPlaceholder = false,
                    onClick = onOpenMicSetup
                )
            }

            item {
                QuickActionTile(
                    title = "داشبورد والدین",
                    subtitle = "مشاهده خلاصه نمایه‌های کودک و قابلیت‌های آینده",
                    icon = Icons.Rounded.SupervisorAccount,
                    testTag = "settings_open_parent_dashboard",
                    isPlaceholder = true,
                    onClick = onOpenParentDashboard
                )
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "درباره نسخه — ${stringResource(id = R.string.app_name)} (SANTURA Academy)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${stringResource(id = R.string.app_tagline)} — معماری مستقل و آفلاین همراه با تنظیم و عیب‌یابی محلی میکروفون. تشخیص نت، جدول کوک تأییدشده کارشناسی و ارزیابی خودکار اجرا هنوز پیاده‌سازی نشده‌اند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
