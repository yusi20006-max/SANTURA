package com.example.santuracademy.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin, zero-allocation-in-steady-state iterative Radix-2 Cooley-Tukey FFT.
 *
 * Precomputes bit-reversal indices and trigonometric twiddle tables once per FFT size [fftSize]
 * so repeated real-time frame analysis incurs zero per-frame heap allocations.
 *
 * Strictly independent of Android APIs, UI, and musical domain concepts.
 */
internal class Radix2Fft(val fftSize: Int) {
    init {
        require(fftSize >= 2 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize ($fftSize) must be a power of two >= 2"
        }
    }

    private val bitReverse: IntArray = IntArray(fftSize)
    private val cosTable: DoubleArray = DoubleArray(fftSize / 2)
    private val sinTable: DoubleArray = DoubleArray(fftSize / 2)

    init {
        val bits = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            bitReverse[i] = Integer.reverse(i) ushr (32 - bits)
        }
        val angleStep = -2.0 * PI / fftSize.toDouble()
        for (k in 0 until fftSize / 2) {
            val angle = angleStep * k
            cosTable[k] = cos(angle)
            sinTable[k] = sin(angle)
        }
    }

    /**
     * Performs an in-place complex FFT (or inverse FFT scaled by 1/N when [inverse] is true).
     */
    fun transform(real: DoubleArray, imag: DoubleArray, inverse: Boolean = false) {
        require(real.size >= fftSize && imag.size >= fftSize) {
            "Input arrays must have length >= $fftSize"
        }

        // Bit-reversal permutation
        for (i in 0 until fftSize) {
            val j = bitReverse[i]
            if (j > i) {
                val tmpRe = real[i]
                real[i] = real[j]
                real[j] = tmpRe

                val tmpIm = imag[i]
                imag[i] = imag[j]
                imag[j] = tmpIm
            }
        }

        // Iterative Cooley-Tukey butterfly stages
        var halfSize = 1
        while (halfSize < fftSize) {
            val fullSize = halfSize shl 1
            val tableStep = fftSize / fullSize

            var blockStart = 0
            while (blockStart < fftSize) {
                var tableIdx = 0
                for (offset in 0 until halfSize) {
                    val evenIdx = blockStart + offset
                    val oddIdx = evenIdx + halfSize

                    val wr = cosTable[tableIdx]
                    val wi = if (inverse) -sinTable[tableIdx] else sinTable[tableIdx]

                    val oddRe = real[oddIdx]
                    val oddIm = imag[oddIdx]

                    val tRe = wr * oddRe - wi * oddIm
                    val tIm = wr * oddIm + wi * oddRe

                    real[oddIdx] = real[evenIdx] - tRe
                    imag[oddIdx] = imag[evenIdx] - tIm
                    real[evenIdx] += tRe
                    imag[evenIdx] += tIm

                    tableIdx += tableStep
                }
                blockStart += fullSize
            }
            halfSize = fullSize
        }

        if (inverse) {
            val invScale = 1.0 / fftSize.toDouble()
            for (i in 0 until fftSize) {
                real[i] *= invScale
                imag[i] *= invScale
            }
        }
    }

    companion object {
        fun nextPowerOfTwo(value: Int): Int {
            require(value >= 1) { "value must be >= 1" }
            var p = 1
            while (p < value) {
                p = p shl 1
            }
            return p.coerceAtLeast(2)
        }
    }
}
