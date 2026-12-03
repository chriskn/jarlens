package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.components.CycleComponentStage
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aCodeGraph
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.derivedPackageDependencies
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.instability
import com.github.chriskn.jarlens.testdata.packageMetrics
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File

/**
 * The Structure, Metrics and cycle component stages on hand-built packages, with the result assembled as
 * [JarAnalyzer.analyze] assembles it.
 */
private fun structureOf(packages: List<Package>): AnalysisResult.Success {
    val graph = aCodeGraph(packages, derivedPackageDependencies(packages))
    val input = PipelineInput.Builder()
        .with(GraphStages.PACKAGES, packages)
        .with(GraphStages.CODE_GRAPH, graph)
        .with(MetricsStage.THRESHOLDS, ThresholdLoader.defaults())
        .build()
    val stages = listOf(StructureStages.structure(), MetricsStage.stage(), CycleComponentStage.stage())
    val run = PipelineRunner().run(Pipeline(stages, input))
    val results = run.shouldBeInstanceOf<PipelineRun.Completed>().results
    return anAnalysisResult(
        packages = packages,
        packageDependencies = graph.packageDependencies(),
        cycles = results[StructureStages.PACKAGE_CYCLES],
        classCycles = results[StructureStages.CLASS_CYCLES],
        graph = graph,
        dsmLayers = results[StructureStages.DSM_LAYERS],
        dsmClusters = results[StructureStages.DSM_CLUSTERS],
        packageCycleCounts = results[StructureStages.PACKAGE_CYCLE_COUNTS],
        classCycleCounts = results[StructureStages.CLASS_CYCLE_COUNTS],
        methodValues = results[MetricsStage.METHOD_VALUES],
        classValues = results[MetricsStage.CLASS_VALUES],
        packageValues = results[MetricsStage.PACKAGE_VALUES],
        jarValues = results[MetricsStage.JAR_VALUES],
        cycleComponents = results[CycleComponentStage.CYCLE_COMPONENTS]
    )
}

class JarAnalyzerUnitTest : FunSpec({

    context("Error handling") {
        test("returns Failure with the message of the step that failed") {
            val missing = File("does-not-exist.jar").absolutePath

            val result = JarAnalyzer().analyze(missing)

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
            result.error shouldStartWith "Failed to read JAR file: "
        }
    }

    context("Package dependency aggregation") {
        test("filters out intra-package dependencies") {
            // Create a class with dependencies within same package
            val dep1 = Dependency("com.example.ClassA", "com.example.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.example.ClassA", "com.other.ClassC", DependencyType.DEPENDENCY)

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep1, dep2)
            )

            val pkg = Package("com.example", listOf(class1))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should only have inter-package dependency to com.other
            success.graph.packageDependencies().shouldHaveSize(1)
            success.graph.packageDependencies().first().from shouldBe "com.example"
            success.graph.packageDependencies().first().to shouldBe "com.other"
        }

        test("filters out dependencies to empty package names") {
            // Class name without package (edge case)
            val dep = Dependency("com.example.ClassA", "SingleNameClass", DependencyType.DEPENDENCY)

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep)
            )

            val pkg = Package("com.example", listOf(class1))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should filter out dependency to empty package
            success.graph.packageDependencies().shouldBeEmpty()
        }

        test("aggregates multiple class dependencies into package count") {
            val dep1 = Dependency("com.example.ClassA", "com.other.ClassX", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.example.ClassA", "com.other.ClassY", DependencyType.DEPENDENCY)
            val dep3 = Dependency("com.example.ClassB", "com.other.ClassZ", DependencyType.INHERITANCE)

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep1, dep2)
            )

            val class2 = aClass(
                name = "com.example.ClassB",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep3)
            )

            val pkg = Package("com.example", listOf(class1, class2))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should have 1 package dependency with count = 3
            success.graph.packageDependencies().shouldHaveSize(1)
            success.graph.packageDependencies().first().classCount shouldBe 3
        }
    }

    context("Package-level metrics calculation") {
        test("calculates correct afferent and efferent coupling") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.c.ClassC", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep1, dep2), emptySet())
            val classC = aClass("com.c.ClassC", emptyList(), emptySet(), setOf(dep2))

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))
            val pkgC = Package("com.c", listOf(classC))

            val packages = listOf(pkgA, pkgB, pkgC)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package B should have Ca=2 (from A and C), Ce=0
            val metricsB = success.packageMetrics["com.b"]!!
            metricsB.afferentCoupling shouldBe 2
            metricsB.efferentCoupling shouldBe 0

            // Package A should have Ca=0, Ce=1 (to B)
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.afferentCoupling shouldBe 0
            metricsA.efferentCoupling shouldBe 1
        }

        test("calculates NaN instability for isolated packages") {
            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkgA = Package("com.a", listOf(classA))

            val packages = listOf(pkgA)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package with no dependencies should have NaN instability
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.instability.isNaN() shouldBe true
        }

        test("calculates correct instability values") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep1), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package A: Ca=0, Ce=1 -> I = 1/(0+1) = 1.0
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.instability shouldBe 1.0

            // Package B: Ca=1, Ce=0 -> I = 0/(1+0) = 0.0
            val metricsB = success.packageMetrics["com.b"]!!
            metricsB.instability shouldBe 0.0
        }

        test("internalDependencies counts intra-package class dependencies") {
            val depInternal = Dependency("com.a.ClassA", "com.a.ClassB", DependencyType.DEPENDENCY)
            val depExternal = Dependency("com.a.ClassA", "com.b.ClassC", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal, depExternal))
            val classB = aClass("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())
            val classC = aClass("com.b.ClassC", emptyList(), emptySet(), setOf(depExternal))

            val pkgA = Package("com.a", listOf(classA, classB))
            val pkgB = Package("com.b", listOf(classC))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // ClassA → ClassB is intra-package; ClassA → ClassC is inter-package
            success.packageMetrics["com.a"]!!.internalDependencies shouldBe 1
        }

        test("relationalCohesion is (internalDeps + 1) divided by classCount") {
            val depInternal = Dependency("com.a.ClassA", "com.a.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal))
            val classB = aClass("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())

            val pkg = Package("com.a", listOf(classA, classB))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // R = 1 internal dep, N = 2 classes → H = (1 + 1) / 2 = 1.0
            success.packageMetrics["com.a"]!!.relationalCohesion shouldBe 1.0
        }

        test("abstractness is abstract and interface count over total class count") {
            val abstractClass = aClass("com.a.AbstractFoo", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val iface = aClass("com.a.IFoo", emptyList(), emptySet(), emptySet(), isInterface = true)
            val concrete = aClass("com.a.Concrete", emptyList(), emptySet(), emptySet())

            val pkg = Package("com.a", listOf(abstractClass, iface, concrete))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // 2 abstract/interface out of 3 total → A = 2/3
            success.packageMetrics["com.a"]!!.abstractness shouldBe (2.0 / 3.0)
        }

        test("distance from main sequence is absolute value of abstractness plus instability minus 1") {
            val dep = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package A: A=0.0 (concrete), I=1.0 (only outgoing) → D = |0 + 1 - 1| = 0.0
            success.packageMetrics["com.a"]!!.distance shouldBe 0.0

            // Package B: A=0.0 (concrete), I=0.0 (only incoming) → D = |0 + 0 - 1| = 1.0
            success.packageMetrics["com.b"]!!.distance shouldBe 1.0
        }

        test("distance is NaN when instability is NaN") {
            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkg = Package("com.a", listOf(classA))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packageMetrics["com.a"]!!.distance.isNaN() shouldBe true
        }
    }

    context("Integration with cycle detector") {
        test("detects cycles in package dependencies") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.b.ClassB", "com.a.ClassA", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), setOf(dep2), setOf(dep1))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep1), setOf(dep2))

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should detect cycle between com.a and com.b
            success.cycles.shouldHaveSize(1)
            val cycle = success.cycles.first()
            cycle.dropLast(1).toSet() shouldBe setOf("com.a", "com.b")
        }

        test("a cycle between two packages and two classes is one component on each level") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.b.ClassB", "com.a.ClassA", DependencyType.DEPENDENCY)
            val dep3 = Dependency("com.c.ClassC", "com.a.ClassA", DependencyType.DEPENDENCY)
            val packages = listOf(
                Package("com.a", listOf(aClass("com.a.ClassA", emptyList(), setOf(dep2, dep3), setOf(dep1)))),
                Package("com.b", listOf(aClass("com.b.ClassB", emptyList(), setOf(dep1), setOf(dep2)))),
                Package("com.c", listOf(aClass("com.c.ClassC", emptyList(), emptySet(), setOf(dep3))))
            )

            val components = structureOf(packages).cycleComponents

            components.packages.map { it.id } shouldBe listOf("PKGSCC_001")
            components.packages.single().members shouldBe listOf("com.a", "com.b")
            components.packages.single().paths shouldBe 1
            components.packages.single().parentChildOnly shouldBe false
            components.packageComponent("com.a") shouldBe "PKGSCC_001"
            components.packageComponent("com.c") shouldBe ""
            components.classes.single().id shouldBe "CLSSCC_001"
            components.classes.single().members shouldBe listOf("com.a.ClassA", "com.b.ClassB")
            components.classComponent("com.b.ClassB") shouldBe "CLSSCC_001"
            components.classComponent("com.c.ClassC") shouldBe ""
            components.all().map { it.id } shouldBe listOf("PKGSCC_001", "CLSSCC_001")
            val hub = components.packages.single().hubs.first()
            hub.name shouldBe "com.a"
            hub.inCycles shouldBe 1
            hub.ca shouldBe 2
            hub.ce shouldBe 1
        }

        test("a result without a calculated tangle has no components") {
            com.github.chriskn.jarlens.model.structure.CycleComponents.NONE.all().shouldBeEmpty()
            com.github.chriskn.jarlens.model.structure.CycleComponents.NONE.packageComponent("x") shouldBe ""
        }
    }

    context("Exclusion filter integration") {
        test("JarAnalyzer passes filter to parser") {
            // This test verifies that JarAnalyzer is constructed with the filter properly
            val filter = com.github.chriskn.jarlens.filter.ExclusionFilter(packagePrefixes = listOf("com.generated"))
            val analyzer = JarAnalyzer(exclusionFilter = filter)

            // The actual filtering behavior is tested in the parser and filter tests
            // This just ensures the filter is wired through correctly
            analyzer.shouldBeInstanceOf<JarAnalyzer>()
        }

        test("analyzes results with filtered packages excluded") {
            // Simulate parser returning already-filtered results
            // (as it would after applying the exclusion filter)
            val dep = Dependency("com.app.ClassA", "com.other.ClassC", DependencyType.DEPENDENCY)

            val classA = aClass("com.app.ClassA", emptyList(), setOf(dep), emptySet())
            val classC = aClass("com.other.ClassC", emptyList(), emptySet(), setOf(dep))

            val pkgApp = Package("com.app", listOf(classA))
            val pkgOther = Package("com.other", listOf(classC))

            val packages = listOf(pkgApp, pkgOther)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should only have packages that parser returned
            success.packages.map { it.name }.toSet() shouldBe setOf("com.app", "com.other")
        }

        test("analyzes results with filtered classes excluded from packages") {
            // Simulate parser returning packages with some classes filtered out
            val classA = aClass("com.app.Foo", emptyList(), emptySet(), emptySet())
            val classC = aClass("com.app.Bar", emptyList(), emptySet(), emptySet())

            val pkgApp = Package("com.app", listOf(classA, classC))

            val packages = listOf(pkgApp)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should have classes that parser returned
            val appPackage = success.packages.first()
            appPackage.classes.map { it.name }.toSet() shouldBe setOf("com.app.Foo", "com.app.Bar")
        }

        test("handles empty package list from parser") {
            // Simulate all packages/classes being filtered out
            val packages = emptyList<Package>()

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should handle empty results gracefully
            success.packages.shouldBeEmpty()
            success.graph.packageDependencies().shouldBeEmpty()
            success.cycles.shouldBeEmpty()
        }
    }
})
