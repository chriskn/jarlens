package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.model.summary.Percentile
import com.github.chriskn.jarlens.model.summary.PercentileInterval
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln

/**
 * Percentiles of a sample and their confidence intervals, for the distributions of the summary. Every sample is
 * sorted ascending by the caller. Deterministic: no random numbers.
 */
object Percentiles {

    /**
     * The [q]-th percentile (0 to 1) of [sorted] by linear interpolation between the closest ranks (type 7, the
     * default of numpy), so that it can be recomputed from the CSV files; null for an empty sample.
     */
    fun value(sorted: List<Double>, q: Double): Double? {
        require(q in 0.0..1.0) { "The percentile must be from 0 to 1: $q" }
        return if (sorted.isEmpty()) null else interpolate(sorted, q)
    }

    /** The [q]-th percentile with its interval at [confidence] (see [interval]); null for an empty sample. */
    fun percentile(sorted: List<Double>, q: Double, confidence: Double): Percentile? {
        val interval = interval(sorted, q, confidence) ?: return null
        return Percentile(interpolate(sorted, q), interval)
    }

    private fun interpolate(sorted: List<Double>, q: Double): Double {
        val position = (sorted.size - 1) * q
        val below = floor(position).toInt()
        val above = minOf(below + 1, sorted.size - 1)
        return sorted[below] + (position - below) * (sorted[above] - sorted[below])
    }

    /**
     * The interval of the [q]-th percentile (above 0 and below 1) of [sorted] at the level [confidence] (above 0 and
     * below 1), from order statistics; null for an empty sample. With n observations, `lo` is x(r) for the largest r
     * with P(Bin(n, q) <= r - 1) <= (1 - confidence) / 2, and `hi` is x(s) for the smallest s with
     * P(Bin(n, q) <= s - 1) >= 1 - (1 - confidence) / 2. If no such rank exists the end is the sample minimum
     * (`loOpen`) or maximum (`hiOpen`): the sample cannot bound the percentile on that side.
     */
    fun interval(sorted: List<Double>, q: Double, confidence: Double): PercentileInterval? {
        require(q > 0.0 && q < 1.0) { "The percentile of an interval must be above 0 and below 1: $q" }
        require(confidence > 0.0 && confidence < 1.0) { "The confidence must be above 0 and below 1: $confidence" }
        if (sorted.isEmpty()) return null
        val n = sorted.size
        val tail = (1.0 - confidence) / 2.0
        val logFactorial = DoubleArray(n + 1).also { table ->
            for (i in 2..n) table[i] = table[i - 1] + ln(i.toDouble())
        }
        var cumulative = 0.0
        var lo = 0 // rank r, 0 while none qualifies
        var hi = 0 // rank s, 0 while none qualifies
        for (k in 0 until n) { // cumulative is P(Bin(n, q) <= k), the rank is k + 1
            val logPmf = logFactorial[n] - logFactorial[k] - logFactorial[n - k] + k * ln(q) + (n - k) * ln(1.0 - q)
            cumulative += exp(logPmf)
            if (cumulative <= tail) lo = k + 1
            if (hi == 0 && cumulative >= 1.0 - tail) hi = k + 1
        }
        return PercentileInterval(
            lo = sorted[maxOf(lo, 1) - 1],
            hi = sorted[(if (hi == 0) n else hi) - 1],
            loOpen = lo == 0,
            hiOpen = hi == 0
        )
    }
}
