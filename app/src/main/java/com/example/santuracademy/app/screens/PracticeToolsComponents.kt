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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.audio.MetronomeBeatAccent
import com.example.santuracademy.audio.MetronomeConfig
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.MetronomeUiState
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionUiState

/**
 * Reusable Phase 3-D studio components for the flat dark Santur Practice screen:
 * 1. [GuidedPracticeStepCard]: Step-by-step guided progression with current step indicator,
 *    next/previous controls, and clear physical & success guidance.
 * 2. [MetronomeStudioPanel]: Lightweight offline metronome supporting 2/4, 3/4, 4/4, and
 *    compound duple 6/8 meters with beginner tempo presets and live visual beat indicators.
 * 3. [PracticeSelfAssessmentCard]: Honest 3-option self-assessment strictly separated from
 *    repetition counts and acoustic claims.
 */

@Composable
fun GuidedPracticeStepCard(
    practiceState: PracticeSessionUiState,
    onPreviousStep: () -> Unit,
    onNextStep: () -> Unit,
    onRestartPractice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStep = practiceState.activeStep ?: return
    val stepNumber = practiceState.currentStepIndex + 1
    val totalSteps = practiceState.totalSteps

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioDeepTeal.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_guided_steps_card")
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
                    text = "گام ${PersianDigits.format(stepNumber)} از ${PersianDigits.format(totalSteps)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SanturColors.StudioBrightTeal,
                    modifier = Modifier.testTag("practice_step_indicator")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (idx in 0 until totalSteps) {
                        val isCurrent = idx == practiceState.currentStepIndex
                        val isDone = idx < practiceState.currentStepIndex
                        Box(
                            modifier = Modifier
                                .size(width = if (isCurrent) 22.dp else 8.dp, height = 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        isCurrent -> SanturColors.StudioBrightTeal
                                        isDone -> SanturColors.StudioDeepTeal
                                        else -> SanturColors.StudioBorderSubtle
                                    }
                                )
                        )
                    }
                }
            }

            Text(
                text = activeStep.titleFa,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SanturColors.StudioTextPrimary,
                modifier = Modifier.testTag("practice_step_title")
            )
            Text(
                text = activeStep.actionFa,
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "نشانه انجام درست: ${activeStep.successCueFa}",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioAccentBlue
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPreviousStep,
                    enabled = practiceState.currentStepIndex > 0,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SanturColors.StudioTextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("practice_step_prev_button")
                ) {
                    Text("گام قبل")
                }

                if (practiceState.currentStepIndex < totalSteps - 1) {
                    Button(
                        onClick = onNextStep,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SanturColors.StudioDeepTeal,
                            contentColor = SanturColors.StudioTextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("practice_step_next_button")
                    ) {
                        Text("ادامه به گام بعد")
                    }
                } else {
                    OutlinedButton(
                        onClick = onRestartPractice,
                        border = BorderStroke(1.dp, SanturColors.StudioBrightTeal.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = SanturColors.StudioBrightTeal
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("practice_step_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("شروع مجدد")
                    }
                }
            }
        }
    }
}

@Composable
fun MetronomeStudioPanel(
    metronomeState: MetronomeUiState,
    isChild: Boolean,
    recommendedMeterName: String? = null,
    onToggleRunning: () -> Unit,
    onAdjustBpm: (Int) -> Unit,
    onSelectBpm: (Int) -> Unit,
    onSelectMeter: (MetronomeMeter) -> Unit,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(
            width = if (metronomeState.isRunning) 1.5.dp else 1.dp,
            color = if (metronomeState.isRunning) {
                SanturColors.StudioBrightTeal
            } else {
                SanturColors.StudioBorderSubtle
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_metronome_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row: title + sound mute toggle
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
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = SanturColors.StudioBrightTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = if (isChild) "مترونوم آرام ریتم" else "مترونوم آفلاین ریتم",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SanturColors.StudioTextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (!recommendedMeterName.isNullOrBlank()) {
                                "پیشنهادی: $recommendedMeterName • ضرب خنثی"
                            } else {
                                "ضرب خنثی • بدون ادعای کوک یا نت"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted,
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSound,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("metronome_sound_toggle")
                ) {
                    Icon(
                        imageVector = if (metronomeState.soundEnabled) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = if (metronomeState.soundEnabled) {
                            "قطع صدای مترونوم"
                        } else {
                            "وصل صدای مترونوم"
                        },
                        tint = if (metronomeState.soundEnabled) {
                            SanturColors.StudioBrightTeal
                        } else {
                            SanturColors.StudioTextMuted
                        }
                    )
                }
            }

            // Visual Beat & Accent Indicator
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SanturColors.StudioSurfaceElevated,
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metronome_beat_indicator")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (beatIdx in 0 until metronomeState.meter.beatsPerMeasure) {
                            val accent = metronomeState.meter.accentAt(beatIdx)
                            val isActiveBeat = metronomeState.isRunning && metronomeState.currentBeatIndex == beatIdx
                            val dotSize = when (accent) {
                                MetronomeBeatAccent.PRIMARY -> 24.dp
                                MetronomeBeatAccent.SECONDARY -> 21.dp
                                MetronomeBeatAccent.WEAK -> 18.dp
                            }
                            val activeColor = when (accent) {
                                MetronomeBeatAccent.PRIMARY -> SanturColors.StudioBrightTeal
                                MetronomeBeatAccent.SECONDARY -> SanturColors.StudioAccentBlue
                                MetronomeBeatAccent.WEAK -> Color(0xFF9CDAD4)
                            }
                            val idleColor = when (accent) {
                                MetronomeBeatAccent.PRIMARY -> SanturColors.StudioDeepTeal.copy(alpha = 0.65f)
                                MetronomeBeatAccent.SECONDARY -> SanturColors.StudioDeepBlue.copy(alpha = 0.7f)
                                MetronomeBeatAccent.WEAK -> SanturColors.StudioBorderSubtle
                            }

                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(if (isActiveBeat) activeColor else idleColor)
                                    .semantics {
                                        contentDescription = "ضرب ${PersianDigits.format(beatIdx + 1)}"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = PersianDigits.format(beatIdx + 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (accent != MetronomeBeatAccent.WEAK) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isActiveBeat) {
                                        SanturColors.StudioDeepBlack
                                    } else {
                                        SanturColors.StudioTextPrimary
                                    }
                                )
                            }
                        }
                    }

                    Text(
                        text = metronomeState.meter.groupingDescriptionFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted,
                        modifier = Modifier.testTag("metronome_meter_description")
                    )
                }
            }

            // Start / Stop Metronome CTA
            Button(
                onClick = onToggleRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (metronomeState.isRunning) {
                        SanturColors.StudioDeepBlue
                    } else {
                        SanturColors.StudioDeepTeal
                    },
                    contentColor = SanturColors.StudioTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("metronome_toggle_button")
            ) {
                Icon(
                    imageVector = if (metronomeState.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (metronomeState.isRunning) "توقف مترونوم" else "شروع مترونوم"
                )
            }

            // Meter Selector (2/4, 3/4, 4/4, 6/8)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetronomeMeter.entries.forEach { meter ->
                    val selected = metronomeState.meter == meter
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) SanturColors.StudioDeepTeal else SanturColors.StudioSurfaceElevated,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("metronome_meter_${meter.name}")
                            .clickable { onSelectMeter(meter) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = meter.displayFa,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SanturColors.StudioTextPrimary
                            )
                        }
                    }
                }
            }

            // Tempo Controls (-5, BPM readout, +5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onAdjustBpm(-MetronomeConfig.DEFAULT_STEP_BPM) },
                    enabled = metronomeState.bpm > MetronomeConfig.MIN_BPM,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SanturColors.StudioTextPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("metronome_bpm_decrease")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "کاهش تندا",
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${PersianDigits.format(metronomeState.bpm)} ضرب",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SanturColors.StudioTextPrimary,
                        modifier = Modifier.testTag("metronome_bpm_text")
                    )
                    Text(
                        text = metronomeState.meter.tempoUnitLabelFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { onAdjustBpm(MetronomeConfig.DEFAULT_STEP_BPM) },
                    enabled = metronomeState.bpm < MetronomeConfig.MAX_BPM,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SanturColors.StudioTextPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("metronome_bpm_increase")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "افزایش تندا",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Beginner Tempo Presets (50, 60, 80, 100) in a single compact 48dp row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetronomeConfig.BEGINNER_PRESETS.forEach { preset ->
                    val selected = metronomeState.bpm == preset.bpm
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) SanturColors.StudioDeepBlue else SanturColors.StudioSurfaceElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) SanturColors.StudioAccentBlue else SanturColors.StudioBorderSubtle
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("metronome_preset_${preset.bpm}")
                            .clickable { onSelectBpm(preset.bpm) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = PersianDigits.format(preset.bpm),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SanturColors.StudioTextPrimary
                            )
                            Text(
                                text = preset.labelFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SanturColors.StudioAccentBlue else SanturColors.StudioTextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticeSelfAssessmentCard(
    selectedAssessment: PracticeSelfAssessment?,
    isChild: Boolean,
    onSelectAssessment: (PracticeSelfAssessment) -> Unit,
    onRestartPractice: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_self_assessment_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isChild) "خودارزیابی تو از این تمرین" else "خودارزیابی صادقانه تمرین",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SanturColors.StudioTextPrimary
            )
            Text(
                text = "جدا از شمارش تکرارها و بدون نمره‌دهی ساختگی ثبت می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )

            PracticeSelfAssessment.entries.forEach { option ->
                val isSelected = selectedAssessment == option
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        SanturColors.StudioDeepTeal.copy(alpha = 0.85f)
                    } else {
                        SanturColors.StudioSurfaceElevated
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            SanturColors.StudioBrightTeal
                        } else {
                            SanturColors.StudioBorderSubtle
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("practice_assessment_${option.name}")
                        .clickable { onSelectAssessment(option) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.resolvedLabelFa(isChild),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = SanturColors.StudioTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "انتخاب شده",
                                tint = SanturColors.StudioBrightTeal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (selectedAssessment != null) {
                Text(
                    text = selectedAssessment.guidanceFa,
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioBrightTeal,
                    modifier = Modifier.testTag("practice_assessment_guidance")
                )
                if (selectedAssessment == PracticeSelfAssessment.WANT_TO_PRACTICE_AGAIN) {
                    OutlinedButton(
                        onClick = onRestartPractice,
                        border = BorderStroke(1.dp, SanturColors.StudioBrightTeal),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = SanturColors.StudioBrightTeal
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("practice_assessment_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("شروع دوباره تمرین از ابتدا")
                    }
                }
            }
        }
    }
}
