package com.jarlens.export

import java.util.Locale

/** How the tabular exports write a ratio: three decimals with a dot, "N/A" when it is undefined. */
internal object MetricText {
    fun format(value: Double): String = if (value.isNaN()) "N/A" else "%.3f".format(Locale.US, value)
}
