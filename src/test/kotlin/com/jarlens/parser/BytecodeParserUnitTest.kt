package com.jarlens.parser

import com.jarlens.JarFixture
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BytecodeParserUnitTest : FunSpec({
    val parser = BytecodeParser()

    context("Error handling") {
        test("returns Failure for non-existent JAR file") {
            val result = parser.parseJar("non-existent-file.jar")

            result.shouldBeInstanceOf<ParseResult.Failure>()
            val failure = result
            failure.error shouldBe "Failed to read JAR file: non-existent-file.jar"
        }

        test("returns Failure for invalid JAR file") {
            // Create a temp file with invalid content
            val tempFile = File.createTempFile("invalid", ".jar")
            try {
                tempFile.writeText("This is not a valid JAR file")

                val result = parser.parseJar(tempFile.absolutePath)

                result.shouldBeInstanceOf<ParseResult.Failure>()
                result.error.contains("Failed to read JAR") shouldBe true
            } finally {
                tempFile.delete()
            }
        }

        test("returns Failure for directory instead of JAR") {
            val tempDir = Files.createTempDirectory("test-dir").toFile()
            try {
                val result = parser.parseJar(tempDir.absolutePath)

                result.shouldBeInstanceOf<ParseResult.Failure>()
            } finally {
                tempDir.delete()
            }
        }

        test("returns Failure for empty JAR file") {
            val tempFile = File.createTempFile("empty", ".jar")
            try {
                // Create an empty ZIP/JAR file
                ZipOutputStream(tempFile.outputStream()).use { }

                val result = parser.parseJar(tempFile.absolutePath)

                // Empty JAR should still parse successfully, just with no packages
                result.shouldBeInstanceOf<ParseResult.Success>()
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

                val result = parser.parseJar(tempFile.absolutePath)

                result.shouldBeInstanceOf<ParseResult.Success>()
                result.packages.size shouldBe 0
                result.warnings.size shouldBe 1
                result.warnings.first().contains("com/example/Corrupt.class") shouldBe true
            } finally {
                tempFile.delete()
            }
        }
    }

    context("Class filtering") {
        test("filters out module-info classes") {
            // This is tested indirectly through integration tests
            // Module-info.class files should be skipped during parsing
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                // Verify no class named module-info
                val hasModuleInfo = result.packages
                    .flatMap { it.classes }
                    .any { it.name.contains("module-info") }
                hasModuleInfo shouldBe false
            }
        }

        test("filters out anonymous inner classes") {
            // Anonymous classes should be filtered during parsing
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                // Check that no classes have names like Class$1, Class$2, etc.
                val hasAnonymous = result.packages
                    .flatMap { it.classes }
                    .any { it.name.matches(Regex(".*\\$\\d+$")) }
                // Anonymous classes should be filtered
                hasAnonymous shouldBe false
            }
        }
    }

    context("Package organization") {
        test("groups classes by package correctly") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                // Each class in a package should have a name starting with the package name
                result.packages.forEach { pkg ->
                    pkg.classes.forEach { cls ->
                        cls.name.startsWith(pkg.name) shouldBe true
                    }
                }
            }
        }

        test("handles default package") {
            // Classes in default package (no dots in name) should be in "" package
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                val defaultPackage = result.packages.find { it.name == "" }
                // Modern projects typically don't have default package classes
                // but the parser should handle them if they exist
                if (defaultPackage != null) {
                    defaultPackage.classes.forEach { cls ->
                        cls.name.contains(".") shouldBe false
                    }
                }
            }
        }
    }

    context("Dependency tracking") {
        test("bidirectional dependencies are consistent") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                val classMap = result.packages
                    .flatMap { it.classes }
                    .associateBy { it.name }

                // For each outgoing dependency, verify the target has incoming
                result.packages.flatMap { it.classes }.forEach { cls ->
                    cls.outgoingDependencies.forEach { dep ->
                        val target = classMap[dep.to]
                        if (target != null) {
                            // Target should have this class in its incoming dependencies
                            val hasIncoming = target.incomingDependencies.any {
                                it.from == cls.name && it.to == dep.to
                            }
                            hasIncoming shouldBe true
                        }
                    }
                }
            }
        }

        test("excludes external library dependencies") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                val internalClasses = result.packages
                    .flatMap { it.classes }
                    .map { it.name }
                    .toSet()

                // All dependencies should point to internal classes
                result.packages.flatMap { it.classes }.forEach { cls ->
                    cls.outgoingDependencies.forEach { dep ->
                        internalClasses.contains(dep.to) shouldBe true
                    }
                    cls.incomingDependencies.forEach { dep ->
                        internalClasses.contains(dep.from) shouldBe true
                    }
                }
            }
        }
    }

    context("Constructor handling") {
        // CycleDetector has exactly one user-defined non-synthetic constructor: public void <init>()
        val cycleDetectorName = "com.jarlens.analyzer.CycleDetector"

        test("non-synthetic constructor is included in class methods list") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val cls = result.packages.flatMap { it.classes }.find { it.name == cycleDetectorName }
            cls shouldNotBe null
            val hasConstructor = cls!!.methods.any { it.name == "<init>" }
            hasConstructor shouldBe true
        }

        test("non-synthetic constructor is counted in publicMethodCount") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val cls = result.packages.flatMap { it.classes }.find { it.name == cycleDetectorName }
            cls shouldNotBe null
            // CycleDetector has detectCycles() (public) + public <init>() → NPM = 2
            cls!!.publicMethodCount shouldBe 2
        }

        test("synthetic Kotlin default-parameter constructors are excluded") {
            // ViolationThresholds data class generates a synthetic <init> with DefaultConstructorMarker
            val result = parser.parseJar(JarFixture.JAR_PATH)

            result.shouldBeInstanceOf<ParseResult.Success>()
            val cls = result.packages.flatMap { it.classes }
                .find { it.name == "com.jarlens.analyzer.ViolationThresholds" }
            cls shouldNotBe null
            val syntheticConstructors = cls!!.methods.filter { method ->
                method.name == "<init>" &&
                    method.descriptor.contains("DefaultConstructorMarker")
            }
            syntheticConstructors shouldBe emptyList()
        }
    }

    context("Method call enrichment") {
        test("at least some methods have call relationships") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                val allMethods = result.packages
                    .flatMap { it.classes }
                    .flatMap { it.methods }

                // At least some methods should have outgoing or incoming calls
                val methodsWithCalls = allMethods.filter {
                    it.outgoingCalls.isNotEmpty() || it.incomingCalls.isNotEmpty()
                }
                // Not all methods have calls (e.g., simple getters, setters, data class methods)
                // but there should be many that do
                methodsWithCalls.isNotEmpty() shouldBe true
                // At least 30% of methods should have some call relationships
                val percentage = methodsWithCalls.size.toDouble() / allMethods.size
                (percentage > 0.3) shouldBe true
            }
        }

        test("method calls are bidirectional") {
            val result = parser.parseJar(JarFixture.JAR_PATH)

            if (result is ParseResult.Success) {
                // Build a map of all methods
                val methodMap = mutableMapOf<String, com.jarlens.model.Method>()
                result.packages.forEach { pkg ->
                    pkg.classes.forEach { cls ->
                        cls.methods.forEach { method ->
                            val key = "${cls.name}#${method.signature}"
                            methodMap[key] = method
                        }
                    }
                }

                // Verify bidirectional consistency
                methodMap.forEach { (key, method) ->
                    method.outgoingCalls.forEach { call ->
                        val targetKey = "${call.toClass}#${call.toMethod}"
                        val targetMethod = methodMap[targetKey]
                        if (targetMethod != null) {
                            // Target should have this call in incoming
                            val hasIncoming = targetMethod.incomingCalls.any {
                                it.fromClass == call.fromClass &&
                                    it.fromMethod == call.fromMethod &&
                                    it.toClass == call.toClass &&
                                    it.toMethod == call.toMethod
                            }
                            hasIncoming shouldBe true
                        }
                    }
                }
            }
        }
    }
})
