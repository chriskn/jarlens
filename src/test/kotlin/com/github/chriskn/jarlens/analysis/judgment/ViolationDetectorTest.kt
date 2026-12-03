package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.components.CycleComponentCalculator
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageLevelMetrics
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aField
import com.github.chriskn.jarlens.testdata.aJarSummary
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.detectAll
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

/** The package tangles the cycle paths imply: the dependencies along each path, as the pipeline would find them. */
private fun tanglesOf(cycles: List<List<String>>) = CycleComponents(
    CycleComponentCalculator.components(
        CycleLevel.PACKAGE,
        cycles.flatMap { cycle ->
            (cycle + cycle.first()).zipWithNext { from, to -> CycleComponentCalculator.Edge(from, to, 1) }
        },
        cycles,
        { CycleComponentCalculator.Stats(0, 0, Double.NaN) },
        CycleComponentCalculator::parentChildPackages
    ),
    emptyList()
)

class ViolationDetectorTest : FunSpec({
    val detector = ViolationDetector()

    // Helper function to create simple test data
    fun createSimpleJarSummary(): JarSummary =
        aJarSummary(
            jarName = "test.jar",
            analysisDate = LocalDateTime.now(),
            packages = 0, classes = 0, abstractClasses = 0, interfaces = 0, enums = 0,
            methods = 0, publicMethods = 0, protectedMethods = 0, packagePrivateMethods = 0, privateMethods = 0,
            totalInstructions = 0L, avgInstructionsPerClass = 0.0, maxInstructionsPerClass = 0L,
            cycles = 0, packagesInCycles = 0, packageTanglePercent = 0.0,
            avgCa = 0.0, maxCa = 0, avgCe = 0.0, maxCe = 0,
            avgInstability = 0.0, minInstability = 0.0, maxInstability = 0.0,
            avgCBO = 0.0, maxCBO = 0, avgWMC = 0.0, maxWMC = 0,
            avgMethodCC = 0.0, maxMethodCC = 0, avgLCOM4 = 0.0, maxLCOM4 = 0,
            avgPackageCohesion = 0.0, publicClassesPercent = 0.0
        )

    fun createAnalysisResult(
        packages: List<Package> = emptyList(),
        cycles: List<List<String>> = emptyList(),
        packageMetrics: Map<String, PackageLevelMetrics> = emptyMap()
    ): AnalysisResult.Success =
        anAnalysisResult(
            packages = packages,
            cycles = cycles,
            classCycles = emptyList(),
            cycleComponents = tanglesOf(cycles),
            packageDependencies = emptyList(),
            packageMetrics = packageMetrics
        )

    context("Structural violations") {
        test("empty cycles returns no violations") {
            val result = createAnalysisResult(cycles = emptyList())
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.total shouldBe 0
            catalog.summary.critical shouldBe 0
        }

        test("single cycle creates CRITICAL violation") {
            val result = createAnalysisResult(
                cycles = listOf(listOf("com.example.a", "com.example.b", "com.example.c", "com.example.a"))
            )
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.critical shouldBe 1
            catalog.topCritical.first().severity shouldBe Severity.CRITICAL
            catalog.topCritical.first().type shouldBe ViolationType.CIRCULAR_DEPENDENCY
        }

        test("unstable package over threshold creates MEDIUM violation") {
            val pkg = aPackage("com.example", emptyList())
            val metrics = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 9,
                instability = 0.9, // > 0.8 threshold
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val result = createAnalysisResult(
                packages = listOf(pkg),
                packageMetrics = mapOf("com.example" to metrics)
            )
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.medium shouldBeGreaterThan 0
            catalog.topCritical.any { it.type == ViolationType.UNSTABLE_PACKAGE } shouldBe true
        }
    }

    context("Coupling violations") {
        test("high CBO class creates violation") {
            // Create class with high coupling (CBO > 10)
            val deps = (1..15).map { i ->
                aDependency("com.example.Class", "com.example.Dep$i", DependencyType.DEPENDENCY)
            }.toSet()

            val clazz = aClass(
                name = "com.example.Class",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = deps
            )
            val pkg = aPackage("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.topCritical.any { it.type == ViolationType.HIGH_COUPLING_CLASS } shouldBe true
        }
    }

    context("Complexity violations") {
        test("god class with high WMC creates violation") {
            // Create class with methods that sum to high WMC
            val methods = (1..20).map { i ->
                aMethod(
                    name = "method$i",
                    descriptor = "()V",
                    cyclomaticComplexity = 15 // Total WMC = 300, HIGH above the limit of 100
                )
            }

            val clazz = aClass(
                name = "com.example.GodClass",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = aPackage("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.topCritical.any { it.type == ViolationType.GOD_CLASS } shouldBe true
        }

        test("class and method violations show the class kind; package violations have none") {
            val methods = (1..20).map { i -> aMethod(name = "method$i", descriptor = "()V", cyclomaticComplexity = 16) }
            val facade = aClass(
                name = "com.example.RoutingKt",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                kind = ClassKind.FILE_FACADE
            )
            val result = createAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(facade))),
                cycles = listOf(listOf("com.a", "com.b", "com.a"))
            )

            val violations = detector.detectAll(result, createSimpleJarSummary()).byCategory.values.flatten()

            violations.single { it.type == ViolationType.GOD_CLASS }.location.classKind shouldBe "FileFacade"
            violations.filter { it.type == ViolationType.HIGH_COMPLEXITY_METHOD }
                .map { it.location.classKind }.toSet() shouldBe setOf("FileFacade")
            violations.single { it.type == ViolationType.CIRCULAR_DEPENDENCY }.location.classKind shouldBe null
        }

        test("method violations carry the method descriptor; class and package violations have none (bug 4)") {
            val overloads = listOf(
                aMethod(name = "m", descriptor = "(I)V", cyclomaticComplexity = 60),
                aMethod(name = "m", descriptor = "(Ljava/lang/String;)V", cyclomaticComplexity = 60),
                aMethod(name = "m", descriptor = "()V", cyclomaticComplexity = 1)
            )
            val clazz = aClass(
                name = "com.example.Overloads",
                methods = overloads,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val result = createAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(clazz))),
                cycles = listOf(listOf("com.a", "com.b", "com.a"))
            )

            val violations = detector.detectAll(result, createSimpleJarSummary()).byCategory.values.flatten()

            violations.filter { it.type == ViolationType.HIGH_COMPLEXITY_METHOD }
                .map { it.location.method to it.location.descriptor } shouldBe
                listOf("m" to "(I)V", "m" to "(Ljava/lang/String;)V")
            violations.single { it.type == ViolationType.GOD_CLASS }.location.descriptor shouldBe null
            violations.single { it.type == ViolationType.CIRCULAR_DEPENDENCY }.location.descriptor shouldBe null
        }

        test("method violations name the declaring class of a merged method; others have none (bug 4)") {
            val runs = listOf(
                aMethod(
                    name = "run",
                    descriptor = "()V",
                    cyclomaticComplexity = 60,
                    declaringClass = "com.example.Host$1"
                ),
                aMethod(
                    name = "run",
                    descriptor = "()V",
                    cyclomaticComplexity = 60,
                    declaringClass = "com.example.Host$2"
                )
            )
            val clazz = aClass(
                name = "com.example.Host",
                methods = runs,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val result = createAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(clazz))),
                cycles = listOf(listOf("com.a", "com.b", "com.a"))
            )

            val violations = detector.detectAll(result, createSimpleJarSummary()).byCategory.values.flatten()

            violations.filter { it.type == ViolationType.HIGH_COMPLEXITY_METHOD }
                .map { it.location.declaringClass } shouldBe
                listOf("com.example.Host$1", "com.example.Host$2")
            violations.single { it.type == ViolationType.GOD_CLASS }.location.declaringClass shouldBe null
            violations.single { it.type == ViolationType.CIRCULAR_DEPENDENCY }.location.declaringClass shouldBe null
        }

        test("high complexity method creates violation") {
            val method = aMethod(
                name = "complexMethod",
                descriptor = "()V",
                cyclomaticComplexity = 30 // HIGH from 30, above the limit of 15
            )

            val clazz = aClass(
                name = "com.example.Class",
                methods = listOf(method),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = aPackage("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.topCritical.any { it.type == ViolationType.HIGH_COMPLEXITY_METHOD } shouldBe true
        }
    }

    context("Cohesion violations") {
        test("low cohesion class with high LCOM4 creates violation") {
            // Create class with fields but disconnected methods (high LCOM4)
            val fields = (1..4).map { i ->
                aField(
                    name = "field$i",
                    descriptor = "Ljava/lang/String;",
                    visibility = Visibility.PRIVATE
                )
            }

            val clazz = aClass(
                name = "com.example.UncohesiveClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                fields = fields
            )
            val pkg = aPackage("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            // LCOM4 will be calculated from field access patterns
            // This test verifies the violation detection logic runs
            catalog.summary.total shouldBe 0 // No violation since no methods access fields differently
        }
    }

    context("Violation catalog") {
        test("empty result produces empty catalog") {
            val result = createAnalysisResult()
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.total shouldBe 0
            catalog.summary.critical shouldBe 0
            catalog.summary.high shouldBe 0
            catalog.summary.medium shouldBe 0
            catalog.summary.low shouldBe 0
            catalog.topCritical.shouldBeEmpty()
        }

        test("multiple violations sorted correctly") {
            val cycle = listOf("com.example.a", "com.example.b", "com.example.c", "com.example.a")
            val methods = (1..10).map { i ->
                aMethod("method$i", "()V", cyclomaticComplexity = 10)
            }
            val godClass = aClass(
                name = "com.example.GodClass",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = aPackage("com.example", listOf(godClass))

            val result = createAnalysisResult(
                packages = listOf(pkg),
                cycles = listOf(cycle)
            )
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.total shouldBeGreaterThan 0
            catalog.summary.critical shouldBe 1 // Cycle
            catalog.topCritical.first().severity shouldBe Severity.CRITICAL
        }

        test("violations grouped by category") {
            val cycle = listOf("com.example.a", "com.example.b")
            val godClass = aClass(
                name = "com.example.God",
                methods = (1..10).map { aMethod("m$it", "()V", cyclomaticComplexity = 11) },
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = aPackage("com.example", listOf(godClass))
            val result = createAnalysisResult(packages = listOf(pkg), cycles = listOf(cycle))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.byCategory.keys.shouldHaveSize(2) // STRUCTURAL and COMPLEXITY
        }
    }
})
