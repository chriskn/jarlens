package com.github.chriskn.jarlens.model.thresholds

/**
 * The magnitude of a value in a report: the names describe how large it is, not whether that is good (PO, Q1).
 */
enum class ThresholdColor { NONE, LOW, MEDIUM, HIGH }

/** How serious a violation is. Evaluated only outside the acceptable range, from fixed values. */
enum class ThresholdSeverity { LOW, MEDIUM, HIGH, CRITICAL }

/**
 * A test on one number. [Between] includes both ends. [Else] always holds: it ends a [StepRule].
 */
sealed interface Condition {
    fun test(value: Double): Boolean

    /** The number the condition compares with (the lower end of a range); NaN for [Else]. */
    val limit: Double

    data class GreaterThan(override val limit: Double) : Condition {
        override fun test(value: Double) = value > limit
    }

    data class GreaterOrEqual(override val limit: Double) : Condition {
        override fun test(value: Double) = value >= limit
    }

    data class LessThan(override val limit: Double) : Condition {
        override fun test(value: Double) = value < limit
    }

    data class LessOrEqual(override val limit: Double) : Condition {
        override fun test(value: Double) = value <= limit
    }

    data class Between(val from: Double, val to: Double) : Condition {
        override val limit get() = from

        override fun test(value: Double) = value in from..to
    }

    data class Equals(val expected: Double) : Condition {
        override val limit get() = expected

        override fun test(value: Double) = value == expected
    }

    data object Else : Condition {
        override val limit get() = Double.NaN

        override fun test(value: Double) = true
    }
}

/** The condition as short text such as `<= 100` or `1.5 to 4`; `any` for [Condition.Else]. */
fun Condition.describe(): String = when (this) {
    is Condition.GreaterThan -> "> ${numberText(limit)}"
    is Condition.GreaterOrEqual -> ">= ${numberText(limit)}"
    is Condition.LessThan -> "< ${numberText(limit)}"
    is Condition.LessOrEqual -> "<= ${numberText(limit)}"
    is Condition.Between -> "${numberText(from)} to ${numberText(to)}"
    is Condition.Equals -> "= ${numberText(expected)}"
    Condition.Else -> "any"
}

private fun numberText(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else "$value"

/** One step of a [StepRule]: when the [condition] holds, the result is the [outcome]. */
data class Step<T>(val condition: Condition, val outcome: T)

/**
 * Steps checked in order; the first one that holds wins. A value that is not a number (N/A) gets the [missing]
 * outcome, and a value no step holds for gets none.
 */
data class StepRule<T>(val steps: List<Step<T>>, val missing: T? = null) {
    fun evaluate(value: Double): T? =
        if (value.isNaN()) missing else steps.firstOrNull { it.condition.test(value) }?.outcome

    /**
     * The place of the outcome [evaluate] gives in [outcomes], or null if none: the one for a value that is not a
     * number comes first (if the rule has it), then the steps in order.
     */
    fun bandOf(value: Double): Int? {
        val first = if (missing != null) 1 else 0
        return if (value.isNaN()) {
            if (missing != null) 0 else null
        } else {
            steps.indexOfFirst { it.condition.test(value) }.takeIf { it >= 0 }?.plus(first)
        }
    }

    /** The outcomes in the order of [bandOf]: the missing one first (if the rule has it), then those of the steps. */
    fun outcomes(): List<T> = listOfNotNull(missing) + steps.map { it.outcome }
}

/**
 * The judgment of one metric, as data. Every part is optional; a metric without a part is not judged in that way.
 * - [colors]: the magnitude color of the value.
 * - [acceptable]: the range of acceptable values; outside it the value is a violation.
 * - [severity]: how serious a violation is, only asked outside the acceptable range.
 * - [healthPoints]: the points the value adds to a health score.
 * - [classification]: a label for the value, for example a grade or DATA_HOLDER.
 */
data class Threshold(
    val colors: StepRule<ThresholdColor>? = null,
    val acceptable: Condition? = null,
    val severity: StepRule<ThresholdSeverity>? = null,
    val healthPoints: StepRule<Int>? = null,
    val classification: StepRule<String>? = null
) {
    /** The judgment of [value]. A value that is not a number is acceptable: there is nothing to judge. */
    fun evaluate(value: Double): ThresholdResult {
        val isAcceptable = value.isNaN() || acceptable?.test(value) ?: true
        return ThresholdResult(
            color = colors?.evaluate(value) ?: ThresholdColor.NONE,
            acceptable = isAcceptable,
            severity = if (isAcceptable) null else severity?.evaluate(value),
            healthPoints = healthPoints?.evaluate(value),
            classification = classification?.evaluate(value)
        )
    }
}

/** What a [Threshold] says about one value. */
data class ThresholdResult(
    val color: ThresholdColor,
    val acceptable: Boolean,
    val severity: ThresholdSeverity?,
    val healthPoints: Int?,
    val classification: String?
)
