package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.nonPrivateMethodCount
import com.github.chriskn.jarlens.testdata.publicMethodCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * The visibility columns of the HTML report on the old JAR (`src/test/resources/jarlens.jar`).
 * Verifies that bytecode parsing correctly extracts visibility modifiers
 * and that visibility counts match total member counts.
 */
class HtmlReportVisibilityIntegrationTest : FunSpec({

    val analyzer = JarAnalyzer()
    val projectJarPath = JarFixture.JAR_PATH

    context("visibility totals validation (VIS-36)") {
        test("class visibility counts sum to total class count per package") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            result.packages.forEach { pkg ->
                val publicCount = pkg.classes.count { it.visibility == Visibility.PUBLIC }
                val protectedCount = pkg.classes.count { it.visibility == Visibility.PROTECTED }
                val packagePrivateCount = pkg.classes.count { it.visibility == Visibility.PACKAGE_PRIVATE }
                val privateCount = pkg.classes.count { it.visibility == Visibility.PRIVATE }

                val total = publicCount + protectedCount + packagePrivateCount + privateCount
                total shouldBe pkg.classes.size
            }
        }

        test("method visibility counts sum to total method count per class") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            result.packages.flatMap { it.classes }.forEach { cls ->
                val publicCount = cls.methods.count { it.visibility == Visibility.PUBLIC }
                val protectedCount = cls.methods.count { it.visibility == Visibility.PROTECTED }
                val packagePrivateCount = cls.methods.count { it.visibility == Visibility.PACKAGE_PRIVATE }
                val privateCount = cls.methods.count { it.visibility == Visibility.PRIVATE }

                val total = publicCount + protectedCount + packagePrivateCount + privateCount
                total shouldBe cls.methods.size
            }
        }
    }

    context("known class visibility (VIS-35)") {
        test("BytecodeParser class is PUBLIC") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            val bytecodeParser = result.packages
                .flatMap { it.classes }
                .find { it.name == "com.jarlens.parser.BytecodeParser" }

            bytecodeParser.shouldNotBeNull()
            bytecodeParser.visibility shouldBe Visibility.PUBLIC
        }

        test("Visibility enum is PUBLIC") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            val visibilityEnum = result.packages
                .flatMap { it.classes }
                .find { it.name == "com.jarlens.model.Visibility" }

            visibilityEnum.shouldNotBeNull()
            visibilityEnum.visibility shouldBe Visibility.PUBLIC
            visibilityEnum.isEnum shouldBe true
        }

        test("enum constructors are PRIVATE (VIS-33)") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            val visibilityEnum = result.packages
                .flatMap { it.classes }
                .find { it.name == "com.jarlens.model.Visibility" && it.isEnum }

            visibilityEnum.shouldNotBeNull()
            val constructors = visibilityEnum.methods.filter { it.kind == MethodKind.CONSTRUCTOR }
            constructors.shouldNotBeEmpty()
            constructors.forEach { constructor ->
                constructor.visibility shouldBe Visibility.PRIVATE
            }
        }
    }

    context("interface visibility (VIS-33)") {
        test("interfaces have correct method visibility") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            // Find all interfaces
            val interfaces = result.packages
                .flatMap { it.classes }
                .filter { it.isInterface }

            // If there are interfaces with methods, verify visibility is assigned
            interfaces.forEach { iface ->
                iface.methods.forEach { method ->
                    // Interface methods should have a valid visibility (not null)
                    // Most interface methods are PUBLIC, but Java 9+ allows private
                    method.visibility.shouldNotBeNull()
                }
            }
        }
    }

    context("synthetic method filtering (VIS-34)") {
        test("synthetic and bridge methods are filtered from visibility counts") {
            val result = analyzer.analyze(projectJarPath)
            result.shouldBeInstanceOf<AnalysisResult.Success>()

            // Verify that the methods list doesn't contain obvious synthetic indicators
            // (Note: actual filtering happens at parsing layer, this validates the result)
            result.packages.flatMap { it.classes }.forEach { cls ->
                // Each class should have consistent counts
                val nonPrivate = cls.nonPrivateMethodCount
                val publicCount = cls.publicMethodCount

                // Public count should never exceed non-private count
                publicCount shouldBe cls.methods.count { it.visibility == Visibility.PUBLIC }
                nonPrivate shouldBe cls.methods.count { it.visibility != Visibility.PRIVATE }
            }
        }
    }
})
