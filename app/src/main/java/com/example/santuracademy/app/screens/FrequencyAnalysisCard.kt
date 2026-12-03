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
import androidx.compose.material.icons.rounded.Waves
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
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyAnalysisStatus
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Minimal, readable Persian RTL live fundamental frequency display (Phase 2-B).
 *
 * Strictly displays physical frequency in Hertz (Hz), confidence/reliability, and analysis status.
 * Never displays musical note names, tuning labels, Santur string names, or correctness indicators.
 */
@Composable
fun FrequencyAnalysisCard(
    result: FrequencyAnalysisResult,
    modifier: Modifier = Modifier
) {
    val isValid = result.status == FrequencyAnalysisStatus.VALID && result.estimatedFrequencyHz != null
    val animatedConfidence by animateFloatAsState(
        targetValue = if (result.status == FrequencyAnalysisStatus.INACTIVE) 0f else result.confidence,
        animationSpec = tween(durationMillis = 100),
        label = "frequency_confidence_bar"
    )

    // Deep black / deep azure / deep turquoise SANTURA telemetry readout surface
    val readoutGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF0E171D), // Deep black-azure
            Color(0xFF103747), // Deep azure
            SanturColors.DeepTurquoiseDark
        )
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isValid) 1.5.dp else 1.dp,
            color = when (result.status) {
                FrequencyAnalysisStatus.VALID -> SanturColors.DeepTurquoise
                FrequencyAnalysisStatus.NOISY_SIGNAL,
                FrequencyAnalysisStatus.INVALID_INPUT -> MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mic_frequency_analysis_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Status Chip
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
                        imageVector = Icons.Rounded.Waves,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "تحلیل فرکانس پایه (هرتز)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                FrequencyStatusChip(
                    status = result.status,
                    modifier = Modifier.testTag("mic_frequency_status_chip")
                )
            }

            // Primary Hz Readout Banner (Deep Black / Deep Azure / Deep Turquoise)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(readoutGradient)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "فرکانس پایه تخمینی",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFAADAE0)
                        )
                        Text(
                            text = formatFrequencyHz(result.estimatedFrequencyHz),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (isValid) Color.White else Color(0xFF9FB4BE),
                            modifier = Modifier.testTag("mic_frequency_hz_value")
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ضریب اطمینان",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFAADAE0)
                        )
                        Text(
                            text = formatConfidencePercent(result),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isValid) Color(0xFF6EE7D8) else Color(0xFF9FB4BE),
                            modifier = Modifier.testTag("mic_frequency_confidence_value")
                        )
                    }
                }
            }

            // Compact Confidence Indicator Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedConfidence.coerceIn(0f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    isValid -> SanturColors.DeepTurquoise
                                    result.status == FrequencyAnalysisStatus.NOISY_SIGNAL -> MaterialTheme.colorScheme.error
                                    else -> SanturColors.BurnishedGold
                                }
                            )
                    )
                }

                // Compact technical telemetry row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val sampleRateLabel = if (result.sampleRateHz > 0) {
                        "نرخ نمونه: ${PersianDigits.format(result.sampleRateHz)} هرتز"
                    } else {
                        "نرخ نمونه: —"
                    }
                    val processingLabel = if (result.status != FrequencyAnalysisStatus.INACTIVE) {
                        val msText = String.format(Locale.US, "%.2f", result.processingDurationMs)
                        "زمان تحلیل: ${PersianDigits.format(msText)} میلی‌ثانیه"
                    } else {
                        "زمان تحلیل: —"
                    }
                    Text(
                        text = sampleRateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = processingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Diagnostic / Insufficient Input Notice
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when (result.status) {
                    FrequencyAnalysisStatus.VALID -> SanturColors.SoftTurquoiseTint.copy(alpha = 0.55f)
                    FrequencyAnalysisStatus.NOISY_SIGNAL,
                    FrequencyAnalysisStatus.INVALID_INPUT -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    FrequencyAnalysisStatus.LOW_SIGNAL,
                    FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES,
                    FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY -> SanturColors.PlaceholderAmberBg
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mic_frequency_diagnostic_note")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = result.diagnosticMessageFa,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = when (result.status) {
                            FrequencyAnalysisStatus.VALID -> SanturColors.DeepTurquoiseDark
                            FrequencyAnalysisStatus.NOISY_SIGNAL,
                            FrequencyAnalysisStatus.INVALID_INPUT -> MaterialTheme.colorScheme.onErrorContainer
                            FrequencyAnalysisStatus.LOW_SIGNAL,
                            FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES,
                            FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY -> SanturColors.PlaceholderAmberText
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = "نمایش صرفاً بر حسب هرتز (Hz) و تک‌صوتی است؛ نگاشت نت سنتور و کوک در این فاز انجام نمی‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyStatusChip(
    status: FrequencyAnalysisStatus,
    modifier: Modifier = Modifier
) {
    val (label, bg, fg) = when (status) {
        FrequencyAnalysisStatus.VALID -> Triple(
            "معتبر",
            SanturColors.SuccessJadeBg,
            SanturColors.SuccessJadeText
        )
        FrequencyAnalysisStatus.INACTIVE -> Triple(
            "غیرفعال",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        FrequencyAnalysisStatus.SILENCE -> Triple(
            "سکوت",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        FrequencyAnalysisStatus.LOW_SIGNAL -> Triple(
            "سیگنال ضعیف",
            SanturColors.PlaceholderAmberBg,
            SanturColors.PlaceholderAmberText
        )
        FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY -> Triple(
            "نامطمئن",
            SanturColors.PlaceholderAmberBg,
            SanturColors.PlaceholderAmberText
        )
        FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES -> Triple(
            "نمونه ناکافی",
            SanturColors.PlaceholderAmberBg,
            SanturColors.PlaceholderAmberText
        )
        FrequencyAnalysisStatus.NOISY_SIGNAL -> Triple(
            "نویز / اعوجاج",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        FrequencyAnalysisStatus.INVALID_INPUT -> Triple(
            "ورودی نامعتبر",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }
    Box(modifier = modifier) {
        StatusChip(text = label, containerColor = bg, contentColor = fg)
    }
}

private fun formatFrequencyHz(frequencyHz: Double?): String {
    if (frequencyHz == null || !frequencyHz.isFinite()) return "— هرتز"
    val formatted = String.format(Locale.US, "%.1f هرتز", frequencyHz)
    return PersianDigits.format(formatted)
}

private fun formatConfidencePercent(result: FrequencyAnalysisResult): String {
    if (result.status == FrequencyAnalysisStatus.INACTIVE) return "—"
    val percent = (result.confidence * 100f).roundToInt().coerceIn(0, 100)
    return "${PersianDigits.format(percent)}٪"
}
