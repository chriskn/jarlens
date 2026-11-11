package com.jarlens.parser

import com.jarlens.JarFixture
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf

class BytecodeParserTest : FunSpec({

    val parser = BytecodeParser()

    val projectJarPath = JarFixture.JAR_PATH

    context("parsing project JAR") {
        test("returns Success with non-empty packages") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result
            success.packages.shouldNotBeEmpty()
        }

        test("extracts com.jarlens package") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            val jouplinkPackages = success.packages.filter {
                it.name.startsWith("com.jarlens")
            }
            jouplinkPackages.shouldNotBeEmpty()
        }

        test("extracts classes with methods") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }
            allClasses.shouldNotBeEmpty()

            // At least some classes should have methods
            allClasses.any { it.methods.isNotEmpty() } shouldBe true
        }

        test("populates bidirectional dependencies") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }

            // Find a class with dependencies (e.g., Class depends on Method)
            val classesWithDeps = allClasses.filter {
                it.outgoingDependencies.isNotEmpty() || it.incomingDependencies.isNotEmpty()
            }
            // There should be some internal dependencies in the project
            classesWithDeps.shouldNotBeEmpty()
        }

        test("method signatures include descriptors") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.shouldNotBeEmpty()
            allMethods.all { it.descriptor.isNotEmpty() } shouldBe true
        }

        test("methods have non-negative maxStack and maxLocals") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.all { it.maxStack >= 0 } shouldBe true
            allMethods.all { it.maxLocals >= 0 } shouldBe true
        }

        test("some methods have maxStack greater than zero") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            // Any non-trivial method body pushes at least one value onto the stack
            allMethods.any { it.maxStack > 0 } shouldBe true
        }

        test("some methods have maxLocals greater than zero") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val allMethods = result.packages.flatMap { it.classes }.flatMap { it.methods }

            // Instance methods always have at least slot 0 reserved for 'this'
            allMethods.any { it.maxLocals > 0 } shouldBe true
        }

        test("filters out standard library dependencies") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            val allDeps = success.packages
                .flatMap { it.classes }
                .flatMap { it.outgoingDependencies + it.incomingDependencies }

            // No dependencies should reference java.* or kotlin.*
            allDeps.none { it.from.startsWith("java.") } shouldBe true
            allDeps.none { it.to.startsWith("java.") } shouldBe true
            allDeps.none { it.from.startsWith("kotlin.") } shouldBe true
            allDeps.none { it.to.startsWith("kotlin.") } shouldBe true
        }
    }

    context("error handling") {
        test("returns Failure for non-existent file") {
            val result = parser.parseJar("/non/existent/file.jar")

            result.shouldBeInstanceOf<ParseResult.Failure>()
        }

        test("returns Failure for invalid file") {
            val result = parser.parseJar("build.gradle.kts")

            result.shouldBeInstanceOf<ParseResult.Failure>()
        }
    }

    context("inner class handling") {
        test("anonymous classes are not counted as separate classes") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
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
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            success.packages.forEach { pkg ->
                // instability should be a number (even if NaN for isolated packages)
                val instability = pkg.instability
                // Just accessing it should not throw
            }
        }

        test("dependencies have valid DependencyType") {
            val result = parser.parseJar(projectJarPath)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val success = result

            val allDeps = success.packages
                .flatMap { it.classes }
                .flatMap { it.outgoingDependencies + it.incomingDependencies }

            allDeps.forEach { dep ->
                dep.type shouldNotBe null
                // type should be one of the enum values
                com.jarlens.model.DependencyType.values().contains(dep.type) shouldBe true
            }
        }
    }
})
