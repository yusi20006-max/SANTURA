package com.example.santuracademy.audio

import java.util.Random
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic mathematical PCM-16 synthetic signal generator for Phase 2-B frequency analysis tests.
 * Generates pure sine waves, harmonic series, DC-biased signals, white noise, mixed SNR signals,
 * clipped waveforms, and multi-tone ambiguous waveforms with known ground truth.
 */
object SyntheticSignalGenerator {

    private const val FULL_SCALE = 32767.0

    fun sineWave(
        frequencyHz: Double,
        sampleRateHz: Int,
        sampleCount: Int,
        amplitude: Double = 0.5,
        phaseRad: Double = 0.0,
        dcOffset: Double = 0.0
    ): ShortArray {
        val out = ShortArray(sampleCount)
        val omega = 2.0 * PI * frequencyHz / sampleRateHz.toDouble()
        for (i in 0 until sampleCount) {
            val v = dcOffset + amplitude * sin(omega * i + phaseRad)
            out[i] = doubleToPcm16(v)
        }
        return out
    }

    fun harmonicSeries(
        fundamentalHz: Double,
        sampleRateHz: Int,
        sampleCount: Int,
        harmonicAmplitudes: List<Double>,
        overallScale: Double = 0.65,
        dcOffset: Double = 0.0
    ): ShortArray {
        val raw = DoubleArray(sampleCount)
        var maxAbs = 0.0
        for (i in 0 until sampleCount) {
            var acc = 0.0
            for (hIdx in harmonicAmplitudes.indices) {
                val harmonicOrder = hIdx + 1
                val amp = harmonicAmplitudes[hIdx]
                if (amp != 0.0) {
                    val freq = fundamentalHz * harmonicOrder
                    val phase = (hIdx * 0.37) // deterministic non-zero phase per harmonic
                    acc += amp * sin(2.0 * PI * freq * i / sampleRateHz.toDouble() + phase)
                }
            }
            raw[i] = acc
            val a = kotlin.math.abs(acc)
            if (a > maxAbs) maxAbs = a
        }

        val scale = if (maxAbs > 1e-12) overallScale / maxAbs else 0.0
        return ShortArray(sampleCount) { i ->
            doubleToPcm16(dcOffset + raw[i] * scale)
        }
    }

    fun whiteNoise(
        sampleCount: Int,
        rmsAmplitude: Double = 0.25,
        seed: Long = 20260201L
    ): ShortArray {
        val rng = Random(seed)
        val raw = DoubleArray(sampleCount) { rng.nextGaussian() }
        val actualRms = sqrt(raw.sumOf { it * it } / sampleCount.toDouble())
        val scale = if (actualRms > 1e-12) rmsAmplitude / actualRms else 0.0
        return ShortArray(sampleCount) { i -> doubleToPcm16(raw[i] * scale) }
    }

    fun sineWithWhiteNoise(
        frequencyHz: Double,
        sampleRateHz: Int,
        sampleCount: Int,
        signalAmplitude: Double = 0.35,
        snrDb: Double,
        seed: Long = 20260202L
    ): ShortArray {
        val rng = Random(seed)
        val omega = 2.0 * PI * frequencyHz / sampleRateHz.toDouble()
        val signal = DoubleArray(sampleCount) { i -> signalAmplitude * sin(omega * i) }
        val signalRms = sqrt(signal.sumOf { it * it } / sampleCount.toDouble())

        val noiseRaw = DoubleArray(sampleCount) { rng.nextGaussian() }
        val noiseRawRms = sqrt(noiseRaw.sumOf { it * it } / sampleCount.toDouble())
        val targetNoiseRms = signalRms / Math.pow(10.0, snrDb / 20.0)
        val noiseScale = if (noiseRawRms > 1e-12) targetNoiseRms / noiseRawRms else 0.0

        return ShortArray(sampleCount) { i ->
            doubleToPcm16(signal[i] + noiseRaw[i] * noiseScale)
        }
    }

    fun twoToneMixture(
        freq1Hz: Double,
        freq2Hz: Double,
        sampleRateHz: Int,
        sampleCount: Int,
        amp1: Double = 0.35,
        amp2: Double = 0.35
    ): ShortArray {
        val w1 = 2.0 * PI * freq1Hz / sampleRateHz.toDouble()
        val w2 = 2.0 * PI * freq2Hz / sampleRateHz.toDouble()
        return ShortArray(sampleCount) { i ->
            doubleToPcm16(amp1 * sin(w1 * i) + amp2 * sin(w2 * i + 0.5))
        }
    }

    fun constantDc(sampleCount: Int, dcValueNormalized: Double): ShortArray {
        val sample = doubleToPcm16(dcValueNormalized)
        return ShortArray(sampleCount) { sample }
    }

    fun silence(sampleCount: Int): ShortArray = ShortArray(sampleCount) { 0 }

    /**
     * Generates a pure or harmonic tone multiplied by a custom per-sample envelope [0..1+].
     */
    fun envelopedTone(
        frequencyHz: Double,
        sampleRateHz: Int,
        sampleCount: Int,
        harmonicWeights: List<Double> = listOf(1.0, 0.35, 0.15),
        envelope: (sampleIndex: Int, timeSec: Double) -> Double
    ): ShortArray {
        val normSum = harmonicWeights.sumOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6)
        val out = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRateHz.toDouble()
            val env = envelope(i, t)
            var wave = 0.0
            for (h in harmonicWeights.indices) {
                val w = harmonicWeights[h]
                if (w != 0.0) {
                    wave += w * sin(2.0 * PI * frequencyHz * (h + 1) * t + h * 0.25)
                }
            }
            out[i] = doubleToPcm16((wave / normSum) * env)
        }
        return out
    }

    /**
     * Generates a percussive attack + exponential decay waveform (characteristic of plucked/struck acoustics,
     * strictly instrument-independent).
     */
    fun percussiveDecayTone(
        frequencyHz: Double,
        sampleRateHz: Int,
        durationMs: Double,
        peakAmplitude: Double = 0.72,
        attackMs: Double = 4.0,
        decayTimeConstantMs: Double = 140.0,
        harmonicWeights: List<Double> = listOf(1.0, 0.45, 0.2, 0.08)
    ): ShortArray {
        val sampleCount = ((durationMs / 1000.0) * sampleRateHz).roundToInt().coerceAtLeast(1)
        val attackSec = (attackMs / 1000.0).coerceAtLeast(1e-4)
        val tauSec = (decayTimeConstantMs / 1000.0).coerceAtLeast(1e-3)
        return envelopedTone(
            frequencyHz = frequencyHz,
            sampleRateHz = sampleRateHz,
            sampleCount = sampleCount,
            harmonicWeights = harmonicWeights
        ) { _, t ->
            if (t < attackSec) {
                peakAmplitude * (t / attackSec)
            } else {
                peakAmplitude * kotlin.math.exp(-(t - attackSec) / tauSec)
            }
        }
    }

    /**
     * Generates an isolated impulse spike (1-3 sample transient click) inside silence.
     */
    fun isolatedImpulseSpike(
        sampleCount: Int,
        spikeIndex: Int = sampleCount / 2,
        spikeWidthSamples: Int = 2,
        spikeAmplitude: Double = 0.92
    ): ShortArray {
        val out = ShortArray(sampleCount)
        for (k in 0 until spikeWidthSamples) {
            val idx = spikeIndex + k
            if (idx in out.indices) {
                out[idx] = doubleToPcm16(spikeAmplitude * (if (k % 2 == 0) 1.0 else -0.7))
            }
        }
        return out
    }

    /**
     * Mixes two PCM-16 buffers of arbitrary lengths by summing sample values with saturation.
     * Useful for overlapping resonance + re-attack scenarios.
     */
    fun mixAtOffset(
        base: ShortArray,
        overlay: ShortArray,
        offsetSamples: Int
    ): ShortArray {
        val totalLen = maxOf(base.size, offsetSamples + overlay.size)
        val out = ShortArray(totalLen)
        for (i in base.indices) {
            out[i] = base[i]
        }
        for (i in overlay.indices) {
            val dst = offsetSamples + i
            if (dst in out.indices) {
                val sum = out[dst].toInt() + overlay[i].toInt()
                out[dst] = sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    fun concat(vararg chunks: ShortArray): ShortArray {
        val total = chunks.sumOf { it.size }
        val out = ShortArray(total)
        var cursor = 0
        for (chunk in chunks) {
            chunk.copyInto(out, destinationOffset = cursor)
            cursor += chunk.size
        }
        return out
    }

    /**
     * Slices a continuous PCM-16 stream into sequential fixed-size [AudioFrame]s with accurate timestamps.
     */
    fun sliceIntoFrames(
        stream: ShortArray,
        sampleRateHz: Int = 44100,
        frameSize: Int = 1024,
        hopSize: Int = frameSize,
        startTimestampMs: Long = 1000L,
        sessionId: String = "synthetic_stream_session"
    ): List<AudioFrame> {
        val frames = mutableListOf<AudioFrame>()
        var offset = 0
        var seq = 0L
        while (offset + frameSize <= stream.size) {
            val slice = stream.copyOfRange(offset, offset + frameSize)
            val tsMs = startTimestampMs + ((offset.toDouble() / sampleRateHz.toDouble()) * 1000.0).roundToInt().toLong()
            frames.add(
                toAudioFrame(
                    samples = slice,
                    sampleRateHz = sampleRateHz,
                    sequenceNumber = seq,
                    timestampMs = tsMs,
                    sessionId = sessionId
                )
            )
            offset += hopSize
            seq += 1L
        }
        return frames
    }

    fun toAudioFrame(
        samples: ShortArray,
        sampleRateHz: Int = 44100,
        sequenceNumber: Long = 0L,
        timestampMs: Long = 1000L,
        sessionId: String = "synthetic_test_session"
    ): AudioFrame {
        val stats = SignalDiagnosticsAnalyzer.computeSampleStats(samples)
        return AudioFrame(
            sequenceNumber = sequenceNumber,
            timestampMs = timestampMs,
            sampleRateHz = sampleRateHz,
            pcmSamples = samples,
            rmsAmplitude = stats.rmsAmplitude,
            peakAmplitude = stats.peakAmplitude,
            channelCount = 1,
            sampleFormat = AudioSampleFormat.PCM_16BIT,
            sampleCount = samples.size,
            sessionId = sessionId
        )
    }

    private fun doubleToPcm16(value: Double): Short {
        val clamped = value.coerceIn(-1.0, 1.0)
        return (clamped * FULL_SCALE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
