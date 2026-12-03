package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** [count] dependencies of [from] on classes of other packages: the class has a CBO of at least [count]. */
private fun coupledTo(count: Int, from: String) =
    (1..count).map { aDependency(from, "com.other.Target$it") }.toSet()

/**
 * What the health scores read since 0.10.0: the share of the classes in class tangles instead of the path count, and
 * the violation counts after the filter.
 */
class HealthScoreInputsTest : FunSpec({

    /** A summary with the average instability 0.2 and CBO 0, so the other coupling points are 50 and 30. */
    val summary: JarSummary = anAnalysisResult().summary.copy(avgInstability = 0.2, avgCBO = 0.0, cycles = 0)

    context("the share of classes in class tangles, without nested-only ones, gives up to 20 points") {
        fun tangle(id: String, members: List<String>, nestedOnly: Boolean) =
            CycleComponent(id, CycleLevel.CLASS, members, 3, nestedOnly, emptyList(), emptyList())

        /** 200 classes; [tangled] of them in one class tangle, [nested] more in a nested-only tangle. */
        fun resultWith(tangled: Int, nested: Int = 0): AnalysisResult.Success {
            val names = (1..200).map { "com.example.C$it" }
            val components = listOfNotNull(
                tangled.takeIf { it > 0 }?.let { tangle("CLSSCC_001", names.take(it), false) },
                nested.takeIf { it > 0 }?.let { tangle("CLSSCC_002", names.takeLast(it), true) }
            )
            return anAnalysisResult(
                packages = listOf(aPackage("com.example", names.map { aClass(it) })),
                cycleComponents = CycleComponents(emptyList(), components)
            )
        }

        fun coupling(tangled: Int, nested: Int = 0): Int =
            HealthScoreCalculator.calculate(summary, resultWith(tangled, nested)).couplingHealth

        test("under 10 % of the classes: 20 points") {
            coupling(0) shouldBe 100 // 50 + 30 + 20
            coupling(19) shouldBe 100 // 9.5 %
        }

        test("10 % up to 20 %: 15 points; 20 % up to 35 %: 10; 35 % up to 50 %: 5; from 50 %: 0") {
            coupling(20) shouldBe 95 // 10 %
            coupling(39) shouldBe 95 // 19.5 %
            coupling(40) shouldBe 90 // 20 %
            coupling(69) shouldBe 90 // 34.5 %
            coupling(70) shouldBe 85 // 35 %
            coupling(99) shouldBe 85 // 49.5 %
            coupling(100) shouldBe 80 // 50 %
            coupling(200) shouldBe 80
        }

        test("classes of a nested-only tangle do not count") {
            coupling(0, nested = 200) shouldBe 100
            coupling(19, nested = 100) shouldBe 100
            coupling(20, nested = 100) shouldBe 95
        }

        test("a result without classes has no class tangle share") {
            HealthScoreCalculator.calculate(summary, anAnalysisResult()).couplingHealth shouldBe 100
        }

        test("the share is reported with the health scores") {
            HealthScoreCalculator.calculate(summary, resultWith(50, nested = 20)).classTanglePercent shouldBe 25.0
        }
    }

    test("the path count of the cycles no longer changes the coupling score") {
        val result = anAnalysisResult()

        HealthScoreCalculator.calculate(summary.copy(cycles = 5000), result).couplingHealth shouldBe
            HealthScoreCalculator.calculate(summary.copy(cycles = 0), result).couplingHealth
    }

    context("the counts are after the filter: a suppressed violation is expected, not counted") {
        fun godClass(name: String, kind: ClassKind, couplings: Int) = aClass(
            name = name,
            methods = (1..7).map { aMethod("method$it", "()V", cyclomaticComplexity = 16) },
            outgoingDependencies = coupledTo(couplings, name),
            kind = kind
        )

        val result = anAnalysisResult(
            packages = listOf(
                aPackage(
                    "com.example",
                    listOf(
                        godClass("com.example.Dto", ClassKind.DATA_CLASS, 20), // kind:DataClass
                        godClass(
                            "com.example.Big",
                            ClassKind.CLASS,
                            3
                        ), // a finding too: rule:wmc-cbo is off since 0.12.0
                        godClass("com.example.Service", ClassKind.CLASS, 20) // a finding
                    )
                )
            )
        )
        val health = HealthScoreCalculator.calculate(summary, result)

        test("a God class that is expected for its kind is not counted, a big one with low CBO is") {
            health.godClasses shouldBe 2
            health.highComplexityClasses shouldBe 2
        }

        test("complex methods are counted as before: nothing suppressed them") {
            health.complexMethods shouldBe 21
        }

        test("the totals follow the filtered counts") {
            health.complexityViolations shouldBe 2 + 21
        }

        test("the raw counts stay in the violations of the result") {
            result.violations.byCategory.values.flatten().count { it.type == ViolationType.GOD_CLASS } shouldBe 3
        }
    }

    context("violation totals (B17)") {
        fun packageTangle(id: String, vararg members: String) =
            CycleComponent(id, CycleLevel.PACKAGE, members.toList(), 1, false, emptyList(), emptyList())

        test("each finding is counted once: a tangle is one violation however many paths it holds") {
            // One god class (WMC 112, CBO 16) whose seven methods have CC 16 (> 15): 1 god class + 7 complex methods
            val methods = (1..7).map { i -> aMethod("method$i", "()V", cyclomaticComplexity = 16) }
            val godClass = aClass("com.example.GodClass", methods, emptySet(), coupledTo(16, "com.example.GodClass"))
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(godClass))),
                cycleComponents = CycleComponents(
                    listOf(packageTangle("PKGSCC_001", "a", "b"), packageTangle("PKGSCC_002", "b", "c")),
                    emptyList()
                )
            )
            // Two package tangles of 40 paths together: the paths are information, the tangles are the violations
            val withPaths = summary.copy(cycles = 40, packagesInCycles = 3)

            val health = HealthScoreCalculator.calculate(withPaths, result)

            health.complexityViolations shouldBe 8
            health.structuralViolations shouldBe 2
            health.cyclesCount shouldBe 40
            health.totalViolations shouldBe
                health.structuralViolations + health.couplingViolations +
                health.complexityViolations + health.cohesionViolations
        }
    }

    context("the share of packages in a package component, without parent/child ones, gives up to 40 design points") {
        fun component(id: String, members: List<String>, parentChildOnly: Boolean) =
            CycleComponent(id, CycleLevel.PACKAGE, members, 1, parentChildOnly, emptyList(), emptyList())

        /** 100 packages; [tangled] of them in one package component, [parentChild] more in a parent/child one. */
        fun resultWith(tangled: Int, parentChild: Int = 0): AnalysisResult.Success {
            val names = (1..100).map { "p$it" }
            val components = listOfNotNull(
                tangled.takeIf { it > 0 }?.let { component("PKGSCC_001", names.take(it), false) },
                parentChild.takeIf { it > 0 }?.let { component("PKGSCC_002", names.takeLast(it), true) }
            )
            return anAnalysisResult(
                packages = names.map { aPackage(it) },
                cycleComponents = CycleComponents(components, emptyList())
            )
        }

        /** The design score above that of a JAR without tangles: 0 for the full 40 points, -40 for none. */
        fun design(tangled: Int, parentChild: Int = 0): Int =
            HealthScoreCalculator.calculate(summary, resultWith(tangled, parentChild)).designQualityHealth -
                HealthScoreCalculator.calculate(summary, resultWith(0)).designQualityHealth

        test("under 10 % of the packages: all 40 points") {
            design(0) shouldBe 0
            design(9) shouldBe 0
        }

        test("10 % up to 40 %: 30 points; 40 % up to 60 %: 20; 60 % up to 80 %: 10; from 80 %: 0") {
            design(10) shouldBe -10
            design(39) shouldBe -10
            design(40) shouldBe -20
            design(59) shouldBe -20
            design(60) shouldBe -30
            design(79) shouldBe -30
            design(80) shouldBe -40
            design(100) shouldBe -40
        }

        test("packages of a parent/child component do not count") {
            design(0, parentChild = 100) shouldBe 0
            design(9, parentChild = 50) shouldBe 0
            design(10, parentChild = 50) shouldBe -10
        }

        test("a result without packages has no package component share") {
            HealthScoreCalculator.calculate(summary, anAnalysisResult()).packageComponentPercent shouldBe 0.0
        }

        test("the share is reported with the health scores") {
            HealthScoreCalculator.calculate(summary, resultWith(20, parentChild = 10)).packageComponentPercent shouldBe
                20.0
        }

        test("the old share of packages in cycles no longer changes the design score") {
            val result = resultWith(0)

            HealthScoreCalculator.calculate(summary.copy(packageTanglePercent = 95.0), result)
                .designQualityHealth shouldBe
                HealthScoreCalculator.calculate(summary.copy(packageTanglePercent = 0.0), result).designQualityHealth
        }
    }
})
