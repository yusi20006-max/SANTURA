package com.example.santuracademy.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.santuracademy.assessment.AssessmentResult
import com.example.santuracademy.assessment.TuningAssessmentInput
import com.example.santuracademy.assessment.TuningAssessmentResult
import com.example.santuracademy.assessment.TuningTargetValidationState
import com.example.santuracademy.audio.AudioEngineCapabilityReport
import com.example.santuracademy.audio.AudioEventEngineState
import com.example.santuracademy.audio.AudioInputDescriptor
import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.EventLifecycleState
import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.FrequencyAnalysisStatus
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.audio.MetronomeUiState
import com.example.santuracademy.audio.MicrophonePermissionState
import com.example.santuracademy.audio.RecognitionTrackingState
import com.example.santuracademy.audio.RecordingState
import com.example.santuracademy.audio.SignalActivityState
import com.example.santuracademy.audio.SignalDiagnostics
import com.example.santuracademy.audio.SignalQuality
import com.example.santuracademy.audio.SignalQualityStatus
import com.example.santuracademy.designsystem.TrackExperienceConfig
import com.example.santuracademy.instrument.profile.BuiltInSanturProfiles
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentMusicalMapping
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.InstrumentStructuralSettings
import com.example.santuracademy.instrument.profile.InstrumentTargetProfile
import com.example.santuracademy.instrument.profile.MusicalMappingEntrySpec
import com.example.santuracademy.instrument.profile.MusicalMappingSectionSpec
import com.example.santuracademy.instrument.profile.ProfileDeleteResult
import com.example.santuracademy.instrument.profile.ProfileOperationResult
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.SanturStructuralSpecFactory
import com.example.santuracademy.instrument.profile.StringGroupTargetDefinition
import com.example.santuracademy.instrument.profile.StringPositionTarget
import com.example.santuracademy.instrument.profile.TargetValidationStatus
import com.example.santuracademy.instrument.profile.ValidationActionResult
import com.example.santuracademy.instrument.profile.ValidationScope
import com.example.santuracademy.instrument.profile.ValidationProvenance
import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences
import com.example.santuracademy.learning.LearningPathSnapshot
import com.example.santuracademy.learning.LessonSessionSnapshot
import com.example.santuracademy.learning.LessonTransitionResult
import com.example.santuracademy.learning.TrackTailoredLessonOverview
import com.example.santuracademy.lesson.content.ReflectionOptionType
import com.example.santuracademy.parent.ParentDashboardState
import com.example.santuracademy.practice.AdaptivePracticeRecommendationEngine
import com.example.santuracademy.practice.AdaptiveRecommendationAction
import com.example.santuracademy.practice.AdaptiveRecommendationInput
import com.example.santuracademy.practice.PracticeAudioFeedbackInput
import com.example.santuracademy.practice.PracticeFeedbackEvaluator
import com.example.santuracademy.practice.PracticeFeedbackMessage
import com.example.santuracademy.practice.PracticeGoal
import com.example.santuracademy.practice.PracticeGoalFactory
import com.example.santuracademy.practice.PracticeInstrumentSnapshot
import com.example.santuracademy.practice.PracticeReadinessReport
import com.example.santuracademy.practice.PracticeSelfAssessment
import com.example.santuracademy.practice.PracticeSessionStatus
import com.example.santuracademy.practice.PracticeSessionSummary
import com.example.santuracademy.practice.PracticeSessionUiState
import com.example.santuracademy.progress.LearnerMilestone
import com.example.santuracademy.progress.LearningHistoryEntry
import com.example.santuracademy.progress.LessonCompletionRecord
import com.example.santuracademy.progress.LessonExecutionState
import com.example.santuracademy.progress.LessonRuntimeProgress
import com.example.santuracademy.progress.PracticeSessionRecord
import com.example.santuracademy.progress.ProgressSummary
import com.example.santuracademy.recognition.AudioRecognitionSnapshot
import com.example.santuracademy.recognition.RecognitionMappingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class LessonActivityUiState(
    val overview: TrackTailoredLessonOverview? = null,
    val assessmentCheck: AssessmentResult? = null,
    val studiedRecorded: Boolean = false
)

/**
 * Phase 2-D UI state combining data-driven [InstrumentTargetProfile], selected string position,
 * live frequency measurement from Phase 2-B/2-C, and pure-Kotlin [TuningAssessmentResult].
 */
data class TuningFoundationUiState(
    val targetProfile: InstrumentTargetProfile? = null,
    val selectedPositionId: String? = null,
    val selectedGroup: StringGroupTargetDefinition? = null,
    val selectedPosition: StringPositionTarget? = null,
    val measuredFrequencyHz: Double? = null,
    val measurementConfidence: Float = 0f,
    val measurementSourceLabelFa: String = "میکروفون غیرفعال",
    val toleranceCents: Double = 10.0,
    val assessment: TuningAssessmentResult? = null,
    val recordingState: RecordingState = RecordingState.Idle,
    val permissionState: MicrophonePermissionState = MicrophonePermissionState.NOT_REQUESTED
)

/**
 * Explicit learner- and diagnostic-facing audio states for optional live analysis in Practice.
 */
enum class PracticeAudioDisplayState {
    PERMISSION_REQUIRED,
    PERMISSION_DENIED,
    PERMISSION_PERMANENTLY_DENIED,
    AUDIO_UNAVAILABLE,
    READY,
    STARTING,
    CAPTURING,
    ANALYZING,
    SILENCE_DETECTED,
    TOO_QUIET,
    EXCESSIVE_NOISE,
    CLIPPING,
    RELIABLE_FREQUENCY,
    UNRELIABLE_FREQUENCY,
    ERROR
}

/**
 * Immutable UI snapshot for the optional Phase 3-E live audio-analysis panel in Practice.
 * Strictly reports physical digital audio measurements and Hz estimates (zero Santur note claims).
 */
data class PracticeAudioUiState(
    val permissionState: MicrophonePermissionState = MicrophonePermissionState.NOT_REQUESTED,
    val recordingState: RecordingState = RecordingState.Idle,
    val displayState: PracticeAudioDisplayState = PracticeAudioDisplayState.PERMISSION_REQUIRED,
    val statusLabelFa: String = "نیاز به مجوز میکروفون",
    val statusDetailFa: String = "تحلیل زنده صدا کاملاً اختیاری و محلی است. بدون میکروفون نیز می‌توانید تمرین کنید.",
    val isCapturing: Boolean = false,
    val isHardwareAvailable: Boolean = true,
    val sampleRateHz: Int = 44100,
    val rmsAmplitude: Float = 0f,
    val peakAmplitude: Float = 0f,
    val rmsDbfs: Float? = null,
    val peakDbfs: Float? = null,
    val noiseFloorDbfs: Float? = null,
    val estimatedSnrDb: Float? = null,
    val clippingDetected: Boolean = false,
    val nearClippingDetected: Boolean = false,
    val silenceDetected: Boolean = false,
    val excessiveNoiseDetected: Boolean = false,
    val fundamentalFrequencyHz: Double? = null,
    val dominantFrequencyHz: Double? = null,
    val confidence: Float = 0f,
    val isFrequencyReliable: Boolean = false,
    val unreliabilityReason: AudioUnreliabilityReason = AudioUnreliabilityReason.INACTIVE,
    val unreliabilityMessageFa: String? = null,
    val experimentalOnsetCount: Int = 0,
    val experimentalEventStateLabelFa: String = "غیرفعال",
    val experimentalTrackedHz: Double? = null,
    // Phase 3-H: 4-Layer Audio Recognition & Validated Mapping fields (all backward-compatible defaults)
    val signalQualityStatus: SignalQualityStatus = SignalQualityStatus.SILENT,
    val signalQualityLabelFa: String = SignalQualityStatus.SILENT.labelFa,
    val signalStability: Float = 0f,
    val trackingState: RecognitionTrackingState = RecognitionTrackingState.IDLE,
    val trackingStateLabelFa: String = RecognitionTrackingState.IDLE.labelFa,
    val trackedFrequencyHz: Double? = null,
    val isFrequencyStableForMapping: Boolean = false,
    val mappingStatus: RecognitionMappingStatus = RecognitionMappingStatus.UNKNOWN_MAPPING,
    val mappingStatusHeadlineFa: String = "نگاشت موسیقایی تأیید نشده",
    val mappingStatusGuidanceFa: String = "برای تشخیص نت به پروفایل معتبر نیاز است",
    val validatedNoteNameFa: String? = null,
    val validatedGroupId: String? = null,
    val validatedKharakIndex: Int? = null,
    val validatedMappingConfidence: Float? = null,
    val recognitionSessionTag: String = "initial"
)

@OptIn(ExperimentalCoroutinesApi::class)
class SanturAcademyViewModel(
    private val container: AppContainer
) : ViewModel() {

    val allLearners: StateFlow<List<LearnerProfile>> =
        container.learnerProfileRepository.allLearners
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeLearner: StateFlow<LearnerProfile?> =
        container.learnerProfileRepository.activeLearner
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val availableInstruments: StateFlow<List<InstrumentProfile>> =
        container.instrumentProfileRepository.profiles
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val governedInstrumentProfiles: StateFlow<List<SanturInstrumentProfile>> =
        activeLearner.flatMapLatest { learner ->
            container.governedInstrumentProfileRepository.observeVisibleProfiles(learner?.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableTargetProfiles: StateFlow<List<InstrumentTargetProfile>> =
        container.instrumentTargetProfileRepository.targetProfiles
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeInstrument: StateFlow<InstrumentProfile?> = container.instrumentEngine.activeProfile

    val activeGovernedInstrumentProfile: StateFlow<SanturInstrumentProfile?> =
        combine(governedInstrumentProfiles, activeLearner, activeInstrument) { profiles, learner, engineProfile ->
            val targetId = learner?.selectedInstrumentProfileId
                ?: engineProfile?.profileId
                ?: BuiltInSanturProfiles.GENERIC_9_KHARAK_ID
            profiles.firstOrNull { it.profileId == targetId }
                ?: profiles.firstOrNull { it.profileId == BuiltInSanturProfiles.GENERIC_9_KHARAK_ID }
                ?: profiles.firstOrNull()
                // The audio pipeline must never receive a null profile while built-ins are seeding.
                // This canonical fallback is DRAFT/PENDING and has no musical mapping.
                ?: BuiltInSanturProfiles.genericNineKharakProfile()
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            BuiltInSanturProfiles.genericNineKharakProfile()
        )

    val activeTargetProfile: StateFlow<InstrumentTargetProfile?> =
        combine(availableTargetProfiles, activeInstrument) { targets, instrument ->
            val instrumentId = instrument?.profileId
            targets.firstOrNull { it.instrumentId == instrumentId } ?: targets.firstOrNull()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val audioRecordingState: StateFlow<RecordingState> = container.audioEngine.recordingState
    val audioSignalDiagnostics: StateFlow<SignalDiagnostics> = container.audioEngine.signalDiagnostics
    val audioFrequencyAnalysis: StateFlow<FrequencyAnalysisResult> = container.audioEngine.frequencyAnalysis
    val audioEventState: StateFlow<AudioEventEngineState> = container.audioEngine.eventEngineState
    val audioPermissionState: StateFlow<MicrophonePermissionState> = container.audioEngine.permissionState

    private val _audioRecognitionSnapshot = MutableStateFlow(AudioRecognitionSnapshot.inactive())
    val audioRecognitionSnapshot: StateFlow<AudioRecognitionSnapshot> = _audioRecognitionSnapshot.asStateFlow()

    private val basePracticeAudioUiState: StateFlow<PracticeAudioUiState> = combine(
        audioRecordingState,
        audioPermissionState,
        audioSignalDiagnostics,
        audioFrequencyAnalysis,
        audioEventState
    ) { recording, permission, diagnostics, frequency, events ->
        val primaryInput = container.audioEngine.getAvailableInputSources().firstOrNull()
        buildPracticeAudioUiState(
            recordingState = recording,
            permissionState = permission,
            diagnostics = diagnostics,
            frequency = frequency,
            events = events,
            isHardwareAvailable = primaryInput?.isHardwareAvailable ?: true,
            fallbackSampleRateHz = primaryInput?.preferredSampleRateHz ?: 44100
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PracticeAudioUiState())

    val practiceAudioUiState: StateFlow<PracticeAudioUiState> = combine(
        basePracticeAudioUiState,
        audioRecognitionSnapshot
    ) { base, recognition ->
        val validated = recognition.validatedMatch
        base.copy(
            signalQualityStatus = if (base.isCapturing) recognition.signalQuality.status else SignalQualityStatus.SILENT,
            signalQualityLabelFa = if (base.isCapturing) recognition.signalQuality.status.labelFa else "در حال شنیدن",
            signalStability = if (base.isCapturing) recognition.signalQuality.signalStability else 0f,
            trackingState = if (base.isCapturing) recognition.tracking.state else RecognitionTrackingState.IDLE,
            trackingStateLabelFa = if (base.isCapturing) recognition.tracking.state.labelFa else RecognitionTrackingState.IDLE.labelFa,
            trackedFrequencyHz = if (base.isCapturing) recognition.tracking.trackedFrequencyHz else null,
            isFrequencyStableForMapping = base.isCapturing && recognition.tracking.isStableForMapping,
            mappingStatus = recognition.mappingStatus,
            mappingStatusHeadlineFa = recognition.mappingStatusHeadlineFa,
            mappingStatusGuidanceFa = recognition.mappingStatusGuidanceFa,
            validatedNoteNameFa = if (base.isCapturing && recognition.isNoteRecognitionAvailable) validated?.noteNameFa else null,
            validatedGroupId = if (base.isCapturing && recognition.isNoteRecognitionAvailable) validated?.groupId else null,
            validatedKharakIndex = if (base.isCapturing && recognition.isNoteRecognitionAvailable) validated?.kharakIndex else null,
            validatedMappingConfidence = if (base.isCapturing && recognition.isNoteRecognitionAvailable) validated?.confidence else null,
            recognitionSessionTag = recognition.sessionTag
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PracticeAudioUiState())

    val lessonSession: StateFlow<LessonSessionSnapshot?> = container.lessonEngine.sessionState
    val practiceUiState: StateFlow<PracticeSessionUiState> = container.practiceSessionController.uiState
    val metronomeUiState: StateFlow<MetronomeUiState> = container.metronomeEngine.uiState

    val practiceFeedbackMessages: StateFlow<List<PracticeFeedbackMessage>> =
        combine(practiceUiState, practiceAudioUiState) { practice, audio ->
            PracticeFeedbackEvaluator.evaluate(
                practiceState = practice,
                audioInput = PracticeAudioFeedbackInput(
                    isCapturing = audio.isCapturing,
                    isHardwareAvailable = audio.isHardwareAvailable,
                    silenceDetected = audio.silenceDetected,
                    tooQuietDetected = audio.displayState == PracticeAudioDisplayState.TOO_QUIET,
                    excessiveNoiseDetected = audio.excessiveNoiseDetected,
                    clippingDetected = audio.clippingDetected,
                    nearClippingDetected = audio.nearClippingDetected,
                    isFrequencyReliable = audio.isFrequencyReliable,
                    fundamentalFrequencyHz = audio.fundamentalFrequencyHz,
                    unreliabilityReason = audio.unreliabilityReason,
                    experimentalEventCount = practice.audioSummary.experimentalCandidateEventCount
                )
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTuningPositionId = MutableStateFlow<String?>(null)
    private val _tuningToleranceCents = MutableStateFlow(container.tuningAssessmentEngine.defaultConfig.inTuneToleranceCents)

    private val tuningSelectionFlow = combine(
        activeTargetProfile,
        _selectedTuningPositionId,
        _tuningToleranceCents
    ) { profile, selectedId, tolerance ->
        Triple(profile, selectedId, tolerance)
    }

    private val tuningAudioFlow = combine(
        audioRecordingState,
        audioPermissionState,
        audioFrequencyAnalysis,
        audioEventState
    ) { recording, permission, freq, eventState ->
        TuningAudioSnapshot(recording, permission, freq, eventState)
    }

    val tuningFoundationUiState: StateFlow<TuningFoundationUiState> =
        combine(tuningSelectionFlow, tuningAudioFlow) { (profile, selectedId, tolerance), audio ->
            val resolvedPosition = profile?.let { p ->
                selectedId?.let { p.findPositionById(it) } ?: p.allPositions().firstOrNull()
            }
            val resolvedGroup = if (profile != null && resolvedPosition != null) {
                profile.findGroupById(resolvedPosition.groupId)
            } else {
                null
            }

            val isCapturing = audio.recordingState is RecordingState.Capturing
            val trackedHz = audio.eventState.trackingSnapshot.trackedFrequencyHz
            val trackedConfidence = audio.eventState.trackingSnapshot.trackingConfidence
            val frameHz = audio.frequencyAnalysis.estimatedFrequencyHz
            val frameConfidence = audio.frequencyAnalysis.confidence

            val (measuredHz, confidence, sourceLabelFa) = when {
                !isCapturing -> Triple(null, 0f, "میکروفون غیرفعال")
                trackedHz != null -> Triple(trackedHz, trackedConfidence, "ردیاب زمانی فرکانس")
                frameHz != null -> Triple(frameHz, frameConfidence, "تحلیل‌گر فرکانس پایه")
                else -> Triple(null, frameConfidence, "در انتظار سیگنال معتبر")
            }

            val assessment = if (profile != null && resolvedPosition != null) {
                val effectiveValidationState = resolveEffectiveValidationState(
                    profileStatus = profile.validationStatus,
                    positionStatus = resolvedPosition.validationStatus
                )
                container.tuningAssessmentEngine.assess(
                    input = TuningAssessmentInput(
                        measuredFrequencyHz = measuredHz,
                        measurementConfidence = confidence,
                        targetFrequencyHz = resolvedPosition.targetFrequencyHz,
                        targetValidationState = effectiveValidationState,
                        positionId = resolvedPosition.positionId
                    ),
                    config = container.tuningAssessmentEngine.defaultConfig.copy(
                        inTuneToleranceCents = tolerance
                    )
                )
            } else {
                null
            }

            TuningFoundationUiState(
                targetProfile = profile,
                selectedPositionId = resolvedPosition?.positionId,
                selectedGroup = resolvedGroup,
                selectedPosition = resolvedPosition,
                measuredFrequencyHz = measuredHz,
                measurementConfidence = confidence,
                measurementSourceLabelFa = sourceLabelFa,
                toleranceCents = tolerance,
                assessment = assessment,
                recordingState = audio.recordingState,
                permissionState = audio.permissionState
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TuningFoundationUiState())

    val parentDashboardState: StateFlow<ParentDashboardState> =
        container.parentDashboardService.observeParentDashboard()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ParentDashboardState(emptyList()))

    val activeProgressSummary: StateFlow<ProgressSummary?> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(null)
            else container.progressEngine.observeProgressSummary(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeCompletions: StateFlow<List<LessonCompletionRecord>> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(emptyList())
            else container.progressRepository.observeLessonCompletions(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeRuntimeProgress: StateFlow<List<LessonRuntimeProgress>> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(emptyList())
            else container.progressRepository.observeLessonRuntimeProgress(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePracticeSessions: StateFlow<List<PracticeSessionRecord>> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(emptyList())
            else container.progressRepository.observePracticeSessions(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeHistory: StateFlow<List<LearningHistoryEntry>> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(emptyList())
            else container.progressRepository.observeLearningHistory(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeMilestones: StateFlow<List<LearnerMilestone>> =
        activeLearner.flatMapLatest { learner ->
            if (learner == null) flowOf(emptyList())
            else container.progressRepository.observeMilestones(learner.learnerId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _learningPath = MutableStateFlow<LearningPathSnapshot?>(null)
    val learningPath: StateFlow<LearningPathSnapshot?> = _learningPath.asStateFlow()

    val nextUnlockedLessonIdForPractice: StateFlow<String?> =
        combine(_learningPath, practiceUiState) { path, practice ->
            resolveNextUnlockedLessonId(path, practice.linkedLessonId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedLessonOverview = MutableStateFlow<TrackTailoredLessonOverview?>(null)
    val selectedLessonOverview: StateFlow<TrackTailoredLessonOverview?> = _selectedLessonOverview.asStateFlow()

    private val _lessonOverviewErrorFa = MutableStateFlow<String?>(null)
    val lessonOverviewErrorFa: StateFlow<String?> = _lessonOverviewErrorFa.asStateFlow()

    private val _lessonRunnerErrorFa = MutableStateFlow<String?>(null)
    val lessonRunnerErrorFa: StateFlow<String?> = _lessonRunnerErrorFa.asStateFlow()

    private val _lessonActivityState = MutableStateFlow(LessonActivityUiState())
    val lessonActivityState: StateFlow<LessonActivityUiState> = _lessonActivityState.asStateFlow()

    private val _statusMessageFa = MutableStateFlow<String?>(null)
    val statusMessageFa: StateFlow<String?> = _statusMessageFa.asStateFlow()

    private var lastSyncedAudioOnsetCount: Int = 0
    private var lastSyncedQualityWarningFa: String? = null
    private var wasAudioCapturingInPractice: Boolean = false

    init {
        viewModelScope.launch {
            container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
            container.instrumentProfileRepository.loadAllProfiles()
            container.instrumentTargetProfileRepository.loadAllProfiles()
            val persistedSelection = container.governedInstrumentProfileRepository.getPersistedSelectedProfileId()
            if (!persistedSelection.isNullOrBlank()) {
                container.instrumentEngine.loadProfile(persistedSelection)
            } else {
                container.instrumentEngine.loadDefaultProfile()
            }
        }

        // Keep active instrument and real stored learning path reactively synced with Room changes
        viewModelScope.launch {
            activeLearner.collectLatest { learner ->
                if (learner != null) {
                    container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
                    container.instrumentEngine.loadProfile(learner.selectedInstrumentProfileId)
                    container.governedInstrumentProfileRepository.setPersistedSelectedProfileId(
                        learner.selectedInstrumentProfileId
                    )
                    combine(
                        container.progressRepository.observeLessonCompletions(learner.learnerId),
                        container.progressRepository.observeLessonRuntimeProgress(learner.learnerId)
                    ) { completions, runtime -> completions to runtime }.collectLatest {
                        _learningPath.value = container.learningEngine.getLearningPath(learner)
                    }
                } else {
                    val persistedSelection = container.governedInstrumentProfileRepository.getPersistedSelectedProfileId()
                    if (!persistedSelection.isNullOrBlank()) {
                        container.instrumentEngine.loadProfile(persistedSelection)
                    } else {
                        container.instrumentEngine.loadDefaultProfile()
                    }
                    container.lessonEngine.clearActiveSession()
                    _learningPath.value = null
                }
            }
        }

        // Phase 3-H: Run 4-layer audio recognition off the Main Thread (Dispatchers.Default)
        // and guarantee clean resets on stop/profile-change so zero stale state ever leaks.
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                audioRecordingState,
                audioSignalDiagnostics,
                audioFrequencyAnalysis,
                activeGovernedInstrumentProfile
            ) { recording, diagnostics, frequency, profile ->
                RecognitionPipelineInput(recording, diagnostics, frequency, profile)
            }.collect { input ->
                val isCapturing = input.recordingState is RecordingState.Capturing
                if (!isCapturing) {
                    val current = _audioRecognitionSnapshot.value
                    if (current.profileId != input.profile?.profileId ||
                        current.profileVersion != input.profile?.version ||
                        current.tracking.historySize > 0 ||
                        current.tracking.trackedFrequencyHz != null
                    ) {
                        _audioRecognitionSnapshot.value = container.audioRecognitionEngine.resetSession(
                            newSessionTag = "idle_${System.nanoTime()}",
                            activeProfile = input.profile
                        )
                    }
                } else {
                    _audioRecognitionSnapshot.value = container.audioRecognitionEngine.processLiveFrameOutputs(
                        diagnostics = input.diagnostics,
                        frequencyResult = input.frequencyAnalysis,
                        profile = input.profile
                    )
                }
            }
        }

        // Lightweight, delta-based Phase 3-F audio observation forwarding (ZERO per-frame DB writes)
        viewModelScope.launch {
            practiceAudioUiState
                .map { audio ->
                    AudioObservationProjection(
                        isCapturing = audio.isCapturing,
                        displayState = audio.displayState,
                        silenceDetected = audio.silenceDetected,
                        excessiveNoiseDetected = audio.excessiveNoiseDetected,
                        clippingDetected = audio.clippingDetected,
                        isFrequencyReliable = audio.isFrequencyReliable,
                        reliableHz = audio.fundamentalFrequencyHz,
                        experimentalOnsetCount = audio.experimentalOnsetCount,
                        unreliabilityReason = audio.unreliabilityReason
                    )
                }
                .distinctUntilChanged()
                .collect { proj ->
                    val captureStarted = proj.isCapturing && !wasAudioCapturingInPractice
                    val captureStopped = !proj.isCapturing && wasAudioCapturingInPractice
                    wasAudioCapturingInPractice = proj.isCapturing

                    if (captureStarted) {
                        lastSyncedQualityWarningFa = null
                    }

                    if (!proj.isCapturing) {
                        if (captureStopped) {
                            lastSyncedQualityWarningFa = null
                            container.practiceSessionController.recordAudioSessionObservation(
                                isCapturing = false,
                                captureStopped = true
                            )
                        }
                        lastSyncedAudioOnsetCount = proj.experimentalOnsetCount
                        return@collect
                    }

                    val onsetDelta = if (proj.experimentalOnsetCount >= lastSyncedAudioOnsetCount) {
                        proj.experimentalOnsetCount - lastSyncedAudioOnsetCount
                    } else {
                        proj.experimentalOnsetCount
                    }
                    lastSyncedAudioOnsetCount = proj.experimentalOnsetCount

                    val currentWarning = when {
                        proj.clippingDetected -> "هشدار کیفیت صدا: کلیپینگ (اعوجاج ورودی)"
                        proj.excessiveNoiseDetected -> "هشدار کیفیت صدا: نویز محیط بالا"
                        proj.displayState == PracticeAudioDisplayState.TOO_QUIET -> "هشدار کیفیت صدا: سیگنال بسیار ضعیف"
                        else -> null
                    }
                    val warningToLog = if (currentWarning != null && currentWarning != lastSyncedQualityWarningFa) {
                        currentWarning
                    } else {
                        null
                    }
                    lastSyncedQualityWarningFa = currentWarning

                    val usableSignal = !proj.silenceDetected &&
                        !proj.clippingDetected &&
                        !proj.excessiveNoiseDetected &&
                        proj.displayState != PracticeAudioDisplayState.TOO_QUIET &&
                        proj.displayState != PracticeAudioDisplayState.STARTING

                    val unreliableFreq = !proj.isFrequencyReliable &&
                        proj.unreliabilityReason != AudioUnreliabilityReason.NONE &&
                        proj.unreliabilityReason != AudioUnreliabilityReason.INACTIVE

                    container.practiceSessionController.recordAudioSessionObservation(
                        isCapturing = true,
                        captureStarted = captureStarted,
                        captureStopped = false,
                        usableSignal = usableSignal,
                        reliableFrequency = proj.isFrequencyReliable && proj.reliableHz != null,
                        reliableFrequencyHz = if (proj.isFrequencyReliable) proj.reliableHz else null,
                        silence = proj.silenceDetected,
                        tooQuiet = proj.displayState == PracticeAudioDisplayState.TOO_QUIET,
                        excessiveNoise = proj.excessiveNoiseDetected,
                        clipping = proj.clippingDetected,
                        unreliableFrequency = unreliableFreq,
                        newExperimentalEventsDelta = onsetDelta,
                        newQualityWarningLabelFa = warningToLog
                    )
                }
        }
    }

    fun experienceConfigFor(learner: LearnerProfile?): TrackExperienceConfig =
        if (learner?.track == LearnerTrack.CHILD) {
            TrackExperienceConfig.forChild()
        } else {
            TrackExperienceConfig.forAdult()
        }

    fun getAudioCapabilityReport(): AudioEngineCapabilityReport =
        container.audioEngine.getCapabilityReport()

    fun getAudioInputSources(): List<AudioInputDescriptor> =
        container.audioEngine.getAvailableInputSources()

    fun getPracticeReadinessReport(): PracticeReadinessReport =
        container.practiceEngine.getReadinessReport()

    fun createLearnerProfile(
        displayName: String,
        track: LearnerTrack,
        instrumentProfileId: String,
        preferences: LearningPreferences,
        onCreated: (LearnerProfile) -> Unit
    ) {
        viewModelScope.launch {
            val resolvedInstrumentId = instrumentProfileId.ifBlank {
                container.instrumentProfileRepository.getDefaultProfile()?.profileId
                    ?: "iranian_santur_9_kharak"
            }
            val created = container.learnerProfileRepository.createLearner(
                displayName = displayName,
                track = track,
                selectedInstrumentProfileId = resolvedInstrumentId,
                preferences = preferences
            )
            container.progressEngine.recordProfileInitialized(created.learnerId, created.displayName)
            container.instrumentEngine.loadProfile(created.selectedInstrumentProfileId)
            _learningPath.value = container.learningEngine.getLearningPath(created)
            onCreated(created)
        }
    }

    fun switchActiveLearner(learnerId: String) {
        viewModelScope.launch {
            clearTransientLearningAndPracticeState()
            container.learnerProfileRepository.setActiveLearner(learnerId)
        }
    }

    fun updateActiveLearnerPreferences(preferences: LearningPreferences) {
        val learner = activeLearner.value ?: return
        viewModelScope.launch {
            container.learnerProfileRepository.updatePreferences(learner.learnerId, preferences)
            _statusMessageFa.value = "تنظیمات مسیر «${learner.displayName}» ذخیره شد."
        }
    }

    fun updateActiveLearnerInstrument(profileId: String) {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
            var targetProfile = container.governedInstrumentProfileRepository.getProfileById(profileId)
            if (targetProfile == null) {
                container.governedInstrumentProfileRepository.ensureSystemProfilesSeeded()
                targetProfile = container.governedInstrumentProfileRepository.getProfileById(profileId)
            }
            if (learner != null) {
                container.learnerProfileRepository.updateSelectedInstrument(learner.learnerId, profileId)
            }
            container.governedInstrumentProfileRepository.setPersistedSelectedProfileId(profileId)
            container.instrumentEngine.loadProfile(profileId)
            resetRecognitionEngineSession("profile_change_$profileId", targetProfile)
            val snapshot = targetProfile?.toPracticeSnapshot()
            if (snapshot != null) {
                val practiceState = container.practiceSessionController.uiState.value
                val isMidSession = practiceState.status == PracticeSessionStatus.RUNNING ||
                    practiceState.status == PracticeSessionStatus.PAUSED
                container.practiceSessionController.notifyExternalInstrumentProfileChanged(snapshot)
                _statusMessageFa.value = if (isMidSession) {
                    "پروفایل ساز فعال ذخیره شد؛ تغییر برای نشست تمرین بعدی اعمال می‌شود تا نشست فعلی دچار خطا نشود."
                } else {
                    "پروفایل ساز فعال به‌روزرسانی شد."
                }
            } else {
                _statusMessageFa.value = "پروفایل ساز فعال به‌روزرسانی شد."
            }
        }
    }

    fun createCustomInstrumentProfile(
        nameFa: String,
        creatorNameFa: String,
        kharakCount: Int,
        stringsPerGroup: Int = 4,
        notesFa: String = "",
        selectImmediately: Boolean = true,
        onResult: (ProfileOperationResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
            val ownerId = learner?.learnerId ?: "local_device_owner"
            val resolvedCreator = creatorNameFa.ifBlank { learner?.displayName ?: "هنرجو" }
            val result = container.governedInstrumentProfileRepository.createUserCustomProfile(
                ownerLearnerId = ownerId,
                nameFa = nameFa,
                creatorNameFa = resolvedCreator,
                kharakCount = kharakCount,
                stringsPerGroup = stringsPerGroup,
                notesFa = notesFa
            )
            when (result) {
                is ProfileOperationResult.Success -> {
                    if (selectImmediately) {
                        updateActiveLearnerInstrument(result.profile.profileId)
                    }
                    _statusMessageFa.value = "پروفایل شخصی «${result.profile.nameFa}» ساخته شد (وضعیت: تأییدنشده)."
                }
                is ProfileOperationResult.Failure -> {
                    _statusMessageFa.value = result.reasonFa
                }
            }
            onResult(result)
        }
    }

    fun editUserInstrumentProfile(
        profileId: String,
        newNameFa: String,
        newCreatorNameFa: String,
        newKharakCount: Int,
        newStringsPerGroup: Int,
        newNotesFa: String = "",
        onResult: (ProfileOperationResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
            val existing = container.governedInstrumentProfileRepository.getProfileById(profileId)
            if (existing == null) {
                val fail = ProfileOperationResult.Failure("پروفایل مورد نظر یافت نشد.")
                _statusMessageFa.value = fail.reasonFa
                onResult(fail)
                return@launch
            }
            val updatedStructural = try {
                SanturStructuralSpecFactory.buildStandardDualSideLayout(
                    kharakCount = newKharakCount,
                    stringsPerGroup = newStringsPerGroup,
                    structuralSettings = existing.structuralSpec.structuralSettings.copy(
                        additionalNotesFa = newNotesFa.trim()
                    )
                )
            } catch (e: IllegalArgumentException) {
                val fail = ProfileOperationResult.Failure(e.message ?: "ساختار ساز نامعتبر است.")
                _statusMessageFa.value = fail.reasonFa
                onResult(fail)
                return@launch
            }

            // Keep only mapping entries whose groupId still exists in the updated structural layout
            val validGroupIds = updatedStructural.stringGroups.map { it.groupId }.toSet()
            val prunedMapping = existing.musicalMapping?.let { mapping ->
                val keptSections = mapping.sections.mapNotNull { section ->
                    val keptEntries = section.entries.filter { it.groupId in validGroupIds }
                    if (keptEntries.isEmpty()) null else section.copy(entries = keptEntries)
                }
                if (keptSections.isEmpty()) null else mapping.copy(sections = keptSections)
            }

            val result = container.governedInstrumentProfileRepository.updateUserProfile(
                profileId = profileId,
                requestingLearnerId = learner?.learnerId,
                newNameFa = newNameFa,
                newCreatorNameFa = newCreatorNameFa,
                newStructuralSpec = updatedStructural,
                newMusicalMapping = prunedMapping,
                editReasonFa = "ویرایش ساختار پروفایل شخصی؛ نسخه جدید ایجاد شد و اعتبار قبلی باطل گردید."
            )
            when (result) {
                is ProfileOperationResult.Success -> {
                    if (learner?.selectedInstrumentProfileId == profileId) {
                        container.instrumentEngine.loadProfile(profileId)
                        container.practiceSessionController.notifyExternalInstrumentProfileChanged(
                            result.profile.toPracticeSnapshot()
                        )
                    }
                    _statusMessageFa.value =
                        "نسخه ${result.profile.version} پروفایل «${result.profile.nameFa}» ذخیره شد (نیازمند اعتبارسنجی مجدد)."
                }
                is ProfileOperationResult.Failure -> {
                    _statusMessageFa.value = result.reasonFa
                }
            }
            onResult(result)
        }
    }

    fun addOrUpdateDraftMappingEntry(
        profileId: String,
        groupId: String,
        musicalLabelFa: String,
        expectedFrequencyHz: Double?,
        onResult: (ProfileOperationResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
            val existing = container.governedInstrumentProfileRepository.getProfileById(profileId)
            if (existing == null) {
                val fail = ProfileOperationResult.Failure("پروفایل مورد نظر یافت نشد.")
                _statusMessageFa.value = fail.reasonFa
                onResult(fail)
                return@launch
            }
            val group = existing.structuralSpec.stringGroups.firstOrNull { it.groupId == groupId }
            if (group == null) {
                val fail = ProfileOperationResult.Failure("گروه سیمی انتخاب‌شده در این پروفایل وجود ندارد.")
                _statusMessageFa.value = fail.reasonFa
                onResult(fail)
                return@launch
            }
            val slotId = if (group.side.name.startsWith("LEFT")) "${group.groupId}_SEFID" else "${group.groupId}_ZARD"
            val newEntry = MusicalMappingEntrySpec(
                entryId = "entry_${groupId.lowercase()}",
                groupId = groupId,
                slotId = slotId,
                expectedFrequencyHz = expectedFrequencyHz,
                musicalLabelFa = musicalLabelFa.trim().ifBlank { null },
                validationStatus = ExpertValidationStatus.DRAFT,
                validatedProfileVersion = null,
                provenance = null
            )
            val currentMapping = existing.musicalMapping ?: InstrumentMusicalMapping(
                mappingId = "mapping_${existing.profileId}",
                tuningSystemLabelFa = "پیش‌نویس نگاشت شخصی (تأییدنشده)",
                sections = emptyList(),
                notesFa = "نگاشت ثبت‌شده توسط کاربر تا پیش از تأیید متخصص غیرمعتبر است."
            )
            val sectionId = "user_draft_section"
            val existingSection = currentMapping.sections.firstOrNull { it.sectionId == sectionId }
            val updatedEntries = (existingSection?.entries.orEmpty().filterNot { it.groupId == groupId }) + newEntry
            val updatedSection = MusicalMappingSectionSpec(
                sectionId = sectionId,
                titleFa = "بخش نگاشت شخصی (تأییدنشده)",
                scope = ValidationScope.MUSICAL_MAPPING_PARTIAL,
                entries = updatedEntries,
                validationStatus = ExpertValidationStatus.DRAFT,
                validatedProfileVersion = null,
                provenance = null
            )
            val updatedMapping = currentMapping.copy(
                sections = currentMapping.sections.filterNot { it.sectionId == sectionId } + updatedSection
            )
            val result = container.governedInstrumentProfileRepository.updateUserProfile(
                profileId = profileId,
                requestingLearnerId = learner?.learnerId,
                newNameFa = existing.nameFa,
                newCreatorNameFa = existing.creatorNameFa,
                newStructuralSpec = existing.structuralSpec,
                newMusicalMapping = updatedMapping,
                editReasonFa = "افزودن/ویرایش پیش‌نویس نگاشت برای $groupId (تأییدنشده)"
            )
            when (result) {
                is ProfileOperationResult.Success -> {
                    _statusMessageFa.value = "پیش‌نویس نگاشت ثبت شد (تأییدنشده • نسخه ${result.profile.version})."
                }
                is ProfileOperationResult.Failure -> {
                    _statusMessageFa.value = result.reasonFa
                }
            }
            onResult(result)
        }
    }

    fun submitInstrumentProfileForExpertValidation(profileId: String) {
        viewModelScope.launch {
            val existing = container.governedInstrumentProfileRepository.getProfileById(profileId) ?: return@launch
            var updatedProfile = existing
            val scopes = buildList {
                add(ValidationScope.STRUCTURAL_SPEC)
                if (existing.musicalMapping?.sections?.isNotEmpty() == true) {
                    add(ValidationScope.MUSICAL_MAPPING_FULL)
                }
            }
            for (scope in scopes) {
                when (
                    val transition = InstrumentProfileValidationService.submitForExpertValidation(
                        profile = updatedProfile,
                        scope = scope
                    )
                ) {
                    is ValidationActionResult.Rejected -> {
                        _statusMessageFa.value = transition.reasonFa
                        return@launch
                    }
                    is ValidationActionResult.Success -> updatedProfile = transition.updatedProfile
                }
            }
            when (val saved = container.governedInstrumentProfileRepository.saveGovernedProfile(updatedProfile)) {
                is ProfileOperationResult.Success ->
                    _statusMessageFa.value = "دامنه‌های ساختاری و نگاشت موجود برای بررسی متخصص ثبت شدند؛ هیچ‌کدام هنوز تأییدشده نیستند."
                is ProfileOperationResult.Failure -> _statusMessageFa.value = saved.reasonFa
            }
        }
    }

    fun approveInstrumentProfileValidation(
        profileId: String,
        scope: ValidationScope,
        expertName: String,
        expertRole: String,
        sourceTitle: String,
        sourceReference: String,
        notesFa: String,
        targetSectionId: String? = null
    ) {
        viewModelScope.launch {
            val existing = container.governedInstrumentProfileRepository.getProfileById(profileId) ?: return@launch
            val now = System.currentTimeMillis()
            val provenance = ValidationProvenance(
                sourceTitleFa = sourceTitle,
                sourceReference = sourceReference,
                expertName = expertName,
                expertRoleFa = expertRole,
                validatedProfileVersion = existing.version,
                validatedAtEpochMs = now,
                validationScope = scope,
                notesFa = notesFa
            )
            when (
                val result = InstrumentProfileValidationService.applyExpertValidation(
                    profile = existing,
                    scope = scope,
                    provenance = provenance,
                    targetSectionId = targetSectionId,
                    nowEpochMs = now
                )
            ) {
                is ValidationActionResult.Rejected -> _statusMessageFa.value = result.reasonFa
                is ValidationActionResult.Success -> {
                    when (val saved = container.governedInstrumentProfileRepository.saveGovernedProfile(result.updatedProfile)) {
                        is ProfileOperationResult.Success ->
                            _statusMessageFa.value = "نتیجه بررسی دامنه «${scope.labelFa}» برای نسخه ${existing.version} ثبت شد؛ شناسنامه واردشده مستقلاً احراز هویت نشده است."
                        is ProfileOperationResult.Failure -> _statusMessageFa.value = saved.reasonFa
                    }
                }
            }
        }
    }

    fun rejectInstrumentProfileValidation(
        profileId: String,
        scope: ValidationScope,
        expertName: String,
        reasonFa: String,
        targetSectionId: String? = null
    ) {
        viewModelScope.launch {
            val existing = container.governedInstrumentProfileRepository.getProfileById(profileId) ?: return@launch
            when (
                val result = InstrumentProfileValidationService.rejectProfileOrSection(
                    profile = existing,
                    scope = scope,
                    expertName = expertName,
                    reasonFa = reasonFa,
                    targetSectionId = targetSectionId
                )
            ) {
                is ValidationActionResult.Rejected -> _statusMessageFa.value = result.reasonFa
                is ValidationActionResult.Success -> {
                    when (val saved = container.governedInstrumentProfileRepository.saveGovernedProfile(result.updatedProfile)) {
                        is ProfileOperationResult.Success ->
                            _statusMessageFa.value = "رد دامنه «${scope.labelFa}» با علت و سابقه ممیزی ثبت شد."
                        is ProfileOperationResult.Failure -> _statusMessageFa.value = saved.reasonFa
                    }
                }
            }
        }
    }

    fun deleteUserInstrumentProfile(
        profileId: String,
        onResult: (ProfileDeleteResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
            val result = container.governedInstrumentProfileRepository.deleteUserProfile(
                profileId = profileId,
                requestingLearnerId = learner?.learnerId
            )
            when (result) {
                is ProfileDeleteResult.Deleted -> {
                    if (learner?.selectedInstrumentProfileId == profileId) {
                        updateActiveLearnerInstrument(BuiltInSanturProfiles.GENERIC_9_KHARAK_ID)
                    }
                    _statusMessageFa.value = "پروفایل شخصی با موفقیت حذف شد."
                }
                is ProfileDeleteResult.Blocked -> {
                    _statusMessageFa.value = result.reasonFa
                }
            }
            onResult(result)
        }
    }

    fun deleteLearner(learnerId: String) {
        viewModelScope.launch {
            if (activeLearner.value?.learnerId == learnerId) {
                clearTransientLearningAndPracticeState()
            }
            container.governedInstrumentProfileRepository.deleteAllUserProfilesForLearner(learnerId)
            container.progressRepository.clearProgressForLearner(learnerId)
            container.learnerProfileRepository.deleteLearner(learnerId)
            _statusMessageFa.value = "نمایه هنرجو از حافظه محلی حذف شد."
        }
    }

    fun loadLessonOverview(lessonId: String) {
        viewModelScope.launch {
            val learner = activeLearner.value ?: return@launch
            _lessonOverviewErrorFa.value = null
            val overview = container.learningEngine.getLessonOverview(learner, lessonId)
            _selectedLessonOverview.value = overview
            if (overview == null) {
                _lessonOverviewErrorFa.value = "درس مورد نظر در کاتالوگ آموزشی یافت نشد."
            }
            val assessmentCheck = overview?.lesson?.let {
                container.practiceEngine.checkLessonCompatibility(it)
            }
            _lessonActivityState.value = LessonActivityUiState(
                overview = overview,
                assessmentCheck = assessmentCheck,
                studiedRecorded = false
            )
        }
    }

    // ---- Phase 3-A Lesson Engine Controls ----

    fun openLessonRunner(lessonId: String, autoResumeIfPaused: Boolean = true) {
        viewModelScope.launch {
            val learner = activeLearner.value ?: return@launch
            _lessonRunnerErrorFa.value = null
            val loaded = container.lessonEngine.loadLesson(
                learner = learner,
                lessonId = lessonId,
                autoStartIfNotStarted = true
            )
            when (loaded) {
                is LessonTransitionResult.Success -> {
                    if (autoResumeIfPaused && loaded.snapshot.state == LessonExecutionState.PAUSED) {
                        container.lessonEngine.resumeLesson()
                    }
                    _learningPath.value = container.learningEngine.getLearningPath(learner)
                }
                is LessonTransitionResult.InvalidTransition -> {
                    container.lessonEngine.clearActiveSession()
                    _lessonRunnerErrorFa.value = loaded.messageFa
                }
            }
        }
    }

    fun startLessonSession() {
        viewModelScope.launch {
            container.lessonEngine.startLesson()
            refreshLearningPath()
        }
    }

    fun pauseLessonSession() {
        viewModelScope.launch {
            container.lessonEngine.pauseLesson()
            refreshLearningPath()
        }
    }

    fun resumeLessonSession() {
        viewModelScope.launch {
            container.lessonEngine.resumeLesson()
            refreshLearningPath()
        }
    }

    fun completeCurrentLessonActivity() {
        viewModelScope.launch {
            container.lessonEngine.completeCurrentActivity()
            refreshLearningPath()
        }
    }

    fun incrementLessonRepetition() {
        viewModelScope.launch {
            container.lessonEngine.recordRepetition(1)
            refreshLearningPath()
        }
    }

    fun selectLessonReflection(optionType: ReflectionOptionType) {
        viewModelScope.launch {
            container.lessonEngine.selectReflection(optionType)
            refreshLearningPath()
        }
    }

    fun nextLessonActivity() {
        viewModelScope.launch {
            container.lessonEngine.nextActivity()
            refreshLearningPath()
        }
    }

    fun previousLessonActivity() {
        viewModelScope.launch {
            container.lessonEngine.previousActivity()
            refreshLearningPath()
        }
    }

    fun completeActiveLesson() {
        viewModelScope.launch {
            val result = container.lessonEngine.completeLesson()
            if (result is LessonTransitionResult.Success) {
                refreshLearningPath()
            }
        }
    }

    fun restartActiveLesson() {
        viewModelScope.launch {
            container.lessonEngine.restartLesson()
            refreshLearningPath()
        }
    }

    // ---- Phase 3-A + 3-D + 3-F Practice Experience Controls (Works Without Microphone) ----

    fun standalonePracticeGoalPresets(isChild: Boolean): List<PracticeGoal> =
        PracticeGoalFactory.standalonePresets(
            isChild = isChild,
            suggestedMeter = container.metronomeEngine.uiState.value.meter
        )

    fun configureStandalonePractice() {
        val isChild = activeLearner.value?.track == LearnerTrack.CHILD
        val defaultGroupId = activeInstrument.value?.stringGroups?.firstOrNull()?.groupId
        val activeSnapshot = activeGovernedInstrumentProfile.value?.toPracticeSnapshot()
        container.metronomeEngine.stop()
        resetAudioSessionSyncBaseline()
        val defaultGoal = PracticeGoalFactory.defaultStandaloneGoal(
            isChild = isChild,
            targetRepetitions = if (isChild) 3 else 4,
            recommendedDurationSeconds = if (isChild) 60 else 90,
            suggestedMeter = container.metronomeEngine.uiState.value.meter
        )
        container.practiceSessionController.configure(
            exerciseTitleFa = if (isChild) {
                "تمرین آزاد و آرام روی سنتور"
            } else {
                "نشست تمرین ساختارمند روی نمای افقی سنتور"
            },
            exerciseInstructionFa = if (isChild) {
                "یک خرک را روی نقشه سنتور انتخاب کن، در صورت نیاز مترونوم آرام را روشن کن و هر بار دکمه تکرار را بزن."
            } else {
                "جایگاه‌های سیمی دلخواه را روی نمای افقی انتخاب کنید، تمرین آهسته انجام دهید و تکرارها را بدون نیاز به میکروفون ثبت نمایید."
            },
            linkedLessonId = null,
            linkedActivityId = null,
            highlightedGroupIds = listOfNotNull(defaultGroupId),
            defaultSelectedGroupId = defaultGroupId,
            targetRepetitions = if (isChild) 3 else 4,
            recommendedDurationSeconds = if (isChild) 60 else 90,
            isChildMode = isChild,
            recommendedMeterName = container.metronomeEngine.uiState.value.meter.displayFa,
            goal = defaultGoal,
            instrumentSnapshot = activeSnapshot
        )
    }

    fun configureGuidedPracticeForActivity(lessonId: String, activityId: String) {
        viewModelScope.launch {
            val learner = activeLearner.value
            val isChild = learner?.track == LearnerTrack.CHILD
            val lesson = container.lessonContentRepository.getLessonById(lessonId)
            val activity = lesson?.resolvedActivities()?.firstOrNull { it.activityId == activityId }
            val fallbackGroupId = activeInstrument.value?.stringGroups?.firstOrNull()?.groupId
            val activeSnapshot = activeGovernedInstrumentProfile.value?.toPracticeSnapshot()
                ?: learner?.selectedInstrumentProfileId?.let {
                    container.governedInstrumentProfileRepository.getProfileById(it)?.toPracticeSnapshot()
                }

            if (activity != null) {
                container.metronomeEngine.stop()
                resetAudioSessionSyncBaseline()
                val suggestedMeter = inferSuggestedMeter(
                    lessonTitle = lesson.resolvedTitleFa(isChild),
                    activityTitle = activity.resolvedTitleFa(isChild),
                    activityInstruction = activity.resolvedInstructionFa(isChild)
                )
                if (suggestedMeter != null) {
                    container.metronomeEngine.setMeter(suggestedMeter)
                }
                val lessonGoal = PracticeGoalFactory.forLessonActivity(
                    lessonId = lessonId,
                    activityId = activityId,
                    activityTitleFa = activity.resolvedTitleFa(isChild),
                    activityInstructionFa = activity.resolvedInstructionFa(isChild),
                    activityType = activity.type,
                    targetRepetitions = activity.targetRepetitions.coerceAtLeast(1),
                    recommendedDurationSeconds = activity.recommendedDurationSeconds.coerceAtLeast(30),
                    suggestedMeter = suggestedMeter,
                    isChild = isChild
                )
                lessonGoal.suggestedMetronomeBpm?.let { container.metronomeEngine.setBpm(it) }
                container.practiceSessionController.configure(
                    exerciseTitleFa = activity.resolvedTitleFa(isChild),
                    exerciseInstructionFa = activity.resolvedInstructionFa(isChild),
                    linkedLessonId = lessonId,
                    linkedActivityId = activityId,
                    highlightedGroupIds = activity.targetStringGroupIds,
                    defaultSelectedGroupId = activity.targetStringGroupIds.firstOrNull() ?: fallbackGroupId,
                    targetRepetitions = activity.targetRepetitions.coerceAtLeast(1),
                    recommendedDurationSeconds = activity.recommendedDurationSeconds.coerceAtLeast(30),
                    isChildMode = isChild,
                    recommendedMeterName = suggestedMeter?.displayFa,
                    goal = lessonGoal,
                    instrumentSnapshot = activeSnapshot
                )
            } else {
                configureStandalonePractice()
            }
        }
    }

    fun selectPracticeGoal(goal: PracticeGoal) {
        container.metronomeEngine.stop()
        resetAudioSessionSyncBaseline()
        goal.suggestedMeter?.let { container.metronomeEngine.setMeter(it) }
        goal.suggestedMetronomeBpm?.let { container.metronomeEngine.setBpm(it) }
        container.practiceSessionController.selectPracticeGoal(goal)
    }

    fun selectPracticeStringGroup(groupId: String, fromVisualBoard: Boolean = false) {
        container.practiceSessionController.selectStringGroup(groupId, fromVisualBoard = fromVisualBoard)
    }

    fun nextPracticeGuidedStep() {
        container.practiceSessionController.nextGuidedStep()
    }

    fun previousPracticeGuidedStep() {
        container.practiceSessionController.previousGuidedStep()
    }

    fun selectPracticeSelfAssessment(assessment: PracticeSelfAssessment) {
        container.practiceSessionController.selectSelfAssessment(assessment)
    }

    fun startPracticeSession() {
        container.practiceSessionController.start()
    }

    fun pausePracticeSession() {
        container.practiceSessionController.pause()
        resetRecognitionEngineSession("practice_pause")
    }

    fun stopPracticeSession() {
        container.metronomeEngine.stop()
        viewModelScope.launch {
            container.audioEngine.stopCapture(lifecycleInterrupted = false)
            resetRecognitionEngineSession("practice_stop")
        }
        container.practiceSessionController.stopSession()
    }

    fun resumePracticeSession() {
        resetRecognitionEngineSession("practice_resume")
        container.practiceSessionController.resume()
    }

    fun syncPracticeTimer() {
        container.practiceSessionController.syncElapsedFromClock()
    }

    fun tickPracticeTimer() {
        container.practiceSessionController.tickOneSecond()
    }

    fun incrementPracticeRepetition() {
        container.practiceSessionController.incrementRepetition()
    }

    fun togglePracticeTimerEnabled() {
        container.practiceSessionController.toggleTimerEnabled()
    }

    fun retryPracticeSession() {
        container.metronomeEngine.stop()
        resetAudioSessionSyncBaseline()
        container.practiceSessionController.retrySession()
    }

    fun resetPracticeSession() {
        container.metronomeEngine.stop()
        resetAudioSessionSyncBaseline()
        container.practiceSessionController.reset()
    }

    fun applyAdaptiveRecommendation(action: AdaptiveRecommendationAction) {
        val currentPractice = container.practiceSessionController.uiState.value
        val summaryRec = currentPractice.completionSummary?.recommendation
        when (action) {
            AdaptiveRecommendationAction.REPEAT_SAME_GOAL -> {
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.REDUCE_TEMPO -> {
                val slowerBpm = summaryRec?.suggestedTempoBpm
                    ?: (container.metronomeEngine.uiState.value.bpm - 10).coerceAtLeast(40)
                setMetronomeBpm(slowerBpm)
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.SHORTEN_EXERCISE -> {
                val shorterReps = summaryRec?.suggestedRepetitions
                    ?: (currentPractice.targetRepetitions - 1).coerceAtLeast(2)
                container.practiceSessionController.adjustTargetRepetitions(shorterReps)
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.CONTINUE_SAME_TEMPO -> {
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.OPTIONAL_INCREASE_REPETITIONS -> {
                val increasedReps = summaryRec?.suggestedRepetitions
                    ?: (currentPractice.targetRepetitions + 1).coerceAtMost(12)
                container.practiceSessionController.adjustTargetRepetitions(increasedReps)
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.RETURN_TO_GUIDED_STEP -> {
                retryPracticeSession()
            }
            AdaptiveRecommendationAction.TAKE_SHORT_BREAK -> {
                stopPracticeSession()
                _statusMessageFa.value = "استراحت کوتاه انتخاب شد؛ هر زمان آماده بودید دوباره برگردید."
            }
            AdaptiveRecommendationAction.CONTINUE_NEXT_LESSON -> Unit
        }
    }

    fun startMetronome() {
        container.metronomeEngine.start()
        val m = container.metronomeEngine.uiState.value
        container.practiceSessionController.recordMetronomeEvent(
            isRunning = true,
            bpm = m.bpm,
            meter = m.meter,
            logTransitionEvent = true
        )
    }

    fun stopMetronome() {
        val wasRunning = container.metronomeEngine.uiState.value.isRunning
        container.metronomeEngine.stop()
        if (wasRunning) {
            val m = container.metronomeEngine.uiState.value
            container.practiceSessionController.recordMetronomeEvent(
                isRunning = false,
                bpm = m.bpm,
                meter = m.meter,
                logTransitionEvent = true
            )
        }
    }

    fun toggleMetronome() {
        val wasRunning = container.metronomeEngine.uiState.value.isRunning
        container.metronomeEngine.toggleRunning()
        val m = container.metronomeEngine.uiState.value
        if (m.isRunning != wasRunning) {
            container.practiceSessionController.recordMetronomeEvent(
                isRunning = m.isRunning,
                bpm = m.bpm,
                meter = m.meter,
                logTransitionEvent = true
            )
        }
    }

    fun setMetronomeBpm(bpm: Int) {
        container.metronomeEngine.setBpm(bpm)
        val m = container.metronomeEngine.uiState.value
        container.practiceSessionController.recordMetronomeEvent(
            isRunning = m.isRunning,
            bpm = m.bpm,
            meter = m.meter,
            logTransitionEvent = false
        )
    }

    fun adjustMetronomeBpm(delta: Int) {
        container.metronomeEngine.adjustBpm(delta)
        val m = container.metronomeEngine.uiState.value
        container.practiceSessionController.recordMetronomeEvent(
            isRunning = m.isRunning,
            bpm = m.bpm,
            meter = m.meter,
            logTransitionEvent = false
        )
    }

    fun setMetronomeMeter(meter: MetronomeMeter) {
        container.metronomeEngine.setMeter(meter)
        val m = container.metronomeEngine.uiState.value
        container.practiceSessionController.recordMetronomeEvent(
            isRunning = m.isRunning,
            bpm = m.bpm,
            meter = m.meter,
            logTransitionEvent = false
        )
    }

    fun toggleMetronomeSound() {
        container.metronomeEngine.toggleSound()
    }

    fun finishPracticeSession() {
        viewModelScope.launch {
            val learner = activeLearner.value
                ?: container.learnerProfileRepository.activeLearner.first()
                ?: return@launch
            val metronomeBeforeStop = container.metronomeEngine.uiState.value
            stopMetronome()
            container.audioEngine.stopCapture(lifecycleInterrupted = false)
            resetRecognitionEngineSession("practice_finish")

            val finished = container.practiceSessionController.finishIfNotSaved() ?: return@launch
            val duration = finished.elapsedSeconds.coerceAtLeast(0)
            val reps = finished.completedRepetitions.coerceAtLeast(0)
            val isChild = learner.track == LearnerTrack.CHILD
            val nextUnlockedId = resolveNextUnlockedLessonId(_learningPath.value, finished.linkedLessonId)
            val effectiveBpm = finished.lastMetronomeBpm ?: metronomeBeforeStop.bpm
            val effectiveMeter = finished.lastMetronomeMeter ?: metronomeBeforeStop.meter

            val recommendation = AdaptivePracticeRecommendationEngine.recommend(
                AdaptiveRecommendationInput(
                    goalReached = finished.isGoalReached,
                    confirmedRepetitions = reps,
                    targetRepetitions = finished.targetRepetitions,
                    durationSeconds = duration,
                    metronomeUsed = finished.metronomeUsedInSession,
                    metronomeBpm = if (finished.metronomeUsedInSession) effectiveBpm else null,
                    selfAssessment = finished.selectedSelfAssessment,
                    retryCount = finished.retryCount,
                    hasNextUnlockedLesson = nextUnlockedId != null,
                    isChildMode = isChild
                )
            )

            val lessonTitle = finished.linkedLessonId?.let { id ->
                _learningPath.value?.items?.firstOrNull { it.lesson.lessonId == id }
                    ?.lesson?.resolvedTitleFa(isChild)
            }
            val nowMs = System.currentTimeMillis()
            val summary = PracticeSessionSummary(
                sessionId = "ps_${UUID.randomUUID()}",
                startedAtEpochMs = finished.sessionStartedAtEpochMs ?: nowMs,
                endedAtEpochMs = finished.sessionEndedAtEpochMs ?: nowMs,
                lessonId = finished.linkedLessonId,
                lessonTitleFa = lessonTitle ?: finished.exerciseTitleFa,
                goal = finished.activeGoal,
                durationSeconds = duration,
                confirmedRepetitions = reps,
                targetRepetitions = finished.targetRepetitions,
                experimentalAudioEventCount = finished.audioSummary.experimentalCandidateEventCount,
                metronomeUsed = finished.metronomeUsedInSession,
                metronomeBpm = if (finished.metronomeUsedInSession) effectiveBpm else null,
                metronomeMeter = if (finished.metronomeUsedInSession) effectiveMeter else null,
                audioSummary = finished.audioSummary,
                selfAssessment = finished.selectedSelfAssessment,
                goalReached = finished.isGoalReached,
                completionStatus = finished.status,
                retryCount = finished.retryCount,
                recommendation = recommendation
            )
            container.practiceSessionController.attachCompletionSummary(summary)

            // Persist strictly summarized, privacy-safe session metadata in existing Room tables (zero raw audio).
            // The instrument snapshot is the one pinned when this session was configured, so editing or
            // deleting the profile afterwards can never rewrite what this session recorded (Phase 4-C).
            container.practiceEngine.logGuidedPracticeSession(
                learnerId = learner.learnerId,
                lessonId = finished.linkedLessonId,
                durationSeconds = duration,
                repetitionCount = reps,
                summaryFa = summary.toPersistedSummaryFa(isChild),
                instrumentSnapshot = finished.instrumentSnapshot
            )
            val assessmentText = finished.selectedSelfAssessment?.resolvedLabelFa(isChild)
            if (!assessmentText.isNullOrBlank()) {
                container.progressEngine.recordPracticeSelfAssessment(
                    learnerId = learner.learnerId,
                    exerciseTitleFa = finished.exerciseTitleFa,
                    assessmentLabelFa = assessmentText
                )
            }
            val activeSession = container.lessonEngine.sessionState.value
            if (finished.linkedLessonId != null &&
                activeSession?.lesson?.lessonId == finished.linkedLessonId &&
                activeSession.learnerId == learner.learnerId
            ) {
                container.lessonEngine.recordPracticeContribution(
                    activityId = finished.linkedActivityId,
                    addedSeconds = duration,
                    addedRepetitions = reps,
                    markActivityCompleted = true
                )
            }
            refreshLearningPath()
        }
    }

    private fun resetAudioSessionSyncBaseline() {
        lastSyncedAudioOnsetCount = practiceAudioUiState.value.experimentalOnsetCount
        lastSyncedQualityWarningFa = null
        resetRecognitionEngineSession("practice_reset")
    }

    private fun resetRecognitionEngineSession(
        reason: String,
        profileOverride: SanturInstrumentProfile? = activeGovernedInstrumentProfile.value
    ) {
        _audioRecognitionSnapshot.value = container.audioRecognitionEngine.resetSession(
            newSessionTag = "${reason}_${System.nanoTime()}",
            activeProfile = profileOverride
        )
    }

    private fun resolveNextUnlockedLessonId(
        path: LearningPathSnapshot?,
        linkedLessonId: String?
    ): String? {
        val items = path?.items.orEmpty()
        if (items.isEmpty()) return null
        if (linkedLessonId != null) {
            val currentIdx = items.indexOfFirst { it.lesson.lessonId == linkedLessonId }
            if (currentIdx >= 0 && currentIdx + 1 < items.size) {
                val nextItem = items[currentIdx + 1]
                return if (nextItem.isUnlocked) nextItem.lesson.lessonId else null
            }
            return null
        }
        return path?.nextRecommendedItem?.takeIf { it.isUnlocked }?.lesson?.lessonId
    }

    private fun inferSuggestedMeter(
        lessonTitle: String,
        activityTitle: String,
        activityInstruction: String
    ): MetronomeMeter? {
        val combined = "$lessonTitle $activityTitle $activityInstruction"
        return when {
            combined.contains("۶/۸") || combined.contains("6/8") -> MetronomeMeter.SIX_EIGHT
            combined.contains("۳/۴") || combined.contains("3/4") -> MetronomeMeter.THREE_FOUR
            combined.contains("۴/۴") || combined.contains("4/4") -> MetronomeMeter.FOUR_FOUR
            combined.contains("۲/۴") || combined.contains("2/4") -> MetronomeMeter.TWO_FOUR
            else -> null
        }
    }

    fun markSampleLessonStudied(lessonId: String) {
        viewModelScope.launch {
            val learner = activeLearner.value ?: return@launch
            val saved = container.learningEngine.markSampleLessonStudied(learner, lessonId)
            if (saved) {
                _learningPath.value = container.learningEngine.getLearningPath(learner)
                val updatedOverview = container.learningEngine.getLessonOverview(learner, lessonId)
                _selectedLessonOverview.value = updatedOverview
                _lessonActivityState.value = _lessonActivityState.value.copy(
                    overview = updatedOverview,
                    studiedRecorded = true
                )
                _statusMessageFa.value = "مطالعه درس در حافظه محلی ثبت شد."
            }
        }
    }

    fun logPlaceholderPracticeSession(lessonId: String? = null) {
        viewModelScope.launch {
            val learner = activeLearner.value ?: return@launch
            container.practiceEngine.logPlaceholderSession(
                learnerId = learner.learnerId,
                lessonId = lessonId,
                durationSeconds = 60,
                instrumentSnapshot = container.practiceSessionController.uiState.value.instrumentSnapshot
            )
            _statusMessageFa.value = "یک نشست تمرینی در تاریخچه محلی ثبت شد."
        }
    }

    fun updateMicrophonePermission(granted: Boolean) {
        container.audioEngine.updatePermissionGranted(granted)
        if (!granted) {
            resetRecognitionEngineSession("permission_denied")
        }
    }

    fun updateMicrophonePermissionState(state: MicrophonePermissionState) {
        container.audioEngine.updatePermissionState(state)
        if (state != MicrophonePermissionState.GRANTED) {
            resetRecognitionEngineSession("permission_${state.name.lowercase()}")
        }
    }

    fun startMicrophoneCalibration() {
        viewModelScope.launch {
            resetRecognitionEngineSession("calibration_start")
            container.audioEngine.requestStartCapture()
        }
    }

    fun stopMicrophoneCalibration(lifecycleInterrupted: Boolean = false) {
        viewModelScope.launch {
            container.audioEngine.stopCapture(lifecycleInterrupted = lifecycleInterrupted)
            resetRecognitionEngineSession("calibration_stop")
        }
    }

    fun retryMicrophoneCalibration() {
        viewModelScope.launch {
            container.audioEngine.stopCapture(lifecycleInterrupted = false)
            container.audioEngine.resetDiagnostics()
            resetRecognitionEngineSession("calibration_retry")
            container.audioEngine.requestStartCapture()
        }
    }

    fun startPracticeAudioAnalysis() {
        viewModelScope.launch {
            resetRecognitionEngineSession("practice_audio_start")
            container.audioEngine.requestStartCapture()
        }
    }

    fun stopPracticeAudioAnalysis(lifecycleInterrupted: Boolean = false) {
        viewModelScope.launch {
            container.audioEngine.stopCapture(lifecycleInterrupted = lifecycleInterrupted)
            resetRecognitionEngineSession("practice_audio_stop")
        }
    }

    fun selectTuningPosition(positionId: String) {
        _selectedTuningPositionId.value = positionId
    }

    fun updateTuningToleranceCents(toleranceCents: Double) {
        if (toleranceCents.isFinite() && toleranceCents > 0.0 && toleranceCents <= 200.0) {
            _tuningToleranceCents.value = toleranceCents
        }
    }

    fun clearStatusMessage() {
        _statusMessageFa.value = null
    }

    private fun clearTransientLearningAndPracticeState() {
        container.lessonEngine.clearActiveSession()
        container.metronomeEngine.stop()
        container.practiceSessionController.reset()
        viewModelScope.launch {
            container.audioEngine.stopCapture(lifecycleInterrupted = true)
            resetRecognitionEngineSession("learner_switch")
        }
        _selectedLessonOverview.value = null
        _lessonOverviewErrorFa.value = null
        _lessonRunnerErrorFa.value = null
        _lessonActivityState.value = LessonActivityUiState()
    }

    private fun SanturInstrumentProfile.toPracticeSnapshot(): PracticeInstrumentSnapshot =
        PracticeInstrumentSnapshot(
            profileId = profileId,
            profileNameFa = nameFa,
            profileVersion = version,
            category = category,
            validationStatus = overallValidationStatus
        )

    private suspend fun refreshLearningPath() {
        val learner = activeLearner.value ?: return
        _learningPath.value = container.learningEngine.getLearningPath(learner)
    }

    override fun onCleared() {
        super.onCleared()
        container.metronomeEngine.stop()
        resetRecognitionEngineSession("viewmodel_cleared")
        kotlinx.coroutines.runBlocking {
            runCatching { container.audioEngine.stopCapture(lifecycleInterrupted = true) }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SanturAcademyViewModel(container) as T
        }
    }

    private data class RecognitionPipelineInput(
        val recordingState: RecordingState,
        val diagnostics: SignalDiagnostics,
        val frequencyAnalysis: FrequencyAnalysisResult,
        val profile: SanturInstrumentProfile?
    )

    private data class TuningAudioSnapshot(
        val recordingState: RecordingState,
        val permissionState: MicrophonePermissionState,
        val frequencyAnalysis: FrequencyAnalysisResult,
        val eventState: AudioEventEngineState
    )

    private data class AudioObservationProjection(
        val isCapturing: Boolean,
        val displayState: PracticeAudioDisplayState,
        val silenceDetected: Boolean,
        val excessiveNoiseDetected: Boolean,
        val clippingDetected: Boolean,
        val isFrequencyReliable: Boolean,
        val reliableHz: Double?,
        val experimentalOnsetCount: Int,
        val unreliabilityReason: AudioUnreliabilityReason
    )

    companion object {
        /**
         * Maps data-layer [TargetValidationStatus] into pure assessment-layer
         * [TuningTargetValidationState]. A position can only be [TuningTargetValidationState.VERIFIED]
         * when BOTH the profile and the position itself are explicitly verified.
         */
        fun resolveEffectiveValidationState(
            profileStatus: TargetValidationStatus,
            positionStatus: TargetValidationStatus
        ): TuningTargetValidationState {
            val effective = when {
                profileStatus == TargetValidationStatus.REJECTED ||
                    positionStatus == TargetValidationStatus.REJECTED -> TargetValidationStatus.REJECTED
                profileStatus == TargetValidationStatus.INCOMPLETE ||
                    positionStatus == TargetValidationStatus.INCOMPLETE -> TargetValidationStatus.INCOMPLETE
                profileStatus == TargetValidationStatus.PENDING_EXPERT_VALIDATION ||
                    positionStatus == TargetValidationStatus.PENDING_EXPERT_VALIDATION ->
                    TargetValidationStatus.PENDING_EXPERT_VALIDATION
                else -> TargetValidationStatus.VERIFIED
            }
            return when (effective) {
                TargetValidationStatus.PENDING_EXPERT_VALIDATION -> TuningTargetValidationState.PENDING_EXPERT_VALIDATION
                TargetValidationStatus.VERIFIED -> TuningTargetValidationState.VERIFIED
                TargetValidationStatus.REJECTED -> TuningTargetValidationState.REJECTED
                TargetValidationStatus.INCOMPLETE -> TuningTargetValidationState.INCOMPLETE
            }
        }

        fun buildPracticeAudioUiState(
            recordingState: RecordingState,
            permissionState: MicrophonePermissionState,
            diagnostics: SignalDiagnostics,
            frequency: FrequencyAnalysisResult,
            events: AudioEventEngineState,
            isHardwareAvailable: Boolean,
            fallbackSampleRateHz: Int = 44100
        ): PracticeAudioUiState {
            val isCapturing = recordingState is RecordingState.Capturing ||
                recordingState is RecordingState.Preparing
            val activeSampleRate = when {
                recordingState is RecordingState.Capturing -> recordingState.sampleRateHz
                frequency.sampleRateHz > 0 -> frequency.sampleRateHz
                else -> fallbackSampleRateHz
            }

            val eventStateLabelFa = when (events.lifecycleState) {
                EventLifecycleState.IDLE -> if (isCapturing) "آماده دریافت گذرا" else "غیرفعال"
                EventLifecycleState.ATTACK -> "شروع گذرا (آزمایشی)"
                EventLifecycleState.DECAY -> "افت دامنه (آزمایشی)"
                EventLifecycleState.SUSTAIN -> "تداوم سیگنال (آزمایشی)"
                EventLifecycleState.RELEASE -> "پایان سیگنال"
                EventLifecycleState.COMPLETED -> "رویداد ثبت شد"
                EventLifecycleState.INVALID -> "رویداد نامعتبر"
            }

            if (!isHardwareAvailable) {
                return PracticeAudioUiState(
                    permissionState = permissionState,
                    recordingState = recordingState,
                    displayState = PracticeAudioDisplayState.AUDIO_UNAVAILABLE,
                    statusLabelFa = "سخت‌افزار میکروفون در دسترس نیست",
                    statusDetailFa = "میکروفونی روی دستگاه شناسایی نشد. تمرین آفلاین و مترونوم همچنان بدون مشکل در دسترس هستند.",
                    isCapturing = false,
                    isHardwareAvailable = false,
                    sampleRateHz = activeSampleRate,
                    unreliabilityReason = AudioUnreliabilityReason.INACTIVE,
                    experimentalEventStateLabelFa = "غیرفعال"
                )
            }

            val (displayState, statusLabelFa, statusDetailFa) = when (recordingState) {
                is RecordingState.Preparing -> Triple(
                    PracticeAudioDisplayState.STARTING,
                    "در حال راه‌اندازی میکروفون...",
                    "آماده‌سازی بافر ورودی صدا به‌صورت محلی."
                )

                is RecordingState.Error -> Triple(
                    PracticeAudioDisplayState.ERROR,
                    "خطا در دریافت صدا",
                    recordingState.messageFa
                )

                is RecordingState.PermissionRequired -> {
                    if (recordingState.permanentlyDenied ||
                        permissionState == MicrophonePermissionState.PERMANENTLY_DENIED
                    ) {
                        Triple(
                            PracticeAudioDisplayState.PERMISSION_PERMANENTLY_DENIED,
                            "مجوز میکروفون مسدود است",
                            "برای استفاده اختیاری از تحلیل زنده صدا، مجوز میکروفون را از تنظیمات برنامه فعال کنید."
                        )
                    } else if (permissionState == MicrophonePermissionState.DENIED) {
                        Triple(
                            PracticeAudioDisplayState.PERMISSION_DENIED,
                            "مجوز میکروفون رد شد",
                            "بدون میکروفون هم می‌توانید تمرین کنید یا دوباره درخواست مجوز دهید."
                        )
                    } else {
                        Triple(
                            PracticeAudioDisplayState.PERMISSION_REQUIRED,
                            "نیاز به مجوز میکروفون",
                            "تحلیل زنده صدا کاملاً اختیاری و محلی است. بدون میکروفون نیز می‌توانید تمرین کنید."
                        )
                    }
                }

                is RecordingState.Capturing -> {
                    when {
                        diagnostics.clippingDetected ||
                            frequency.unreliabilityReason == AudioUnreliabilityReason.CLIPPING -> Triple(
                            PracticeAudioDisplayState.CLIPPING,
                            "اعوجاج و کلیپینگ ورودی",
                            "صدای ورودی بیش از حد بلند است؛ گوشی را کمی از سنتور دورتر کنید."
                        )

                        diagnostics.signalQuality == SignalQuality.HIGH_NOISE ||
                            diagnostics.highNoiseDetected ||
                            frequency.status == FrequencyAnalysisStatus.NOISY_SIGNAL -> Triple(
                            PracticeAudioDisplayState.EXCESSIVE_NOISE,
                            "نویز محیط زیاد است",
                            "نویز پس‌زمینه مانع تخمین دقیق فرکانس می‌شود؛ در محیط آرام‌تر امتحان کنید."
                        )

                        frequency.status == FrequencyAnalysisStatus.VALID &&
                            frequency.estimatedFrequencyHz != null -> Triple(
                            PracticeAudioDisplayState.RELIABLE_FREQUENCY,
                            "فرکانس پایه قابل اعتماد",
                            "اندازه‌گیری خام بر حسب هرتز (بدون نگاشت نت سنتور یا نمره‌دهی)."
                        )

                        diagnostics.activityState == SignalActivityState.SILENCE ||
                            frequency.status == FrequencyAnalysisStatus.SILENCE -> Triple(
                            PracticeAudioDisplayState.SILENCE_DETECTED,
                            "سکوت تشخیص داده شد",
                            "صدای قابل تشخیصی دریافت نمی‌شود؛ یک سیم را به آرامی بنوازید."
                        )

                        diagnostics.activityState == SignalActivityState.LOW_INPUT ||
                            frequency.status == FrequencyAnalysisStatus.LOW_SIGNAL -> Triple(
                            PracticeAudioDisplayState.TOO_QUIET,
                            "سیگنال خیلی ضعیف است",
                            "گوشی را کمی نزدیک‌تر قرار دهید یا با شفافیت بیشتر بنوازید."
                        )

                        diagnostics.totalAnalyzedFrames == 0 -> Triple(
                            PracticeAudioDisplayState.CAPTURING,
                            "در حال دریافت صدا",
                            "در انتظار دریافت اولین فریم‌های سیگنال صوتی..."
                        )

                        frequency.status == FrequencyAnalysisStatus.NO_RELIABLE_FREQUENCY ||
                            frequency.status == FrequencyAnalysisStatus.INSUFFICIENT_SAMPLES ||
                            frequency.status == FrequencyAnalysisStatus.INVALID_INPUT -> Triple(
                            PracticeAudioDisplayState.UNRELIABLE_FREQUENCY,
                            "تخمین فرکانس نامطمئن است",
                            frequency.diagnosticMessageFa
                        )

                        else -> Triple(
                            PracticeAudioDisplayState.ANALYZING,
                            "در حال تحلیل سیگنال",
                            diagnostics.statusNoteFa
                        )
                    }
                }

                is RecordingState.Idle,
                is RecordingState.Stopped,
                is RecordingState.PlaceholderNotImplemented -> when (permissionState) {
                    MicrophonePermissionState.GRANTED -> Triple(
                        PracticeAudioDisplayState.READY,
                        "آماده تحلیل زنده صدا",
                        if (recordingState is RecordingState.Stopped) {
                            recordingState.reasonFa
                        } else {
                            "برای مشاهده سطح ورودی و فرکانس خام (هرتز)، تحلیل صدا را شروع کنید."
                        }
                    )

                    MicrophonePermissionState.PERMANENTLY_DENIED -> Triple(
                        PracticeAudioDisplayState.PERMISSION_PERMANENTLY_DENIED,
                        "مجوز میکروفون مسدود است",
                        "برای استفاده اختیاری از تحلیل زنده صدا، مجوز میکروفون را از تنظیمات برنامه فعال کنید."
                    )

                    MicrophonePermissionState.DENIED -> Triple(
                        PracticeAudioDisplayState.PERMISSION_DENIED,
                        "مجوز میکروفون رد شد",
                        "تمرین آفلاین بدون میکروفون کامل کار می‌کند؛ هر زمان خواستید می‌توانید دوباره مجوز دهید."
                    )

                    MicrophonePermissionState.NOT_REQUESTED -> Triple(
                        PracticeAudioDisplayState.PERMISSION_REQUIRED,
                        "نیاز به مجوز میکروفون",
                        "تحلیل زنده صدا کاملاً اختیاری و محلی است. بدون میکروفون نیز می‌توانید تمرین کنید."
                    )
                }
            }

            val isReliableFrequency = isCapturing &&
                frequency.status == FrequencyAnalysisStatus.VALID &&
                frequency.estimatedFrequencyHz != null &&
                frequency.reliability.isReliable &&
                !diagnostics.clippingDetected

            val unreliabilityReason = if (!isCapturing) {
                AudioUnreliabilityReason.INACTIVE
            } else if (isReliableFrequency) {
                AudioUnreliabilityReason.NONE
            } else if (diagnostics.clippingDetected) {
                AudioUnreliabilityReason.CLIPPING
            } else {
                frequency.unreliabilityReason
            }

            val unreliabilityMessageFa = if (isCapturing && !isReliableFrequency) {
                frequency.diagnosticMessageFa.ifBlank { unreliabilityReason.labelFa }
            } else {
                null
            }

            return PracticeAudioUiState(
                permissionState = permissionState,
                recordingState = recordingState,
                displayState = displayState,
                statusLabelFa = statusLabelFa,
                statusDetailFa = statusDetailFa,
                isCapturing = isCapturing,
                isHardwareAvailable = true,
                sampleRateHz = activeSampleRate,
                rmsAmplitude = if (isCapturing) diagnostics.rmsAmplitude else 0f,
                peakAmplitude = if (isCapturing) diagnostics.peakAmplitude else 0f,
                rmsDbfs = if (isCapturing) diagnostics.rmsDb else null,
                peakDbfs = if (isCapturing) diagnostics.peakDb else null,
                noiseFloorDbfs = if (isCapturing) diagnostics.noiseFloorEstimateDb else null,
                estimatedSnrDb = if (isCapturing) diagnostics.estimatedSnrDb else null,
                clippingDetected = isCapturing && diagnostics.clippingDetected,
                nearClippingDetected = isCapturing && diagnostics.nearClippingDetected,
                silenceDetected = isCapturing &&
                    (diagnostics.activityState == SignalActivityState.SILENCE ||
                        frequency.status == FrequencyAnalysisStatus.SILENCE),
                excessiveNoiseDetected = isCapturing &&
                    (diagnostics.highNoiseDetected ||
                        diagnostics.signalQuality == SignalQuality.HIGH_NOISE ||
                        frequency.status == FrequencyAnalysisStatus.NOISY_SIGNAL),
                fundamentalFrequencyHz = if (isReliableFrequency) frequency.estimatedFrequencyHz else null,
                dominantFrequencyHz = if (isCapturing) frequency.dominantFrequencyHz else null,
                confidence = if (isCapturing) frequency.confidence else 0f,
                isFrequencyReliable = isReliableFrequency,
                unreliabilityReason = unreliabilityReason,
                unreliabilityMessageFa = unreliabilityMessageFa,
                experimentalOnsetCount = if (isCapturing) events.totalDetectedEvents else 0,
                experimentalEventStateLabelFa = eventStateLabelFa,
                experimentalTrackedHz = if (isCapturing) events.trackingSnapshot.trackedFrequencyHz else null
            )
        }
    }
}
