package io.github.tweeter042.alarmclock.feature.sleep.testing

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** Small spectral analysis helpers for the noise tests (radix-2 FFT + Welch averaging). */
object Spectrum {

    /** In-place iterative radix-2 FFT; [re] and [im] have a power-of-two length. */
    fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2 * PI / len
            val wRe = cos(angle)
            val wIm = sin(angle)
            var i = 0
            while (i < n) {
                var curRe = 1.0
                var curIm = 0.0
                for (k in 0 until len / 2) {
                    val aRe = re[i + k]
                    val aIm = im[i + k]
                    val bRe = re[i + k + len / 2] * curRe - im[i + k + len / 2] * curIm
                    val bIm = re[i + k + len / 2] * curIm + im[i + k + len / 2] * curRe
                    re[i + k] = aRe + bRe
                    im[i + k] = aIm + bIm
                    re[i + k + len / 2] = aRe - bRe
                    im[i + k + len / 2] = aIm - bIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Welch power spectral density (Hann window, 50 % overlap) of a mono signal: power per bin. */
    fun psd(signal: FloatArray, size: Int = 4_096): DoubleArray {
        val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / (size - 1)) }
        val power = DoubleArray(size / 2)
        var segments = 0
        var start = 0
        while (start + size <= signal.size) {
            val re = DoubleArray(size) { signal[start + it] * window[it] }
            val im = DoubleArray(size)
            fft(re, im)
            for (k in 0 until size / 2) power[k] += re[k] * re[k] + im[k] * im[k]
            segments++
            start += size / 2
        }
        for (k in power.indices) power[k] /= segments.coerceAtLeast(1)
        return power
    }

    /** Mean power (dB) of the bins in [lowHz, highHz). */
    fun bandDb(psd: DoubleArray, sampleRate: Int, lowHz: Double, highHz: Double): Double {
        val binHz = sampleRate / 2.0 / psd.size
        val from = (lowHz / binHz).toInt().coerceAtLeast(1)
        val to = (highHz / binHz).toInt().coerceAtMost(psd.size)
        val mean = (from until to).sumOf { psd[it] } / (to - from)
        return 10 * log10(mean)
    }

    /** Least-squares slope of power (dB) per octave over octave bands centred on [centres]. */
    fun slopeDbPerOctave(psd: DoubleArray, sampleRate: Int, centres: List<Double>): Double {
        val xs = centres.map { ln(it) / ln(2.0) }
        val ys = centres.map { c -> bandDb(psd, sampleRate, c / sqrt(2.0), c * sqrt(2.0)) }
        val mx = xs.average()
        val my = ys.average()
        val num = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        val den = xs.indices.sumOf { (xs[it] - mx) * (xs[it] - mx) }
        return num / den
    }

    fun rms(samples: FloatArray, from: Int = 0, to: Int = samples.size): Double {
        var sum = 0.0
        for (i in from until to) sum += samples[i].toDouble() * samples[i]
        return sqrt(sum / (to - from).coerceAtLeast(1))
    }
}
