package com.example.santuracademy.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight, offline, lifecycle-safe metronome engine for SANTURA Academy rhythm practice.
 *
 * - Runs beat scheduling off the Android UI thread using structured coroutines.
 * - Uses monotonic drift-corrected target timestamps so tempo stays steady while running.
 * - Supports live BPM and meter changes (2/4, 3/4, 4/4, compound 6/8) without restarts.
 * - Cleanly stops on screen exit / ON_STOP and releases AudioTrack resources in [release].
 */
class MetronomeEngine(
    private val soundPlayer: MetronomeSoundPlayer = AndroidAudioTrackMetronomePlayer(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val monotonicClockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val delayMillis: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var tickJob: Job? = null

    private val _uiState = MutableStateFlow(
        MetronomeUiState(audioPlaybackAvailable = soundPlayer.isAvailable)
    )
    val uiState: StateFlow<MetronomeUiState> = _uiState.asStateFlow()

    fun start() {
        if (_uiState.value.isRunning && tickJob?.isActive == true) return
        tickJob?.cancel()
        val initial = _uiState.value.copy(
            isRunning = true,
            currentBeatIndex = -1,
            currentAccent = null
        )
        _uiState.value = initial

        tickJob = scope.launch {
            var nextBeatIndex = 0
            var nextTickAtMs = monotonicClockMs()
            while (isActive && _uiState.value.isRunning) {
                val snapshot = _uiState.value
                val meter = snapshot.meter
                val beatIndex = nextBeatIndex % meter.beatsPerMeasure
                val accent = meter.accentAt(beatIndex)

                _uiState.value = _uiState.value.copy(
                    currentBeatIndex = beatIndex,
                    currentAccent = accent,
                    tickCount = _uiState.value.tickCount + 1L
                )

                if (_uiState.value.soundEnabled && soundPlayer.isAvailable) {
                    runCatching { soundPlayer.playBeat(accent) }
                }

                nextBeatIndex = (beatIndex + 1) % meter.beatsPerMeasure
                val intervalMs = _uiState.value.meter.tickIntervalMs(_uiState.value.bpm)
                nextTickAtMs += intervalMs
                val now = monotonicClockMs()
                val sleepMs = (nextTickAtMs - now).coerceIn(10L, intervalMs)
                if (now > nextTickAtMs + intervalMs) {
                    // Recover cleanly if OS paused the thread; never burst clicks.
                    nextTickAtMs = now
                }
                delayMillis(sleepMs)
            }
        }
    }

    fun stop() {
        tickJob?.cancel()
        tickJob = null
        val current = _uiState.value
        if (current.isRunning || current.currentBeatIndex != -1) {
            _uiState.value = current.copy(
                isRunning = false,
                currentBeatIndex = -1,
                currentAccent = null
            )
        }
    }

    fun toggleRunning() {
        if (_uiState.value.isRunning) stop() else start()
    }

    fun setBpm(bpm: Int) {
        val clamped = bpm.coerceIn(MetronomeConfig.MIN_BPM, MetronomeConfig.MAX_BPM)
        if (_uiState.value.bpm != clamped) {
            _uiState.value = _uiState.value.copy(bpm = clamped)
        }
    }

    fun adjustBpm(delta: Int) {
        setBpm(_uiState.value.bpm + delta)
    }

    fun setMeter(meter: MetronomeMeter) {
        if (_uiState.value.meter == meter) return
        val wasRunning = _uiState.value.isRunning
        if (wasRunning) {
            stop()
            _uiState.value = _uiState.value.copy(meter = meter)
            start()
        } else {
            _uiState.value = _uiState.value.copy(
                meter = meter,
                currentBeatIndex = -1,
                currentAccent = null
            )
        }
    }

    fun toggleSound() {
        _uiState.value = _uiState.value.copy(soundEnabled = !_uiState.value.soundEnabled)
    }

    fun setSoundEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(soundEnabled = enabled)
    }

    fun release() {
        stop()
        runCatching { soundPlayer.release() }
        scope.cancel()
    }
}

/**
 * Lightweight Android [AudioTrack]-backed click synthesizer generating short, neutral
 * woodblock-like percussive transients (no musical pitch claims, zero audio file assets).
 * Gracefully degrades to silent/visual-only mode if AudioTrack initialization is unavailable
 * (e.g., headless JVM / Robolectric).
 */
class AndroidAudioTrackMetronomePlayer(
    private val sampleRateHz: Int = 22_050
) : MetronomeSoundPlayer {

    private val lock = Any()
    private var released = false
    private var audioTrack: AudioTrack? = null
    private var available: Boolean = true

    private val primaryClickPcm: ShortArray by lazy {
        synthesizePercussiveClick(sampleRateHz, durationMs = 22, carrierHz = 1_450.0, gain = 0.85)
    }
    private val secondaryClickPcm: ShortArray by lazy {
        synthesizePercussiveClick(sampleRateHz, durationMs = 18, carrierHz = 1_080.0, gain = 0.62)
    }
    private val weakClickPcm: ShortArray by lazy {
        synthesizePercussiveClick(sampleRateHz, durationMs = 14, carrierHz = 820.0, gain = 0.42)
    }

    override val isAvailable: Boolean
        get() = available && !released

    override fun playBeat(accent: MetronomeBeatAccent) {
        synchronized(lock) {
            if (released || !available) return
            val pcm = when (accent) {
                MetronomeBeatAccent.PRIMARY -> primaryClickPcm
                MetronomeBeatAccent.SECONDARY -> secondaryClickPcm
                MetronomeBeatAccent.WEAK -> weakClickPcm
            }
            val track = ensureTrackLocked(pcm.size * 2) ?: return
            runCatching {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                track.write(pcm, 0, pcm.size, AudioTrack.WRITE_NON_BLOCKING)
            }
        }
    }

    override fun release() {
        synchronized(lock) {
            released = true
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.stop()
                audioTrack?.release()
            }
            audioTrack = null
        }
    }

    private fun ensureTrackLocked(minPayloadBytes: Int): AudioTrack? {
        audioTrack?.let { existing ->
            if (existing.state == AudioTrack.STATE_INITIALIZED) {
                return existing
            }
        }
        return runCatching {
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(minPayloadBytes * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRateHz)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuffer)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                available = false
                null
            } else {
                audioTrack = track
                track
            }
        }.getOrElse {
            available = false
            null
        }
    }

    companion object {
        internal fun synthesizePercussiveClick(
            sampleRateHz: Int,
            durationMs: Int,
            carrierHz: Double,
            gain: Double
        ): ShortArray {
            val sampleCount = ((sampleRateHz * durationMs) / 1000).coerceAtLeast(64)
            val output = ShortArray(sampleCount)
            val decayRate = 8.5 / sampleCount.toDouble()
            for (i in 0 until sampleCount) {
                val t = i.toDouble() / sampleRateHz.toDouble()
                val attack = if (i < 16) i.toDouble() / 16.0 else 1.0
                val envelope = attack * exp(-decayRate * i)
                val body = sin(2.0 * PI * carrierHz * t) + 0.35 * sin(2.0 * PI * carrierHz * 1.73 * t)
                val normalized = (body * envelope * gain).coerceIn(-1.0, 1.0)
                output[i] = (normalized * Short.MAX_VALUE).toInt().toShort()
            }
            return output
        }
    }
}
