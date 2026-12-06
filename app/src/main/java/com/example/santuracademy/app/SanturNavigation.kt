package com.example.santuracademy.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.santuracademy.app.screens.InstrumentProfileManagementScreen
import com.example.santuracademy.app.screens.LearnerProfileCreationScreen
import com.example.santuracademy.app.screens.LearnerTypeSelectionScreen
import com.example.santuracademy.app.screens.LearningPathScreen
import com.example.santuracademy.app.screens.LessonOverviewScreen
import com.example.santuracademy.app.screens.LessonRunnerScreen
import com.example.santuracademy.app.screens.MainDashboardScreen
import com.example.santuracademy.app.screens.MicrophoneCalibrationScreen
import com.example.santuracademy.app.screens.ParentDashboardPlaceholderScreen
import com.example.santuracademy.app.screens.ProgressScreen
import com.example.santuracademy.app.screens.SanturInstrumentLayoutScreen
import com.example.santuracademy.app.screens.SanturPracticeScreen
import com.example.santuracademy.app.screens.SettingsScreen
import com.example.santuracademy.app.screens.TuningFoundationScreen
import com.example.santuracademy.app.screens.WelcomeScreen
import com.example.santuracademy.designsystem.SanturAcademyTheme
import com.example.santuracademy.learner.LearnerTrack

/**
 * Unique route identifiers for SANTURA Academy screens.
 */
object SanturRoutes {
    const val WELCOME = "welcome"
    const val LEARNER_TYPE_SELECTION = "learner_type_selection"
    const val LEARNER_PROFILE_CREATION = "learner_profile_creation/{track}"
    const val DASHBOARD = "dashboard"
    const val LEARNING_PATH = "learning_path"
    const val LESSON_OVERVIEW = "lesson_overview/{lessonId}"
    const val LESSON_ACTIVITY = "lesson_activity/{lessonId}"
    const val SANTUR_LAYOUT = "santur_layout"
    const val INSTRUMENT_PROFILES = "instrument_profiles"
    const val MICROPHONE_SETUP = "microphone_setup"
    const val TUNING_FOUNDATION = "tuning_foundation"
    const val PRACTICE = "practice"
    const val PRACTICE_FOR_LESSON = "practice/{lessonId}/{activityId}"
    const val PROGRESS = "progress"
    const val PARENT_DASHBOARD = "parent_dashboard"
    const val SETTINGS = "settings"

    fun profileCreation(track: LearnerTrack): String = "learner_profile_creation/${track.name}"
    fun lessonOverview(lessonId: String): String = "lesson_overview/$lessonId"
    fun lessonActivity(lessonId: String): String = "lesson_activity/$lessonId"
    fun practiceForLesson(lessonId: String, activityId: String): String = "practice/$lessonId/$activityId"
}

private data class TopLevelDestination(
    val route: String,
    val labelFa: String,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null,
    val iconDrawableRes: Int? = null,
    val testTag: String
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = SanturRoutes.DASHBOARD,
        labelFa = "پیشخوان",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "bottom_nav_dashboard"
    ),
    TopLevelDestination(
        route = SanturRoutes.LEARNING_PATH,
        labelFa = "مسیر درس",
        selectedIcon = Icons.Rounded.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories,
        testTag = "bottom_nav_learning_path"
    ),
    TopLevelDestination(
        route = SanturRoutes.SANTUR_LAYOUT,
        labelFa = "چیدمان ساز",
        iconDrawableRes = R.drawable.ic_santur_nav,
        testTag = "bottom_nav_santur_layout"
    ),
    TopLevelDestination(
        route = SanturRoutes.PROGRESS,
        labelFa = "پیشرفت",
        selectedIcon = Icons.Rounded.Insights,
        unselectedIcon = Icons.Outlined.Insights,
        testTag = "bottom_nav_progress"
    ),
    TopLevelDestination(
        route = SanturRoutes.SETTINGS,
        labelFa = "تنظیمات",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "bottom_nav_settings"
    )
)

@Composable
fun SanturAcademyApp(
    viewModel: SanturAcademyViewModel,
    navController: NavHostController = rememberNavController()
) {
    val allLearners by viewModel.allLearners.collectAsStateWithLifecycle()
    val activeLearner by viewModel.activeLearner.collectAsStateWithLifecycle()
    val availableInstruments by viewModel.availableInstruments.collectAsStateWithLifecycle()
    val governedInstrumentProfiles by viewModel.governedInstrumentProfiles.collectAsStateWithLifecycle()
    val activeInstrument by viewModel.activeInstrument.collectAsStateWithLifecycle()
    val activeGovernedInstrumentProfile by viewModel.activeGovernedInstrumentProfile.collectAsStateWithLifecycle()
    val learningPath by viewModel.learningPath.collectAsStateWithLifecycle()
    val selectedLessonOverview by viewModel.selectedLessonOverview.collectAsStateWithLifecycle()
    val lessonOverviewErrorFa by viewModel.lessonOverviewErrorFa.collectAsStateWithLifecycle()
    val lessonSession by viewModel.lessonSession.collectAsStateWithLifecycle()
    val lessonRunnerErrorFa by viewModel.lessonRunnerErrorFa.collectAsStateWithLifecycle()
    val practiceUiState by viewModel.practiceUiState.collectAsStateWithLifecycle()
    val metronomeUiState by viewModel.metronomeUiState.collectAsStateWithLifecycle()
    val progressSummary by viewModel.activeProgressSummary.collectAsStateWithLifecycle()
    val completions by viewModel.activeCompletions.collectAsStateWithLifecycle()
    val sessions by viewModel.activePracticeSessions.collectAsStateWithLifecycle()
    val history by viewModel.activeHistory.collectAsStateWithLifecycle()
    val milestones by viewModel.activeMilestones.collectAsStateWithLifecycle()
    val audioRecordingState by viewModel.audioRecordingState.collectAsStateWithLifecycle()
    val audioSignalDiagnostics by viewModel.audioSignalDiagnostics.collectAsStateWithLifecycle()
    val audioFrequencyAnalysis by viewModel.audioFrequencyAnalysis.collectAsStateWithLifecycle()
    val audioEventState by viewModel.audioEventState.collectAsStateWithLifecycle()
    val audioPermissionState by viewModel.audioPermissionState.collectAsStateWithLifecycle()
    val practiceAudioUiState by viewModel.practiceAudioUiState.collectAsStateWithLifecycle()
    val practiceFeedbackMessages by viewModel.practiceFeedbackMessages.collectAsStateWithLifecycle()
    val nextUnlockedLessonIdForPractice by viewModel.nextUnlockedLessonIdForPractice.collectAsStateWithLifecycle()
    val tuningFoundationUiState by viewModel.tuningFoundationUiState.collectAsStateWithLifecycle()
    val parentDashboardState by viewModel.parentDashboardState.collectAsStateWithLifecycle()
    val statusMessageFa by viewModel.statusMessageFa.collectAsStateWithLifecycle()

    val isChildExperience = activeLearner?.track == LearnerTrack.CHILD
    val experienceConfig = viewModel.experienceConfigFor(activeLearner)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessageFa) {
        statusMessageFa?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topLevelRoutes = remember { topLevelDestinations.map { it.route }.toSet() }
    val showTopLevelNav = currentRoute in topLevelRoutes && activeLearner != null

    SanturAcademyTheme(isChildExperience = isChildExperience) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            val navigateTopLevel: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (showTopLevelNav && !useNavigationRail) {
                        NavigationBar(modifier = Modifier.testTag("main_bottom_navigation")) {
                            topLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        if (dest.iconDrawableRes != null) {
                                            Icon(
                                                painter = painterResource(id = dest.iconDrawableRes),
                                                contentDescription = dest.labelFa
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon!! else dest.unselectedIcon!!,
                                                contentDescription = dest.labelFa
                                            )
                                        }
                                    },
                                    label = { Text(dest.labelFa) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showTopLevelNav && useNavigationRail) {
                        NavigationRail(modifier = Modifier.testTag("main_navigation_rail")) {
                            topLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        if (dest.iconDrawableRes != null) {
                                            Icon(
                                                painter = painterResource(id = dest.iconDrawableRes),
                                                contentDescription = dest.labelFa
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon!! else dest.unselectedIcon!!,
                                                contentDescription = dest.labelFa
                                            )
                                        }
                                    },
                                    label = { Text(dest.labelFa) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SanturRoutes.WELCOME,
                        modifier = Modifier.weight(1f)
                    ) {
                        // 1. Welcome
                        composable(SanturRoutes.WELCOME) {
                            WelcomeScreen(
                                existingLearners = allLearners,
                                onStartNewLearner = {
                                    navController.navigate(SanturRoutes.LEARNER_TYPE_SELECTION)
                                },
                                onContinueWithLearner = { learnerId ->
                                    viewModel.switchActiveLearner(learnerId)
                                    navController.navigate(SanturRoutes.DASHBOARD) {
                                        popUpTo(SanturRoutes.WELCOME) { inclusive = true }
                                    }
                                }
                            )
                        }

                        // 2. Learner Type Selection
                        composable(SanturRoutes.LEARNER_TYPE_SELECTION) {
                            LearnerTypeSelectionScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onSelectTrack = { track ->
                                    navController.navigate(SanturRoutes.profileCreation(track))
                                }
                            )
                        }

                        // 3. Learner Profile Creation
                        composable(
                            route = SanturRoutes.LEARNER_PROFILE_CREATION,
                            arguments = listOf(navArgument("track") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val trackArg = backStackEntry.arguments?.getString("track")
                            val track = runCatching { LearnerTrack.valueOf(trackArg ?: "") }
                                .getOrDefault(LearnerTrack.ADULT)
                            LearnerProfileCreationScreen(
                                selectedTrack = track,
                                availableInstruments = availableInstruments,
                                onNavigateBack = { navController.popBackStack() },
                                onCreateLearner = { name, chosenTrack, instrumentId, prefs ->
                                    viewModel.createLearnerProfile(
                                        displayName = name,
                                        track = chosenTrack,
                                        instrumentProfileId = instrumentId,
                                        preferences = prefs,
                                        onCreated = {
                                            navController.navigate(SanturRoutes.DASHBOARD) {
                                                popUpTo(SanturRoutes.WELCOME) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                            )
                        }

                        // 4. Main Dashboard
                        composable(SanturRoutes.DASHBOARD) {
                            val learner = activeLearner
                            if (learner != null) {
                                MainDashboardScreen(
                                    learner = learner,
                                    experienceConfig = experienceConfig,
                                    activeInstrument = activeInstrument,
                                    learningPath = learningPath,
                                    progressSummary = progressSummary,
                                    onOpenLearningPath = { navigateTopLevel(SanturRoutes.LEARNING_PATH) },
                                    onOpenLessonOverview = { lessonId ->
                                        viewModel.loadLessonOverview(lessonId)
                                        navController.navigate(SanturRoutes.lessonOverview(lessonId))
                                    },
                                    onResumeLesson = { lessonId ->
                                        viewModel.openLessonRunner(lessonId, autoResumeIfPaused = true)
                                        navController.navigate(SanturRoutes.lessonActivity(lessonId))
                                    },
                                    onOpenSanturLayout = { navigateTopLevel(SanturRoutes.SANTUR_LAYOUT) },
                                    onOpenMicSetup = { navController.navigate(SanturRoutes.MICROPHONE_SETUP) },
                                    onOpenTuningFoundation = { navController.navigate(SanturRoutes.TUNING_FOUNDATION) },
                                    onOpenPractice = {
                                        viewModel.configureStandalonePractice()
                                        navController.navigate(SanturRoutes.PRACTICE)
                                    },
                                    onOpenProgress = { navigateTopLevel(SanturRoutes.PROGRESS) },
                                    onOpenParentDashboard = { navController.navigate(SanturRoutes.PARENT_DASHBOARD) },
                                    onOpenSettings = { navigateTopLevel(SanturRoutes.SETTINGS) }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(SanturRoutes.WELCOME) {
                                        popUpTo(SanturRoutes.DASHBOARD) { inclusive = true }
                                    }
                                }
                            }
                        }

                        // 5. Learning Path
                        composable(SanturRoutes.LEARNING_PATH) {
                            LearningPathScreen(
                                experienceConfig = experienceConfig,
                                learningPath = learningPath,
                                onOpenLessonOverview = { lessonId ->
                                    viewModel.loadLessonOverview(lessonId)
                                    navController.navigate(SanturRoutes.lessonOverview(lessonId))
                                }
                            )
                        }

                        // 6. Lesson Overview
                        composable(
                            route = SanturRoutes.LESSON_OVERVIEW,
                            arguments = listOf(navArgument("lessonId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val lessonId = backStackEntry.arguments?.getString("lessonId").orEmpty()
                            LaunchedEffect(lessonId) {
                                if (lessonId.isNotBlank()) {
                                    viewModel.loadLessonOverview(lessonId)
                                }
                            }
                            LessonOverviewScreen(
                                overview = selectedLessonOverview,
                                errorMessageFa = lessonOverviewErrorFa,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenLessonActivity = { id ->
                                    viewModel.openLessonRunner(id, autoResumeIfPaused = true)
                                    navController.navigate(SanturRoutes.lessonActivity(id))
                                },
                                onOpenSanturLayout = { navigateTopLevel(SanturRoutes.SANTUR_LAYOUT) }
                            )
                        }

                        // 7. Lesson Runner & Reusable Activity Framework (Phase 3-A)
                        composable(
                            route = SanturRoutes.LESSON_ACTIVITY,
                            arguments = listOf(navArgument("lessonId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val lessonId = backStackEntry.arguments?.getString("lessonId").orEmpty()
                            LaunchedEffect(lessonId, activeLearner?.learnerId) {
                                val currentLearnerId = activeLearner?.learnerId
                                if (
                                    lessonId.isNotBlank() &&
                                    currentLearnerId != null &&
                                    (lessonSession?.lesson?.lessonId != lessonId || lessonSession?.learnerId != currentLearnerId)
                                ) {
                                    viewModel.openLessonRunner(lessonId, autoResumeIfPaused = true)
                                }
                            }
                            LessonRunnerScreen(
                                session = lessonSession?.takeIf {
                                    it.lesson.lessonId == lessonId && it.learnerId == activeLearner?.learnerId
                                },
                                errorMessageFa = lessonRunnerErrorFa,
                                onNavigateBack = { navController.popBackStack() },
                                onStartLesson = { viewModel.startLessonSession() },
                                onPauseLesson = { viewModel.pauseLessonSession() },
                                onResumeLesson = { viewModel.resumeLessonSession() },
                                onCompleteCurrentActivity = { viewModel.completeCurrentLessonActivity() },
                                onIncrementRepetition = { viewModel.incrementLessonRepetition() },
                                onOpenGuidedPractice = { lId, aId ->
                                    viewModel.configureGuidedPracticeForActivity(lId, aId)
                                    navController.navigate(SanturRoutes.practiceForLesson(lId, aId))
                                },
                                onSelectReflection = { choice -> viewModel.selectLessonReflection(choice) },
                                onPreviousActivity = { viewModel.previousLessonActivity() },
                                onNextActivity = { viewModel.nextLessonActivity() },
                                onCompleteLesson = { viewModel.completeActiveLesson() },
                                onRestartLesson = { viewModel.restartActiveLesson() },
                                onContinueToNextLesson = { nextId ->
                                    viewModel.openLessonRunner(nextId, autoResumeIfPaused = true)
                                    navController.navigate(SanturRoutes.lessonActivity(nextId)) {
                                        popUpTo(SanturRoutes.LESSON_ACTIVITY) { inclusive = true }
                                    }
                                },
                                onReturnToDashboard = {
                                    if (!navController.popBackStack(SanturRoutes.DASHBOARD, inclusive = false)) {
                                        navController.navigate(SanturRoutes.DASHBOARD) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        }

                        // 8. Santur Instrument Layout
                        composable(SanturRoutes.SANTUR_LAYOUT) {
                            SanturInstrumentLayoutScreen(
                                activeInstrument = activeInstrument,
                                onOpenTuningFoundation = {
                                    navController.navigate(SanturRoutes.TUNING_FOUNDATION)
                                },
                                onOpenInstrumentProfiles = {
                                    navController.navigate(SanturRoutes.INSTRUMENT_PROFILES)
                                }
                            )
                        }

                        // 8-B. Phase 3-G: Instrument Profile & Expert Validation Management
                        composable(SanturRoutes.INSTRUMENT_PROFILES) {
                            InstrumentProfileManagementScreen(
                                profiles = governedInstrumentProfiles,
                                activeProfile = activeGovernedInstrumentProfile,
                                defaultCreatorNameFa = activeLearner?.displayName.orEmpty(),
                                onSelectProfile = { profileId ->
                                    viewModel.updateActiveLearnerInstrument(profileId)
                                },
                                onCreateCustomProfile = { name, creator, kharaks, strings, notes ->
                                    viewModel.createCustomInstrumentProfile(
                                        nameFa = name,
                                        creatorNameFa = creator,
                                        kharakCount = kharaks,
                                        stringsPerGroup = strings,
                                        notesFa = notes
                                    )
                                },
                                onEditUserProfile = { id, name, creator, kharaks, strings, notes ->
                                    viewModel.editUserInstrumentProfile(
                                        profileId = id,
                                        newNameFa = name,
                                        newCreatorNameFa = creator,
                                        newKharakCount = kharaks,
                                        newStringsPerGroup = strings,
                                        newNotesFa = notes
                                    )
                                },
                                onDeleteUserProfile = { profileId ->
                                    viewModel.deleteUserInstrumentProfile(profileId)
                                },
                                onAddDraftMappingEntry = { profileId, groupId, labelFa, freqHz ->
                                    viewModel.addOrUpdateDraftMappingEntry(
                                        profileId = profileId,
                                        groupId = groupId,
                                        musicalLabelFa = labelFa,
                                        expectedFrequencyHz = freqHz
                                    )
                                },
                                onSubmitForExpertValidation = { profileId ->
                                    viewModel.submitInstrumentProfileForExpertValidation(profileId)
                                },
                                onApproveExpertValidation = { profileId, scope, expertName, expertRole, sourceTitle, sourceReference, notesFa, sectionId ->
                                    viewModel.approveInstrumentProfileValidation(
                                        profileId = profileId,
                                        scope = scope,
                                        expertName = expertName,
                                        expertRole = expertRole,
                                        sourceTitle = sourceTitle,
                                        sourceReference = sourceReference,
                                        notesFa = notesFa,
                                        targetSectionId = sectionId
                                    )
                                },
                                onRejectExpertValidation = { profileId, scope, expertName, reasonFa, sectionId ->
                                    viewModel.rejectInstrumentProfileValidation(
                                        profileId = profileId,
                                        scope = scope,
                                        expertName = expertName,
                                        reasonFa = reasonFa,
                                        targetSectionId = sectionId
                                    )
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        // 9. Microphone Setup, Calibration, Live Hz Frequency & Event Tracking (Phase 2-A + 2-B + 2-C)
                        composable(SanturRoutes.MICROPHONE_SETUP) {
                            MicrophoneCalibrationScreen(
                                recordingState = audioRecordingState,
                                signalDiagnostics = audioSignalDiagnostics,
                                frequencyAnalysis = audioFrequencyAnalysis,
                                eventEngineState = audioEventState,
                                permissionState = audioPermissionState,
                                capabilityReport = viewModel.getAudioCapabilityReport(),
                                inputSources = viewModel.getAudioInputSources(),
                                onPermissionStateChanged = { state ->
                                    viewModel.updateMicrophonePermissionState(state)
                                },
                                onStartCapture = { viewModel.startMicrophoneCalibration() },
                                onStopCapture = { interrupted ->
                                    viewModel.stopMicrophoneCalibration(lifecycleInterrupted = interrupted)
                                },
                                onRetryCalibration = { viewModel.retryMicrophoneCalibration() },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        // 9-B. Phase 2-D: Instrument Target Profile & Tuning Assessment Foundation
                        composable(SanturRoutes.TUNING_FOUNDATION) {
                            TuningFoundationScreen(
                                uiState = tuningFoundationUiState,
                                onSelectPosition = { positionId ->
                                    viewModel.selectTuningPosition(positionId)
                                },
                                onPermissionStateChanged = { state ->
                                    viewModel.updateMicrophonePermissionState(state)
                                },
                                onStartCapture = { viewModel.startMicrophoneCalibration() },
                                onStopCapture = { interrupted ->
                                    viewModel.stopMicrophoneCalibration(lifecycleInterrupted = interrupted)
                                },
                                onOpenMicCalibration = {
                                    navController.navigate(SanturRoutes.MICROPHONE_SETUP)
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        // 10. Functional Offline Santur Practice Screen (Standalone + Metronome + Phase 3-F Feedback Loop)
                        composable(SanturRoutes.PRACTICE) {
                            LaunchedEffect(activeInstrument?.profileId, activeLearner?.learnerId) {
                                val validGroupIds = activeInstrument?.stringGroups?.map { it.groupId }.orEmpty().toSet()
                                val hasStaleGroup = practiceUiState.selectedGroupId == null ||
                                    (validGroupIds.isNotEmpty() && practiceUiState.selectedGroupId !in validGroupIds)
                                if (hasStaleGroup || practiceUiState.linkedLessonId != null) {
                                    viewModel.configureStandalonePractice()
                                }
                            }
                            val standalonePresets = remember(isChildExperience, metronomeUiState.meter) {
                                viewModel.standalonePracticeGoalPresets(isChildExperience)
                            }
                            SanturPracticeScreen(
                                learnerTrack = activeLearner?.track ?: LearnerTrack.ADULT,
                                activeInstrument = activeInstrument,
                                practiceState = practiceUiState,
                                onSelectStringGroup = { viewModel.selectPracticeStringGroup(it) },
                                onSelectStringGroupFromBoard = {
                                    viewModel.selectPracticeStringGroup(it, fromVisualBoard = true)
                                },
                                onStartPractice = { viewModel.startPracticeSession() },
                                onPausePractice = { viewModel.pausePracticeSession() },
                                onResumePractice = { viewModel.resumePracticeSession() },
                                onTickTimer = { viewModel.syncPracticeTimer() },
                                onIncrementRepetition = { viewModel.incrementPracticeRepetition() },
                                onToggleTimerEnabled = { viewModel.togglePracticeTimerEnabled() },
                                onFinishPractice = { viewModel.finishPracticeSession() },
                                onResetPractice = { viewModel.resetPracticeSession() },
                                onReturnToOrigin = { navController.popBackStack() },
                                metronomeState = metronomeUiState,
                                onNextGuidedStep = { viewModel.nextPracticeGuidedStep() },
                                onPreviousGuidedStep = { viewModel.previousPracticeGuidedStep() },
                                onSelectSelfAssessment = { viewModel.selectPracticeSelfAssessment(it) },
                                onToggleMetronome = { viewModel.toggleMetronome() },
                                onStopMetronome = { viewModel.stopMetronome() },
                                onAdjustMetronomeBpm = { viewModel.adjustMetronomeBpm(it) },
                                onSelectMetronomeBpm = { viewModel.setMetronomeBpm(it) },
                                onSelectMetronomeMeter = { viewModel.setMetronomeMeter(it) },
                                onToggleMetronomeSound = { viewModel.toggleMetronomeSound() },
                                audioUiState = practiceAudioUiState,
                                onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                                onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                                onStopAudioAnalysis = { interrupted ->
                                    viewModel.stopPracticeAudioAnalysis(lifecycleInterrupted = interrupted)
                                },
                                feedbackMessages = practiceFeedbackMessages,
                                standaloneGoalPresets = standalonePresets,
                                nextUnlockedLessonId = nextUnlockedLessonIdForPractice,
                                onSelectPracticeGoal = { viewModel.selectPracticeGoal(it) },
                                onStopPractice = { viewModel.stopPracticeSession() },
                                onRetryPractice = { viewModel.retryPracticeSession() },
                                onApplyRecommendation = { viewModel.applyAdaptiveRecommendation(it) },
                                onOpenNextUnlockedLesson = { nextId ->
                                    viewModel.openLessonRunner(nextId, autoResumeIfPaused = true)
                                    navController.navigate(SanturRoutes.lessonActivity(nextId))
                                }
                            )
                        }

                        // 10-B. Guided Practice linked directly to a Lesson Activity
                        composable(
                            route = SanturRoutes.PRACTICE_FOR_LESSON,
                            arguments = listOf(
                                navArgument("lessonId") { type = NavType.StringType },
                                navArgument("activityId") { type = NavType.StringType }
                            )
                        ) { backStackEntry ->
                            val lessonId = backStackEntry.arguments?.getString("lessonId").orEmpty()
                            val activityId = backStackEntry.arguments?.getString("activityId").orEmpty()
                            LaunchedEffect(lessonId, activityId) {
                                if (lessonId.isNotBlank() && activityId.isNotBlank() &&
                                    (practiceUiState.linkedLessonId != lessonId || practiceUiState.linkedActivityId != activityId)
                                ) {
                                    viewModel.configureGuidedPracticeForActivity(lessonId, activityId)
                                }
                            }
                            SanturPracticeScreen(
                                learnerTrack = activeLearner?.track ?: LearnerTrack.ADULT,
                                activeInstrument = activeInstrument,
                                practiceState = practiceUiState,
                                onSelectStringGroup = { viewModel.selectPracticeStringGroup(it) },
                                onSelectStringGroupFromBoard = {
                                    viewModel.selectPracticeStringGroup(it, fromVisualBoard = true)
                                },
                                onStartPractice = { viewModel.startPracticeSession() },
                                onPausePractice = { viewModel.pausePracticeSession() },
                                onResumePractice = { viewModel.resumePracticeSession() },
                                onTickTimer = { viewModel.syncPracticeTimer() },
                                onIncrementRepetition = { viewModel.incrementPracticeRepetition() },
                                onToggleTimerEnabled = { viewModel.togglePracticeTimerEnabled() },
                                onFinishPractice = { viewModel.finishPracticeSession() },
                                onResetPractice = { viewModel.resetPracticeSession() },
                                onReturnToOrigin = { navController.popBackStack() },
                                metronomeState = metronomeUiState,
                                onNextGuidedStep = { viewModel.nextPracticeGuidedStep() },
                                onPreviousGuidedStep = { viewModel.previousPracticeGuidedStep() },
                                onSelectSelfAssessment = { viewModel.selectPracticeSelfAssessment(it) },
                                onToggleMetronome = { viewModel.toggleMetronome() },
                                onStopMetronome = { viewModel.stopMetronome() },
                                onAdjustMetronomeBpm = { viewModel.adjustMetronomeBpm(it) },
                                onSelectMetronomeBpm = { viewModel.setMetronomeBpm(it) },
                                onSelectMetronomeMeter = { viewModel.setMetronomeMeter(it) },
                                onToggleMetronomeSound = { viewModel.toggleMetronomeSound() },
                                audioUiState = practiceAudioUiState,
                                onAudioPermissionStateChanged = { viewModel.updateMicrophonePermissionState(it) },
                                onStartAudioAnalysis = { viewModel.startPracticeAudioAnalysis() },
                                onStopAudioAnalysis = { interrupted ->
                                    viewModel.stopPracticeAudioAnalysis(lifecycleInterrupted = interrupted)
                                },
                                feedbackMessages = practiceFeedbackMessages,
                                standaloneGoalPresets = emptyList(),
                                nextUnlockedLessonId = nextUnlockedLessonIdForPractice,
                                onSelectPracticeGoal = { viewModel.selectPracticeGoal(it) },
                                onStopPractice = { viewModel.stopPracticeSession() },
                                onRetryPractice = { viewModel.retryPracticeSession() },
                                onApplyRecommendation = { viewModel.applyAdaptiveRecommendation(it) },
                                onOpenNextUnlockedLesson = { nextId ->
                                    viewModel.openLessonRunner(nextId, autoResumeIfPaused = true)
                                    navController.navigate(SanturRoutes.lessonActivity(nextId)) {
                                        popUpTo(SanturRoutes.PRACTICE_FOR_LESSON) { inclusive = true }
                                    }
                                }
                            )
                        }

                        // 11. Progress Screen
                        composable(SanturRoutes.PROGRESS) {
                            val learner = activeLearner
                            if (learner != null) {
                                val lessonTitlesById = remember(learningPath, isChildExperience) {
                                    learningPath?.items?.associate { item ->
                                        item.lesson.lessonId to item.lesson.resolvedTitleFa(isChildExperience)
                                    }.orEmpty()
                                }
                                ProgressScreen(
                                    learner = learner,
                                    summary = progressSummary,
                                    completions = completions,
                                    sessions = sessions,
                                    milestones = milestones,
                                    history = history,
                                    lessonTitlesById = lessonTitlesById
                                )
                            }
                        }

                        // 12. Parent Dashboard Placeholder
                        composable(SanturRoutes.PARENT_DASHBOARD) {
                            ParentDashboardPlaceholderScreen(
                                state = parentDashboardState,
                                onCreateChildLearner = {
                                    navController.navigate(SanturRoutes.profileCreation(LearnerTrack.CHILD))
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        // 13. Settings
                        composable(SanturRoutes.SETTINGS) {
                            val learner = activeLearner
                            if (learner != null) {
                                SettingsScreen(
                                    activeLearner = learner,
                                    allLearners = allLearners,
                                    availableInstruments = availableInstruments,
                                    onSwitchLearner = { viewModel.switchActiveLearner(it) },
                                    onAddNewLearner = {
                                        navController.navigate(SanturRoutes.LEARNER_TYPE_SELECTION)
                                    },
                                    onUpdatePreferences = { viewModel.updateActiveLearnerPreferences(it) },
                                    onUpdateInstrument = { viewModel.updateActiveLearnerInstrument(it) },
                                    onDeleteLearner = { viewModel.deleteLearner(it) },
                                    onOpenMicSetup = { navController.navigate(SanturRoutes.MICROPHONE_SETUP) },
                                    onOpenParentDashboard = { navController.navigate(SanturRoutes.PARENT_DASHBOARD) },
                                    onOpenInstrumentProfiles = { navController.navigate(SanturRoutes.INSTRUMENT_PROFILES) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
