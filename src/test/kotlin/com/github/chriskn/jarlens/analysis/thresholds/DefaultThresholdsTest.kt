package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.judgment.HealthScoreCalculator
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.model.thresholds.ThresholdColor
import com.github.chriskn.jarlens.model.thresholds.ThresholdSeverity
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

/**
 * The default config reproduces the judgments of 0.7.1 (18-05 step 2): every rule below is restated from the code
 * that makes the judgment today, and compared over a grid of values with their boundaries. The code goes in steps 3
 * and 4, and these tests then pin the config instead.
 */
class DefaultThresholdsTest : FunSpec({

    val config = ThresholdLoader.defaults()
    val grid = (-10..2000).map { it / 10.0 } + listOf(0.19, 0.2, 0.29, 0.3, 0.49, 0.5, 0.69, 0.7, 0.71, 0.79, 0.8, 0.81)

    fun color(id: String, value: Double) = config.evaluate(id, value).color

    // The color bands MetricMetadata held until 18-05 step 4, with CBO and LCOM4 aligned with their violation limits
    // in step 6 (red from above 10 and above 2): id to (high, medium, inverted: higher is better)
    val bands = mapOf(
        "parameterCount" to Triple(5.0, 3.0, false),
        "cyclomaticComplexity" to Triple(15.0, 10.0, false),
        "maxMethodParameterCount" to Triple(5.0, 3.0, false),
        "weightedMethodsPerClass" to Triple(100.0, 50.0, false),
        "avgMethodComplexity" to Triple(10.0, 5.0, false),
        "maxMethodComplexity" to Triple(10.0, 5.0, false),
        "couplingBetweenObjects" to Triple(10.0, 4.0, false),
        "responseForClass" to Triple(100.0, 20.0, false),
        "lcom4" to Triple(2.0, 1.0, false),
        "tightClassCohesion" to Triple(0.2, 0.5, true),
        "avgClassWmc" to Triple(50.0, 20.0, false),
        "maxClassWmc" to Triple(50.0, 20.0, false),
        "avgLcom4" to Triple(3.0, 1.0, false),
        "maxMethodCcPkg" to Triple(10.0, 5.0, false)
    )

    context("colors of the metrics with a high and a medium band") {
        bands.forEach { (id, band) ->
            test(id) {
                val (high, medium, inverted) = band
                (grid + Double.NaN).forEach { value ->
                    val expected = when {
                        value.isNaN() -> ThresholdColor.NONE
                        inverted -> when {
                            value < high -> ThresholdColor.HIGH
                            value < medium -> ThresholdColor.MEDIUM
                            else -> ThresholdColor.LOW
                        }
                        else -> when {
                            value > high -> ThresholdColor.HIGH
                            value > medium -> ThresholdColor.MEDIUM
                            else -> ThresholdColor.LOW
                        }
                    }
                    color(id, value) shouldBe expected
                }
            }
        }
    }

    context("colors the JavaScript of the HTML reports decides") {
        test("instability colors: green below 0.3, yellow below 0.8, red from 0.8 (aligned in step 6)") {
            grid.forEach { v ->
                color("instabilityNode", v) shouldBe when {
                    v < 0.3 -> ThresholdColor.LOW
                    v < 0.8 -> ThresholdColor.MEDIUM
                    else -> ThresholdColor.HIGH
                }
            }
        }

        test("DSM layer quality: low above 0.8, medium above 0.6; modularity above 0.7 and 0.5") {
            grid.forEach { v ->
                color("jarLayerQuality", v) shouldBe when {
                    v > 0.8 -> ThresholdColor.LOW
                    v > 0.6 -> ThresholdColor.MEDIUM
                    else -> ThresholdColor.HIGH
                }
                color("jarModularity", v) shouldBe when {
                    v > 0.7 -> ThresholdColor.LOW
                    v > 0.5 -> ThresholdColor.MEDIUM
                    else -> ThresholdColor.HIGH
                }
            }
        }
    }

    context("colors the HTML report decides itself") {
        test("instability: red above 0.8 (aligned in step 6); abstractness above 0.7; green below 0.3; N/A has none") {
            mapOf("instabilityPkg" to 0.8, "instabilityClass" to 0.8, "abstractness" to 0.7).forEach { (id, red) ->
                (grid + Double.NaN).forEach { v ->
                    color(id, v) shouldBe when {
                        v.isNaN() -> ThresholdColor.NONE
                        v > red -> ThresholdColor.HIGH
                        v < 0.3 -> ThresholdColor.LOW
                        else -> ThresholdColor.MEDIUM
                    }
                }
            }
        }

        test("coupling Ca + Ce: red from 20, green up to 5") {
            listOf("totalCouplingPkg", "totalCouplingClass").forEach { id ->
                (0..40).forEach { c ->
                    color(id, c.toDouble()) shouldBe when {
                        c >= 20 -> ThresholdColor.HIGH
                        c <= 5 -> ThresholdColor.LOW
                        else -> ThresholdColor.MEDIUM
                    }
                }
            }
        }

        test("relational cohesion: low below 1.5, high above 4.0") {
            grid.forEach { v ->
                color("relationalCohesion", v) shouldBe when {
                    v < 1.5 -> ThresholdColor.LOW
                    v > 4.0 -> ThresholdColor.HIGH
                    else -> ThresholdColor.MEDIUM
                }
            }
        }

        test("distance: red from 0.3, N/A has none") {
            (grid + Double.NaN).forEach { v ->
                color("distance", v) shouldBe when {
                    v.isNaN() -> ThresholdColor.NONE
                    v >= 0.3 -> ThresholdColor.HIGH
                    else -> ThresholdColor.LOW
                }
            }
        }

        test("depth of inheritance: sweet spot 2 to 5") {
            (0..12).forEach { d ->
                color("depthOfInheritance", d.toDouble()) shouldBe when {
                    d == 0 -> ThresholdColor.LOW
                    d in 2..5 -> ThresholdColor.MEDIUM
                    d > 5 -> ThresholdColor.HIGH
                    else -> ThresholdColor.LOW
                }
            }
        }
    }

    context("violations: the limit and the fixed severity of 0.7.1") {
        // The violation limits of 0.7.1 (the ViolationThresholds defaults, which went with the detector's literals)
        val limits = object {
            val wmc = 100
            val cc = 15
            val instability = 0.8
            val cbo = 10
            val lcom4 = 2
        }

        // Severity bands of 0.12.0: id to (limit, from HIGH, from MEDIUM); CBO and LCOM4 are informational (always LOW)
        fun severityOf(value: Double, high: Double?, medium: Double?) = when {
            high != null && value >= high -> ThresholdSeverity.HIGH
            medium != null && value >= medium -> ThresholdSeverity.MEDIUM
            else -> ThresholdSeverity.LOW
        }

        mapOf(
            "weightedMethodsPerClass" to Triple(limits.wmc, 300.0, 150.0),
            "cyclomaticComplexity" to Triple(limits.cc, 30.0, 20.0),
            "couplingBetweenObjects" to Triple(limits.cbo, null, null),
            "lcom4" to Triple(limits.lcom4, null, null)
        ).forEach { (id, band) ->
            test(id) {
                val (limit, high, medium) = band
                (0..400).forEach { v ->
                    val result = config.evaluate(id, v.toDouble())
                    result.acceptable shouldBe (v <= limit)
                    result.severity shouldBe (if (v <= limit) null else severityOf(v.toDouble(), high, medium))
                }
            }
        }

        test("unstable package: above 0.8, MEDIUM") {
            grid.forEach { v ->
                val result = config.evaluate("instabilityPkg", v)
                result.acceptable shouldBe (v <= limits.instability)
                result.severity shouldBe (if (v <= limits.instability) null else ThresholdSeverity.MEDIUM)
            }
        }

        test("highly coupled package: average CBO above 10, MEDIUM") {
            grid.forEach { v ->
                val result = config.evaluate("avgCboPkg", v)
                result.acceptable shouldBe (v <= 10)
                result.severity shouldBe (if (v <= 10) null else ThresholdSeverity.MEDIUM)
            }
        }
    }

    context("cycle components") {
        test("a tangle is always a violation; a package tangle is CRITICAL from 3 packages, otherwise HIGH") {
            (2..10).forEach { size ->
                config.evaluate("packageComponentSize", size.toDouble()).let { r ->
                    r.acceptable shouldBe false
                    r.severity shouldBe if (size >= 3) ThresholdSeverity.CRITICAL else ThresholdSeverity.HIGH
                }
            }
        }

        test("a package with its direct sub-packages is MEDIUM, the cheapest to fix, whatever the size") {
            (2..10).forEach { size ->
                config.evaluate("packageParentChildComponent", size.toDouble()).severity shouldBe
                    ThresholdSeverity.MEDIUM
            }
        }

        test("a class tangle inside one package is MEDIUM; across packages HIGH from 3 classes; never CRITICAL") {
            (2..500).forEach { size ->
                config.evaluate("classComponentWithinPackage", size.toDouble()).severity shouldBe
                    ThresholdSeverity.MEDIUM
                config.evaluate("classComponentAcrossPackages", size.toDouble()).severity shouldBe
                    if (size >= 3) ThresholdSeverity.HIGH else ThresholdSeverity.MEDIUM
            }
        }
    }

    test("a class with an accessor ratio of at least 0.5 holds data; N/A does not") {
        listOf(0.0, 0.25, 0.49, 0.5, 0.51, 1.0).forEach {
            config.evaluate("accessorRatio", it).classification shouldBe (if (it >= 0.5) "DATA_HOLDER" else null)
        }
        config.evaluate("accessorRatio", Double.NaN).classification shouldBe null
    }

    test("grades: Excellent from 90, Good from 70, Acceptable from 50, otherwise Poor") {
        listOf("overallHealth", "couplingHealth", "complexityHealth", "cohesionHealth", "designQualityHealth")
            .forEach { id ->
                (0..100).forEach { score ->
                    config.evaluate(id, score.toDouble()).classification shouldBe when {
                        score >= 90 -> "Excellent"
                        score >= 70 -> "Good"
                        score >= 50 -> "Acceptable"
                        else -> "Poor"
                    }
                }
            }
    }

    context("health points add up to the health scores of HealthScoreCalculator") {
        fun points(id: String, value: Double) = checkNotNull(config.evaluate(id, value).healthPoints) { id }

        @Suppress("LongParameterList") // one parameter per summary column the health score reads
        fun summary(
            instability: Double = 0.0,
            cbo: Double = 0.0,
            cycles: Int = 0,
            wmc: Double = 0.0,
            methodCc: Double = 0.0,
            maxWmc: Int = 0,
            lcom4: Double = 0.0,
            cohesion: Double = 2.0,
            tangle: Double = 0.0
        ) = JarSummary(
            "t.jar", LocalDateTime.now(), 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 100L, 100.0, 100L,
            cycles, 0, tangle, 1.0, 1, 1.0, 1, instability, instability, instability, cbo, cbo.toInt(),
            wmc, maxWmc, methodCc, methodCc.toInt(), lcom4, lcom4.toInt(), cohesion, 100.0
        )

        fun resultWithDistance(distance: Double?) = anAnalysisResult(
            packages = if (distance == null) emptyList() else listOf(aPackage("p")),
            packageMetrics = if (distance == null) {
                emptyMap()
            } else {
                mapOf(
                    "p" to aPackageLevelMetrics(distance = distance)
                )
            }
        )

        val values =
            listOf(0.0, 1.0, 2.0, 2.9, 3.0, 4.9, 5.0, 9.9, 10.0, 14.9, 15.0, 29.9, 30.0, 49.9, 50.0, 99.0, 100.0)
        val none = resultWithDistance(null)

        fun resultWithTangle(tangled: Int): AnalysisResult.Success {
            val names = (1..200).map { "p.C$it" }
            val tangle =
                CycleComponent("CLSSCC_001", CycleLevel.CLASS, names.take(tangled), 1, false, emptyList(), emptyList())
            return anAnalysisResult(
                packages = listOf(aPackage("p", names.map { aClass(it) })),
                cycleComponents = CycleComponents(emptyList(), listOf(tangle).filter { tangled > 0 })
            )
        }

        test("coupling: instability, CBO and the share of classes in class tangles") {
            (values + Double.NaN + listOf(0.3, 0.5, 0.7, 0.8, 0.9)).forEach { i ->
                listOf(0.0, 5.0, 10.0, 15.0, 20.0).forEach { cbo ->
                    listOf(0, 19, 20, 39, 40, 69, 70, 99, 100, 200).forEach { tangled ->
                        HealthScoreCalculator.calculate(summary(instability = i, cbo = cbo), resultWithTangle(tangled))
                            .couplingHealth shouldBe
                            points("jarAvgInstability", i) + points("jarAvgCbo", cbo) +
                            points("jarClassTanglePercent", 100.0 * tangled / 200)
                    }
                }
            }
        }

        test("the class tangle bands: under 10 % 20 points, then 15, 10, 5 from 10, 20 and 35 %, 0 from 50 %") {
            listOf(0.0, 9.9, 10.0, 19.9, 20.0, 34.9, 35.0, 49.9, 50.0, 100.0).zip(
                listOf(20, 20, 15, 15, 10, 10, 5, 5, 0, 0)
            )
                .forEach { (share, expected) -> points("jarClassTanglePercent", share) shouldBe expected }
        }

        test("complexity: WMC, method CC and the biggest class") {
            values.forEach { wmc ->
                listOf(0.0, 3.0, 5.0, 10.0, 12.0).forEach { cc ->
                    listOf(0, 49, 50, 99, 100, 300).forEach { maxWmc ->
                        HealthScoreCalculator.calculate(summary(wmc = wmc, methodCc = cc, maxWmc = maxWmc), none)
                            .complexityHealth shouldBe
                            points("jarAvgWmc", wmc) + points("jarAvgMethodCc", cc) +
                            points("jarMaxWmc", maxWmc.toDouble())
                    }
                }
            }
        }

        test("cohesion: LCOM4 and package cohesion") {
            values.forEach { lcom4 ->
                listOf(0.5, 0.99, 1.0, 1.49, 1.5, 2.5, 4.0, 4.01, 9.0).forEach { h ->
                    HealthScoreCalculator.calculate(summary(lcom4 = lcom4, cohesion = h), none).cohesionHealth shouldBe
                        points("jarAvgLcom4", lcom4) + points("jarAvgPackageCohesion", h)
                }
            }
        }

        test("design quality: the average distance, with the full package component points when nothing is tangled") {
            (listOf<Double?>(null) + listOf(0.0, 0.19, 0.2, 0.39, 0.4, 0.59, 0.6, 0.9)).forEach { d ->
                HealthScoreCalculator.calculate(summary(), resultWithDistance(d)).designQualityHealth shouldBe
                    points("jarPackageComponentPercent", 0.0) + points("jarAvgDistance", d ?: Double.NaN)
            }
        }

        test("design quality: the share of packages in a package component, without parent/child ones") {
            fun tangledResult(share: Double): AnalysisResult.Success {
                val names = (1..200).map { "p$it" }
                val members = names.take((share * 2).toInt())
                val tangle =
                    CycleComponent("PKGSCC_001", CycleLevel.PACKAGE, members, 1, false, emptyList(), emptyList())
                return anAnalysisResult(
                    packages = names.map { aPackage(it) },
                    cycleComponents = CycleComponents(listOf(tangle).filter { share > 0 }, emptyList())
                )
            }
            val full = HealthScoreCalculator.calculate(summary(), tangledResult(0.0)).designQualityHealth

            listOf(0.0, 5.0, 9.5, 10.0, 39.5, 40.0, 59.5, 60.0, 79.5, 80.0, 100.0).forEach { share ->
                HealthScoreCalculator.calculate(summary(), tangledResult(share)).designQualityHealth - full shouldBe
                    points("jarPackageComponentPercent", share) - points("jarPackageComponentPercent", 0.0)
            }
        }

        test("the package component bands: under 10 % 40 points, 30 under 40 %, 20 under 60 %, 10 under 80 %, else 0") {
            listOf(0.0, 9.9, 10.0, 39.9, 40.0, 59.9, 60.0, 79.9, 80.0, 100.0)
                .zip(listOf(40, 40, 30, 30, 20, 20, 10, 10, 0, 0))
                .forEach { (share, expected) -> points("jarPackageComponentPercent", share) shouldBe expected }
        }
    }
})
