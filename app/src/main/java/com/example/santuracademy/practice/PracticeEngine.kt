package com.example.santuracademy.practice

import com.example.santuracademy.assessment.AssessmentEngine
import com.example.santuracademy.assessment.AssessmentResult
import com.example.santuracademy.assessment.ExpectedMusicalEvent
import com.example.santuracademy.assessment.InstrumentAssessmentDescriptor
import com.example.santuracademy.assessment.LessonAssessmentSpec
import com.example.santuracademy.audio.AudioEngine
import com.example.santuracademy.audio.AudioEngineCapabilityReport
import com.example.santuracademy.audio.MetronomeMeter
import com.example.santuracademy.instrument.engine.InstrumentEngine
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.lesson.content.LessonDefinition
import com.example.santuracademy.progress.InstrumentSnapshotRecord
import com.example.santuracademy.progress.ProgressEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Practice Engine, Practice Session Controller & Adapters connecting InstrumentProfile / LessonDefinition
 * to the decoupled AssessmentEngine, AudioEngine, and ProgressEngine contracts.
 *
 * Phase 3-A + 3-D + 3-F: Provides a real, offline-first guided Santur practice experience
 * with reusable goals, lightweight event timeline, honest feedback, and conservative adaptive
 * recommendations. Works completely without microphone permission and never fabricates musical
 * scores or unverified pitches.
 */

class InstrumentProfileAssessmentAdapter(
    private val profile: InstrumentProfile
) : InstrumentAssessmentDescriptor {
    override val profileId: String = profile.profileId
    override val kharakCount: Int = profile.model.kharakCount

    override fun availableSlotIds(): Set<String> =
        profile.allPlayableSlots().map { it.slotId }.toSet()

    override fun describeSlotFa(slotId: String): String? =
        profile.allPlayableSlots().firstOrNull { it.slotId == slotId }?.labelFa
}

class LessonAssessmentSpecAdapter(
    private val lesson: LessonDefinition
) : LessonAssessmentSpec {
    override val lessonId: String = lesson.lessonId
    override val assessmentId: String = lesson.assessmentDefinition.assessmentId
    override val maxTimingToleranceMs: Long = lesson.assessmentDefinition.maxTimingToleranceMs
    override val expectedEvents: List<ExpectedMusicalEvent> =
        lesson.assessmentDefinition.expectedCues.map { cue ->
            ExpectedMusicalEvent(
                eventId = cue.cueId,
                slotReference = cue.slotReference,
                expectedTimeMs = cue.expectedTimeMs,
                durationMs = cue.durationMs,
                labelFa = cue.labelFa
            )
        }
}

data class PracticeReadinessReport(
    val activeInstrumentNameFa: String?,
    val activeInstrumentKharakCount: Int?,
    val audioCapability: AudioEngineCapabilityReport,
    val assessmentLiveImplemented: Boolean,
    val phaseNoticeFa: String
)

enum class PracticeSessionStatus {
    NOT_STARTED,
    RUNNING,
    PAUSED,
    COMPLETED
}

/**
 * Honest learner self-assessment for offline practice sessions.
 * Strictly separated from repetition counts, experimental audio events, lesson completion,
 * and acoustic evaluation.
 */
enum class PracticeSelfAssessment(
    val labelFa: String,
    val childLabelFa: String,
    val guidanceFa: String
) {
    COMPLETED(
        labelFa = "تمرین انجام شد",
        childLabelFa = "تمرینم رو انجام دادم",
        guidanceFa = "عالی! می‌توانید نشست تمرین را ثبت کنید و به مسیر یادگیری برگردید."
    ),
    NEED_MORE_PRACTICE(
        labelFa = "نیاز به تمرین بیشتر دارم",
        childLabelFa = "هنوز به تمرین بیشتر نیاز دارم",
        guidanceFa = "کاملاً طبیعی است؛ می‌توانید این نشست را ثبت کنید و بعداً با آرامش دوباره برگردید."
    ),
    WANT_TO_PRACTICE_AGAIN(
        labelFa = "می‌خواهم دوباره تمرین کنم",
        childLabelFa = "می‌خوام دوباره از اول تمرین کنم",
        guidanceFa = "می‌توانید همین حالا تمرین را از ابتدا شروع کنید یا نشست فعلی را ثبت نمایید."
    ),
    TOO_HARD(
        labelFa = "تمرین سخت بود",
        childLabelFa = "این تمرین کمی سخت بود",
        guidanceFa = "پیشنهاد می‌شود تندای مترونوم را کمتر کنید یا تمرین را کوتاه‌تر و گام‌به‌گام دوباره انجام دهید."
    ),
    TOO_EASY(
        labelFa = "تمرین آسان بود",
        childLabelFa = "این تمرین برایم آسان بود",
        guidanceFa = "عالی! در صورت تمایل می‌توانید یک تکرار به هدف اضافه کنید یا به درس بعدی بروید."
    );

    fun resolvedLabelFa(isChild: Boolean): String = if (isChild) childLabelFa else labelFa
}

data class GuidedPracticeStep(
    val stepIndex: Int,
    val titleFa: String,
    val actionFa: String,
    val successCueFa: String
)

data class PracticeInstrumentSnapshot(
    val profileId: String,
    val profileNameFa: String,
    val profileVersion: Int,
    val category: InstrumentProfileCategory,
    val validationStatus: ExpertValidationStatus
)

data class PracticeSessionUiState(
    val exerciseTitleFa: String = "تمرین آزاد و هدایت‌شده روی نمای افقی سنتور",
    val exerciseInstructionFa: String = "یک جایگاه سیمی را روی نمای افقی انتخاب کنید، با آرامش تمرین نمایید و تکرارهای خود را ثبت کنید.",
    val linkedLessonId: String? = null,
    val linkedActivityId: String? = null,
    val highlightedGroupIds: List<String> = emptyList(),
    val selectedGroupId: String? = null,
    val targetRepetitions: Int = 3,
    val completedRepetitions: Int = 0,
    val recommendedDurationSeconds: Int = 90,
    val elapsedSeconds: Int = 0,
    val timerEnabled: Boolean = true,
    val status: PracticeSessionStatus = PracticeSessionStatus.NOT_STARTED,
    val sessionSaved: Boolean = false,
    val microphoneRequired: Boolean = false,
    val isChildMode: Boolean = false,
    val guidedSteps: List<GuidedPracticeStep> = defaultGuidedSteps(
        isChild = false,
        targetRepetitions = 3,
        hasHighlightedTargets = false
    ),
    val currentStepIndex: Int = 0,
    val selectedSelfAssessment: PracticeSelfAssessment? = null,
    val visualInteractionCount: Int = 0,
    val lastVisualInteractionGroupId: String? = null,
    val recommendedMeterName: String? = null,
    val activeGoal: PracticeGoal = PracticeGoalFactory.defaultStandaloneGoal(
        isChild = isChildMode,
        targetRepetitions = targetRepetitions,
        recommendedDurationSeconds = recommendedDurationSeconds
    ),
    val retryCount: Int = 0,
    val sessionStartedAtEpochMs: Long? = null,
    val sessionEndedAtEpochMs: Long? = null,
    val metronomeUsedInSession: Boolean = false,
    val lastMetronomeBpm: Int? = null,
    val lastMetronomeMeter: MetronomeMeter? = null,
    val audioSummary: PracticeAudioSessionSummary = PracticeAudioSessionSummary(),
    val timelineEvents: List<PracticeTimelineEvent> = emptyList(),
    val completionSummary: PracticeSessionSummary? = null,
    val instrumentSnapshot: PracticeInstrumentSnapshot? = null,
    val activeProfileChangedMidSession: Boolean = false
) {
    val repetitionProgressFraction: Float
        get() = if (targetRepetitions <= 0) {
            0f
        } else {
            (completedRepetitions.toFloat() / targetRepetitions.toFloat()).coerceIn(0f, 1f)
        }

    val targetReached: Boolean
        get() = completedRepetitions >= targetRepetitions.coerceAtLeast(1)

    val activeStep: GuidedPracticeStep?
        get() = guidedSteps.getOrNull(currentStepIndex.coerceIn(0, (guidedSteps.size - 1).coerceAtLeast(0)))

    val totalSteps: Int
        get() = guidedSteps.size.coerceAtLeast(1)

    /**
     * Evaluates strictly verifiable goal criteria.
     * NEVER merges experimental audio events into confirmed repetitions.
     */
    val isGoalReached: Boolean
        get() = activeGoal.isGoalReached(
            confirmedRepetitions = completedRepetitions,
            elapsedSeconds = elapsedSeconds,
            currentStepIndex = currentStepIndex,
            totalSteps = totalSteps,
            hasSelfAssessment = selectedSelfAssessment != null,
            metronomeUsed = metronomeUsedInSession,
            audioObserved = audioSummary.usableSignalObserved || audioSummary.microphoneUsed
        )

    companion object {
        fun defaultGuidedSteps(
            isChild: Boolean,
            targetRepetitions: Int,
            hasHighlightedTargets: Boolean
        ): List<GuidedPracticeStep> {
            val safeReps = targetRepetitions.coerceAtLeast(1)
            return if (isChild) {
                listOf(
                    GuidedPracticeStep(
                        stepIndex = 0,
                        titleFa = "گام ۱: آماده شدن و نگاه به سنتور",
                        actionFa = if (hasHighlightedTargets) {
                            "روی نقشه افقی سنتور، خرک‌های مشخص‌شده را لمس کن و جای آن‌ها را ببین."
                        } else {
                            "راحت بنشین، یک خرک را روی نقشه سنتور انتخاب کن و دست‌هایت را آرام نگه دار."
                        },
                        successCueFa = "وقتی جای خرک‌ها را شناختی و آماده بودی، به گام بعد برو."
                    ),
                    GuidedPracticeStep(
                        stepIndex = 1,
                        titleFa = "گام ۲: اجرای آرام تمرین ($safeReps بار)",
                        actionFa = "در صورت نیاز مترونوم را با سرعت آرام روشن کن و بعد از هر بار اجرا، دکمه «ثبت یک تکرار» را بزن.",
                        successCueFa = "هدف این بخش انجام آرام و منظم $safeReps تکرار بدون عجله است."
                    ),
                    GuidedPracticeStep(
                        stepIndex = 2,
                        titleFa = "گام ۳: نظر تو درباره تمرین و ثبت",
                        actionFa = "بگو این تمرین برایت چطور بود و بعد دکمه «پایان و ثبت نشست تمرین» را بزن.",
                        successCueFa = "ثبت نظر صادقانه کمک می‌کند بدانی چه زمانی آماده درس بعدی هستی."
                    )
                )
            } else {
                listOf(
                    GuidedPracticeStep(
                        stepIndex = 0,
                        titleFa = "گام ۱: آماده‌سازی و جهت‌یابی روی ساز",
                        actionFa = if (hasHighlightedTargets) {
                            "جایگاه‌های هدف مشخص‌شده روی نمای افقی را بررسی و لمس کنید و وضعیت نشستن و مضراب را آماده نمایید."
                        } else {
                            "جایگاه سیمی مورد نظر را روی نمای افقی انتخاب کنید و وضعیت نشستن و مچ دست را بررسی نمایید."
                        },
                        successCueFa = "تشخیص دقیق سمت زرد/سفید و آرامش شانه و مچ پیش از شروع."
                    ),
                    GuidedPracticeStep(
                        stepIndex = 1,
                        titleFa = "گام ۲: اجرای هدایت‌شده ($safeReps تکرار)",
                        actionFa = "تمرین را آهسته (در صورت نیاز با مترونوم آفلاین) اجرا کنید و هر دور کامل را با دکمه «ثبت یک تکرار» ثبت نمایید.",
                        successCueFa = "یکنواختی حرکت و رسیدن به $safeReps تکرار کنترل‌شده و بدون تنش."
                    ),
                    GuidedPracticeStep(
                        stepIndex = 2,
                        titleFa = "گام ۳: خودارزیابی و ثبت نشست",
                        actionFa = "وضعیت خودارزیابی تمرین را انتخاب کنید و سپس نشست را در حافظه محلی ثبت یا دوباره آغاز نمایید.",
                        successCueFa = "ثبت شفاف وضعیت تمرین بدون نمره‌دهی ساختگی."
                    )
                )
            }
        }
    }
}

/**
 * Pure deterministic controller for guided Santur practice sessions.
 * Uses a monotonic clock so elapsed duration remains drift-free across pause, resume,
 * recomposition, and configuration changes, while remaining 100% testable on JVM.
 */
class PracticeSessionController(
    private val monotonicClockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _uiState = MutableStateFlow(PracticeSessionUiState())
    val uiState: StateFlow<PracticeSessionUiState> = _uiState.asStateFlow()

    private var accumulatedElapsedMs: Long = 0L
    private var runningStartedAtMs: Long? = null
    private var sessionOriginMonotonicMs: Long? = null
    private var eventSequence: Int = 0
    private var goalReachedEventLogged: Boolean = false

    fun configure(
        exerciseTitleFa: String,
        exerciseInstructionFa: String,
        linkedLessonId: String? = null,
        linkedActivityId: String? = null,
        highlightedGroupIds: List<String> = emptyList(),
        defaultSelectedGroupId: String? = null,
        targetRepetitions: Int = 3,
        recommendedDurationSeconds: Int = 90,
        isChildMode: Boolean = false,
        recommendedMeterName: String? = null,
        goal: PracticeGoal? = null,
        instrumentSnapshot: PracticeInstrumentSnapshot? = null
    ) {
        accumulatedElapsedMs = 0L
        runningStartedAtMs = null
        sessionOriginMonotonicMs = null
        eventSequence = 0
        goalReachedEventLogged = false

        val resolvedSelected = defaultSelectedGroupId
            ?: highlightedGroupIds.firstOrNull()
            ?: _uiState.value.selectedGroupId
        val safeTargetReps = (goal?.targetRepetitions ?: targetRepetitions).coerceAtLeast(1)
        val safeDuration = (goal?.targetDurationSeconds ?: recommendedDurationSeconds).coerceAtLeast(15)
        val resolvedGoal = goal ?: PracticeGoalFactory.defaultStandaloneGoal(
            isChild = isChildMode,
            targetRepetitions = safeTargetReps,
            recommendedDurationSeconds = safeDuration.coerceAtLeast(30)
        )

        _uiState.value = PracticeSessionUiState(
            exerciseTitleFa = exerciseTitleFa,
            exerciseInstructionFa = exerciseInstructionFa,
            linkedLessonId = linkedLessonId,
            linkedActivityId = linkedActivityId,
            highlightedGroupIds = highlightedGroupIds,
            selectedGroupId = resolvedSelected,
            targetRepetitions = safeTargetReps,
            completedRepetitions = 0,
            recommendedDurationSeconds = safeDuration,
            elapsedSeconds = 0,
            timerEnabled = true,
            status = PracticeSessionStatus.NOT_STARTED,
            sessionSaved = false,
            microphoneRequired = false,
            isChildMode = isChildMode,
            guidedSteps = PracticeSessionUiState.defaultGuidedSteps(
                isChild = isChildMode,
                targetRepetitions = safeTargetReps,
                hasHighlightedTargets = highlightedGroupIds.isNotEmpty()
            ),
            currentStepIndex = 0,
            selectedSelfAssessment = null,
            visualInteractionCount = 0,
            lastVisualInteractionGroupId = null,
            recommendedMeterName = recommendedMeterName ?: resolvedGoal.suggestedMeter?.displayFa,
            activeGoal = resolvedGoal,
            retryCount = 0,
            sessionStartedAtEpochMs = null,
            sessionEndedAtEpochMs = null,
            metronomeUsedInSession = false,
            lastMetronomeBpm = resolvedGoal.suggestedMetronomeBpm,
            lastMetronomeMeter = resolvedGoal.suggestedMeter,
            audioSummary = PracticeAudioSessionSummary(),
            timelineEvents = emptyList(),
            completionSummary = null,
            instrumentSnapshot = instrumentSnapshot,
            activeProfileChangedMidSession = false
        )
    }

    /**
     * Phase 3-G safety hook: handles external instrument profile changes without
     * mutating or corrupting an in-progress (RUNNING or PAUSED) practice session's
     * pinned [PracticeInstrumentSnapshot].
     */
    fun notifyExternalInstrumentProfileChanged(newSnapshot: PracticeInstrumentSnapshot) {
        val current = _uiState.value
        val isSessionInProgress = current.status == PracticeSessionStatus.RUNNING ||
            current.status == PracticeSessionStatus.PAUSED
        if (isSessionInProgress) {
            val pinned = current.instrumentSnapshot
            val actuallyChanged = pinned == null ||
                pinned.profileId != newSnapshot.profileId ||
                pinned.profileVersion != newSnapshot.profileVersion
            if (actuallyChanged) {
                _uiState.value = current.copy(activeProfileChangedMidSession = true)
            }
        } else {
            _uiState.value = current.copy(
                instrumentSnapshot = newSnapshot,
                activeProfileChangedMidSession = false
            )
        }
    }

    fun selectPracticeGoal(goal: PracticeGoal) {
        val current = _uiState.value
        val isChild = current.isChildMode
        accumulatedElapsedMs = 0L
        runningStartedAtMs = null
        sessionOriginMonotonicMs = null
        eventSequence = 0
        goalReachedEventLogged = false

        val safeReps = (goal.targetRepetitions ?: current.targetRepetitions).coerceAtLeast(1)
        val safeDuration = (goal.targetDurationSeconds ?: current.recommendedDurationSeconds).coerceAtLeast(15)
        _uiState.value = current.copy(
            exerciseTitleFa = goal.resolvedTitleFa(isChild),
            exerciseInstructionFa = goal.resolvedInstructionFa(isChild),
            targetRepetitions = safeReps,
            completedRepetitions = 0,
            recommendedDurationSeconds = safeDuration,
            elapsedSeconds = 0,
            status = PracticeSessionStatus.NOT_STARTED,
            sessionSaved = false,
            guidedSteps = PracticeSessionUiState.defaultGuidedSteps(
                isChild = isChild,
                targetRepetitions = safeReps,
                hasHighlightedTargets = current.highlightedGroupIds.isNotEmpty()
            ),
            currentStepIndex = 0,
            selectedSelfAssessment = null,
            recommendedMeterName = goal.suggestedMeter?.displayFa ?: current.recommendedMeterName,
            activeGoal = goal,
            retryCount = 0,
            sessionStartedAtEpochMs = null,
            sessionEndedAtEpochMs = null,
            metronomeUsedInSession = false,
            lastMetronomeBpm = goal.suggestedMetronomeBpm ?: current.lastMetronomeBpm,
            lastMetronomeMeter = goal.suggestedMeter ?: current.lastMetronomeMeter,
            audioSummary = PracticeAudioSessionSummary(),
            timelineEvents = emptyList(),
            completionSummary = null
        )
    }

    fun adjustTargetRepetitions(newTarget: Int) {
        val current = _uiState.value
        val clamped = newTarget.coerceIn(1, 12)
        val updatedCriteria = if (current.activeGoal.criteria.targetRepetitions != null) {
            current.activeGoal.criteria.copy(targetRepetitions = clamped)
        } else {
            current.activeGoal.criteria
        }
        val updatedGoal = current.activeGoal.copy(
            targetRepetitions = clamped,
            criteria = updatedCriteria
        )
        _uiState.value = current.copy(
            targetRepetitions = clamped,
            activeGoal = updatedGoal,
            guidedSteps = PracticeSessionUiState.defaultGuidedSteps(
                isChild = current.isChildMode,
                targetRepetitions = clamped,
                hasHighlightedTargets = current.highlightedGroupIds.isNotEmpty()
            )
        )
    }

    fun selectStringGroup(groupId: String, fromVisualBoard: Boolean = false) {
        val current = _uiState.value
        _uiState.value = current.copy(
            selectedGroupId = groupId,
            visualInteractionCount = if (fromVisualBoard) {
                current.visualInteractionCount + 1
            } else {
                current.visualInteractionCount
            },
            lastVisualInteractionGroupId = if (fromVisualBoard) {
                groupId
            } else {
                current.lastVisualInteractionGroupId
            }
        )
    }

    fun nextGuidedStep() {
        val current = _uiState.value
        val maxIndex = (current.guidedSteps.size - 1).coerceAtLeast(0)
        if (current.currentStepIndex < maxIndex) {
            val nextIdx = current.currentStepIndex + 1
            val updated = current.copy(
                currentStepIndex = nextIdx,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.USER_CONFIRMED,
                    type = PracticeTimelineEventType.PRACTICE_STEP_CHANGED,
                    labelFa = "انتقال به گام ${nextIdx + 1}"
                )
            )
            _uiState.value = maybeAppendGoalReached(updated)
        }
    }

    fun previousGuidedStep() {
        val current = _uiState.value
        if (current.currentStepIndex > 0) {
            val prevIdx = current.currentStepIndex - 1
            _uiState.value = current.copy(
                currentStepIndex = prevIdx,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.USER_CONFIRMED,
                    type = PracticeTimelineEventType.PRACTICE_STEP_CHANGED,
                    labelFa = "بازگشت به گام ${prevIdx + 1}"
                )
            )
        }
    }

    fun goToGuidedStep(stepIndex: Int) {
        val current = _uiState.value
        val maxIndex = (current.guidedSteps.size - 1).coerceAtLeast(0)
        val clamped = stepIndex.coerceIn(0, maxIndex)
        if (clamped != current.currentStepIndex) {
            val updated = current.copy(
                currentStepIndex = clamped,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.USER_CONFIRMED,
                    type = PracticeTimelineEventType.PRACTICE_STEP_CHANGED,
                    labelFa = "انتخاب گام ${clamped + 1}"
                )
            )
            _uiState.value = maybeAppendGoalReached(updated)
        }
    }

    fun selectSelfAssessment(assessment: PracticeSelfAssessment) {
        val current = _uiState.value
        val updated = current.copy(
            selectedSelfAssessment = assessment,
            currentStepIndex = (current.guidedSteps.size - 1).coerceAtLeast(0),
            timelineEvents = appendTimelineEvent(
                current = current.timelineEvents,
                category = PracticeTimelineEventCategory.USER_CONFIRMED,
                type = PracticeTimelineEventType.SELF_ASSESSMENT_SELECTED,
                labelFa = "ثبت خودارزیابی: ${assessment.resolvedLabelFa(current.isChildMode)}"
            )
        )
        _uiState.value = maybeAppendGoalReached(updated)
    }

    fun start() {
        val current = _uiState.value
        val nowMono = monotonicClockMs()
        val nowWall = wallClockMs()
        when (current.status) {
            PracticeSessionStatus.NOT_STARTED -> {
                if (sessionOriginMonotonicMs == null) {
                    sessionOriginMonotonicMs = nowMono
                }
                runningStartedAtMs = if (current.timerEnabled) nowMono else null
                val nextStep = if (current.currentStepIndex == 0 && current.guidedSteps.size > 1) 1 else current.currentStepIndex
                val updated = current.copy(
                    status = PracticeSessionStatus.RUNNING,
                    sessionSaved = false,
                    currentStepIndex = nextStep,
                    sessionStartedAtEpochMs = current.sessionStartedAtEpochMs ?: nowWall,
                    sessionEndedAtEpochMs = null,
                    completionSummary = null,
                    timelineEvents = appendTimelineEvent(
                        current = current.timelineEvents,
                        category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                        type = PracticeTimelineEventType.SESSION_STARTED,
                        labelFa = "شروع نشست تمرین"
                    )
                )
                _uiState.value = updated
            }
            PracticeSessionStatus.COMPLETED -> {
                // Starting again after completion begins a clean fresh practice session.
                accumulatedElapsedMs = 0L
                sessionOriginMonotonicMs = nowMono
                runningStartedAtMs = if (current.timerEnabled) nowMono else null
                goalReachedEventLogged = false
                val updated = current.copy(
                    completedRepetitions = 0,
                    elapsedSeconds = 0,
                    status = PracticeSessionStatus.RUNNING,
                    sessionSaved = false,
                    currentStepIndex = if (current.guidedSteps.size > 1) 1 else 0,
                    selectedSelfAssessment = null,
                    sessionStartedAtEpochMs = nowWall,
                    sessionEndedAtEpochMs = null,
                    metronomeUsedInSession = false,
                    audioSummary = PracticeAudioSessionSummary(),
                    completionSummary = null,
                    timelineEvents = appendTimelineEvent(
                        current = emptyList(),
                        category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                        type = PracticeTimelineEventType.SESSION_STARTED,
                        labelFa = "شروع نشست تمرین جدید"
                    )
                )
                _uiState.value = updated
            }
            PracticeSessionStatus.RUNNING,
            PracticeSessionStatus.PAUSED -> Unit
        }
    }

    fun pause() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.RUNNING) {
            flushRunningClock()
            _uiState.value = current.copy(
                elapsedSeconds = currentElapsedSeconds(),
                status = PracticeSessionStatus.PAUSED,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                    type = PracticeTimelineEventType.SESSION_PAUSED,
                    labelFa = "توقف موقت تمرین"
                )
            )
        }
    }

    /**
     * Stops an active practice session cleanly without discarding progress or auto-saving.
     * The learner remains in control to resume, retry, or finish and save.
     */
    fun stopSession() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.RUNNING) {
            flushRunningClock()
            _uiState.value = current.copy(
                elapsedSeconds = currentElapsedSeconds(),
                status = PracticeSessionStatus.PAUSED,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                    type = PracticeTimelineEventType.SESSION_PAUSED,
                    labelFa = "توقف نشست تمرین",
                    detailFa = "می‌توانید ادامه دهید، دوباره تلاش کنید یا نشست را ثبت نمایید."
                )
            )
        }
    }

    fun resume() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.PAUSED) {
            runningStartedAtMs = if (current.timerEnabled) monotonicClockMs() else null
            _uiState.value = current.copy(
                status = PracticeSessionStatus.RUNNING,
                timelineEvents = appendTimelineEvent(
                    current = current.timelineEvents,
                    category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                    type = PracticeTimelineEventType.SESSION_RESUMED,
                    labelFa = "ادامه نشست تمرین"
                )
            )
        }
    }

    /**
     * Synchronizes [PracticeSessionUiState.elapsedSeconds] from the monotonic clock while running.
     * Safe to call repeatedly from UI or ViewModel loops without drift or double-counting.
     */
    fun syncElapsedFromClock() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.RUNNING && current.timerEnabled) {
            if (runningStartedAtMs == null) {
                runningStartedAtMs = monotonicClockMs()
            }
            val seconds = currentElapsedSeconds()
            if (seconds != current.elapsedSeconds) {
                val updated = current.copy(elapsedSeconds = seconds)
                _uiState.value = maybeAppendGoalReached(updated)
            }
        }
    }

    /**
     * Deterministic 1-second step helper retained for backward compatibility with unit tests.
     */
    fun tickOneSecond() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.RUNNING && current.timerEnabled) {
            accumulatedElapsedMs += 1_000L
            runningStartedAtMs = monotonicClockMs()
            val updated = current.copy(elapsedSeconds = currentElapsedSeconds())
            _uiState.value = maybeAppendGoalReached(updated)
        }
    }

    fun incrementRepetition() {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.COMPLETED) return
        val nowMono = monotonicClockMs()
        val nowWall = wallClockMs()
        var events = current.timelineEvents
        val nextStatus = if (current.status == PracticeSessionStatus.NOT_STARTED) {
            if (sessionOriginMonotonicMs == null) {
                sessionOriginMonotonicMs = nowMono
            }
            if (current.timerEnabled) {
                runningStartedAtMs = nowMono
            }
            events = appendTimelineEvent(
                current = events,
                category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                type = PracticeTimelineEventType.SESSION_STARTED,
                labelFa = "شروع نشست تمرین"
            )
            PracticeSessionStatus.RUNNING
        } else {
            current.status
        }
        val nextReps = (current.completedRepetitions.toLong() + 1L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val maxStep = (current.guidedSteps.size - 1).coerceAtLeast(0)
        val nextStepIndex = when {
            nextReps >= current.targetRepetitions.coerceAtLeast(1) && maxStep >= 2 -> 2
            current.currentStepIndex == 0 && maxStep >= 1 -> 1
            else -> current.currentStepIndex
        }
        events = appendTimelineEvent(
            current = events,
            category = PracticeTimelineEventCategory.USER_CONFIRMED,
            type = PracticeTimelineEventType.USER_REPETITION_CONFIRMED,
            labelFa = "تکرار تأییدشده شماره $nextReps",
            detailFa = "ثبت دستی توسط هنرجو"
        )
        val updated = current.copy(
            status = nextStatus,
            completedRepetitions = nextReps,
            currentStepIndex = nextStepIndex,
            sessionStartedAtEpochMs = current.sessionStartedAtEpochMs ?: nowWall,
            timelineEvents = events
        )
        _uiState.value = maybeAppendGoalReached(updated)
    }

    fun toggleTimerEnabled() {
        val current = _uiState.value
        val nextEnabled = !current.timerEnabled
        if (current.status == PracticeSessionStatus.RUNNING) {
            if (nextEnabled) {
                runningStartedAtMs = monotonicClockMs()
            } else {
                flushRunningClock()
            }
        }
        _uiState.value = current.copy(
            timerEnabled = nextEnabled,
            elapsedSeconds = currentElapsedSeconds()
        )
    }

    /**
     * Records metronome activity into session state and lightweight timeline.
     */
    fun recordMetronomeEvent(
        isRunning: Boolean,
        bpm: Int,
        meter: MetronomeMeter,
        logTransitionEvent: Boolean = true
    ) {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.COMPLETED) return
        val updatedEvents = if (logTransitionEvent) {
            appendTimelineEvent(
                current = current.timelineEvents,
                category = PracticeTimelineEventCategory.METRONOME,
                type = if (isRunning) {
                    PracticeTimelineEventType.METRONOME_STARTED
                } else {
                    PracticeTimelineEventType.METRONOME_STOPPED
                },
                labelFa = if (isRunning) {
                    "شروع مترونوم (${meter.displayFa} • $bpm BPM)"
                } else {
                    "توقف مترونوم"
                }
            )
        } else {
            current.timelineEvents
        }
        val updated = current.copy(
            metronomeUsedInSession = current.metronomeUsedInSession || isRunning,
            lastMetronomeBpm = bpm,
            lastMetronomeMeter = meter,
            timelineEvents = updatedEvents
        )
        _uiState.value = maybeAppendGoalReached(updated)
    }

    /**
     * Integrates throttled, summarized Phase 3-E audio observations into the active session.
     *
     * CRITICAL INTEGRITY RULE:
     * - Experimental candidate audio events increment [PracticeAudioSessionSummary.experimentalCandidateEventCount]
     *   ONLY and NEVER increment [PracticeSessionUiState.completedRepetitions].
     * - Zero raw PCM frames are retained or persisted.
     */
    fun recordAudioSessionObservation(
        isCapturing: Boolean,
        captureStarted: Boolean = false,
        captureStopped: Boolean = false,
        usableSignal: Boolean = false,
        reliableFrequency: Boolean = false,
        reliableFrequencyHz: Double? = null,
        silence: Boolean = false,
        tooQuiet: Boolean = false,
        excessiveNoise: Boolean = false,
        clipping: Boolean = false,
        unreliableFrequency: Boolean = false,
        newExperimentalEventsDelta: Int = 0,
        newQualityWarningLabelFa: String? = null
    ) {
        val current = _uiState.value
        if (current.status == PracticeSessionStatus.COMPLETED) return
        val safeDelta = newExperimentalEventsDelta.coerceAtLeast(0)
        val prev = current.audioSummary
        val updatedSummary = prev.copy(
            microphoneUsed = prev.microphoneUsed || isCapturing || captureStarted,
            experimentalCandidateEventCount = prev.experimentalCandidateEventCount + safeDelta,
            usableSignalObserved = prev.usableSignalObserved || usableSignal,
            reliableFrequencyObserved = prev.reliableFrequencyObserved || reliableFrequency,
            silenceObserved = prev.silenceObserved || silence,
            tooQuietObserved = prev.tooQuietObserved || tooQuiet,
            excessiveNoiseObserved = prev.excessiveNoiseObserved || excessiveNoise,
            clippingObserved = prev.clippingObserved || clipping,
            unreliableFrequencyObserved = prev.unreliableFrequencyObserved || unreliableFrequency,
            lastReliableFrequencyHz = reliableFrequencyHz ?: prev.lastReliableFrequencyHz
        )

        var events = current.timelineEvents
        if (captureStarted) {
            events = appendTimelineEvent(
                current = events,
                category = PracticeTimelineEventCategory.MEASURED_AUDIO,
                type = PracticeTimelineEventType.AUDIO_INPUT_STARTED,
                labelFa = "شروع تحلیل محلی میکروفون (اختیاری)"
            )
        }
        if (safeDelta > 0) {
            val totalExp = updatedSummary.experimentalCandidateEventCount
            events = appendTimelineEvent(
                current = events,
                category = PracticeTimelineEventCategory.ESTIMATED_AUDIO,
                type = PracticeTimelineEventType.POSSIBLE_AUDIO_EVENT,
                labelFa = "رویداد صوتی احتمالی (آزمایشی #$totalExp)",
                detailFa = "تخمین گذرای سیگنال؛ معادل ضربه سنتور یا تکرار تأییدشده نیست."
            )
        }
        if (!newQualityWarningLabelFa.isNullOrBlank()) {
            events = appendTimelineEvent(
                current = events,
                category = PracticeTimelineEventCategory.MEASURED_AUDIO,
                type = PracticeTimelineEventType.AUDIO_QUALITY_WARNING,
                labelFa = newQualityWarningLabelFa
            )
        }
        if (captureStopped) {
            events = appendTimelineEvent(
                current = events,
                category = PracticeTimelineEventCategory.MEASURED_AUDIO,
                type = PracticeTimelineEventType.AUDIO_INPUT_STOPPED,
                labelFa = "توقف تحلیل محلی میکروفون"
            )
        }

        val updated = current.copy(
            audioSummary = updatedSummary,
            timelineEvents = events
        )
        _uiState.value = maybeAppendGoalReached(updated)
    }

    /**
     * Marks the session as completed once. Returns the completed snapshot on the first call,
     * or `null` if this session was already completed and saved (prevents duplicate persistence).
     */
    fun finishIfNotSaved(): PracticeSessionUiState? {
        val current = _uiState.value
        if (current.sessionSaved && current.status == PracticeSessionStatus.COMPLETED) {
            return null
        }
        return finish()
    }

    fun finish(): PracticeSessionUiState {
        flushRunningClock()
        val current = _uiState.value
        val nowWall = wallClockMs()
        val maxStep = (current.guidedSteps.size - 1).coerceAtLeast(0)
        val elapsed = currentElapsedSeconds()
        val startedWall = current.sessionStartedAtEpochMs ?: (nowWall - elapsed * 1_000L).coerceAtLeast(0L)
        val eventsWithCompletion = appendTimelineEvent(
            current = current.timelineEvents,
            category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
            type = PracticeTimelineEventType.SESSION_COMPLETED,
            labelFa = "پایان و ثبت نشست تمرین"
        )
        val finished = current.copy(
            elapsedSeconds = elapsed,
            status = PracticeSessionStatus.COMPLETED,
            sessionSaved = true,
            currentStepIndex = maxStep,
            sessionStartedAtEpochMs = startedWall,
            sessionEndedAtEpochMs = nowWall.coerceAtLeast(startedWall),
            timelineEvents = eventsWithCompletion
        )
        _uiState.value = finished
        return finished
    }

    fun attachCompletionSummary(summary: PracticeSessionSummary) {
        _uiState.value = _uiState.value.copy(completionSummary = summary)
    }

    /**
     * Starts a clean retry attempt on the same exercise/goal while incrementing [PracticeSessionUiState.retryCount].
     */
    fun retrySession() {
        accumulatedElapsedMs = 0L
        runningStartedAtMs = null
        sessionOriginMonotonicMs = monotonicClockMs()
        goalReachedEventLogged = false
        val current = _uiState.value
        val nextRetry = current.retryCount + 1
        _uiState.value = current.copy(
            completedRepetitions = 0,
            elapsedSeconds = 0,
            status = PracticeSessionStatus.NOT_STARTED,
            sessionSaved = false,
            currentStepIndex = 0,
            selectedSelfAssessment = null,
            retryCount = nextRetry,
            sessionStartedAtEpochMs = null,
            sessionEndedAtEpochMs = null,
            metronomeUsedInSession = false,
            audioSummary = PracticeAudioSessionSummary(),
            completionSummary = null,
            timelineEvents = appendTimelineEvent(
                current = emptyList(),
                category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                type = PracticeTimelineEventType.SESSION_RETRIED,
                labelFa = "تلاش مجدد شماره $nextRetry"
            )
        )
    }

    fun reset() {
        accumulatedElapsedMs = 0L
        runningStartedAtMs = null
        sessionOriginMonotonicMs = null
        eventSequence = 0
        goalReachedEventLogged = false
        val current = _uiState.value
        _uiState.value = current.copy(
            completedRepetitions = 0,
            elapsedSeconds = 0,
            status = PracticeSessionStatus.NOT_STARTED,
            sessionSaved = false,
            currentStepIndex = 0,
            selectedSelfAssessment = null,
            visualInteractionCount = 0,
            lastVisualInteractionGroupId = null,
            sessionStartedAtEpochMs = null,
            sessionEndedAtEpochMs = null,
            metronomeUsedInSession = false,
            audioSummary = PracticeAudioSessionSummary(),
            timelineEvents = emptyList(),
            completionSummary = null
        )
    }

    private fun maybeAppendGoalReached(state: PracticeSessionUiState): PracticeSessionUiState {
        if (!goalReachedEventLogged && state.isGoalReached) {
            goalReachedEventLogged = true
            return state.copy(
                timelineEvents = appendTimelineEvent(
                    current = state.timelineEvents,
                    category = PracticeTimelineEventCategory.SESSION_LIFECYCLE,
                    type = PracticeTimelineEventType.GOAL_REACHED,
                    labelFa = "هدف تمرینی تکمیل شد"
                )
            )
        }
        return state
    }

    private fun appendTimelineEvent(
        current: List<PracticeTimelineEvent>,
        category: PracticeTimelineEventCategory,
        type: PracticeTimelineEventType,
        labelFa: String,
        detailFa: String? = null
    ): List<PracticeTimelineEvent> {
        eventSequence += 1
        val event = PracticeTimelineEvent(
            eventId = "evt_${eventSequence}_${type.name.lowercase()}",
            relativeTimestampMs = relativeSessionTimestampMs(),
            category = category,
            type = type,
            labelFa = labelFa,
            detailFa = detailFa
        )
        return (current + event).takeLast(MAX_TIMELINE_EVENTS)
    }

    private fun relativeSessionTimestampMs(): Long {
        val nowMono = monotonicClockMs()
        val origin = sessionOriginMonotonicMs ?: nowMono.also { sessionOriginMonotonicMs = it }
        val monoDelta = (nowMono - origin).coerceAtLeast(0L)
        val liveDelta = runningStartedAtMs?.let { (nowMono - it).coerceAtLeast(0L) } ?: 0L
        val elapsedMs = (accumulatedElapsedMs + liveDelta).coerceAtLeast(0L)
        return maxOf(elapsedMs, monoDelta)
    }

    private fun flushRunningClock() {
        val started = runningStartedAtMs ?: return
        val delta = (monotonicClockMs() - started).coerceAtLeast(0L)
        accumulatedElapsedMs += delta
        runningStartedAtMs = null
    }

    private fun currentElapsedSeconds(): Int {
        val liveDelta = runningStartedAtMs?.let { (monotonicClockMs() - it).coerceAtLeast(0L) } ?: 0L
        return ((accumulatedElapsedMs + liveDelta) / 1_000L)
            .coerceAtLeast(0L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
    }

    companion object {
        const val MAX_TIMELINE_EVENTS = 64
    }
}

interface PracticeEngine {
    fun getReadinessReport(): PracticeReadinessReport
    fun checkLessonCompatibility(lesson: LessonDefinition): AssessmentResult?
    suspend fun logPlaceholderSession(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        instrumentSnapshot: PracticeInstrumentSnapshot? = null
    )
    suspend fun logGuidedPracticeSession(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        repetitionCount: Int,
        summaryFa: String,
        instrumentSnapshot: PracticeInstrumentSnapshot? = null
    )
}

class Phase1PracticeEngine(
    private val instrumentEngine: InstrumentEngine,
    private val audioEngine: AudioEngine,
    private val assessmentEngine: AssessmentEngine,
    private val progressEngine: ProgressEngine
) : PracticeEngine {

    override fun getReadinessReport(): PracticeReadinessReport {
        val summary = instrumentEngine.getLayoutSummary()
        return PracticeReadinessReport(
            activeInstrumentNameFa = summary?.persianName,
            activeInstrumentKharakCount = summary?.kharakCount,
            audioCapability = audioEngine.getCapabilityReport(),
            assessmentLiveImplemented = assessmentEngine.isLiveEvaluationImplemented,
            phaseNoticeFa = "حالت تمرین هدایت‌شده سنتور بدون نیاز به میکروفون فعال است. تشخیص خودکار نت و نمره‌دهی صوتی در این مرحله غیرفعال است."
        )
    }

    override fun checkLessonCompatibility(lesson: LessonDefinition): AssessmentResult? {
        val activeProfile = instrumentEngine.activeProfile.value ?: return null
        return assessmentEngine.evaluate(
            instrument = InstrumentProfileAssessmentAdapter(activeProfile),
            lesson = LessonAssessmentSpecAdapter(lesson),
            detectedEvents = emptyList()
        )
    }

    override suspend fun logPlaceholderSession(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        instrumentSnapshot: PracticeInstrumentSnapshot?
    ) {
        progressEngine.recordPlaceholderPracticeVisit(
            learnerId = learnerId,
            lessonId = lessonId,
            durationSeconds = durationSeconds,
            noteFa = "نشست پیش‌نمایش صفحه تمرین (بدون ارزیابی صوتی)",
            instrumentSnapshot = instrumentSnapshot?.toSnapshotRecord()
        )
    }

    override suspend fun logGuidedPracticeSession(
        learnerId: String,
        lessonId: String?,
        durationSeconds: Int,
        repetitionCount: Int,
        summaryFa: String,
        instrumentSnapshot: PracticeInstrumentSnapshot?
    ) {
        progressEngine.recordGuidedPracticeSession(
            learnerId = learnerId,
            lessonId = lessonId,
            durationSeconds = durationSeconds,
            repetitionCount = repetitionCount,
            summaryFa = summaryFa,
            instrumentSnapshot = instrumentSnapshot?.toSnapshotRecord()
        )
    }

    /**
     * Copies the session-pinned snapshot into the instrument-agnostic persistence record.
     * Values are copied by value at save time, so a later profile edit or deletion can never
     * rewrite what this session recorded.
     */
    private fun PracticeInstrumentSnapshot.toSnapshotRecord(): InstrumentSnapshotRecord =
        InstrumentSnapshotRecord(
            profileId = profileId,
            profileNameFa = profileNameFa,
            profileVersion = profileVersion,
            category = category.name,
            validationStatus = validationStatus.name,
            schemaVersion = InstrumentSnapshotRecord.SCHEMA_VERSION_V1
        )
}
