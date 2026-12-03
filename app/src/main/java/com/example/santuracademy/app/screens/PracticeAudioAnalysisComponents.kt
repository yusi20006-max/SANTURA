package com.example.santuracademy.app.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.example.santuracademy.app.PracticeAudioDisplayState
import com.example.santuracademy.app.PracticeAudioUiState
import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecognitionTrackingState
import com.example.santuracademy.audio.SignalQualityStatus
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.recognition.RecognitionMappingStatus
import java.util.Locale

/**
 * Phase 3-E: Optional, local-only Live Audio Input & Signal Analysis Panel for [SanturPracticeScreen].
 *
 * Design & Domain Principles:
 * - Strictly optional: normal practice, 9-kharak board, and metronome work 100% without microphone access.
 * - Requests RECORD_AUDIO only when the learner explicitly taps the permission action button.
 * - Reports physical digital signal measurements (RMS/Peak/dBFS/SNR) and raw Hz estimates only.
 * - Communicates uncertainty honestly when estimates are unreliable; never claims Santur note,
 *   kharak, Koron/Sori, or Mizrab recognition (PENDING_EXPERT_VALIDATION).
 * - Processes audio exclusively in temporary local memory with zero storage or upload.
 */
@Composable
fun PracticeAudioAnalysisPanel(
    audioUiState: PracticeAudioUiState,
    isChild: Boolean,
    onPermissionStateChanged: (MicrophonePermissionState) -> Unit,
    onStartAudioAnalysis: () -> Unit,
    onStopAudioAnalysis: (lifecycleInterrupted: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findAudioHostActivity() }
    var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onPermissionStateChanged(MicrophonePermissionState.GRANTED)
        } else {
            val permanentlyDenied = hostActivity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    hostActivity,
                    Manifest.permission.RECORD_AUDIO
                )
            onPermissionStateChanged(
                if (permanentlyDenied) {
                    MicrophonePermissionState.PERMANENTLY_DENIED
                } else {
                    MicrophonePermissionState.DENIED
                }
            )
        }
    }

    val statusContainerColor = when (audioUiState.displayState) {
        PracticeAudioDisplayState.RELIABLE_FREQUENCY -> SanturColors.StudioDeepTeal
        PracticeAudioDisplayState.CAPTURING,
        PracticeAudioDisplayState.ANALYZING,
        PracticeAudioDisplayState.STARTING -> SanturColors.StudioDeepBlue
        PracticeAudioDisplayState.CLIPPING,
        PracticeAudioDisplayState.EXCESSIVE_NOISE,
        PracticeAudioDisplayState.TOO_QUIET,
        PracticeAudioDisplayState.UNRELIABLE_FREQUENCY,
        PracticeAudioDisplayState.ERROR,
        PracticeAudioDisplayState.PERMISSION_DENIED,
        PracticeAudioDisplayState.PERMISSION_PERMANENTLY_DENIED -> SanturColors.StudioWarningSurface
        else -> SanturColors.StudioSurfaceElevated
    }
    val statusContentColor = when (audioUiState.displayState) {
        PracticeAudioDisplayState.CLIPPING,
        PracticeAudioDisplayState.EXCESSIVE_NOISE,
        PracticeAudioDisplayState.TOO_QUIET,
        PracticeAudioDisplayState.UNRELIABLE_FREQUENCY,
        PracticeAudioDisplayState.ERROR,
        PracticeAudioDisplayState.PERMISSION_DENIED,
        PracticeAudioDisplayState.PERMISSION_PERMANENTLY_DENIED -> SanturColors.StudioAmberWarning
        else -> SanturColors.StudioTextPrimary
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(
            width = 1.dp,
            color = if (audioUiState.isCapturing) {
                SanturColors.StudioBrightTeal.copy(alpha = 0.7f)
            } else {
                SanturColors.StudioBorderSubtle
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("practice_audio_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header Row: Title + Live Status Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (audioUiState.isCapturing) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (audioUiState.isCapturing) {
                            SanturColors.StudioBrightTeal
                        } else {
                            SanturColors.StudioAccentBlue
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (isChild) {
                                "بررسی اختیاری صدای محیط"
                            } else {
                                "تحلیل زنده ورودی صدا (اختیاری)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = SanturColors.StudioTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "محلی و آفلاین • بدون نگاشت نت سنتور",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
                StatusChip(
                    text = audioUiState.statusLabelFa,
                    containerColor = statusContainerColor,
                    contentColor = statusContentColor,
                    modifier = Modifier.testTag("practice_audio_status_chip")
                )
            }

            // Explicit Local-Only Privacy Notice
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SanturColors.StudioSurfaceElevated,
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("practice_audio_privacy_notice")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = SanturColors.StudioBrightTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "پردازش صدا فقط در حافظه موقت دستگاه انجام می‌شود؛ هیچ فایل صوتی ذخیره یا ارسال نمی‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted
                    )
                }
            }

            // Status Explanation (shown when idle/permission/error; live states show meter & readout below)
            if (!audioUiState.isCapturing) {
                Text(
                    text = audioUiState.statusDetailFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioTextMuted,
                    modifier = Modifier.testTag("practice_audio_status_detail")
                )
            }

            // Primary Action Controls (Permission / Settings / Start / Stop)
            when {
                !audioUiState.isHardwareAvailable -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SanturColors.StudioWarningSurface,
                        border = BorderStroke(1.dp, SanturColors.StudioAmberWarning.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_audio_unavailable_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MicOff,
                                contentDescription = null,
                                tint = SanturColors.StudioAmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "میکروفون در دسترس نیست؛ می‌توانید بدون صدا به تمرین ادامه دهید.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioAmberWarning
                            )
                        }
                    }
                }

                audioUiState.permissionState == MicrophonePermissionState.PERMANENTLY_DENIED -> {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("practice_audio_open_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SanturColors.StudioAmberWarning),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = SanturColors.StudioAmberWarning
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("باز کردن تنظیمات برنامه برای مجوز میکروفون")
                    }
                }

                audioUiState.permissionState != MicrophonePermissionState.GRANTED -> {
                    Button(
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("practice_audio_permission_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SanturColors.StudioDeepBlue,
                            contentColor = SanturColors.StudioTextPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (audioUiState.permissionState == MicrophonePermissionState.DENIED) {
                                "درخواست مجدد مجوز میکروفون (اختیاری)"
                            } else {
                                "اجازه دسترسی به میکروفون (اختیاری)"
                            }
                        )
                    }
                }

                else -> {
                    Button(
                        onClick = {
                            if (audioUiState.isCapturing) {
                                onStopAudioAnalysis(false)
                            } else {
                                onStartAudioAnalysis()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("practice_audio_toggle_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (audioUiState.isCapturing) {
                                SanturColors.StudioDeepBlue
                            } else {
                                SanturColors.StudioDeepTeal
                            },
                            contentColor = SanturColors.StudioTextPrimary
                        )
                    ) {
                        Icon(
                            imageVector = if (audioUiState.isCapturing) {
                                Icons.Rounded.StopCircle
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (audioUiState.isCapturing) {
                                "توقف تحلیل زنده صدا"
                            } else {
                                "شروع تحلیل زنده صدا"
                            }
                        )
                    }
                }
            }

            // Expandable Compact Diagnostics & Experimental Transient Telemetry Toggle
            OutlinedButton(
                onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("practice_audio_diagnostics_toggle"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = SanturColors.StudioTextMuted
                )
            ) {
                Icon(
                    imageVector = if (diagnosticsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (diagnosticsExpanded) {
                        "بستن جزئیات فنی سیگنال"
                    } else {
                        "جزئیات فنی سیگنال و گذرای آزمایشی"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }

            if (diagnosticsExpanded) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_audio_diagnostics_details")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DiagnosticMetricRow(
                            label = "نرخ نمونه‌برداری",
                            value = "${PersianDigits.format(audioUiState.sampleRateHz)} هرتز"
                        )
                        DiagnosticMetricRow(
                            label = "سطح مؤثر دیجیتال (RMS)",
                            value = audioUiState.rmsDbfs?.let { "${formatDecimalFa(it.toDouble())} dBFS" } ?: "—"
                        )
                        DiagnosticMetricRow(
                            label = "اوج دیجیتال (Peak)",
                            value = audioUiState.peakDbfs?.let { "${formatDecimalFa(it.toDouble())} dBFS" } ?: "—"
                        )
                        DiagnosticMetricRow(
                            label = "کف نویز تخمینی",
                            value = audioUiState.noiseFloorDbfs?.let { "${formatDecimalFa(it.toDouble())} dBFS" } ?: "—"
                        )
                        DiagnosticMetricRow(
                            label = "نسبت سیگنال به نویز (تخمینی)",
                            value = audioUiState.estimatedSnrDb?.let { "${formatDecimalFa(it.toDouble())} dB" } ?: "نامشخص"
                        )
                        DiagnosticMetricRow(
                            label = "وضعیت گذرا (آزمایشی)",
                            value = audioUiState.experimentalEventStateLabelFa
                        )
                        DiagnosticMetricRow(
                            label = "شمارنده گذرا (آزمایشی)",
                            value = PersianDigits.format(audioUiState.experimentalOnsetCount)
                        )
                        audioUiState.experimentalTrackedHz?.let { tracked ->
                            DiagnosticMetricRow(
                                label = "فرکانس ردیابی‌شده (آزمایشی)",
                                value = "${formatDecimalFa(tracked)} هرتز"
                            )
                        }
                        Text(
                            text = "مقادیر dBFS سطح سیگنال دیجیتال هستند (نه dB SPL). تشخیص گذرا آزمایشی است و ضربه مضراب یا نت سنتور نیست.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
            }

            // Live Signal Meter, Warnings, and Honest Frequency Readout while Capturing
            if (audioUiState.isCapturing) {
                PracticeAudioLevelMeter(
                    rmsAmplitude = audioUiState.rmsAmplitude,
                    peakAmplitude = audioUiState.peakAmplitude,
                    rmsDbfs = audioUiState.rmsDbfs,
                    clippingDetected = audioUiState.clippingDetected,
                    nearClippingDetected = audioUiState.nearClippingDetected
                )

                val warningMessage = when {
                    audioUiState.clippingDetected -> "هشدار کلیپینگ: صدا بیش از حد بلند و دچار اعوجاج است."
                    audioUiState.nearClippingDetected -> "نزدیک به کلیپینگ: کمی فاصله گوشی تا ساز را بیشتر کنید."
                    audioUiState.excessiveNoiseDetected -> "هشدار نویز محیط: سطح نویز پس‌زمینه زیاد است."
                    audioUiState.silenceDetected -> "وضعیت سکوت: ورودی صوتی فعالی دریافت نمی‌شود."
                    audioUiState.displayState == PracticeAudioDisplayState.TOO_QUIET -> "سیگنال ضعیف: صدای ورودی برای تخمین مطمئن بسیار آرام است."
                    else -> null
                }
                if (warningMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SanturColors.StudioWarningSurface,
                        border = BorderStroke(1.dp, SanturColors.StudioAmberWarning.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_audio_warning_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = SanturColors.StudioAmberWarning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = warningMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioAmberWarning
                            )
                        }
                    }
                }

                // Frequency Readout (Reliable Hz) vs Honest Unreliability Banner
                if (audioUiState.isFrequencyReliable && audioUiState.fundamentalFrequencyHz != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SanturColors.StudioSurfaceElevated,
                        border = BorderStroke(1.dp, SanturColors.StudioBrightTeal.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_audio_frequency_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "فرکانس پایه (خام):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SanturColors.StudioTextMuted
                                )
                                Text(
                                    text = "${formatDecimalFa(audioUiState.fundamentalFrequencyHz)} هرتز",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SanturColors.StudioBrightTeal,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("practice_audio_fundamental_hz")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "فرکانس غالب طیفی (FFT):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioTextMuted
                                )
                                Text(
                                    text = audioUiState.dominantFrequencyHz?.let { "${formatDecimalFa(it)} هرتز" } ?: "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioTextPrimary,
                                    modifier = Modifier.testTag("practice_audio_dominant_hz")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "ضریب اطمینان تخمین:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioTextMuted
                                )
                                Text(
                                    text = "${PersianDigits.format((audioUiState.confidence * 100f).toInt())}٪",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioAccentBlue
                                )
                            }
                            Text(
                                text = "نمایش فرکانس خام (هرتز) است؛ بدون نگاشت نت یا خرک سنتور (در انتظار تأیید کارشناسی موسیقی).",
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioTextMuted
                            )
                        }
                    }
                } else if (audioUiState.unreliabilityReason != AudioUnreliabilityReason.NONE &&
                    audioUiState.unreliabilityReason != AudioUnreliabilityReason.INACTIVE
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SanturColors.StudioSurfaceElevated,
                        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("practice_audio_unreliable_reason")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "تخمین فرکانس نامطمئن: ${audioUiState.unreliabilityReason.labelFa}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SanturColors.StudioTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            audioUiState.unreliabilityMessageFa?.let { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.StudioTextMuted
                                )
                            }
                        }
                    }
                }

                // Phase 3-H Layer 1 & Layer 3: Signal Quality, Stability & Tracking Summary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_audio_tracking_summary")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DiagnosticMetricRow(
                            label = "کیفیت سیگنال",
                            value = audioUiState.signalQualityLabelFa
                        )
                        DiagnosticMetricRow(
                            label = "وضعیت ردیابی (Tracking)",
                            value = audioUiState.trackingStateLabelFa
                        )
                        DiagnosticMetricRow(
                            label = "میزان پایداری",
                            value = "${PersianDigits.format((audioUiState.signalStability * 100f).toInt())}٪" +
                                if (audioUiState.trackingState == RecognitionTrackingState.STABLE) {
                                    " • فرکانس پایدار"
                                } else {
                                    " • فرکانس ناپایدار"
                                }
                        )
                        audioUiState.trackedFrequencyHz?.let { tracked ->
                            DiagnosticMetricRow(
                                label = "فرکانس ردیابی‌شده",
                                value = "${formatDecimalFa(tracked)} هرتز"
                            )
                        }
                    }
                }

                // Phase 3-H Layer 4: Validated Musical Mapping Gate Card (ZERO unvalidated note display)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (audioUiState.mappingStatus == RecognitionMappingStatus.VALIDATED_MAPPING) {
                        SanturColors.StudioDeepTeal.copy(alpha = 0.25f)
                    } else {
                        SanturColors.StudioSurfaceElevated
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when (audioUiState.mappingStatus) {
                            RecognitionMappingStatus.VALIDATED_MAPPING -> SanturColors.StudioBrightTeal
                            RecognitionMappingStatus.INVALID_PROFILE -> SanturColors.StudioAmberWarning.copy(alpha = 0.7f)
                            RecognitionMappingStatus.UNKNOWN_MAPPING -> SanturColors.StudioBorderSubtle
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("practice_audio_musical_mapping_card")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (audioUiState.mappingStatus == RecognitionMappingStatus.VALIDATED_MAPPING &&
                            audioUiState.validatedNoteNameFa != null
                        ) {
                            DiagnosticMetricRow(
                                label = "وضعیت نگاشت",
                                value = audioUiState.mappingStatus.labelFa
                            )
                            DiagnosticMetricRow(
                                label = "نت تأییدشده",
                                value = audioUiState.validatedNoteNameFa
                            )
                            audioUiState.validatedGroupId?.let { groupId ->
                                val kharakLabel = audioUiState.validatedKharakIndex?.let {
                                    "خرک ${PersianDigits.format(it)} ($groupId)"
                                } ?: groupId
                                DiagnosticMetricRow(
                                    label = "خرک / گروه سیم تأییدشده",
                                    value = kharakLabel
                                )
                            }
                            audioUiState.validatedMappingConfidence?.let { conf ->
                                DiagnosticMetricRow(
                                    label = "میزان اطمینان واقعی",
                                    value = "${PersianDigits.format((conf * 100f).toInt())}٪"
                                )
                            }
                        } else {
                            Text(
                                text = audioUiState.mappingStatusHeadlineFa,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (audioUiState.mappingStatus == RecognitionMappingStatus.INVALID_PROFILE) {
                                    SanturColors.StudioAmberWarning
                                } else {
                                    SanturColors.StudioTextPrimary
                                },
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("practice_audio_mapping_status_headline")
                            )
                            Text(
                                text = audioUiState.mappingStatusGuidanceFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = SanturColors.StudioTextMuted,
                                modifier = Modifier.testTag("practice_audio_mapping_status_guidance")
                            )
                            if (audioUiState.signalQualityStatus == SignalQualityStatus.USABLE &&
                                audioUiState.fundamentalFrequencyHz != null
                            ) {
                                DiagnosticMetricRow(
                                    label = "فرکانس اندازه‌گیری‌شده",
                                    value = "${formatDecimalFa(audioUiState.fundamentalFrequencyHz)} هرتز"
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
private fun PracticeAudioLevelMeter(
    rmsAmplitude: Float,
    peakAmplitude: Float,
    rmsDbfs: Float?,
    clippingDetected: Boolean,
    nearClippingDetected: Boolean
) {
    val rmsFraction = rmsAmplitude.coerceIn(0f, 1f)
    val peakFraction = peakAmplitude.coerceIn(0f, 1f)
    val fillColor = when {
        clippingDetected -> SanturColors.StudioAmberWarning
        nearClippingDetected -> SanturColors.StudioAmberWarning.copy(alpha = 0.85f)
        else -> SanturColors.StudioBrightTeal
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_audio_level_meter"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "سطح ورودی دیجیتال (dBFS)",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = rmsDbfs?.let { "${formatDecimalFa(it.toDouble())} dBFS" } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextPrimary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .semantics {
                    contentDescription = "نشانگر زنده سطح ورودی دیجیتال میکروفون"
                }
        ) {
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            drawRoundRect(
                color = SanturColors.StudioDeepBlack,
                cornerRadius = radius
            )
            val rmsWidth = size.width * rmsFraction
            if (rmsWidth > 0f) {
                drawRoundRect(
                    color = fillColor,
                    size = Size(rmsWidth, size.height),
                    cornerRadius = radius
                )
            }
            val peakX = (size.width * peakFraction).coerceIn(0f, size.width)
            if (peakX > 2f) {
                drawLine(
                    color = SanturColors.StudioTextPrimary,
                    start = Offset(peakX, 0f),
                    end = Offset(peakX, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun DiagnosticMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SanturColors.StudioTextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = SanturColors.StudioTextPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatDecimalFa(value: Double): String {
    val formatted = String.format(Locale.US, "%.1f", value)
    return PersianDigits.format(formatted)
}

private tailrec fun Context.findAudioHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findAudioHostActivity()
    else -> null
}
