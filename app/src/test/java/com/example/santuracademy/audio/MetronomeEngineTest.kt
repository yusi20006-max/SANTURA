package com.example.santuracademy.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MetronomeEngineTest {

    @Test
    fun `curriculum meters define accurate beat counts, accents, and compound 6-8 subdivision`() {
        assertEquals(2, MetronomeMeter.TWO_FOUR.beatsPerMeasure)
        assertFalse(MetronomeMeter.TWO_FOUR.isCompound)
        assertEquals(
            listOf(MetronomeBeatAccent.PRIMARY, MetronomeBeatAccent.WEAK),
            MetronomeMeter.TWO_FOUR.beatAccents
        )
        assertEquals(1_000L, MetronomeMeter.TWO_FOUR.tickIntervalMs(60))

        assertEquals(3, MetronomeMeter.THREE_FOUR.beatsPerMeasure)
        assertEquals(
            listOf(MetronomeBeatAccent.PRIMARY, MetronomeBeatAccent.WEAK, MetronomeBeatAccent.WEAK),
            MetronomeMeter.THREE_FOUR.beatAccents
        )

        assertEquals(4, MetronomeMeter.FOUR_FOUR.beatsPerMeasure)
        assertEquals(
            listOf(
                MetronomeBeatAccent.PRIMARY,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.SECONDARY,
                MetronomeBeatAccent.WEAK
            ),
            MetronomeMeter.FOUR_FOUR.beatAccents
        )

        // Compound duple 6/8: 2 dotted-quarter pulses = 6 eighth-note subdivisions accented on 1 and 4
        assertEquals(6, MetronomeMeter.SIX_EIGHT.beatsPerMeasure)
        assertTrue(MetronomeMeter.SIX_EIGHT.isCompound)
        assertEquals(
            listOf(
                MetronomeBeatAccent.PRIMARY,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.SECONDARY,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.WEAK
            ),
            MetronomeMeter.SIX_EIGHT.beatAccents
        )
        // At 60 BPM dotted-quarter pulse -> 180 eighth-notes/min -> 333ms per tick (NOT 1000ms)
        assertEquals(333L, MetronomeMeter.SIX_EIGHT.tickIntervalMs(60))
    }

    @Test
    fun `tempo clamping and beginner presets stay within safe boundaries`() {
        val player = NoOpMetronomeSoundPlayer()
        val engine = MetronomeEngine(soundPlayer = player)
        try {
            assertEquals(MetronomeConfig.DEFAULT_BPM, engine.uiState.value.bpm)
            assertEquals(listOf(50, 60, 80, 100), MetronomeConfig.BEGINNER_PRESETS.map { it.bpm })

            engine.setBpm(10)
            assertEquals(MetronomeConfig.MIN_BPM, engine.uiState.value.bpm)

            engine.setBpm(300)
            assertEquals(MetronomeConfig.MAX_BPM, engine.uiState.value.bpm)

            engine.setBpm(60)
            engine.adjustBpm(5)
            assertEquals(65, engine.uiState.value.bpm)
            engine.adjustBpm(-10)
            assertEquals(55, engine.uiState.value.bpm)
        } finally {
            engine.release()
        }
    }

    @Test
    fun `metronome advances compound 6-8 measure cleanly, respects mute toggle, and cleans up on stop and release`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val player = NoOpMetronomeSoundPlayer()
        var virtualNowMs = 0L
        val engine = MetronomeEngine(
            soundPlayer = player,
            dispatcher = dispatcher,
            monotonicClockMs = { virtualNowMs },
            delayMillis = { ms ->
                kotlinx.coroutines.delay(ms)
                virtualNowMs += ms
            }
        )

        engine.setMeter(MetronomeMeter.SIX_EIGHT)
        engine.setBpm(60) // 333ms per eighth-note subdivision
        engine.start()
        runCurrent()

        // First beat emitted immediately (beat index 0 -> PRIMARY)
        assertTrue(engine.uiState.value.isRunning)
        assertEquals(0, engine.uiState.value.currentBeatIndex)
        assertEquals(MetronomeBeatAccent.PRIMARY, engine.uiState.value.currentAccent)

        // Advance through remaining 5 subdivisions of 6/8 measure
        repeat(5) {
            advanceTimeBy(333L)
            runCurrent()
        }

        assertEquals(6, player.playedAccents.size)
        assertEquals(
            listOf(
                MetronomeBeatAccent.PRIMARY,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.SECONDARY,
                MetronomeBeatAccent.WEAK,
                MetronomeBeatAccent.WEAK
            ),
            player.playedAccents
        )

        // Mute sound -> visual beats continue without emitting audio clicks
        engine.toggleSound()
        assertFalse(engine.uiState.value.soundEnabled)
        advanceTimeBy(333L)
        runCurrent()
        assertEquals(0, engine.uiState.value.currentBeatIndex)
        assertEquals(6, player.playedAccents.size)

        // Stop resets active beat indicator
        engine.stop()
        assertFalse(engine.uiState.value.isRunning)
        assertEquals(-1, engine.uiState.value.currentBeatIndex)
        assertNull(engine.uiState.value.currentAccent)

        // Release invokes player cleanup once
        engine.release()
        assertEquals(1, player.releaseCount)
    }

    @Test
    fun `synthesized percussive click buffer is non-empty and bounded`() {
        val primary = AndroidAudioTrackMetronomePlayer.synthesizePercussiveClick(
            sampleRateHz = 22_050,
            durationMs = 22,
            carrierHz = 1_450.0,
            gain = 0.85
        )
        assertTrue(primary.size >= 400)
        assertTrue(primary.any { it != 0.toShort() })
    }
}
