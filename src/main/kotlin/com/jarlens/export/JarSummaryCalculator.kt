package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.JarSummary
import com.jarlens.model.Visibility
import java.time.LocalDateTime

/**
 * Calculates JAR-level aggregated metrics from analysis results.
 */
object JarSummaryCalculator {
    private const val PERCENT_MULTIPLIER = 100

    /**
     * Calculate JAR-level summary metrics from successful analysis result.
     * @param result The successful analysis result
     * @param jarName Name of the JAR file being analyzed
     * @return JarSummary containing 35 columns of aggregated metrics
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun calculate(result: AnalysisResult.Success, jarName: String): JarSummary {
        val allClasses = result.packages.flatMap { it.classes }
        val allMethods = allClasses.flatMap { it.methods }

        return JarSummary(
            jarName = jarName,
            analysisDate = LocalDateTime.now(),

            // Size metrics
            packages = result.packages.size,
            classes = allClasses.size,
            abstractClasses = allClasses.count { it.isAbstract },
            interfaces = allClasses.count { it.isInterface },
            enums = allClasses.count { it.isEnum },
            methods = allMethods.size,
            publicMethods = allMethods.count { it.visibility == Visibility.PUBLIC },
            protectedMethods = allMethods.count { it.visibility == Visibility.PROTECTED },
            packagePrivateMethods = allMethods.count { it.visibility == Visibility.PACKAGE_PRIVATE },
            privateMethods = allMethods.count { it.visibility == Visibility.PRIVATE },
            totalInstructions = allClasses.sumOf { it.totalInstructionCount.toLong() },
            avgInstructionsPerClass = if (allClasses.isEmpty()) {
                0.0
            } else {
                allClasses.map { it.totalInstructionCount }.average()
            },
            maxInstructionsPerClass = allClasses.maxOfOrNull {
                it.totalInstructionCount.toLong()
            } ?: 0L,

            // Structural metrics
            cycles = result.cycles.size,
            packagesInCycles = calculatePackagesInCycles(result.cycles),
            packageTanglePercent = calculateTanglePercent(result.packages.size, result.cycles),

            // Coupling metrics
            avgCa = if (result.packageMetrics.isEmpty()) {
                0.0
            } else {
                result.packageMetrics.values.map {
                    it.afferentCoupling
                }.average()
            },
            maxCa = result.packageMetrics.values.maxOfOrNull { it.afferentCoupling } ?: 0,
            avgCe = if (result.packageMetrics.isEmpty()) {
                0.0
            } else {
                result.packageMetrics.values.map {
                    it.efferentCoupling
                }.average()
            },
            maxCe = result.packageMetrics.values.maxOfOrNull { it.efferentCoupling } ?: 0,
            avgInstability = if (result.packageMetrics.isEmpty()) {
                0.0
            } else {
                result.packageMetrics.values.map {
                    it.instability
                }.filter { !it.isNaN() }.average()
            },
            minInstability = result.packageMetrics.values.map { it.instability }
                .filter { !it.isNaN() }.minOrNull() ?: 0.0,
            maxInstability = result.packageMetrics.values.map { it.instability }
                .filter { !it.isNaN() }.maxOrNull() ?: 0.0,
            avgCBO = if (allClasses.isEmpty()) 0.0 else allClasses.map { it.couplingBetweenObjects }.average(),
            maxCBO = allClasses.maxOfOrNull { it.couplingBetweenObjects } ?: 0,

            // Complexity metrics
            avgWMC = if (allClasses.isEmpty()) 0.0 else allClasses.map { it.weightedMethodsPerClass }.average(),
            maxWMC = allClasses.maxOfOrNull { it.weightedMethodsPerClass } ?: 0,
            avgMethodCC = if (allMethods.isEmpty()) 0.0 else allMethods.map { it.cyclomaticComplexity }.average(),
            maxMethodCC = allMethods.maxOfOrNull { it.cyclomaticComplexity } ?: 0,

            // Cohesion metrics
            avgLCOM4 = if (allClasses.isEmpty()) 0.0 else allClasses.map { it.lackOfCohesionOfMethods4 }.average(),
            maxLCOM4 = allClasses.maxOfOrNull { it.lackOfCohesionOfMethods4 } ?: 0,
            avgPackageCohesion = if (result.packageMetrics.isEmpty()) {
                0.0
            } else {
                result.packageMetrics.values.map {
                    it.relationalCohesion
                }.average()
            },

            // Visibility metrics
            publicClassesPercent = if (allClasses.isEmpty()) {
                0.0
            } else {
                val publicCount = allClasses.count { it.visibility == Visibility.PUBLIC }
                (publicCount.toDouble() / allClasses.size) * PERCENT_MULTIPLIER
            }
        )
    }

    private fun calculatePackagesInCycles(cycles: List<List<String>>): Int {
        return cycles.flatten().toSet().size
    }

    private fun calculateTanglePercent(totalPackages: Int, cycles: List<List<String>>): Double {
        if (totalPackages == 0) return 0.0
        val packagesInCycles = calculatePackagesInCycles(cycles)
        return (packagesInCycles.toDouble() / totalPackages) * PERCENT_MULTIPLIER
    }
}
