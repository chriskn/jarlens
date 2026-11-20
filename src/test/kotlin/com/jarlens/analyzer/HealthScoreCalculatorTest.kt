package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.JarSummary
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aJarSummary
import com.jarlens.testdata.aMethod
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageLevelMetrics
import com.jarlens.testdata.anAnalysisResult
import com.jarlens.testdata.withPackageMetrics
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

@Suppress("LargeClass") // One test per threshold band of every score
class HealthScoreCalculatorTest : FunSpec({

    // Helper to create JarSummary with specific coupling/stability metrics
    fun createJarSummary(
        avgInstability: Double = 0.5,
        avgCBO: Double = 5.0,
        cycles: Int = 0
    ): JarSummary = aJarSummary(
        jarName = "test.jar",
        analysisDate = LocalDateTime.now(),
        packages = 1,
        classes = 1,
        abstractClasses = 0,
        interfaces = 0,
        enums = 0,
        methods = 1,
        publicMethods = 1,
        protectedMethods = 0,
        packagePrivateMethods = 0,
        privateMethods = 0,
        totalInstructions = 100L,
        avgInstructionsPerClass = 100.0,
        maxInstructionsPerClass = 100L,
        cycles = cycles,
        packagesInCycles = 0,
        packageTanglePercent = 0.0,
        avgCa = 1.0,
        maxCa = 1,
        avgCe = 1.0,
        maxCe = 1,
        avgInstability = avgInstability,
        minInstability = 0.0,
        maxInstability = 1.0,
        avgCBO = avgCBO,
        maxCBO = 10,
        avgWMC = 20.0,
        maxWMC = 30,
        avgMethodCC = 3.0,
        maxMethodCC = 10,
        avgLCOM4 = 1.5,
        maxLCOM4 = 3,
        avgPackageCohesion = 2.5,
        publicClassesPercent = 50.0
    )

    // Helper to create JarSummary with specific complexity metrics
    fun createJarSummaryWithComplexity(
        avgWMC: Double = 20.0,
        avgMethodCC: Double = 3.0,
        maxWMC: Int = 30
    ): JarSummary = aJarSummary(
        jarName = "test.jar",
        analysisDate = LocalDateTime.now(),
        packages = 1,
        classes = 1,
        abstractClasses = 0,
        interfaces = 0,
        enums = 0,
        methods = 1,
        publicMethods = 1,
        protectedMethods = 0,
        packagePrivateMethods = 0,
        privateMethods = 0,
        totalInstructions = 100L,
        avgInstructionsPerClass = 100.0,
        maxInstructionsPerClass = 100L,
        cycles = 0,
        packagesInCycles = 0,
        packageTanglePercent = 0.0,
        avgCa = 1.0,
        maxCa = 1,
        avgCe = 1.0,
        maxCe = 1,
        avgInstability = 0.5,
        minInstability = 0.0,
        maxInstability = 1.0,
        avgCBO = 5.0,
        maxCBO = 10,
        avgWMC = avgWMC,
        maxWMC = maxWMC,
        avgMethodCC = avgMethodCC,
        maxMethodCC = 10,
        avgLCOM4 = 1.5,
        maxLCOM4 = 3,
        avgPackageCohesion = 2.5,
        publicClassesPercent = 50.0
    )

    // Helper to create JarSummary with specific cohesion metrics
    fun createJarSummaryWithCohesion(
        avgLCOM4: Double = 1.5,
        avgPackageCohesion: Double = 2.5
    ): JarSummary = aJarSummary(
        jarName = "test.jar",
        analysisDate = LocalDateTime.now(),
        packages = 1,
        classes = 1,
        abstractClasses = 0,
        interfaces = 0,
        enums = 0,
        methods = 1,
        publicMethods = 1,
        protectedMethods = 0,
        packagePrivateMethods = 0,
        privateMethods = 0,
        totalInstructions = 100L,
        avgInstructionsPerClass = 100.0,
        maxInstructionsPerClass = 100L,
        cycles = 0,
        packagesInCycles = 0,
        packageTanglePercent = 0.0,
        avgCa = 1.0,
        maxCa = 1,
        avgCe = 1.0,
        maxCe = 1,
        avgInstability = 0.5,
        minInstability = 0.0,
        maxInstability = 1.0,
        avgCBO = 5.0,
        maxCBO = 10,
        avgWMC = 20.0,
        maxWMC = 30,
        avgMethodCC = 3.0,
        maxMethodCC = 10,
        avgLCOM4 = avgLCOM4,
        maxLCOM4 = 3,
        avgPackageCohesion = avgPackageCohesion,
        publicClassesPercent = 50.0
    )

    // Helper to create JarSummary with specific design quality metrics
    fun createJarSummaryWithDesign(
        packageTanglePercent: Double = 0.0
    ): JarSummary = aJarSummary(
        jarName = "test.jar",
        analysisDate = LocalDateTime.now(),
        packages = 1,
        classes = 1,
        abstractClasses = 0,
        interfaces = 0,
        enums = 0,
        methods = 1,
        publicMethods = 1,
        protectedMethods = 0,
        packagePrivateMethods = 0,
        privateMethods = 0,
        totalInstructions = 100L,
        avgInstructionsPerClass = 100.0,
        maxInstructionsPerClass = 100L,
        cycles = 0,
        packagesInCycles = 0,
        packageTanglePercent = packageTanglePercent,
        avgCa = 1.0,
        maxCa = 1,
        avgCe = 1.0,
        maxCe = 1,
        avgInstability = 0.5,
        minInstability = 0.0,
        maxInstability = 1.0,
        avgCBO = 5.0,
        maxCBO = 10,
        avgWMC = 20.0,
        maxWMC = 30,
        avgMethodCC = 3.0,
        maxMethodCC = 10,
        avgLCOM4 = 1.5,
        maxLCOM4 = 3,
        avgPackageCohesion = 2.5,
        publicClassesPercent = 50.0
    )

    // Helper to create JarSummary with all metrics (for overall health tests)
    @Suppress("LongParameterList")
    fun createCompleteJarSummary(
        avgInstability: Double,
        avgCBO: Double,
        cycles: Int,
        avgWMC: Double,
        avgMethodCC: Double,
        maxWMC: Int,
        avgLCOM4: Double,
        avgPackageCohesion: Double,
        packageTanglePercent: Double
    ): JarSummary = aJarSummary(
        jarName = "test.jar",
        analysisDate = LocalDateTime.now(),
        packages = 1,
        classes = 1,
        abstractClasses = 0,
        interfaces = 0,
        enums = 0,
        methods = 1,
        publicMethods = 1,
        protectedMethods = 0,
        packagePrivateMethods = 0,
        privateMethods = 0,
        totalInstructions = 100L,
        avgInstructionsPerClass = 100.0,
        maxInstructionsPerClass = 100L,
        cycles = cycles,
        packagesInCycles = 0,
        packageTanglePercent = packageTanglePercent,
        avgCa = 1.0,
        maxCa = 1,
        avgCe = 1.0,
        maxCe = 1,
        avgInstability = avgInstability,
        minInstability = avgInstability,
        maxInstability = avgInstability,
        avgCBO = avgCBO,
        maxCBO = avgCBO.toInt(),
        avgWMC = avgWMC,
        maxWMC = maxWMC,
        avgMethodCC = avgMethodCC,
        maxMethodCC = avgMethodCC.toInt(),
        avgLCOM4 = avgLCOM4,
        maxLCOM4 = avgLCOM4.toInt(),
        avgPackageCohesion = avgPackageCohesion,
        publicClassesPercent = 100.0
    )

    fun createSimpleAnalysisResult(): AnalysisResult.Success = anAnalysisResult(
        packages = listOf(aPackage("com.example", emptyList())),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageDependencies = emptyList(),
        packageMetrics = emptyMap()
    )

    context("Coupling health score") {
        test("NaN instability returns 50 points") {
            val summary = createJarSummary(avgInstability = Double.NaN)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability score should be 50 (for NaN)
            health.couplingHealth shouldBeGreaterThanOrEqual 50
        }

        test("avgInstability < 0.3 returns 50 points") {
            val summary = createJarSummary(avgInstability = 0.2)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Best instability score (50) + avgCBO 5.0 in [5,10) (25) + no cycles (20) = 95
            health.couplingHealth shouldBe 95
        }

        test("avgInstability [0.3, 0.5) returns 45 points") {
            val summary = createJarSummary(avgInstability = 0.4, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability 45 + CBO 30 + cycles 20 = 95
            health.couplingHealth shouldBe 95
        }

        test("avgInstability [0.5, 0.7) returns 40 points") {
            val summary = createJarSummary(avgInstability = 0.6, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability 40 + CBO 30 + cycles 20 = 90
            health.couplingHealth shouldBe 90
        }

        test("avgInstability [0.7, 0.8) returns 30 points") {
            val summary = createJarSummary(avgInstability = 0.75, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability 30 + CBO 30 + cycles 20 = 80
            health.couplingHealth shouldBe 80
        }

        test("avgInstability [0.8, 0.9) returns 20 points") {
            val summary = createJarSummary(avgInstability = 0.85, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability 20 + CBO 30 + cycles 20 = 70
            health.couplingHealth shouldBe 70
        }

        test("avgInstability >= 0.9 returns 10 points") {
            val summary = createJarSummary(avgInstability = 0.95, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Instability 10 + CBO 30 + cycles 20 = 60
            health.couplingHealth shouldBe 60
        }

        test("avgCBO < 5 returns 30 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 4.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 100 // 50 + 30 + 20
        }

        test("avgCBO [5, 10) returns 25 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 7.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 95 // 50 + 25 + 20
        }

        test("avgCBO [10, 15) returns 15 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 12.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 85 // 50 + 15 + 20
        }

        test("avgCBO >= 15 returns 5 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 20.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 75 // 50 + 5 + 20
        }

        test("0 cycles returns 20 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 0.0, cycles = 0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 100 // 50 + 30 + 20
        }

        test("1-2 cycles returns 10 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 0.0, cycles = 2)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 90 // 50 + 30 + 10
        }

        test("3+ cycles returns 0 points") {
            val summary = createJarSummary(avgInstability = 0.2, avgCBO = 0.0, cycles = 5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.couplingHealth shouldBe 80 // 50 + 30 + 0
        }
    }

    context("Complexity health score") {
        test("avgWMC < 15 returns 40 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 2.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 100 // 40 + 40 + 20
        }

        test("avgWMC [15, 30) returns 30 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 20.0, avgMethodCC = 2.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 90 // 30 + 40 + 20
        }

        test("avgWMC [30, 50) returns 20 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 40.0, avgMethodCC = 2.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 80 // 20 + 40 + 20
        }

        test("avgWMC >= 50 returns 10 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 60.0, avgMethodCC = 2.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 70 // 10 + 40 + 20
        }

        test("avgMethodCC < 3 returns 40 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 2.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 100 // 40 + 40 + 20
        }

        test("avgMethodCC [3, 5) returns 35 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 4.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 95 // 40 + 35 + 20
        }

        test("avgMethodCC [5, 10) returns 25 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 7.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 85 // 40 + 25 + 20
        }

        test("avgMethodCC >= 10 returns 10 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 12.0, maxWMC = 30)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 70 // 40 + 10 + 20
        }

        test("maxWMC < 50 returns 20 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 2.0, maxWMC = 40)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 100 // 40 + 40 + 20
        }

        test("maxWMC [50, 100) returns 10 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 2.0, maxWMC = 75)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 90 // 40 + 40 + 10
        }

        test("maxWMC >= 100 returns 0 points") {
            val summary = createJarSummaryWithComplexity(avgWMC = 10.0, avgMethodCC = 2.0, maxWMC = 150)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityHealth shouldBe 80 // 40 + 40 + 0
        }
    }

    context("Cohesion health score") {
        test("avgLCOM4 < 2 returns 60 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 1.5, avgPackageCohesion = 2.5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 100 // 60 + 40
        }

        test("avgLCOM4 [2, 5) returns 40 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 3.0, avgPackageCohesion = 2.5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 80 // 40 + 40
        }

        test("avgLCOM4 [5, 10) returns 20 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 7.0, avgPackageCohesion = 2.5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 60 // 20 + 40
        }

        test("avgLCOM4 >= 10 returns 10 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 15.0, avgPackageCohesion = 2.5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 50 // 10 + 40
        }

        test("avgPackageCohesion in [1.5, 4.0] returns 40 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 1.0, avgPackageCohesion = 2.5)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 100 // 60 + 40
        }

        test("avgPackageCohesion < 1.0 returns 10 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 1.0, avgPackageCohesion = 0.8)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // LCOM4 < 2 (60) + cohesion < 1.0 (10) = 70
            health.cohesionHealth shouldBe 70
        }

        test("avgPackageCohesion [1.0, 1.5) returns 25 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 1.0, avgPackageCohesion = 1.2)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 85 // 60 + 25
        }

        test("avgPackageCohesion > 4.0 returns 20 points") {
            val summary = createJarSummaryWithCohesion(avgLCOM4 = 1.0, avgPackageCohesion = 5.0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.cohesionHealth shouldBe 80 // 60 + 20
        }
    }

    context("Design quality health score") {
        test("0% package tangle returns 40 points") {
            val summary = createJarSummaryWithDesign(packageTanglePercent = 0.0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.designQualityHealth shouldBe 70 // tangle 40 + distance 30 (no package coupling data)
        }

        test("< 10% package tangle returns 30 points") {
            val summary = createJarSummaryWithDesign(packageTanglePercent = 5.0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.designQualityHealth shouldBe 60 // tangle 30 + distance 30 (no package coupling data)
        }

        test("[10%, 20%) package tangle returns 15 points") {
            val summary = createJarSummaryWithDesign(packageTanglePercent = 15.0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.designQualityHealth shouldBe 45 // tangle 15 + distance 30 (no package coupling data)
        }

        test(">= 20% package tangle returns 0 points") {
            val summary = createJarSummaryWithDesign(packageTanglePercent = 25.0)
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.designQualityHealth shouldBe 30 // tangle 0 + distance 30 (no package coupling data)
        }
    }

    context("Overall health calculation") {
        test("perfect metrics returns high overall health") {
            val summary = createCompleteJarSummary(
                avgInstability = 0.2,
                avgCBO = 3.0,
                cycles = 0,
                avgWMC = 10.0,
                avgMethodCC = 2.0,
                maxWMC = 30,
                avgLCOM4 = 1.0,
                avgPackageCohesion = 2.5,
                packageTanglePercent = 0.0
            )
            // Packages on the main sequence (D = 0)
            val result = createSimpleAnalysisResult().withPackageMetrics(
                mapOf(
                    "com.example" to aPackageLevelMetrics(
                        afferentCoupling = 1,
                        efferentCoupling = 1,
                        instability = 0.5,
                        internalDependencies = 0,
                        relationalCohesion = 2.5,
                        abstractness = 0.5,
                        distance = 0.0
                    )
                )
            )

            val health = HealthScoreCalculator.calculate(summary, result)

            // Coupling: 100, Complexity: 100, Cohesion: 100, Design: 100
            health.overallHealth shouldBe 100
        }

        test("poor metrics returns low overall health") {
            val summary = createCompleteJarSummary(
                avgInstability = 0.95,
                avgCBO = 20.0,
                cycles = 10,
                avgWMC = 60.0,
                avgMethodCC = 12.0,
                maxWMC = 150,
                avgLCOM4 = 15.0,
                avgPackageCohesion = 0.5,
                packageTanglePercent = 30.0
            )
            val result = createSimpleAnalysisResult()

            val health = HealthScoreCalculator.calculate(summary, result)

            // Overall should be average of 4 components
            health.overallHealth shouldBeLessThanOrEqual 50
        }
    }

    context("Violation counting") {
        test("counts unstable packages correctly") {
            val pkg = aPackage("com.example", emptyList())
            val metrics = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 9,
                instability = 0.9, // > 0.8
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageDependencies = emptyList(),
                packageMetrics = mapOf("com.example" to metrics)
            )
            val summary = createJarSummary()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.unstablePackages shouldBe 1
        }

        test("counts god classes correctly") {
            val methods = (1..6).map { i ->
                aMethod("method$i", "()V", cyclomaticComplexity = 10)
            }
            val godClass = aClass(
                name = "com.example.GodClass",
                methods = methods, // WMC = 60 > 50
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = aPackage("com.example", listOf(godClass))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageDependencies = emptyList(),
                packageMetrics = emptyMap()
            )
            val summary = createJarSummary()

            val health = HealthScoreCalculator.calculate(summary, result)

            health.godClasses shouldBe 1
            health.highComplexityClasses shouldBe 1
        }
    }

    context("violation totals (B17)") {
        test("each finding is counted once") {
            // One god class (WMC 60) whose six methods have CC 11 (> 10): 1 god class + 6 complex methods
            val methods = (1..6).map { i -> aMethod("method$i", "()V", cyclomaticComplexity = 11) }
            val godClass = aClass("com.example.GodClass", methods, emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(godClass))),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageDependencies = emptyList(),
                packageMetrics = emptyMap()
            )
            // Two package cycles that involve three packages
            val summary = createJarSummary(cycles = 2).copy(packagesInCycles = 3)

            val health = HealthScoreCalculator.calculate(summary, result)

            health.complexityViolations shouldBe 7
            health.structuralViolations shouldBe 2
            health.totalViolations shouldBe
                health.structuralViolations + health.couplingViolations +
                health.complexityViolations + health.cohesionViolations
        }
    }

    context("health score uses real data (B16)") {
        fun resultWithDistance(distance: Double) = anAnalysisResult(
            packages = emptyList(),
            cycles = emptyList(),
            classCycles = emptyList(),
            packageDependencies = emptyList(),
            packageMetrics = mapOf(
                "com.example" to aPackageLevelMetrics(
                    afferentCoupling = 1,
                    efferentCoupling = 1,
                    instability = 0.5,
                    internalDependencies = 0,
                    relationalCohesion = 1.0,
                    abstractness = 0.0,
                    distance = distance
                )
            )
        )

        test("design quality depends on the distance from the main sequence") {
            val summary = createJarSummary().copy(packageTanglePercent = 0.0)

            HealthScoreCalculator.calculate(summary, resultWithDistance(0.1)).designQualityHealth shouldBe 100
            HealthScoreCalculator.calculate(summary, resultWithDistance(0.7)).designQualityHealth shouldBe 50
        }

        test("relational cohesion below 1.0 scores lower than between 1.0 and 1.5") {
            val summary = createJarSummary().copy(avgLCOM4 = 1.0, avgPackageCohesion = 0.8)

            HealthScoreCalculator.calculate(summary, resultWithDistance(0.1)).cohesionHealth shouldBe 70
        }
    }

    test("the pending scores carry the JAR and date of the summary and nothing else") {
        val summary = createJarSummary()

        val pending = HealthScoreCalculator.pending(summary)

        pending.jarName shouldBe summary.jarName
        pending.analysisDate shouldBe summary.analysisDate
        pending.overallHealth shouldBe 0
        pending.totalViolations shouldBe 0
        pending.thresholdI shouldBe 0.0
    }

    test("a config without health points for a JAR metric is refused") {
        val result = anAnalysisResult().copy(thresholds = ThresholdConfig(emptyMap()))

        val failure = shouldThrow<IllegalStateException> {
            HealthScoreCalculator.calculate(createJarSummary(), result)
        }

        failure.message shouldBe "No health points for jarAvgInstability"
    }
})
