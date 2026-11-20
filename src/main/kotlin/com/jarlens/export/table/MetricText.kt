package com.jarlens.export.table

import java.util.Locale

/** How the tabular exports write a ratio: three decimals with a dot, "N/A" when it is undefined. */
internal object MetricText {
    fun format(value: Double): String = if (value.isNaN()) "N/A" else "%.3f".format(Locale.US, value)

    /** A value or a limit: a whole number without decimals, otherwise as [format]. */
    fun number(value: Double): String = if (value == Math.floor(value) && !value.isInfinite()) {
        value.toLong().toString()
    } else {
        format(value)
    }
}
