package com.example.santuracademy.app.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.audio.AudioEventEngineState
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyDiagnosticCode
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SignalDiagnostics
import com.example.santuracademy.audio.fixture.AudioFixtureAnalysisSummary
import com.example.santuracademy.audio.fixture.AudioFixtureLoadResult
import com.example.santuracademy.audio.fixture.DeterministicFixtureAudioAnalyzer
import com.example.santuracademy.audio.fixture.WavPcmFixtureLoader
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Phase 2-E Task E: Collapsible Developer/Testing-Only Audio Diagnostics & Local WAV Fixture Analysis Panel.
 *
 * Design & Honesty Constraints:
 * - Collapsed by default and explicitly badged for developer/testing use so normal learner flows stay uncluttered.
 * - Reports strictly digital PCM diagnostics (dBFS, NOT dB SPL or calibrated acoustic pressure).
 * - Local WAV fixture picker uses zero-permission Android SAF (OpenDocument) and computes transient
 *   in-memory diagnostic metadata ONLY — never stores raw audio automatically and never touches learner Room data.
 */
@Composable
fun DeveloperAudioDiagnosticsCard(
    recordingState: RecordingState,
    permissionState: MicrophonePermissionState,
    signalDiagnostics: SignalDiagnostics,
    frequencyAnalysis: FrequencyAnalysisResult,
    eventEngineState: AudioEventEngineState,
    primaryInput: AudioInputDescriptor?,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fixtureLoader = remember { WavPcmFixtureLoader() }
    val fixtureAnalyzer = remember { DeterministicFixtureAudioAnalyzer() }

    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    var isAnalyzingFixture by remember { mutableStateOf(false) }
    var fixtureSummary by remember { mutableStateOf<AudioFixtureAnalysisSummary?>(null) }
    var fixtureErrorFa by remember { mutableStateOf<String?>(null) }

    val openWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isAnalyzingFixture = true
        fixtureErrorFa = null
        fixtureSummary = null

        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = resolveDocumentDisplayName(context.contentResolver, uri)
                        ?: uri.lastPathSegment
                        ?: "local_fixture.wav"
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: return@runCatching AudioFixtureLoadResult.Failure(
                            errorCode = com.example.santuracademy.audio.fixture.AudioFixtureValidationErrorCode.EMPTY_FILE,
                            messageFa = "باز کردن جریان ورودی فایل انتخاب‌شده ممکن نشد.",
                            technicalDetail = "ContentResolver.openInputStream returned null"
                        )
                    stream.use { input ->
                        fixtureLoader.loadFromStream(input, displayName)
                    }
                }.getOrElse { ex ->
                    AudioFixtureLoadResult.Failure(
                        errorCode = com.example.santuracademy.audio.fixture.AudioFixtureValidationErrorCode.MALFORMED_METADATA,
                        messageFa = "خطا در خواندن فایل محلی: ${ex.localizedMessage ?: "خطای نامشخص"}",
                        technicalDetail = ex::class.java.simpleName
                    )
                }
            }

            when (outcome) {
                is AudioFixtureLoadResult.Success -> {
                    val summary = withContext(Dispatchers.Default) {
                        fixtureAnalyzer.analyze(outcome.fixture)
                    }
                    fixtureSummary = summary
                    fixtureErrorFa = null
                }
                is AudioFixtureLoadResult.Failure -> {
                    fixtureSummary = null
                    fixtureErrorFa = "${outcome.messageFa} (${outcome.errorCode.name})"
                }
            }
            isAnalyzingFixture = false
        }
    }

    val effectiveSampleRate = when {
        recordingState is RecordingState.Capturing -> recordingState.sampleRateHz
        frequencyAnalysis.sampleRateHz > 0 -> frequencyAnalysis.sampleRateHz
        else -> primaryInput?.preferredSampleRateHz ?: 44100
    }
    val effectiveFrameSize = if (frequencyAnalysis.sampleCount > 0) {
        frequencyAnalysis.sampleCount
    } else {
        2048
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dev_diagnostics_card"),
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp)
                    .testTag("dev_diagnostics_toggle_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = "پنل عیب‌یابی توسعه‌دهنده",
                        tint = SanturColors.StudioBrightTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "پنل عیب‌یابی فنی و تست فایل WAV",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SanturColors.StudioTextPrimary
                        )
                        Text(
                            text = "فقط برای توسعه و آزمون میدانی • بدون ذخیره خودکار صدا",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "بستن پنل فنی" else "باز کردن پنل فنی",
                    tint = SanturColors.StudioAccentBlue
                )
            }

            if (expanded) {
                HorizontalDivider(color = SanturColors.StudioBorderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_diagnostics_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "تله‌متری زنده خط لوله صدا (فاز ۲-الف تا ۲-هـ)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SanturColors.StudioBrightTeal
                    )

                    DevMetricRow("نرخ نمونه‌برداری / اندازه فریم", "${PersianDigits.format(effectiveSampleRate)} Hz • ${PersianDigits.format(effectiveFrameSize)} نمونه")
                    DevMetricRow("وضعیت ورودی / مجوز", "${formatRecordingStateShort(recordingState)} • ${permissionState.name}")
                    DevMetricRow(
                        "RMS (خطی / dBFS)",
                        "${formatFloat3(signalDiagnostics.rmsAmplitude)} • ${formatDbfsDev(signalDiagnostics.rmsDb)}"
                    )
                    DevMetricRow(
                        "Peak (خطی / dBFS)",
                        "${formatFloat3(signalDiagnostics.peakAmplitude)} • ${formatDbfsDev(signalDiagnostics.peakDb)}"
                    )
                    DevMetricRow(
                        "کلیپینگ / نمونه‌های کلیپ‌شده",
                        if (signalDiagnostics.clippingDetected) {
                            "بله (${PersianDigits.format(signalDiagnostics.clippedSampleCount)} نمونه)"
                        } else {
                            "خیر (۰)"
                        }
                    )
                    DevMetricRow(
                        "کف نویز دیجیتال تخمینی (dBFS)",
                        formatDbfsDev(signalDiagnostics.noiseFloorEstimateDb)
                    )
                    DevMetricRow(
                        "تخمین فرکانس پایه / اطمینان",
                        "${formatHzDev(frequencyAnalysis.estimatedFrequencyHz)} • ${PersianDigits.format((frequencyAnalysis.confidence * 100f).toInt())}٪ (${frequencyAnalysis.status.name})"
                    )
                    DevMetricRow(
                        "رویدادهای Onset / مرحله چرخه",
                        "${PersianDigits.format(eventEngineState.totalDetectedEvents)} رویداد • ${eventEngineState.lifecycleState.name}"
                    )

                    val processingErrorText = when {
                        recordingState is RecordingState.Error ->
                            "${recordingState.errorCode.name}: ${recordingState.messageFa}"
                        frequencyAnalysis.diagnosticCode != FrequencyDiagnosticCode.NONE &&
                            frequencyAnalysis.diagnosticCode != FrequencyDiagnosticCode.CAPTURE_INACTIVE ->
                            "${frequencyAnalysis.diagnosticCode.name}"
                        else -> "بدون خطای پردازش"
                    }
                    DevMetricRow("خطاهای پردازش", processingErrorText)

                    Text(
                        text = "توضیح مقیاس: تمام مقادیر dBFS صرفاً نسبت به سقف دیجیتال PCM 16-bit هستند و معادل dB SPL یا کالیبراسیون آکوستیک میکروفون نیستند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted
                    )

                    HorizontalDivider(color = SanturColors.StudioBorderSubtle)

                    Text(
                        text = "آزمون کنترل‌شده فایل صوتی محلی (فقط تست توسعه‌دهنده)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SanturColors.StudioAccentBlue
                    )
                    Text(
                        text = "یک فایل استاندارد WAV (فرمت PCM 16-bit مونو) را برای بازپخش قطعی و مشاهده خلاصه عیب‌یابی انتخاب کنید. فایل خام ذخیره نمی‌شود و داده‌های هنرجو تغییر نمی‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SanturColors.StudioTextMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                openWavLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*"))
                            },
                            enabled = !isAnalyzingFixture,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dev_load_wav_fixture_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SanturColors.StudioDeepTeal),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SanturColors.StudioBrightTeal
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isAnalyzingFixture) "در حال تحلیل فایل..." else "انتخاب فایل WAV برای تست")
                        }

                        if (fixtureSummary != null || fixtureErrorFa != null) {
                            OutlinedButton(
                                onClick = {
                                    fixtureSummary = null
                                    fixtureErrorFa = null
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dev_clear_fixture_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = SanturColors.StudioTextMuted
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "پاک کردن نتیجه تست"
                                )
                            }
                        }
                    }

                    fixtureErrorFa?.let { err ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dev_fixture_error_banner"),
                            shape = RoundedCornerShape(10.dp),
                            color = SanturColors.StudioWarningSurface,
                            border = BorderStroke(1.dp, SanturColors.StudioAmberWarning)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "خطای اعتبارسنجی فایل",
                                    tint = SanturColors.StudioAmberWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SanturColors.StudioTextPrimary
                                )
                            }
                        }
                    }

                    fixtureSummary?.let { summary ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dev_fixture_result_card"),
                            shape = RoundedCornerShape(12.dp),
                            color = SanturColors.StudioSurfaceElevated,
                            border = BorderStroke(1.dp, SanturColors.StudioDeepTeal)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "نتیجه تحلیل فایل تست: ${summary.fixtureName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SanturColors.StudioBrightTeal
                                )
                                DevMetricRow(
                                    "مشخصات فایل",
                                    "${PersianDigits.format(summary.sampleRateHz)} Hz • ${PersianDigits.format(summary.bitDepth)}-bit • مونو • ${PersianDigits.format(String.format(Locale.US, "%.0f", summary.durationMs))} ms"
                                )
                                DevMetricRow(
                                    "فریم‌ها / فریم‌های دارای فرکانس معتبر",
                                    "${PersianDigits.format(summary.validFrequencyFrames)} از ${PersianDigits.format(summary.totalFrames)} (فریم ${PersianDigits.format(summary.frameSize)})"
                                )
                                DevMetricRow(
                                    "میانه / میانگین فرکانس پایه",
                                    "${formatHzDev(summary.medianFrequencyHz)} / ${formatHzDev(summary.meanFrequencyHz)}"
                                )
                                DevMetricRow(
                                    "تعداد Onset / رویدادهای تکمیل‌شده",
                                    "${PersianDigits.format(summary.detectedOnsetCount)} شروع • ${PersianDigits.format(summary.completedEventCount)} رویداد"
                                )
                                DevMetricRow(
                                    "بیشینه RMS / Peak / کف نویز (dBFS)",
                                    "${formatDbfsDev(summary.maxRmsDbfs)} / ${formatDbfsDev(summary.maxPeakDbfs)} / ${formatDbfsDev(summary.estimatedNoiseFloorDbfs)}"
                                )
                                DevMetricRow(
                                    "کلیپینگ / میانگین زمان پردازش",
                                    "${if (summary.clippingDetected) "بله (${PersianDigits.format(summary.clippedFrameCount)})" else "خیر"} • ${PersianDigits.format(String.format(Locale.US, "%.0f", summary.avgProcessingMicros))} µs"
                                )
                                Text(
                                    text = summary.scopeNoteFa,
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
}

@Composable
private fun DevMetricRow(label: String, value: String) {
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
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = SanturColors.StudioTextPrimary
        )
    }
}

private fun resolveDocumentDisplayName(
    contentResolver: android.content.ContentResolver,
    uri: Uri
): String? {
    return runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}

private fun formatRecordingStateShort(state: RecordingState): String = when (state) {
    RecordingState.Idle -> "Idle"
    is RecordingState.PermissionRequired -> if (state.permanentlyDenied) "PermissionPermanentlyDenied" else "PermissionRequired"
    RecordingState.Preparing -> "Preparing"
    is RecordingState.Capturing -> "Capturing (${state.sampleRateHz} Hz)"
    is RecordingState.Stopped -> if (state.wasLifecycleInterrupted) "Stopped(Lifecycle)" else "Stopped"
    is RecordingState.PlaceholderNotImplemented -> "Placeholder"
    is RecordingState.Error -> "Error(${state.errorCode.name})"
}

private fun formatDbfsDev(db: Float?): String {
    if (db == null || !db.isFinite()) return "—"
    return "${PersianDigits.format(String.format(Locale.US, "%.1f", db))} dBFS"
}

private fun formatHzDev(hz: Double?): String {
    if (hz == null || !hz.isFinite() || hz <= 0.0) return "—"
    return "${PersianDigits.format(String.format(Locale.US, "%.1f", hz))} Hz"
}

private fun formatFloat3(value: Float): String {
    if (!value.isFinite()) return "—"
    return PersianDigits.format(String.format(Locale.US, "%.3f", value))
}
