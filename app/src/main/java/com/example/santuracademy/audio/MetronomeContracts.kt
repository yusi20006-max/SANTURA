package com.example.santuracademy.audio

/**
 * Pure Kotlin contracts for the SANTURA Academy offline rhythm practice metronome.
 *
 * Design principles:
 * - Strictly offline, zero microphone dependency, zero musical pitch/tuning claims.
 * - Supports curriculum meters: 2/4, 3/4, 4/4, and compound duple 6/8.
 * - Compound 6/8 is modeled as 2 main dotted-quarter pulses divided into 6 eighth-note
 *   subdivisions (primary accent on 1, secondary pulse accent on 4, weak on 2, 3, 5, 6),
 *   never as 6 equal quarter-note beats.
 */
enum class MetronomeBeatAccent {
    PRIMARY,
    SECONDARY,
    WEAK
}

enum class MetronomeMeter(
    val displayFa: String,
    val titleFa: String,
    val groupingDescriptionFa: String,
    val tempoUnitLabelFa: String,
    val beatsPerMeasure: Int,
    val isCompound: Boolean,
    val beatAccents: List<MetronomeBeatAccent>
) {
    TWO_FOUR(
        displayFa = "۲/۴",
        titleFa = "میزان ۲/۴",
        groupingDescriptionFa = "میزان ساده دوتایی (قوی – ضعیف)",
        tempoUnitLabelFa = "ضرب سیاه در دقیقه",
        beatsPerMeasure = 2,
        isCompound = false,
        beatAccents = listOf(
            MetronomeBeatAccent.PRIMARY,
            MetronomeBeatAccent.WEAK
        )
    ),
    THREE_FOUR(
        displayFa = "۳/۴",
        titleFa = "میزان ۳/۴",
        groupingDescriptionFa = "میزان ساده سه‌تایی (قوی – ضعیف – ضعیف)",
        tempoUnitLabelFa = "ضرب سیاه در دقیقه",
        beatsPerMeasure = 3,
        isCompound = false,
        beatAccents = listOf(
            MetronomeBeatAccent.PRIMARY,
            MetronomeBeatAccent.WEAK,
            MetronomeBeatAccent.WEAK
        )
    ),
    FOUR_FOUR(
        displayFa = "۴/۴",
        titleFa = "میزان ۴/۴",
        groupingDescriptionFa = "میزان ساده چهارتایی (قوی – ضعیف – نیمه‌قوی – ضعیف)",
        tempoUnitLabelFa = "ضرب سیاه در دقیقه",
        beatsPerMeasure = 4,
        isCompound = false,
        beatAccents = listOf(
            MetronomeBeatAccent.PRIMARY,
            MetronomeBeatAccent.WEAK,
            MetronomeBeatAccent.SECONDARY,
            MetronomeBeatAccent.WEAK
        )
    ),
    SIX_EIGHT(
        displayFa = "۶/۸",
        titleFa = "میزان ۶/۸",
        groupingDescriptionFa = "میزان ترکیبی دوتایی (۲ ضرب نقطه‌دار • ۶ چنگ: ۱ و ۴ با تأکید)",
        tempoUnitLabelFa = "ضرب سیاه نقطه‌دار در دقیقه",
        beatsPerMeasure = 6,
        isCompound = true,
        beatAccents = listOf(
            MetronomeBeatAccent.PRIMARY,
            MetronomeBeatAccent.WEAK,
            MetronomeBeatAccent.WEAK,
            MetronomeBeatAccent.SECONDARY,
            MetronomeBeatAccent.WEAK,
            MetronomeBeatAccent.WEAK
        )
    );

    fun accentAt(beatIndex: Int): MetronomeBeatAccent {
        if (beatAccents.isEmpty()) return MetronomeBeatAccent.WEAK
        val normalized = ((beatIndex % beatAccents.size) + beatAccents.size) % beatAccents.size
        return beatAccents[normalized]
    }

    /**
     * Returns the interval in milliseconds between consecutive visual/audio ticks.
     * - For simple meters (2/4, 3/4, 4/4): 1 tick = 1 quarter-note beat -> 60_000 / bpm.
     * - For compound 6/8: bpm expresses the dotted-quarter main pulse, subdivided into 3
     *   eighth-note ticks per pulse -> 60_000 / (bpm * 3).
     */
    fun tickIntervalMs(bpm: Int): Long {
        val safeBpm = bpm.coerceIn(MetronomeConfig.MIN_BPM, MetronomeConfig.MAX_BPM)
        return if (isCompound) {
            (60_000L / (safeBpm.toLong() * 3L)).coerceAtLeast(80L)
        } else {
            (60_000L / safeBpm.toLong()).coerceAtLeast(100L)
        }
    }
}

data class MetronomeTempoPreset(
    val bpm: Int,
    val labelFa: String
)

object MetronomeConfig {
    const val MIN_BPM: Int = 40
    const val MAX_BPM: Int = 160
    const val DEFAULT_BPM: Int = 60
    const val DEFAULT_STEP_BPM: Int = 5

    val BEGINNER_PRESETS: List<MetronomeTempoPreset> = listOf(
        MetronomeTempoPreset(bpm = 50, labelFa = "خیلی آرام"),
        MetronomeTempoPreset(bpm = 60, labelFa = "آرام"),
        MetronomeTempoPreset(bpm = 80, labelFa = "متوسط"),
        MetronomeTempoPreset(bpm = 100, labelFa = "روان")
    )
}

data class MetronomeUiState(
    val isRunning: Boolean = false,
    val bpm: Int = MetronomeConfig.DEFAULT_BPM,
    val meter: MetronomeMeter = MetronomeMeter.TWO_FOUR,
    val currentBeatIndex: Int = -1,
    val currentAccent: MetronomeBeatAccent? = null,
    val soundEnabled: Boolean = true,
    val tickCount: Long = 0L,
    val audioPlaybackAvailable: Boolean = true
)

/**
 * Decoupled sound-output interface for neutral percussive metronome clicks.
 * Implementations must never block the Android Main thread and must release native
 * resources deterministically when [release] is called.
 */
interface MetronomeSoundPlayer {
    val isAvailable: Boolean
    fun playBeat(accent: MetronomeBeatAccent)
    fun release()
}

class NoOpMetronomeSoundPlayer : MetronomeSoundPlayer {
    override val isAvailable: Boolean = true
    var playedAccents: MutableList<MetronomeBeatAccent> = mutableListOf()
    var releaseCount: Int = 0

    override fun playBeat(accent: MetronomeBeatAccent) {
        playedAccents.add(accent)
    }

    override fun release() {
        releaseCount++
    }
}
