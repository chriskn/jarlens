package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.incomingOf
import com.github.chriskn.jarlens.testdata.outgoingOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf

class ParsingTest : FunSpec({

    val analyzer = JarAnalyzer()

    val projectJarPath = JarFixture.JAR_PATH

    context("parsing project JAR") {
        test("returns Success with non-empty packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result
            success.packages.shouldNotBeEmpty()
        }

        test("extracts com.jarlens package") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val jouplinkPackages = success.packages.filter {
                it.name.startsWith("com.jarlens")
            }
            jouplinkPackages.shouldNotBeEmpty()
        }

        test("extracts classes with methods") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }
            allClasses.shouldNotBeEmpty()

            // At least some classes should have methods
            allClasses.any { it.methods.isNotEmpty() } shouldBe true
        }

        test("populates bidirectional dependencies") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }

            // Find a class with dependencies (e.g., Class depends on Method)
            val classesWithDeps = allClasses.filter {
                success.outgoingOf(it).isNotEmpty() || success.incomingOf(it).isNotEmpty()
            }
            // There should be some internal dependencies in the project
            classesWithDeps.shouldNotBeEmpty()
        }

        test("method signatures include descriptors") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.shouldNotBeEmpty()
            allMethods.all { it.descriptor.isNotEmpty() } shouldBe true
        }

        test("methods have non-negative maxStack and maxLocals") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.all { it.maxStack >= 0 } shouldBe true
            allMethods.all { it.maxLocals >= 0 } shouldBe true
        }

        test("some methods have maxStack greater than zero") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            // Any non-trivial method body pushes at least one value onto the stack
            allMethods.any { it.maxStack > 0 } shouldBe true
        }

        test("some methods have maxLocals greater than zero") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            // Instance methods always have at least slot 0 reserved for 'this'
            allMethods.any { it.maxLocals > 0 } shouldBe true
        }

        test("filters out standard library dependencies") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allDeps = success.packages
                .flatMap { it.classes }
                .flatMap { success.outgoingOf(it) + success.incomingOf(it) }

            // No dependencies should reference java.* or kotlin.*
            allDeps.none { it.from.startsWith("java.") } shouldBe true
            allDeps.none { it.to.startsWith("java.") } shouldBe true
            allDeps.none { it.from.startsWith("kotlin.") } shouldBe true
            allDeps.none { it.to.startsWith("kotlin.") } shouldBe true
        }
    }

    context("error handling") {
        test("returns Failure for non-existent file") {
            val result = analyzer.analyze("/non/existent/file.jar")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
        }

        test("returns Failure for invalid file") {
            val result = analyzer.analyze("build.gradle.kts")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
        }
    }

    context("inner class handling") {
        test("anonymous classes are not counted as separate classes") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allClassNames = success.packages
                .flatMap { it.classes }
                .map { it.name }

            // No class name should end with $1, $2 etc. (anonymous class pattern)
            allClassNames.none { it.matches(Regex(".*\\$\\d+$")) } shouldBe true
        }
    }

    context("domain model population") {
        test("Package.instability is calculable") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packages.forEach { pkg ->
                // instability should be a number (even if NaN for isolated packages)
                success.valuesOf(pkg)[MetricMetadata.INSTABILITY_PKG]
                // Just accessing it should not throw
            }
        }

        test("dependencies have valid DependencyType") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allDeps = success.packages
                .flatMap { it.classes }
                .flatMap { success.outgoingOf(it) + success.incomingOf(it) }

            allDeps.forEach { dep ->
                dep.type shouldNotBe null
                // type should be one of the enum values
                com.github.chriskn.jarlens.model.code.DependencyType.values().contains(dep.type) shouldBe true
            }
        }
    }
})
