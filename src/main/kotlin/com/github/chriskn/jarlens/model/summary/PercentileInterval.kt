package com.github.chriskn.jarlens.model.summary

/**
 * A distribution-free confidence interval around a percentile of a sample, from two order statistics.
 *
 * @property lo the lower end, an observation of the sample
 * @property hi the upper end, an observation of the sample
 * @property loOpen true if the sample is too small to bound the percentile from below: [lo] is the sample minimum
 * @property hiOpen true if the sample is too small to bound the percentile from above: [hi] is the sample maximum
 */
data class PercentileInterval(val lo: Double, val hi: Double, val loOpen: Boolean, val hiOpen: Boolean)
