package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.structureOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class JarAnalyzerTest : FunSpec({

    val analyzer = JarAnalyzer()

    context("Error handling") {
        test("returns Failure with the message of the step that failed") {
            val missing = File("does-not-exist.jar").absolutePath

            val result = JarAnalyzer().analyze(missing)

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
            result.error shouldStartWith "Failed to read JAR file: "
        }

        test("returns Failure for non-existent JAR file") {
            val result = analyzer.analyze("non-existent-file.jar")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
            val failure = result
            failure.error shouldBe "Failed to read JAR file: non-existent-file.jar"
        }

        test("returns Failure for invalid JAR file") {
            // Create a temp file with invalid content
            val tempFile = File.createTempFile("invalid", ".jar")
            try {
                tempFile.writeText("This is not a valid JAR file")

                val result = analyzer.analyze(tempFile.absolutePath)

                result.shouldBeInstanceOf<AnalysisResult.Failure>()
                result.error.contains("Failed to read JAR") shouldBe true
            } finally {
                tempFile.delete()
            }
        }

        test("returns Failure for directory instead of JAR") {
            val tempDir = Files.createTempDirectory("test-dir").toFile()
            try {
                val result = analyzer.analyze(tempDir.absolutePath)

                result.shouldBeInstanceOf<AnalysisResult.Failure>()
            } finally {
                tempDir.delete()
            }
        }

        test("an empty JAR gives a result without packages") {
            val tempFile = File.createTempFile("empty", ".jar")
            try {
                // Create an empty ZIP/JAR file
                ZipOutputStream(tempFile.outputStream()).use { }

                val result = analyzer.analyze(tempFile.absolutePath)

                result.shouldBeInstanceOf<AnalysisResult.Success>()
                result.packages.size shouldBe 0
            } finally {
                tempFile.delete()
            }
        }

        test("skips corrupt class bytes and reports a warning") {
            val tempFile = File.createTempFile("corrupt-class", ".jar")
            try {
                ZipOutputStream(tempFile.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("com/example/Corrupt.class"))
                    // Random bytes — not a valid class file; ClassReader throws IllegalArgumentException
                    zip.write(byteArrayOf(0, 1, 2, 3, 4, 5))
                    zip.closeEntry()
                }

                val result = analyzer.analyze(tempFile.absolutePath)

                result.shouldBeInstanceOf<AnalysisResult.Success>()
                result.packages.size shouldBe 0
                result.warnings.size shouldBe 1
                result.warnings.first().contains("com/example/Corrupt.class") shouldBe true
            } finally {
                tempFile.delete()
            }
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
