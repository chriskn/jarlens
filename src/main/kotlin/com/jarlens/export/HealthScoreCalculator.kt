package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.HealthScores
import com.jarlens.model.JarSummary

/**
 * Calculates architecture health scores and violation counts.
 * Health scores range from 0 (worst) to 100 (best).
 */
@Suppress("MagicNumber")
object HealthScoreCalculator {
    private const val HEALTH_COMPONENTS_COUNT = 4

    /**
     * Calculate health scores and violations from JAR summary and analysis result.
     * @param summary JAR-level aggregated metrics
     * @param result Full analysis result for detailed violation counting
     * @return HealthScores containing health scores (0-100) and violation counts
     */
    fun calculate(summary: JarSummary, result: AnalysisResult.Success): HealthScores {
        val allClasses = result.packages.flatMap { it.classes }
        val allMethods = allClasses.flatMap { it.methods }

        // Calculate health scores (0-100)
        val couplingHealth = calculateCouplingHealth(summary)
        val complexityHealth = calculateComplexityHealth(summary)
        val cohesionHealth = calculateCohesionHealth(summary)
        val designHealth = calculateDesignQualityHealth(summary, averageDistance(result))
        val overallHealth = (
            couplingHealth + complexityHealth + cohesionHealth + designHealth
            ) / HEALTH_COMPONENTS_COUNT

        // Count violations
        val cyclesCount = summary.cycles
        val unstablePackages = result.packageMetrics.values.count { it.instability > 0.8 }
        val highlyCoupledPackages = result.packages.count { pkg ->
            pkg.classes.isNotEmpty() && pkg.classes.map { it.couplingBetweenObjects }.average() > 10
        }
        val godClasses = allClasses.count { it.weightedMethodsPerClass > 50 }
        val highComplexityClasses = godClasses // Same threshold; reported, but not added to the totals
        val lowCohesionClasses = allClasses.count { it.lackOfCohesionOfMethods4 > 2 }
        val complexMethods = allMethods.count { it.cyclomaticComplexity > 10 }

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
            complexMethods = complexMethods
        )
    }

    /**
     * Calculate coupling health score (0-100).
     * Based on instability, CBO, and cycles.
     */
    @Suppress("CyclomaticComplexMethod", "ComplexMethod")
    private fun calculateCouplingHealth(summary: JarSummary): Int {
        val instabilityScore = when {
            summary.avgInstability.isNaN() -> 50
            summary.avgInstability < 0.3 -> 50
            summary.avgInstability < 0.5 -> 45
            summary.avgInstability < 0.7 -> 40
            summary.avgInstability < 0.8 -> 30
            summary.avgInstability < 0.9 -> 20
            else -> 10
        }

        val cboScore = when {
            summary.avgCBO < 5 -> 30
            summary.avgCBO < 10 -> 25
            summary.avgCBO < 15 -> 15
            else -> 5
        }

        val cycleScore = when {
            summary.cycles == 0 -> 20
            summary.cycles < 3 -> 10
            else -> 0
        }

        return instabilityScore + cboScore + cycleScore
    }

    /**
     * Calculate complexity health score (0-100).
     * Based on WMC, cyclomatic complexity, and god classes.
     */
    private fun calculateComplexityHealth(summary: JarSummary): Int {
        val wmcScore = when {
            summary.avgWMC < 15 -> 40
            summary.avgWMC < 30 -> 30
            summary.avgWMC < 50 -> 20
            else -> 10
        }

        val ccScore = when {
            summary.avgMethodCC < 3 -> 40
            summary.avgMethodCC < 5 -> 35
            summary.avgMethodCC < 10 -> 25
            else -> 10
        }

        val godClassScore = when {
            summary.maxWMC < 50 -> 20
            summary.maxWMC < 100 -> 10
            else -> 0
        }

        return wmcScore + ccScore + godClassScore
    }

    /**
     * Calculate cohesion health score (0-100).
     * Based on LCOM4 and package relational cohesion.
     */
    private fun calculateCohesionHealth(summary: JarSummary): Int {
        val lcom4Score = when {
            summary.avgLCOM4 < 2 -> 60
            summary.avgLCOM4 < 5 -> 40
            summary.avgLCOM4 < 10 -> 20
            else -> 10
        }

        val hScore = when {
            summary.avgPackageCohesion in 1.5..4.0 -> 40
            summary.avgPackageCohesion < 1.0 -> 10
            summary.avgPackageCohesion < 1.5 -> 25
            else -> 20
        }

        return lcom4Score + hScore
    }

    /**
     * Calculate design quality health score (0-100):
     * package tangle (0-40) + average distance from the main sequence D = |A + I - 1| (0-60).
     */
    private fun calculateDesignQualityHealth(summary: JarSummary, averageDistance: Double): Int {
        val tangleScore = when {
            summary.packageTanglePercent == 0.0 -> 40
            summary.packageTanglePercent < 10.0 -> 30
            summary.packageTanglePercent < 20.0 -> 15
            else -> 0
        }

        val distanceScore = when {
            averageDistance.isNaN() -> 30 // No package coupling: no evidence either way
            averageDistance < 0.2 -> 60
            averageDistance < 0.4 -> 40
            averageDistance < 0.6 -> 20
            else -> 10
        }

        return tangleScore + distanceScore
    }

    /** Average distance from the main sequence over packages with coupling (NaN if none). */
    private fun averageDistance(result: AnalysisResult.Success): Double {
        val distances = result.packageMetrics.values.map { it.distance }.filter { !it.isNaN() }
        return if (distances.isEmpty()) Double.NaN else distances.average()
    }
}
