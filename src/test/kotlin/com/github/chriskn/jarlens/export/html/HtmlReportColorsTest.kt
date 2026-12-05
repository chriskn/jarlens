package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.reportHtml
import com.github.chriskn.jarlens.testdata.tightClassCohesion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The color classes of the metric cells in the HTML report. */
class HtmlReportColorsTest : FunSpec({
    val generator = HtmlReportGenerator()

    context("metric color coding") {

        test("high instability (>0.7) uses metric-high class") {
            val cls = createClassWithDependencies(
                name = "com.example.Unstable",
                incoming = 2,
                outgoing = 8 // Instability = 0.8
            )
            val pkg = createPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "metric-high"
        }

        test("low instability (<0.3) uses metric-low class") {
            val cls = createClassWithDependencies(
                name = "com.example.Stable",
                incoming = 8,
                outgoing = 2 // Instability = 0.2
            )
            val pkg = createPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "metric-low"
        }

        test("medium instability uses metric-medium class") {
            val cls = createClassWithDependencies(
                name = "com.example.Medium",
                incoming = 5,
                outgoing = 5 // Instability = 0.5
            )
            val pkg = createPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "metric-medium"
        }

        // TCC's scale is inverted: a class with TCC in [0.2, 0.5) is medium (orange), not low (green).
        test("TCC below 0.2 uses metric-high (low cohesion is bad)") {
            // 4 methods, each touching its own field: 0 of 6 pairs share a field, TCC = 0.0
            val result = analysisResultOf(classWithTcc(connectedPairs = 0))

            val html = generator.reportHtml(result)

            tccCssClass(html) shouldBe "metric-high"
        }

        test("TCC between 0.2 and 0.5 uses metric-medium") {
            // 4 methods, two disjoint pairs each sharing one field: 2 of 6 pairs, TCC = 0.333
            val result = analysisResultOf(classWithTcc(connectedPairs = 2))

            val html = generator.reportHtml(result)

            tccCssClass(html) shouldBe "metric-medium"
        }

        test("TCC at or above 0.5 uses metric-low (high cohesion is good)") {
            // 4 methods, one field shared by three of them plus one more connected pair:
            // 4 of 6 pairs, TCC = 0.667
            val result = analysisResultOf(classWithTcc(connectedPairs = 4))

            val html = generator.reportHtml(result)

            tccCssClass(html) shouldBe "metric-low"
        }

        test("undefined TCC (no instance fields) uses metric-na") {
            val noInstanceState = classWithTcc(connectedPairs = 0).copy(fields = emptyList())
            noInstanceState.tightClassCohesion.isNaN() shouldBe true

            val html = generator.reportHtml(analysisResultOf(noInstanceState))

            tccCssClass(html) shouldBe "metric-na"
        }
    }
})
