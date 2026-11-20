package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.ClassKind
import com.jarlens.model.MetricMetadata
import com.jarlens.model.findings.Severity
import com.jarlens.model.findings.ViolationType
import com.jarlens.model.summary.ClassCounts
import com.jarlens.model.summary.CycleHub
import com.jarlens.model.summary.DataQuality
import com.jarlens.model.summary.LargestClass
import com.jarlens.model.summary.MostDependentPackage
import com.jarlens.model.summary.Provenance
import com.jarlens.model.summary.ReportSummary
import com.jarlens.model.summary.RunOptions
import com.jarlens.model.summary.ThresholdEntry
import com.jarlens.model.summary.TopMethod
import com.jarlens.model.summary.ViolationCounts
import com.jarlens.model.summary.ZoneOfPainPackage
import com.jarlens.model.thresholds.Condition

/** Calculates the [ReportSummary]: provenance, counts and the worst methods, classes and packages. */
@Suppress("TooManyFunctions") // one small function per part of the summary
object ReportSummaryCalculator {

    /**
     * @param result the result with its violations; its `summary` gives the JAR and the date
     * @param info the tool version, the option files and the length of the top lists
     * @param options the options of the run that change the numbers
     * @param excludedClasses how many classes the exclusions removed
     */
    fun calculate(
        result: AnalysisResult.Success,
        info: RunInfo,
        options: RunOptions,
        excludedClasses: Int
    ): ReportSummary = ReportSummary(
        provenance = Provenance(
            jarName = result.summary.jarName,
            jarlensVersion = info.jarlensVersion,
            analysisDate = result.summary.analysisDate,
            thresholds = thresholdEntries(result),
            options = options,
            dataQuality = DataQuality(excludedClasses, result.warnings)
        ),
        violations = violationCounts(result),
        classes = classCounts(result),
        topMethods = topMethods(result, info.top),
        largestClasses = largestClasses(result, info.top),
        cycleHubs = cycleHubs(result, info.top),
        zoneOfPain = zoneOfPain(result, info.top),
        mostDependent = mostDependent(result, info.top)
    )

    /** The acceptable range of every metric that has one, by id. */
    private fun thresholdEntries(result: AnalysisResult.Success): List<ThresholdEntry> =
        result.thresholds.ids.sorted().mapNotNull { id ->
            result.thresholds[id]?.acceptable?.let { ThresholdEntry(id, describe(it)) }
        }

    private fun describe(condition: Condition): String = when (condition) {
        is Condition.GreaterThan -> "> ${number(condition.limit)}"
        is Condition.GreaterOrEqual -> ">= ${number(condition.limit)}"
        is Condition.LessThan -> "< ${number(condition.limit)}"
        is Condition.LessOrEqual -> "<= ${number(condition.limit)}"
        is Condition.Between -> "${number(condition.from)} to ${number(condition.to)}"
        is Condition.Equals -> "= ${number(condition.expected)}"
        Condition.Else -> "any"
    }

    private fun number(value: Double): String = if (value == Math.floor(value)) value.toLong().toString() else "$value"

    private fun violationCounts(result: AnalysisResult.Success): ViolationCounts {
        val all = result.violations.byCategory.values.flatten()
        return ViolationCounts(
            total = all.size,
            byType = ViolationType.entries.associateWith { type -> all.count { it.type == type } },
            bySeverity = Severity.entries.associateWith { severity -> all.count { it.severity == severity } }
        )
    }

    private fun classCounts(result: AnalysisResult.Success): ClassCounts {
        val classes = result.packages.flatMap { it.classes }
        return ClassCounts(
            byKind = ClassKind.entries
                .map { kind -> kind.label to classes.count { it.kind == kind } }
                .filter { (_, count) -> count > 0 }
                .toMap(),
            frameworkInstantiated = classes.count { it.frameworkInstantiated.isNotEmpty() },
            generatedMethods = classes.sumOf { it.generatedMethodCount }
        )
    }

    private fun topMethods(result: AnalysisResult.Success, top: Int): List<TopMethod> =
        result.packages.flatMap { it.classes }
            .flatMap { cls ->
                cls.methods.zip(result.methodValues.getValue(cls.name)) { method, values ->
                    TopMethod(
                        cls.name,
                        method.name,
                        method.descriptor,
                        values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
                        values.int(MetricMetadata.INSTRUCTION_COUNT)
                    )
                }
            }
            .sortedWith(
                compareByDescending<TopMethod> { it.cyclomaticComplexity }
                    .thenByDescending { it.instructions }
                    .thenBy { it.className }
                    .thenBy { it.methodName }
                    .thenBy { it.descriptor }
            )
            .take(top)

    private fun largestClasses(result: AnalysisResult.Success, top: Int): List<LargestClass> =
        result.packages.flatMap { it.classes }
            .map { cls ->
                val values = result.valuesOf(cls)
                LargestClass(
                    cls.name,
                    cls.kind.label,
                    values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
                    values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                    values.int(MetricMetadata.LCOM4)
                )
            }
            .sortedWith(compareByDescending<LargestClass> { it.wmc }.thenBy { it.className })
            .take(top)

    /** The packages in cycles, the most cycles first. */
    private fun cycleHubs(result: AnalysisResult.Success, top: Int): List<CycleHub> =
        result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                CycleHub(
                    pkg.name,
                    values.int(MetricMetadata.PKG_CYCLE_COUNT),
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.CLASS_COUNT)
                )
            }
            .filter { it.cycles > 0 }
            .sortedWith(compareByDescending<CycleHub> { it.cycles }.thenBy { it.packageName })
            .take(top)

    /**
     * Stable, concrete packages that many others depend on, by distance weighted by Ca. A package must have at least
     * [MIN_CLASSES_ZONE_OF_PAIN] classes and a defined instability, and not be a data package (Data Class Share of
     * [DATA_SHARE_LIMIT] or more); one without dependents or with distance 0 has nothing to rank. In-sample limits.
     */
    private fun zoneOfPain(result: AnalysisResult.Success, top: Int): List<ZoneOfPainPackage> =
        result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                ZoneOfPainPackage(
                    pkg.name,
                    values[MetricMetadata.DISTANCE],
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values[MetricMetadata.INSTABILITY_PKG],
                    values[MetricMetadata.ABSTRACTNESS],
                    values.int(MetricMetadata.CLASS_COUNT)
                ) to values[MetricMetadata.DATA_CLASS_SHARE]
            }
            .filter { (entry, dataShare) ->
                entry.classes >= MIN_CLASSES_ZONE_OF_PAIN &&
                    !entry.instability.isNaN() &&
                    !(dataShare >= DATA_SHARE_LIMIT) &&
                    entry.distance > 0.0 &&
                    entry.afferent > 0
            }
            .map { it.first }
            .sortedWith(
                compareByDescending<ZoneOfPainPackage> { it.distance * it.afferent }
                    .thenByDescending { it.distance }
                    .thenBy { it.packageName }
            )
            .take(top)

    /** The packages with the most outgoing dependencies; at least [MIN_CLASSES_DEPENDENT] classes. In-sample limit. */
    private fun mostDependent(result: AnalysisResult.Success, top: Int): List<MostDependentPackage> =
        result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                MostDependentPackage(
                    pkg.name,
                    values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.PKG_CYCLE_COUNT),
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.CLASS_COUNT)
                )
            }
            .filter { it.classes >= MIN_CLASSES_DEPENDENT && it.efferent > 0 }
            .sortedWith(compareByDescending<MostDependentPackage> { it.efferent }.thenBy { it.packageName })
            .take(top)

    private const val MIN_CLASSES_ZONE_OF_PAIN = 5
    private const val MIN_CLASSES_DEPENDENT = 3
    private const val DATA_SHARE_LIMIT = 0.5
}
