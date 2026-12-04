package com.example.santuracademy.app.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.santuracademy.app.PracticeAudioUiState
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.MetronomeUiState
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.instrument.profile.InstrumentSide
import com.example.santuracademy.instrument.profile.StringGroupDefinition
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.practice.AdaptiveRecommendationAction
import com.example.santuracademy.practice.PracticeFeedbackMessage
import com.example.santuracademy.practice.PracticeGoal
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionStatus
import com.example.santuracademy.practice.PracticeSessionUiState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Screen 10 (Phase 3-A + Phase 3-D): Interactive Offline Santur Practice Experience.
 *
 * Design & Domain Rules:
 * - Minimal, flat, spacious studio dark palette (deep black, deep teal, deep blue).
 * - Large horizontal Iranian Santur visualization driven 100% dynamically by [InstrumentProfile].
 * - Adaptive landscape two-pane layout on wide/landscape viewports + optional landscape orientation toggle.
 * - Step-by-step guided practice, offline rhythm metronome (2/4, 3/4, 4/4, compound 6/8),
 *   and honest learner self-assessment without fabricated scores or unverified pitches.
 */
@Composable
fun SanturPracticeScreen(
    learnerTrack: LearnerTrack,
    activeInstrument: InstrumentProfile?,
    practiceState: PracticeSessionUiState,
    onSelectStringGroup: (String) -> Unit,
    onStartPractice: () -> Unit,
    onPausePractice: () -> Unit,
    onResumePractice: () -> Unit,
    onTickTimer: () -> Unit,
    onIncrementRepetition: () -> Unit,
    onToggleTimerEnabled: () -> Unit,
    onFinishPractice: () -> Unit,
    onResetPractice: () -> Unit,
    onReturnToOrigin: () -> Unit,
    metronomeState: MetronomeUiState = MetronomeUiState(),
    onSelectStringGroupFromBoard: (String) -> Unit = onSelectStringGroup,
    onNextGuidedStep: () -> Unit = {},
    onPreviousGuidedStep: () -> Unit = {},
    onSelectSelfAssessment: (PracticeSelfAssessment) -> Unit = {},
    onToggleMetronome: () -> Unit = {},
    onStopMetronome: () -> Unit = {},
    onAdjustMetronomeBpm: (Int) -> Unit = {},
    onSelectMetronomeBpm: (Int) -> Unit = {},
    onSelectMetronomeMeter: (MetronomeMeter) -> Unit = {},
    onToggleMetronomeSound: () -> Unit = {},
    audioUiState: PracticeAudioUiState = PracticeAudioUiState(),
    onAudioPermissionStateChanged: (MicrophonePermissionState) -> Unit = {},
    onStartAudioAnalysis: () -> Unit = {},
    onStopAudioAnalysis: (Boolean) -> Unit = {},
    feedbackMessages: List<PracticeFeedbackMessage> = emptyList(),
    standaloneGoalPresets: List<PracticeGoal> = emptyList(),
    nextUnlockedLessonId: String? = null,
    onSelectPracticeGoal: (PracticeGoal) -> Unit = {},
    onStopPractice: () -> Unit = onPausePractice,
    onRetryPractice: () -> Unit = onResetPractice,
    onApplyRecommendation: (AdaptiveRecommendationAction) -> Unit = {},
    onOpenNextUnlockedLesson: (String) -> Unit = {}
) {
    val isChild = learnerTrack == LearnerTrack.CHILD
    var sideFilter by remember { mutableStateOf<InstrumentSide?>(null) }
    var landscapeRequested by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val hostActivity = remember(context) { context.findHostActivity() }

    // Safely manage optional landscape orientation while on practice screen and restore on exit
    DisposableEffect(hostActivity, landscapeRequested) {
        if (hostActivity != null && landscapeRequested) {
            runCatching {
                hostActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        onDispose {
            if (hostActivity != null && landscapeRequested) {
                runCatching {
                    hostActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Pause active timer, stop metronome, and release microphone capture safely on ON_STOP or screen exit
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentStatus by rememberUpdatedState(practiceState.status)
    val currentOnPausePractice by rememberUpdatedState(onPausePractice)
    val currentOnStopMetronome by rememberUpdatedState(onStopMetronome)
    val currentOnStopAudioAnalysis by rememberUpdatedState(onStopAudioAnalysis)
    val currentPermissionState by rememberUpdatedState(audioUiState.permissionState)
    val currentOnPermissionStateChanged by rememberUpdatedState(onAudioPermissionStateChanged)
    DisposableEffect(lifecycleOwner) {
        var wasBackgrounded = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wasBackgrounded = true
                    currentOnStopMetronome()
                    currentOnStopAudioAnalysis(true)
                    if (currentStatus == PracticeSessionStatus.RUNNING) {
                        currentOnPausePractice()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (wasBackgrounded) {
                        wasBackgrounded = false
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted && currentPermissionState != MicrophonePermissionState.GRANTED) {
                            currentOnPermissionStateChanged(MicrophonePermissionState.GRANTED)
                        } else if (!granted && currentPermissionState == MicrophonePermissionState.GRANTED) {
                            currentOnPermissionStateChanged(MicrophonePermissionState.DENIED)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            currentOnStopMetronome()
            currentOnStopAudioAnalysis(true)
        }
    }

    // Optional practice timer ticker (1 second intervals while RUNNING and enabled)
    LaunchedEffect(practiceState.status, practiceState.timerEnabled) {
        while (practiceState.status == PracticeSessionStatus.RUNNING && practiceState.timerEnabled) {
            delay(1000L)
            onTickTimer()
        }
    }

    val allGroups = activeInstrument?.stringGroups.orEmpty()
    val filteredGroups = remember(allGroups, sideFilter) {
        allGroups.filter { sideFilter == null || it.side == sideFilter }
    }
    val selectedGroup = remember(allGroups, practiceState.selectedGroupId) {
        allGroups.firstOrNull { it.groupId == practiceState.selectedGroupId }
            ?: allGroups.firstOrNull { it.groupId in practiceState.highlightedGroupIds }
            ?: allGroups.firstOrNull()
    }

    Scaffold(
        containerColor = SanturColors.StudioDeepBlack,
        topBar = {
            Surface(
                color = SanturColors.StudioSurfaceDark,
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            onStopMetronome()
                            onStopAudioAnalysis(false)
                            if (practiceState.status == PracticeSessionStatus.RUNNING) {
                                onPausePractice()
                            }
                            onReturnToOrigin()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("nav_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = SanturColors.StudioTextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isChild) "اتاق تمرین سنتور" else "تمرین هدایت‌شده سنتور",
                            style = MaterialTheme.typography.titleMedium,
                            color = SanturColors.StudioTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = activeInstrument?.identity?.persianName
                                ?: "نمای افقی سنتور (آفلاین)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                    IconButton(
                        onClick = { landscapeRequested = !landscapeRequested },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("practice_orientation_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = if (landscapeRequested) {
                                "بازگشت به جهت خودکار صفحه"
                            } else {
                                "حالت افقی برای نمای گسترده سنتور"
                            },
                            tint = if (landscapeRequested) {
                                SanturColors.StudioBrightTeal
                            } else {
                                SanturColors.StudioTextMuted
                            }
                        )
                    }
                    StatusChip(
                        text = when (practiceState.status) {
                            PracticeSessionStatus.NOT_STARTED -> "آماده"
                            PracticeSessionStatus.RUNNING -> "در حال تمرین"
                            PracticeSessionStatus.PAUSED -> "متوقف"
                            PracticeSessionStatus.COMPLETED -> "ثبت شد"
                        },
                        containerColor = when (practiceState.status) {
                            PracticeSessionStatus.RUNNING -> SanturColors.StudioDeepTeal
                            PracticeSessionStatus.PAUSED -> SanturColors.StudioWarningSurface
                            PracticeSessionStatus.COMPLETED -> SanturColors.StudioDeepBlue
                            PracticeSessionStatus.NOT_STARTED -> SanturColors.StudioSurfaceElevated
                        },
                        contentColor = when (practiceState.status) {
                            PracticeSessionStatus.PAUSED -> SanturColors.StudioAmberWarning
                            else -> SanturColors.StudioTextPrimary
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(SanturColors.StudioDeepBlack)
                .padding(innerPadding)
        ) {
            val isLandscapeTwoPane = maxWidth >= 680.dp

            if (isLandscapeTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("practice_landscape_two_pane"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Wide Santur Instrument Workspace Pane
                    LazyColumn(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            PracticeExerciseHeaderCard(practiceState = practiceState)
                        }
                        item {
                            PracticeHorizontalBoardCard(
                                activeInstrument = activeInstrument,
                                allGroups = allGroups,
                                selectedGroup = selectedGroup,
                                practiceState = practiceState,
                                canvasHeight = 260.dp,
                                onSelectFromBoard = onSelectStringGroupFromBoard
                            )
                        }
                        item {
                            PracticeStringGroupSelectorCard(
                                allGroups = allGroups,
                                filteredGroups = filteredGroups,
                                sideFilter = sideFilter,
                                selectedGroup = selectedGroup,
                                highlightedGroupIds = practiceState.highlightedGroupIds,
                                onSideFilterChanged = { sideFilter = it },
                                onSelectStringGroup = onSelectStringGroup
                            )
                        }
                        if (selectedGroup != null) {
                            item {
                                PracticeSelectedGroupCard(selectedGroup = selectedGroup)
                            }
                        }
                    }

                    // Controls, Goals, Feedback, Guided Steps, Metronome, Timeline & Completion Pane
                    LazyColumn(
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight()
                            .testTag("santur_practice_screen"),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            PracticeGoalCard(
                                practiceState = practiceState,
                                standalonePresets = standaloneGoalPresets,
                                isChild = isChild,
                                onSelectGoal = onSelectPracticeGoal
                            )
                        }
                        if (feedbackMessages.isNotEmpty()) {
                            item {
                                PracticeFeedbackBannerCard(
                                    messages = feedbackMessages,
                                    isChild = isChild
                                )
                            }
                        }
                        item {
                            GuidedPracticeStepCard(
                                practiceState = practiceState,
                                onPreviousStep = onPreviousGuidedStep,
                                onNextStep = onNextGuidedStep,
                                onRestartPractice = onRetryPractice
                            )
                        }
                        item {
                            PracticeRepetitionCard(
                                practiceState = practiceState,
                                onIncrementRepetition = onIncrementRepetition
                            )
                        }
                        item {
                            MetronomeStudioPanel(
                                metronomeState = metronomeState,
                                isChild = isChild,
                                recommendedMeterName = practiceState.recommendedMeterName,
                                onToggleRunning = onToggleMetronome,
                                onAdjustBpm = onAdjustMetronomeBpm,
                                onSelectBpm = onSelectMetronomeBpm,
                                onSelectMeter = onSelectMetronomeMeter,
                                onToggleSound = onToggleMetronomeSound
                            )
                        }
                        item {
                            PracticeTimerCard(
                                practiceState = practiceState,
                                onToggleTimerEnabled = onToggleTimerEnabled,
                                onStartPractice = onStartPractice,
                                onPausePractice = onPausePractice,
                                onStopPractice = onStopPractice,
                                onResumePractice = onResumePractice,
                                onResetPractice = onResetPractice
                            )
                        }
                        item {
                            PracticeAudioAnalysisPanel(
                                audioUiState = audioUiState,
                                isChild = isChild,
                                onPermissionStateChanged = onAudioPermissionStateChanged,
                                onStartAudioAnalysis = onStartAudioAnalysis,
                                onStopAudioAnalysis = onStopAudioAnalysis
                            )
                        }
                        item {
                            PracticeTimelineCard(
                                practiceState = practiceState,
                                isChild = isChild
                            )
                        }
                        item {
                            PracticeSelfAssessmentCard(
                                selectedAssessment = practiceState.selectedSelfAssessment,
                                isChild = isChild,
                                onSelectAssessment = onSelectSelfAssessment,
                                onRestartPractice = onRetryPractice
                            )
                        }
                        item {
                            PracticeCompletionActionsBlock(
                                practiceState = practiceState,
                                onFinishPractice = onFinishPractice,
                                onReturnToOrigin = {
                                    onStopMetronome()
                                    onStopAudioAnalysis(false)
                                    onReturnToOrigin()
                                }
                            )
                        }
                        practiceState.completionSummary?.let { summary ->
                            item {
                                PracticeCompletionSummaryCard(
                                    summary = summary,
                                    isChild = isChild
                                )
                            }
                            item {
                                PracticeAdaptiveRecommendationCard(
                                    summary = summary,
                                    nextUnlockedLessonId = nextUnlockedLessonId,
                                    onApplyRecommendation = onApplyRecommendation,
                                    onRetryPractice = onRetryPractice,
                                    onOpenNextUnlockedLesson = { nextId ->
                                        onStopMetronome()
                                        onStopAudioAnalysis(false)
                                        onOpenNextUnlockedLesson(nextId)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("santur_practice_screen"),
                        contentPadding = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            PracticeExerciseHeaderCard(practiceState = practiceState)
                        }

                        item {
                            PracticeGoalCard(
                                practiceState = practiceState,
                                standalonePresets = standaloneGoalPresets,
                                isChild = isChild,
                                onSelectGoal = onSelectPracticeGoal
                            )
                        }

                        if (feedbackMessages.isNotEmpty()) {
                            item {
                                PracticeFeedbackBannerCard(
                                    messages = feedbackMessages,
                                    isChild = isChild
                                )
                            }
                        }

                        item {
                            GuidedPracticeStepCard(
                                practiceState = practiceState,
                                onPreviousStep = onPreviousGuidedStep,
                                onNextStep = onNextGuidedStep,
                                onRestartPractice = onRetryPractice
                            )
                        }

                        item {
                            PracticeHorizontalBoardCard(
                                activeInstrument = activeInstrument,
                                allGroups = allGroups,
                                selectedGroup = selectedGroup,
                                practiceState = practiceState,
                                canvasHeight = 230.dp,
                                onSelectFromBoard = onSelectStringGroupFromBoard
                            )
                        }

                        item {
                            PracticeStringGroupSelectorCard(
                                allGroups = allGroups,
                                filteredGroups = filteredGroups,
                                sideFilter = sideFilter,
                                selectedGroup = selectedGroup,
                                highlightedGroupIds = practiceState.highlightedGroupIds,
                                onSideFilterChanged = { sideFilter = it },
                                onSelectStringGroup = onSelectStringGroup
                            )
                        }

                        if (selectedGroup != null) {
                            item {
                                PracticeSelectedGroupCard(selectedGroup = selectedGroup)
                            }
                        }

                        item {
                            PracticeRepetitionCard(
                                practiceState = practiceState,
                                onIncrementRepetition = onIncrementRepetition
                            )
                        }

                        item {
                            MetronomeStudioPanel(
                                metronomeState = metronomeState,
                                isChild = isChild,
                                recommendedMeterName = practiceState.recommendedMeterName,
                                onToggleRunning = onToggleMetronome,
                                onAdjustBpm = onAdjustMetronomeBpm,
                                onSelectBpm = onSelectMetronomeBpm,
                                onSelectMeter = onSelectMetronomeMeter,
                                onToggleSound = onToggleMetronomeSound
                            )
                        }

                        item {
                            PracticeTimerCard(
                                practiceState = practiceState,
                                onToggleTimerEnabled = onToggleTimerEnabled,
                                onStartPractice = onStartPractice,
                                onPausePractice = onPausePractice,
                                onStopPractice = onStopPractice,
                                onResumePractice = onResumePractice,
                                onResetPractice = onResetPractice
                            )
                        }

                        item {
                            PracticeAudioAnalysisPanel(
                                audioUiState = audioUiState,
                                isChild = isChild,
                                onPermissionStateChanged = onAudioPermissionStateChanged,
                                onStartAudioAnalysis = onStartAudioAnalysis,
                                onStopAudioAnalysis = onStopAudioAnalysis
                            )
                        }

                        item {
                            PracticeTimelineCard(
                                practiceState = practiceState,
                                isChild = isChild
                            )
                        }

                        item {
                            PracticeSelfAssessmentCard(
                                selectedAssessment = practiceState.selectedSelfAssessment,
                                isChild = isChild,
                                onSelectAssessment = onSelectSelfAssessment,
                                onRestartPractice = onRetryPractice
                            )
                        }

                        item {
                            PracticeCompletionActionsBlock(
                                practiceState = practiceState,
                                onFinishPractice = onFinishPractice,
                                onReturnToOrigin = {
                                    onStopMetronome()
                                    onStopAudioAnalysis(false)
                                    onReturnToOrigin()
                                }
                            )
                        }

                        practiceState.completionSummary?.let { summary ->
                            item {
                                PracticeCompletionSummaryCard(
                                    summary = summary,
                                    isChild = isChild
                                )
                            }
                            item {
                                PracticeAdaptiveRecommendationCard(
                                    summary = summary,
                                    nextUnlockedLessonId = nextUnlockedLessonId,
                                    onApplyRecommendation = onApplyRecommendation,
                                    onRetryPractice = onRetryPractice,
                                    onOpenNextUnlockedLesson = { nextId ->
                                        onStopMetronome()
                                        onStopAudioAnalysis(false)
                                        onOpenNextUnlockedLesson(nextId)
                                    }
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
private fun PracticeExerciseHeaderCard(practiceState: PracticeSessionUiState) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = practiceState.exerciseTitleFa,
                style = MaterialTheme.typography.titleLarge,
                color = SanturColors.StudioTextPrimary,
                modifier = Modifier.testTag("practice_exercise_title")
            )
            Text(
                text = practiceState.exerciseInstructionFa,
                style = MaterialTheme.typography.bodyMedium,
                color = SanturColors.StudioTextMuted
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SanturColors.StudioSurfaceElevated,
                border = BorderStroke(1.dp, SanturColors.StudioDeepBlue.copy(alpha = 0.7f))
            ) {
                Text(
                    text = "این تمرین کاملاً آفلاین و بدون نیاز به مجوز میکروفون کار می‌کند. هیچ نمره‌دهی خودکار صوتی یا نام نت تأییدنشده‌ای تولید نمی‌شود.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioAccentBlue,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("practice_no_mic_notice")
                )
            }
        }
    }
}

@Composable
private fun PracticeHorizontalBoardCard(
    activeInstrument: InstrumentProfile?,
    allGroups: List<StringGroupDefinition>,
    selectedGroup: StringGroupDefinition?,
    practiceState: PracticeSessionUiState,
    canvasHeight: Dp,
    onSelectFromBoard: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioDeepTeal.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نمای افقی سنتور (${PersianDigits.format(activeInstrument?.model?.kharakCount ?: 9)} خرک)",
                    style = MaterialTheme.typography.titleSmall,
                    color = SanturColors.StudioTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "چیدمان داده‌محور",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioBrightTeal
                )
            }

            HorizontalMinimalSanturCanvas(
                groups = allGroups,
                selectedGroupId = selectedGroup?.groupId,
                highlightedGroupIds = practiceState.highlightedGroupIds.toSet(),
                onSelectGroup = onSelectFromBoard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SanturColors.StudioDeepBlack)
                    .testTag("santur_practice_horizontal_board")
                    .semantics {
                        contentDescription = "نمای افقی و تخت ساز سنتور ایرانی برای لمس مستقیم و انتخاب جایگاه خرک‌ها و گروه‌های سیمی"
                        role = Role.Image
                    }
            )

            // Explicit Visual Tap Feedback (Clearly distinguished from acoustic detection)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SanturColors.StudioSurfaceElevated,
                border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("practice_visual_feedback_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = SanturColors.StudioBrightTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (practiceState.lastVisualInteractionGroupId != null) {
                            "تعامل دیداری ثبت شد: ${practiceState.lastVisualInteractionGroupId} (لمس راهنما روی نقشه • بدون تشخیص صوتی)"
                        } else {
                            "برای تمرین جهت‌یابی، مستقیماً روی خرک‌ها لمس کنید (تعامل دیداری • بدون تشخیص صوتی)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "● سمت راست (گروه‌های زرد)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioBrightTeal
                )
                Text(
                    text = "● سمت چپ (سفید و پشت‌خرک)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioAccentBlue
                )
            }
        }
    }
}

@Composable
private fun PracticeStringGroupSelectorCard(
    allGroups: List<StringGroupDefinition>,
    filteredGroups: List<StringGroupDefinition>,
    sideFilter: InstrumentSide?,
    selectedGroup: StringGroupDefinition?,
    highlightedGroupIds: List<String>,
    onSideFilterChanged: (InstrumentSide?) -> Unit,
    onSelectStringGroup: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlatStudioFilterChip(
                    label = "همه (${PersianDigits.format(allGroups.size)})",
                    selected = sideFilter == null,
                    onClick = { onSideFilterChanged(null) },
                    testTag = "practice_filter_all"
                )
                FlatStudioFilterChip(
                    label = "راست (زرد)",
                    selected = sideFilter == InstrumentSide.RIGHT_ZARD,
                    onClick = { onSideFilterChanged(InstrumentSide.RIGHT_ZARD) },
                    testTag = "practice_filter_right"
                )
                FlatStudioFilterChip(
                    label = "چپ (سفید)",
                    selected = sideFilter == InstrumentSide.LEFT_SEFID,
                    onClick = { onSideFilterChanged(InstrumentSide.LEFT_SEFID) },
                    testTag = "practice_filter_left"
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("practice_string_group_selector")
            ) {
                items(filteredGroups, key = { it.groupId }) { group ->
                    val isSelected = group.groupId == selectedGroup?.groupId
                    val isTarget = group.groupId in highlightedGroupIds
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("practice_group_chip_${group.groupId}")
                            .clickable { onSelectStringGroup(group.groupId) },
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected -> SanturColors.StudioDeepTeal
                            isTarget -> SanturColors.StudioDeepBlue
                            else -> SanturColors.StudioSurfaceElevated
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = when {
                                isSelected -> SanturColors.StudioBrightTeal
                                isTarget -> SanturColors.StudioAccentBlue
                                else -> SanturColors.StudioBorderSubtle
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "خرک ${PersianDigits.format(group.kharakIndex)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SanturColors.StudioTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = group.groupId,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) SanturColors.StudioTextPrimary else SanturColors.StudioTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeSelectedGroupCard(selectedGroup: StringGroupDefinition) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_selected_group_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "جایگاه انتخاب‌شده: ${selectedGroup.labelFa} (${selectedGroup.groupId})",
                style = MaterialTheme.typography.titleSmall,
                color = SanturColors.StudioBrightTeal,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "شماره خرک: ${PersianDigits.format(selectedGroup.kharakIndex)} • تعداد سیم در گروه: ${PersianDigits.format(selectedGroup.stringsPerGroup)} • نواحی ساختاری: ${selectedGroup.playableZones.joinToString("، ") { it.labelFa }}",
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioTextPrimary
            )
            Text(
                text = "نگاشت دقیق فرکانس و نام نت: در انتظار تأیید کارشناسی موسیقی (تمرین حاضر بر شناخت مکانی و حرکت آرام متمرکز است).",
                style = MaterialTheme.typography.labelSmall,
                color = SanturColors.StudioTextMuted
            )
        }
    }
}

@Composable
private fun PracticeRepetitionCard(
    practiceState: PracticeSessionUiState,
    onIncrementRepetition: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_repetition_card")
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
                Text(
                    text = "پیشرفت تکرار تمرین",
                    style = MaterialTheme.typography.titleMedium,
                    color = SanturColors.StudioTextPrimary
                )
                Text(
                    text = "${PersianDigits.format(practiceState.completedRepetitions)} از ${PersianDigits.format(practiceState.targetRepetitions)} تکرار",
                    style = MaterialTheme.typography.titleSmall,
                    color = SanturColors.StudioBrightTeal,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("practice_repetition_count_text")
                )
            }

            LinearProgressIndicator(
                progress = { practiceState.repetitionProgressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics {
                        contentDescription = "پیشرفت تکرار تمرین ${PersianDigits.format(practiceState.completedRepetitions)} از ${PersianDigits.format(practiceState.targetRepetitions)}"
                    },
                color = SanturColors.StudioBrightTeal,
                trackColor = SanturColors.StudioSurfaceElevated
            )

            Button(
                onClick = onIncrementRepetition,
                enabled = practiceState.status != PracticeSessionStatus.COMPLETED,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("practice_increment_repetition_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SanturColors.StudioDeepTeal,
                    contentColor = SanturColors.StudioTextPrimary
                )
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ثبت ۱ تکرار انجام‌شده",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun PracticeTimerCard(
    practiceState: PracticeSessionUiState,
    onToggleTimerEnabled: () -> Unit,
    onStartPractice: () -> Unit,
    onPausePractice: () -> Unit,
    onStopPractice: () -> Unit,
    onResumePractice: () -> Unit,
    onResetPractice: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SanturColors.StudioSurfaceDark,
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("practice_timer_card")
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
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = SanturColors.StudioAccentBlue
                    )
                    Column {
                        Text(
                            text = "زمان‌سنج اختیاری تمرین",
                            style = MaterialTheme.typography.titleSmall,
                            color = SanturColors.StudioTextPrimary
                        )
                        Text(
                            text = "مدت پیشنهادی: ${formatDurationFa(practiceState.recommendedDurationSeconds)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
                Switch(
                    checked = practiceState.timerEnabled,
                    onCheckedChange = { onToggleTimerEnabled() },
                    modifier = Modifier.testTag("practice_timer_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SanturColors.StudioTextPrimary,
                        checkedTrackColor = SanturColors.StudioDeepTeal,
                        uncheckedTrackColor = SanturColors.StudioSurfaceElevated
                    )
                )
            }

            if (practiceState.timerEnabled) {
                Text(
                    text = formatDurationFa(practiceState.elapsedSeconds),
                    style = MaterialTheme.typography.headlineMedium,
                    color = SanturColors.StudioTextPrimary,
                    modifier = Modifier.testTag("practice_timer_readout")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (practiceState.status) {
                    PracticeSessionStatus.NOT_STARTED,
                    PracticeSessionStatus.COMPLETED -> {
                        OutlinedButton(
                            onClick = onStartPractice,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("practice_start_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SanturColors.StudioBrightTeal),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SanturColors.StudioBrightTeal
                            )
                        ) {
                            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("شروع زمان‌سنج")
                        }
                    }
                    PracticeSessionStatus.RUNNING -> {
                        OutlinedButton(
                            onClick = onPausePractice,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("practice_pause_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SanturColors.StudioAmberWarning),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SanturColors.StudioAmberWarning
                            )
                        ) {
                            Icon(imageVector = Icons.Rounded.Pause, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("توقف موقت")
                        }
                        OutlinedButton(
                            onClick = onStopPractice,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("practice_stop_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SanturColors.StudioTextPrimary
                            )
                        ) {
                            Icon(imageVector = Icons.Rounded.Stop, contentDescription = "توقف نشست تمرین")
                        }
                    }
                    PracticeSessionStatus.PAUSED -> {
                        OutlinedButton(
                            onClick = onResumePractice,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("practice_resume_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SanturColors.StudioBrightTeal),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SanturColors.StudioBrightTeal
                            )
                        ) {
                            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ادامه تمرین")
                        }
                    }
                }

                OutlinedButton(
                    onClick = onResetPractice,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("practice_reset_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SanturColors.StudioTextMuted
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "شروع مجدد تمرین")
                }
            }
        }
    }
}

@Composable
private fun PracticeCompletionActionsBlock(
    practiceState: PracticeSessionUiState,
    onFinishPractice: () -> Unit,
    onReturnToOrigin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (practiceState.sessionSaved) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SanturColors.StudioDeepBlue.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, SanturColors.StudioAccentBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("practice_completed_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SanturColors.StudioBrightTeal
                    )
                    Text(
                        text = buildString {
                            append("نشست تمرین شما (${PersianDigits.format(practiceState.completedRepetitions)} تکرار) با موفقیت در حافظه محلی ثبت شد.")
                            practiceState.selectedSelfAssessment?.let { assessment ->
                                append(" خودارزیابی: ${assessment.resolvedLabelFa(practiceState.isChildMode)}.")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = SanturColors.StudioTextPrimary
                    )
                }
            }
        }

        Button(
            onClick = onFinishPractice,
            enabled = !practiceState.sessionSaved,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("practice_finish_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = SanturColors.StudioDeepBlue,
                contentColor = SanturColors.StudioTextPrimary
            )
        ) {
            Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (practiceState.sessionSaved) "نشست تمرین ثبت شد" else "پایان و ثبت نشست تمرین",
                style = MaterialTheme.typography.titleSmall
            )
        }

        OutlinedButton(
            onClick = onReturnToOrigin,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("practice_return_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = SanturColors.StudioTextPrimary
            )
        ) {
            Text(
                text = if (practiceState.linkedLessonId != null) {
                    "بازگشت به درس"
                } else {
                    "بازگشت به پیشخوان"
                }
            )
        }
    }
}

@Composable
private fun FlatStudioFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SanturColors.StudioDeepTeal else SanturColors.StudioSurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) SanturColors.StudioTextPrimary else SanturColors.StudioTextMuted
            )
        }
    }
}

/**
 * Large, flat, clean, minimal HORIZONTAL Iranian Santur board rendered dynamically from [groups].
 * Strictly flat 2D studio geometry (deep black, deep teal, deep blue) — NO piano keys, NO 3D shading.
 */
@Composable
private fun HorizontalMinimalSanturCanvas(
    groups: List<StringGroupDefinition>,
    selectedGroupId: String?,
    highlightedGroupIds: Set<String>,
    onSelectGroup: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactiveModifier = modifier.pointerInput(groups) {
        if (groups.isEmpty()) return@pointerInput
        detectTapGestures { tapOffset ->
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (w <= 0f || h <= 0f) return@detectTapGestures
            val padX = 16.dp.toPx()
            val padY = 14.dp.toPx()
            val innerW = (w - 2 * padX).coerceAtLeast(1f)
            val innerH = (h - 2 * padY).coerceAtLeast(1f)

            var bestGroup: StringGroupDefinition? = null
            var bestDistance = Float.MAX_VALUE
            for (group in groups) {
                val bx = padX + group.bridgePosition.normalizedX * innerW
                val by = padY + group.bridgePosition.normalizedY * innerH
                val bridgeDist = hypot(tapOffset.x - bx, tapOffset.y - by)

                val lineY = padY + group.stringSpan.y * innerH
                val startX = padX + group.stringSpan.startX * innerW
                val endX = padX + group.stringSpan.endX * innerW
                val clampedX = tapOffset.x.coerceIn(minOf(startX, endX), maxOf(startX, endX))
                val lineDist = hypot(tapOffset.x - clampedX, abs(tapOffset.y - lineY))

                val effectiveDist = minOf(bridgeDist, lineDist)
                if (effectiveDist < bestDistance) {
                    bestDistance = effectiveDist
                    bestGroup = group
                }
            }
            if (bestGroup != null && bestDistance <= 48.dp.toPx()) {
                onSelectGroup(bestGroup.groupId)
            }
        }
    }

    Canvas(modifier = interactiveModifier) {
        val w = size.width
        val h = size.height
        val padX = 16.dp.toPx()
        val padY = 14.dp.toPx()
        val topInset = w * 0.14f

        val bodyPath = Path().apply {
            moveTo(padX + topInset, padY)
            lineTo(w - padX - topInset, padY)
            lineTo(w - padX, h - padY)
            lineTo(padX, h - padY)
            close()
        }

        drawPath(
            path = bodyPath,
            color = SanturColors.StudioSurfaceElevated
        )
        drawPath(
            path = bodyPath,
            color = SanturColors.StudioDeepTeal,
            style = Stroke(width = 2.dp.toPx())
        )

        drawCircle(
            color = SanturColors.StudioBorderSubtle.copy(alpha = 0.55f),
            radius = h * 0.08f,
            center = Offset(w * 0.50f, h * 0.36f),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            color = SanturColors.StudioBorderSubtle.copy(alpha = 0.55f),
            radius = h * 0.08f,
            center = Offset(w * 0.50f, h * 0.68f),
            style = Stroke(width = 1.5.dp.toPx())
        )

        val innerW = (w - 2 * padX).coerceAtLeast(1f)
        val innerH = (h - 2 * padY).coerceAtLeast(1f)

        groups.forEach { group ->
            val isSelected = group.groupId == selectedGroupId
            val isHighlighted = group.groupId in highlightedGroupIds
            val y = padY + group.stringSpan.y * innerH
            val startX = padX + group.stringSpan.startX * innerW
            val endX = padX + group.stringSpan.endX * innerW

            val lineColor = when {
                isSelected -> SanturColors.StudioBrightTeal
                isHighlighted -> SanturColors.StudioAccentBlue
                group.side == InstrumentSide.RIGHT_ZARD -> SanturColors.StudioDeepTeal.copy(alpha = 0.8f)
                else -> SanturColors.StudioDeepBlue.copy(alpha = 0.85f)
            }
            val lineWidth = when {
                isSelected -> 3.dp.toPx()
                isHighlighted -> 2.2.dp.toPx()
                else -> 1.2.dp.toPx()
            }

            drawLine(
                color = lineColor,
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = lineWidth,
                cap = StrokeCap.Round
            )

            val bx = padX + group.bridgePosition.normalizedX * innerW
            val by = padY + group.bridgePosition.normalizedY * innerH
            val bridgeColor = when {
                isSelected -> SanturColors.StudioBrightTeal
                isHighlighted -> SanturColors.StudioAccentBlue
                group.side == InstrumentSide.RIGHT_ZARD -> SanturColors.StudioDeepTeal
                else -> SanturColors.StudioDeepBlue
            }

            drawCircle(
                color = bridgeColor,
                radius = when {
                    isSelected -> 7.dp.toPx()
                    isHighlighted -> 5.5.dp.toPx()
                    else -> 4.dp.toPx()
                },
                center = Offset(bx, by)
            )
            if (isSelected || isHighlighted) {
                drawCircle(
                    color = SanturColors.StudioTextPrimary,
                    radius = if (isSelected) 10.dp.toPx() else 8.dp.toPx(),
                    center = Offset(bx, by),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun formatDurationFa(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    val minStr = mins.toString().padStart(2, '0')
    val secStr = secs.toString().padStart(2, '0')
    return PersianDigits.format("$minStr:$secStr")
}
