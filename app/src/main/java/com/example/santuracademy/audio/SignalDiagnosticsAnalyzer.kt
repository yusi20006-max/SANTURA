package com.example.santuracademy.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Pure, deterministic PCM-16 digital signal diagnostics calculator.
 *
 * Measurement scale and formulas:
 * - Sample normalization: s_norm = sample / 32768.0 (full-scale signed 16-bit PCM).
 * - Linear RMS: sqrt((1 / N) * sum(s_norm^2)) in [0.0, 1.0].
 * - Linear Peak: max(|s_norm|) in [0.0, 1.0].
 * - Digital level (dBFS): max(-96.0, 20 * log10(amplitude)) when amplitude > 0, else -96.0 dBFS.
 *   All dB values are digital full-scale (dBFS), NOT calibrated physical sound pressure (dB SPL).
 * - Clipping: triggered when any sample has |sample| >= CLIPPING_PCM16_THRESHOLD (32440, ~99% FS).
 * - Noise floor estimate (dBFS): asymmetric rolling lower-envelope estimator across non-clipping frames.
 */
data class DiagnosticsThresholds(
    val clippingPcm16Threshold: Int = 32440,
    val nearClippingPcm16Threshold: Int = 29490,
    val silenceRmsDbfsThreshold: Float = -60.0f,
    val silenceExitRmsDbfsThreshold: Float = -57.0f,
    val lowInputRmsDbfsThreshold: Float = -42.0f,
    val highNoiseFloorDbfsThreshold: Float = -32.0f,
    val minFramesForHighNoise: Int = 8,
    val unexpectedSilenceFrames: Int = 25,
    val requiredUsableFramesForReady: Int = 12,
    val floorDbMin: Float = -96.0f
) {
    init {
        require(silenceExitRmsDbfsThreshold >= silenceRmsDbfsThreshold) {
            "silenceExitRmsDbfsThreshold must be >= silenceRmsDbfsThreshold for hysteresis"
        }
        require(nearClippingPcm16Threshold in 1..clippingPcm16Threshold) {
            "nearClippingPcm16Threshold must be within 1..clippingPcm16Threshold"
        }
    }
}

class SignalDiagnosticsAnalyzer(
    private val thresholds: DiagnosticsThresholds = DiagnosticsThresholds()
) {
    private var estimatedNoiseFloorDbfs: Float? = null
    private var nonClippingFrameCount: Int = 0
    private var consecutiveSilentFrames: Int = 0
    private var wasInSilence: Boolean = false
    private var usableFrameCount: Int = 0
    private var totalAnalyzedFrames: Int = 0

    fun reset(): SignalDiagnostics {
        estimatedNoiseFloorDbfs = null
        nonClippingFrameCount = 0
        consecutiveSilentFrames = 0
        wasInSilence = false
        usableFrameCount = 0
        totalAnalyzedFrames = 0
        return inactiveDiagnostics()
    }

    fun inactiveDiagnostics(
        statusNoteFa: String = "تست میکروفون متوقف است. برای بررسی کیفیت ورودی صدا، تست را شروع کنید."
    ): SignalDiagnostics = SignalDiagnostics(
        rmsDb = null,
        peakDb = null,
        clippingDetected = false,
        noiseFloorEstimateDb = estimatedNoiseFloorDbfs,
        signalQuality = SignalQuality.INACTIVE,
        statusNoteFa = statusNoteFa,
        rmsAmplitude = 0f,
        peakAmplitude = 0f,
        clippedSampleCount = 0,
        consecutiveSilentFrames = 0,
        unexpectedSilenceDetected = false,
        highNoiseDetected = false,
        activityState = SignalActivityState.INACTIVE,
        isInputUsable = false,
        usableFrameCount = usableFrameCount,
        totalAnalyzedFrames = totalAnalyzedFrames,
        calibrationStatus = if (usableFrameCount >= thresholds.requiredUsableFramesForReady) {
            CalibrationStatus.READY
        } else {
            CalibrationStatus.NOT_STARTED
        },
        nearClippingDetected = false,
        estimatedSnrDb = null
    )

    fun analyzeFrame(frame: AudioFrame): SignalDiagnostics =
        analyzeSamples(frame.pcmSamples, frame.sampleCount)

    fun analyzeSamples(samples: ShortArray, sampleCount: Int = samples.size): SignalDiagnostics {
        require(sampleCount in 1..samples.size) {
            "sampleCount ($sampleCount) must be within 1..${samples.size}"
        }

        val stats = computeSampleStats(
            samples = samples,
            sampleCount = sampleCount,
            clippingThreshold = thresholds.clippingPcm16Threshold,
            nearClippingThreshold = thresholds.nearClippingPcm16Threshold
        )
        val rmsDbfs = amplitudeToDbfs(stats.rmsAmplitude, thresholds.floorDbMin)
        val peakDbfs = amplitudeToDbfs(stats.peakAmplitude, thresholds.floorDbMin)

        totalAnalyzedFrames += 1

        // Update digital noise floor lower-envelope estimate (excluding clipped frames)
        if (!stats.clippingDetected) {
            nonClippingFrameCount += 1
            val currentFloor = estimatedNoiseFloorDbfs
            estimatedNoiseFloorDbfs = if (currentFloor == null) {
                rmsDbfs
            } else if (rmsDbfs < currentFloor) {
                // Fast downward tracking when room gets quieter
                currentFloor + 0.35f * (rmsDbfs - currentFloor)
            } else {
                // Slow upward tracking to ignore transient musical notes while catching steady noise
                currentFloor + 0.02f * (rmsDbfs - currentFloor)
            }
        }

        val noiseFloor = estimatedNoiseFloorDbfs
        // Silence hysteresis prevents flickering between SILENCE and LOW_INPUT near the boundary
        val isSilent = if (wasInSilence) {
            rmsDbfs <= thresholds.silenceExitRmsDbfsThreshold
        } else {
            rmsDbfs <= thresholds.silenceRmsDbfsThreshold
        }
        wasInSilence = isSilent

        consecutiveSilentFrames = if (isSilent) consecutiveSilentFrames + 1 else 0
        val unexpectedSilence = consecutiveSilentFrames >= thresholds.unexpectedSilenceFrames
        val highNoise = noiseFloor != null &&
            nonClippingFrameCount >= thresholds.minFramesForHighNoise &&
            noiseFloor > thresholds.highNoiseFloorDbfsThreshold

        // Defensible digital SNR estimate (only reported once a baseline noise floor exists)
        val estimatedSnrDb: Float? = if (noiseFloor != null && nonClippingFrameCount >= 2 && !stats.clippingDetected) {
            (rmsDbfs - noiseFloor).coerceAtLeast(0f)
        } else {
            null
        }

        val activityState: SignalActivityState
        val quality: SignalQuality
        val isUsable: Boolean
        val statusNoteFa: String
        val guidanceFa: String

        when {
            stats.clippingDetected -> {
                activityState = SignalActivityState.CLIPPING
                quality = SignalQuality.CLIPPING
                isUsable = false
                statusNoteFa = "اعوجاج و کلیپینگ تشخیص داده شد — سیگنال به بیشینه دیجیتال رسید."
                guidanceFa = "گوشی را ۱۵ تا ۲۰ سانتی‌متر از سنتور دورتر کنید یا زاویه میکروفون را کمی بچرخانید."
            }
            isSilent -> {
                activityState = SignalActivityState.SILENCE
                quality = SignalQuality.SILENCE
                isUsable = false
                statusNoteFa = if (unexpectedSilence) {
                    "سکوت غیرمنتظره طولانی تشخیص داده شد — هیچ سیگنالی دریافت نمی‌شود."
                } else {
                    "محیط آرام است؛ برای تست ورودی، یک ضربه ملایم بزنید یا صحبت کنید."
                }
                guidanceFa = if (unexpectedSilence) {
                    "بررسی کنید میکروفون گوشی مسدود نباشد و قاب گوشی یا هدست ورودی را قطع نکرده باشد."
                } else {
                    "گوشی را در فاصله ۴۰ تا ۵۰ سانتی‌متری سنتور قرار دهید و یک صدای آزمایشی ایجاد کنید."
                }
            }
            highNoise -> {
                activityState = SignalActivityState.HIGH_NOISE
                quality = SignalQuality.HIGH_NOISE
                isUsable = false
                statusNoteFa = "کف نویز دیجیتال محیط بالاست و ممکن است دقت پردازش صدا را کاهش دهد."
                guidanceFa = "به محیط آرام‌تری بروید، از پنکه/تهویه فاصله بگیرید و گوشی را کمی به ساز نزدیک‌تر کنید."
            }
            rmsDbfs <= thresholds.lowInputRmsDbfsThreshold -> {
                activityState = SignalActivityState.LOW_INPUT
                quality = SignalQuality.TOO_QUIET
                isUsable = false
                statusNoteFa = "سیگنال دریافت می‌شود اما سطح ورودی دیجیتال ضعیف است."
                guidanceFa = "گوشی را کمی نزدیک‌تر به صفحه سنتور (حدود ۳۵ تا ۴۵ سانتی‌متر) و رو به ساز قرار دهید."
            }
            else -> {
                activityState = SignalActivityState.NORMAL_INPUT
                quality = SignalQuality.OPTIMAL
                isUsable = true
                usableFrameCount += 1
                statusNoteFa = if (stats.nearClippingDetected) {
                    "سطح ورودی نزدیک به سقف دیجیتال است؛ برای جلوگیری از کلیپینگ کمی فاصله بگیرید."
                } else {
                    "سطح ورودی میکروفون متعادل و برای استفاده مناسب است."
                }
                guidanceFa = if (stats.nearClippingDetected) {
                    "گوشی را ۵ تا ۱۰ سانتی‌متر عقب‌تر ببرید تا ضربه‌های قوی دچار کلیپینگ نشوند."
                } else {
                    "موقعیت فعلی گوشی مناسب است. در همین فاصله ثابت تمرین کنید."
                }
            }
        }

        val calibrationStatus = when {
            usableFrameCount >= thresholds.requiredUsableFramesForReady && !stats.clippingDetected && !highNoise ->
                CalibrationStatus.READY
            stats.clippingDetected || highNoise || unexpectedSilence ->
                CalibrationStatus.NEEDS_ADJUSTMENT
            else ->
                CalibrationStatus.CALIBRATING
        }

        return SignalDiagnostics(
            rmsDb = rmsDbfs,
            peakDb = peakDbfs,
            clippingDetected = stats.clippingDetected,
            noiseFloorEstimateDb = noiseFloor,
            signalQuality = quality,
            statusNoteFa = statusNoteFa,
            rmsAmplitude = stats.rmsAmplitude,
            peakAmplitude = stats.peakAmplitude,
            clippedSampleCount = stats.clippedSampleCount,
            consecutiveSilentFrames = consecutiveSilentFrames,
            unexpectedSilenceDetected = unexpectedSilence,
            highNoiseDetected = highNoise,
            activityState = activityState,
            isInputUsable = isUsable,
            usableFrameCount = usableFrameCount,
            totalAnalyzedFrames = totalAnalyzedFrames,
            calibrationStatus = calibrationStatus,
            placementGuidanceFa = guidanceFa,
            nearClippingDetected = stats.nearClippingDetected,
            estimatedSnrDb = estimatedSnrDb
        )
    }

    companion object {
        const val FULL_SCALE_PCM16: Double = 32768.0

        data class SampleStats(
            val rmsAmplitude: Float,
            val peakAmplitude: Float,
            val clippedSampleCount: Int,
            val clippingDetected: Boolean,
            val nearClippingDetected: Boolean = false
        )

        fun computeSampleStats(
            samples: ShortArray,
            sampleCount: Int = samples.size,
            clippingThreshold: Int = 32440,
            nearClippingThreshold: Int = 29490
        ): SampleStats {
            require(sampleCount in 1..samples.size) {
                "sampleCount ($sampleCount) must be within 1..${samples.size}"
            }
            var sumSquares = 0.0
            var maxAbs = 0
            var clippedCount = 0

            for (i in 0 until sampleCount) {
                // Convert to Int before abs() to avoid Short.MIN_VALUE (-32768) overflow
                val magnitude = abs(samples[i].toInt())
                if (magnitude > maxAbs) {
                    maxAbs = magnitude
                }
                if (magnitude >= clippingThreshold) {
                    clippedCount += 1
                }
                val normalized = magnitude / FULL_SCALE_PCM16
                sumSquares += normalized * normalized
            }

            val rms = sqrt(sumSquares / sampleCount.toDouble()).toFloat().coerceIn(0f, 1f)
            val peak = (maxAbs / FULL_SCALE_PCM16).toFloat().coerceIn(0f, 1f)
            val clipping = clippedCount > 0
            val nearClipping = !clipping && maxAbs >= nearClippingThreshold
            return SampleStats(
                rmsAmplitude = rms,
                peakAmplitude = peak,
                clippedSampleCount = clippedCount,
                clippingDetected = clipping,
                nearClippingDetected = nearClipping
            )
        }

        fun amplitudeToDbfs(amplitude: Float, floorDb: Float = -96.0f): Float {
            if (amplitude <= 0f || amplitude.isNaN()) return floorDb
            val clamped = amplitude.coerceIn(1e-6f, 1f)
            val db = (20.0 * log10(clamped.toDouble())).toFloat()
            return db.coerceIn(floorDb, 0.0f)
        }
    }
}
