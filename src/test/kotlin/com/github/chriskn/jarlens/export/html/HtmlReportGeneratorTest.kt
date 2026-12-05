package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.testdata.aPackageDependency
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.reportHtml
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import kotlin.io.path.createTempDirectory

/** The single-file HTML report: its structure, the summary cards, the data it embeds and the file it writes. */
class HtmlReportGeneratorTest : FunSpec({
    val generator = HtmlReportGenerator()

    context("HTML structure") {

        test("contains DOCTYPE and html tags") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "<!DOCTYPE html>"
            html shouldContain "<html>"
            html shouldContain "</html>"
        }

        test("meta charset UTF-8 present") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "<meta charset=\"UTF-8\">"
        }

        test("contains embedded CSS styles") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "<style>"
            html shouldContain "font-family:"
            html shouldContain ".package-row"
            html shouldContain ".metric-high"
            html shouldContain "</style>"
        }

        test("contains inline JavaScript") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "<script"
            html shouldContain "unifiedGraphData"
            html shouldContain "function escapeRegex"
            html shouldContain "</script>"
        }

        test("no external resource references") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Should not link to external CSS, but JS libraries loaded from CDN
            html shouldNotContain "<link"
            html shouldNotContain "href=\"http"
            // Cytoscape is loaded from CDN, so we expect script src
            html shouldContain "src=\"https"
        }
    }

    context("summary cards") {

        test("show correct package count") {
            val pkg1 = createPackage("com.example.a", emptyList())
            val pkg2 = createPackage("com.example.b", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain ">2<" // Package count in summary card
            html shouldContain "Packages"
        }

        test("show correct class count") {
            val cls1 = createClass("com.example.ClassA")
            val cls2 = createClass("com.example.ClassB")
            val cls3 = createClass("com.example.ClassC")
            val pkg = createPackage("com.example", listOf(cls1, cls2, cls3))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain ">3<" // Class count in summary card
            html shouldContain "Classes"
        }

        test("show correct cycle count") {
            val result = anAnalysisResult(
                packages = listOf(createPackage("com.example", emptyList())),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.a", "com.b", "com.a"),
                    listOf("com.x", "com.y", "com.z", "com.x")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain ">2<" // Cycle count in summary card
            html shouldContain "Cycles Detected"
        }
    }

    context("cycle warnings") {

        test("cycle warning section appears when cycles exist") {
            val result = anAnalysisResult(
                packages = listOf(createPackage("com.example", emptyList())),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.a", "com.b", "com.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "warning"
            html shouldContain "Dependency Cycles Detected"
            html shouldContain "com.a → com.b → com.a"
        }

        test("a package and a class in more than three cycles show how many more the tooltip leaves out") {
            val packages = listOf(createPackage("com.a", listOf(createClass("com.a.A"))))
            val result = anAnalysisResult(
                packages = packages,
                cycles = (1..5).map { listOf("com.a", "com.p$it", "com.a") },
                classCycles = (1..5).map { listOf("com.a.A", "com.a.B$it", "com.a.A") }
            )

            val html = generator.reportHtml(result)

            html shouldContain "; ... and 2 more cycles"
        }

        test("no cycle section when no cycles") {
            val result = createSimpleAnalysisResult()

            val html = generator.reportHtml(result)

            html shouldNotContain "Dependency Cycles Detected"
        }

        test("multiple cycles displayed") {
            val result = anAnalysisResult(
                packages = listOf(createPackage("com.example", emptyList())),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.a", "com.b", "com.a"),
                    listOf("com.x", "com.y", "com.z", "com.x")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "com.a → com.b → com.a"
            html shouldContain "com.x → com.y → com.z → com.x"
        }
    }

    context("JavaScript data embedding") {

        test("unified graph includes class nodes") {
            val cls = createClassWithDependencies(
                name = "com.example.ClassA",
                incoming = 2,
                outgoing = 3,
                methodCount = 5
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

            // Verify unified graph JSON includes class nodes
            html shouldContain "\"id\":\"com.example.ClassA\""
            html shouldContain "\"coupling\":5"
            html shouldContain "\"level\":1"
        }

        test("isolated class has zero coupling") {
            val cls = createClass("com.example.Isolated") // No dependencies -> 0 coupling
            val pkg = createPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Isolated class should have coupling:0
            html shouldContain "\"id\":\"com.example.Isolated\""
            html shouldContain "\"coupling\":0"
        }

        test("class with dependencies has correct coupling") {
            val cls = createClassWithDependencies(
                name = "com.example.ClassA",
                incoming = 3,
                outgoing = 6 // Total coupling = 9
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

            // Should contain total coupling
            html shouldContain "\"id\":\"com.example.ClassA\""
            html shouldContain "\"coupling\":9"
        }
    }

    context("file I/O") {

        test("file written with correct UTF-8 encoding") {
            val tempDir = createTempDirectory("html-test").toFile()
            val outputFile = File(tempDir, "report.html")

            try {
                val result = createSimpleAnalysisResult()
                generator.generate(result, tempDir.absolutePath)

                outputFile.exists() shouldBe true
                val content = outputFile.readText(Charsets.UTF_8)
                content shouldContain "<!DOCTYPE html>"
                content shouldContain "charset=\"UTF-8\""
            } finally {
                outputFile.delete()
                tempDir.delete()
            }
        }

        test("HTML file can be read back and contains expected elements") {
            val tempDir = createTempDirectory("html-test").toFile()
            val outputFile = File(tempDir, "report.html")

            try {
                val pkg = createPackage("com.example.service", listOf(createClass("com.example.Service")))
                val result = anAnalysisResult(
                    packages = listOf(pkg),
                    packageDependencies = emptyList(),
                    cycles = emptyList(),
                    classCycles = emptyList(),
                    packageMetrics = emptyMap()
                )

                generator.generate(result, tempDir.absolutePath)

                val content = outputFile.readText(Charsets.UTF_8)
                content shouldContain "com.example.service"
                content shouldContain "com.example.Service"
                content shouldContain "<style>"
                content shouldContain "<script"
            } finally {
                outputFile.delete()
                tempDir.delete()
            }
        }
    }

    context("integration tests") {

        test("generate complete report from multi-package analysis") {
            val cls1 = createClassWithDependencies("com.example.service.UserService", incoming = 5, outgoing = 3)
            val cls2 = createClassWithDependencies("com.example.service.AuthService", incoming = 2, outgoing = 6)
            val cls3 = createClassWithDependencies("com.example.repo.UserRepository", incoming = 3, outgoing = 1)

            val pkg1 = createPackage("com.example.service", listOf(cls1, cls2))
            val pkg2 = createPackage("com.example.repo", listOf(cls3))

            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.service", "com.example.repo", 2)
                ),
                cycles = listOf(listOf("com.example.service", "com.example.repo", "com.example.service")),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Verify all packages
            html shouldContain "com.example.service"
            html shouldContain "com.example.repo"

            // Verify all classes in embedded data
            html shouldContain "com.example.service.UserService"
            html shouldContain "com.example.service.AuthService"
            html shouldContain "com.example.repo.UserRepository"

            // Verify cycle
            html shouldContain "com.example.service → com.example.repo → com.example.service"

            // Verify summary
            html shouldContain ">2<" // 2 packages
            html shouldContain ">3<" // 3 classes
            html shouldContain ">1<" // 1 cycle
        }
    }
})
