package com.github.chriskn.jarlens

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

/**
 * Manual test to generate an HTML report for graph visualization verification.
 *
 * Run this test to generate a report using the project's own JAR:
 * ```
 * ./gradlew test --tests "com.github.chriskn.jarlens.ManualGraphTest"
 * ```
 *
 * The report will be generated at: build/test-results/report.html
 */
class ManualGraphTest : FunSpec({

    test("generateTestReport") {
        val jarPath = JarFixture.JAR_PATH

        println("Analyzing JAR: $jarPath")

        // Analyze packages - this returns AnalysisResult.Success
        val analyzer = JarAnalyzer()
        val result = analyzer.analyze(jarPath)

        require(result is AnalysisResult.Success) { "Failed to analyze JAR" }

        // Generate HTML report
        val outputDir = "build/test-results"
        HtmlReportGenerator().generate(result, outputDir)

        println("\n" + "=".repeat(60))
        println("✓ Report generated successfully!")
        println("=".repeat(60))
        println("Location: $outputDir/report.html")
        println()
        println("Statistics:")
        println("  - Packages: ${result.packages.size}")
        println("  - Classes: ${result.packages.sumOf { it.classes.size }}")
        println("  - Cycles: ${result.cycles.size}")
        println()
        println("Open the file in your browser to verify:")
        println("  1. Package graph renders with nodes and edges")
        println("  2. Top 5 coupled packages are highlighted (larger, coral)")
        println("  3. Cycle edges are red (if any)")
        println("  4. Click package nodes to drill down to classes")
        println("  5. Use 'Back to Packages' button to return")
        println("  6. Move coupling threshold slider to filter")
        println("  7. Hover over nodes to see highlighting")
        println("=".repeat(60))

        // Verify the file was created
        File(outputDir, "report.html").exists() shouldBe true
    }
})
