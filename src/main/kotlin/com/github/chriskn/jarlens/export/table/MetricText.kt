package com.github.chriskn.jarlens.export.table

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** How the tabular exports write a ratio: three decimals with a dot, empty when it is undefined (NaN). */
internal object MetricText {
    const val DECIMALS = 3

    /** True for a value that has no number to show: NaN, or infinite (an Excel cell cannot hold it). */
    fun undefined(value: Double): Boolean = value.isNaN() || value.isInfinite()

    fun format(value: Double): String = if (undefined(value)) "" else "%.3f".format(Locale.US, value)

    /** [value] rounded half up to [DECIMALS] decimals, the number a cell holds; [value] itself if undefined. */
    fun round(value: Double): Double =
        if (undefined(value)) value else BigDecimal.valueOf(value).setScale(DECIMALS, RoundingMode.HALF_UP).toDouble()

    /** A ratio as JSON: rounded like the other formats, null if undefined. */
    fun json(value: Double): JsonElement = if (undefined(value)) JsonNull else JsonPrimitive(round(value))

    /** A value or a limit as a number: a Long when it is whole, otherwise the Double; NaN if undefined. */
    fun number(value: Double): Number = when {
        undefined(value) -> Double.NaN
        value == Math.floor(value) -> value.toLong()
        else -> value
    }
}
