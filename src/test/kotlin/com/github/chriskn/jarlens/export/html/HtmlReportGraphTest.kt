package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.testdata.aPackageDependency
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.reportHtml
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain

/** The dependency graph of the HTML report and its interactive features. */
class HtmlReportGraphTest : FunSpec({
    val generator = HtmlReportGenerator()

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
})
