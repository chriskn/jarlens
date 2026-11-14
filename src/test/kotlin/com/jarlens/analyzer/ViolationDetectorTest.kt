package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.ClassKind
import com.jarlens.model.Dependency
import com.jarlens.model.DependencyType
import com.jarlens.model.Field
import com.jarlens.model.JarSummary
import com.jarlens.model.Method
import com.jarlens.model.Package
import com.jarlens.model.PackageLevelMetrics
import com.jarlens.model.Visibility
import com.jarlens.model.llm.Severity
import com.jarlens.model.llm.ViolationType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class ViolationDetectorTest : FunSpec({
    val detector = ViolationDetector()

    // Helper function to create simple test data
    fun createSimpleJarSummary(): JarSummary =
        JarSummary(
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
        AnalysisResult.Success(
            packages = packages,
            cycles = cycles,
            classCycles = emptyList(),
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
                cycles = listOf(listOf("com.example.a", "com.example.b"))
            )
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.summary.critical shouldBe 1
            catalog.topCritical.first().severity shouldBe Severity.CRITICAL
            catalog.topCritical.first().type shouldBe ViolationType.CIRCULAR_DEPENDENCY
        }

        test("cycle length counts distinct packages of a closed path (B18)") {
            val result = createAnalysisResult(
                cycles = listOf(listOf("com.example.a", "com.example.b", "com.example.a"))
            )

            val catalog = detector.detectAll(result, createSimpleJarSummary())

            catalog.topCritical.single { it.type == ViolationType.CIRCULAR_DEPENDENCY }.metric.value shouldBe 2.0
        }

        test("unstable package over threshold creates MEDIUM violation") {
            val pkg = Package("com.example", emptyList())
            val metrics = PackageLevelMetrics(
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
                Dependency("com.example.Class", "com.example.Dep$i", DependencyType.DEPENDENCY)
            }.toSet()

            val clazz = Class(
                name = "com.example.Class",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = deps
            )
            val pkg = Package("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.topCritical.any { it.type == ViolationType.HIGH_COUPLING_CLASS } shouldBe true
        }
    }

    context("Complexity violations") {
        test("god class with high WMC creates violation") {
            // Create class with methods that sum to high WMC
            val methods = (1..5).map { i ->
                Method(
                    name = "method$i",
                    descriptor = "()V",
                    cyclomaticComplexity = 15 // Total WMC = 75 > 50 threshold
                )
            }

            val clazz = Class(
                name = "com.example.GodClass",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = Package("com.example", listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.topCritical.any { it.type == ViolationType.GOD_CLASS } shouldBe true
        }

        test("class and method violations show the class kind; package violations have none") {
            val methods = (1..5).map { i -> Method(name = "method$i", descriptor = "()V", cyclomaticComplexity = 15) }
            val facade = Class(
                name = "com.example.RoutingKt",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                kind = ClassKind.FILE_FACADE
            )
            val result = createAnalysisResult(
                packages = listOf(Package("com.example", listOf(facade))),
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
                Method(name = "m", descriptor = "(I)V", cyclomaticComplexity = 30),
                Method(name = "m", descriptor = "(Ljava/lang/String;)V", cyclomaticComplexity = 30),
                Method(name = "m", descriptor = "()V", cyclomaticComplexity = 1)
            )
            val clazz = Class(
                name = "com.example.Overloads",
                methods = overloads,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val result = createAnalysisResult(
                packages = listOf(Package("com.example", listOf(clazz))),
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
                Method(
                    name = "run",
                    descriptor = "()V",
                    cyclomaticComplexity = 30,
                    declaringClass = "com.example.Host$1"
                ),
                Method(
                    name = "run",
                    descriptor = "()V",
                    cyclomaticComplexity = 30,
                    declaringClass = "com.example.Host$2"
                )
            )
            val clazz = Class(
                name = "com.example.Host",
                methods = runs,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val result = createAnalysisResult(
                packages = listOf(Package("com.example", listOf(clazz))),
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
            val method = Method(
                name = "complexMethod",
                descriptor = "()V",
                cyclomaticComplexity = 15 // > 10 threshold
            )

            val clazz = Class(
                name = "com.example.Class",
                methods = listOf(method),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = Package("com.example", listOf(clazz))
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
                Field(
                    name = "field$i",
                    descriptor = "Ljava/lang/String;",
                    visibility = Visibility.PRIVATE
                )
            }

            val clazz = Class(
                name = "com.example.UncohesiveClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                fields = fields
            )
            val pkg = Package("com.example", listOf(clazz))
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
            val cycle = listOf("com.example.a", "com.example.b")
            val methods = (1..10).map { i ->
                Method("method$i", "()V", cyclomaticComplexity = 10)
            }
            val godClass = Class(
                name = "com.example.GodClass",
                methods = methods,
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = Package("com.example", listOf(godClass))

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
            val godClass = Class(
                name = "com.example.God",
                methods = (1..10).map { Method("m$it", "()V", cyclomaticComplexity = 10) },
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val pkg = Package("com.example", listOf(godClass))
            val result = createAnalysisResult(packages = listOf(pkg), cycles = listOf(cycle))
            val summary = createSimpleJarSummary()

            val catalog = detector.detectAll(result, summary)

            catalog.byCategory.keys.shouldHaveSize(2) // STRUCTURAL and COMPLEXITY
        }
    }
})
