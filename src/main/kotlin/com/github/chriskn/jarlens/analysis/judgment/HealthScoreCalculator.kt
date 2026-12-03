package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.findings.HealthScores
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig

/**
 * Calculates architecture health scores and violation counts.
 * Health scores range from 0 (worst) to 100 (best).
 */
@Suppress("MagicNumber")
object HealthScoreCalculator {
    private const val HEALTH_COMPONENTS_COUNT = 4

    /** The scores before the calculation: all zero, for the result that the calculator itself reads. */
    fun pending(summary: JarSummary) = HealthScores(
        jarName = summary.jarName,
        analysisDate = summary.analysisDate,
        overallHealth = 0,
        couplingHealth = 0,
        complexityHealth = 0,
        cohesionHealth = 0,
        designQualityHealth = 0,
        totalViolations = 0,
        structuralViolations = 0,
        couplingViolations = 0,
        complexityViolations = 0,
        cohesionViolations = 0,
        cyclesCount = 0,
        unstablePackages = 0,
        highlyCoupledPackages = 0,
        godClasses = 0,
        highComplexityClasses = 0,
        lowCohesionClasses = 0,
        complexMethods = 0,
        thresholdWMC = 0,
        thresholdCC = 0,
        thresholdI = 0.0,
        thresholdCBO = 0,
        thresholdLCOM4 = 0,
        thresholdHMin = 0.0,
        thresholdHMax = 0.0
    )

    /**
     * Calculate health scores and violations from JAR summary and analysis result.
     * @param summary JAR-level aggregated metrics
     * @param result Full analysis result for detailed violation counting
     * @return HealthScores containing health scores (0-100) and violation counts
     */
    @Suppress("LongMethod") // one straight-line pass: counts, then the HealthScores constructor
    fun calculate(summary: JarSummary, result: AnalysisResult.Success): HealthScores {
        val thresholds = result.thresholds

        // Calculate health scores (0-100)
        val classTanglePercent = classTanglePercent(result)
        val couplingHealth = calculateCouplingHealth(summary, classTanglePercent, thresholds)
        val complexityHealth = calculateComplexityHealth(summary, thresholds)
        val cohesionHealth = calculateCohesionHealth(summary, thresholds)
        val packageComponentPercent = packageComponentPercent(result)
        val designHealth = calculateDesignQualityHealth(packageComponentPercent, averageDistance(result), thresholds)
        val overallHealth = (
            couplingHealth + complexityHealth + cohesionHealth + designHealth
            ) / HEALTH_COMPONENTS_COUNT
        // Count the violations after the filter: one that is expected for the kind of class (suppressed) is not
        // counted;
        // the catalog and the summary keep every violation, so the raw counts are not lost
        val cyclesCount = summary.cycles // the paths of package-cycles.txt, as information
        val counts = result.violations.byCategory.values.flatten().filter { it.suppressed == null }
            .groupingBy { it.type }.eachCount()
        fun found(type: ViolationType) = counts[type] ?: 0
        val unstablePackages = found(ViolationType.UNSTABLE_PACKAGE)
        val highlyCoupledPackages = found(ViolationType.HIGH_COUPLING_PACKAGE)
        val godClasses = found(ViolationType.GOD_CLASS)
        val highComplexityClasses = godClasses // Same threshold; reported, but not added to the totals
        val lowCohesionClasses = found(ViolationType.LOW_COHESION_CLASS)
        val complexMethods = found(ViolationType.HIGH_COMPLEXITY_METHOD)

        // Each finding counts once: a tangle (cycle component) is one violation however many paths it holds, and
        // high-complexity classes are the god classes (same threshold)
        val structuralViolations = found(ViolationType.CIRCULAR_DEPENDENCY)
        val couplingViolations = unstablePackages + highlyCoupledPackages
        val complexityViolations = godClasses + complexMethods
        val cohesionViolations = lowCohesionClasses

        return HealthScores(
            jarName = summary.jarName,
            analysisDate = summary.analysisDate,

            overallHealth = overallHealth,
            couplingHealth = couplingHealth,
            complexityHealth = complexityHealth,
            cohesionHealth = cohesionHealth,
            designQualityHealth = designHealth,

            totalViolations = structuralViolations + couplingViolations + complexityViolations + cohesionViolations,
            structuralViolations = structuralViolations,
            couplingViolations = couplingViolations,
            complexityViolations = complexityViolations,
            cohesionViolations = cohesionViolations,

            cyclesCount = cyclesCount,
            unstablePackages = unstablePackages,
            highlyCoupledPackages = highlyCoupledPackages,
            godClasses = godClasses,
            highComplexityClasses = highComplexityClasses,
            lowCohesionClasses = lowCohesionClasses,
            complexMethods = complexMethods,
            thresholdWMC = thresholds.acceptableLimit("weightedMethodsPerClass").toInt(),
            thresholdCC = thresholds.acceptableLimit("cyclomaticComplexity").toInt(),
            thresholdI = thresholds.acceptableLimit("instabilityPkg"),
            thresholdCBO = thresholds.acceptableLimit("couplingBetweenObjects").toInt(),
            thresholdLCOM4 = thresholds.acceptableLimit("lcom4").toInt(),
            thresholdHMin = thresholds.colorLimit("relationalCohesion", 0),
            thresholdHMax = thresholds.colorLimit("relationalCohesion", 1),
            classTanglePercent = classTanglePercent,
            packageComponentPercent = packageComponentPercent
        )
    }

    /**
     * Coupling health (0-100): the points of the average instability, the average CBO and the share of the classes in
     * class tangles (without the tangles of an outer class and its nested classes), which replaced the path count.
     */
    private fun calculateCouplingHealth(
        summary: JarSummary,
        classTanglePercent: Double,
        thresholds: ThresholdConfig
    ): Int = points(thresholds, "jarAvgInstability", summary.avgInstability) +
        points(thresholds, "jarAvgCbo", summary.avgCBO) +
        points(thresholds, "jarClassTanglePercent", classTanglePercent)

    /** The share (percent) of the classes in a class tangle that is not an outer class with its nested classes. */
    private fun classTanglePercent(result: AnalysisResult.Success): Double {
        val classes = result.packages.sumOf { it.classes.size }
        val tangled = result.cycleComponents.classes.filterNot { it.parentChildOnly }.sumOf { it.size }
        return if (classes == 0) 0.0 else 100.0 * tangled / classes
    }

    /** Complexity health (0-100): the points of the average WMC, the average method CC and the biggest class. */
    private fun calculateComplexityHealth(summary: JarSummary, thresholds: ThresholdConfig): Int =
        points(thresholds, "jarAvgWmc", summary.avgWMC) +
            points(thresholds, "jarAvgMethodCc", summary.avgMethodCC) +
            points(thresholds, "jarMaxWmc", summary.maxWMC.toDouble())

    /** Cohesion health (0-100): the points of the average LCOM4 and the average package cohesion. */
    private fun calculateCohesionHealth(summary: JarSummary, thresholds: ThresholdConfig): Int =
        points(thresholds, "jarAvgLcom4", summary.avgLCOM4) +
            points(thresholds, "jarAvgPackageCohesion", summary.avgPackageCohesion)

    /**
     * Design quality health (0-100): the points of the share of the packages in package components (without the parent
     * and child ones), which replaced the share of the packages in cycles, and the average distance.
     */
    private fun calculateDesignQualityHealth(
        packageComponentPercent: Double,
        averageDistance: Double,
        thresholds: ThresholdConfig
    ): Int = points(thresholds, "jarPackageComponentPercent", packageComponentPercent) +
        points(thresholds, "jarAvgDistance", averageDistance)

    /** The share (percent) of the packages in a package component that is not a package with its sub-packages. */
    private fun packageComponentPercent(result: AnalysisResult.Success): Double {
        val packages = result.packages.size
        val tangled = result.cycleComponents.packages.filterNot { it.parentChildOnly }.sumOf { it.size }
        return if (packages == 0) 0.0 else 100.0 * tangled / packages
    }

    private fun points(thresholds: ThresholdConfig, id: String, value: Double): Int =
        checkNotNull(thresholds.evaluate(id, value).healthPoints) { "No health points for $id" }

    /** Average distance from the main sequence over packages with coupling (NaN if none). */
    private fun averageDistance(result: AnalysisResult.Success): Double =
        result.jarValues[MetricMetadata.JAR_AVG_DISTANCE]
}
