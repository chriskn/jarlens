package com.github.chriskn.jarlens.model.summary

/**
 * The shape of the class and method metrics of one JAR with a few numbers that can be compared between JARs:
 * percentiles with intervals, and the share above the limits. No mean, no ranking, no score, no size adjustment.
 *
 * @property population which classes and methods the numbers are taken over, and their counts
 * @property percentileMethod how a percentile is interpolated, so it can be recomputed from the CSV files
 * @property confidence the level of every interval, above 0 and below 1
 * @property minN a population of fewer entities than this is flagged small ([MetricDistribution.lowN])
 * @property classMetrics `wmc`, `cbo` and `ce` over the logic classes
 * @property methodMetrics `cc` over the methods of the population
 */
data class Distributions(
    val population: DistributionPopulation,
    val percentileMethod: String,
    val confidence: Double,
    val minN: Int,
    val classMetrics: Map<String, MetricDistribution>,
    val methodMetrics: Map<String, MetricDistribution>
) {
    companion object {
        /** The distributions before they are calculated, for the result the calculator itself reads. */
        val PENDING = Distributions(
            DistributionPopulation(emptyList(), 0, 0, 0, 0, 0, ""),
            "",
            0.0,
            0,
            emptyMap(),
            emptyMap()
        )
    }
}

/**
 * The population of the distributions.
 *
 * @property logicKinds the class kinds that count as logic classes
 * @property classes all classes of the result
 * @property logicClasses the classes of [logicKinds]
 * @property instructions the bytecode instructions of all classes
 * @property logicInstructions the bytecode instructions of the logic classes
 * @property methods the methods of the logic classes that the rule keeps
 * @property methodRule which methods are kept, in words
 */
data class DistributionPopulation(
    val logicKinds: List<String>,
    val classes: Int,
    val logicClasses: Int,
    val instructions: Long,
    val logicInstructions: Long,
    val methods: Int,
    val methodRule: String
)

/**
 * One metric of one population.
 *
 * @property n how many entities the statistics are over
 * @property lowN true if [n] is below the minimum (`distributions.minN`): the numbers are weak
 * @property percentiles by name (`p50`, `p75`, `p90`), in the order they are reported; null for an empty population
 * @property max the largest value, null for an empty population
 * @property limit the effective limit of the metric, null if it has none
 * @property shareAbove percent of the entities above [limit]; null without a limit or without entities
 * @property instructionShareAbove percent of the instructions of the population in entities above [limit]; null
 *   without a limit or without instructions
 */
data class MetricDistribution(
    val n: Int,
    val lowN: Boolean,
    val percentiles: Map<String, Percentile?>,
    val max: Double?,
    val limit: Double?,
    val shareAbove: Double?,
    val instructionShareAbove: Double?
)

/** A percentile of a sample and its confidence interval. */
data class Percentile(val value: Double, val interval: PercentileInterval)
