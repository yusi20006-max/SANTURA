package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.lesson.content.LessonActivityDefinition
import com.example.santuracademy.lesson.content.LearningActivityType
import com.example.santuracademy.lesson.content.LessonDefinition

/**
 * Reusable 5-question actionable brief derived dynamically from any [LessonActivityDefinition]
 * and its parent [LessonDefinition]. Eliminates per-lesson boilerplate while ensuring every
 * activity clearly answers:
 * 1. What the learner is learning
 * 2. What to physically do
 * 3. Target time or repetitions
 * 4. What success looks like (honest, observable, non-acoustic)
 * 5. How to record completion
 */
data class ActivityActionBriefModel(
    val learningFocusFa: String,
    val physicalActionFa: String,
    val targetEffortFa: String,
    val successCriteriaFa: String,
    val completionMethodFa: String
)

fun formatTargetStringGroupsFa(groupIds: List<String>, isChild: Boolean): String {
    if (groupIds.isEmpty()) return ""
    return groupIds.joinToString("، ") { raw ->
        val normalized = raw.trim().uppercase()
        when {
            normalized.endsWith("_POSHT") && normalized.startsWith("L") -> {
                val idx = normalized.removePrefix("L").removeSuffix("_POSHT").toIntOrNull()
                val idxFa = idx?.let { PersianDigits.format(it) } ?: raw
                if (isChild) "پشت‌خرک $idxFa" else "پشت‌خرک $idxFa چپ ($raw)"
            }
            normalized.startsWith("R") -> {
                val idx = normalized.removePrefix("R").toIntOrNull()
                val idxFa = idx?.let { PersianDigits.format(it) } ?: raw
                if (isChild) "خرک $idxFa سمت راست (زرد)" else "خرک $idxFa راست/زرد ($raw)"
            }
            normalized.startsWith("L") -> {
                val idx = normalized.removePrefix("L").toIntOrNull()
                val idxFa = idx?.let { PersianDigits.format(it) } ?: raw
                if (isChild) "خرک $idxFa سمت چپ (سفید)" else "خرک $idxFa چپ/سفید ($raw)"
            }
            else -> raw
        }
    }
}

fun buildActivityActionBrief(
    activity: LessonActivityDefinition,
    lesson: LessonDefinition,
    isChild: Boolean,
    activityIndex: Int = 0
): ActivityActionBriefModel {
    val objectives = lesson.resolvedObjectives(isChild)
    val matchedObjective = objectives.getOrNull(activityIndex.coerceAtMost((objectives.lastIndex).coerceAtLeast(0))).orEmpty()
    val activityTitle = activity.resolvedTitleFa(isChild)
    val learningFocus = when {
        matchedObjective.isNotBlank() && activity.type != LearningActivityType.REFLECTION ->
            "$activityTitle — $matchedObjective"
        matchedObjective.isNotBlank() -> matchedObjective
        else -> activityTitle
    }

    val targetDurationFa = formatBriefDurationFa(activity.recommendedDurationSeconds)
    val repsFa = PersianDigits.format(activity.targetRepetitions.coerceAtLeast(1))
    val hasTargets = activity.targetStringGroupIds.isNotEmpty()
    val targetsLabel = formatTargetStringGroupsFa(activity.targetStringGroupIds, isChild)

    return when (activity.type) {
        LearningActivityType.READING -> ActivityActionBriefModel(
            learningFocusFa = learningFocus,
            physicalActionFa = if (isChild) {
                "متن کوتاه پایین را با آرامش بخوان و به تصویر سنتور روبه‌رویت فکر کن."
            } else {
                "نکات آموزشی این بخش را مطالعه کنید و با وضعیت نشستن یا ساختار سنتور خود تطبیق دهید."
            },
            targetEffortFa = "زمان پیشنهادی مطالعه: $targetDurationFa",
            successCriteriaFa = if (isChild) {
                "وقتی توانستی با زبان خودت توضیح دهی این بخش درباره چیست، آماده‌ای."
            } else {
                "درک شفاف مفهوم کلیدی پیش از ورود به مرحله مشاهده و اجرای عملی."
            },
            completionMethodFa = if (isChild) {
                "وقتی خواندن تمام شد، دکمه «مطالعه این بخش را کامل کردم» را بزن."
            } else {
                "پس از مطالعه، دکمه «مطالعه این بخش را کامل کردم» را بزنید."
            }
        )

        LearningActivityType.OBSERVATION -> ActivityActionBriefModel(
            learningFocusFa = learningFocus,
            physicalActionFa = if (isChild) {
                if (hasTargets) {
                    "روی سنتور یا نقشه ساز، $targetsLabel را نگاه کن و با چشم دنبال کن."
                } else {
                    "با دقت به سنتور یا دست‌هایت نگاه کن و نکات این بخش را یکی‌یکی پیدا کن."
                }
            } else {
                if (hasTargets) {
                    "جایگاه‌های هدف ($targetsLabel) را روی ساز بررسی کنید و تقارن و ترتیب آن‌ها را بسنجید."
                } else {
                    "جزئیات ساختاری یا حرکتی توصیف‌شده را به‌صورت دیداری روی ساز بررسی کنید."
                }
            },
            targetEffortFa = "زمان پیشنهادی بررسی دیداری: $targetDurationFa",
            successCriteriaFa = if (isChild) {
                "بتوانی بدون شک، جایگاه یا حرکت درست را نشان بدهی."
            } else {
                "تشخیص بی‌تردید جایگاه‌های ساختاری یا حرکتی بدون نیاز به حدس زدن."
            },
            completionMethodFa = if (isChild) {
                "بعد از دیدن و بررسی کردن، دکمه «مشاهده را انجام دادم» را بزن."
            } else {
                "پس از بررسی، دکمه «مشاهده را انجام دادم» را بزنید."
            }
        )

        LearningActivityType.GUIDED_PRACTICE -> ActivityActionBriefModel(
            learningFocusFa = learningFocus,
            physicalActionFa = if (isChild) {
                if (hasTargets) {
                    "وارد اتاق تمرین سنتور شو، $targetsLabel را روی نقشه ببین و حرکت را آرام انجام بده."
                } else {
                    "وارد اتاق تمرین سنتور شو، راحت بنشین و حرکت این بخش را آرام اجرا کن."
                }
            } else {
                if (hasTargets) {
                    "صفحه تمرین هدایت‌شده را باز کنید، روی $targetsLabel تمرکز کنید و تمرین را با تندای آرام (در صورت نیاز با مترونوم) اجرا نمایید."
                } else {
                    "صفحه تمرین هدایت‌شده را باز کنید و تمرین عملی را با تندای آرام و کنترل‌شده اجرا نمایید."
                }
            },
            targetEffortFa = "هدف پیشنهادی: $repsFa تکرار آرام • حدود $targetDurationFa",
            successCriteriaFa = if (isChild) {
                "اجرای آرام و منظم بدون عجله و بدون خستگی دست (ارزیابی خودکار صدا خاموش است)."
            } else {
                "حفظ آرامش مچ و یکنواختی حرکت در طول تکرارها؛ کنترل کیفیت بر عهده مشاهده و خودارزیابی شماست."
            },
            completionMethodFa = if (isChild) {
                "با «ورود به صفحه تمرین هدایت‌شده سنتور» تمرین را ثبت کن یا اگر روی ساز خودت زدی دکمه دوم را بزن."
            } else {
                "با «ورود به صفحه تمرین هدایت‌شده سنتور» تمرین را ثبت کنید یا در صورت تمرین مستقیم روی ساز، تکمیل آن را تأیید نمایید."
            }
        )

        LearningActivityType.REPETITION -> ActivityActionBriefModel(
            learningFocusFa = learningFocus,
            physicalActionFa = if (isChild) {
                if (hasTargets) {
                    "روی $targetsLabel حرکت را آرام و پشت‌سرهم انجام بده؛ می‌توانی از مترونوم آرام اتاق تمرین هم کمک بگیری."
                } else {
                    "حرکت این بخش را آرام و پشت‌سرهم انجام بده؛ برای منظم بودن می‌توانی از مترونوم آرام کمک بگیری."
                }
            } else {
                if (hasTargets) {
                    "الگوی این بخش را روی $targetsLabel با تندای ثابت اجرا کنید (در صورت تمایل همراه با مترونوم آفلاین) و پس از هر دور، یک تکرار ثبت نمایید."
                } else {
                    "الگوی این بخش را با تندای ثابت اجرا کنید (در صورت تمایل همراه با مترونوم آفلاین) و پس از هر دور کامل یک تکرار ثبت نمایید."
                }
            },
            targetEffortFa = "مجموع تکرار هدف در این درس: $repsFa تکرار • زمان تقریبی: $targetDurationFa",
            successCriteriaFa = if (isChild) {
                "هر تکرار شبیه تکرار قبلی و با سرعت آرام و منظم انجام شود."
            } else {
                "یکنواختی ضرب و کنترل حرکت تا رسیدن به مجموع $repsFa تکرار بدون افزایش ناخواسته سرعت."
            },
            completionMethodFa = if (isChild) {
                "پس از هر دور تمرین آرام، دکمه «ثبت ۱ تکرار» را بزن تا خط پیشرفت پر شود."
            } else {
                "پس از هر دور کامل، دکمه «ثبت ۱ تکرار» را بزنید تا مجموع تکرارهای درس به هدف برسد."
            }
        )

        LearningActivityType.REFLECTION -> ActivityActionBriefModel(
            learningFocusFa = learningFocus,
            physicalActionFa = if (isChild) {
                "یک لحظه فکر کن: امروز چقدر با این درس راحت بودی؟ گزینه‌ای را که واقعاً حس می‌کنی انتخاب کن."
            } else {
                "میزان تسلط و راحتی خود در اجرای این درس را صادقانه ارزیابی کرده و یکی از گزینه‌ها را انتخاب نمایید."
            },
            targetEffortFa = "زمان کوتاه بازبینی: $targetDurationFa",
            successCriteriaFa = if (isChild) {
                "انتخاب صادقانه؛ اگر نیاز به تمرین بیشتر داری، کاملاً اشکالی ندارد!"
            } else {
                "تصمیم‌گیری آگاهانه برای عبور به درس بعد یا مرور مجدد بر پایه تجربه عملی خودتان."
            },
            completionMethodFa = "با انتخاب یکی از سه گزینه، خودارزیابی ثبت می‌شود و می‌توانید درس را تکمیل کنید."
        )
    }
}

@Composable
fun LessonActivityActionBriefPanel(
    brief: ActivityActionBriefModel,
    isChild: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isChild) {
            SanturColors.ChildPeachTint.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isChild) {
                SanturColors.ChildApricotCoral.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("activity_action_brief")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BriefRowItem(
                icon = Icons.Rounded.AutoStories,
                labelFa = if (isChild) "چه چیزی یاد می‌گیری:" else "هدف این فعالیت:",
                valueFa = brief.learningFocusFa,
                accentColor = MaterialTheme.colorScheme.primary,
                testTag = "activity_brief_learning"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            BriefRowItem(
                icon = Icons.Rounded.PlayArrow,
                labelFa = if (isChild) "الان چه کار کنی:" else "اقدام عملی:",
                valueFa = brief.physicalActionFa,
                accentColor = SanturColors.StudioDeepTeal,
                testTag = "activity_brief_action"
            )
            BriefRowItem(
                icon = Icons.Rounded.Timer,
                labelFa = if (isChild) "مقدار تمرین:" else "زمان / تکرار هدف:",
                valueFa = brief.targetEffortFa,
                accentColor = SanturColors.BurnishedGold,
                testTag = "activity_brief_target"
            )
            BriefRowItem(
                icon = Icons.Rounded.Flag,
                labelFa = if (isChild) "نشانه کار خوب:" else "معیار انجام درست:",
                valueFa = brief.successCriteriaFa,
                accentColor = SanturColors.SuccessJadeText,
                testTag = "activity_brief_success"
            )
            BriefRowItem(
                icon = Icons.Rounded.CheckCircle,
                labelFa = "ثبت تکمیل:",
                valueFa = brief.completionMethodFa,
                accentColor = MaterialTheme.colorScheme.secondary,
                testTag = "activity_brief_completion"
            )
        }
    }
}

@Composable
private fun BriefRowItem(
    icon: ImageVector,
    labelFa: String,
    valueFa: String,
    accentColor: Color,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = labelFa,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = valueFa,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatBriefDurationFa(seconds: Int): String {
    val safe = seconds.coerceAtLeast(15)
    return if (safe >= 60) {
        val mins = safe / 60
        val rem = safe % 60
        if (rem == 0) {
            "${PersianDigits.format(mins)} دقیقه"
        } else {
            "${PersianDigits.format(mins)} دقیقه و ${PersianDigits.format(rem)} ثانیه"
        }
    } else {
        "${PersianDigits.format(safe)} ثانیه"
    }
}
