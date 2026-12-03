package com.example.santuracademy.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 2-A Unit Tests for AndroidAudioRecordInputSource and LiveAudioEngine
 * using an injected fake AudioRecordBackend (deterministic, no physical hardware required).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AudioInputSourceAndEngineTest {

    private class FakeAudioRecordSession(
        override val config: NegotiatedAudioConfig,
        private val frameGenerator: (readIndex: Int, dest: ShortArray) -> Int,
        private val failStart: Boolean = false
    ) : AudioRecordSession {
        private val readCounter = AtomicInteger(0)
        private val releasedFlag = AtomicBoolean(false)
        var startCount = 0
            private set
        var releaseCount = 0
            private set

        override val isReleased: Boolean
            get() = releasedFlag.get()

        override fun startRecording() {
            startCount += 1
            if (failStart) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.RECORDING_START_FAILED,
                    messageFa = "شروع ضبط در شبیه‌ساز با خطا مواجه شد."
                )
            }
        }

        override fun read(destination: ShortArray, offsetInShorts: Int, sizeInShorts: Int): Int {
            if (releasedFlag.get()) return -3 // ERROR_INVALID_OPERATION
            val idx = readCounter.getAndIncrement()
            return frameGenerator(idx, destination)
        }

        override fun stopAndRelease() {
            if (releasedFlag.compareAndSet(false, true)) {
                releaseCount += 1
            }
        }
    }

    private class FakeAudioRecordBackend(
        var hardwareAvailable: Boolean = true,
        var permissionGranted: Boolean = true,
        var supportedRates: Set<Int> = setOf(44100, 48000),
        var failInit: Boolean = false,
        var failStart: Boolean = false,
        var frameGenerator: (readIndex: Int, dest: ShortArray) -> Int = { idx, dest ->
            val value = ((idx + 1) * 1000).coerceAtMost(12000).toShort()
            for (i in dest.indices) dest[i] = if (i % 2 == 0) value else (-value).toShort()
            dest.size
        }
    ) : AudioRecordBackend {
        val createdSessions = mutableListOf<FakeAudioRecordSession>()

        override fun isMicrophoneHardwareAvailable(): Boolean = hardwareAvailable

        override fun hasRecordAudioPermission(): Boolean = permissionGranted

        override fun negotiateConfiguration(preferredSampleRates: List<Int>): NegotiatedAudioConfig? {
            val matched = preferredSampleRates.firstOrNull { it in supportedRates } ?: return null
            return NegotiatedAudioConfig(
                sampleRateHz = matched,
                channelCount = 1,
                sampleFormat = AudioSampleFormat.PCM_16BIT,
                minBufferSizeBytes = 2048,
                allocatedBufferSizeBytes = 4096,
                frameSampleCount = 256
            )
        }

        override fun openSession(config: NegotiatedAudioConfig): AudioRecordSession {
            if (failInit) {
                throw AudioCaptureException(
                    errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                    messageFa = "خطای مقداردهی اولیه در شبیه‌ساز."
                )
            }
            val session = FakeAudioRecordSession(config, frameGenerator, failStart = failStart)
            createdSessions.add(session)
            return session
        }
    }

    @Test
    fun `input source negotiates fallback sample rate, isolates frame buffers, and releases session cleanly`() = runBlocking {
        val backend = FakeAudioRecordBackend(
            supportedRates = setOf(48000) // Force fallback from 44100 -> 48000
        )
        val inputSource = AndroidAudioRecordInputSource(
            backend = backend,
            timeProviderMs = { 1000L },
            sessionIdFactory = { "rec_fixed_01" }
        )

        assertEquals(48000, inputSource.descriptor.preferredSampleRateHz)
        assertEquals(1, inputSource.descriptor.channelCount)
        assertTrue(inputSource.isCaptureImplemented())

        val frames = inputSource.openFrameStream().take(3).toList()
        assertEquals(3, frames.size)
        assertEquals(listOf(0L, 1L, 2L), frames.map { it.sequenceNumber })
        assertTrue(frames.all { it.sampleRateHz == 48000 && it.sessionId == "rec_fixed_01" && it.sampleCount == 256 })

        // Verify buffer ownership isolation: mutating frame 0 must not affect frame 1
        val originalFrame1Sample0 = frames[1].pcmSamples[0]
        frames[0].pcmSamples[0] = 32767
        assertEquals(originalFrame1Sample0, frames[1].pcmSamples[0])
        assertNotEquals(frames[0].pcmSamples[0], frames[1].pcmSamples[0])

        // Session must be released once stream completes via take(3)
        assertEquals(1, backend.createdSessions.size)
        assertTrue(backend.createdSessions.first().isReleased)
        assertEquals(1, backend.createdSessions.first().releaseCount)
    }

    @Test
    fun `input source prevents overlapping capture sessions and allows restart after cancellation`() = runBlocking {
        val backend = FakeAudioRecordBackend(
            frameGenerator = { _, dest ->
                Thread.sleep(15)
                dest.fill(2000)
                dest.size
            }
        )
        val inputSource = AndroidAudioRecordInputSource(backend = backend)

        val firstFrameReceived = AtomicBoolean(false)
        val job1 = launch {
            inputSource.openFrameStream().collect {
                firstFrameReceived.set(true)
            }
        }

        // Wait until first capture session is genuinely running
        withTimeout(3000) {
            while (!firstFrameReceived.get()) delay(10)
        }

        // Attempting a second simultaneous session must throw SESSION_ALREADY_ACTIVE
        var secondError: AudioCaptureException? = null
        try {
            inputSource.openFrameStream().first()
        } catch (e: AudioCaptureException) {
            secondError = e
        }
        assertEquals(AudioErrorCode.SESSION_ALREADY_ACTIVE, secondError?.errorCode)

        // Cancelling job1 must release the session and allow a new capture session afterwards
        job1.cancelAndJoin()
        assertTrue(backend.createdSessions.first().isReleased)

        val restartedFrame = inputSource.openFrameStream().first()
        assertEquals(0L, restartedFrame.sequenceNumber)
        assertTrue(backend.createdSessions.last().isReleased)
    }

    @Test
    fun `input source maps hardware, permission, rate, init, start, and read failures safely and releases resources`() = runBlocking {
        // 1. No microphone hardware
        val noMic = AndroidAudioRecordInputSource(FakeAudioRecordBackend(hardwareAvailable = false))
        assertFalse(noMic.descriptor.isHardwareAvailable)
        assertCaptureError(noMic, AudioErrorCode.NO_MICROPHONE_AVAILABLE)

        // 2. Permission denied
        val noPerm = AndroidAudioRecordInputSource(FakeAudioRecordBackend(permissionGranted = false))
        assertCaptureError(noPerm, AudioErrorCode.PERMISSION_DENIED)

        // 3. Unsupported sample rates
        val badRate = AndroidAudioRecordInputSource(FakeAudioRecordBackend(supportedRates = emptySet()))
        assertCaptureError(badRate, AudioErrorCode.UNSUPPORTED_SAMPLE_RATE)

        // 4. AudioRecord init failure
        val badInit = AndroidAudioRecordInputSource(FakeAudioRecordBackend(failInit = true))
        assertCaptureError(badInit, AudioErrorCode.AUDIO_RECORD_INIT_FAILED)

        // 5. Recording start failure -> session must still be released
        val badStartBackend = FakeAudioRecordBackend(failStart = true)
        assertCaptureError(AndroidAudioRecordInputSource(badStartBackend), AudioErrorCode.RECORDING_START_FAILED)
        assertTrue(badStartBackend.createdSessions.single().isReleased)

        // 6. Read failure mid-stream -> session must be released
        val readFailBackend = FakeAudioRecordBackend(
            frameGenerator = { idx, dest ->
                if (idx == 0) {
                    dest.fill(1500)
                    dest.size
                } else {
                    -6 // ERROR_DEAD_OBJECT
                }
            }
        )
        assertCaptureError(AndroidAudioRecordInputSource(readFailBackend), AudioErrorCode.RECORDING_READ_FAILED)
        assertTrue(readFailBackend.createdSessions.single().isReleased)
    }

    @Test
    fun `LiveAudioEngine manages permissions, live diagnostics, lifecycle stop, error recovery, and deferred pitch scope`() = runBlocking {
        val backend = FakeAudioRecordBackend(
            frameGenerator = { idx, dest ->
                Thread.sleep(10)
                val amp: Short = if (idx < 2) 70 else 4200
                for (i in dest.indices) dest[i] = if (i % 2 == 0) amp else (-amp).toShort()
                dest.size
            }
        )
        val inputSource = AndroidAudioRecordInputSource(backend = backend)
        val engine = LiveAudioEngine(
            inputSource = inputSource,
            diagnosticsAnalyzer = SignalDiagnosticsAnalyzer(
                DiagnosticsThresholds(requiredUsableFramesForReady = 2)
            )
        )

        // Scope verification: live capture & diagnostics active, pitch detection remains deferred
        val report = engine.getCapabilityReport()
        assertTrue(report.liveCaptureImplemented)
        assertTrue(report.signalDiagnosticsImplemented)
        assertFalse(report.pitchDetectionImplemented)
        assertFalse(engine.pitchDetector.isImplemented)

        // Without permission, start returns PermissionRequired
        val deniedResult = engine.requestStartCapture()
        assertTrue(deniedResult is RecordingState.PermissionRequired)

        // Update permission to PERMANENTLY_DENIED -> reflected accurately
        engine.updatePermissionState(MicrophonePermissionState.PERMANENTLY_DENIED)
        assertEquals(RecordingState.PermissionRequired(permanentlyDenied = true), engine.recordingState.value)

        // Grant permission & start live capture
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)
        val frameDeferred = async { engine.audioFrames.first() }
        val startState = engine.requestStartCapture()
        assertTrue(startState is RecordingState.Capturing)

        val firstFrame = withTimeout(3000) { frameDeferred.await() }
        assertTrue(engine.pitchDetector.analyzeFrame(firstFrame) is PitchDetectionResult.NotImplementedPhase1)

        // Wait for diagnostics to mark CalibrationStatus.READY
        withTimeout(3000) {
            while (engine.signalDiagnostics.value.calibrationStatus != CalibrationStatus.READY) {
                delay(15)
            }
        }
        assertTrue(engine.signalDiagnostics.value.isInputUsable)
        assertEquals(SignalActivityState.NORMAL_INPUT, engine.signalDiagnostics.value.activityState)

        // Calling requestStartCapture again while capturing does not open a duplicate session
        engine.requestStartCapture()
        assertEquals(1, backend.createdSessions.size)

        // Lifecycle stop releases session cleanly
        engine.stopCapture(lifecycleInterrupted = true)
        val stoppedState = engine.recordingState.value
        assertTrue(stoppedState is RecordingState.Stopped && stoppedState.wasLifecycleInterrupted)
        assertTrue(backend.createdSessions.single().isReleased)

        // Error recovery: simulate init failure, observe Error state, fix backend, retry succeeds
        backend.failInit = true
        engine.requestStartCapture()
        withTimeout(3000) {
            while (engine.recordingState.value !is RecordingState.Error) delay(10)
        }
        val errState = engine.recordingState.value as RecordingState.Error
        assertEquals(AudioErrorCode.AUDIO_RECORD_INIT_FAILED, errState.errorCode)
        assertTrue(errState.isRecoverable)

        backend.failInit = false
        val retryState = engine.requestStartCapture()
        assertTrue(retryState is RecordingState.Capturing)
        engine.stopCapture(lifecycleInterrupted = false)
        assertTrue(backend.createdSessions.last().isReleased)
    }

    private suspend fun assertCaptureError(source: AudioInputSource, expectedCode: AudioErrorCode) {
        var caught: AudioCaptureException? = null
        try {
            source.openFrameStream().collect { /* consume until error */ }
        } catch (e: AudioCaptureException) {
            caught = e
        }
        assertEquals("Expected error code $expectedCode", expectedCode, caught?.errorCode)
    }
}
