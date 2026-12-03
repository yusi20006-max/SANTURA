package com.example.santuracademy.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Phase 2-A + Phase 2-B + Phase 2-C + Phase 2-E Live Audio Engine.
 * Orchestrates real microphone capture via [AudioInputSource], computes digital [SignalDiagnostics],
 * estimates instrument-independent fundamental frequency in Hz via [FrequencyAnalyzer], runs
 * real-time onset detection, event segmentation, and temporal frequency tracking via [AudioEventProcessor],
 * and exposes the [AudioFrame] stream while remaining 100% independent of instrument profiles,
 * note mappings, tuning tables, and lesson content.
 *
 * Phase 2-E Reliability Guarantees:
 * - Monotonic [sessionGeneration] prevents stale cancelled sessions or delayed stop calls from
 *   overwriting newer session states during rapid start/stop transitions.
 * - Deterministic resource release on normal stop, error, cancellation, and lifecycle disposal.
 */
class LiveAudioEngine(
    private val inputSource: AudioInputSource,
    private val diagnosticsAnalyzer: SignalDiagnosticsAnalyzer = SignalDiagnosticsAnalyzer(),
    private val frequencyAnalyzer: FrequencyAnalyzer = YinFrequencyAnalyzer(),
    private val eventProcessor: AudioEventProcessor = AudioEventProcessor(),
    override val pitchDetector: PitchDetector = Phase1DeferredPitchDetector(),
    captureDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val engineScope: CoroutineScope = CoroutineScope(SupervisorJob() + captureDispatcher),
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) : AudioEngine {

    private val stateMutex = Mutex()
    private val sessionGeneration = AtomicLong(0L)
    @Volatile
    private var captureJob: Job? = null

    val isActiveCapture: Boolean
        get() = captureJob?.isActive == true

    private val _permissionState = MutableStateFlow(MicrophonePermissionState.NOT_REQUESTED)
    override val permissionState: StateFlow<MicrophonePermissionState> = _permissionState.asStateFlow()

    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    override val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _signalDiagnostics = MutableStateFlow(diagnosticsAnalyzer.inactiveDiagnostics())
    override val signalDiagnostics: StateFlow<SignalDiagnostics> = _signalDiagnostics.asStateFlow()

    private val _frequencyAnalysis = MutableStateFlow(
        FrequencyAnalysisResult.inactive(analyzerId = frequencyAnalyzer.analyzerId)
    )
    override val frequencyAnalysis: StateFlow<FrequencyAnalysisResult> = _frequencyAnalysis.asStateFlow()

    private val _eventEngineState = MutableStateFlow(AudioEventEngineState.inactive())
    override val eventEngineState: StateFlow<AudioEventEngineState> = _eventEngineState.asStateFlow()

    private val _audioFrames = MutableSharedFlow<AudioFrame>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val audioFrames: Flow<AudioFrame> = _audioFrames.asSharedFlow()

    override fun getAvailableInputSources(): List<AudioInputDescriptor> = listOf(inputSource.descriptor)

    override fun getCapabilityReport(): AudioEngineCapabilityReport = AudioEngineCapabilityReport(
        microphoneContractDefined = true,
        liveCaptureImplemented = inputSource.isCaptureImplemented(),
        signalDiagnosticsImplemented = true,
        frequencyAnalysisImplemented = true,
        onsetAndEventTrackingImplemented = true,
        pitchDetectionImplemented = pitchDetector.isImplemented,
        summaryFa = "دریافت زنده میکروفون (AudioRecord)، پایش سیگنال دیجیتال (dBFS)، تخمین فرکانس پایه (هرتز) و تشخیص رویداد و ردیابی زمانی (فاز ۲-ج) فعال است؛ نگاشت نت سنتور و ارزیابی اجرا در فازهای بعدی اضافه می‌شود."
    )

    override fun updatePermissionGranted(granted: Boolean) {
        val current = _permissionState.value
        val next = when {
            granted -> MicrophonePermissionState.GRANTED
            current == MicrophonePermissionState.PERMANENTLY_DENIED -> MicrophonePermissionState.PERMANENTLY_DENIED
            current == MicrophonePermissionState.NOT_REQUESTED -> MicrophonePermissionState.NOT_REQUESTED
            else -> MicrophonePermissionState.DENIED
        }
        updatePermissionState(next)
    }

    override fun updatePermissionState(state: MicrophonePermissionState) {
        _permissionState.value = state
        when (state) {
            MicrophonePermissionState.GRANTED -> {
                if (_recordingState.value is RecordingState.PermissionRequired) {
                    _recordingState.value = RecordingState.Idle
                }
            }
            MicrophonePermissionState.DENIED,
            MicrophonePermissionState.PERMANENTLY_DENIED -> {
                val permanentlyDenied = state == MicrophonePermissionState.PERMANENTLY_DENIED
                if (captureJob?.isActive == true) {
                    // Permission revoked mid-capture: immediately invalidate session & release mic
                    sessionGeneration.incrementAndGet()
                    val jobToCancel = captureJob
                    captureJob = null
                    jobToCancel?.cancel()
                    _recordingState.value = RecordingState.PermissionRequired(permanentlyDenied = permanentlyDenied)
                    _signalDiagnostics.value = diagnosticsAnalyzer.inactiveDiagnostics(
                        statusNoteFa = "مجوز میکروفون لغو شد و دریافت صدا فوراً متوقف گردید."
                    )
                    _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
                        analyzerId = frequencyAnalyzer.analyzerId,
                        messageFa = "به دلیل لغو مجوز میکروفون، تحلیل فرکانس متوقف شد."
                    )
                    _eventEngineState.value = eventProcessor.flushAndDeactivate(
                        messageFa = "به دلیل لغو مجوز میکروفون، تشخیص رویداد متوقف شد."
                    )
                    engineScope.launch {
                        runCatching { inputSource.stop() }
                    }
                } else {
                    _recordingState.value = RecordingState.PermissionRequired(permanentlyDenied = permanentlyDenied)
                }
            }
            MicrophonePermissionState.NOT_REQUESTED -> {
                if (captureJob?.isActive != true) {
                    _recordingState.value = RecordingState.Idle
                }
            }
        }
    }

    override suspend fun requestStartCapture(): RecordingState = stateMutex.withLock {
        val currentJob = captureJob
        if (currentJob != null && currentJob.isActive) {
            return@withLock _recordingState.value
        }

        val perm = _permissionState.value
        if (perm != MicrophonePermissionState.GRANTED) {
            val req = RecordingState.PermissionRequired(
                permanentlyDenied = perm == MicrophonePermissionState.PERMANENTLY_DENIED
            )
            _recordingState.value = req
            return@withLock req
        }

        val descriptor = inputSource.descriptor
        if (!descriptor.isHardwareAvailable) {
            val err = RecordingState.Error(
                messageFa = "میکروفون سخت‌افزاری روی این دستگاه در دسترس نیست.",
                errorCode = AudioErrorCode.NO_MICROPHONE_AVAILABLE,
                isRecoverable = false
            )
            _recordingState.value = err
            return@withLock err
        }

        val myGeneration = sessionGeneration.incrementAndGet()
        _recordingState.value = RecordingState.Preparing
        _signalDiagnostics.value = diagnosticsAnalyzer.reset()
        _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
            analyzerId = frequencyAnalyzer.analyzerId,
            messageFa = "در انتظار دریافت اولین فریم صوتی برای تخمین فرکانس..."
        )
        _eventEngineState.value = eventProcessor.reset(
            messageFa = "در انتظار دریافت اولین فریم صوتی برای تشخیص رویداد..."
        )

        val startedAt = timeProviderMs()
        val initialCapturing = RecordingState.Capturing(
            activeSourceId = descriptor.sourceId,
            startedAtMs = startedAt,
            sampleRateHz = descriptor.preferredSampleRateHz,
            channelCount = descriptor.channelCount,
            sampleFormat = descriptor.sampleFormat
        )
        _recordingState.value = initialCapturing

        val job = engineScope.launch {
            try {
                inputSource.openFrameStream().collect { frame ->
                    if (sessionGeneration.get() != myGeneration) return@collect
                    val currentState = _recordingState.value
                    if (currentState is RecordingState.Capturing && currentState.sessionId != frame.sessionId) {
                        _recordingState.value = currentState.copy(
                            sessionId = frame.sessionId,
                            sampleRateHz = frame.sampleRateHz,
                            channelCount = frame.channelCount,
                            sampleFormat = frame.sampleFormat
                        )
                    }
                    _signalDiagnostics.value = diagnosticsAnalyzer.analyzeFrame(frame)
                    val freqResult = frequencyAnalyzer.analyzeFrame(frame)
                    _frequencyAnalysis.value = freqResult
                    _eventEngineState.value = eventProcessor.processFrame(frame, freqResult)
                    _audioFrames.tryEmit(frame)
                }
                if (sessionGeneration.get() == myGeneration && _recordingState.value is RecordingState.Capturing) {
                    _recordingState.value = RecordingState.Stopped(
                        reasonFa = "تست میکروفون به پایان رسید."
                    )
                    _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
                        analyzerId = frequencyAnalyzer.analyzerId,
                        messageFa = "تست میکروفون به پایان رسید؛ تحلیل فرکانس متوقف شد."
                    )
                    _eventEngineState.value = eventProcessor.flushAndDeactivate(
                        messageFa = "تست میکروفون به پایان رسید؛ تشخیص رویداد صوتی متوقف شد."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (ace: AudioCaptureException) {
                if (sessionGeneration.get() == myGeneration) {
                    _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
                        analyzerId = frequencyAnalyzer.analyzerId,
                        messageFa = "تحلیل فرکانس به دلیل خطای دریافت صدا متوقف شد."
                    )
                    _eventEngineState.value = eventProcessor.flushAndDeactivate(
                        messageFa = "تشخیص رویداد صوتی به دلیل خطای دریافت صدا متوقف شد."
                    )
                    _recordingState.value = when (ace.errorCode) {
                        AudioErrorCode.PERMISSION_DENIED -> {
                            _permissionState.value = MicrophonePermissionState.DENIED
                            RecordingState.PermissionRequired(permanentlyDenied = false)
                        }
                        AudioErrorCode.PERMISSION_PERMANENTLY_DENIED -> {
                            _permissionState.value = MicrophonePermissionState.PERMANENTLY_DENIED
                            RecordingState.PermissionRequired(permanentlyDenied = true)
                        }
                        else -> RecordingState.Error(
                            messageFa = ace.messageFa,
                            errorCode = ace.errorCode,
                            isRecoverable = ace.isRecoverable
                        )
                    }
                }
            } catch (_: Throwable) {
                if (sessionGeneration.get() == myGeneration) {
                    _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
                        analyzerId = frequencyAnalyzer.analyzerId,
                        messageFa = "تحلیل فرکانس به دلیل خطای غیرمنتظره متوقف شد."
                    )
                    _eventEngineState.value = eventProcessor.flushAndDeactivate(
                        messageFa = "تشخیص رویداد صوتی به دلیل خطای غیرمنتظره متوقف شد."
                    )
                    _recordingState.value = RecordingState.Error(
                        messageFa = "خطای غیرمنتظره هنگام دریافت صدا از میکروفون رخ داد.",
                        errorCode = AudioErrorCode.RECORDING_READ_FAILED,
                        isRecoverable = true
                    )
                }
            } finally {
                if (sessionGeneration.get() == myGeneration) {
                    captureJob = null
                }
            }
        }
        captureJob = job
        return@withLock initialCapturing
    }

    override suspend fun stopCapture(lifecycleInterrupted: Boolean) {
        val jobToStop: Job?
        val stopGeneration: Long
        stateMutex.withLock {
            stopGeneration = sessionGeneration.incrementAndGet()
            jobToStop = captureJob
            captureJob = null
        }

        if (jobToStop != null) {
            runCatching { inputSource.stop() }
            jobToStop.cancel()
            runCatching { jobToStop.join() }
        } else {
            runCatching { inputSource.stop() }
        }

        stateMutex.withLock {
            // If a newer requestStartCapture() already superseded this stop, never clobber its state
            if (sessionGeneration.get() != stopGeneration) return@withLock

            val nextState = when {
                _permissionState.value == MicrophonePermissionState.PERMANENTLY_DENIED ->
                    RecordingState.PermissionRequired(permanentlyDenied = true)
                _permissionState.value == MicrophonePermissionState.DENIED ->
                    RecordingState.PermissionRequired(permanentlyDenied = false)
                lifecycleInterrupted && jobToStop != null ->
                    RecordingState.Stopped(
                        reasonFa = "به دلیل خروج از صفحه یا تغییر وضعیت برنامه، میکروفون به‌طور خودکار متوقف و آزاد شد.",
                        wasLifecycleInterrupted = true
                    )
                jobToStop != null ->
                    RecordingState.Stopped(
                        reasonFa = "تست میکروفون متوقف شد و منابع صوتی آزاد شدند.",
                        wasLifecycleInterrupted = false
                    )
                else -> RecordingState.Idle
            }
            _recordingState.value = nextState
            _signalDiagnostics.value = diagnosticsAnalyzer.inactiveDiagnostics(
                statusNoteFa = if (lifecycleInterrupted && jobToStop != null) {
                    "ضبط صدا در پی تغییر چرخه حیات صفحه متوقف شد. برای ادامه دوباره شروع کنید."
                } else {
                    "تست میکروفون متوقف است."
                }
            )
            _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(
                analyzerId = frequencyAnalyzer.analyzerId,
                messageFa = if (lifecycleInterrupted && jobToStop != null) {
                    "تحلیل فرکانس همراه با توقف میکروفون در تغییر چرخه حیات صفحه متوقف شد."
                } else {
                    "تحلیل فرکانس غیرفعال است. برای مشاهده فرکانس پایه (هرتز)، تست میکروفون را شروع کنید."
                }
            )
            _eventEngineState.value = eventProcessor.flushAndDeactivate(
                messageFa = if (lifecycleInterrupted && jobToStop != null) {
                    "تشخیص رویداد صوتی همراه با توقف میکروفون در تغییر چرخه حیات صفحه متوقف شد."
                } else {
                    "تشخیص رویداد صوتی و ردیابی زمانی غیرفعال است. برای شروع، تست میکروفون را فعال کنید."
                }
            )
        }
    }

    override fun resetDiagnostics() {
        _signalDiagnostics.value = diagnosticsAnalyzer.reset()
        _frequencyAnalysis.value = FrequencyAnalysisResult.inactive(analyzerId = frequencyAnalyzer.analyzerId)
        _eventEngineState.value = eventProcessor.reset()
    }
}
