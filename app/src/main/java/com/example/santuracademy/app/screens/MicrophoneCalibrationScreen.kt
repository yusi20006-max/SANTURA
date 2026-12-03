package com.example.santuracademy.app.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.santuracademy.audio.AudioEngineCapabilityReport
import com.example.santuracademy.audio.AudioEventEngineState
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.CalibrationStatus
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SignalActivityState
import com.example.santuracademy.audio.SignalDiagnostics
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SanturTopBar
import com.example.santuracademy.designsystem.StatusChip
import java.util.Locale

/**
 * Screen 9 (Phase 2-A + Phase 2-B): Functional Microphone Setup, Signal Diagnostics & Live Hz Frequency Analysis Screen.
 * - Requests RECORD_AUDIO strictly on user initiation.
 * - Handles granted, denied, permanently denied, hardware unavailable, and capture errors.
 * - Renders live digital RMS/Peak/Noise-Floor diagnostics in dBFS (explicitly not dB SPL).
 * - Renders instrument-independent fundamental frequency estimation strictly in Hz (no musical notes).
 * - Automatically stops & releases AudioRecord on ON_STOP or navigation disposal.
 */
@Composable
fun MicrophoneCalibrationScreen(
    recordingState: RecordingState,
    signalDiagnostics: SignalDiagnostics,
    permissionState: MicrophonePermissionState,
    capabilityReport: AudioEngineCapabilityReport,
    inputSources: List<AudioInputDescriptor>,
    onPermissionStateChanged: (MicrophonePermissionState) -> Unit,
    onStartCapture: () -> Unit,
    onStopCapture: (lifecycleInterrupted: Boolean) -> Unit,
    onRetryCalibration: () -> Unit,
    onNavigateBack: () -> Unit,
    frequencyAnalysis: FrequencyAnalysisResult = FrequencyAnalysisResult.inactive(),
    eventEngineState: AudioEventEngineState = AudioEventEngineState.inactive()
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasRequestedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    fun syncPermissionFromSystem(afterExplicitRequest: Boolean) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val resolvedState = when {
            granted -> MicrophonePermissionState.GRANTED
            !afterExplicitRequest && !hasRequestedPermissionOnce -> MicrophonePermissionState.NOT_REQUESTED
            activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO
            ) -> MicrophonePermissionState.PERMANENTLY_DENIED
            else -> MicrophonePermissionState.DENIED
        }
        onPermissionStateChanged(resolvedState)
    }

    LaunchedEffect(Unit) {
        syncPermissionFromSystem(afterExplicitRequest = false)
    }

    // Stop capture immediately on ON_STOP or when leaving screen; re-check permission on ON_RESUME
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> syncPermissionFromSystem(afterExplicitRequest = false)
                Lifecycle.Event.ON_STOP -> onStopCapture(true)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onStopCapture(true)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRequestedPermissionOnce = true
        if (granted) {
            onPermissionStateChanged(MicrophonePermissionState.GRANTED)
        } else {
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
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

    val isCapturing = recordingState is RecordingState.Capturing || recordingState is RecordingState.Preparing
    val primaryInput = inputSources.firstOrNull()

    Scaffold(
        topBar = {
            SanturTopBar(
                title = "تنظیم و کالیبراسیون میکروفون",
                subtitle = "بررسی زنده کیفیت ورودی صدا (آفلاین و محلی)",
                onNavigateBack = {
                    onStopCapture(false)
                    onNavigateBack()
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .testTag("mic_calibration_screen"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Privacy & Why Microphone Access Is Needed
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "چرا دسترسی به میکروفون لازم است؟",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                PermissionStatusChip(permissionState = permissionState)
                            }
                            Text(
                                text = "${stringResource(id = R.string.app_name)} از میکروفون گوشی برای شنیدن صدای سنتور و بررسی کیفیت سیگنال ورودی استفاده می‌کند. تمامی پردازش‌ها به‌صورت کاملاً محلی روی گوشی انجام می‌شود و هیچ فایل صوتی ذخیره یا ارسال نمی‌گردد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            when (permissionState) {
                                MicrophonePermissionState.NOT_REQUESTED -> {
                                    Button(
                                        onClick = {
                                            hasRequestedPermissionOnce = true
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("mic_request_permission_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("شروع تنظیم و درخواست مجوز میکروفون")
                                    }
                                }
                                MicrophonePermissionState.DENIED -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SanturColors.PlaceholderAmberBg,
                                        border = BorderStroke(1.dp, SanturColors.PlaceholderAmberBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mic_permission_denied_banner")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "مجوز میکروفون رد شد. بدون این مجوز، تست و کالیبراسیون ورودی صدا ممکن نیست.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SanturColors.PlaceholderAmberText
                                            )
                                            Button(
                                                onClick = {
                                                    hasRequestedPermissionOnce = true
                                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("mic_retry_permission_button"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("تلاش مجدد برای اعطای مجوز")
                                            }
                                        }
                                    }
                                }
                                MicrophonePermissionState.PERMANENTLY_DENIED -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mic_permission_permanently_denied_banner")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "مجوز میکروفون به‌صورت دائمی در تنظیمات سیستم غیرفعال شده است. برای فعال‌سازی، به تنظیمات اپلیکیشن بروید و مجوز میکروفون را روشن کنید.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Button(
                                                onClick = {
                                                    val intent = Intent(
                                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                        Uri.fromParts("package", context.packageName, null)
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    runCatching { context.startActivity(intent) }
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("mic_open_settings_button"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(imageVector = Icons.Rounded.Settings, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("باز کردن تنظیمات برنامه در اندروید")
                                            }
                                        }
                                    }
                                }
                                MicrophonePermissionState.GRANTED -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                if (isCapturing) onStopCapture(false) else onStartCapture()
                                            },
                                            colors = if (isCapturing) {
                                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                            } else {
                                                ButtonDefaults.buttonColors()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                                .testTag("mic_start_stop_button"),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isCapturing) Icons.Rounded.StopCircle else Icons.Rounded.Mic,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(if (isCapturing) "توقف تست میکروفون" else "شروع تست میکروفون")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Recoverable Error or Lifecycle Interruption Banner
                if (recordingState is RecordingState.Error) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mic_error_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = "خطا",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "خطا در دریافت صدا (${recordingState.errorCode.name})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Text(
                                    text = recordingState.messageFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (recordingState.isRecoverable && permissionState == MicrophonePermissionState.GRANTED) {
                                    OutlinedButton(
                                        onClick = onStartCapture,
                                        modifier = Modifier.testTag("mic_error_retry_button")
                                    ) {
                                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("تلاش مجدد")
                                    }
                                }
                            }
                        }
                    }
                } else if (recordingState is RecordingState.Stopped && recordingState.wasLifecycleInterrupted) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = SanturColors.PlaceholderAmberBg,
                            border = BorderStroke(1.dp, SanturColors.PlaceholderAmberBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = recordingState.reasonFa,
                                style = MaterialTheme.typography.bodySmall,
                                color = SanturColors.PlaceholderAmberText,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // 3. Live Signal Level Meter & Clipping / Usability Indicators
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (signalDiagnostics.clippingDetected) 2.dp else 1.dp,
                            color = when {
                                signalDiagnostics.clippingDetected -> MaterialTheme.colorScheme.error
                                signalDiagnostics.isInputUsable -> SanturColors.SuccessJadeText
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier.testTag("mic_diagnostics_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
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
                                        imageVector = if (isCapturing) Icons.Rounded.GraphicEq else Icons.Rounded.MicOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "نشانگر زنده سطح سیگنال",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                ActivityStateChip(diagnostics = signalDiagnostics)
                            }

                            DigitalSignalLevelMeter(
                                rmsDb = signalDiagnostics.rmsDb,
                                peakDb = signalDiagnostics.peakDb,
                                noiseFloorDb = signalDiagnostics.noiseFloorEstimateDb,
                                clipping = signalDiagnostics.clippingDetected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("mic_level_meter")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("۰ dBFS (کلیپینگ)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                Text("ناحیه مناسب", style = MaterialTheme.typography.labelSmall, color = SanturColors.SuccessJadeText)
                                Text("−۷۲ dBFS (سکوت)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            // Numeric Diagnostic Metrics Grid
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DiagnosticMetricBox(
                                    label = "سطح RMS",
                                    value = formatDbfs(signalDiagnostics.rmsDb),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("metric_rms_dbfs")
                                )
                                DiagnosticMetricBox(
                                    label = "بیشینه (Peak)",
                                    value = formatDbfs(signalDiagnostics.peakDb),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("metric_peak_dbfs")
                                )
                                DiagnosticMetricBox(
                                    label = "کف نویز تخمینی",
                                    value = formatDbfs(signalDiagnostics.noiseFloorEstimateDb),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("metric_noise_floor_dbfs")
                                )
                            }

                            // Clipping Indicator
                            if (signalDiagnostics.clippingDetected) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mic_clipping_alert")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = "هشدار کلیپینگ",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = "کلیپینگ تشخیص داده شد (${PersianDigits.format(signalDiagnostics.clippedSampleCount)} نمونه در سقف دیجیتال)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            // Usability Summary Row
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (signalDiagnostics.isInputUsable) {
                                    SanturColors.SuccessJadeBg
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mic_usability_status")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (signalDiagnostics.isInputUsable) {
                                            "وضعیت ورودی: قابل استفاده و مناسب"
                                        } else {
                                            "وضعیت ورودی: هنوز در بازه بهینه قرار نگرفته است"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (signalDiagnostics.isInputUsable) {
                                            SanturColors.SuccessJadeText
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = signalDiagnostics.statusNoteFa,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = signalDiagnostics.measurementScaleNoteFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 3.5. Live Fundamental Frequency Estimation Card (Phase 2-B, Hz-only)
                item {
                    FrequencyAnalysisCard(result = frequencyAnalysis)
                }

                // 3.6. Live Onset Detection, Event Segmentation & Temporal Frequency Tracking Card (Phase 2-C)
                item {
                    AudioEventMonitorCard(state = eventEngineState)
                }

                // 4. Completion / Retry Card
                if (signalDiagnostics.calibrationStatus == CalibrationStatus.READY ||
                    signalDiagnostics.calibrationStatus == CalibrationStatus.NEEDS_ADJUSTMENT
                ) {
                    item {
                        val isReady = signalDiagnostics.calibrationStatus == CalibrationStatus.READY
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isReady) SanturColors.SuccessJadeBg else SanturColors.PlaceholderAmberBg
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isReady) SanturColors.SuccessJadeText else SanturColors.PlaceholderAmberBorder
                            ),
                            modifier = Modifier.testTag("mic_calibration_completion_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (isReady) SanturColors.SuccessJadeText else SanturColors.PlaceholderAmberText
                                    )
                                    Text(
                                        text = if (isReady) {
                                            "بررسی سطح سیگنال دیجیتال با موفقیت تأیید شد"
                                        } else {
                                            "نیاز به اصلاح موقعیت میکروفون و تست مجدد"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReady) SanturColors.SuccessJadeText else SanturColors.PlaceholderAmberText
                                    )
                                }
                                Text(
                                    text = if (isReady) {
                                        "${PersianDigits.format(signalDiagnostics.usableFrameCount)} فریم با سطح دیجیتال (dBFS) مناسب دریافت شد. این بررسی صرفاً سطح ورودی دیجیتال را کنترل می‌کند و کالیبراسیون آکوستیک (dB SPL) نیست."
                                    } else {
                                        signalDiagnostics.placementGuidanceFa
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isReady) SanturColors.SuccessJadeText else SanturColors.PlaceholderAmberText
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isReady) {
                                        Button(
                                            onClick = {
                                                onStopCapture(false)
                                                onNavigateBack()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("mic_complete_button"),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("تأیید و بازگشت")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onRetryCalibration,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("mic_retry_calibration_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("تست مجدد")
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Placement Guidance Card
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "راهنمای بهبود جایگذاری میکروفون",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "پیشنهاد لحظه‌ای: ${signalDiagnostics.placementGuidanceFa}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "• گوشی را در فاصله حدود ۴۰ تا ۵۰ سانتی‌متری سنتور قرار دهید.\n" +
                                    "• دهانه میکروفون گوشی را رو به صفحه ساز و بدون مانع (مانند قاب ضخیم) قرار دهید.\n" +
                                    "• در صورت بروز کلیپینگ، گوشی را کمی دورتر بگذارید و در محیط آرام‌تر تمرین کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 6. Technical Hardware & Phase Scope Transparency Footer
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "مشخصات فنی موتور صدا (فاز ۲-الف تا ۲-هـ)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (primaryInput != null) {
                                Text(
                                    text = "منبع: ${primaryInput.displayNameFa} • نرخ نمونه‌برداری: ${PersianDigits.format(primaryInput.preferredSampleRateHz)} هرتز • مونو • ${PersianDigits.format(primaryInput.sampleFormat.bitDepth)} بیت",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = capabilityReport.summaryFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 7. Collapsible Developer/Testing-Only Diagnostics & Local WAV Fixture Analysis Panel (Phase 2-E)
                item {
                    DeveloperAudioDiagnosticsCard(
                        recordingState = recordingState,
                        permissionState = permissionState,
                        signalDiagnostics = signalDiagnostics,
                        frequencyAnalysis = frequencyAnalysis,
                        eventEngineState = eventEngineState,
                        primaryInput = primaryInput
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusChip(permissionState: MicrophonePermissionState) {
    val (label, bg, fg) = when (permissionState) {
        MicrophonePermissionState.GRANTED -> Triple("مجوز فعال", SanturColors.SuccessJadeBg, SanturColors.SuccessJadeText)
        MicrophonePermissionState.NOT_REQUESTED -> Triple("در انتظار درخواست", SanturColors.PlaceholderAmberBg, SanturColors.PlaceholderAmberText)
        MicrophonePermissionState.DENIED -> Triple("رد شده", SanturColors.PlaceholderAmberBg, SanturColors.PlaceholderAmberText)
        MicrophonePermissionState.PERMANENTLY_DENIED -> Triple(
            "مسدود در سیستم",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }
    StatusChip(text = label, containerColor = bg, contentColor = fg)
}

@Composable
private fun ActivityStateChip(diagnostics: SignalDiagnostics) {
    val (label, bg, fg) = when (diagnostics.activityState) {
        SignalActivityState.INACTIVE -> Triple("غیرفعال", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        SignalActivityState.SILENCE -> Triple("سکوت", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        SignalActivityState.LOW_INPUT -> Triple("ورودی ضعیف", SanturColors.PlaceholderAmberBg, SanturColors.PlaceholderAmberText)
        SignalActivityState.NORMAL_INPUT -> Triple("ورودی مناسب", SanturColors.SuccessJadeBg, SanturColors.SuccessJadeText)
        SignalActivityState.HIGH_NOISE -> Triple("نویز بالا", SanturColors.PlaceholderAmberBg, SanturColors.PlaceholderAmberText)
        SignalActivityState.CLIPPING -> Triple(
            "کلیپینگ!",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }
    StatusChip(text = label, containerColor = bg, contentColor = fg)
}

@Composable
private fun DiagnosticMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DigitalSignalLevelMeter(
    rmsDb: Float?,
    peakDb: Float?,
    noiseFloorDb: Float?,
    clipping: Boolean,
    modifier: Modifier = Modifier
) {
    fun dbToFraction(db: Float?): Float {
        if (db == null) return 0f
        return ((db + 72f) / 72f).coerceIn(0f, 1f)
    }

    val animatedRms by animateFloatAsState(
        targetValue = dbToFraction(rmsDb),
        animationSpec = tween(durationMillis = 80),
        label = "rms_meter_level"
    )
    val peakFraction = dbToFraction(peakDb)
    val noiseFraction = dbToFraction(noiseFloorDb)

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = when {
        clipping -> MaterialTheme.colorScheme.error
        rmsDb != null && rmsDb > -42f -> SanturColors.SuccessJadeText
        rmsDb != null && rmsDb > -60f -> SanturColors.BurnishedGold
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }

    Canvas(modifier = modifier) {
        val radius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
        // Background track
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = radius
        )

        // Subtle optimal zone guide (-42 dBFS to -6 dBFS -> 0.42..0.92 from right/start)
        val optStart = size.width * (1f - 0.92f)
        val optEnd = size.width * (1f - 0.42f)
        drawRect(
            color = SanturColors.SuccessJadeText.copy(alpha = 0.12f),
            topLeft = Offset(optStart, 0f),
            size = Size(optEnd - optStart, size.height)
        )

        // RTL bar grows from right to left (high amplitude toward left 0 dBFS label)
        val barWidth = size.width * animatedRms
        if (barWidth > 1f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(size.width - barWidth, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = radius
            )
        }

        // Peak indicator marker
        if (peakFraction > 0.01f) {
            val peakX = size.width * (1f - peakFraction)
            drawLine(
                color = if (clipping) Color.Red else Color(0xFF1A2327),
                start = Offset(peakX, 4.dp.toPx()),
                end = Offset(peakX, size.height - 4.dp.toPx()),
                strokeWidth = 3.dp.toPx()
            )
        }

        // Estimated digital noise floor indicator tick
        if (noiseFraction > 0.01f) {
            val noiseX = size.width * (1f - noiseFraction)
            drawLine(
                color = Color(0xFF6E4100),
                start = Offset(noiseX, 0f),
                end = Offset(noiseX, size.height),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

private fun formatDbfs(value: Float?): String {
    if (value == null) return "—"
    val formatted = String.format(Locale.US, "%.1f dBFS", value)
    return PersianDigits.format(formatted)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
