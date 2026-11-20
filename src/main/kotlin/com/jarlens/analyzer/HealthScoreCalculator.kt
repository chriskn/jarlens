package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.HealthScores
import com.jarlens.model.JarSummary
import com.jarlens.model.MetricMetadata
import com.jarlens.model.thresholds.ThresholdConfig

/**
 * Calculates architecture health scores and violation counts.
 * Health scores range from 0 (worst) to 100 (best).
 */
@Suppress("MagicNumber")
object HealthScoreCalculator {
    private const val HEALTH_COMPONENTS_COUNT = 4

    /** The scores before the calculation: all zero, for the result that the calculator itself reads. */
    fun pending(summary: JarSummary) = HealthScores(
        summary.jarName, summary.analysisDate,
        0, 0, 0, 0, 0, // health scores
        0, 0, 0, 0, 0, // violation summary
        0, 0, 0, 0, 0, 0, 0, // violation details
        0, 0, 0.0, 0, 0, 0.0, 0.0 // thresholds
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
        val allClasses = result.packages.flatMap { it.classes }
        val allMethods = allClasses.flatMap { it.methods }

        // Calculate health scores (0-100)
        val couplingHealth = calculateCouplingHealth(summary, thresholds)
        val complexityHealth = calculateComplexityHealth(summary, thresholds)
        val cohesionHealth = calculateCohesionHealth(summary, thresholds)
        val designHealth = calculateDesignQualityHealth(summary, averageDistance(result), thresholds)
        val overallHealth = (
            couplingHealth + complexityHealth + cohesionHealth + designHealth
            ) / HEALTH_COMPONENTS_COUNT

        // Count violations
        val cyclesCount = summary.cycles
        fun violation(id: String, value: Double) = !thresholds.evaluate(id, value).acceptable
        val unstablePackages = result.packageValues.values.count {
            violation("instabilityPkg", it[MetricMetadata.INSTABILITY_PKG])
        }
        val highlyCoupledPackages = result.packages.count {
            violation("avgCboPkg", result.valuesOf(it)[MetricMetadata.AVG_CBO_PKG])
        }
        val godClasses = allClasses.count {
            violation(
                "weightedMethodsPerClass",
                result.valuesOf(it).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS).toDouble()
            )
        }
        val highComplexityClasses = godClasses // Same threshold; reported, but not added to the totals
        val lowCohesionClasses = allClasses.count {
            violation("lcom4", result.valuesOf(it).int(MetricMetadata.LCOM4).toDouble())
        }
        val complexMethods = allMethods.count { violation("cyclomaticComplexity", it.cyclomaticComplexity.toDouble()) }

        // Each finding counts once: packages in cycles are part of the cycles, and high-complexity
        // classes are the god classes (same threshold)
        val structuralViolations = cyclesCount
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
            thresholdHMax = thresholds.colorLimit("relationalCohesion", 1)
        )
    }

    /** Coupling health (0-100): the points of the average instability, the average CBO and the cycles. */
    private fun calculateCouplingHealth(summary: JarSummary, thresholds: ThresholdConfig): Int =
        points(thresholds, "jarAvgInstability", summary.avgInstability) +
            points(thresholds, "jarAvgCbo", summary.avgCBO) +
            points(thresholds, "jarCycles", summary.cycles.toDouble())

    /** Complexity health (0-100): the points of the average WMC, the average method CC and the biggest class. */
    private fun calculateComplexityHealth(summary: JarSummary, thresholds: ThresholdConfig): Int =
        points(thresholds, "jarAvgWmc", summary.avgWMC) +
            points(thresholds, "jarAvgMethodCc", summary.avgMethodCC) +
            points(thresholds, "jarMaxWmc", summary.maxWMC.toDouble())

    /** Cohesion health (0-100): the points of the average LCOM4 and the average package cohesion. */
    private fun calculateCohesionHealth(summary: JarSummary, thresholds: ThresholdConfig): Int =
        points(thresholds, "jarAvgLcom4", summary.avgLCOM4) +
            points(thresholds, "jarAvgPackageCohesion", summary.avgPackageCohesion)

    /** Design quality health (0-100): the points of the package tangle and the average distance. */
    private fun calculateDesignQualityHealth(
        summary: JarSummary,
        averageDistance: Double,
        thresholds: ThresholdConfig
    ): Int = points(thresholds, "jarPackageTanglePercent", summary.packageTanglePercent) +
        points(thresholds, "jarAvgDistance", averageDistance)

    private fun points(thresholds: ThresholdConfig, id: String, value: Double): Int =
        checkNotNull(thresholds.evaluate(id, value).healthPoints) { "No health points for $id" }

    /** Average distance from the main sequence over packages with coupling (NaN if none). */
    private fun averageDistance(result: AnalysisResult.Success): Double =
        result.jarValues[MetricMetadata.JAR_AVG_DISTANCE]
}
