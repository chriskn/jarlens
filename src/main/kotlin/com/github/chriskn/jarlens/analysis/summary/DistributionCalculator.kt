package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.summary.DistributionPopulation
import com.github.chriskn.jarlens.model.summary.Distributions
import com.github.chriskn.jarlens.model.summary.HistogramBin
import com.github.chriskn.jarlens.model.summary.MetricDistribution
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.DistributionRules
import com.github.chriskn.jarlens.model.thresholds.ExcludedMethod

/**
 * Calculates the [Distributions] of a result: percentiles with intervals and the share above the limits of the class
 * metrics (WMC, CBO, Ce) over the logic classes and of the cyclomatic complexity over their methods. It reads the
 * finished result, so classes and methods are those the reports show (after `--merge-nested` and the exclusions).
 * Parts of the settings the thresholds do not set fall back to the bundled defaults.
 */
object DistributionCalculator {

    /** The settings of the distributions: those of the result, the bundled defaults fill what they leave unset. */
    private fun rules(result: AnalysisResult.Success): DistributionRules =
        ThresholdLoader.defaults().distributions.overriddenBy(result.thresholds.distributions)

    /** The kinds of class that count as logic: the population of the distributions and of the lists built on it. */
    fun logicKinds(result: AnalysisResult.Success): Set<ClassKind> = bundled(rules(result).logicKinds)

    fun calculate(result: AnalysisResult.Success): Distributions {
        val rules = rules(result)
        val kinds = bundled(rules.logicKinds)
        val excluded = bundled(rules.methodExclude)
        val minN = bundled(rules.minN)
        val confidence = bundled(rules.confidence)
        val classes = result.packages.flatMap { it.classes }
        val logic = classes.filter { it.kind in kinds }
        val classInstructions = classes.associateWith { result.valuesOf(it).int(CLASS_INSTRUCTIONS) }
        val methods = logic.flatMap { cls -> keptMethods(result, cls, excluded) }
        val settings = Settings(minN, confidence)
        return Distributions(
            population = DistributionPopulation(
                logicKinds = ClassKind.entries.filter { it in kinds }.map { it.label },
                classes = classes.size,
                logicClasses = logic.size,
                instructions = classInstructions.values.sumOf { it.toLong() },
                logicInstructions = logic.sumOf { classInstructions.getValue(it).toLong() },
                methods = methods.size,
                methodRule = methodRule(excluded)
            ),
            percentileMethod = PERCENTILE_METHOD,
            confidence = confidence,
            minN = minN,
            classMetrics = linkedMapOf(
                "wmc" to classMetric(result, logic, MetricMetadata.WEIGHTED_METHODS_PER_CLASS, WMC_ID, settings),
                "cbo" to classMetric(result, logic, MetricMetadata.COUPLING_BETWEEN_OBJECTS, CBO_ID, settings),
                "ce" to classMetric(result, logic, MetricMetadata.EFFERENT_COUPLING_CLASS, null, settings)
            ),
            methodMetrics = linkedMapOf("cc" to metric(methods, METHOD_LEVELS, result, CC_ID, settings))
        )
    }

    /** A setting the bundled defaults always set. */
    private fun <T : Any> bundled(value: T?): T = checkNotNull(value)

    private class Settings(val minN: Int, val confidence: Double)

    /** A value and the instructions that sit in the entity it belongs to. */
    private class Entity(val value: Double, val instructions: Int)

    private fun classMetric(
        result: AnalysisResult.Success,
        logic: List<Class>,
        metric: MetricMetadata,
        limitId: String?,
        settings: Settings
    ): MetricDistribution {
        val entities = logic.map { cls ->
            val values = result.valuesOf(cls)
            Entity(values[metric], values.int(CLASS_INSTRUCTIONS))
        }
        return metric(entities, CLASS_LEVELS, result, limitId, settings)
    }

    /** The methods of [cls] that the population keeps, with their complexity and instructions. */
    private fun keptMethods(result: AnalysisResult.Success, cls: Class, excluded: Set<ExcludedMethod>): List<Entity> =
        cls.methods.zip(result.methodValues.getValue(cls.name))
            .filter { (method, _) -> excluded.none { isOfType(method, it) } }
            .map { (_, values) ->
                Entity(
                    values[MetricMetadata.CYCLOMATIC_COMPLEXITY],
                    values.int(MetricMetadata.INSTRUCTION_COUNT)
                )
            }

    private fun isOfType(method: Method, type: ExcludedMethod): Boolean = when (type) {
        ExcludedMethod.LAMBDA -> method.isLambda
        ExcludedMethod.GENERATED -> method.isGenerated
        ExcludedMethod.BODILESS -> !method.hasBody
        ExcludedMethod.CONSTRUCTOR -> method.kind == MethodKind.CONSTRUCTOR
        ExcludedMethod.GETTER -> method.kind == MethodKind.GETTER
        ExcludedMethod.SETTER -> method.kind == MethodKind.SETTER
        ExcludedMethod.FACTORY -> method.kind == MethodKind.FACTORY
        ExcludedMethod.DELEGATE -> method.kind == MethodKind.DELEGATE
    }

    private fun methodRule(excluded: Set<ExcludedMethod>): String {
        val names = ExcludedMethod.entries.filter { it in excluded }.joinToString(", ") { it.label }
        return if (names.isEmpty()) {
            "all methods of the logic classes"
        } else {
            "methods of the logic classes, without $names"
        }
    }

    /**
     * The statistics of [entities]. The limit is the acceptable range of [limitId] in the thresholds of the run, if it
     * has one: an entity is above it when the range does not hold for its value.
     */
    private fun metric(
        entities: List<Entity>,
        levels: List<Pair<String, Double>>,
        result: AnalysisResult.Success,
        limitId: String?,
        settings: Settings
    ): MetricDistribution {
        val sorted = entities.map { it.value }.sorted()
        val limit: Condition? = limitId?.let { result.thresholds[it]?.acceptable }?.takeUnless { it.limit.isNaN() }
        val above = limit?.let { condition -> entities.filterNot { condition.test(it.value) } }
        val instructions = entities.sumOf { it.instructions.toLong() }
        return MetricDistribution(
            n = entities.size,
            lowN = entities.size < settings.minN,
            percentiles = levels.associate { (name, q) ->
                name to Percentiles.percentile(sorted, q, settings.confidence)
            },
            max = sorted.lastOrNull(),
            limit = limit?.limit,
            shareAbove = above?.takeIf { entities.isNotEmpty() }?.let { PERCENT * it.size / entities.size },
            instructionShareAbove = above?.takeIf { instructions > 0 }?.let { list ->
                PERCENT * list.sumOf { it.instructions.toLong() } / instructions
            },
            histogram = histogram(sorted)
        )
    }

    /**
     * How many of the [sorted] values lie in each bin. The bins are fixed (0, 1, 2, 3-4, 5-9, 10-14, ... 200 and
     * more) so the histograms of two JARs can be put side by side; the values are whole numbers.
     */
    private fun histogram(sorted: List<Double>): List<Int> =
        if (sorted.isEmpty()) {
            emptyList()
        } else {
            HistogramBin.FIXED.map { bin -> sorted.count { it >= bin.from && (bin.to == null || it < bin.to + 1) } }
        }

    private const val PERCENTILE_METHOD = "linear interpolation (type 7)"
    private const val WMC_ID = "weightedMethodsPerClass"
    private const val CBO_ID = "couplingBetweenObjects"
    private const val CC_ID = "cyclomaticComplexity"
    private val CLASS_INSTRUCTIONS = MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS
    private const val PERCENT = 100.0

    private const val Q50 = 0.5
    private const val Q75 = 0.75
    private const val Q90 = 0.9
    private val CLASS_LEVELS = listOf("p50" to Q50, "p75" to Q75, "p90" to Q90)
    private val METHOD_LEVELS = listOf("p75" to Q75, "p90" to Q90)
}
