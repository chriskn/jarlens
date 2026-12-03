package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.model.thresholds.ThresholdColor
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import java.util.Locale

/** The CSS class of a report cell for a color of the threshold config. */
internal fun ThresholdColor.cssClass(): String = when (this) {
    ThresholdColor.HIGH -> "metric-high"
    ThresholdColor.MEDIUM -> "metric-medium"
    ThresholdColor.LOW -> "metric-low"
    ThresholdColor.NONE -> "metric-na"
}

/** The CSS class of [value] under the color rule of [metricId]. */
internal fun ThresholdConfig.cssClass(metricId: String, value: Double): String =
    evaluate(metricId, value).color.cssClass()

/**
 * A limit of the color rule of [metricId] as the JavaScript of the reports writes it: a whole number without a decimal
 * point when [decimals] is 0, otherwise with that many decimals.
 */
internal fun ThresholdConfig.js(metricId: String, step: Int, decimals: Int = 0): String {
    val limit = colorLimit(metricId, step)
    return if (decimals == 0 && limit == limit.toInt().toDouble()) {
        limit.toInt().toString()
    } else if (decimals == 0) {
        limit.toString()
    } else {
        "%.${decimals}f".format(Locale.US, limit)
    }
}
