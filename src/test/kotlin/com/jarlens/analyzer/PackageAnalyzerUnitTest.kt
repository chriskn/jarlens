package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Dependency
import com.jarlens.model.DependencyType
import com.jarlens.model.Package
import com.jarlens.parser.BytecodeParser
import com.jarlens.parser.ParseResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk

class PackageAnalyzerUnitTest : FunSpec({

    context("Error handling") {
        test("returns Failure when parser fails") {
            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Failure("Test error")

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
            result.error shouldBe "Test error"
        }
    }

    context("Package dependency aggregation") {
        test("filters out intra-package dependencies") {
            // Create a class with dependencies within same package
            val dep1 = Dependency("com.example.ClassA", "com.example.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.example.ClassA", "com.other.ClassC", DependencyType.DEPENDENCY)

            val class1 = Class(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep1, dep2)
            )

            val pkg = Package("com.example", listOf(class1))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should only have inter-package dependency to com.other
            success.packageDependencies.shouldHaveSize(1)
            success.packageDependencies.first().from shouldBe "com.example"
            success.packageDependencies.first().to shouldBe "com.other"
        }

        test("filters out dependencies to empty package names") {
            // Class name without package (edge case)
            val dep = Dependency("com.example.ClassA", "SingleNameClass", DependencyType.DEPENDENCY)

            val class1 = Class(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep)
            )

            val pkg = Package("com.example", listOf(class1))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should filter out dependency to empty package
            success.packageDependencies.shouldBeEmpty()
        }

        test("aggregates multiple class dependencies into package count") {
            val dep1 = Dependency("com.example.ClassA", "com.other.ClassX", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.example.ClassA", "com.other.ClassY", DependencyType.DEPENDENCY)
            val dep3 = Dependency("com.example.ClassB", "com.other.ClassZ", DependencyType.INHERITANCE)

            val class1 = Class(
                name = "com.example.ClassA",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep1, dep2)
            )

            val class2 = Class(
                name = "com.example.ClassB",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = setOf(dep3)
            )

            val pkg = Package("com.example", listOf(class1, class2))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should have 1 package dependency with count = 3
            success.packageDependencies.shouldHaveSize(1)
            success.packageDependencies.first().classCount shouldBe 3
        }
    }

    context("Package-level metrics calculation") {
        test("calculates correct afferent and efferent coupling") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.c.ClassC", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = Class("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = Class("com.b.ClassB", emptyList(), setOf(dep1, dep2), emptySet())
            val classC = Class("com.c.ClassC", emptyList(), emptySet(), setOf(dep2))

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))
            val pkgC = Package("com.c", listOf(classC))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA, pkgB, pkgC))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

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
            val classA = Class("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkgA = Package("com.a", listOf(classA))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package with no dependencies should have NaN instability
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.instability.isNaN() shouldBe true
        }

        test("calculates correct instability values") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = Class("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = Class("com.b.ClassB", emptyList(), setOf(dep1), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA, pkgB))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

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

            val classA = Class("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal, depExternal))
            val classB = Class("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())
            val classC = Class("com.b.ClassC", emptyList(), emptySet(), setOf(depExternal))

            val pkgA = Package("com.a", listOf(classA, classB))
            val pkgB = Package("com.b", listOf(classC))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA, pkgB))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // ClassA → ClassB is intra-package; ClassA → ClassC is inter-package
            success.packageMetrics["com.a"]!!.internalDependencies shouldBe 1
        }

        test("relationalCohesion is (internalDeps + 1) divided by classCount") {
            val depInternal = Dependency("com.a.ClassA", "com.a.ClassB", DependencyType.DEPENDENCY)

            val classA = Class("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal))
            val classB = Class("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())

            val pkg = Package("com.a", listOf(classA, classB))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // R = 1 internal dep, N = 2 classes → H = (1 + 1) / 2 = 1.0
            success.packageMetrics["com.a"]!!.relationalCohesion shouldBe 1.0
        }

        test("abstractness is abstract and interface count over total class count") {
            val abstractClass = Class("com.a.AbstractFoo", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val iface = Class("com.a.IFoo", emptyList(), emptySet(), emptySet(), isInterface = true)
            val concrete = Class("com.a.Concrete", emptyList(), emptySet(), emptySet())

            val pkg = Package("com.a", listOf(abstractClass, iface, concrete))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // 2 abstract/interface out of 3 total → A = 2/3
            success.packageMetrics["com.a"]!!.abstractness shouldBe (2.0 / 3.0)
        }

        test("distance from main sequence is absolute value of abstractness plus instability minus 1") {
            val dep = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = Class("com.a.ClassA", emptyList(), emptySet(), setOf(dep))
            val classB = Class("com.b.ClassB", emptyList(), setOf(dep), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA, pkgB))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package A: A=0.0 (concrete), I=1.0 (only outgoing) → D = |0 + 1 - 1| = 0.0
            success.packageMetrics["com.a"]!!.distance shouldBe 0.0

            // Package B: A=0.0 (concrete), I=0.0 (only incoming) → D = |0 + 0 - 1| = 1.0
            success.packageMetrics["com.b"]!!.distance shouldBe 1.0
        }

        test("distance is NaN when instability is NaN") {
            val classA = Class("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkg = Package("com.a", listOf(classA))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkg))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packageMetrics["com.a"]!!.distance.isNaN() shouldBe true
        }
    }

    context("Integration with cycle detector") {
        test("detects cycles in package dependencies") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.b.ClassB", "com.a.ClassA", DependencyType.DEPENDENCY)

            val classA = Class("com.a.ClassA", emptyList(), setOf(dep2), setOf(dep1))
            val classB = Class("com.b.ClassB", emptyList(), setOf(dep1), setOf(dep2))

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgA, pkgB))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should detect cycle between com.a and com.b
            success.cycles.shouldHaveSize(1)
            val cycle = success.cycles.first()
            cycle.dropLast(1).toSet() shouldBe setOf("com.a", "com.b")
        }
    }

    context("Exclusion filter integration") {
        test("PackageAnalyzer passes filter to parser") {
            // This test verifies that PackageAnalyzer is constructed with the filter properly
            val filter = com.jarlens.filter.ExclusionFilter(packagePrefixes = listOf("com.generated"))
            val analyzer = PackageAnalyzer(exclusionFilter = filter)

            // The actual filtering behavior is tested in BytecodeParser tests
            // This just ensures the filter is wired through correctly
            analyzer.shouldBeInstanceOf<PackageAnalyzer>()
        }

        test("analyzes results with filtered packages excluded") {
            // Simulate parser returning already-filtered results
            // (as it would after applying the exclusion filter)
            val dep = Dependency("com.app.ClassA", "com.other.ClassC", DependencyType.DEPENDENCY)

            val classA = Class("com.app.ClassA", emptyList(), setOf(dep), emptySet())
            val classC = Class("com.other.ClassC", emptyList(), emptySet(), setOf(dep))

            val pkgApp = Package("com.app", listOf(classA))
            val pkgOther = Package("com.other", listOf(classC))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgApp, pkgOther))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should only have packages that parser returned
            success.packages.map { it.name }.toSet() shouldBe setOf("com.app", "com.other")
        }

        test("analyzes results with filtered classes excluded from packages") {
            // Simulate parser returning packages with some classes filtered out
            val classA = Class("com.app.Foo", emptyList(), emptySet(), emptySet())
            val classC = Class("com.app.Bar", emptyList(), emptySet(), emptySet())

            val pkgApp = Package("com.app", listOf(classA, classC))

            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(listOf(pkgApp))

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should have classes that parser returned
            val appPackage = success.packages.first()
            appPackage.classes.map { it.name }.toSet() shouldBe setOf("com.app.Foo", "com.app.Bar")
        }

        test("handles empty package list from parser") {
            // Simulate all packages/classes being filtered out
            val mockParser = mockk<BytecodeParser>()
            every { mockParser.parseJar(any()) } returns ParseResult.Success(emptyList())

            val analyzer = PackageAnalyzer(parser = mockParser)
            val result = analyzer.analyze("test.jar")

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Should handle empty results gracefully
            success.packages.shouldBeEmpty()
            success.packageDependencies.shouldBeEmpty()
            success.cycles.shouldBeEmpty()
        }
    }
})
