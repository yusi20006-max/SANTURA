package com.example.santuracademy.audio.benchmark

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic synthetic signal generator covering all 10 Phase 2-D benchmark categories.
 * Uses fixed PRNG seeds so benchmark measurements are 100% reproducible across runs.
 */
object BenchmarkSignalFactory {

    const val DEFAULT_SAMPLE_RATE_HZ = 44_100
    const val DEFAULT_FRAME_SIZE = 2048

    val SUPPORTED_BENCHMARK_SAMPLE_RATES = listOf(16_000, 22_050, 44_100, 48_000)
    val SUPPORTED_BENCHMARK_FRAME_SIZES = listOf(1024, 2048, 4096)

    fun buildStandardSuite(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): List<SyntheticBenchmarkCase> = listOf(
        pureSineCase(frequencyHz = 440.0, sampleRateHz = sampleRateHz, frameSize = frameSize),
        harmonicRichCase(fundamentalHz = 293.66, sampleRateHz = sampleRateHz, frameSize = frameSize),
        harmonicInterferenceCase(fundamentalHz = 261.63, sampleRateHz = sampleRateHz, frameSize = frameSize),
        amplitudeVariationCase(fundamentalHz = 440.0, linearAmplitude = 0.04, label = "weak_minus28dbfs", sampleRateHz = sampleRateHz, frameSize = frameSize),
        amplitudeVariationCase(fundamentalHz = 440.0, linearAmplitude = 0.25, label = "medium_minus12dbfs", sampleRateHz = sampleRateHz, frameSize = frameSize),
        amplitudeVariationCase(fundamentalHz = 440.0, linearAmplitude = 0.72, label = "strong_minus3dbfs", sampleRateHz = sampleRateHz, frameSize = frameSize),
        decayingPercussiveCase(fundamentalHz = 392.0, decayTimeSec = 0.06, caseSuffix = "fast_60ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        decayingPercussiveCase(fundamentalHz = 392.0, decayTimeSec = 0.22, caseSuffix = "medium_220ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        decayingPercussiveCase(fundamentalHz = 392.0, decayTimeSec = 0.60, caseSuffix = "long_600ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        variableAttackDurationCase(attackMs = 3.0, caseSuffix = "fast_3ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        variableAttackDurationCase(attackMs = 25.0, caseSuffix = "medium_25ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        variableAttackDurationCase(attackMs = 60.0, caseSuffix = "slow_60ms", sampleRateHz = sampleRateHz, frameSize = frameSize),
        backgroundNoiseOnlyCase(sampleRateHz = sampleRateHz, frameSize = frameSize),
        toneInBackgroundNoiseCase(fundamentalHz = 330.0, noiseAmplitude = 0.02, label = "snr_high", sampleRateHz = sampleRateHz, frameSize = frameSize),
        toneInBackgroundNoiseCase(fundamentalHz = 330.0, noiseAmplitude = 0.075, label = "snr_moderate", sampleRateHz = sampleRateHz, frameSize = frameSize),
        frequencyDriftCase(startHz = 440.0, endHz = 470.0, sampleRateHz = sampleRateHz, frameSize = frameSize),
        simultaneousMultiToneCase(sampleRateHz = sampleRateHz, frameSize = frameSize),
        weakAndStrongAttacksCase(sampleRateHz = sampleRateHz, frameSize = frameSize),
        silenceCase(sampleRateHz = sampleRateHz, frameSize = frameSize),
        clippingCase(fundamentalHz = 440.0, sampleRateHz = sampleRateHz, frameSize = frameSize)
    )

    fun buildMultiSampleRateMatrix(
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): List<SyntheticBenchmarkCase> = SUPPORTED_BENCHMARK_SAMPLE_RATES.flatMap { rate ->
        listOf(
            pureSineCase(frequencyHz = 440.0, sampleRateHz = rate, frameSize = frameSize),
            harmonicRichCase(fundamentalHz = 293.66, sampleRateHz = rate, frameSize = frameSize),
            decayingPercussiveCase(fundamentalHz = 392.0, decayTimeSec = 0.22, caseSuffix = "sr${rate}", sampleRateHz = rate, frameSize = frameSize)
        )
    }

    fun buildMultiFrameSizeMatrix(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): List<SyntheticBenchmarkCase> = SUPPORTED_BENCHMARK_FRAME_SIZES.flatMap { fSize ->
        listOf(
            pureSineCase(frequencyHz = 440.0, sampleRateHz = sampleRateHz, frameSize = fSize),
            harmonicRichCase(fundamentalHz = 329.63, sampleRateHz = sampleRateHz, frameSize = fSize)
        )
    }

    fun harmonicInterferenceCase(
        fundamentalHz: Double = 261.63,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            if (i < frameSize * 3) {
                0
            } else {
                val t = i.toDouble() / sampleRateHz
                // Strong 2nd and 3rd harmonics dominating the fundamental (classic octave-error trap)
                val sum = 0.42 * sin(2.0 * PI * fundamentalHz * t) +
                    0.75 * sin(2.0 * PI * fundamentalHz * 2.0 * t) +
                    0.55 * sin(2.0 * PI * fundamentalHz * 3.0 * t) +
                    0.20 * sin(2.0 * PI * fundamentalHz * 4.0 * t)
                clampPcm16((sum / 1.92) * 0.72 * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "harmonic_interference_${fundamentalHz.roundToInt()}hz_${sampleRateHz}hz_f${frameSize}",
            scenarioType = BenchmarkSignalScenarioType.HARMONIC_INTERFERENCE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(frameSize * 3, sampleRateHz)),
            notes = "2nd & 3rd harmonics stronger than fundamental to stress octave-error resistance"
        )
    }

    fun amplitudeVariationCase(
        fundamentalHz: Double = 440.0,
        linearAmplitude: Double,
        label: String,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            if (i < frameSize * 3) {
                0
            } else {
                val t = i.toDouble() / sampleRateHz
                clampPcm16(linearAmplitude * sin(2.0 * PI * fundamentalHz * t) * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "amplitude_${label}_${fundamentalHz.roundToInt()}hz",
            scenarioType = BenchmarkSignalScenarioType.AMPLITUDE_VARIATION,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(frameSize * 3, sampleRateHz)),
            notes = "Amplitude sweep at linear=$linearAmplitude"
        )
    }

    fun pureSineCase(
        frequencyHz: Double = 440.0,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            val t = i.toDouble() / sampleRateHz
            if (i < frameSize * 3) 0
            else clampPcm16(0.55 * sin(2.0 * PI * frequencyHz * t) * Short.MAX_VALUE)
        }
        val onsetMs = sampleIndexToMs(frameSize * 3, sampleRateHz)
        return sliceIntoCase(
            caseId = "pure_sine_${frequencyHz.roundToInt()}hz",
            scenarioType = BenchmarkSignalScenarioType.PURE_SINE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = frequencyHz,
            expectedOnsetTimestampsMs = listOf(onsetMs),
            notes = "Clean monophonic sine wave after 3 frames of silence"
        )
    }

    fun harmonicRichCase(
        fundamentalHz: Double = 293.66,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val harmonics = listOf(1.0, 0.55, 0.35, 0.22, 0.14, 0.08)
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            if (i < frameSize * 3) {
                0
            } else {
                val t = i.toDouble() / sampleRateHz
                var sum = 0.0
                for (h in harmonics.indices) {
                    sum += harmonics[h] * sin(2.0 * PI * fundamentalHz * (h + 1) * t)
                }
                clampPcm16((sum / 2.2) * 0.72 * Short.MAX_VALUE)
            }
        }
        val onsetMs = sampleIndexToMs(frameSize * 3, sampleRateHz)
        return sliceIntoCase(
            caseId = "harmonic_rich_${fundamentalHz.roundToInt()}hz",
            scenarioType = BenchmarkSignalScenarioType.HARMONIC_RICH,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = listOf(onsetMs),
            notes = "6-harmonic synthetic waveform testing octave-error resistance"
        )
    }

    fun decayingPercussiveCase(
        fundamentalHz: Double = 392.0,
        decayTimeSec: Double = 0.22,
        caseSuffix: String = "",
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val startIdx = frameSize * 3
        val totalSamples = frameSize * 16
        val pcm = ShortArray(totalSamples) { i ->
            if (i < startIdx) {
                0
            } else {
                val dt = (i - startIdx).toDouble() / sampleRateHz
                val attack = (dt / 0.004).coerceIn(0.0, 1.0)
                val decay = exp(-dt / decayTimeSec)
                val wave = 0.60 * sin(2.0 * PI * fundamentalHz * dt) +
                    0.28 * sin(2.0 * PI * fundamentalHz * 2.0 * dt) +
                    0.12 * sin(2.0 * PI * fundamentalHz * 3.0 * dt)
                clampPcm16(attack * decay * wave * 0.80 * Short.MAX_VALUE)
            }
        }
        val suffixPart = if (caseSuffix.isNotBlank()) "_$caseSuffix" else ""
        return sliceIntoCase(
            caseId = "decaying_percussive_${fundamentalHz.roundToInt()}hz$suffixPart",
            scenarioType = BenchmarkSignalScenarioType.DECAYING_PERCUSSIVE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(startIdx, sampleRateHz)),
            notes = "Fast 4ms attack with ${(decayTimeSec * 1000).roundToInt()}ms exponential decay envelope"
        )
    }

    fun variableAttackDurationCase(
        attackMs: Double,
        caseSuffix: String,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val startIdx = frameSize * 3
        val attackSec = (attackMs / 1000.0).coerceAtLeast(0.001)
        val totalSamples = frameSize * 14
        val freq = 350.0
        val pcm = ShortArray(totalSamples) { i ->
            if (i < startIdx) {
                0
            } else {
                val dt = (i - startIdx).toDouble() / sampleRateHz
                val env = (dt / attackSec).coerceIn(0.0, 1.0)
                val wave = 0.7 * sin(2.0 * PI * freq * dt) + 0.3 * sin(2.0 * PI * freq * 2.0 * dt)
                clampPcm16(env * wave * 0.65 * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "variable_attack_$caseSuffix",
            scenarioType = BenchmarkSignalScenarioType.VARIABLE_ATTACK_DURATION,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = freq,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(startIdx, sampleRateHz)),
            onsetMatchWindowMs = 130.0,
            notes = "Linear attack ramp of ${attackMs}ms"
        )
    }

    fun backgroundNoiseOnlyCase(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val rng = Random(20260204)
        val totalSamples = frameSize * 10
        val pcm = ShortArray(totalSamples) {
            clampPcm16((rng.nextDouble() * 2.0 - 1.0) * 0.06 * Short.MAX_VALUE)
        }
        return sliceIntoCase(
            caseId = "background_noise_only",
            scenarioType = BenchmarkSignalScenarioType.BACKGROUND_NOISE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = null,
            expectedOnsetTimestampsMs = emptyList(),
            expectZeroOnsets = true,
            notes = "Steady broadband white noise floor without tonal events"
        )
    }

    fun toneInBackgroundNoiseCase(
        fundamentalHz: Double = 330.0,
        noiseAmplitude: Double = 0.035,
        label: String = "",
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val rng = Random(20260205)
        val startIdx = frameSize * 4
        val totalSamples = frameSize * 14
        val pcm = ShortArray(totalSamples) { i ->
            val noise = (rng.nextDouble() * 2.0 - 1.0) * noiseAmplitude
            val tone = if (i < startIdx) {
                0.0
            } else {
                val t = i.toDouble() / sampleRateHz
                0.45 * sin(2.0 * PI * fundamentalHz * t) + 0.18 * sin(2.0 * PI * fundamentalHz * 2.0 * t)
            }
            clampPcm16((tone + noise) * Short.MAX_VALUE)
        }
        val suffixPart = if (label.isNotBlank()) "_$label" else ""
        return sliceIntoCase(
            caseId = "tone_in_background_noise_${fundamentalHz.roundToInt()}hz$suffixPart",
            scenarioType = BenchmarkSignalScenarioType.BACKGROUND_NOISE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(startIdx, sampleRateHz)),
            notes = "Harmonic tone emerging above steady white background noise (noiseAmp=$noiseAmplitude)"
        )
    }

    fun frequencyDriftCase(
        startHz: Double = 440.0,
        endHz: Double = 470.0,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val startIdx = frameSize * 3
        val totalSamples = frameSize * 13
        val activeLen = (totalSamples - startIdx).toDouble()
        var phase = 0.0
        val pcm = ShortArray(totalSamples) { i ->
            if (i < startIdx) {
                0
            } else {
                val progress = ((i - startIdx) / activeLen).coerceIn(0.0, 1.0)
                val instHz = startHz + (endHz - startHz) * progress
                phase += 2.0 * PI * instHz / sampleRateHz
                clampPcm16(0.55 * sin(phase) * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "frequency_drift_${startHz.roundToInt()}_to_${endHz.roundToInt()}hz",
            scenarioType = BenchmarkSignalScenarioType.FREQUENCY_DRIFT,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = (startHz + endHz) / 2.0,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(startIdx, sampleRateHz)),
            notes = "Continuous upward chirp from $startHz Hz to $endHz Hz"
        )
    }

    fun simultaneousMultiToneCase(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val startIdx = frameSize * 3
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            if (i < startIdx) {
                0
            } else {
                val t = i.toDouble() / sampleRateHz
                // Non-harmonic simultaneous dyad/triad (330 Hz + 415.3 Hz + 523.25 Hz)
                val sum = 0.34 * sin(2.0 * PI * 330.0 * t) +
                    0.33 * sin(2.0 * PI * 415.3 * t) +
                    0.33 * sin(2.0 * PI * 523.25 * t)
                clampPcm16(sum * 0.70 * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "simultaneous_multi_tone_triad",
            scenarioType = BenchmarkSignalScenarioType.SIMULTANEOUS_MULTI_TONE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = null,
            expectedOnsetTimestampsMs = listOf(sampleIndexToMs(startIdx, sampleRateHz)),
            notes = "Simultaneous polyphonic triad to inspect monophonic estimator confidence behavior"
        )
    }

    fun weakAndStrongAttacksCase(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val onset1Idx = frameSize * 3
        val onset2Idx = frameSize * 12
        val totalSamples = frameSize * 20
        val pcm = ShortArray(totalSamples) { i ->
            var value = 0.0
            if (i in onset1Idx until (onset1Idx + frameSize * 5)) {
                // Weak attack (~-22 dBFS peak)
                val dt = (i - onset1Idx).toDouble() / sampleRateHz
                val env = (dt / 0.004).coerceIn(0.0, 1.0) * exp(-dt / 0.09)
                value += env * 0.09 * sin(2.0 * PI * 440.0 * dt)
            }
            if (i >= onset2Idx) {
                // Strong attack (~-2 dBFS peak)
                val dt = (i - onset2Idx).toDouble() / sampleRateHz
                val env = (dt / 0.003).coerceIn(0.0, 1.0) * exp(-dt / 0.14)
                value += env * 0.80 * (0.7 * sin(2.0 * PI * 523.25 * dt) + 0.3 * sin(2.0 * PI * 1046.5 * dt))
            }
            clampPcm16(value * Short.MAX_VALUE)
        }
        return sliceIntoCase(
            caseId = "weak_and_strong_attacks",
            scenarioType = BenchmarkSignalScenarioType.WEAK_AND_STRONG_ATTACKS,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = null,
            expectedOnsetTimestampsMs = listOf(
                sampleIndexToMs(onset1Idx, sampleRateHz),
                sampleIndexToMs(onset2Idx, sampleRateHz)
            ),
            notes = "Weak attack followed by silence gap and strong attack"
        )
    }

    fun silenceCase(
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val pcm = ShortArray(frameSize * 10)
        return sliceIntoCase(
            caseId = "silence_digital_zero",
            scenarioType = BenchmarkSignalScenarioType.SILENCE,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = null,
            expectedOnsetTimestampsMs = emptyList(),
            expectZeroOnsets = true,
            notes = "Pure digital silence (all zero samples)"
        )
    }

    fun clippingCase(
        fundamentalHz: Double = 440.0,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        frameSize: Int = DEFAULT_FRAME_SIZE
    ): SyntheticBenchmarkCase {
        val startIdx = frameSize * 3
        val totalSamples = frameSize * 12
        val pcm = ShortArray(totalSamples) { i ->
            if (i < startIdx) {
                0
            } else {
                val t = i.toDouble() / sampleRateHz
                // Overdriven 4x gain causing severe hard clipping
                val overdriven = 4.0 * sin(2.0 * PI * fundamentalHz * t)
                clampPcm16(overdriven * Short.MAX_VALUE)
            }
        }
        return sliceIntoCase(
            caseId = "clipping_overdriven_${fundamentalHz.roundToInt()}hz",
            scenarioType = BenchmarkSignalScenarioType.CLIPPING,
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            expectedFrequencyHz = fundamentalHz,
            expectedOnsetTimestampsMs = emptyList(),
            notes = "Severely clipped 4x overdriven waveform verifying unreliability detection"
        )
    }

    private fun sliceIntoCase(
        caseId: String,
        scenarioType: BenchmarkSignalScenarioType,
        pcm: ShortArray,
        sampleRateHz: Int,
        frameSize: Int,
        expectedFrequencyHz: Double?,
        expectedOnsetTimestampsMs: List<Long>,
        onsetMatchWindowMs: Double = 95.0,
        expectZeroOnsets: Boolean = false,
        notes: String
    ): SyntheticBenchmarkCase {
        val frameCount = pcm.size / frameSize
        val frames = ArrayList<ShortArray>(frameCount)
        val timestamps = ArrayList<Long>(frameCount)
        for (f in 0 until frameCount) {
            val start = f * frameSize
            frames.add(pcm.copyOfRange(start, start + frameSize))
            timestamps.add(sampleIndexToMs(start, sampleRateHz))
        }
        return SyntheticBenchmarkCase(
            caseId = caseId,
            scenarioType = scenarioType,
            sampleRateHz = sampleRateHz,
            frameSize = frameSize,
            frames = frames,
            frameTimestampsMs = timestamps,
            expectedFrequencyHz = expectedFrequencyHz,
            expectedOnsetTimestampsMs = expectedOnsetTimestampsMs,
            onsetMatchWindowMs = onsetMatchWindowMs,
            expectZeroOnsets = expectZeroOnsets,
            notes = notes
        )
    }

    private fun sampleIndexToMs(sampleIndex: Int, sampleRateHz: Int): Long =
        ((sampleIndex.toDouble() / sampleRateHz.toDouble()) * 1000.0).toLong()

    private fun clampPcm16(value: Double): Short =
        value.coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).roundToInt().toShort()
}
