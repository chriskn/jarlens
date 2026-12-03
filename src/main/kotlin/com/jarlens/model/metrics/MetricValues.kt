package com.jarlens.model.metrics

import java.util.BitSet

// TODO Refactor: looks like the class is outdated. reevaluate the solution

/**
 * The values of every metric of one element (a method, a class, a package or the JAR), by registry entry.
 *
 * The values sit in one array, indexed by the position of the metric among the metrics of its level, so that an
 * analysis of 76,000 methods holds a few hundred bytes per method. All values are doubles: counts are exact below
 * 2^53, and NaN means "not available" as it does in the reports.
 */
class MetricValues private constructor(
    val level: MetricLevel,
    private val values: DoubleArray
) {
    operator fun get(metric: MetricMetadata): Double = values[slot(level, metric)]

    /** The value of a count metric. */
    fun int(
        metric: MetricMetadata
    ): Int = get(metric).also { check(!it.isNaN()) { "${metric.id} is not a count" } }.toInt()

    /** Collects the values of one element; [build] checks that every metric of the level has one. */
    class Builder(private val level: MetricLevel) {
        private val values = DoubleArray(slots(level).size)
        private val assigned = BitSet(values.size)

        operator fun set(metric: MetricMetadata, value: Number) {
            val slot = slot(level, metric)
            values[slot] = value.toDouble()
            assigned.set(slot)
        }

        fun build(): MetricValues {
            val missing = slots(level).filterIndexed { slot, _ -> !assigned[slot] }
            check(missing.isEmpty()) { "No value for ${missing.joinToString { it.id }} on level $level" }
            return MetricValues(level, values)
        }
    }

    private companion object {
        private val SLOTS: Map<MetricLevel, List<MetricMetadata>> =
            MetricLevel.entries.associateWith { level -> MetricMetadata.entries.filter { it.level == level } }

        private val SLOT_OF: Map<MetricMetadata, Int> =
            SLOTS.values.flatMap { metrics -> metrics.mapIndexed { index, metric -> metric to index } }.toMap()

        fun slots(level: MetricLevel): List<MetricMetadata> = SLOTS.getValue(level)

        fun slot(level: MetricLevel, metric: MetricMetadata): Int {
            require(metric.level == level) { "${metric.id} is a ${metric.level} metric, not a $level metric" }
            return SLOT_OF.getValue(metric)
        }
    }
}
