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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.santuracademy.app.TuningFoundationUiState
import com.example.santuracademy.assessment.TuningAssessmentResult
import com.example.santuracademy.assessment.TuningAssessmentStatus
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.instrument.profile.StringGroupRole
import com.example.santuracademy.instrument.profile.StringGroupTargetDefinition
import com.example.santuracademy.instrument.profile.StringPositionTarget
import com.example.santuracademy.instrument.profile.TargetValidationStatus
import java.util.Locale

/**
 * Phase 2-D: Minimal Persian RTL Instrument Target Profile & Tuning Assessment Foundation UI.
 *
 * Visual Direction:
 * - Minimal, flat dark studio canvas (deep black background, deep teal and deep blue accents).
 * - Spacious horizontal string-group rows rendered dynamically from [InstrumentTargetProfile].
 * - Strictly honest gating: never renders green "in-tune" confirmation or deviation gauges
 *   when target frequencies are missing or awaiting expert validation.
 */
@Composable
fun TuningFoundationScreen(
    uiState: TuningFoundationUiState,
    onSelectPosition: (String) -> Unit,
    onPermissionStateChanged: (MicrophonePermissionState) -> Unit,
    onStartCapture: () -> Unit,
    onStopCapture: (lifecycleInterrupted: Boolean) -> Unit,
    onOpenMicCalibration: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostingActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasRequestedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    fun syncPermissionState(afterExplicitRequest: Boolean = false) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        when {
            granted -> onPermissionStateChanged(MicrophonePermissionState.GRANTED)
            afterExplicitRequest || hasRequestedPermissionOnce -> {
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
    }

    LaunchedEffect(Unit) {
        syncPermissionState(afterExplicitRequest = false)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> syncPermissionState(afterExplicitRequest = false)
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
            onStartCapture()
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

    val isCapturing = uiState.recordingState is RecordingState.Capturing ||
        uiState.recordingState is RecordingState.Preparing

    Scaffold(
        containerColor = SanturColors.StudioDeepBlack,
        topBar = {
            TuningStudioTopBar(
                instrumentTitleFa = uiState.targetProfile?.instrumentNameFa ?: "پایه کوک‌سنجی ساز",
                isCapturing = isCapturing,
                onNavigateBack = {
                    onStopCapture(false)
                    onNavigateBack()
                },
                onOpenMicCalibration = {
                    onStopCapture(false)
                    onOpenMicCalibration()
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SanturColors.StudioDeepBlack)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("tuning_foundation_screen"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Live Microphone Control & Telemetry Strip
                item {
                    MicrophoneControlStrip(
                        recordingState = uiState.recordingState,
                        permissionState = uiState.permissionState,
                        sourceLabelFa = uiState.measurementSourceLabelFa,
                        onToggleCapture = {
                            if (isCapturing) {
                                onStopCapture(false)
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted || uiState.permissionState == MicrophonePermissionState.GRANTED) {
                                    onPermissionStateChanged(MicrophonePermissionState.GRANTED)
                                    onStartCapture()
                                } else {
                                    hasRequestedPermissionOnce = true
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onOpenAppSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }

                // 2. Primary Readout Panel (Selected Position, Measured Hz, Target Hz, Status, Confidence, Deviation)
                item {
                    TuningTelemetryReadoutCard(uiState = uiState)
                }

                // 3. Dynamic Horizontal String-Group Selectors (Yellow, White, Posht-Kharak, or any custom profile)
                val profile = uiState.targetProfile
                if (profile != null) {
                    items(profile.stringGroups, key = { it.groupId }) { group ->
                        StringGroupHorizontalSection(
                            group = group,
                            selectedPositionId = uiState.selectedPositionId,
                            onSelectPosition = onSelectPosition
                        )
                    }

                    // 4. Transparent Profile Metadata & Validation Attribution Footer
                    item {
                        ProfileMetadataFooter(
                            instrumentNameFa = profile.instrumentNameFa,
                            tuningSystemNameFa = profile.tuningSystem.displayNameFa,
                            schemaVersion = profile.schemaVersion,
                            dataVersion = profile.dataVersion,
                            sourceAttribution = profile.sourceAttribution,
                            profileValidationStatus = profile.validationStatus
                        )
                    }
                } else {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SanturColors.StudioSurfaceDark,
                            border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
                        ) {
                            Text(
                                text = "در حال بارگذاری پروفایل هدف ساز...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SanturColors.StudioTextMuted,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TuningStudioTopBar(
    instrumentTitleFa: String,
    isCapturing: Boolean,
    onNavigateBack: () -> Unit,
    onOpenMicCalibration: () -> Unit
) {
    Surface(
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tuning_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = SanturColors.StudioTextPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "پایه کوک‌سنجی ساز",
                    style = MaterialTheme.typography.titleMedium,
                    color = SanturColors.StudioTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = instrumentTitleFa,
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isCapturing) SanturColors.StudioDeepTeal.copy(alpha = 0.3f) else SanturColors.StudioSurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (isCapturing) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isCapturing) SanturColors.StudioBrightTeal else SanturColors.StudioTextMuted)
                    )
                    Text(
                        text = if (isCapturing) "دریافت فعال" else "متوقف",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCapturing) SanturColors.StudioBrightTeal else SanturColors.StudioTextMuted
                    )
                }
            }

            IconButton(
                onClick = onOpenMicCalibration,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tuning_open_mic_calibration")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "کالیبراسیون میکروفون",
                    tint = SanturColors.StudioAccentBlue
                )
            }
        }
    }
}

@Composable
private fun MicrophoneControlStrip(
    recordingState: RecordingState,
    permissionState: MicrophonePermissionState,
    sourceLabelFa: String,
    onToggleCapture: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val isCapturing = recordingState is RecordingState.Capturing || recordingState is RecordingState.Preparing
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isCapturing) SanturColors.StudioDeepTeal.copy(alpha = 0.28f)
                            else SanturColors.StudioSurfaceElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCapturing) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = "وضعیت میکروفون",
                        tint = if (isCapturing) SanturColors.StudioBrightTeal else SanturColors.StudioTextMuted
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isCapturing) "میکروفون در حال اندازه‌گیری فرکانس پایه" else "ورودی صوتی آماده اندازه‌گیری",
                        style = MaterialTheme.typography.labelLarge,
                        color = SanturColors.StudioTextPrimary
                    )
                    Text(
                        text = when {
                            recordingState is RecordingState.Error -> recordingState.messageFa
                            permissionState == MicrophonePermissionState.PERMANENTLY_DENIED ->
                                "دسترسی میکروفون به‌طور دائمی در سیستم مسدود شده است؛ آن را از تنظیمات برنامه فعال کنید."
                            permissionState == MicrophonePermissionState.DENIED ->
                                "دسترسی میکروفون رد شد؛ برای اندازه‌گیری مجوز را تأیید کنید."
                            else -> "منبع داده: $sourceLabelFa"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SanturColors.StudioTextMuted
                    )
                }

                Button(
                    onClick = onToggleCapture,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tuning_mic_toggle_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCapturing) SanturColors.StudioDeepBlue else SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isCapturing) Icons.Rounded.StopCircle else Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCapturing) "توقف" else "شروع",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (permissionState == MicrophonePermissionState.PERMANENTLY_DENIED) {
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tuning_open_settings_button"),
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
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("باز کردن تنظیمات برنامه برای فعال‌سازی میکروفون")
                }
            }
        }
    }
}

@Composable
private fun TuningTelemetryReadoutCard(
    uiState: TuningFoundationUiState
) {
    val selectedPosition = uiState.selectedPosition
    val selectedGroup = uiState.selectedGroup
    val assessment = uiState.assessment

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tuning_readout_card"),
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected position header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = selectedPosition?.displayLabelFa ?: "جایگاهی انتخاب نشده است",
                        style = MaterialTheme.typography.titleLarge,
                        color = SanturColors.StudioTextPrimary,
                        modifier = Modifier.testTag("tuning_selected_position_title")
                    )
                    Text(
                        text = buildString {
                            append(selectedGroup?.displayNameFa ?: "گروه نامشخص")
                            if (selectedPosition != null) {
                                append(" • شناسه: ")
                                append(selectedPosition.positionId)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = SanturColors.StudioBrightTeal,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Dual frequency readouts: Measured Hz & Target Hz
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FrequencyReadoutBox(
                    labelFa = "فرکانس اندازه‌گیری‌شده",
                    valueText = formatFrequencyHzFa(uiState.measuredFrequencyHz),
                    accentColor = SanturColors.StudioBrightTeal,
                    testTag = "tuning_measured_hz_value",
                    modifier = Modifier.weight(1f)
                )
                FrequencyReadoutBox(
                    labelFa = "فرکانس هدف",
                    valueText = formatFrequencyHzFa(selectedPosition?.targetFrequencyHz),
                    accentColor = if (assessment?.isTargetVerified == true) {
                        SanturColors.StudioAccentBlue
                    } else {
                        SanturColors.StudioAmberWarning
                    },
                    testTag = "tuning_target_hz_value",
                    modifier = Modifier.weight(1f)
                )
            }

            // Explicit assessment & validation status banner (NEVER green when unverified)
            if (assessment != null) {
                AssessmentStatusBanner(assessment = assessment)
            }

            // Confidence indicator bar
            ConfidenceIndicatorStrip(
                confidence = uiState.measurementConfidence,
                toleranceCents = uiState.toleranceCents
            )

            // Deviation display ONLY when target is VERIFIED and measurement is valid & confident
            if (assessment != null && assessment.isEvaluatedJudgment) {
                VerifiedDeviationMeter(assessment = assessment)
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tuning_deviation_unavailable_notice"),
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.StudioSurfaceElevated,
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = SanturColors.StudioTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "شاخص انحراف کوک (سنت و هرتز) تنها پس از وجود فرکانس هدف تأییدشده و سیگنال معتبر نمایش داده می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencyReadoutBox(
    labelFa: String,
    valueText: String,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SanturColors.StudioSurfaceElevated,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = labelFa,
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

@Composable
private fun AssessmentStatusBanner(
    assessment: TuningAssessmentResult
) {
    val (titleFa, containerColor, borderColor, contentColor) = when (assessment.status) {
        TuningAssessmentStatus.TARGET_UNVERIFIED -> StatusVisuals(
            titleFa = "در انتظار تأیید کارشناس موسیقی (هدف تأییدنشده)",
            containerColor = SanturColors.StudioWarningSurface,
            borderColor = SanturColors.StudioAmberWarning,
            contentColor = SanturColors.StudioAmberWarning
        )
        TuningAssessmentStatus.TARGET_UNAVAILABLE -> StatusVisuals(
            titleFa = "هدف فرکانسی ناموجود",
            containerColor = SanturColors.StudioWarningSurface,
            borderColor = SanturColors.StudioAmberWarning.copy(alpha = 0.75f),
            contentColor = SanturColors.StudioAmberWarning
        )
        TuningAssessmentStatus.LOW_CONFIDENCE -> StatusVisuals(
            titleFa = "اطمینان اندازه‌گیری ناکافی",
            containerColor = SanturColors.StudioSurfaceElevated,
            borderColor = SanturColors.StudioAccentBlue,
            contentColor = SanturColors.StudioAccentBlue
        )
        TuningAssessmentStatus.INVALID_INPUT -> StatusVisuals(
            titleFa = "ورودی اندازه‌گیری نامعتبر",
            containerColor = SanturColors.StudioWarningSurface,
            borderColor = SanturColors.StudioAmberWarning,
            contentColor = SanturColors.StudioAmberWarning
        )
        TuningAssessmentStatus.IN_TUNE -> StatusVisuals(
            titleFa = "در محدوده هدف تأییدشده (کوک)",
            containerColor = SanturColors.StudioDeepTeal.copy(alpha = 0.28f),
            borderColor = SanturColors.StudioBrightTeal,
            contentColor = SanturColors.StudioBrightTeal
        )
        TuningAssessmentStatus.BELOW_TARGET -> StatusVisuals(
            titleFa = "پایین‌تر از فرکانس هدف (بم‌تر)",
            containerColor = SanturColors.StudioDeepBlue.copy(alpha = 0.35f),
            borderColor = SanturColors.StudioAccentBlue,
            contentColor = SanturColors.StudioAccentBlue
        )
        TuningAssessmentStatus.ABOVE_TARGET -> StatusVisuals(
            titleFa = "بالاتر از فرکانس هدف (زیرتر)",
            containerColor = SanturColors.StudioWarningSurface,
            borderColor = SanturColors.StudioAmberWarning,
            contentColor = SanturColors.StudioAmberWarning
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tuning_status_banner"),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (assessment.isTargetVerified) Icons.Rounded.Tune else Icons.Rounded.WarningAmber,
                contentDescription = titleFa,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = titleFa,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = assessment.diagnosticMessageFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioTextPrimary.copy(alpha = 0.9f)
                )
            }
        }
    }
}

private data class StatusVisuals(
    val titleFa: String,
    val containerColor: Color,
    val borderColor: Color,
    val contentColor: Color
)

@Composable
private fun ConfidenceIndicatorStrip(
    confidence: Float,
    toleranceCents: Double
) {
    val clamped = confidence.coerceIn(0f, 1f)
    val percent = (clamped * 100f).toInt()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ضریب اطمینان اندازه‌گیری",
                style = MaterialTheme.typography.labelMedium,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "${PersianDigits.format(percent)}٪ • تلورانس ±${PersianDigits.format(toleranceCents.toInt())} سنت",
                style = MaterialTheme.typography.labelMedium,
                color = SanturColors.StudioTextPrimary,
                modifier = Modifier.testTag("tuning_confidence_value")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(SanturColors.StudioSurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (clamped >= 0.72f) SanturColors.StudioBrightTeal else SanturColors.StudioAccentBlue
                    )
            )
        }
    }
}

@Composable
private fun VerifiedDeviationMeter(
    assessment: TuningAssessmentResult
) {
    val cents = assessment.deviationCents ?: return
    val hzDiff = assessment.deviationHz ?: return
    val normalized = (cents / 50.0).coerceIn(-1.0, 1.0).toFloat()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tuning_deviation_panel"),
        shape = RoundedCornerShape(12.dp),
        color = SanturColors.StudioSurfaceElevated,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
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
                Text(
                    text = "انحراف فرکانسی (هدف تأییدشده)",
                    style = MaterialTheme.typography.labelMedium,
                    color = SanturColors.StudioTextMuted
                )
                Text(
                    text = "${formatSignedCentsFa(cents)} سنت (${formatSignedHzFa(hzDiff)} هرتز)",
                    style = MaterialTheme.typography.titleSmall,
                    color = when (assessment.status) {
                        TuningAssessmentStatus.IN_TUNE -> SanturColors.StudioBrightTeal
                        TuningAssessmentStatus.BELOW_TARGET -> SanturColors.StudioAccentBlue
                        else -> SanturColors.StudioAmberWarning
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("tuning_deviation_numeric")
                )
            }

            // Minimal flat center-zero deviation gauge (-50 .. 0 .. +50 cents)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val trackHeight = 6.dp.toPx()
                val centerY = size.height / 2f
                val centerX = size.width / 2f
                val halfSpan = (size.width / 2f) - 10.dp.toPx()

                // Base track
                drawRoundRect(
                    color = SanturColors.StudioSurfaceDark,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                // Tolerance band centered on zero
                val tolRatio = (assessment.toleranceCentsUsed / 50.0).coerceIn(0.05, 1.0).toFloat()
                val tolHalfPx = halfSpan * tolRatio
                drawRoundRect(
                    color = SanturColors.StudioDeepTeal.copy(alpha = 0.45f),
                    topLeft = Offset(centerX - tolHalfPx, centerY - trackHeight / 2f),
                    size = Size(tolHalfPx * 2f, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                // Center zero tick
                drawLine(
                    color = SanturColors.StudioTextMuted,
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, size.height - 2.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Active pointer
                val pointerX = centerX + normalized * halfSpan
                val pointerColor = when (assessment.status) {
                    TuningAssessmentStatus.IN_TUNE -> SanturColors.StudioBrightTeal
                    TuningAssessmentStatus.BELOW_TARGET -> SanturColors.StudioAccentBlue
                    else -> SanturColors.StudioAmberWarning
                }
                drawCircle(
                    color = pointerColor,
                    radius = 7.dp.toPx(),
                    center = Offset(pointerX, centerY)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("۵۰- سنت (بم)", style = MaterialTheme.typography.labelSmall, color = SanturColors.StudioTextMuted)
                Text("۰", style = MaterialTheme.typography.labelSmall, color = SanturColors.StudioBrightTeal)
                Text("۵۰+ سنت (زیر)", style = MaterialTheme.typography.labelSmall, color = SanturColors.StudioTextMuted)
            }
        }
    }
}

@Composable
private fun StringGroupHorizontalSection(
    group: StringGroupTargetDefinition,
    selectedPositionId: String?,
    onSelectPosition: (String) -> Unit
) {
    val groupAccent = remember(group.role) {
        when (group.role) {
            StringGroupRole.YELLOW -> SanturColors.StudioAmberWarning
            StringGroupRole.WHITE -> SanturColors.StudioBrightTeal
            StringGroupRole.POSHT_KHARAK -> SanturColors.StudioAccentBlue
            StringGroupRole.CUSTOM -> SanturColors.StudioDeepTeal
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(groupAccent)
                    )
                    Text(
                        text = group.displayNameFa,
                        style = MaterialTheme.typography.titleSmall,
                        color = SanturColors.StudioTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "${PersianDigits.format(group.positions.size)} جایگاه",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioTextMuted
                )
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tuning_group_${group.groupId}"),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(group.positions, key = { it.positionId }) { position ->
                    val isSelected = position.positionId == selectedPositionId
                    StringPositionHorizontalTile(
                        position = position,
                        isSelected = isSelected,
                        groupAccent = groupAccent,
                        onClick = { onSelectPosition(position.positionId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StringPositionHorizontalTile(
    position: StringPositionTarget,
    isSelected: Boolean,
    groupAccent: Color,
    onClick: () -> Unit
) {
    val isVerified = position.validationStatus == TargetValidationStatus.VERIFIED &&
        position.targetFrequencyHz != null
    val containerColor = if (isSelected) {
        SanturColors.StudioDeepTeal.copy(alpha = 0.28f)
    } else {
        SanturColors.StudioSurfaceElevated
    }
    val borderColor = if (isSelected) groupAccent else SanturColors.StudioBorderSubtle

    Surface(
        modifier = Modifier
            .width(92.dp)
            .height(78.dp)
            .testTag("tuning_pos_${position.positionId}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = position.shortLabelFa,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) SanturColors.StudioTextPrimary else SanturColors.StudioTextPrimary.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (isVerified) {
                    formatFrequencyCompactFa(position.targetFrequencyHz)
                } else {
                    "تأیید نشده"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isVerified) SanturColors.StudioBrightTeal else SanturColors.StudioAmberWarning,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSelected) groupAccent else SanturColors.StudioBorderSubtle)
            )
        }
    }
}

@Composable
private fun ProfileMetadataFooter(
    instrumentNameFa: String,
    tuningSystemNameFa: String,
    schemaVersion: String,
    dataVersion: String,
    sourceAttribution: String,
    profileValidationStatus: TargetValidationStatus
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "شناسنامه پروفایل هدف: $instrumentNameFa",
                style = MaterialTheme.typography.labelMedium,
                color = SanturColors.StudioTextPrimary
            )
            Text(
                text = "سیستم کوک: $tuningSystemNameFa • نسخه اسکیما: $schemaVersion • نسخه داده: $dataVersion",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "وضعیت اعتبارسنجی: ${profileValidationStatus.name} • منبع: $sourceAttribution",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
        }
    }
}

private fun formatFrequencyHzFa(hz: Double?): String {
    if (hz == null || !hz.isFinite() || hz <= 0.0) return "—"
    val formatted = String.format(Locale.US, "%.1f", hz)
    return "${PersianDigits.format(formatted)} هرتز"
}

private fun formatFrequencyCompactFa(hz: Double?): String {
    if (hz == null || !hz.isFinite() || hz <= 0.0) return "—"
    val formatted = String.format(Locale.US, "%.1f", hz)
    return "${PersianDigits.format(formatted)} Hz"
}

private fun formatSignedCentsFa(cents: Double): String {
    val sign = if (cents >= 0.0) "+" else "-"
    val magnitude = String.format(Locale.US, "%.1f", kotlin.math.abs(cents))
    return "$sign${PersianDigits.format(magnitude)}"
}

private fun formatSignedHzFa(diffHz: Double): String {
    val sign = if (diffHz >= 0.0) "+" else "-"
    val magnitude = String.format(Locale.US, "%.1f", kotlin.math.abs(diffHz))
    return "$sign${PersianDigits.format(magnitude)}"
}

private tailrec fun Context.findHostingActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostingActivity()
    else -> null
}
