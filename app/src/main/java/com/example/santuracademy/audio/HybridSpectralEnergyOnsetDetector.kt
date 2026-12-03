package com.example.santuracademy.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Phase 2-C Hybrid Spectral-Flux & Adaptive-Energy Onset Detector.
 *
 * Signal-processing design:
 * 1. **DC Offset Removal & Energy Envelope**: Computes raw peak/clipping stats, removes DC offset,
 *    and computes AC RMS in linear and dBFS scales.
 * 2. **Adaptive Noise Floor with Hysteresis**: Tracks the background noise floor asymmetrically
 *    (fast downward adaptation, slow upward adaptation only during non-attack quiet frames) with
 *    distinct enter ([OnsetDetectorConfig.onsetAboveFloorDb]) and release
 *    ([OnsetDetectorConfig.releaseAboveFloorDb]) hysteresis margins.
 * 3. **RMS-Normalized Positive Log-Spectral Flux**: Uses a Hann-windowed Radix-2 FFT with zero
 *    steady-state allocations. Normalizing bin magnitudes by frame RMS before log-compression
 *    decouples spectral novelty (new pitch/timbre) from pure amplitude modulation or gradual
 *    fade-in ramps, eliminating false re-onsets during tremolo or slow crescendos.
 * 4. **Impulse Spike & Broadband Noise Rejection**: Rejects short click/pop spikes via crest
 *    factor + active-sample density and rejects steady broadband white noise via Wiener spectral
 *    flatness.
 * 5. **Re-Attack Detection**: Detects new attacks during active resonance via post-decay energy
 *    jumps, sharp single-frame energy surges, or strong RMS-normalized positive spectral flux
 *    surges gated by a refractory cooldown ([OnsetDetectorConfig.minInterOnsetIntervalMs]).
 *
 * Strictly pure Kotlin and instrument-independent (zero Android UI, Room, or Santur assumptions).
 */
class HybridSpectralEnergyOnsetDetector(
    override val config: OnsetDetectorConfig = OnsetDetectorConfig()
) : OnsetDetector {

    override val detectorId: String = DETECTOR_ID

    private val workLock = Any()

    // Reusable zero-allocation scratch buffers
    private var normalizedAc = DoubleArray(0)
    private var fftReal = DoubleArray(0)
    private var fftImag = DoubleArray(0)
    private var currLogNormMag = DoubleArray(0)
    private var prevLogNormMag = DoubleArray(0)
    private var cachedFft: Radix2Fft? = null
    private var cachedHannLength: Int = 0
    private var cachedHannWindow = DoubleArray(0)
    private var prevBinCount: Int = 0
    private var prevTotalLogMag: Double = 0.0

    // Adaptive envelope & refractory state
    private var adaptiveNoiseFloorDbfs: Float = config.initialNoiseFloorDbfs
    private var hasProcessedValidFrame: Boolean = false
    private var wasSignalActive: Boolean = false
    private var prevRmsDbfs: Float = config.floorDbMin
    private var peakRmsSinceOnsetDbfs: Float = config.floorDbMin
    private var trailingMinRmsDbfs: Float = config.floorDbMin
    private var hasDecayedSincePeak: Boolean = false
    private var lastOnsetTimestampMs: Long = Long.MIN_VALUE

    override fun reset() = synchronized(workLock) {
        adaptiveNoiseFloorDbfs = config.initialNoiseFloorDbfs
        hasProcessedValidFrame = false
        wasSignalActive = false
        prevRmsDbfs = config.floorDbMin
        peakRmsSinceOnsetDbfs = config.floorDbMin
        trailingMinRmsDbfs = config.floorDbMin
        hasDecayedSincePeak = false
        lastOnsetTimestampMs = Long.MIN_VALUE
        prevBinCount = 0
        prevTotalLogMag = 0.0
        for (i in prevLogNormMag.indices) {
            prevLogNormMag[i] = 0.0
        }
    }

    override fun processFrame(frame: AudioFrame): OnsetDetectionResult =
        processSamples(
            samples = frame.pcmSamples,
            sampleRateHz = frame.sampleRateHz,
            timestampMs = frame.timestampMs,
            sampleCount = frame.sampleCount,
            channelCount = frame.channelCount
        )

    override fun processSamples(
        samples: ShortArray,
        sampleRateHz: Int,
        timestampMs: Long,
        sampleCount: Int,
        channelCount: Int
    ): OnsetDetectionResult = synchronized(workLock) {
        val startNanos = System.nanoTime()

        // 1. Input validation
        if (sampleRateHz !in config.minSupportedSampleRateHz..config.maxSupportedSampleRateHz ||
            channelCount != 1 ||
            sampleCount < config.minSampleCount ||
            sampleCount > samples.size
        ) {
            return@synchronized OnsetDetectionResult(
                isOnset = false,
                onsetType = OnsetType.NONE,
                status = OnsetDetectionStatus.INVALID_INPUT,
                onsetTimestampMs = null,
                subFrameOffsetMs = 0.0,
                frameTimestampMs = timestampMs,
                frameDurationMs = 0.0,
                rmsAmplitude = 0f,
                peakAmplitude = 0f,
                rmsDbfs = config.floorDbMin,
                adaptiveNoiseFloorDbfs = adaptiveNoiseFloorDbfs,
                energyDeltaDb = 0f,
                positiveSpectralFlux = 0f,
                spectralFluxRatio = 0f,
                spectralFlatness = 0f,
                crestFactor = 0f,
                onsetStrength = 0f,
                isSignalActive = false,
                clippingDetected = false,
                clippedSampleRatio = 0f,
                isReliable = false,
                processingDurationMicros = elapsedMicros(startNanos),
                diagnosticMessageFa = "ورودی فریم صوتی برای تشخیص شروع رویداد نامعتبر یا ناکافی است."
            )
        }

        val frameDurationMs = (sampleCount.toDouble() / channelCount.toDouble()) * 1000.0 / sampleRateHz.toDouble()
        val fftSize = Radix2Fft.nextPowerOfTwo(sampleCount)
        ensureBuffers(sampleCount, fftSize)

        // 2. Pass 1: DC offset, peak amplitude, and clipping statistics
        var sumRaw = 0.0
        var maxRawAbs = 0
        var clippedCount = 0
        val clipThreshold = config.clippingPcm16Threshold

        for (i in 0 until sampleCount) {
            val s = samples[i].toInt()
            sumRaw += s.toDouble()
            val absVal = abs(s)
            if (absVal > maxRawAbs) maxRawAbs = absVal
            if (absVal >= clipThreshold) clippedCount += 1
        }

        val dcOffsetNorm = (sumRaw / sampleCount.toDouble()) / FULL_SCALE_PCM16
        val peakAmplitude = (maxRawAbs / FULL_SCALE_PCM16).toFloat().coerceIn(0f, 1f)
        val clippedRatio = (clippedCount.toFloat() / sampleCount.toFloat()).coerceIn(0f, 1f)
        val clippingDetected = clippedCount > 0

        // 3. Pass 2: DC-removed AC RMS & impulse density
        var sumAcSq = 0.0
        var maxAcAbs = 0.0
        for (i in 0 until sampleCount) {
            val ac = (samples[i].toDouble() / FULL_SCALE_PCM16) - dcOffsetNorm
            normalizedAc[i] = ac
            sumAcSq += ac * ac
            val a = abs(ac)
            if (a > maxAcAbs) maxAcAbs = a
        }

        val acRms = sqrt(sumAcSq / sampleCount.toDouble()).toFloat().coerceIn(0f, 1f)
        val rmsDbfs = SignalDiagnosticsAnalyzer.amplitudeToDbfs(acRms, config.floorDbMin)
        val crestFactor = if (acRms > 1e-6f) (maxAcAbs / acRms.toDouble()).toFloat() else 0f

        var activeSampleCount = 0
        val activeThreshold = maxAcAbs * 0.25
        if (activeThreshold > 1e-6) {
            for (i in 0 until sampleCount) {
                if (abs(normalizedAc[i]) >= activeThreshold) {
                    activeSampleCount += 1
                }
            }
        }
        val activeSampleRatio = activeSampleCount.toFloat() / sampleCount.toFloat()
        val isImpulseSpike = maxAcAbs > 1e-4 && (
            crestFactor >= config.maxImpulseCrestFactor ||
                (crestFactor >= 5.5f && activeSampleRatio < 0.03f)
            )

        // 4. Hann-windowed FFT -> RMS-normalized positive log-spectral flux & spectral flatness
        val fft = cachedFft!!
        val binCount = (fftSize / 2) - 1
        var positiveFlux = 0f
        var fluxRatio = 0f
        var spectralFlatness = 0f

        if (acRms > 1e-6f && binCount > 0) {
            for (i in 0 until sampleCount) {
                fftReal[i] = normalizedAc[i] * cachedHannWindow[i]
                fftImag[i] = 0.0
            }
            for (i in sampleCount until fftSize) {
                fftReal[i] = 0.0
                fftImag[i] = 0.0
            }
            fft.transform(fftReal, fftImag, inverse = false)

            val normDenom = (sampleCount.toDouble() * 0.5) * max(acRms.toDouble(), 1e-6)
            var sumPower = 0.0
            var sumLogPower = 0.0
            var sumPosFlux = 0.0
            var sumCurrLogMag = 0.0
            val eps = 1e-20
            val hasPrevSpectrum = prevBinCount == binCount

            for (k in 1 until fftSize / 2) {
                val re = fftReal[k]
                val im = fftImag[k]
                val power = re * re + im * im
                sumPower += power
                sumLogPower += ln(max(power, eps))

                val normMag = sqrt(power) / normDenom
                val logMag = ln(1.0 + 10.0 * normMag)
                currLogNormMag[k] = logMag
                sumCurrLogMag += logMag
                if (hasPrevSpectrum) {
                    val diff = logMag - prevLogNormMag[k]
                    if (diff > 0.0) {
                        sumPosFlux += diff
                    }
                }
            }

            val arithMean = sumPower / binCount.toDouble()
            if (arithMean > eps) {
                spectralFlatness = (exp(sumLogPower / binCount.toDouble()) / arithMean).toFloat().coerceIn(0f, 1f)
            }
            if (hasPrevSpectrum) {
                positiveFlux = (sumPosFlux / binCount.toDouble()).toFloat()
                fluxRatio = if (prevTotalLogMag > 1e-6) {
                    (sumPosFlux / prevTotalLogMag).toFloat().coerceIn(0f, 2f)
                } else {
                    0f
                }
            }

            // Swap current/previous log-magnitude arrays (zero allocation)
            val tmp = prevLogNormMag
            prevLogNormMag = currLogNormMag
            currLogNormMag = tmp
            prevBinCount = binCount
            prevTotalLogMag = sumCurrLogMag
        } else {
            // Silent frame resets previous normalized spectrum so next entry starts clean
            prevBinCount = 0
            prevTotalLogMag = 0.0
        }

        // 5. Severe clipping check
        if (clippedRatio >= config.severeClippingRatio) {
            prevRmsDbfs = rmsDbfs
            hasProcessedValidFrame = true
            return@synchronized OnsetDetectionResult(
                isOnset = false,
                onsetType = OnsetType.NONE,
                status = OnsetDetectionStatus.UNRELIABLE_CLIPPING,
                onsetTimestampMs = null,
                subFrameOffsetMs = 0.0,
                frameTimestampMs = timestampMs,
                frameDurationMs = frameDurationMs,
                rmsAmplitude = acRms,
                peakAmplitude = peakAmplitude,
                rmsDbfs = rmsDbfs,
                adaptiveNoiseFloorDbfs = adaptiveNoiseFloorDbfs,
                energyDeltaDb = 0f,
                positiveSpectralFlux = positiveFlux,
                spectralFluxRatio = fluxRatio,
                spectralFlatness = spectralFlatness,
                crestFactor = crestFactor,
                onsetStrength = 0f,
                isSignalActive = true,
                clippingDetected = true,
                clippedSampleRatio = clippedRatio,
                isReliable = false,
                processingDurationMicros = elapsedMicros(startNanos),
                diagnosticMessageFa = "کلیپینگ شدید در فریم وجود دارد؛ تشخیص شروع رویداد قابل اتکا نیست."
            )
        }

        // 6. Isolated impulse spike rejection
        if (isImpulseSpike) {
            return@synchronized OnsetDetectionResult(
                isOnset = false,
                onsetType = OnsetType.NONE,
                status = OnsetDetectionStatus.REJECTED_SPIKE,
                onsetTimestampMs = null,
                subFrameOffsetMs = 0.0,
                frameTimestampMs = timestampMs,
                frameDurationMs = frameDurationMs,
                rmsAmplitude = acRms,
                peakAmplitude = peakAmplitude,
                rmsDbfs = rmsDbfs,
                adaptiveNoiseFloorDbfs = adaptiveNoiseFloorDbfs,
                energyDeltaDb = if (hasProcessedValidFrame) rmsDbfs - prevRmsDbfs else 0f,
                positiveSpectralFlux = positiveFlux,
                spectralFluxRatio = fluxRatio,
                spectralFlatness = spectralFlatness,
                crestFactor = crestFactor,
                onsetStrength = 0f,
                isSignalActive = wasSignalActive,
                clippingDetected = clippingDetected,
                clippedSampleRatio = clippedRatio,
                isReliable = true,
                processingDurationMicros = elapsedMicros(startNanos),
                diagnosticMessageFa = "جهش لحظه‌ای نویز (اسپایک) شناسایی و رد شد."
            )
        }

        // 7. Broadband steady white-noise rejection
        if (spectralFlatness >= config.maxNoiseSpectralFlatness && rmsDbfs > config.absoluteSilenceFloorDbfs) {
            // Update noise floor slowly toward persistent broadband noise
            if (rmsDbfs < adaptiveNoiseFloorDbfs) {
                adaptiveNoiseFloorDbfs += 0.30f * (rmsDbfs - adaptiveNoiseFloorDbfs)
            } else {
                adaptiveNoiseFloorDbfs += 0.10f * (rmsDbfs - adaptiveNoiseFloorDbfs)
            }
            prevRmsDbfs = rmsDbfs
            hasProcessedValidFrame = true
            wasSignalActive = false
            return@synchronized OnsetDetectionResult(
                isOnset = false,
                onsetType = OnsetType.NONE,
                status = OnsetDetectionStatus.REJECTED_NOISE,
                onsetTimestampMs = null,
                subFrameOffsetMs = 0.0,
                frameTimestampMs = timestampMs,
                frameDurationMs = frameDurationMs,
                rmsAmplitude = acRms,
                peakAmplitude = peakAmplitude,
                rmsDbfs = rmsDbfs,
                adaptiveNoiseFloorDbfs = adaptiveNoiseFloorDbfs,
                energyDeltaDb = 0f,
                positiveSpectralFlux = positiveFlux,
                spectralFluxRatio = fluxRatio,
                spectralFlatness = spectralFlatness,
                crestFactor = crestFactor,
                onsetStrength = 0f,
                isSignalActive = false,
                clippingDetected = clippingDetected,
                clippedSampleRatio = clippedRatio,
                isReliable = false,
                processingDurationMicros = elapsedMicros(startNanos),
                diagnosticMessageFa = "نویز پهن‌باند محیطی شناسایی شد و به‌عنوان شروع رویداد ثبت نگردید."
            )
        }

        // 8. Adaptive noise floor & hysteresis activity evaluation
        val enterThresholdDb = max(
            config.absoluteSilenceFloorDbfs,
            adaptiveNoiseFloorDbfs + config.onsetAboveFloorDb
        )
        val releaseThresholdDb = max(
            config.absoluteSilenceFloorDbfs - 4.0f,
            adaptiveNoiseFloorDbfs + config.releaseAboveFloorDb
        )

        val energyDeltaDb = if (hasProcessedValidFrame) rmsDbfs - prevRmsDbfs else 0f
        val isNowActive = if (wasSignalActive) {
            rmsDbfs >= releaseThresholdDb
        } else {
            rmsDbfs >= enterThresholdDb
        }

        val refractoryElapsed = lastOnsetTimestampMs == Long.MIN_VALUE ||
            (timestampMs - lastOnsetTimestampMs).toDouble() >= config.minInterOnsetIntervalMs

        var isOnset = false
        var onsetType = OnsetType.NONE
        var onsetStrength = 0f

        if (!wasSignalActive && isNowActive && refractoryElapsed) {
            // Fresh attack after silence / background floor
            isOnset = true
            onsetType = OnsetType.INITIAL_ATTACK
            val marginDb = (rmsDbfs - enterThresholdDb).coerceAtLeast(0f)
            onsetStrength = ((marginDb + 6f) / 30f).coerceIn(0.25f, 1f)
        } else if (wasSignalActive && isNowActive && refractoryElapsed) {
            // Update active peak and trailing decay envelope before re-attack check
            if (rmsDbfs > peakRmsSinceOnsetDbfs) {
                peakRmsSinceOnsetDbfs = rmsDbfs
            }
            if (rmsDbfs < trailingMinRmsDbfs) {
                trailingMinRmsDbfs = rmsDbfs
            }
            if (peakRmsSinceOnsetDbfs - rmsDbfs >= config.minDecayBeforeReOnsetDb) {
                hasDecayedSincePeak = true
            }

            val sharpEnergyReAttack = energyDeltaDb >= config.reOnsetEnergyJumpDb
            val postDecayEnergyReAttack = hasDecayedSincePeak &&
                (rmsDbfs - trailingMinRmsDbfs) >= config.reOnsetEnergyJumpDb &&
                energyDeltaDb >= 2.5f
            val spectralShapeReAttack = fluxRatio >= config.reOnsetSpectralFluxRatio &&
                positiveFlux >= config.minReOnsetSpectralFlux &&
                energyDeltaDb >= -1.5f

            if (sharpEnergyReAttack || postDecayEnergyReAttack || spectralShapeReAttack) {
                isOnset = true
                onsetType = OnsetType.RE_ATTACK
                val energyComponent = (max(energyDeltaDb, rmsDbfs - trailingMinRmsDbfs) / 18f).coerceIn(0f, 1f)
                val spectralComponent = (fluxRatio / 1.0f).coerceIn(0f, 1f)
                onsetStrength = max(energyComponent, spectralComponent).coerceIn(0.35f, 1f)
            }
        }

        val subFrameOffsetMs = if (isOnset && onsetType == OnsetType.INITIAL_ATTACK) {
            estimateSubFrameOffsetMs(sampleCount, sampleRateHz, acRms)
        } else {
            0.0
        }

        // Update state trackers
        if (isOnset) {
            lastOnsetTimestampMs = timestampMs
            peakRmsSinceOnsetDbfs = rmsDbfs
            trailingMinRmsDbfs = rmsDbfs
            hasDecayedSincePeak = false
        } else if (!isNowActive) {
            // Adapt noise floor only while inactive / quiet
            adaptiveNoiseFloorDbfs = if (!hasProcessedValidFrame) {
                min(adaptiveNoiseFloorDbfs, rmsDbfs)
            } else if (rmsDbfs < adaptiveNoiseFloorDbfs) {
                adaptiveNoiseFloorDbfs + 0.30f * (rmsDbfs - adaptiveNoiseFloorDbfs)
            } else {
                adaptiveNoiseFloorDbfs + 0.015f * (rmsDbfs - adaptiveNoiseFloorDbfs)
            }.coerceIn(config.floorDbMin, -25f)
            peakRmsSinceOnsetDbfs = config.floorDbMin
            trailingMinRmsDbfs = config.floorDbMin
            hasDecayedSincePeak = false
        }

        wasSignalActive = isNowActive
        prevRmsDbfs = rmsDbfs
        hasProcessedValidFrame = true

        val status = if (isOnset) OnsetDetectionStatus.ONSET_DETECTED else OnsetDetectionStatus.NO_ONSET
        val messageFa = when {
            isOnset && onsetType == OnsetType.INITIAL_ATTACK ->
                "شروع رویداد صوتی جدید (ضربه اولیه) تشخیص داده شد."
            isOnset && onsetType == OnsetType.RE_ATTACK ->
                "ضربه مجدد (حمله جدید روی طنین فعال) تشخیص داده شد."
            isNowActive ->
                "سیگنال صوتی فعال در حال ادامه است (بدون شروع ضربه جدید)."
            else ->
                "محیط آرام است؛ در انتظار شروع رویداد صوتی."
        }

        return@synchronized OnsetDetectionResult(
            isOnset = isOnset,
            onsetType = onsetType,
            status = status,
            onsetTimestampMs = if (isOnset) timestampMs else null,
            subFrameOffsetMs = subFrameOffsetMs,
            frameTimestampMs = timestampMs,
            frameDurationMs = frameDurationMs,
            rmsAmplitude = acRms,
            peakAmplitude = peakAmplitude,
            rmsDbfs = rmsDbfs,
            adaptiveNoiseFloorDbfs = adaptiveNoiseFloorDbfs,
            energyDeltaDb = energyDeltaDb,
            positiveSpectralFlux = positiveFlux,
            spectralFluxRatio = fluxRatio,
            spectralFlatness = spectralFlatness,
            crestFactor = crestFactor,
            onsetStrength = onsetStrength,
            isSignalActive = isNowActive,
            clippingDetected = clippingDetected,
            clippedSampleRatio = clippedRatio,
            isReliable = !clippingDetected || clippedRatio < config.severeClippingRatio,
            processingDurationMicros = elapsedMicros(startNanos),
            diagnosticMessageFa = messageFa
        )
    }

    private fun estimateSubFrameOffsetMs(sampleCount: Int, sampleRateHz: Int, frameRms: Float): Double {
        if (frameRms <= 1e-6f) return 0.0
        val blockSize = max(32, min(64, sampleCount / 8))
        val threshold = frameRms.toDouble() * 0.25
        var start = 0
        while (start + blockSize <= sampleCount) {
            var sumSq = 0.0
            for (i in start until start + blockSize) {
                val v = normalizedAc[i]
                sumSq += v * v
            }
            if (sqrt(sumSq / blockSize.toDouble()) >= threshold) {
                return (start.toDouble() * 1000.0) / sampleRateHz.toDouble()
            }
            start += blockSize
        }
        return 0.0
    }

    private fun ensureBuffers(sampleCount: Int, fftSize: Int) {
        if (normalizedAc.size < sampleCount) {
            normalizedAc = DoubleArray(sampleCount)
        }
        if (fftReal.size < fftSize) {
            fftReal = DoubleArray(fftSize)
            fftImag = DoubleArray(fftSize)
            currLogNormMag = DoubleArray(fftSize / 2)
            prevLogNormMag = DoubleArray(fftSize / 2)
        }
        if (cachedFft?.fftSize != fftSize) {
            cachedFft = Radix2Fft(fftSize)
        }
        if (cachedHannLength != sampleCount) {
            if (cachedHannWindow.size < sampleCount) {
                cachedHannWindow = DoubleArray(sampleCount)
            }
            val denom = (sampleCount - 1).coerceAtLeast(1).toDouble()
            for (i in 0 until sampleCount) {
                cachedHannWindow[i] = 0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / denom))
            }
            cachedHannLength = sampleCount
        }
    }

    private fun elapsedMicros(startNanos: Long): Long =
        ((System.nanoTime() - startNanos).coerceAtLeast(0L)) / 1000L

    companion object {
        const val DETECTOR_ID = "hybrid_spectral_energy_onset_v1"
        private const val FULL_SCALE_PCM16 = 32768.0
    }
}
