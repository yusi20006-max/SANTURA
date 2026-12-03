package com.example.santuracademy.app.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.audio.AudioEventEngineState
import com.example.santuracademy.audio.EventLifecycleState
import com.example.santuracademy.audio.FrequencyTrackingState
import com.example.santuracademy.audio.OnsetDetectionStatus
import com.example.santuracademy.audio.OnsetType
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Minimal Persian RTL visualization card for Phase 2-C:
 * Onset Detection, Audio Event Segmentation & Temporal Frequency Tracking.
 *
 * Strictly displays physical/temporal metrics only (lifecycle state, detected event count,
 * event start time, event duration, attack status, tracked frequency in Hz, stability,
 * and reliability). Contains ZERO musical note names, Santur string names, tuning labels,
 * Mizrab right/left labels, or performance correctness indicators.
 */
@Composable
fun AudioEventMonitorCard(
    state: AudioEventEngineState,
    modifier: Modifier = Modifier
) {
    val displayedEvent = state.displayedEvent
    val trackedHz = state.trackingSnapshot.trackedFrequencyHz
    val stabilityPercent = (state.trackingSnapshot.stabilityScore * 100f).roundToInt().coerceIn(0, 100)
    val animatedStability by animateFloatAsState(
        targetValue = if (state.isActive && trackedHz != null) state.trackingSnapshot.stabilityScore else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "temporal_stability_bar"
    )

    val telemetryGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF0A141A), // Deep black-azure
            Color(0xFF103747), // Deep azure
            SanturColors.DeepTurquoiseDark
        )
    )

    val isInvalidEvent = displayedEvent?.lifecycleState == EventLifecycleState.INVALID ||
        state.latestOnset.status == OnsetDetectionStatus.UNRELIABLE_CLIPPING

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (state.activeEvent != null) 1.5.dp else 1.dp,
            color = when {
                isInvalidEvent -> MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                state.activeEvent != null -> SanturColors.DeepTurquoise
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mic_event_monitor_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Lifecycle State Chip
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
                        imageVector = Icons.Rounded.Timeline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "تشخیص رویداد صوتی و ردیابی زمانی",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                EventLifecycleChip(
                    isActive = state.isActive,
                    lifecycleState = state.lifecycleState,
                    modifier = Modifier.testTag("mic_event_lifecycle_chip")
                )
            }

            // Primary Tracked Frequency + Event Count Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(telemetryGradient)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "فرکانس ردیابی‌شده (هرتز)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFAADAE0)
                        )
                        Text(
                            text = formatTrackedHz(trackedHz),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (trackedHz != null) Color.White else Color(0xFF9FB4BE),
                            modifier = Modifier.testTag("mic_event_tracked_hz_value")
                        )
                        Text(
                            text = "وضعیت ردیابی: ${trackingStateLabelFa(state.trackingSnapshot.state)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9FB4BE)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "رویدادهای ثبت‌شده",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFAADAE0)
                        )
                        Text(
                            text = PersianDigits.format(state.totalDetectedEvents),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6EE7D8),
                            modifier = Modifier.testTag("mic_event_count_value")
                        )
                    }
                }
            }

            // Metrics Grid: Attack Status, Start Time, Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EventMetricTile(
                    label = "وضعیت حمله",
                    value = attackStatusLabelFa(state),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mic_event_attack_status")
                )
                EventMetricTile(
                    label = "زمان شروع",
                    value = formatEventStartTime(displayedEvent?.startTimestampMs),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mic_event_start_time_value")
                )
                EventMetricTile(
                    label = "مدت رویداد",
                    value = formatEventDurationMs(displayedEvent?.durationMs),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mic_event_duration_value")
                )
            }

            // Stability & Reliability Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isActive && trackedHz != null) {
                            "پایداری فرکانس: ${PersianDigits.format(stabilityPercent)}٪"
                        } else {
                            "پایداری فرکانس: —"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("mic_event_stability_value")
                    )
                    Text(
                        text = reliabilityLabelFa(state),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isInvalidEvent -> MaterialTheme.colorScheme.error
                            displayedEvent?.reliability?.isReliable == true -> SanturColors.SuccessJadeText
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("mic_event_reliability_value")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedStability.coerceIn(0f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    isInvalidEvent -> MaterialTheme.colorScheme.error
                                    state.trackingSnapshot.state == FrequencyTrackingState.STABLE -> SanturColors.DeepTurquoise
                                    else -> SanturColors.BurnishedGold
                                }
                            )
                    )
                }
            }

            // Diagnostic Status & Strict Instrument-Independence Disclaimer
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    isInvalidEvent -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    state.activeEvent != null -> SanturColors.SoftTurquoiseTint.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mic_event_diagnostic_note")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = state.statusMessageFa,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isInvalidEvent) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = "پایش رویدادها صرفاً بر اساس انرژی، زمان (میلی‌ثانیه) و فرکانس (هرتز) است؛ تشخیص نت سنتور، مضراب چپ/راست و ارزیابی ریتم در این فاز فعال نیست.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EventLifecycleChip(
    isActive: Boolean,
    lifecycleState: EventLifecycleState,
    modifier: Modifier = Modifier
) {
    val (label, bg, fg) = if (!isActive) {
        Triple(
            "غیرفعال",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        when (lifecycleState) {
            EventLifecycleState.IDLE -> Triple(
                "آماده / سکوت",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
            EventLifecycleState.ATTACK -> Triple(
                "حمله (Attack)",
                SanturColors.SoftTurquoiseTint,
                SanturColors.DeepTurquoiseDark
            )
            EventLifecycleState.DECAY -> Triple(
                "افت طنین (Decay)",
                SanturColors.SuccessJadeBg,
                SanturColors.SuccessJadeText
            )
            EventLifecycleState.SUSTAIN -> Triple(
                "پایدار (Sustain)",
                SanturColors.SuccessJadeBg,
                SanturColors.SuccessJadeText
            )
            EventLifecycleState.RELEASE -> Triple(
                "رهاسازی (Release)",
                SanturColors.PlaceholderAmberBg,
                SanturColors.PlaceholderAmberText
            )
            EventLifecycleState.COMPLETED -> Triple(
                "تکمیل شد",
                SanturColors.SuccessJadeBg,
                SanturColors.SuccessJadeText
            )
            EventLifecycleState.INVALID -> Triple(
                "نامعتبر",
                MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }

    Box(modifier = modifier) {
        StatusChip(text = label, containerColor = bg, contentColor = fg)
    }
}

@Composable
private fun EventMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatTrackedHz(hz: Double?): String {
    if (hz == null || !hz.isFinite()) return "— هرتز"
    val formatted = String.format(Locale.US, "%.1f هرتز", hz)
    return PersianDigits.format(formatted)
}

private fun formatEventStartTime(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "—"
    // Compact relative readability: seconds.tenths within current minute or short ms value
    val secondsMod = (timestampMs % 60_000L) / 1000.0
    val formatted = String.format(Locale.US, "%.2f ث", secondsMod)
    return PersianDigits.format(formatted)
}

private fun formatEventDurationMs(durationMs: Double?): String {
    if (durationMs == null || !durationMs.isFinite() || durationMs <= 0.0) return "—"
    val rounded = durationMs.roundToInt()
    return "${PersianDigits.format(rounded)} م‌ث"
}

private fun attackStatusLabelFa(state: AudioEventEngineState): String {
    if (!state.isActive) return "غیرفعال"
    return when {
        state.latestOnset.status == OnsetDetectionStatus.UNRELIABLE_CLIPPING -> "کلیپینگ"
        state.latestOnset.status == OnsetDetectionStatus.REJECTED_SPIKE -> "اسپایک رد شد"
        state.latestOnset.status == OnsetDetectionStatus.REJECTED_NOISE -> "نویز رد شد"
        state.latestOnset.isOnset && state.latestOnset.onsetType == OnsetType.RE_ATTACK -> "حمله مجدد"
        state.latestOnset.isOnset -> "شروع جدید"
        state.activeEvent != null -> "فعال"
        else -> "در انتظار"
    }
}

private fun trackingStateLabelFa(state: FrequencyTrackingState): String = when (state) {
    FrequencyTrackingState.IDLE -> "آماده"
    FrequencyTrackingState.STABLE -> "پایدار"
    FrequencyTrackingState.CHANGING -> "در حال تغییر"
    FrequencyTrackingState.MISSING_OBSERVATION -> "وقفه کوتاه"
    FrequencyTrackingState.UNRELIABLE -> "نامطمئن"
}

private fun reliabilityLabelFa(state: AudioEventEngineState): String {
    if (!state.isActive) return "اعتبار: غیرفعال"
    val event = state.displayedEvent ?: return "اعتبار: در انتظار رویداد"
    return when {
        event.lifecycleState == EventLifecycleState.INVALID || !event.reliability.isReliable -> "اعتبار: نامعتبر"
        else -> {
            val pct = (event.reliability.reliabilityScore * 100f).roundToInt().coerceIn(0, 100)
            "اعتبار: معتبر (${PersianDigits.format(pct)}٪)"
        }
    }
}
