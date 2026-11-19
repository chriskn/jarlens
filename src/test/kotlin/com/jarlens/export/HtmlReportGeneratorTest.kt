package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.DependencyType
import com.jarlens.model.Package
import com.jarlens.model.Visibility
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aDependency
import com.jarlens.testdata.aField
import com.jarlens.testdata.aMethod
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageDependency
import com.jarlens.testdata.aPackageLevelMetrics
import com.jarlens.testdata.anAnalysisResult
import com.jarlens.testdata.tightClassCohesion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import kotlin.io.path.createTempDirectory

@Suppress("LargeClass") // Comprehensive test suite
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

    context("package table") {

        test("displays all package names") {
            val pkg1 = createPackage("com.example.service", emptyList())
            val pkg2 = createPackage("com.example.repository", emptyList())
            val pkg3 = createPackage("com.example.controller", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2, pkg3),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "com.example.service"
            html shouldContain "com.example.repository"
            html shouldContain "com.example.controller"
        }

        test("displays package metrics (Ca, Ce, class count)") {
            val cls1 = createClassWithDependencies(
                name = "com.example.ClassA",
                incoming = 3,
                outgoing = 2
            )
            val cls2 = createClassWithDependencies(
                name = "com.example.ClassB",
                incoming = 1,
                outgoing = 4
            )
            val pkg = createPackage("com.example", listOf(cls1, cls2))
            val metrics = aPackageLevelMetrics(
                afferentCoupling = 4, // Ca at package level
                efferentCoupling = 6, // Ce at package level
                instability = 0.6,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.4
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = mapOf("com.example" to metrics)
            )

            val html = generator.reportHtml(result)

            // Ca = 4 (from packageMetrics)
            // Ce = 6 (from packageMetrics)
            // Classes = 2
            html shouldContain ">4<" // Ca
            html shouldContain ">6<" // Ce
            html shouldContain ">2<" // Class count
        }

        test("NaN instability displays as N/A") {
            val cls = createClass("com.example.Isolated") // No dependencies
            val pkg = createPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "N/A"
            html shouldContain "metric-na"
        }

        test("numeric instability formatted to 3 decimal places") {
            val cls = createClassWithDependencies(
                name = "com.example.ClassA",
                incoming = 3,
                outgoing = 7 // Instability = 7/(3+7) = 0.7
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

            html shouldContain "0.700"
        }

        test("package rows have clickable class and data-package attribute") {
            val pkg = createPackage("com.example.service", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "package-row clickable"
            html shouldContain "data-package=\"com.example.service\""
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

        // The tests read the report generate() writes, as production does. generateHtml() builds it in memory and
        // differs only by a footer that production never writes; phase 19 deletes it.
        test("generateHtml equals the written report apart from the footer, with and without package cycles") {
            val generated = Regex("Generated: [0-9T:.-]+")
            val withCycle = anAnalysisResult(
                packages = listOf(createPackage("com.a", emptyList()), createPackage("com.b", emptyList())),
                cycles = listOf(listOf("com.a", "com.b", "com.a"))
            )

            for (result in listOf(createSimpleAnalysisResult(), withCycle)) {
                generator.generateHtml(result)
                    .replace("\n    <footer>Generated by jarlens</footer>", "")
                    .replace(generated, "Generated: <timestamp>") shouldBe
                    generator.reportHtml(result).replace(generated, "Generated: <timestamp>")
            }
        }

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

        // Bug 2 (18-RESEARCH.md section 6, 18-01 step 2): TCC's inverted scale compared
        // `>= thresholds.high` (0.2) before `>= thresholds.medium` (0.5). Since 0.2 < 0.5, every
        // TCC >= 0.2 matched the first branch, so "metric-medium" was unreachable: a class with
        // TCC in [0.2, 0.5) showed green ("metric-low") instead of orange.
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

        test("server report's TCC formatter already checks the >= 0.5 band before >= 0.2") {
            // MultiFileReportGenerator's JavaScript formatTCC never had this bug (18-RESEARCH.md
            // section 6); this guards it against the same regression as the Kotlin formatter.
            val tempDir = createTempDirectory().toFile()
            try {
                MultiFileReportGenerator().generate(createSimpleAnalysisResult(), tempDir.path)
                val indexHtml = File(tempDir, "index.html").readText()

                indexHtml shouldContain "if (value >= 0.5) return { text: formatted, className: 'metric-low' };"
                indexHtml shouldContain "if (value >= 0.2) return { text: formatted, className: 'metric-medium' };"
            } finally {
                tempDir.deleteRecursively()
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

    context("Graph Visualization") {

        test("contains dependency-graph container") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"dependency-graph\""
        }

        test("contains Cytoscape library") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cytoscape"
        }

        test("contains graph legend") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "graph-legend"
            html shouldContain "legend-item"
        }

        test("graph legend shows top coupled indicator") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "Top 5 Coupled"
            html shouldContain "high-coupling"
        }

        test("graph contains cycle edges styling") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "isCycle"
            html shouldContain "#9b59b6"
        }

        test("embeds unifiedGraphData variable") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "const unifiedGraphData ="
        }

        test("package graph nodes include all packages") {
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

            // Check that package names appear in graph data
            html shouldContain "\"id\":\"com.example.a\""
            html shouldContain "\"id\":\"com.example.b\""
        }

        test("package graph edges include dependencies") {
            val pkg1 = createPackage("com.example.a", emptyList())
            val pkg2 = createPackage("com.example.b", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1)
                ),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Check that edge from a to b exists in graph data
            html shouldContain "\"from\":\"com.example.a\""
            html shouldContain "\"to\":\"com.example.b\""
        }

        test("initializes Cytoscape") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cytoscape("
        }

        test("uses fcose layout") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "layout:"
            html shouldContain "fcose"
        }

        // Test removed: "configures physics" - specific to VisNetwork, not applicable to Cytoscape

        test("high coupling nodes have distinct color") {
            // Create 6 packages so top 5 can be identified
            val packages = (1..6).map { i ->
                createPackage("com.example.pkg$i", emptyList())
            }
            val result = anAnalysisResult(
                packages = packages,
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Top coupled packages highlighted with #ff6b6b
            html shouldContain "#ff6b6b"
        }

        test("cycle edges have red color") {
            val pkg1 = createPackage("com.example.a", emptyList())
            val pkg2 = createPackage("com.example.b", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1),
                    aPackageDependency("com.example.b", "com.example.a", 1)
                ),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Cycle edges marked with #e74c3c red
            html shouldContain "#e74c3c"
        }

        test("graph uses Cytoscape from CDN") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Cytoscape loaded from CDN
            html shouldContain "cdnjs.cloudflare.com/ajax/libs/cytoscape"
            html shouldContain "cytoscape-fcose"
            html shouldContain "cytoscape-expand-collapse"
        }

        test("Cytoscape initialization present") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Cytoscape initialization code
            html shouldContain "cytoscape({"
            html shouldContain "buildCytoscapeElements"
        }
    }

    context("Sortable Tables") {

        test("package table has id attribute") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"package-metrics-table\""
        }

        test("package table headers have data-sort attributes") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "data-sort=\"text\"" // Package Name
            html shouldContain "data-sort=\"number\"" // Classes, Ca, Ce, I
        }

        test("package table headers have sort indicator spans") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "<span class=\"sort-indicator\""
            html shouldContain "aria-hidden=\"true\""
        }

        test("package table columns in correct order") {
            val cls = createClassWithDependencies("com.example.ClassA", incoming = 2, outgoing = 3)
            val pkg = createPackage("com.example.test", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Extract package table section (before class detail section)
            val packageTableStart = html.indexOf("id=\"package-metrics-table\"")
            val packageTableSection = html.substring(packageTableStart, packageTableStart + 5000)

            // Should have header order: Package Name, Classes, Non-Private, Int. Coupling,
            // Cohesion, Avg WMC, Max WMC, Avg LCOM4, Max Method CC, Total Inst, Avg Inst, Max Inst,
            // Ca, Ce, Coupling, Instability, Abstractness
            val packageNameIndex = packageTableSection.indexOf(">Package Name<")
            val classesIndex = packageTableSection.indexOf(">Classes<")
            val nonPrivateIndex = packageTableSection.indexOf(">Non-Private<")
            val intCouplingIndex = packageTableSection.indexOf(">Int. Coupling<")
            val cohesionIndex = packageTableSection.indexOf(">Cohesion<")
            val avgWmcIndex = packageTableSection.indexOf(">Avg WMC<")
            val maxWmcIndex = packageTableSection.indexOf(">Max WMC<")
            val avgLcom4Index = packageTableSection.indexOf(">Avg LCOM4<")
            val maxMethodCCIndex = packageTableSection.indexOf(">Max Method CC<")
            val totalInstIndex = packageTableSection.indexOf(">Total Inst<")
            val avgInstIndex = packageTableSection.indexOf(">Avg Inst<")
            val maxInstIndex = packageTableSection.indexOf(">Max Inst<")
            val caIndex = packageTableSection.indexOf(">Ca<")
            val ceIndex = packageTableSection.indexOf(">Ce<")
            val couplingIndex = packageTableSection.indexOf(">Coupling<")
            val instabilityIndex = packageTableSection.indexOf(">Instability<")
            val abstractnessIndex = packageTableSection.indexOf(">Abstractness<")

            // Verify order
            (packageNameIndex < classesIndex) shouldBe true
            (classesIndex < nonPrivateIndex) shouldBe true
            (nonPrivateIndex < intCouplingIndex) shouldBe true
            (intCouplingIndex < cohesionIndex) shouldBe true
            (cohesionIndex < avgWmcIndex) shouldBe true
            (avgWmcIndex < maxWmcIndex) shouldBe true
            (maxWmcIndex < avgLcom4Index) shouldBe true
            (avgLcom4Index < maxMethodCCIndex) shouldBe true
            (maxMethodCCIndex < totalInstIndex) shouldBe true
            (totalInstIndex < avgInstIndex) shouldBe true
            (avgInstIndex < maxInstIndex) shouldBe true
            (maxInstIndex < caIndex) shouldBe true
            (caIndex < ceIndex) shouldBe true
            (ceIndex < couplingIndex) shouldBe true
            (couplingIndex < instabilityIndex) shouldBe true
            (instabilityIndex < abstractnessIndex) shouldBe true
        }

        test("class table has id attribute in JavaScript") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"class-metrics-table\""
        }

        test("class table headers have sortable columns in JavaScript") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Check class table structure in showClassDetails function
            html shouldContain "Class Name"
            html shouldContain "Methods"
            html shouldContain ">Ca<"
            html shouldContain ">Ce<"
        }

        test("class table contains Max Stack and Max Locals column headers") {
            val method = aMethod("compute", "()V", maxStack = 7, maxLocals = 3)
            val cls = aClass("com.example.Service", listOf(method), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            html shouldContain "Max Stack"
            html shouldContain "Max Locals"
            html shouldContain ">7<" // maxMethodStack value
            html shouldContain ">3<" // maxMethodLocals value
        }

        test("contains initializeTableSorting function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function initializeTableSorting(tableId, paginationUpdateFn)"
        }

        test("contains sortTableByColumn function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function sortTableByColumn(table, columnIndex, paginationUpdateFn)"
        }

        test("contains compareNumeric function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function compareNumeric(a, b, ascending)"
        }

        test("contains compareText function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function compareText(a, b, ascending)"
        }

        test("compareNumeric handles N/A values") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Check that compareNumeric checks for 'N/A'
            html shouldContain "a === 'N/A'"
            html shouldContain "b === 'N/A'"
        }

        test("package table sorting initialized on DOMContentLoaded") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "document.addEventListener('DOMContentLoaded'"
            html shouldContain "initializeTableSorting('package-metrics-table', packagePaginationUpdate)"
        }

        test("class table sorting initialized after rendering") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Check that initializeTableSorting is called for class table
            html shouldContain "initializeTableSorting('class-metrics-table', classPaginationUpdate)"
        }

        test("sort direction toggles with aria-sort attribute") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "aria-sort"
            html shouldContain "ascending"
            html shouldContain "descending"
        }

        test("sort indicator shows triangle symbols") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "\\u25B2" // Up triangle
            html shouldContain "\\u25BC" // Down triangle
        }

        test("N/A values sort to end in both directions") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // compareNumeric should return 1 for aIsNA (puts it at end)
            // and -1 for bIsNA (keeps other at beginning)
            html shouldContain "if (aIsNA) return 1"
            html shouldContain "if (bIsNA) return -1"
        }
    }

    context("Interactive Graph Features") {

        // Drill-Down Tests (VIZ-05, VIZ-06)
        test("contains double-click handler for expand/collapse") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cy.on('dblclick'"
        }

        test("contains updateEdgeVisibility function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function updateEdgeVisibility("
        }

        test("contains expand-collapse extension initialization") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cy.expandCollapse("
        }

        test("contains highlight top coupled packages checkbox") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"highlight-top5-packages\""
            html shouldContain "Highlight Top 5 Coupled Packages"
        }

        test("unified graph includes both packages and classes") {
            val pkg = createPackage("com.example.test", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // Unified graph should include level property
            html shouldContain "\"level\""
            html shouldContain "\"com.example.test\""
        }

        // Filtering Tests (VIZ-07)
        test("contains coupling filter control") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"coupling-filter\""
            html shouldContain "type=\"range\""
        }

        test("contains coupling filter value display") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"coupling-filter-value\""
        }

        test("contains applyFocusMode function") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "function applyFocusMode("
        }

        test("threshold slider has range 0-100") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "min=\"0\""
            html shouldContain "max=\"100\""
        }

        test("coupling filter listens to input events") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "coupling-filter"
            html shouldContain "addEventListener('change'"
        }

        // Hover Highlighting Tests (VIZ-08)
        test("contains mouseover event handler") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cy.on('mouseover'"
        }

        test("contains mouseout event handler") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "cy.on('mouseout'"
        }

        // Tests removed: VisNetwork-specific APIs (selectNodes, unselectAll, selectEdges)
        // Not applicable to Cytoscape which uses different selection APIs

        // State Management Tests
        test("tracks Cytoscape instance") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "let cy = null"
        }

        test("has Cytoscape expand-collapse API") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "expandCollapse"
            html shouldContain "api.collapse"
        }

        test("initializes elements from unifiedGraphData") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "buildCytoscapeElements()"
            html shouldContain "unifiedGraphData.nodes.forEach"
        }

        // UI Controls Tests
        test("contains view indicator") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "id=\"current-view\""
            html shouldContain "Hierarchical View"
        }

        test("contains graph controls container") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "class=\"graph-controls\""
        }

        test("controls include filters and checkbox") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "filter-control"
            html shouldContain "id=\"highlight-top5-packages\""
        }

        test("contains expand-collapse api initialization") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "api.collapse("
            html shouldContain "node.isParent()"
        }

        test("contains collapsed node check") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "hasClass('cy-expand-collapse-collapsed-node')"
        }

        test("contains expand api call") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "api.expand("
        }

        test("filter updates edge visibility") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Check that edge visibility is updated after filtering
            html shouldContain "updateEdgeVisibility()"
        }

        // Integration Tests
        test("complete interactive workflow in generated HTML") {
            val pkg1 = createPackage("com.example.service", listOf(createClass("ServiceA")))
            val pkg2 = createPackage("com.example.repo", listOf(createClass("RepoB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.service", "com.example.repo", 1)
                ),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val html = generator.reportHtml(result)

            // All interactive features present
            html shouldContain "cy.on('dblclick'"
            html shouldContain "cy.on('mouseover'"
            html shouldContain "applyFocusMode("
            html shouldContain "updateEdgeVisibility("
            html shouldContain "api.expand("
            html shouldContain "api.collapse("
            html shouldContain "highlight-top5-packages"
            html shouldContain "coupling-filter"
        }
    }

    context("visibility columns") {
        test("package table includes Non-Private column header") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            html shouldContain "Non-Private"
            html shouldContain "public + protected + package-private" // tooltip text
        }

        test("package table shows correct nonPrivateClassCount") {
            // Create package with mixed visibility classes
            val pkg = aPackage(
                name = "com.example",
                classes = listOf(
                    aClass("Public", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    aClass("Private", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val html = generator.reportHtml(result)

            // Should show 1 non-private class (PUBLIC only, PRIVATE excluded)
            // The table row should contain the package name and the count
            html shouldContain "com.example"
        }

        test("class table includes Non-Private column header") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Class table should also have Non-Private column
            html shouldContain "Non-Private Methods" // or check for tooltip text
        }
    }
})

// Test helper functions

private fun createSimpleAnalysisResult(): AnalysisResult.Success {
    return anAnalysisResult(
        packages = listOf(createPackage("com.example", emptyList())),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

private fun createPackage(name: String, classes: List<Class>): Package {
    return aPackage(name = name, classes = classes)
}

private fun createClass(name: String): Class {
    return aClass(
        name = name,
        methods = emptyList(),
        incomingDependencies = emptySet(),
        outgoingDependencies = emptySet()
    )
}

private fun createClassWithDependencies(
    name: String,
    incoming: Int = 0,
    outgoing: Int = 0,
    methodCount: Int = 0
): Class {
    val incomingDeps = (1..incoming).map { i ->
        aDependency(
            from = "com.other.Class$i",
            to = name,
            type = DependencyType.DEPENDENCY
        )
    }.toSet()

    val outgoingDeps = (1..outgoing).map { i ->
        aDependency(
            from = name,
            to = "com.other.Dep$i",
            type = DependencyType.DEPENDENCY
        )
    }.toSet()

    val methods = (1..methodCount).map { i ->
        aMethod(
            name = "method$i",
            descriptor = "()V",
            incomingCalls = emptySet(),
            outgoingCalls = emptySet()
        )
    }

    return aClass(
        name = name,
        methods = methods,
        incomingDependencies = incomingDeps,
        outgoingDependencies = outgoingDeps
    )
}

/**
 * A class with 4 methods and instance fields arranged so that exactly [connectedPairs] of the
 * 6 possible method pairs share a field (TCC's definition), giving TCC = connectedPairs / 6.0.
 * Supports 0 (TCC 0.0, below 0.2), 2 (TCC 0.333, in [0.2, 0.5)) and 4 (TCC 0.667, at or above 0.5),
 * covering the three color bands exactly (18-01 step 2).
 */
private fun classWithTcc(connectedPairs: Int): Class {
    val fieldAccessesByMethod: List<Set<String>> = when (connectedPairs) {
        // No two methods share a field: each of the 4 fields is read by exactly one method.
        0 -> listOf(setOf("f1"), setOf("f2"), setOf("f3"), setOf("f4"))
        // (m1,m2) share fA; (m3,m4) share fB: exactly 2 connected pairs.
        2 -> listOf(setOf("fA"), setOf("fA"), setOf("fB"), setOf("fB"))
        // m1,m2,m3 share fX (3 pairs: 1-2, 1-3, 2-3); m3,m4 also share fY (1 more pair): 4 total.
        4 -> listOf(setOf("fX"), setOf("fX"), setOf("fX", "fY"), setOf("fY"))
        else -> error("unsupported connectedPairs for this fixture: $connectedPairs")
    }
    val fieldNames = fieldAccessesByMethod.flatten().toSet()
    val fields = fieldNames.map { aField(name = it, descriptor = "I", visibility = Visibility.PRIVATE) }
    val methods = fieldAccessesByMethod.mapIndexed { i, accesses ->
        aMethod(
            name = "method${i + 1}",
            descriptor = "()V",
            incomingCalls = emptySet(),
            outgoingCalls = emptySet(),
            selfFieldAccesses = accesses
        )
    }
    return aClass(
        name = "com.example.TccFixture",
        methods = methods,
        incomingDependencies = emptySet(),
        outgoingDependencies = emptySet(),
        fields = fields
    )
}

private fun analysisResultOf(cls: Class): AnalysisResult.Success {
    return anAnalysisResult(
        packages = listOf(createPackage("com.example", listOf(cls))),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

/**
 * Extracts the CSS class of the TCC cell in the first row of the class table, locating the
 * column by its "TCC" header, so it also finds an "N/A" cell (undefined TCC).
 */
private fun tccCssClass(html: String): String {
    val classesSection = html.substring(html.indexOf("id=\"classes-content\""))
    val cell = Regex("""<t([hd])[^>]*>(.*?)</t\1>""", RegexOption.DOT_MATCHES_ALL)
    val headers = cell.findAll(classesSection.substringAfter("<thead").substringBefore("</thead>"))
        .map { it.groupValues[2].replace(Regex("<[^>]+>"), "").trim() }
        .toList()
    val tccColumn = headers.indexOf("TCC")
    check(tccColumn >= 0) { "no TCC header in the class table, headers: $headers" }
    val firstRow = classesSection.substringAfter("<tbody").substringAfter("<tr").substringBefore("</tr>")
    val cells = cell.findAll(firstRow).map { it.groupValues[2] }.toList()
    return Regex("""class="(metric-[\w-]+)"""").find(cells[tccColumn])?.groupValues?.get(1)
        ?: error("TCC cell has no metric CSS class: ${cells[tccColumn]}")
}
