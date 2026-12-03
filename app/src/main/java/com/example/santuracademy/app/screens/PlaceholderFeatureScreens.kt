package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.PlaceholderFeatureBanner
import com.example.santuracademy.designsystem.SanturTopBar
import com.example.santuracademy.parent.ParentDashboardState
import com.example.santuracademy.practice.PracticeReadinessReport

/**
 * Screen 10: Practice Screen Placeholder (صفحه تمرین — نسخه پیش‌نمایش)
 */
@Composable
fun PracticePlaceholderScreen(
    readinessReport: PracticeReadinessReport,
    onLogPlaceholderSession: () -> Unit,
    onOpenMicSetup: () -> Unit,
    onOpenSanturLayout: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenTuningFoundation: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            SanturTopBar(
                title = "تمرین (پیش‌نمایش)",
                subtitle = "ارزیابی تعاملی اجرا در فازهای بعدی پیاده‌سازی می‌شود",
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
                    .testTag("practice_placeholder_screen"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    PlaceholderFeatureBanner(
                        titleFa = "صفحه تمرین تعاملی سنتور (ناتمام — پیش‌نمایش)",
                        descriptionFa = readinessReport.phaseNoticeFa
                    )
                }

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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "وضعیت اتصال ماژول‌ها",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "پروفایل ساز فعال: ${readinessReport.activeInstrumentNameFa ?: "نامشخص"} (${PersianDigits.format(readinessReport.activeInstrumentKharakCount ?: 0)} خرک)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = when {
                                    readinessReport.audioCapability.liveCaptureImplemented &&
                                        readinessReport.audioCapability.frequencyAnalysisImplemented &&
                                        readinessReport.audioCapability.onsetAndEventTrackingImplemented ->
                                        "موتور صدا (Audio Engine): دریافت میکروفون، عیب‌یابی سیگنال، تخمین فرکانس (هرتز) و تشخیص رویداد/ردیابی زمانی فعال است • تشخیص نت سنتور و ارزیابی اجرا: غیرفعال"
                                    readinessReport.audioCapability.liveCaptureImplemented &&
                                        readinessReport.audioCapability.frequencyAnalysisImplemented ->
                                        "موتور صدا (Audio Engine): دریافت میکروفون، عیب‌یابی سیگنال و تخمین فرکانس پایه (هرتز) فعال است • تشخیص نت سنتور و ارزیابی اجرا: غیرفعال"
                                    readinessReport.audioCapability.liveCaptureImplemented ->
                                        "موتور صدا (Audio Engine): دریافت زنده میکروفون و عیب‌یابی سیگنال فعال (فاز ۲-الف) • تشخیص فرکانس/نت: غیرفعال"
                                    else ->
                                        "موتور صدا (Audio Engine): قرارداد تعریف شده • تشخیص فرکانس: غیرفعال"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "موتور ارزیابی (Assessment Engine): قرارداد تعریف شده • نمره‌دهی عملکرد: غیرفعال",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onLogPlaceholderSession,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("practice_log_demo_session_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("ثبت یک نشست پیش‌نمایش در تاریخچه محلی (۱ دقیقه)")
                        }
                        OutlinedButton(
                            onClick = onOpenMicSetup,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("بررسی صفحه تنظیم میکروفون")
                        }
                        OutlinedButton(
                            onClick = onOpenSanturLayout,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("مشاهده چیدمان ساز سنتور")
                        }
                        OutlinedButton(
                            onClick = onOpenTuningFoundation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("practice_open_tuning_foundation_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("ورود به پایه کوک‌سنجی افقی ساز")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 12: Parent Dashboard Placeholder (داشبورد والدین — نسخه پیش‌نمایش فاز ۱)
 */
@Composable
fun ParentDashboardPlaceholderScreen(
    state: ParentDashboardState,
    onCreateChildLearner: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            SanturTopBar(
                title = "داشبورد والدین (پیش‌نمایش)",
                subtitle = "نمای محلی پیشرفت نمایه‌های کودک روی دستگاه",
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
                    .testTag("parent_dashboard_placeholder_screen"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    PlaceholderFeatureBanner(
                        titleFa = "داشبورد والدین (ناتمام — پیش‌نمایش فاز ۱)",
                        descriptionFa = state.phaseNoticeFa
                    )
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "قابلیت‌های برنامه‌ریزی‌شده برای فازهای آینده",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "• قفل امنیتی والدین (PIN)\n• گزارش هفتگی زمان تمرین و دقت اجرا\n• یادآور هوشمند زمان تمرین کودک",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (state.childSnapshots.isEmpty()) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "هنوز نمایه کودکی روی این دستگاه ساخته نشده است",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "پس از ساخت نمایه در مسیر کودک، خلاصه پیشرفت محلی آن در این بخش نمایش داده می‌شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onCreateChildLearner,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("افزودن نمایه کودک")
                                }
                            }
                        }
                    }
                } else {
                    items(state.childSnapshots, key = { it.profile.learnerId }) { snapshot ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChildCare,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = snapshot.profile.displayName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Text(
                                    text = "درس‌های مطالعه‌شده: ${PersianDigits.format(snapshot.progressSummary.completedLessonsCount)} • نشان‌ها: ${PersianDigits.format(snapshot.progressSummary.milestonesCount)} • هدف روزانه: ${PersianDigits.format(snapshot.profile.preferences.dailyGoalMinutes)} دقیقه",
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
