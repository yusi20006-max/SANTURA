package com.example.santuracademy.audio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.sin

/**
 * Phase 2-E Task H: Exhaustive Audio Lifecycle & Reliability Tests.
 *
 * Covers all 12 required scenarios:
 * 1. Start once
 * 2. Duplicate start (idempotent, single active session)
 * 3. Stop once
 * 4. Duplicate stop (idempotent, safe)
 * 5. Start after stop (clean re-acquisition)
 * 6. Permission denied & permanently denied
 * 7. AudioRecord init failure
 * 8. Unsupported sample rate, channel config, and audio format validation
 * 9. Coroutine cancellation cleanup
 * 10. Guaranteed resource release (including stop racing with openSession)
 * 11. Rapid start/stop bursts (generation token prevents stale state overwrite)
 * 12. Lifecycle interruption disposal state reporting
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AudioLifecycleReliabilityTest {

    private class ControllableSession(
        override val config: NegotiatedAudioConfig,
        private val framesToEmit: Int = 4,
        private val delayPerReadMs: Long = 0L
    ) : AudioRecordSession {
        private val releasedFlag = AtomicBoolean(false)
        val releaseCallCount = AtomicInteger(0)
        val startCallCount = AtomicInteger(0)
        private val readsDone = AtomicInteger(0)

        override val isReleased: Boolean
            get() = releasedFlag.get()

        override fun startRecording() {
            startCallCount.incrementAndGet()
        }

        override fun read(destination: ShortArray, offsetInShorts: Int, sizeInShorts: Int): Int {
            if (releasedFlag.get()) return -3
            if (delayPerReadMs > 0L) {
                try {
                    Thread.sleep(delayPerReadMs)
                } catch (_: InterruptedException) {
                    return -3
                }
            }
            if (releasedFlag.get()) return -3
            val n = readsDone.incrementAndGet()
            if (n > framesToEmit) {
                // Block gently until released so session stays alive until stop()
                while (!releasedFlag.get()) {
                    try {
                        Thread.sleep(5)
                    } catch (_: InterruptedException) {
                        return -3
                    }
                }
                return -3
            }
            for (i in 0 until sizeInShorts) {
                destination[offsetInShorts + i] =
                    (sin(2.0 * PI * 440.0 * i / config.sampleRateHz) * 14_000.0).toInt().toShort()
            }
            return sizeInShorts
        }

        override fun stopAndRelease() {
            releaseCallCount.incrementAndGet()
            releasedFlag.set(true)
        }
    }

    private class FakeBackend(
        var hwAvailable: Boolean = true,
        var permissionGranted: Boolean = true,
        var negotiatedConfig: NegotiatedAudioConfig? = NegotiatedAudioConfig(
            sampleRateHz = 44100,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            minBufferSizeBytes = 4096,
            allocatedBufferSizeBytes = 8192,
            frameSampleCount = 2048
        ),
        var openSessionError: AudioCaptureException? = null,
        var delayOpenSessionMs: Long = 0L,
        var sessionDelayPerReadMs: Long = 2L
    ) : AudioRecordBackend {
        val openedSessions = mutableListOf<ControllableSession>()
        val openSessionCalls = AtomicInteger(0)

        override fun isMicrophoneHardwareAvailable(): Boolean = hwAvailable
        override fun hasRecordAudioPermission(): Boolean = permissionGranted
        override fun negotiateConfiguration(preferredSampleRates: List<Int>): NegotiatedAudioConfig? = negotiatedConfig
        override fun openSession(config: NegotiatedAudioConfig): AudioRecordSession {
            openSessionCalls.incrementAndGet()
            if (delayOpenSessionMs > 0L) {
                Thread.sleep(delayOpenSessionMs)
            }
            openSessionError?.let { throw it }
            val session = ControllableSession(config, framesToEmit = 20, delayPerReadMs = sessionDelayPerReadMs)
            synchronized(openedSessions) { openedSessions.add(session) }
            return session
        }
    }

    @Test
    fun `start once, duplicate start, stop once, duplicate stop, and restart after stop work deterministically`() = runBlocking {
        val backend = FakeBackend()
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
        val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        // 1. Start once
        val s1 = engine.requestStartCapture()
        assertTrue(s1 is RecordingState.Capturing)
        assertTrue(engine.isActiveCapture)

        // Wait for at least one frame to confirm live streaming
        val firstFrame = engine.audioFrames.first()
        assertEquals(44100, firstFrame.sampleRateHz)
        assertEquals(1, backend.openSessionCalls.get())

        // 2. Duplicate start must be idempotent and NOT open a second session
        val s2 = engine.requestStartCapture()
        assertTrue(s2 is RecordingState.Capturing)
        assertEquals(1, backend.openSessionCalls.get())

        // 3. Stop once releases hardware session cleanly
        engine.stopCapture(lifecycleInterrupted = false)
        assertFalse(engine.isActiveCapture)
        assertTrue(engine.recordingState.value is RecordingState.Stopped)
        assertTrue(backend.openedSessions.single().isReleased)

        // 4. Duplicate stop is completely safe & idempotent
        engine.stopCapture(lifecycleInterrupted = false)
        assertFalse(engine.isActiveCapture)
        assertTrue(engine.recordingState.value is RecordingState.Idle)

        // 5. Start after stop cleanly creates a fresh session
        val s3 = engine.requestStartCapture()
        assertTrue(s3 is RecordingState.Capturing)
        engine.audioFrames.first()
        assertEquals(2, backend.openSessionCalls.get())

        engine.stopCapture(lifecycleInterrupted = true)
        val stopped = engine.recordingState.value as RecordingState.Stopped
        assertTrue(stopped.wasLifecycleInterrupted)
        assertTrue(backend.openedSessions.all { it.isReleased })
    }

    @Test
    fun `permission denied and permanently denied block capture without touching hardware`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeBackend(permissionGranted = false)
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = dispatcher)
        val engine = LiveAudioEngine(inputSource = source, captureDispatcher = dispatcher)

        engine.updatePermissionState(MicrophonePermissionState.DENIED)
        val r1 = engine.requestStartCapture()
        assertEquals(RecordingState.PermissionRequired(permanentlyDenied = false), r1)
        assertEquals(0, backend.openSessionCalls.get())

        engine.updatePermissionState(MicrophonePermissionState.PERMANENTLY_DENIED)
        val r2 = engine.requestStartCapture()
        assertEquals(RecordingState.PermissionRequired(permanentlyDenied = true), r2)
        assertEquals(0, backend.openSessionCalls.get())
    }

    @Test
    fun `AudioRecord init failure transitions cleanly to recoverable Error without leaking session`() = runBlocking {
        val backend = FakeBackend(
            openSessionError = AudioCaptureException(
                errorCode = AudioErrorCode.AUDIO_RECORD_INIT_FAILED,
                messageFa = "مقداردهی اولیه میکروفون با خطا مواجه شد."
            )
        )
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
        val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        engine.requestStartCapture()
        // Wait briefly for collector to receive the thrown exception
        var attempts = 0
        while (engine.recordingState.value !is RecordingState.Error && attempts++ < 50) {
            delay(10)
        }

        val err = engine.recordingState.value as RecordingState.Error
        assertEquals(AudioErrorCode.AUDIO_RECORD_INIT_FAILED, err.errorCode)
        assertFalse(engine.isActiveCapture)
        assertTrue(backend.openedSessions.isEmpty())
    }

    @Test
    fun `unsupported sample rate, unsupported channel config, and invalid buffer size are rejected before opening AudioRecord`() = runBlocking {
        // Case A: null negotiation -> UNSUPPORTED_SAMPLE_RATE
        run {
            val backend = FakeBackend(negotiatedConfig = null)
            val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
            val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
            engine.updatePermissionState(MicrophonePermissionState.GRANTED)
            engine.requestStartCapture()
            var tries = 0
            while (engine.recordingState.value !is RecordingState.Error && tries++ < 50) delay(10)
            val err = engine.recordingState.value as RecordingState.Error
            assertEquals(AudioErrorCode.UNSUPPORTED_SAMPLE_RATE, err.errorCode)
            assertEquals(0, backend.openSessionCalls.get())
        }

        // Case B: out-of-range sample rate -> UNSUPPORTED_SAMPLE_RATE
        run {
            val backend = FakeBackend(
                negotiatedConfig = NegotiatedAudioConfig(4000, 1, AudioSampleFormat.PCM_16BIT, 2048, 4096, 1024)
            )
            val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
            val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
            engine.updatePermissionState(MicrophonePermissionState.GRANTED)
            engine.requestStartCapture()
            var tries = 0
            while (engine.recordingState.value !is RecordingState.Error && tries++ < 50) delay(10)
            val err = engine.recordingState.value as RecordingState.Error
            assertEquals(AudioErrorCode.UNSUPPORTED_SAMPLE_RATE, err.errorCode)
            assertEquals(0, backend.openSessionCalls.get())
        }

        // Case C: stereo channel count (2 != 1) -> UNSUPPORTED_CHANNEL_CONFIG
        run {
            val backend = FakeBackend(
                negotiatedConfig = NegotiatedAudioConfig(44100, 2, AudioSampleFormat.PCM_16BIT, 4096, 8192, 2048)
            )
            val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
            val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
            engine.updatePermissionState(MicrophonePermissionState.GRANTED)
            engine.requestStartCapture()
            var tries = 0
            while (engine.recordingState.value !is RecordingState.Error && tries++ < 50) delay(10)
            val err = engine.recordingState.value as RecordingState.Error
            assertEquals(AudioErrorCode.UNSUPPORTED_CHANNEL_CONFIG, err.errorCode)
            assertEquals(0, backend.openSessionCalls.get())
        }

        // Case D: zero frame size -> AUDIO_RECORD_INIT_FAILED
        run {
            val backend = FakeBackend(
                negotiatedConfig = NegotiatedAudioConfig(44100, 1, AudioSampleFormat.PCM_16BIT, 4096, 8192, 0)
            )
            val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
            val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
            engine.updatePermissionState(MicrophonePermissionState.GRANTED)
            engine.requestStartCapture()
            var tries = 0
            while (engine.recordingState.value !is RecordingState.Error && tries++ < 50) delay(10)
            val err = engine.recordingState.value as RecordingState.Error
            assertEquals(AudioErrorCode.AUDIO_RECORD_INIT_FAILED, err.errorCode)
            assertEquals(0, backend.openSessionCalls.get())
        }
    }

    @Test
    fun `coroutine cancellation releases underlying AudioRecordSession deterministically`() = runBlocking {
        val backend = FakeBackend(sessionDelayPerReadMs = 5L)
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
        val firstFrameReceived = CompletableDeferred<Unit>()

        val job = launch {
            source.openFrameStream().collect {
                firstFrameReceived.complete(Unit)
            }
        }
        firstFrameReceived.await()
        job.cancel()
        job.join()

        assertEquals(1, backend.openedSessions.size)
        assertTrue("Cancelled stream must release AudioRecordSession", backend.openedSessions.single().isReleased)
    }

    @Test
    fun `stop racing with slow openSession aborts before startRecording and releases freshly opened session`() = runBlocking {
        val backend = FakeBackend(delayOpenSessionMs = 60L, sessionDelayPerReadMs = 5L)
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)

        val streamJob = launch {
            source.openFrameStream().collect { }
        }
        // Trigger stop while openSession is still sleeping
        delay(20L)
        source.stop()
        streamJob.join()

        if (backend.openedSessions.isNotEmpty()) {
            val session = backend.openedSessions.single()
            assertTrue("Session opened during stop race must be released", session.isReleased)
            assertEquals("Session aborted during stop race must never startRecording()", 0, session.startCallCount.get())
        }
    }

    @Test
    fun `rapid start-stop bursts maintain consistent state and leak zero unreleased sessions`() = runBlocking {
        val backend = FakeBackend(sessionDelayPerReadMs = 1L)
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = Dispatchers.IO)
        val engine = LiveAudioEngine(inputSource = source, captureDispatcher = Dispatchers.Default)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        repeat(8) { cycle ->
            val started = engine.requestStartCapture()
            assertTrue("Cycle $cycle should enter Capturing", started is RecordingState.Capturing)
            delay(15)
            engine.stopCapture(lifecycleInterrupted = cycle % 2 == 0)
            assertFalse("Cycle $cycle must not stay active after stop", engine.isActiveCapture)
        }

        // Final verification: every single opened session is released and engine is cleanly stopped
        assertTrue("All opened sessions across rapid bursts must be released", backend.openedSessions.all { it.isReleased })
        assertTrue(
            "Final state must be Stopped or Idle, got ${engine.recordingState.value}",
            engine.recordingState.value is RecordingState.Stopped || engine.recordingState.value is RecordingState.Idle
        )
    }

    @Test
    fun `rapid start after stop does not get overwritten by stale stop transition`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val backend = FakeBackend(sessionDelayPerReadMs = 0L)
        val source = AndroidAudioRecordInputSource(backend = backend, captureDispatcher = dispatcher)
        val engine = LiveAudioEngine(inputSource = source, captureDispatcher = dispatcher)
        engine.updatePermissionState(MicrophonePermissionState.GRANTED)

        engine.requestStartCapture()
        engine.stopCapture(lifecycleInterrupted = false)
        val restarted = engine.requestStartCapture()
        assertTrue(restarted is RecordingState.Capturing)
        assertTrue(engine.recordingState.value is RecordingState.Capturing)

        engine.stopCapture(lifecycleInterrupted = false)
        advanceUntilIdle()
        assertFalse(engine.isActiveCapture)
    }
}
