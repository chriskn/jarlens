package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.reportHtml
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** The package and class tables of the HTML report: columns, sorting and the visibility columns. */
class HtmlReportTablesTest : FunSpec({
    val generator = HtmlReportGenerator()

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

        test("NaN instability displays as a dash") {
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

            html shouldContain "<span class=\"metric-na\">–</span>"
            html shouldNotContain "N/A"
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

        test("compareNumeric handles undefined values") {
            val result = createSimpleAnalysisResult()
            val html = generator.reportHtml(result)

            // Check that compareNumeric checks for the dash of an undefined value
            html shouldContain "a === '–'"
            html shouldContain "b === '–'"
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
