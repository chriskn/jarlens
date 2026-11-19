@file:Suppress("WildcardImport", "NoWildcardImports") // HTML DSL requires many imports

package com.jarlens.export

import com.jarlens.export.dsm.buildDsmAnalysis
import com.jarlens.model.AnalysisResult
import com.jarlens.model.MetricMetadata
import com.jarlens.model.MetricValues
import com.jarlens.model.Package
import com.jarlens.model.ValueDescriptor
import com.jarlens.model.graph.CodeGraph
import com.jarlens.model.thresholds.ThresholdConfig
import kotlinx.html.*
import kotlinx.html.stream.appendHTML
import kotlinx.html.stream.createHTML
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Generates self-contained HTML reports from analysis results.
 *
 * Reports are single-file with embedded CSS and JavaScript, working offline.
 * Displays package metrics, class drill-down, and dependency cycles.
 */
@Suppress("LargeClass", "TooManyFunctions") // View/rendering class - complexity is inherent
class HtmlReportGenerator {
    // The thresholds of the result being reported; set at the start of each report
    private var thresholds = ThresholdConfig(emptyMap())

    private val json = Json {
        allowSpecialFloatingPointValues = true
        prettyPrint = false
    }

    companion object {
        private const val MAX_CYCLES_IN_TOOLTIP = 3 // Maximum number of cycles to show in tooltip before truncating
        private const val FRAMEWORK_TOOLTIP_PREFIX = "Framework instantiated: "
    }

    /**
     * Generate HTML report and write to directory using streaming output.
     * This method writes HTML directly to the file without building the entire
     * document in memory, allowing it to handle very large codebases (e.g., Hibernate
     * with 7000+ classes) that would otherwise exceed Java's 2GB string limit.
     *
     * @param result Analysis result to report on
     * @param outputDir Directory to write HTML file (creates "report.html")
     * @return Absolute path to generated file
     */
    fun generate(result: AnalysisResult.Success, outputDir: String): String {
        val outputFile = File(outputDir, "report.html")
        outputFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            generateHtmlStreaming(result, writer)
        }
        return outputFile.absolutePath
    }

    /**
     * Generate HTML directly to an Appendable (file writer) using streaming output.
     * This avoids building the entire HTML document in memory.
     *
     * @param result Analysis result to report on
     * @param output Appendable to write HTML to (typically a BufferedWriter)
     */
    private fun generateHtmlStreaming(result: AnalysisResult.Success, output: Appendable) {
        thresholds = result.thresholds
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

        // Build DSM analysis (all orderings precomputed)
        val dsmAnalysis = buildDsmAnalysis(result)

        // Add DOCTYPE declaration
        output.append("<!DOCTYPE html>\n")

        output.appendHTML().html {
            head {
                meta { charset = "UTF-8" }
                meta {
                    name = "viewport"
                    content = "width=device-width, initial-scale=1.0"
                }
                title { +"jarlens - Coupling Analysis Report" }

                // Load Cytoscape.js from CDN
                unsafe {
                    raw(CytoscapeLibrary.cdnScripts)
                }

                style {
                    unsafe {
                        raw(ReportStyles.css)
                    }
                }
            }
            body {
                div(classes = "container") {
                    renderHeader(timestamp, result)
                    renderSummary(result)
                    if (result.cycles.isNotEmpty()) {
                        renderCycleWarnings(result.cycles)
                    }
                    renderGraphSection(result)
                    renderPackageTable(result.packages, result.packageValues, result.cycles, result.classValues)
                    renderClassMetricsSection(result.packages, result.classCycles, result.classValues)
                }
                renderDsmModal()
                renderTreemapModal()
                renderScatterModal()
                renderScript(result, dsmAnalysis)
            }
        }
    }

    /**
     * Generate HTML content as string.
     *
     * WARNING: This method builds the entire HTML in memory and may fail for very large
     * codebases (7000+ classes). For large codebases, use generate() which uses streaming output.
     *
     * @param result Analysis result to report on
     * @return Complete HTML document
     */
    fun generateHtml(result: AnalysisResult.Success): String {
        thresholds = result.thresholds
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

        // Build DSM analysis (all orderings precomputed)
        val dsmAnalysis = buildDsmAnalysis(result)

        val htmlContent = createHTML().html {
            head {
                meta { charset = "UTF-8" }
                meta {
                    name = "viewport"
                    content = "width=device-width, initial-scale=1.0"
                }
                title { +"jarlens - Coupling Analysis Report" }

                // Load Cytoscape.js from CDN
                unsafe {
                    raw(CytoscapeLibrary.cdnScripts)
                }

                style {
                    unsafe {
                        raw(ReportStyles.css)
                    }
                }
            }
            body {
                div(classes = "container") {
                    renderHeader(timestamp, result)
                    renderSummary(result)
                    if (result.cycles.isNotEmpty()) {
                        renderCycleWarnings(result.cycles)
                    }
                    renderGraphSection(result)
                    renderPackageTable(result.packages, result.packageValues, result.cycles, result.classValues)
                    renderClassMetricsSection(result.packages, result.classCycles, result.classValues)
                }
                renderDsmModal()
                renderTreemapModal()
                renderScatterModal()
                renderFooter()
                renderScript(result, dsmAnalysis)
            }
        }

        return "<!DOCTYPE html>\n$htmlContent"
    }

    @Suppress("UnusedParameter") // Reserved for future use
    private fun FlowContent.renderHeader(timestamp: String, result: AnalysisResult.Success) {
        header {
            h1 { +"jarlens - Coupling Analysis Report" }
            p {
                +"Generated: $timestamp"
            }
        }
    }

    private fun FlowContent.renderSummary(result: AnalysisResult.Success) {
        div(classes = "summary") {
            div(classes = "summary-card") {
                div(classes = "summary-value") {
                    +result.packages.size.toString()
                }
                div(classes = "summary-label") { +"Packages" }
            }
            div(classes = "summary-card") {
                val totalClasses = result.packages.sumOf { it.classes.size }
                div(classes = "summary-value") {
                    +totalClasses.toString()
                }
                div(classes = "summary-label") { +"Classes" }
            }
            div(classes = "summary-card") {
                div(classes = "summary-value") {
                    +result.cycles.size.toString()
                }
                div(classes = "summary-label") { +"Cycles Detected" }
            }
        }
    }

    private fun FlowContent.renderCycleWarnings(cycles: List<List<String>>) {
        div(classes = "section warning") {
            div(classes = "section-header") {
                h3 { +"⚠ Dependency Cycles Detected" }
                div(classes = "section-actions") {
                    button(classes = "btn-icon") {
                        id = "collapse-cycles-btn"
                        title = "Collapse section"
                        +"−"
                    }
                }
            }
            div(classes = "cycles-content") {
                id = "cycles-content"

                // Search/filter input
                div(classes = "cycle-filter") {
                    label {
                        htmlFor = "cycle-search"
                        +"Filter cycles: "
                    }
                    input {
                        type = InputType.text
                        id = "cycle-search"
                        placeholder = "Search by package name..."
                    }
                    button(classes = "btn-icon") {
                        id = "clear-cycle-filter-btn"
                        title = "Clear filter"
                        +"×"
                    }
                    span {
                        id = "cycle-count"
                        classes = setOf("cycle-count")
                        +"Showing ${cycles.size} of ${cycles.size}"
                    }
                }

                // Scrollable container for cycles
                div(classes = "cycles-list") {
                    id = "cycles-list"
                    cycles.forEachIndexed { index, cycle ->
                        div(classes = "cycle-item") {
                            attributes["data-cycle-index"] = index.toString()
                            span(classes = "cycle-number") { +"${index + 1}. " }
                            +cycle.joinToString(" → ")
                        }
                    }
                }
            }
        }
    }

    @Suppress("LongMethod", "UnusedParameter") // HTML DSL naturally verbose, result reserved for future use
    private fun FlowContent.renderGraphSection(result: AnalysisResult.Success) {
        div(classes = "section graph-section") {
            div(classes = "section-header") {
                h2 { +"Dependency Graph" }
                div(classes = "section-actions") {
                    button(classes = "btn-icon") {
                        id = "fullscreen-btn"
                        title = "Open in fullscreen"
                        +"⛶"
                    }
                    button(classes = "btn-icon") {
                        id = "collapse-graph-btn"
                        title = "Collapse section"
                        +"−"
                    }
                }
            }

            div(classes = "graph-content") {
                id = "graph-content"

                // Main layout: graph on left, controls on right
                div {
                    style = "display: flex; gap: 0; height: 700px; position: relative; overflow: hidden;"

                    // Graph container (left side - takes remaining space)
                    div {
                        id = "graph-main-area"
                        style = "flex: 1; display: flex; flex-direction: column; min-width: 0; " +
                            "border: 1px solid #ddd; border-radius: 8px 0 0 8px; " +
                            "overflow: hidden; position: relative; z-index: 1;"

                        // Top info bar
                        div(classes = "graph-controls") {
                            style = "padding: 10px; background: #f8f9fa; flex-shrink: 0;"
                            span(classes = "view-indicator") {
                                id = "current-view"
                                style = "font-size: 0.9rem;"
                                +"Hierarchical View - Double-click packages to expand/collapse"
                            }
                        }

                        // Graph canvas
                        div {
                            id = "dependency-graph"
                            style = "flex: 1; background: #fff; min-height: 0; opacity: 0; " +
                                "transition: opacity 0.3s ease;"
                        }

                        // Legend at bottom
                        div(classes = "graph-legend") {
                            style = "padding: 8px; background: #f8f9fa; border-top: 1px solid #ddd; " +
                                "font-size: 0.85rem; color: #666; flex-shrink: 0; display: flex; " +
                                "flex-wrap: wrap; gap: 12px; align-items: center;"
                            span(classes = "legend-item") {
                                style = "font-weight: 500;"
                                +"Edge Styles:"
                            }
                            span(classes = "legend-item") {
                                style = "display: flex; align-items: center; gap: 4px;"
                                title = "Inheritance (extends/implements) - is-a relationship"
                                span {
                                    style = "width: 24px; height: 2px; background: #2c3e50; " +
                                        "border-top: 2px solid #2c3e50;"
                                }
                                +"Inheritance"
                            }
                            span(classes = "legend-item") {
                                style = "display: flex; align-items: center; gap: 4px;"
                                title = "Dependency (method calls, parameters, instantiation) - uses-a relationship"
                                span {
                                    style = "width: 24px; height: 3px; border-top: 3px dashed #7f8c8d;"
                                }
                                +"Dependency"
                            }
                            span(classes = "legend-item") {
                                style = "display: flex; align-items: center; gap: 4px;"
                                title = "Composition (field type declarations) - has-a relationship"
                                span {
                                    style = "width: 24px; height: 3px; border-top: 3px dotted #16a085;"
                                }
                                +"Composition"
                            }
                            span(classes = "legend-item") {
                                style = "display: flex; align-items: center; gap: 4px;"
                                title = "Annotation usage - metadata relationship"
                                span {
                                    style = "width: 24px; height: 3px; border-top: 3px dashed #e67e22;"
                                }
                                +"Annotation"
                            }
                            span(classes = "legend-item") {
                                style = "display: flex; align-items: center; gap: 4px;"
                                span {
                                    style = "width: 24px; height: 3px; background: #9b59b6;"
                                }
                                +"Cycle"
                            }
                        }
                    }

                    // Floating button to show sidebar when collapsed
                    button {
                        id = "show-sidebar-btn"
                        style = "display: none; position: absolute; top: 50%; right: 10px; " +
                            "transform: translateY(-50%); background: #3498db; color: white; " +
                            "border: none; border-radius: 4px 0 0 4px; padding: 12px 8px; " +
                            "cursor: pointer; font-size: 1rem; " +
                            "box-shadow: -2px 2px 6px rgba(0,0,0,0.2); " +
                            "z-index: 1000; transition: all 0.2s; pointer-events: auto;"
                        title = "Show controls"
                        +"»"
                    }

                    // Controls sidebar (right side - fixed width, collapsible)
                    div {
                        id = "graph-controls-sidebar"
                        style = "width: 350px; min-width: 350px; max-width: 350px; height: 100%; " +
                            "background: #f8f9fa; border: 1px solid #ddd; border-radius: 0 8px 8px 0; " +
                            "display: flex; flex-direction: column; flex-shrink: 0; overflow: hidden;"

                        // Sidebar header with collapse button
                        div {
                            style = "padding: 10px 15px; background: #e9ecef; border-bottom: 1px solid #ddd; " +
                                "display: flex; justify-content: space-between; align-items: center; flex-shrink: 0;"
                            span {
                                style = "font-weight: 600; color: #2c3e50; font-size: 0.95rem;"
                                +"Graph Controls"
                            }
                            button(classes = "btn-icon") {
                                id = "toggle-sidebar-btn"
                                title = "Collapse sidebar"
                                style = "padding: 4px 8px; font-size: 1rem;"
                                +"«"
                            }
                        }

                        // Controls area with scrolling
                        div(classes = "graph-filters") {
                            id = "sidebar-content"
                            style = "padding: 15px; flex: 1; overflow-y: auto; min-height: 0;"

                            // Explore section header
                            h3 {
                                style = "margin-top: 0; margin-bottom: 12px; font-size: 16px; color: #333;"
                                +"Explore"
                            }

                            // Expand/Collapse All buttons
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                button(classes = "btn") {
                                    id = "expand-all-btn"
                                    +"Expand All Packages"
                                }
                                +" "
                                button(classes = "btn") {
                                    id = "collapse-all-btn"
                                    +"Collapse All Packages"
                                }
                            }

                            // Coupling percentile filter
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    htmlFor = "coupling-filter"
                                    +"Show Top: "
                                }
                                input(type = InputType.range) {
                                    id = "coupling-filter"
                                    min = "0"
                                    max = "100"
                                    value = "100"
                                    style = "width: 200px; vertical-align: middle;"
                                }
                                span {
                                    id = "coupling-filter-value"
                                    style = "margin-left: 10px; font-weight: bold;"
                                    +"100%"
                                }
                            }

                            // Search & select
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    htmlFor = "node-search"
                                    +"Search: "
                                }
                                input(type = InputType.text) {
                                    id = "node-search"
                                    placeholder = "Search packages/classes..."
                                    style = "width: 250px; padding: 4px 8px;"
                                }
                                +" "
                                button(classes = "btn") {
                                    id = "clear-search-btn"
                                    +"Clear"
                                }
                            }

                            // Focus mode
                            div(classes = "filter-control") {
                                label {
                                    htmlFor = "focus-depth"
                                    +"Focus Depth: "
                                }
                                input(type = InputType.range) {
                                    id = "focus-depth"
                                    min = "0"
                                    max = "3"
                                    value = "0"
                                    style = "width: 150px; vertical-align: middle;"
                                }
                                span {
                                    id = "focus-depth-value"
                                    style = "margin-left: 10px; font-weight: bold;"
                                    +"Off"
                                }
                            }

                            // Analysis section header
                            h3 {
                                style = "margin-top: 20px; margin-bottom: 12px; font-size: 16px; color: #333;"
                                +"Analysis"
                            }

                            // Cycle highlighter
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px; display: flex; align-items: center;"
                                label {
                                    style = "display: flex; align-items: center; cursor: pointer;"
                                    input(type = InputType.checkBox) {
                                        id = "highlight-cycles"
                                        checked = true
                                        style = "margin-right: 8px; width: 18px; height: 18px; " +
                                            "vertical-align: middle;"
                                    }
                                    span {
                                        style = "display: inline-block; width: 20px; height: 20px; " +
                                            "background: #9b59b6; border: 1px solid #333; " +
                                            "margin-right: 8px; border-radius: 3px;"
                                    }
                                    +"Highlight Cycle Dependencies"
                                }
                            }

                            // Top 5 packages highlighter
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px; display: flex; align-items: center;"
                                label {
                                    style = "display: flex; align-items: center; cursor: pointer;"
                                    input(type = InputType.checkBox) {
                                        id = "highlight-top5-packages"
                                        checked = true
                                        style = "margin-right: 8px; width: 18px; height: 18px; " +
                                            "vertical-align: middle;"
                                    }
                                    span {
                                        style = "display: inline-block; width: 20px; height: 20px; " +
                                            "background: #ff6b6b; border: 1px solid #333; " +
                                            "margin-right: 8px; border-radius: 3px;"
                                    }
                                    +"Highlight Top 5 Coupled Packages"
                                }
                            }

                            // Top 5 classes highlighter
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px; display: flex; align-items: center;"
                                label {
                                    style = "display: flex; align-items: center; cursor: pointer;"
                                    input(type = InputType.checkBox) {
                                        id = "highlight-top5-classes"
                                        style = "margin-right: 8px; width: 18px; height: 18px; " +
                                            "vertical-align: middle;"
                                    }
                                    span {
                                        style = "display: inline-block; width: 20px; height: 20px; " +
                                            "background: #ff6b6b; border: 1px solid #333; " +
                                            "margin-right: 8px; border-radius: 3px;"
                                    }
                                    +"Highlight Top 5 Coupled Classes (relative)"
                                }
                            }

                            // Hide isolated nodes
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    input(type = InputType.checkBox) {
                                        id = "hide-isolated"
                                        style = "margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;"
                                    }
                                    +"Hide Isolated Nodes"
                                }
                            }

                            // Hide internal dependencies
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    input(type = InputType.checkBox) {
                                        id = "hide-internal-deps"
                                        style = "margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;"
                                    }
                                    +"Hide Internal Package Dependencies"
                                }
                            }

                            // Layout section header
                            h3 {
                                style = "margin-top: 20px; margin-bottom: 12px; font-size: 16px; color: #333;"
                                +"Layout"
                            }

                            // Layout algorithm selector
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    htmlFor = "layout-algorithm"
                                    +"Algorithm: "
                                }
                                select {
                                    id = "layout-algorithm"
                                    style = "padding: 4px 8px; margin-left: 8px;"
                                    option {
                                        value = "dagre"
                                        +"Dagre"
                                    }
                                    option {
                                        value = "fcose"
                                        selected = true
                                        +"fCoSE"
                                    }
                                    option {
                                        value = "cose"
                                        +"CoSE"
                                    }
                                    option {
                                        value = "breadthfirst"
                                        +"Breadthfirst"
                                    }
                                    option {
                                        value = "circle"
                                        +"Circle"
                                    }
                                    option {
                                        value = "grid"
                                        +"Grid"
                                    }
                                }
                                +" "
                                button(classes = "btn") {
                                    id = "apply-layout-btn"
                                    +"Apply"
                                }
                            }

                            // Node separation control
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                label {
                                    htmlFor = "node-spacing"
                                    +"Node Spacing: "
                                }
                                input(type = InputType.range) {
                                    id = "node-spacing"
                                    min = "50"
                                    max = "300"
                                    value = "150"
                                    style = "width: 200px; vertical-align: middle;"
                                }
                                span {
                                    id = "node-spacing-value"
                                    style = "margin-left: 10px; font-weight: bold;"
                                    +"150"
                                }
                            }

                            // Fit graph button
                            div(classes = "filter-control") {
                                style = "margin-bottom: 10px;"
                                button(classes = "btn") {
                                    id = "fit-graph-control-btn"
                                    style = "padding: 8px 16px; font-weight: bold; width: 100%;"
                                    +"Fit Graph to View"
                                }
                            }
                        } // Close sidebar-content div
                    } // Close graph-controls-sidebar div
                } // Close flex container div
            } // Close graph-content div
        }
    }

    /**
     * Render fullscreen DSM modal overlay.
     */
    @Suppress("LongMethod") // HTML DSL naturally verbose
    private fun FlowContent.renderDsmModal() {
        div {
            id = "dsm-modal"
            classes = setOf("dsm-modal")

            div(classes = "dsm-modal-content") {
                // Header with controls
                div(classes = "dsm-modal-header") {
                    h2 { +"Dependency Structure Matrix (DSM)" }

                    div(classes = "dsm-modal-controls") {
                        label {
                            +"Ordering: "
                            select {
                                id = "dsm-ordering"
                                option {
                                    value = "alphabetical"
                                    selected = true
                                    +"Alphabetical"
                                }
                                option {
                                    value = "layered"
                                    +"Layered (Minimize Feedback)"
                                }
                                option {
                                    value = "clustered"
                                    +"Clustered (Maximize Modularity)"
                                }
                            }
                        }

                        label {
                            +"Color by: "
                            select {
                                id = "dsm-color-mode"
                                option {
                                    value = "type"
                                    selected = true
                                    +"Type (Default)"
                                }
                                option {
                                    value = "strength"
                                    +"Dependency Strength"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                            }
                        }

                        div(classes = "dsm-zoom-controls") {
                            button(classes = "btn-icon") {
                                id = "dsm-zoom-out"
                                title = "Zoom out"
                                +"−"
                            }
                            span {
                                id = "dsm-zoom-level"
                                style = "min-width: 3rem; text-align: center; font-weight: 600; color: #2c3e50;"
                                +"100%"
                            }
                            button(classes = "btn-icon") {
                                id = "dsm-zoom-in"
                                title = "Zoom in"
                                +"+"
                            }
                            button(classes = "btn-icon") {
                                id = "dsm-zoom-reset"
                                title = "Reset zoom"
                                +"⊙"
                            }
                        }

                        button(classes = "btn") {
                            id = "dsm-export-btn"
                            +"Export ▼"
                        }

                        button(classes = "btn") {
                            id = "close-dsm-btn"
                            +"Close"
                        }
                    }
                }

                // Main content area: canvas and analysis side-by-side
                div {
                    style = "display: flex; flex: 1; min-height: 0; overflow: hidden;"

                    // DSM Canvas Container (left side - takes remaining space)
                    div(classes = "dsm-canvas-wrapper") {
                        id = "dsm-canvas-wrapper"
                        style = "position: relative; flex: 1; overflow: hidden; min-width: 400px;"

                        // Canvas for matrix rendering
                        canvas {
                            id = "dsm-canvas"
                            style = "display: block; cursor: grab;"
                        }

                        // HTML overlay for headers
                        div {
                            id = "dsm-headers-overlay"
                            style = "position: absolute; top: 0; left: 0; pointer-events: none;"
                        }

                        // Tooltip
                        div {
                            id = "dsm-tooltip"
                            style = "position: absolute; display: none; background: rgba(0,0,0,0.85); " +
                                "color: white; padding: 8px 12px; border-radius: 4px; " +
                                "font-size: 12px; white-space: pre-line; pointer-events: none; " +
                                "z-index: 1000; max-width: 300px;"
                        }
                    }

                    // Analysis Panel (right side - fixed width, scrollable)
                    div {
                        id = "dsm-analysis-panel"
                        style = "width: 500px; overflow-y: auto; background: #f8f9fa; " +
                            "border-left: 2px solid #dee2e6; padding: 1.5rem; flex-shrink: 0; display: none;"
                        // Analysis details rendered by JavaScript
                    }
                }

                // Legend (bottom)
                div(classes = "dsm-legend") {
                    span(classes = "dsm-legend-title") { +"Legend:" }
                    div(classes = "dsm-legend-item") {
                        span(classes = "dsm-legend-box dsm-legend-self")
                        span { +"Self (diagonal) - Number of classes in package" }
                    }
                    div(classes = "dsm-legend-item") {
                        span(classes = "dsm-legend-box dsm-legend-forward")
                        span { +"Forward dependency" }
                    }
                    div(classes = "dsm-legend-item") {
                        span(classes = "dsm-legend-box dsm-legend-backward")
                        span { +"Backward - Feedback dependency" }
                    }
                    div(classes = "dsm-legend-item") {
                        span(classes = "dsm-legend-box dsm-legend-cycle")
                        span { +"Cycle - Part of circular dependency" }
                    }
                    div(classes = "dsm-legend-item") {
                        span(classes = "dsm-legend-box dsm-legend-none")
                        span { +"Empty - No dependency" }
                    }
                }
            }
        }
    }

    /**
     * Render fullscreen Treemap modal overlay with visualization wizard.
     */
    @Suppress("LongMethod") // HTML DSL naturally verbose
    private fun FlowContent.renderTreemapModal() {
        div {
            id = "treemap-modal"
            classes = setOf("viz-modal")

            div(classes = "viz-modal-content") {
                // Header with title and close button
                div(classes = "viz-modal-header") {
                    h2 { +"Treemap Visualization" }
                    button {
                        id = "close-treemap-btn"
                        classes = setOf("btn")
                        +"Close"
                    }
                }

                // Main content: wizard panel (left) + canvas (right)
                div {
                    style = "display: flex; flex: 1; min-height: 0; overflow: hidden;"

                    // Configuration wizard panel (left side)
                    div(classes = "viz-wizard-panel") {
                        div(classes = "wizard-section") {
                            label {
                                htmlFor = "treemap-size-metric"
                                +"Size by:"
                            }
                            select {
                                id = "treemap-size-metric"
                                // Size metrics
                                option {
                                    value = "instructions"
                                    selected = true
                                    +"Total Instructions"
                                }
                                option {
                                    value = "avgInstructions"
                                    +"Avg Instructions/Class"
                                }
                                option {
                                    value = "maxInstructions"
                                    +"Max Instructions"
                                }
                                option {
                                    value = "classes"
                                    +"Class Count"
                                }
                                // Coupling metrics
                                option {
                                    value = "ca"
                                    +"Afferent Coupling (Ca)"
                                }
                                option {
                                    value = "ce"
                                    +"Efferent Coupling (Ce)"
                                }
                                option {
                                    value = "coupling"
                                    +"Total Coupling (Ca+Ce)"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                                // Complexity metrics
                                option {
                                    value = "wmc"
                                    +"Avg WMC"
                                }
                                option {
                                    value = "maxWMC"
                                    +"Max WMC"
                                }
                                option {
                                    value = "maxCC"
                                    +"Max Method CC"
                                }
                                // Cohesion metrics
                                option {
                                    value = "lcom4"
                                    +"Avg LCOM4"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                htmlFor = "treemap-color-metric"
                                +"Color by:"
                            }
                            select {
                                id = "treemap-color-metric"
                                // Size metrics
                                option {
                                    value = "instructions"
                                    +"Total Instructions"
                                }
                                option {
                                    value = "avgInstructions"
                                    +"Avg Instructions/Class"
                                }
                                option {
                                    value = "maxInstructions"
                                    +"Max Instructions"
                                }
                                option {
                                    value = "classes"
                                    +"Class Count"
                                }
                                // Coupling metrics
                                option {
                                    value = "ca"
                                    +"Afferent Coupling (Ca)"
                                }
                                option {
                                    value = "ce"
                                    +"Efferent Coupling (Ce)"
                                }
                                option {
                                    value = "coupling"
                                    +"Total Coupling (Ca+Ce)"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                                // Complexity metrics
                                option {
                                    value = "wmc"
                                    +"Avg WMC"
                                }
                                option {
                                    value = "maxWMC"
                                    +"Max WMC"
                                }
                                option {
                                    value = "maxCC"
                                    selected = true
                                    +"Max Method CC"
                                }
                                // Cohesion metrics
                                option {
                                    value = "lcom4"
                                    +"Avg LCOM4"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                input(type = InputType.checkBox) {
                                    id = "treemap-use-filter"
                                    checked = true
                                }
                                +" Use current package filter"
                            }
                        }

                        button {
                            id = "treemap-generate-btn"
                            classes = setOf("btn", "btn-primary")
                            +"Generate Treemap"
                        }

                        div(classes = "wizard-section") {
                            label { +"Export:" }
                            div {
                                style = "display: flex; gap: 5px; flex-wrap: wrap;"
                                button {
                                    classes = setOf("btn-export")
                                    attributes["data-format"] = "png"
                                    +"PNG"
                                }
                                button {
                                    classes = setOf("btn-export")
                                    attributes["data-format"] = "html"
                                    +"HTML"
                                }
                            }
                        }
                    }

                    // Visualization canvas wrapper (right side)
                    div(classes = "viz-canvas-wrapper") {
                        canvas {
                            id = "treemap-canvas"
                            style = "display: block;"
                        }
                        div {
                            id = "treemap-tooltip"
                            classes = setOf("viz-tooltip")
                        }
                    }
                }
            }
        }
    }

    /**
     * Render fullscreen Scatter Plot modal overlay with visualization wizard.
     */
    @Suppress("LongMethod") // HTML DSL naturally verbose
    private fun FlowContent.renderScatterModal() {
        div {
            id = "scatter-modal"
            classes = setOf("viz-modal")

            div(classes = "viz-modal-content") {
                // Header with title and close button
                div(classes = "viz-modal-header") {
                    h2 { +"Scatter Plot Visualization" }
                    button {
                        id = "close-scatter-btn"
                        classes = setOf("btn")
                        +"Close"
                    }
                }

                // Main content: wizard panel (left) + canvas (right)
                div {
                    style = "display: flex; flex: 1; min-height: 0; overflow: hidden;"

                    // Configuration wizard panel (left side)
                    div(classes = "viz-wizard-panel") {
                        div(classes = "wizard-section") {
                            label {
                                htmlFor = "scatter-x-metric"
                                +"X-Axis:"
                            }
                            select {
                                id = "scatter-x-metric"
                                // Size metrics
                                option {
                                    value = "instructions"
                                    +"Total Instructions"
                                }
                                option {
                                    value = "avgInstructions"
                                    +"Avg Instructions/Class"
                                }
                                option {
                                    value = "maxInstructions"
                                    +"Max Instructions"
                                }
                                option {
                                    value = "classes"
                                    +"Class Count"
                                }
                                // Coupling metrics
                                option {
                                    value = "ca"
                                    +"Afferent Coupling (Ca)"
                                }
                                option {
                                    value = "ce"
                                    +"Efferent Coupling (Ce)"
                                }
                                option {
                                    value = "coupling"
                                    selected = true
                                    +"Total Coupling (Ca+Ce)"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                                // Complexity metrics
                                option {
                                    value = "wmc"
                                    +"Avg WMC"
                                }
                                option {
                                    value = "maxWMC"
                                    +"Max WMC"
                                }
                                option {
                                    value = "maxCC"
                                    +"Max Method CC"
                                }
                                // Cohesion metrics
                                option {
                                    value = "lcom4"
                                    +"Avg LCOM4"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                htmlFor = "scatter-y-metric"
                                +"Y-Axis:"
                            }
                            select {
                                id = "scatter-y-metric"
                                // Size metrics
                                option {
                                    value = "instructions"
                                    selected = true
                                    +"Total Instructions"
                                }
                                option {
                                    value = "avgInstructions"
                                    +"Avg Instructions/Class"
                                }
                                option {
                                    value = "maxInstructions"
                                    +"Max Instructions"
                                }
                                option {
                                    value = "classes"
                                    +"Class Count"
                                }
                                // Coupling metrics
                                option {
                                    value = "ca"
                                    +"Afferent Coupling (Ca)"
                                }
                                option {
                                    value = "ce"
                                    +"Efferent Coupling (Ce)"
                                }
                                option {
                                    value = "coupling"
                                    +"Total Coupling (Ca+Ce)"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                                // Complexity metrics
                                option {
                                    value = "wmc"
                                    +"Avg WMC"
                                }
                                option {
                                    value = "maxWMC"
                                    +"Max WMC"
                                }
                                option {
                                    value = "maxCC"
                                    +"Max Method CC"
                                }
                                // Cohesion metrics
                                option {
                                    value = "lcom4"
                                    +"Avg LCOM4"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                htmlFor = "scatter-size-metric"
                                +"Bubble Size:"
                            }
                            select {
                                id = "scatter-size-metric"
                                // Size metrics
                                option {
                                    value = "instructions"
                                    +"Total Instructions"
                                }
                                option {
                                    value = "avgInstructions"
                                    +"Avg Instructions/Class"
                                }
                                option {
                                    value = "maxInstructions"
                                    +"Max Instructions"
                                }
                                option {
                                    value = "classes"
                                    +"Class Count"
                                }
                                // Coupling metrics
                                option {
                                    value = "ca"
                                    +"Afferent Coupling (Ca)"
                                }
                                option {
                                    value = "ce"
                                    +"Efferent Coupling (Ce)"
                                }
                                option {
                                    value = "coupling"
                                    +"Total Coupling (Ca+Ce)"
                                }
                                option {
                                    value = "instability"
                                    +"Instability"
                                }
                                option {
                                    value = "internal"
                                    +"Internal Coupling"
                                }
                                // Complexity metrics
                                option {
                                    value = "wmc"
                                    +"Avg WMC"
                                }
                                option {
                                    value = "maxWMC"
                                    +"Max WMC"
                                }
                                option {
                                    value = "maxCC"
                                    selected = true
                                    +"Max Method CC"
                                }
                                // Cohesion metrics
                                option {
                                    value = "lcom4"
                                    +"Avg LCOM4"
                                }
                                option {
                                    value = "cohesion"
                                    +"Relational Cohesion"
                                }
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                input(type = InputType.checkBox) {
                                    id = "scatter-show-trend"
                                    checked = false
                                }
                                +" Show trend line"
                            }
                        }

                        div(classes = "wizard-section") {
                            label {
                                input(type = InputType.checkBox) {
                                    id = "scatter-use-filter"
                                    checked = true
                                }
                                +" Use current package filter"
                            }
                        }

                        button {
                            id = "scatter-generate-btn"
                            classes = setOf("btn", "btn-primary")
                            +"Generate Scatter Plot"
                        }

                        div(classes = "wizard-section") {
                            label { +"Export:" }
                            div {
                                style = "display: flex; gap: 5px; flex-wrap: wrap;"
                                button {
                                    classes = setOf("btn-export")
                                    attributes["data-format"] = "png"
                                    +"PNG"
                                }
                                button {
                                    classes = setOf("btn-export")
                                    attributes["data-format"] = "html"
                                    +"HTML"
                                }
                            }
                        }
                    }

                    // Visualization canvas wrapper (right side)
                    div(classes = "viz-canvas-wrapper") {
                        canvas {
                            id = "scatter-canvas"
                            style = "display: block;"
                        }
                        div {
                            id = "scatter-tooltip"
                            classes = setOf("viz-tooltip")
                        }
                    }
                }
            }
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod") // HTML DSL naturally verbose
    private fun FlowContent.renderPackageTable(
        packages: List<Package>,
        packageValues: Map<String, MetricValues>,
        cycles: List<List<String>>,
        classValues: Map<String, MetricValues>
    ) {
        div(classes = "section") {
            div(classes = "section-header") {
                h2 { +"Package Metrics" }
                div(classes = "section-actions") {
                    button(classes = "btn-icon") {
                        id = "collapse-packages-btn"
                        title = "Collapse section"
                        +"−"
                    }
                }
            }

            div(classes = "packages-content") {
                id = "packages-content"

                // Table filter and DSM button
                div(classes = "table-filter") {
                    label {
                        htmlFor = "package-table-filter"
                        +"Filter: "
                    }
                    input(type = InputType.text) {
                        id = "package-table-filter"
                        placeholder = "Regex filter for packages..."
                    }
                    button {
                        id = "clear-package-filter-btn"
                        classes = setOf("btn-icon")
                        title = "Clear filter"
                        +"×"
                    }
                    button {
                        id = "open-dsm-btn"
                        classes = setOf("btn")
                        style = "margin-left: auto;"
                        title = "Open Dependency Structure Matrix for visible packages"
                        +"Open DSM"
                    }
                    button {
                        id = "open-treemap-btn"
                        classes = setOf("btn")
                        style = "margin-left: 8px;"
                        title = "Open Treemap visualization wizard"
                        +"Treemap"
                    }
                    button {
                        id = "open-scatter-btn"
                        classes = setOf("btn")
                        style = "margin-left: 8px;"
                        title = "Open Scatter Plot visualization wizard"
                        +"Scatter"
                    }
                }

                table {
                    id = "package-metrics-table"
                    thead {
                        tr {
                            th {
                                attributes["data-sort"] = "text"
                                +"Package Name"
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.CLASS_COUNT.description
                                +MetricMetadata.CLASS_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.NON_PRIVATE_CLASS_COUNT.description
                                +MetricMetadata.NON_PRIVATE_CLASS_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.INTERNAL_DEPENDENCIES.description
                                +MetricMetadata.INTERNAL_DEPENDENCIES.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.RELATIONAL_COHESION.description
                                +MetricMetadata.RELATIONAL_COHESION.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AVG_CLASS_WMC.description
                                +MetricMetadata.AVG_CLASS_WMC.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_CLASS_WMC.description
                                +MetricMetadata.MAX_CLASS_WMC.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AVG_LCOM4.description
                                +MetricMetadata.AVG_LCOM4.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_METHOD_CC_PKG.description
                                +MetricMetadata.MAX_METHOD_CC_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG.description
                                +MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AVG_INSTRUCTION_COUNT_PKG.description
                                +MetricMetadata.AVG_INSTRUCTION_COUNT_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_INSTRUCTION_COUNT_PKG.description
                                +MetricMetadata.MAX_INSTRUCTION_COUNT_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AFFERENT_COUPLING_PKG.description
                                +MetricMetadata.AFFERENT_COUPLING_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.EFFERENT_COUPLING_PKG.description
                                +MetricMetadata.EFFERENT_COUPLING_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.TOTAL_COUPLING_PKG.description
                                +MetricMetadata.TOTAL_COUPLING_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.INSTABILITY_PKG.description
                                +MetricMetadata.INSTABILITY_PKG.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.ABSTRACTNESS.description
                                +MetricMetadata.ABSTRACTNESS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.DISTANCE.description
                                +MetricMetadata.DISTANCE.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.PKG_CYCLE_COUNT.description
                                +MetricMetadata.PKG_CYCLE_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                        }
                    }
                    tbody {
                        val cyclesByPackage = indexCyclesByNode(cycles)
                        packages.forEach { pkg ->
                            val values = packageValues.getValue(pkg.name)
                            val relevantCycles = cyclesByPackage[pkg.name].orEmpty()
                            val cycleCount = relevantCycles.size
                            val cycleTooltip = if (cycleCount > 0) {
                                val displayCycles = relevantCycles.take(MAX_CYCLES_IN_TOOLTIP)
                                val tooltip = displayCycles.joinToString("; ") { cycle -> cycle.joinToString(" → ") }
                                if (relevantCycles.size > MAX_CYCLES_IN_TOOLTIP) {
                                    "$tooltip; ... and ${relevantCycles.size - MAX_CYCLES_IN_TOOLTIP} more cycles"
                                } else {
                                    tooltip
                                }
                            } else {
                                "No cycles"
                            }

                            tr(classes = "package-row clickable") {
                                attributes["data-package"] = pkg.name
                                td { +pkg.name }
                                td { +pkg.classes.size.toString() }
                                td { +values.int(MetricMetadata.NON_PRIVATE_CLASS_COUNT).toString() }
                                td { +values.int(MetricMetadata.INTERNAL_DEPENDENCIES).toString() }
                                td {
                                    val (value, cssClass) = formatRelationalCohesion(
                                        values[MetricMetadata.RELATIONAL_COHESION]
                                    )
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val classWMCs = pkg.classes.map {
                                        classValues.getValue(
                                            it.name
                                        ).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)
                                    }
                                    val avgWMC = if (classWMCs.isEmpty()) 0.0 else classWMCs.average()
                                    val (value, cssClass) = formatComplexity(avgWMC)
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val maxWMC = pkg.classes.maxOfOrNull {
                                        classValues.getValue(it.name).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)
                                    } ?: 0
                                    val (value, cssClass) = formatComplexity(maxWMC.toDouble())
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val classLCOM4s = pkg.classes.map {
                                        classValues.getValue(
                                            it.name
                                        ).int(MetricMetadata.LCOM4)
                                    }
                                    val avgLCOM4 = if (classLCOM4s.isEmpty()) 0.0 else classLCOM4s.average()
                                    val (value, cssClass) = formatLCOM4(avgLCOM4)
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val maxMethodCC = pkg.classes.flatMap { it.methods }
                                        .maxOfOrNull { it.cyclomaticComplexity } ?: 0
                                    val (value, cssClass) = formatCyclomaticComplexity(maxMethodCC.toDouble())
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val instructionCounts = pkg.classes.map {
                                        classValues.getValue(
                                            it.name
                                        ).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS)
                                    }
                                    val totalInst = instructionCounts.sum()
                                    +totalInst.toString()
                                }
                                td {
                                    val instructionCounts = pkg.classes.map {
                                        classValues.getValue(
                                            it.name
                                        ).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS)
                                    }
                                    val avgInst = if (instructionCounts.isEmpty()) 0.0 else instructionCounts.average()
                                    +"%.0f".format(Locale.US, avgInst)
                                }
                                td {
                                    val maxInst = pkg.classes.maxOfOrNull {
                                        classValues.getValue(it.name).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS)
                                    } ?: 0
                                    +maxInst.toString()
                                }
                                td { +values.int(MetricMetadata.AFFERENT_COUPLING_PKG).toString() }
                                td { +values.int(MetricMetadata.EFFERENT_COUPLING_PKG).toString() }
                                td {
                                    val (value, cssClass) = formatCoupling(
                                        "totalCouplingPkg",
                                        values.int(MetricMetadata.TOTAL_COUPLING_PKG)
                                    )
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val (value, cssClass) = formatMetric(
                                        "instabilityPkg",
                                        values[MetricMetadata.INSTABILITY_PKG]
                                    )
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val (value, cssClass) = formatMetric(
                                        "abstractness",
                                        values[MetricMetadata.ABSTRACTNESS]
                                    )
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    val (value, cssClass) = formatDistance(values[MetricMetadata.DISTANCE])
                                    span(classes = cssClass) { +value }
                                }
                                td {
                                    attributes["title"] = cycleTooltip
                                    if (cycleCount > 0) {
                                        span(classes = "cycle-count") { +cycleCount.toString() }
                                    } else {
                                        +cycleCount.toString()
                                    }
                                }
                            }
                        }
                    }
                }

                // Pagination controls
                div(classes = "pagination-controls") {
                    div(classes = "page-size-selector") {
                        label {
                            htmlFor = "package-page-size"
                            +"Rows per page: "
                        }
                        select {
                            id = "package-page-size"
                            option {
                                value = "5"
                                +"5"
                            }
                            option {
                                value = "10"
                                selected = true
                                +"10"
                            }
                            option {
                                value = "20"
                                +"20"
                            }
                            option {
                                value = "50"
                                +"50"
                            }
                            option {
                                value = "all"
                                +"All"
                            }
                        }
                    }
                    div(classes = "page-navigation") {
                        button(classes = "btn-page") {
                            id = "package-first-page"
                            title = "First page"
                            +"«"
                        }
                        button(classes = "btn-page") {
                            id = "package-prev-page"
                            title = "Previous page"
                            +"‹"
                        }
                        span(classes = "page-info") {
                            id = "package-page-info"
                            +"Page 1 of 1"
                        }
                        button(classes = "btn-page") {
                            id = "package-next-page"
                            title = "Next page"
                            +"›"
                        }
                        button(classes = "btn-page") {
                            id = "package-last-page"
                            title = "Last page"
                            +"»"
                        }
                    }
                }
            }
        }
    }

    @Suppress("LongMethod") // HTML DSL naturally verbose
    private fun FlowContent.renderClassMetricsSection(
        packages: List<Package>,
        classCycles: List<List<String>>,
        classValues: Map<String, MetricValues>
    ) {
        div(classes = "section") {
            div(classes = "section-header") {
                h2 { +"Class Metrics" }
                div(classes = "section-actions") {
                    button(classes = "btn-icon") {
                        id = "collapse-classes-btn"
                        title = "Collapse section"
                        +"−"
                    }
                }
            }

            div(classes = "classes-content") {
                id = "classes-content"

                // Table filter
                div(classes = "table-filter") {
                    label {
                        htmlFor = "class-table-filter"
                        +"Filter: "
                    }
                    input(type = InputType.text) {
                        id = "class-table-filter"
                        placeholder = "Regex filter for classes..."
                    }
                    button {
                        id = "clear-class-filter-btn"
                        classes = setOf("btn-icon")
                        title = "Clear filter"
                        +"×"
                    }
                }

                table {
                    id = "class-metrics-table"
                    thead {
                        tr {
                            th {
                                attributes["data-sort"] = "text"
                                +"Class Name"
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.METHOD_COUNT.description
                                +MetricMetadata.METHOD_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.NON_PRIVATE_METHOD_COUNT.description
                                +MetricMetadata.NON_PRIVATE_METHOD_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.INTERNAL_COUPLING.description
                                +MetricMetadata.INTERNAL_COUPLING.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.WEIGHTED_METHODS_PER_CLASS.description
                                +MetricMetadata.WEIGHTED_METHODS_PER_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AVG_METHOD_COMPLEXITY.description
                                +MetricMetadata.AVG_METHOD_COMPLEXITY.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_METHOD_COMPLEXITY.description
                                +MetricMetadata.MAX_METHOD_COMPLEXITY.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.LCOM4.description
                                +MetricMetadata.LCOM4.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AVG_METHOD_PARAMETER_COUNT.description
                                +MetricMetadata.AVG_METHOD_PARAMETER_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_METHOD_PARAMETER_COUNT.description
                                +MetricMetadata.MAX_METHOD_PARAMETER_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS.description
                                +MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_STACK_CLASS.description
                                +MetricMetadata.MAX_STACK_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.MAX_LOCALS_CLASS.description
                                +MetricMetadata.MAX_LOCALS_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.RESPONSE_FOR_CLASS.description
                                +MetricMetadata.RESPONSE_FOR_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.COUPLING_BETWEEN_OBJECTS.description
                                +MetricMetadata.COUPLING_BETWEEN_OBJECTS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.TIGHT_CLASS_COHESION.description
                                +MetricMetadata.TIGHT_CLASS_COHESION.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.AFFERENT_COUPLING_CLASS.description
                                +MetricMetadata.AFFERENT_COUPLING_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.EFFERENT_COUPLING_CLASS.description
                                +MetricMetadata.EFFERENT_COUPLING_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.TOTAL_COUPLING_CLASS.description
                                +MetricMetadata.TOTAL_COUPLING_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.INSTABILITY_CLASS.description
                                +MetricMetadata.INSTABILITY_CLASS.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.DEPTH_OF_INHERITANCE.description
                                +MetricMetadata.DEPTH_OF_INHERITANCE.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.NUMBER_OF_CHILDREN.description
                                +MetricMetadata.NUMBER_OF_CHILDREN.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "number"
                                title = MetricMetadata.CLASS_CYCLE_COUNT.description
                                +MetricMetadata.CLASS_CYCLE_COUNT.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                            th {
                                attributes["data-sort"] = "text"
                                title = ValueDescriptor.CLASS_KIND.description
                                +ValueDescriptor.CLASS_KIND.displayName
                                span(classes = "sort-indicator") {
                                    attributes["aria-hidden"] = "true"
                                }
                            }
                        }
                    }
                    tbody {
                        val cyclesByClass = indexCyclesByNode(classCycles)
                        packages.forEach { pkg ->
                            pkg.classes.forEach { cls ->
                                val relevantCycles = cyclesByClass[cls.name].orEmpty()
                                val cycleCount = relevantCycles.size
                                val cycleTooltip = if (cycleCount > 0) {
                                    val displayCycles = relevantCycles.take(MAX_CYCLES_IN_TOOLTIP)
                                    val tooltip = displayCycles.joinToString("; ") { cycle ->
                                        cycle.map { it.substringAfterLast('.') }.joinToString(" → ")
                                    }
                                    if (relevantCycles.size > MAX_CYCLES_IN_TOOLTIP) {
                                        "$tooltip; ... and ${relevantCycles.size - MAX_CYCLES_IN_TOOLTIP} more cycles"
                                    } else {
                                        tooltip
                                    }
                                } else {
                                    "No cycles"
                                }

                                tr {
                                    attributes["data-package"] = pkg.name
                                    td {
                                        val framework = cls.frameworkInstantiated
                                        if (framework.isNotEmpty()) {
                                            title = FRAMEWORK_TOOLTIP_PREFIX + framework.joinToString("; ")
                                        }
                                        +cls.name
                                    }
                                    td { +cls.methods.size.toString() }
                                    td {
                                        +classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.NON_PRIVATE_METHOD_COUNT).toString()
                                    }
                                    td {
                                        +classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.INTERNAL_COUPLING).toString()
                                    }
                                    td {
                                        val (value, cssClass) = formatComplexity(
                                            classValues.getValue(
                                                cls.name
                                            ).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatComplexity(
                                            classValues.getValue(cls.name)[MetricMetadata.AVG_METHOD_COMPLEXITY]
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatCyclomaticComplexity(
                                            classValues.getValue(
                                                cls.name
                                            ).int(MetricMetadata.MAX_METHOD_COMPLEXITY).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatLCOM4(
                                            classValues.getValue(cls.name).int(MetricMetadata.LCOM4).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatParameterCount(
                                            classValues.getValue(cls.name)[MetricMetadata.AVG_METHOD_PARAMETER_COUNT]
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatParameterCount(
                                            classValues.getValue(
                                                cls.name
                                            ).int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        +classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS).toString()
                                    }
                                    td {
                                        +classValues.getValue(cls.name).int(MetricMetadata.MAX_STACK_CLASS).toString()
                                    }
                                    td {
                                        +classValues.getValue(cls.name).int(MetricMetadata.MAX_LOCALS_CLASS).toString()
                                    }
                                    td {
                                        val (value, cssClass) = formatRFC(
                                            classValues.getValue(
                                                cls.name
                                            ).int(MetricMetadata.RESPONSE_FOR_CLASS).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatCBO(
                                            classValues.getValue(
                                                cls.name
                                            ).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS).toDouble()
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatTCC(
                                            classValues.getValue(cls.name)[MetricMetadata.TIGHT_CLASS_COHESION]
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        +classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.AFFERENT_COUPLING_CLASS).toString()
                                    }
                                    td {
                                        +classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.EFFERENT_COUPLING_CLASS).toString()
                                    }
                                    td {
                                        val coupling = classValues.getValue(
                                            cls.name
                                        ).int(MetricMetadata.TOTAL_COUPLING_CLASS)
                                        val (value, cssClass) = formatCoupling("totalCouplingClass", coupling)
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatMetric(
                                            "instabilityClass",
                                            classValues.getValue(cls.name)[MetricMetadata.INSTABILITY_CLASS]
                                        )
                                        span(classes = cssClass) { +value }
                                    }
                                    td {
                                        val (value, cssClass) = formatDIT(cls.depthOfInheritance)
                                        span(classes = cssClass) { +value }
                                    }
                                    td { +cls.numberOfChildren.toString() }
                                    td {
                                        attributes["title"] = cycleTooltip
                                        if (cycleCount > 0) {
                                            span(classes = "cycle-count") { +cycleCount.toString() }
                                        } else {
                                            +cycleCount.toString()
                                        }
                                    }
                                    td { +cls.kind.label }
                                }
                            }
                        }
                    }
                }

                // Pagination controls
                div(classes = "pagination-controls") {
                    div(classes = "page-size-selector") {
                        label {
                            htmlFor = "class-page-size"
                            +"Rows per page: "
                        }
                        select {
                            id = "class-page-size"
                            option {
                                value = "5"
                                +"5"
                            }
                            option {
                                value = "10"
                                selected = true
                                +"10"
                            }
                            option {
                                value = "20"
                                +"20"
                            }
                            option {
                                value = "50"
                                +"50"
                            }
                            option {
                                value = "all"
                                +"All"
                            }
                        }
                    }
                    div(classes = "page-navigation") {
                        button(classes = "btn-page") {
                            id = "class-first-page"
                            title = "First page"
                            +"«"
                        }
                        button(classes = "btn-page") {
                            id = "class-prev-page"
                            title = "Previous page"
                            +"‹"
                        }
                        span(classes = "page-info") {
                            id = "class-page-info"
                            +"Page 1 of 1"
                        }
                        button(classes = "btn-page") {
                            id = "class-next-page"
                            title = "Next page"
                            +"›"
                        }
                        button(classes = "btn-page") {
                            id = "class-last-page"
                            title = "Last page"
                            +"»"
                        }
                    }
                }
            }
        }
    }

    private fun FlowContent.renderFooter() {
        footer {
            +"Generated by jarlens"
        }
    }

    @Suppress("LongMethod") // Embedded JavaScript
    private fun FlowContent.renderScript(
        result: AnalysisResult.Success,
        dsmAnalysis: com.jarlens.export.dsm.DsmAnalysis
    ) {
        script(type = ScriptType.textJavaScript) {
            unsafe {
                raw(
                    """
                    // Package data embedded as JSON
                    // Unified hierarchical graph data for Cytoscape
                    const unifiedGraphData = ${buildUnifiedGraphJson(result)};

                    // DSM analysis data embedded as JSON
                    const dsmAnalysis = ${serializeDsmAnalysis(dsmAnalysis)};

                    // Package data for drill-down (store globally)
                    window.analysisResult = {
                        packages: ${serializePackagesWithMetrics(
                        result.packages,
                        result.packageValues,
                        result.graph,
                        result.classValues
                    )},
                        cycles: ${serializeCycles(result.cycles)}
                    };

                    // Cytoscape instance and API
                    let cy = null;
                    let api = null;

                    // Convert graph data to Cytoscape format
                    function buildCytoscapeElements() {
                        const elements = [];

                        // Add nodes (both packages and classes)
                        unifiedGraphData.nodes.forEach(node => {
                            const isPackage = node.level === 0;
                            const classList = isPackage ? 'package' : 'class';

                            const element = {
                                group: 'nodes',
                                data: {
                                    id: node.id,
                                    label: node.label,
                                    coupling: node.coupling,
                                    title: node.title,
                                    isPackage: isPackage,
                                    parent: node.parent || undefined
                                },
                                classes: classList
                            };

                            // Add color if specified
                            if (node.color) {
                                element.data.color = node.color;
                            }

                            elements.push(element);
                        });

                        // Add edges with edge type marker
                        unifiedGraphData.edges.forEach(edge => {
                            const isCycle = edge.color && edge.color.color === '#9b59b6';

                            // Determine if this is a package-level or class-level edge
                            const fromNode = unifiedGraphData.nodes.find(n => n.id === edge.from);
                            const toNode = unifiedGraphData.nodes.find(n => n.id === edge.to);
                            const isPackageEdge = fromNode && toNode && fromNode.level === 0 && toNode.level === 0;

                            elements.push({
                                group: 'edges',
                                data: {
                                    id: edge.from + '-' + edge.to,
                                    source: edge.from,
                                    target: edge.to,
                                    label: edge.label,
                                    isCycle: isCycle,
                                    width: edge.width || 2,
                                    isPackageEdge: isPackageEdge,  // Mark package vs class edges
                                    dependencyType: edge.dependencyType || null  // UML dependency type
                                },
                                classes: isPackageEdge ? 'package-edge' : 'class-edge'
                            });
                        });

                        return elements;
                    }

                    // Initialize Cytoscape
                    const container = document.getElementById('dependency-graph');

                    if (container && typeof cytoscape !== 'undefined') {
                        // Store original elements
                        originalElements = buildCytoscapeElements();

                        // Auto-detect optimal layout based on graph size
                        // Count nodes (elements with group='nodes', not group='edges')
                        const nodeCount = originalElements.filter(el => el.group === 'nodes').length;
                        const isLargeGraph = nodeCount > 1000;
                        const defaultAlgorithm = isLargeGraph ? 'dagre' : 'fcose';

                        console.log('Graph size detection:', nodeCount, 'nodes, isLargeGraph:', isLargeGraph, 'algorithm:', defaultAlgorithm);

                        // Update algorithm dropdown to show selected algorithm
                        const algorithmSelect = document.getElementById('layout-algorithm');
                        if (algorithmSelect) {
                            algorithmSelect.value = defaultAlgorithm;
                        }

                        // Show notification for large graphs
                        if (isLargeGraph) {
                            const notification = document.createElement('div');
                            notification.style.cssText = 'position: fixed; top: 80px; right: 20px; background: #2196f3; color: white; padding: 15px 20px; border-radius: 4px; box-shadow: 0 2px 8px rgba(0,0,0,0.2); z-index: 1000; font-size: 14px; max-width: 400px;';
                            notification.innerHTML = '<strong>Large graph detected</strong><br>' + nodeCount.toLocaleString() + ' nodes — using Dagre layout for performance';
                            document.body.appendChild(notification);

                            // Auto-hide notification after 5 seconds
                            setTimeout(() => {
                                notification.style.transition = 'opacity 0.5s';
                                notification.style.opacity = '0';
                                setTimeout(() => notification.remove(), 500);
                            }, 5000);
                        }

                        // Build layout config based on detected algorithm
                        let initialLayout = {};
                        if (defaultAlgorithm === 'dagre') {
                            initialLayout = {
                                name: 'dagre',
                                rankDir: 'TB',
                                ranker: 'network-simplex',
                                nodeSep: 150,
                                rankSep: 225,
                                edgeSep: 10,
                                animate: false,
                                fit: true,
                                padding: 30
                            };
                        } else {
                            initialLayout = {
                                name: 'fcose',
                                quality: 'proof',
                                randomize: false,
                                animate: false,
                                nodeDimensionsIncludeLabels: true,
                                idealEdgeLength: 150,
                                nodeRepulsion: 8000,
                                nestingFactor: 0.1,
                                gravity: 0.25,
                                numIter: 2500,
                                tile: true,
                                tilingPaddingVertical: 20,
                                tilingPaddingHorizontal: 20,
                                gravityRangeCompound: 1.5,
                                gravityCompound: 1.0,
                                gravityRange: 3.8
                            };
                        }

                        // Initialize Cytoscape with auto-detected layout
                        cy = cytoscape({
                            container: container,
                            elements: originalElements,
                            style: [
                                // Package (parent) nodes
                                {
                                    selector: 'node.package',
                                    style: {
                                        'shape': 'roundrectangle',
                                        'background-color': '#f0f8ff',
                                        'background-opacity': 0.05,
                                        'border-width': 3,
                                        'border-color': '#2B7CE9',
                                        'border-style': 'dashed',
                                        'label': 'data(label)',
                                        'text-valign': 'center',
                                        'text-halign': 'center',
                                        'font-size': 18,
                                        'font-weight': 'bold',
                                        'color': '#000',
                                        'text-opacity': 1,
                                        'padding': 25,
                                        'compound-sizing-wrt-labels': 'exclude'
                                    }
                                },
                                // Class (child) nodes
                                {
                                    selector: 'node.class',
                                    style: {
                                        'shape': 'roundrectangle',
                                        'background-color': '#97c2fc',
                                        'border-width': 1,
                                        'border-color': '#2B7CE9',
                                        'label': 'data(label)',
                                        'font-size': 10,
                                        'text-valign': 'center',
                                        'text-halign': 'center',
                                        'text-wrap': 'wrap',
                                        'text-max-width': 180,
                                        'width': 200,
                                        'height': 60
                                    }
                                },
                                // Top coupled packages (with custom color)
                                {
                                    selector: 'node.package[color]',
                                    style: {
                                        'background-color': 'data(color)',
                                        'border-color': 'data(color)'
                                    }
                                },
                                // Edges (default - no labels)
                                {
                                    selector: 'edge',
                                    style: {
                                        'width': 'data(width)',
                                        'line-color': '#ccc',
                                        'target-arrow-color': '#ccc',
                                        'target-arrow-shape': 'triangle',
                                        'curve-style': 'bezier'
                                    }
                                },
                                // Package edges (with labels)
                                {
                                    selector: 'edge.package-edge',
                                    style: {
                                        'label': 'data(label)',
                                        'font-size': 10,
                                        'text-background-color': '#fff',
                                        'text-background-opacity': 1,
                                        'text-background-padding': 3
                                    }
                                },
                                // Cycle edges (purple)
                                {
                                    selector: 'edge[color]',
                                    style: {
                                        'line-color': 'data(color)',
                                        'target-arrow-color': 'data(color)',
                                        'width': 'data(width)'
                                    }
                                },
                                // UML-style dependency types for class-level edges
                                // INHERITANCE: solid line, hollow triangle arrow (generalization)
                                {
                                    selector: 'edge[dependencyType = "INHERITANCE"]',
                                    style: {
                                        'line-style': 'solid',
                                        'line-color': '#2c3e50',
                                        'target-arrow-shape': 'triangle',
                                        'target-arrow-color': '#2c3e50',
                                        'target-arrow-fill': 'hollow',
                                        'width': 2
                                    }
                                },
                                // DEPENDENCY: dashed line, open arrow (uses-a)
                                {
                                    selector: 'edge[dependencyType = "DEPENDENCY"]',
                                    style: {
                                        'line-style': 'dashed',
                                        'line-color': '#7f8c8d',
                                        'target-arrow-shape': 'vee',
                                        'target-arrow-color': '#7f8c8d',
                                        'width': 1.5
                                    }
                                },
                                // COMPOSITION: dotted line, open arrow (has-a)
                                {
                                    selector: 'edge[dependencyType = "COMPOSITION"]',
                                    style: {
                                        'line-style': 'dotted',
                                        'line-color': '#16a085',
                                        'target-arrow-shape': 'vee',
                                        'target-arrow-color': '#16a085',
                                        'width': 1.5
                                    }
                                },
                                // ANNOTATION: dashed line, diamond arrow
                                {
                                    selector: 'edge[dependencyType = "ANNOTATION"]',
                                    style: {
                                        'line-style': 'dashed',
                                        'line-color': '#e67e22',
                                        'target-arrow-shape': 'diamond',
                                        'target-arrow-color': '#e67e22',
                                        'target-arrow-fill': 'hollow',
                                        'width': 1.5
                                    }
                                },
                                // Highlighted nodes
                                {
                                    selector: 'node:selected',
                                    style: {
                                        'border-width': 4,
                                        'border-color': '#ff9800'
                                    }
                                },
                                // Highlighted edges
                                {
                                    selector: 'edge.highlighted',
                                    style: {
                                        'line-color': '#ff9800',
                                        'target-arrow-color': '#ff9800',
                                        'width': 3
                                    }
                                },
                                // Collapsed package nodes (default style)
                                {
                                    selector: 'node.cy-expand-collapse-collapsed-node',
                                    style: {
                                        'shape': 'roundrectangle',
                                        'background-color': '#2B7CE9',
                                        'background-opacity': 0.8,
                                        'border-width': 3,
                                        'border-color': '#333',
                                        'border-style': 'solid',
                                        'label': 'data(label)',
                                        'font-size': 14,
                                        'font-weight': 'bold',
                                        'color': '#fff',
                                        'text-opacity': 1,
                                        'width': 120,
                                        'height': 60
                                    }
                                },
                                // Collapsed package nodes with custom color (top-5 coupled)
                                {
                                    selector: 'node.cy-expand-collapse-collapsed-node[color]',
                                    style: {
                                        'background-color': 'data(color)',
                                        'color': '#fff'
                                    }
                                },
                                // Highlighted collapsed nodes
                                {
                                    selector: 'node.cy-expand-collapse-collapsed-node.highlighted',
                                    style: {
                                        'border-width': 4,
                                        'border-color': '#ff9800'
                                    }
                                },
                                // Meta edges created by expand-collapse extension (mixed collapsed/expanded)
                                {
                                    selector: 'edge.cy-expand-collapse-meta-edge',
                                    style: {
                                        'line-color': '#666',
                                        'target-arrow-color': '#666',
                                        'line-style': 'solid',
                                        'width': 2,
                                        'label': 'data(label)',
                                        'font-size': 10,
                                        'text-background-color': '#fff',
                                        'text-background-opacity': 1,
                                        'text-background-padding': 3
                                    }
                                },
                                // Expanded package nodes (label at top)
                                {
                                    selector: 'node.package.expanded',
                                    style: {
                                        'text-valign': 'top',
                                        'text-margin-y': -10,
                                        'text-opacity': 1,
                                        'color': '#000',
                                        'text-outline-color': '#fff',
                                        'text-outline-width': 2
                                    }
                                }
                            ],
                            layout: initialLayout,
                            minZoom: 0.1,
                            maxZoom: 3,
                            wheelSensitivity: 0.2
                        });

                        // Function to update edge visibility based on package expansion state
                        function updateEdgeVisibility() {
                            // Determine which packages are collapsed
                            const collapsedPackageIds = new Set();

                            // Update package label styling based on expansion state
                            cy.nodes('.package').forEach(pkgNode => {
                                if (pkgNode.hasClass('cy-expand-collapse-collapsed-node')) {
                                    collapsedPackageIds.add(pkgNode.data('id'));
                                    pkgNode.removeClass('expanded');
                                } else if (pkgNode.isParent()) {
                                    pkgNode.addClass('expanded');
                                }
                            });

                            // First, hide ALL meta edges - we'll show aggregated edges from our data instead
                            cy.edges('.cy-expand-collapse-meta-edge').style('display', 'none');

                            // Process all edges
                            cy.edges().forEach(edge => {
                                // Skip meta edges - already hidden above
                                if (edge.hasClass('cy-expand-collapse-meta-edge')) {
                                    return;
                                }

                                const source = edge.source();
                                const target = edge.target();

                                // If either node was removed by collapse, hide the edge
                                if (source.length === 0 || target.length === 0) {
                                    edge.style('display', 'none');
                                    return;
                                }

                                // Handle package-level edges (package to package)
                                if (edge.hasClass('package-edge')) {
                                    const sourceId = source.data('id');
                                    const targetId = target.data('id');

                                    // Check if either package is collapsed or expanded
                                    const sourceCollapsed = collapsedPackageIds.has(sourceId);
                                    const targetCollapsed = collapsedPackageIds.has(targetId);

                                    // Show package edge in 3 cases:
                                    // 1. Both packages collapsed
                                    // 2. Source expanded, target collapsed (aggregated outgoing)
                                    // 3. Source collapsed, target expanded (aggregated incoming)
                                    if (sourceCollapsed || targetCollapsed) {
                                        edge.style('display', 'element');
                                    } else {
                                        edge.style('display', 'none');
                                    }
                                }
                                // Handle class-level edges (class to class)
                                else if (edge.hasClass('class-edge')) {
                                    // Show only if both source and target nodes are visible class nodes
                                    const sourceDisplay = source.style('display');
                                    const targetDisplay = target.style('display');

                                    if (sourceDisplay !== 'none' && targetDisplay !== 'none') {
                                        // Check if internal dependencies should be hidden
                                        const hideInternal = document.getElementById('hide-internal-deps').checked;

                                        if (hideInternal) {
                                            // Hide edge if both classes are in the same package
                                            const sourceParent = source.parent();
                                            const targetParent = target.parent();

                                            if (sourceParent.length > 0 && targetParent.length > 0 &&
                                                sourceParent.data('id') === targetParent.data('id')) {
                                                // Both classes are in the same package - hide this edge
                                                edge.style('display', 'none');
                                            } else {
                                                // Cross-package dependency - show it
                                                edge.style('display', 'element');
                                            }
                                        } else {
                                            // Show all class edges
                                            edge.style('display', 'element');
                                        }
                                    } else {
                                        edge.style('display', 'none');
                                    }
                                }
                            });
                        }

                        // Wait for expand-collapse extension to load, then register it
                        setTimeout(() => {
                            if (cy.expandCollapse) {
                                // Use same algorithm as main layout for expand/collapse
                                const expandCollapseLayout = isLargeGraph ? {
                                    name: 'dagre',
                                    rankDir: 'TB',
                                    ranker: 'network-simplex',
                                    nodeSep: 150,
                                    rankSep: 225,
                                    edgeSep: 10,
                                    animate: true,
                                    fit: false,
                                    padding: 30
                                } : {
                                    name: 'fcose',
                                    animate: true,
                                    randomize: false,
                                    fit: false,
                                    padding: 30
                                };

                                api = cy.expandCollapse({
                                    layoutBy: expandCollapseLayout,
                                    fisheye: false,
                                    animate: true,
                                    undoable: false,
                                    cueEnabled: true,
                                    expandCollapseCuePosition: 'top-left',
                                    expandCollapseCueSize: 20,
                                    expandCollapseCueLineSize: 14,
                                    expandCueImage: undefined,
                                    collapseCueImage: undefined,
                                    expandCollapseCueSensitivity: 1
                                });

                                // Collapse all packages initially
                                cy.nodes('.package').forEach(node => {
                                    if (node.isParent() && node.children().length > 0) {
                                        api.collapse(node);
                                    }
                                });

                                // Update edges after initial collapse
                                setTimeout(() => {
                                    updateEdgeVisibility();
                                    cy.fit(50);
                                    // Show graph after layout is complete
                                    document.getElementById('dependency-graph').style.opacity = '1';

                                    // Trigger coupling filter to apply default 10%
                                    document.getElementById('coupling-filter').dispatchEvent(new Event('change'));
                                }, 100);

                                // Listen for expand/collapse events from the cue buttons
                                cy.on('expandcollapse.afterexpand', function(event) {
                                    setTimeout(() => {
                                        updateEdgeVisibility();
                                        updateTop5Highlighting();
                                    }, 100);
                                });

                                cy.on('expandcollapse.aftercollapse', function(event) {
                                    setTimeout(() => {
                                        updateEdgeVisibility();
                                        updateTop5Highlighting();
                                    }, 100);
                                });
                            } else {
                                console.warn('Cytoscape expand-collapse extension not loaded');
                            }
                        }, 500);

                        // Event handlers
                        // Double-click to expand/collapse packages
                        cy.on('dblclick', 'node.package', function(evt) {
                            const node = evt.target;
                            if (!api) return;

                            if (node.hasClass('cy-expand-collapse-collapsed-node')) {
                                // Expand collapsed package
                                api.expand(node);
                            } else if (node.isParent()) {
                                // Collapse expanded package
                                api.collapse(node);
                            }

                            // Update edge visibility and top 5 after expand/collapse
                            setTimeout(() => {
                                updateEdgeVisibility();
                                updateTop5Highlighting();
                            }, 100);
                        });

                        // Hover highlighting
                        cy.on('mouseover', 'node', function(evt) {
                            const node = evt.target;
                            const connectedEdges = node.connectedEdges();
                            const connectedNodes = connectedEdges.connectedNodes();

                            node.addClass('highlighted');
                            connectedEdges.addClass('highlighted');
                            connectedNodes.addClass('highlighted');
                        });

                        cy.on('mouseout', 'node', function(evt) {
                            cy.elements('.highlighted').removeClass('highlighted');
                        });

                        // Graph filter controls
                        let selectedNode = null;

                        // Expand All button
                        document.getElementById('expand-all-btn').addEventListener('click', function() {
                            if (!cy || !api) return;
                            // Expand collapsed nodes
                            cy.nodes('.cy-expand-collapse-collapsed-node').forEach(node => {
                                api.expand(node);
                            });
                            setTimeout(() => {
                                updateEdgeVisibility();
                                updateTop5Highlighting();
                            }, 100);
                        });

                        // Collapse All button
                        document.getElementById('collapse-all-btn').addEventListener('click', function() {
                            if (!cy || !api) return;
                            // Collapse parent nodes
                            cy.nodes('.package').forEach(node => {
                                if (node.isParent() && node.children().length > 0) {
                                    api.collapse(node);
                                }
                            });
                            setTimeout(() => {
                                updateEdgeVisibility();
                                updateTop5Highlighting();
                            }, 100);
                        });

                        // Coupling percentile filter
                        document.getElementById('coupling-filter').addEventListener('input', function(e) {
                            const percentage = parseInt(e.target.value);
                            document.getElementById('coupling-filter-value').textContent = percentage + '%';
                        });

                        document.getElementById('coupling-filter').addEventListener('change', function(e) {
                            if (!cy) return;
                            const percentage = parseInt(e.target.value);
                            const hideIsolated = document.getElementById('hide-isolated').checked;

                            if (percentage === 0) {
                                // Show all nodes except isolated if that filter is active
                                cy.nodes().forEach(node => {
                                    if (hideIsolated && node.connectedEdges().length === 0) {
                                        node.style('display', 'none');
                                    } else {
                                        node.style('display', 'element');
                                    }
                                });
                            } else {
                                // Calculate coupling threshold based on percentile
                                // Get all nodes with coupling data (exclude parent nodes)
                                const nodesWithCoupling = cy.nodes().filter(node => {
                                    return !node.isParent() && node.data('coupling') !== undefined;
                                });

                                // Sort by coupling (descending)
                                const sortedCouplings = nodesWithCoupling.map(node => node.data('coupling')).sort((a, b) => b - a);

                                // Calculate how many nodes to show based on percentage
                                const countToShow = Math.max(1, Math.ceil(sortedCouplings.length * (percentage / 100)));
                                const thresholdCoupling = sortedCouplings[countToShow - 1] || 0;

                                // Filter nodes by calculated threshold
                                cy.nodes().forEach(node => {
                                    const coupling = node.data('coupling');
                                    if (coupling !== undefined && coupling >= thresholdCoupling) {
                                        node.style('display', 'element');
                                        // Also show parent if child is visible
                                        if (node.parent().length > 0) {
                                            node.parent().style('display', 'element');
                                        }
                                    } else if (!node.isParent()) {
                                        // Hide child nodes below threshold (but not parents)
                                        node.style('display', 'none');
                                    }
                                });

                                // Hide parent nodes with no visible children
                                cy.nodes().filter(node => node.isParent()).forEach(parent => {
                                    const visibleChildren = parent.children().filter(child => child.style('display') === 'element');
                                    if (visibleChildren.length === 0) {
                                        parent.style('display', 'none');
                                    }
                                });

                                // Apply isolated filter on top of coupling filter if active
                                if (hideIsolated) {
                                    cy.nodes().forEach(node => {
                                        if (node.connectedEdges().length === 0) {
                                            node.style('display', 'none');
                                        }
                                    });
                                }
                            }
                            updateEdgeVisibility();
                            updateTop5Highlighting();
                        });

                        // Node search (regex-based like table filter)
                        document.getElementById('node-search').addEventListener('input', function(e) {
                            if (!cy) return;
                            const searchTerm = e.target.value.trim();

                            if (!searchTerm) {
                                // No search term - restore all nodes except isolated if that filter is active
                                const hideIsolated = document.getElementById('hide-isolated').checked;
                                cy.nodes().forEach(node => {
                                    if (hideIsolated && node.connectedEdges().length === 0) {
                                        node.style('display', 'none');
                                    } else {
                                        node.style('display', 'element');
                                    }
                                });
                                updateEdgeVisibility();
                                updateTop5Highlighting();
                                return;
                            }

                            // Try to compile regex
                            let regex;
                            try {
                                regex = new RegExp(searchTerm, 'i');
                            } catch (e) {
                                // Invalid regex - restore all nodes except isolated if that filter is active
                                const hideIsolated = document.getElementById('hide-isolated').checked;
                                cy.nodes().forEach(node => {
                                    if (hideIsolated && node.connectedEdges().length === 0) {
                                        node.style('display', 'none');
                                    } else {
                                        node.style('display', 'element');
                                    }
                                });
                                updateEdgeVisibility();
                                updateTop5Highlighting();
                                return;
                            }

                            // Filter nodes by regex
                            cy.nodes().forEach(node => {
                                const label = node.data('label');
                                const id = node.data('id');
                                if (regex.test(label) || regex.test(id)) {
                                    node.style('display', 'element');
                                    // Also show parent if child matches
                                    if (node.parent().length > 0) {
                                        node.parent().style('display', 'element');
                                    }
                                } else {
                                    node.style('display', 'none');
                                }
                            });

                            updateEdgeVisibility();
                            updateTop5Highlighting();
                        });

                        document.getElementById('clear-search-btn').addEventListener('click', function() {
                            if (!cy) return;
                            document.getElementById('node-search').value = '';
                            cy.nodes().style('display', 'element');
                            cy.nodes().style('opacity', 1);
                            cy.edges().style('opacity', 1);
                            updateEdgeVisibility();
                            updateTop5Highlighting();
                            selectedNode = null;
                            document.getElementById('focus-depth').value = 0;
                            document.getElementById('focus-depth-value').textContent = 'Off';
                        });

                        // Focus mode - track selected node (keep depth persistent)
                        cy.on('select', 'node', function(evt) {
                            selectedNode = evt.target;
                            applyFocusMode();
                        });

                        cy.on('unselect', 'node', function(evt) {
                            selectedNode = null;
                            const depth = parseInt(document.getElementById('focus-depth').value);
                            if (depth === 0) {
                                // Reset opacity when no focus depth is set
                                cy.nodes().style('opacity', 1);
                                cy.edges().style('opacity', 1);
                            }
                            // If depth > 0, keep current opacity state (persistent focus)
                        });

                        // Focus depth slider
                        document.getElementById('focus-depth').addEventListener('input', function(e) {
                            const depth = parseInt(e.target.value);
                            document.getElementById('focus-depth-value').textContent = depth === 0 ? 'Off' : depth + ' hop' + (depth > 1 ? 's' : '');
                        });

                        document.getElementById('focus-depth').addEventListener('change', function(e) {
                            applyFocusMode();
                        });

                        function applyFocusMode() {
                            if (!cy) return;

                            const depth = parseInt(document.getElementById('focus-depth').value);

                            if (depth === 0 || !selectedNode) {
                                // Reset - show all
                                cy.nodes().style('opacity', 1);
                                cy.edges().style('opacity', 1);
                                return;
                            }

                            // Get nodes within depth hops - only following edges, not parent-child relationships
                            let nodesToShow = selectedNode.collection();
                            for (let i = 0; i < depth; i++) {
                                // Get neighbors through edges only (exclude parent/children)
                                const edgeNeighbors = nodesToShow.connectedEdges().connectedNodes();
                                nodesToShow = nodesToShow.union(edgeNeighbors);
                            }

                            // Also include parent packages of all focused nodes
                            const parents = nodesToShow.parents();
                            nodesToShow = nodesToShow.union(parents);

                            // Dim all nodes and edges
                            cy.nodes().style('opacity', 0.2);
                            cy.edges().style('opacity', 0.1);

                            // Highlight nodes within focus (including parents)
                            nodesToShow.style('opacity', 1);

                            // Highlight edges within focus
                            nodesToShow.connectedEdges().forEach(edge => {
                                if (nodesToShow.contains(edge.source()) && nodesToShow.contains(edge.target())) {
                                    edge.style('opacity', 1);
                                }
                            });
                        }

                        // Function to recalculate and apply top 5 highlighting for packages and classes
                        function updateTop5Highlighting() {
                            if (!cy) return;

                            const packagesEnabled = document.getElementById('highlight-top5-packages').checked;
                            const classesEnabled = document.getElementById('highlight-top5-classes').checked;

                            // Reset all package colors and data first
                            cy.nodes('.package').forEach(node => {
                                node.style({
                                    'border-color': '#2B7CE9'
                                });
                                node.data('color', '#2B7CE9');
                            });

                            // Reset all class colors
                            cy.nodes('.class').forEach(node => {
                                node.style({
                                    'background-color': '#97c2fc',
                                    'border-color': '#2B7CE9'
                                });
                            });

                            // Highlight top 5 packages if enabled
                            if (packagesEnabled) {
                                const visiblePackages = cy.nodes('.package').filter(node => {
                                    return node.style('display') !== 'none' && node.style('opacity') > 0;
                                });

                                if (visiblePackages.length > 0) {
                                    const sortedPackages = visiblePackages.sort((a, b) => {
                                        return b.data('coupling') - a.data('coupling');
                                    });

                                    const top5Packages = sortedPackages.slice(0, Math.min(5, sortedPackages.length));

                                    top5Packages.forEach(node => {
                                        node.style({
                                            'border-color': '#ff6b6b'
                                        });
                                        node.data('color', '#ff6b6b');
                                    });
                                }
                            }

                            // Highlight top 5 classes if enabled
                            if (classesEnabled) {
                                const visibleClasses = cy.nodes('.class').filter(node => {
                                    return node.style('display') !== 'none' && node.style('opacity') > 0;
                                });

                                if (visibleClasses.length > 0) {
                                    const sortedClasses = visibleClasses.sort((a, b) => {
                                        return b.data('coupling') - a.data('coupling');
                                    });

                                    const top5Classes = sortedClasses.slice(0, Math.min(5, sortedClasses.length));

                                    top5Classes.forEach(node => {
                                        node.style({
                                            'background-color': '#ffb3b3',
                                            'border-color': '#ff6b6b',
                                            'border-width': 2
                                        });
                                    });
                                }
                            }
                        }

                        // Cycle highlighter - apply default highlighting on load
                        document.getElementById('highlight-cycles').addEventListener('change', function(e) {
                            if (!cy) return;

                            if (e.target.checked) {
                                // Highlight cycle edges with purple
                                cy.edges('[isCycle]').style({
                                    'line-color': '#9b59b6',
                                    'target-arrow-color': '#9b59b6',
                                    'width': 5,
                                    'z-index': 999
                                });
                            } else {
                                // Reset cycle edges to default gray
                                cy.edges('[isCycle]').style({
                                    'line-color': '#ccc',
                                    'target-arrow-color': '#ccc',
                                    'width': 'data(width)',
                                    'z-index': 1
                                });
                            }
                        });

                        // Trigger cycle highlighting on load (since checkbox is checked by default)
                        setTimeout(() => {
                            if (cy && document.getElementById('highlight-cycles').checked) {
                                cy.edges('[isCycle]').style({
                                    'line-color': '#9b59b6',
                                    'target-arrow-color': '#9b59b6',
                                    'width': 5,
                                    'z-index': 999
                                });
                            }
                        }, 600);

                        // Top 5 packages highlighter
                        document.getElementById('highlight-top5-packages').addEventListener('change', function(e) {
                            updateTop5Highlighting();
                        });

                        // Top 5 classes highlighter
                        document.getElementById('highlight-top5-classes').addEventListener('change', function(e) {
                            updateTop5Highlighting();
                        });

                        // Trigger top 5 highlighting on load (since both checkboxes are checked by default)
                        setTimeout(() => {
                            updateTop5Highlighting();
                        }, 600);

                        // Hide isolated nodes
                        document.getElementById('hide-isolated').addEventListener('change', function(e) {
                            if (!cy) return;

                            if (e.target.checked) {
                                // Find and hide nodes with no edges
                                cy.nodes().forEach(node => {
                                    if (node.connectedEdges().length === 0) {
                                        node.style('display', 'none');
                                    }
                                });
                            } else {
                                // When unchecking, only show isolated nodes back if they pass other filters
                                const searchInput = document.getElementById('node-search');
                                const searchTerm = searchInput ? searchInput.value.trim() : '';
                                const couplingThreshold = parseInt(document.getElementById('coupling-filter').value);

                                cy.nodes().forEach(node => {
                                    // Only process isolated nodes (the ones this filter hides)
                                    if (node.connectedEdges().length === 0) {
                                        let shouldShow = true;

                                        // Check search filter
                                        if (searchTerm) {
                                            try {
                                                const regex = new RegExp(searchTerm, 'i');
                                                const label = node.data('label');
                                                const id = node.data('id');
                                                if (!regex.test(label) && !regex.test(id)) {
                                                    shouldShow = false;
                                                }
                                            } catch (e) {
                                                // Invalid regex, show node
                                            }
                                        }

                                        // Check coupling filter
                                        if (couplingThreshold > 0) {
                                            const coupling = node.data('coupling');
                                            if (coupling < couplingThreshold) {
                                                shouldShow = false;
                                            }
                                        }

                                        node.style('display', shouldShow ? 'element' : 'none');
                                    }
                                });
                            }

                            updateEdgeVisibility();
                            updateTop5Highlighting();
                        });

                        // Hide internal dependencies
                        document.getElementById('hide-internal-deps').addEventListener('change', function(e) {
                            if (!cy) return;
                            updateEdgeVisibility();
                        });

                        // Layout algorithm selector
                        document.getElementById('apply-layout-btn').addEventListener('click', function() {
                            if (!cy) return;

                            const algorithm = document.getElementById('layout-algorithm').value;
                            const spacing = parseInt(document.getElementById('node-spacing').value);

                            let layoutConfig = {
                                name: algorithm,
                                animate: true,
                                animationDuration: 500,
                                fit: true,
                                padding: 30
                            };

                            // Add algorithm-specific parameters
                            if (algorithm === 'dagre') {
                                layoutConfig.rankDir = 'TB';  // Top-to-bottom
                                layoutConfig.ranker = 'network-simplex';
                                layoutConfig.nodeSep = spacing;
                                layoutConfig.rankSep = spacing * 1.5;
                                layoutConfig.edgeSep = 10;
                            } else if (algorithm === 'fcose') {
                                layoutConfig.quality = 'proof';
                                layoutConfig.randomize = false;
                                layoutConfig.nodeDimensionsIncludeLabels = true;
                                layoutConfig.idealEdgeLength = spacing;
                                layoutConfig.nodeRepulsion = spacing * 50;
                                layoutConfig.nestingFactor = 0.1;
                                layoutConfig.gravity = 0.25;
                                layoutConfig.numIter = 2500;
                                layoutConfig.tile = true;
                                layoutConfig.tilingPaddingVertical = 20;
                                layoutConfig.tilingPaddingHorizontal = 20;
                                layoutConfig.gravityRangeCompound = 1.5;
                                layoutConfig.gravityCompound = 1.0;
                                layoutConfig.gravityRange = 3.8;
                            } else if (algorithm === 'cose') {
                                layoutConfig.idealEdgeLength = spacing;
                                layoutConfig.nodeRepulsion = spacing * 50;
                                layoutConfig.nodeOverlap = 20;
                                layoutConfig.gravity = 1;
                                layoutConfig.numIter = 1000;
                            } else if (algorithm === 'breadthfirst') {
                                layoutConfig.directed = true;
                                layoutConfig.spacingFactor = spacing / 100;
                            } else if (algorithm === 'circle') {
                                layoutConfig.spacingFactor = 1.5;
                            } else if (algorithm === 'grid') {
                                layoutConfig.spacingFactor = spacing / 100;
                            }

                            const layout = cy.layout(layoutConfig);
                            layout.run();

                            // Update edges after layout
                            setTimeout(() => updateEdgeVisibility(), 600);
                        });

                        // Node spacing slider - update display and apply immediately
                        document.getElementById('node-spacing').addEventListener('input', function(e) {
                            const spacing = parseInt(e.target.value);
                            document.getElementById('node-spacing-value').textContent = spacing;
                        });

                        document.getElementById('node-spacing').addEventListener('change', function(e) {
                            if (!cy) return;

                            const algorithm = document.getElementById('layout-algorithm').value;
                            const spacing = parseInt(e.target.value);

                            let layoutConfig = {
                                name: algorithm,
                                animate: true,
                                animationDuration: 500,
                                fit: false,
                                padding: 30
                            };

                            // Add algorithm-specific parameters
                            if (algorithm === 'dagre') {
                                layoutConfig.rankDir = 'TB';
                                layoutConfig.ranker = 'network-simplex';
                                layoutConfig.nodeSep = spacing;
                                layoutConfig.rankSep = spacing * 1.5;
                                layoutConfig.edgeSep = 10;
                            } else if (algorithm === 'fcose') {
                                layoutConfig.quality = 'proof';
                                layoutConfig.randomize = false;
                                layoutConfig.nodeDimensionsIncludeLabels = true;
                                layoutConfig.idealEdgeLength = spacing;
                                layoutConfig.nodeRepulsion = spacing * 50;
                                layoutConfig.nestingFactor = 0.1;
                                layoutConfig.gravity = 0.25;
                                layoutConfig.numIter = 2500;
                                layoutConfig.tile = true;
                                layoutConfig.tilingPaddingVertical = 20;
                                layoutConfig.tilingPaddingHorizontal = 20;
                                layoutConfig.gravityRangeCompound = 1.5;
                                layoutConfig.gravityCompound = 1.0;
                                layoutConfig.gravityRange = 3.8;
                            } else if (algorithm === 'cose') {
                                layoutConfig.idealEdgeLength = spacing;
                                layoutConfig.nodeRepulsion = spacing * 50;
                                layoutConfig.nodeOverlap = 20;
                                layoutConfig.gravity = 1;
                                layoutConfig.numIter = 1000;
                            } else if (algorithm === 'breadthfirst') {
                                layoutConfig.directed = true;
                                layoutConfig.spacingFactor = spacing / 100;
                            } else if (algorithm === 'circle') {
                                layoutConfig.spacingFactor = spacing / 100;
                            } else if (algorithm === 'grid') {
                                layoutConfig.spacingFactor = spacing / 100;
                            }

                            const layout = cy.layout(layoutConfig);
                            layout.run();

                            setTimeout(() => updateEdgeVisibility(), 600);
                        });

                        // Fit graph button
                        document.getElementById('fit-graph-control-btn').addEventListener('click', function() {
                            if (cy) {
                                cy.fit(50);
                            }
                        });
                    }

                    // Toggle sidebar visibility
                    let sidebarVisible = true;

                    function toggleSidebar(show) {
                        const sidebar = document.getElementById('graph-controls-sidebar');
                        const showBtn = document.getElementById('show-sidebar-btn');
                        const toggleBtn = document.getElementById('toggle-sidebar-btn');

                        if (show) {
                            // Expand sidebar
                            sidebar.style.display = 'flex';
                            showBtn.style.display = 'none';
                            toggleBtn.textContent = '«';
                            toggleBtn.title = 'Collapse sidebar';
                            sidebarVisible = true;
                        } else {
                            // Collapse sidebar
                            sidebar.style.display = 'none';
                            showBtn.style.display = 'block';
                            toggleBtn.textContent = '»';
                            toggleBtn.title = 'Expand sidebar';
                            sidebarVisible = false;
                        }

                        // Resize graph to fit new space
                        if (cy) {
                            setTimeout(() => {
                                cy.resize();
                                cy.fit(50);
                            }, 100);
                        }
                    }

                    document.getElementById('toggle-sidebar-btn').addEventListener('click', function() {
                        toggleSidebar(!sidebarVisible);
                    });

                    document.getElementById('show-sidebar-btn').addEventListener('click', function() {
                        toggleSidebar(true);
                    });

                    // Collapse/expand graph section
                    document.getElementById('collapse-graph-btn').addEventListener('click', function() {
                        const content = document.getElementById('graph-content');
                        const btn = this;
                        if (content.classList.contains('collapsed')) {
                            content.classList.remove('collapsed');
                            btn.textContent = '−';
                            btn.title = 'Collapse section';
                            if (cy) {
                                setTimeout(() => cy.resize(), 100);
                            }
                        } else {
                            content.classList.add('collapsed');
                            btn.textContent = '+';
                            btn.title = 'Expand section';
                        }
                    });

                    // Collapse/expand cycles section
                    const collapseCyclesBtn = document.getElementById('collapse-cycles-btn');
                    if (collapseCyclesBtn) {
                        collapseCyclesBtn.addEventListener('click', function() {
                            const content = document.getElementById('cycles-content');
                            const btn = this;
                            if (content.classList.contains('collapsed')) {
                                content.classList.remove('collapsed');
                                btn.textContent = '−';
                                btn.title = 'Collapse section';
                            } else {
                                content.classList.add('collapsed');
                                btn.textContent = '+';
                                btn.title = 'Expand section';
                            }
                        });
                    }

                    // Cycle filter functionality
                    const cycleSearch = document.getElementById('cycle-search');
                    const clearCycleFilterBtn = document.getElementById('clear-cycle-filter-btn');
                    const cycleCount = document.getElementById('cycle-count');
                    const cyclesList = document.getElementById('cycles-list');

                    if (cycleSearch && cyclesList) {
                        const allCycles = cyclesList.querySelectorAll('.cycle-item');
                        const totalCycles = allCycles.length;

                        function filterCycles() {
                            const searchTerm = cycleSearch.value.toLowerCase().trim();
                            let visibleCount = 0;

                            allCycles.forEach(cycle => {
                                const cycleText = cycle.textContent.toLowerCase();
                                if (searchTerm === '' || cycleText.includes(searchTerm)) {
                                    cycle.style.display = '';
                                    visibleCount++;
                                } else {
                                    cycle.style.display = 'none';
                                }
                            });

                            cycleCount.textContent = `Showing ${"$"}{visibleCount} of ${"$"}{totalCycles}`;
                        }

                        cycleSearch.addEventListener('input', filterCycles);

                        if (clearCycleFilterBtn) {
                            clearCycleFilterBtn.addEventListener('click', function() {
                                cycleSearch.value = '';
                                filterCycles();
                                cycleSearch.focus();
                            });
                        }
                    }

                    // Collapse/expand packages section
                    document.getElementById('collapse-packages-btn').addEventListener('click', function() {
                        const content = document.getElementById('packages-content');
                        const btn = this;
                        if (content.classList.contains('collapsed')) {
                            content.classList.remove('collapsed');
                            btn.textContent = '−';
                            btn.title = 'Collapse section';
                        } else {
                            content.classList.add('collapsed');
                            btn.textContent = '+';
                            btn.title = 'Expand section';
                        }
                    });

                    // Collapse/expand classes section
                    document.getElementById('collapse-classes-btn').addEventListener('click', function() {
                        const content = document.getElementById('classes-content');
                        const btn = this;
                        if (content.classList.contains('collapsed')) {
                            content.classList.remove('collapsed');
                            btn.textContent = '−';
                            btn.title = 'Collapse section';
                        } else {
                            content.classList.add('collapsed');
                            btn.textContent = '+';
                            btn.title = 'Expand section';
                        }
                    });

                    // Fullscreen toggle
                    document.getElementById('fullscreen-btn').addEventListener('click', function() {
                        const section = document.querySelector('.graph-section');
                        const btn = this;
                        if (section.classList.contains('fullscreen')) {
                            section.classList.remove('fullscreen');
                            btn.textContent = '⛶';
                            btn.title = 'Open in fullscreen';
                        } else {
                            section.classList.add('fullscreen');
                            btn.textContent = '⛶';
                            btn.title = 'Exit fullscreen';
                            // Resize and fit the graph when entering fullscreen
                            if (cy) {
                                setTimeout(() => {
                                    cy.resize();
                                    cy.fit(50);
                                }, 100);
                            }
                        }
                    });

                    // Table helper functions
                    function initializeTableSorting(tableId, paginationUpdateFn) {
                        const table = document.getElementById(tableId);
                        if (!table) return;

                        const headers = table.querySelectorAll('th[data-sort]');
                        headers.forEach((header, index) => {
                            header.addEventListener('click', function() {
                                sortTableByColumn(table, index, paginationUpdateFn);
                            });
                        });
                    }

                    function sortTableByColumn(table, columnIndex, paginationUpdateFn) {
                        const tbody = table.querySelector('tbody');
                        const rows = Array.from(tbody.querySelectorAll('tr'));
                        const header = table.querySelectorAll('th')[columnIndex];
                        const sortType = header.dataset.sort;

                        const currentOrder = header.getAttribute('aria-sort');
                        const ascending = currentOrder !== 'ascending';

                        rows.sort((rowA, rowB) => {
                            const cellA = rowA.cells[columnIndex].textContent.trim();
                            const cellB = rowB.cells[columnIndex].textContent.trim();

                            if (sortType === 'number') {
                                return compareNumeric(cellA, cellB, ascending);
                            } else {
                                return compareText(cellA, cellB, ascending);
                            }
                        });

                        rows.forEach(row => tbody.appendChild(row));

                        table.querySelectorAll('th[aria-sort]').forEach(th => {
                            th.removeAttribute('aria-sort');
                            const indicator = th.querySelector('.sort-indicator');
                            if (indicator) indicator.textContent = '';
                        });

                        header.setAttribute('aria-sort', ascending ? 'ascending' : 'descending');
                        const indicator = header.querySelector('.sort-indicator');
                        if (indicator) {
                            indicator.textContent = ascending ? ' \u25B2' : ' \u25BC';
                        }

                        if (paginationUpdateFn) paginationUpdateFn();
                    }

                    function compareNumeric(a, b, ascending) {
                        const aVal = parseFloat(a);
                        const bVal = parseFloat(b);

                        const aIsNA = isNaN(aVal) || a === 'N/A';
                        const bIsNA = isNaN(bVal) || b === 'N/A';

                        if (aIsNA && bIsNA) return 0;
                        if (aIsNA) return 1;
                        if (bIsNA) return -1;

                        return ascending ? (aVal - bVal) : (bVal - aVal);
                    }

                    function compareText(a, b, ascending) {
                        const comparison = a.localeCompare(b);
                        return ascending ? comparison : -comparison;
                    }

                    function initializePagination(tableId, pageSizeId, pageInfoId, firstBtnId, prevBtnId, nextBtnId, lastBtnId) {
                        const table = document.getElementById(tableId);
                        const pageSizeSelect = document.getElementById(pageSizeId);
                        const pageInfo = document.getElementById(pageInfoId);
                        const firstBtn = document.getElementById(firstBtnId);
                        const prevBtn = document.getElementById(prevBtnId);
                        const nextBtn = document.getElementById(nextBtnId);
                        const lastBtn = document.getElementById(lastBtnId);

                        if (!table || !pageSizeSelect || !pageInfo || !firstBtn || !prevBtn || !nextBtn || !lastBtn) return;

                        let currentPage = 1;
                        let pageSize = parseInt(pageSizeSelect.value);

                        function getVisibleRows() {
                            const tbody = table.querySelector('tbody');
                            if (!tbody) return [];
                            return Array.from(tbody.querySelectorAll('tr')).filter(row => row.style.display !== 'none');
                        }

                        function updatePagination() {
                            const visibleRows = getVisibleRows();
                            const totalRows = visibleRows.length;

                            if (pageSize === 'all' || pageSizeSelect.value === 'all') {
                                visibleRows.forEach(row => row.classList.remove('page-hidden'));
                                pageInfo.textContent = 'Showing all ' + totalRows + ' rows';
                                firstBtn.disabled = true;
                                prevBtn.disabled = true;
                                nextBtn.disabled = true;
                                lastBtn.disabled = true;
                                return;
                            }

                            const totalPages = Math.max(1, Math.ceil(totalRows / pageSize));
                            currentPage = Math.min(currentPage, totalPages);
                            currentPage = Math.max(1, currentPage);

                            const startIndex = (currentPage - 1) * pageSize;
                            const endIndex = startIndex + pageSize;

                            visibleRows.forEach((row, index) => {
                                if (index >= startIndex && index < endIndex) {
                                    row.classList.remove('page-hidden');
                                } else {
                                    row.classList.add('page-hidden');
                                }
                            });

                            pageInfo.textContent = 'Page ' + currentPage + ' of ' + totalPages;
                            firstBtn.disabled = currentPage === 1;
                            prevBtn.disabled = currentPage === 1;
                            nextBtn.disabled = currentPage === totalPages;
                            lastBtn.disabled = currentPage === totalPages;
                        }

                        pageSizeSelect.addEventListener('change', function() {
                            pageSize = this.value === 'all' ? 'all' : parseInt(this.value);
                            currentPage = 1;
                            updatePagination();
                        });

                        firstBtn.addEventListener('click', function() {
                            currentPage = 1;
                            updatePagination();
                        });

                        prevBtn.addEventListener('click', function() {
                            if (currentPage > 1) {
                                currentPage--;
                                updatePagination();
                            }
                        });

                        nextBtn.addEventListener('click', function() {
                            const visibleRows = getVisibleRows();
                            const totalPages = Math.ceil(visibleRows.length / pageSize);
                            if (currentPage < totalPages) {
                                currentPage++;
                                updatePagination();
                            }
                        });

                        lastBtn.addEventListener('click', function() {
                            const visibleRows = getVisibleRows();
                            const totalPages = Math.ceil(visibleRows.length / pageSize);
                            currentPage = totalPages;
                            updatePagination();
                        });

                        updatePagination();
                        return updatePagination;
                    }

                    function initializeTableFilter(inputId, clearBtnId, tableId, paginationUpdateFn) {
                        const input = document.getElementById(inputId);
                        const clearBtn = document.getElementById(clearBtnId);
                        const table = document.getElementById(tableId);

                        if (!input || !clearBtn || !table) return;

                        function applyFilter() {
                            const regexInput = input.value.trim();
                            const tbody = table.querySelector('tbody');
                            if (!tbody) return;

                            const rows = tbody.querySelectorAll('tr');

                            if (!regexInput) {
                                rows.forEach(row => row.style.display = '');
                                if (paginationUpdateFn) paginationUpdateFn();
                                return;
                            }

                            let regex;
                            try {
                                regex = new RegExp(regexInput, 'i');
                            } catch (e) {
                                rows.forEach(row => row.style.display = '');
                                if (paginationUpdateFn) paginationUpdateFn();
                                return;
                            }

                            rows.forEach(row => {
                                const firstCell = row.querySelector('td');
                                if (firstCell) {
                                    const text = firstCell.textContent;
                                    if (regex.test(text)) {
                                        row.style.display = '';
                                    } else {
                                        row.style.display = 'none';
                                    }
                                }
                            });

                            if (paginationUpdateFn) paginationUpdateFn();
                        }

                        input.addEventListener('input', applyFilter);
                        clearBtn.addEventListener('click', function() {
                            input.value = '';
                            applyFilter();
                        });
                    }

                    // Package row click handler - filter class table by package
                    document.querySelectorAll('.package-row').forEach(row => {
                        row.addEventListener('click', function() {
                            const pkgName = this.dataset.package;
                            const classFilterInput = document.getElementById('class-table-filter');
                            if (classFilterInput) {
                                // Use exact package match: must be followed by a dot (for class name)
                                classFilterInput.value = '^' + escapeRegex(pkgName) + '\\.';
                                classFilterInput.dispatchEvent(new Event('input', { bubbles: true }));
                                // Scroll to class table
                                document.getElementById('classes-content').scrollIntoView({ behavior: 'smooth' });
                            }
                        });
                    });

                    function escapeRegex(str) {
                        return str.replace(/[.*+?^${'$'}{}()|[\]\\]/g, '\\${'$'}&');
                    }

                    // Initialize package and class table sorting, filtering, and pagination on load
                    document.addEventListener('DOMContentLoaded', function() {
                        // Package table
                        const packagePaginationUpdate = initializePagination(
                            'package-metrics-table',
                            'package-page-size',
                            'package-page-info',
                            'package-first-page',
                            'package-prev-page',
                            'package-next-page',
                            'package-last-page'
                        );
                        initializeTableSorting('package-metrics-table', packagePaginationUpdate);
                        initializeTableFilter('package-table-filter', 'clear-package-filter-btn', 'package-metrics-table', packagePaginationUpdate);

                        // Class table
                        const classPaginationUpdate = initializePagination(
                            'class-metrics-table',
                            'class-page-size',
                            'class-page-info',
                            'class-first-page',
                            'class-prev-page',
                            'class-next-page',
                            'class-last-page'
                        );
                        initializeTableSorting('class-metrics-table', classPaginationUpdate);
                        initializeTableFilter('class-table-filter', 'clear-class-filter-btn', 'class-metrics-table', classPaginationUpdate);

                        // ========== DSM Modal Initialization ==========
                        initializeDsmModal();

                        // ========== Visualization Wizards Initialization ==========
                        initializeTreemapWizard();
                        initializeScatterWizard();
                    });

                    // ========== DSM Modal Functions ==========

                    function initializeDsmModal() {
                        const openBtn = document.getElementById('open-dsm-btn');
                        const modal = document.getElementById('dsm-modal');
                        ${DsmScripts.zoomControls}

                        // Setup export functionality
                        setupDsmExport();

                        // Setup ordering selector ONCE on page load
                        setupDsmOrdering({
                            alphabetical: dsmAnalysis.alphabetical,
                            layered: dsmAnalysis.layered,
                            clustered: dsmAnalysis.clustered,
                            partitionResult: dsmAnalysis.partitionResult,
                            clusterResult: dsmAnalysis.clusterResult
                        });

                        // Open DSM modal
                        openBtn.addEventListener('click', function() {
                            // Get currently visible packages from the table
                            const visiblePackages = getVisiblePackageNames();

                            // Filter DSM to show only visible packages
                            const filteredDsm = filterDsmByPackages(dsmAnalysis, visiblePackages);

                            // Store filtered DSM for ordering changes
                            window.currentFilteredDsm = filteredDsm;

                            // Show modal
                            modal.classList.add('active');

                            // Render initial alphabetical view with filtered packages
                            requestAnimationFrame(() => {
                                renderDsmTable(filteredDsm.alphabetical);
                                renderAnalysisPanel('alphabetical', filteredDsm.partitionResult);
                                updateZoom(1.0);
                            });
                        });

                        // Close modal
                        closeBtn.addEventListener('click', function() {
                            // Clear class-level state when closing
                            delete window.dsmBreadcrumb;
                            delete window.classLevelPackages;
                            delete window.previousDsmData;
                            delete window.currentFilteredDsm;
                            modal.classList.remove('active');
                        });

                        // Close modal on escape key
                        document.addEventListener('keydown', function(e) {
                            if (e.key === 'Escape' && modal.classList.contains('active')) {
                                // Clear class-level state when closing
                                delete window.dsmBreadcrumb;
                                delete window.classLevelPackages;
                                delete window.previousDsmData;
                                delete window.currentFilteredDsm;
                                modal.classList.remove('active');
                            }
                        });

                        // Close modal on backdrop click
                        modal.addEventListener('click', function(e) {
                            if (e.target === modal) {
                                // Clear class-level state when closing
                                delete window.dsmBreadcrumb;
                                delete window.classLevelPackages;
                                delete window.previousDsmData;
                                delete window.currentFilteredDsm;
                                modal.classList.remove('active');
                            }
                        });
                    }

                    function getVisiblePackageNames() {
                        const packageRows = document.querySelectorAll('#package-metrics-table tbody tr');
                        const packageNames = [];

                        packageRows.forEach(row => {
                            // Check both pagination (page-hidden class) and filter (style.display)
                            const isHiddenByPagination = row.classList.contains('page-hidden');
                            const isHiddenByFilter = row.style.display === 'none';

                            if (!isHiddenByPagination && !isHiddenByFilter) {
                                const nameCell = row.querySelector('td:first-child');
                                if (nameCell) {
                                    packageNames.push(nameCell.textContent.trim());
                                }
                            }
                        });

                        return packageNames;
                    }

                    function filterDsmByPackages(fullDsm, packageNames) {
                        const packageSet = new Set(packageNames);

                        // Filter each ordering
                        return {
                            alphabetical: filterSingleDsm(fullDsm.alphabetical, packageSet),
                            layered: filterSingleDsm(fullDsm.layered, packageSet),
                            clustered: filterSingleDsm(fullDsm.clustered, packageSet),
                            partitionResult: filterPartitionResult(fullDsm.partitionResult, packageSet),
                            clusterResult: filterClusterResult(fullDsm.clusterResult, packageSet)
                        };
                    }

                    function filterSingleDsm(dsmData, packageSet) {
                        // Filter elements
                        const filteredElements = dsmData.elements.filter(elem => packageSet.has(elem.id));
                        const elementIds = new Set(filteredElements.map(elem => elem.id));

                        // Create index mapping
                        const oldToNew = {};
                        filteredElements.forEach((elem, newIdx) => {
                            const oldIdx = dsmData.elements.findIndex(e => e.id === elem.id);
                            oldToNew[oldIdx] = newIdx;
                        });

                        // Filter matrix
                        const filteredMatrix = [];
                        dsmData.matrix.forEach((row, i) => {
                            if (elementIds.has(dsmData.elements[i].id)) {
                                const filteredRow = [];
                                row.forEach((cell, j) => {
                                    if (elementIds.has(dsmData.elements[j].id)) {
                                        filteredRow.push(cell);
                                    }
                                });
                                filteredMatrix.push(filteredRow);
                            }
                        });

                        return {
                            elements: filteredElements,
                            matrix: filteredMatrix
                        };
                    }

                    function filterPartitionResult(result, packageSet) {
                        return {
                            ordering: result.ordering.filter(pkg => packageSet.has(pkg)),
                            layers: result.layers
                                .map(layer => ({
                                    packages: layer.packages.filter(pkg => packageSet.has(pkg)),
                                    level: layer.level
                                }))
                                .filter(layer => layer.packages.length > 0),
                            tangles: result.tangles
                                .map(tangle => ({
                                    packages: tangle.packages.filter(pkg => packageSet.has(pkg)),
                                    internalDependencies: tangle.internalDependencies
                                }))
                                .filter(tangle => tangle.packages.length > 1),
                            feedbackDependencies: result.feedbackDependencies.filter(dep =>
                                packageSet.has(dep.from) && packageSet.has(dep.to)
                            ),
                            layerQuality: result.layerQuality
                        };
                    }

                    function filterClusterResult(result, packageSet) {
                        return {
                            ordering: result.ordering.filter(pkg => packageSet.has(pkg)),
                            clusters: result.clusters
                                .map(cluster => ({
                                    name: cluster.name,
                                    packages: cluster.packages.filter(pkg => packageSet.has(pkg))
                                }))
                                .filter(cluster => cluster.packages.length > 0),
                            modularity: result.modularity
                        };
                    }

                    function setupDsmOrdering(fullDsm) {
                        const selector = document.getElementById('dsm-ordering');
                        if (!selector) return;

                        // Setup color mode selector
                        setupColorMode();

                        // Add ordering change listener
                        selector.addEventListener('change', function(e) {
                            const ordering = e.target.value;

                            // Check if we're in class-level view
                            if (window.dsmBreadcrumb && window.classLevelPackages) {
                                // Class-level: rebuild with new ordering and generate analysis
                                const { fromPackage, toPackage } = window.classLevelPackages;
                                const classDsm = buildClassDsmData(fromPackage, toPackage, ordering);
                                window.currentDsmData = classDsm;
                                renderDsmTable(classDsm);

                                // Generate and show analysis for class-level if not alphabetical
                                let analysisData = null;
                                if (ordering === 'layered') {
                                    analysisData = analyzeClassDsmLayers(classDsm);
                                } else if (ordering === 'clustered') {
                                    analysisData = analyzeClassDsmClusters(classDsm);
                                }
                                renderAnalysisPanel(ordering, analysisData);
                            } else {
                                // Package-level ordering - use filtered DSM if available
                                const dsm = window.currentFilteredDsm || fullDsm;
                                let dsmData, analysisData;

                                if (ordering === 'alphabetical') {
                                    dsmData = dsm.alphabetical;
                                    analysisData = null;
                                } else if (ordering === 'layered') {
                                    dsmData = dsm.layered;
                                    analysisData = dsm.partitionResult;
                                } else if (ordering === 'clustered') {
                                    dsmData = dsm.clustered;
                                    analysisData = dsm.clusterResult;
                                }

                                renderDsmTable(dsmData);
                                renderAnalysisPanel(ordering, analysisData);
                            }
                        });
                    }

                    /**
                     * Canvas-based DSM renderer for high performance with large matrices.
                     */
                    class DsmCanvasRenderer {
                        constructor(canvasElement, dsmData) {
                            this.canvas = canvasElement;
                            this.ctx = this.canvas.getContext('2d', { alpha: false });
                            this.data = dsmData;

                            // Rendering configuration
                            this.cellSize = 24; // Base cell size in pixels
                            this.zoom = 1.0;
                            this.minZoom = 0.3;
                            this.maxZoom = 3.0;

                            // Package groups for class-level DSM
                            this.packageGroups = this.detectPackageGroups();

                            // Header sizes will be calculated dynamically based on content
                            this.basePackageHeaderSize = this.packageGroups.length > 1 ? 50 : 0; // Increased from 30
                            this.baseClassHeaderSize = 120;

                            // Calculate actual header sizes based on content
                            this.updateHeaderSizes();

                            // Viewport for virtual scrolling
                            this.viewport = { x: 0, y: 0 };

                            // Interaction state
                            this.highlightRow = -1;
                            this.highlightCol = -1;
                            this.isPanning = false;
                            this.panStart = { x: 0, y: 0 };

                            // Color mode
                            this.colorMode = 'type';

                            // Setup canvas size
                            this.resizeCanvas();

                            // Render initial view
                            this.render();
                        }

                        detectPackageGroups() {
                            const groups = [];
                            let currentGroup = null;

                            this.data.elements.forEach((elem, idx) => {
                                if (elem.packageName) {
                                    if (!currentGroup || currentGroup.packageName !== elem.packageName) {
                                        currentGroup = {
                                            packageName: elem.packageName,
                                            startIdx: idx,
                                            endIdx: idx,
                                            count: 1
                                        };
                                        groups.push(currentGroup);
                                    } else {
                                        currentGroup.endIdx = idx;
                                        currentGroup.count++;
                                    }
                                }
                            });

                            return groups;
                        }

                        updateHeaderSizes() {
                            // Calculate required header sizes based on text content at current zoom
                            const classFontSize = Math.max(7, Math.min(14, this.cellSize * this.zoom * 0.6));
                            const pkgFontSize = Math.max(8, Math.min(12, 9 * this.zoom));

                            // Set up temp context for measuring
                            this.ctx.font = classFontSize + 'px Arial';

                            // Find longest class label
                            let maxClassWidth = this.baseClassHeaderSize;
                            this.data.elements.forEach(elem => {
                                const width = this.ctx.measureText(elem.label).width + 15; // +15 for padding
                                if (width > maxClassWidth) maxClassWidth = width;
                            });

                            this.classHeaderSize = maxClassWidth;

                            // Find longest package name if we have package groups
                            let maxPackageWidth = this.basePackageHeaderSize;
                            if (this.packageGroups.length > 1) {
                                this.ctx.font = 'bold ' + pkgFontSize + 'px Arial';
                                this.packageGroups.forEach(group => {
                                    const width = this.ctx.measureText(group.packageName).width + 15;
                                    if (width > maxPackageWidth) maxPackageWidth = width;
                                });
                                this.packageHeaderSize = Math.max(this.basePackageHeaderSize, maxPackageWidth);
                            } else {
                                this.packageHeaderSize = 0;
                            }

                            this.headerSize = this.packageHeaderSize + this.classHeaderSize;
                        }

                        resizeCanvas() {
                            const wrapper = this.canvas.parentElement;
                            const dpr = window.devicePixelRatio || 1;

                            this.canvas.width = wrapper.clientWidth * dpr;
                            this.canvas.height = wrapper.clientHeight * dpr;
                            this.canvas.style.width = wrapper.clientWidth + 'px';
                            this.canvas.style.height = wrapper.clientHeight + 'px';

                            // Reset transform and reapply DPR scaling
                            this.ctx.setTransform(1, 0, 0, 1, 0, 0);
                            this.ctx.scale(dpr, dpr);

                            this.viewportWidth = wrapper.clientWidth;
                            this.viewportHeight = wrapper.clientHeight;
                        }

                        render() {
                            // Clear canvas
                            this.ctx.fillStyle = '#ffffff';
                            this.ctx.fillRect(0, 0, this.viewportWidth, this.viewportHeight);

                            // Calculate visible range
                            const visibleRange = this.getVisibleCells();

                            // Draw cells
                            for (let i = visibleRange.startRow; i <= visibleRange.endRow; i++) {
                                for (let j = visibleRange.startCol; j <= visibleRange.endCol; j++) {
                                    if (i < this.data.matrix.length && j < this.data.matrix[i].length) {
                                        this.drawCell(i, j, this.data.matrix[i][j]);
                                    }
                                }
                            }

                            // Draw package boundaries
                            if (this.packageGroups.length > 0) {
                                this.drawPackageBoundaries();
                            }

                            // Draw headers (on top of cells)
                            this.drawHeaders();
                        }

                        getVisibleCells() {
                            const scaledCellSize = this.cellSize * this.zoom;

                            return {
                                startRow: Math.max(0, Math.floor(-this.viewport.y / scaledCellSize)),
                                endRow: Math.min(
                                    this.data.elements.length - 1,
                                    Math.ceil((-this.viewport.y + this.viewportHeight) / scaledCellSize)
                                ),
                                startCol: Math.max(0, Math.floor(-this.viewport.x / scaledCellSize)),
                                endCol: Math.min(
                                    this.data.elements.length - 1,
                                    Math.ceil((-this.viewport.x + this.viewportWidth) / scaledCellSize)
                                )
                            };
                        }

                        drawCell(row, col, cell) {
                            const scaledSize = this.cellSize * this.zoom;
                            const x = this.headerSize + col * scaledSize + this.viewport.x;
                            const y = this.headerSize + row * scaledSize + this.viewport.y;

                            // Skip if outside viewport
                            if (x + scaledSize < 0 || y + scaledSize < 0 ||
                                x > this.viewportWidth || y > this.viewportHeight) {
                                return;
                            }

                            // Draw background
                            this.ctx.fillStyle = this.getCellColor(cell, row, col);
                            this.ctx.fillRect(x, y, scaledSize, scaledSize);

                            // Draw highlight if this row/col is highlighted
                            if (row === this.highlightRow || col === this.highlightCol) {
                                this.ctx.fillStyle = 'rgba(255, 235, 59, 0.3)';
                                this.ctx.fillRect(x, y, scaledSize, scaledSize);
                            }

                            // Draw value text
                            if (cell.value > 0 || cell.type === 'SELF') {
                                const fontSize = Math.max(6, Math.min(20, scaledSize * 0.6));
                                this.ctx.fillStyle = cell.type === 'SELF' ? '#ffffff' : '#000000';
                                this.ctx.font = `bold ${"$"}{fontSize}px Arial`;
                                this.ctx.textAlign = 'center';
                                this.ctx.textBaseline = 'middle';
                                this.ctx.fillText(String(cell.value), x + scaledSize / 2, y + scaledSize / 2);
                            }

                            // Draw border
                            this.ctx.strokeStyle = '#ddd';
                            this.ctx.lineWidth = 0.5;
                            this.ctx.strokeRect(x, y, scaledSize, scaledSize);
                        }

                        getCellColor(cell, row, col) {
                            if (this.colorMode === 'strength') {
                                if (cell.type === 'SELF') return '#2196f3';
                                if (cell.type === 'NONE') return '#fafafa';

                                // Find max value for normalization
                                let maxVal = 1;
                                this.data.matrix.forEach(r => r.forEach(c => {
                                    if (c.type !== 'SELF' && c.value > maxVal) maxVal = c.value;
                                }));

                                const intensity = Math.min(9, Math.ceil((cell.value / maxVal) * 9));
                                const colors = [
                                    '#f8f9fa', '#e3f2fd', '#bbdefb', '#90caf9', '#64b5f6',
                                    '#42a5f5', '#2196f3', '#1e88e5', '#1976d2', '#1565c0'
                                ];
                                return colors[intensity];
                            } else if (this.colorMode === 'instability') {
                                if (cell.type === 'SELF') return '#2196f3';
                                if (cell.type === 'NONE') return '#fafafa';

                                const elem = this.data.elements[row];
                                const inst = elem.metrics?.instability || 0.5;

                                if (inst < ${thresholds.js("instabilityNode", 0)}) return '#c8e6c9'; // Stable - green
                                if (inst < ${thresholds.js(
                        "instabilityNode",
                        1
                    )}) return '#fff9c4'; // Balanced - yellow
                                return '#ffcdd2'; // Unstable - red
                            } else {
                                // Type-based (default)
                                switch (cell.type) {
                                    case 'SELF': return '#2196f3';      // Blue
                                    case 'FORWARD': return '#4caf50';   // Green
                                    case 'BACKWARD': return '#f44336';  // Red
                                    case 'CYCLE': return '#9b59b6';     // Purple (same as package-level)
                                    default: return '#fafafa';          // Light gray
                                }
                            }
                        }

                        drawPackageBoundaries() {
                            if (!this.packageGroups || this.packageGroups.length <= 1) return;

                            const scaledSize = this.cellSize * this.zoom;

                            this.ctx.strokeStyle = '#3f51b5';
                            this.ctx.lineWidth = Math.max(1.5, 2 * this.zoom);

                            this.packageGroups.forEach((group, idx) => {
                                if (idx === 0) return; // Skip first group boundary

                                const boundaryIdx = group.startIdx;

                                // Screen position of boundary - align with cell edges
                                const screenX = this.headerSize + boundaryIdx * scaledSize + this.viewport.x;
                                const screenY = this.headerSize + boundaryIdx * scaledSize + this.viewport.y;

                                // Vertical line at this boundary - from package header through matrix
                                if (screenX >= this.headerSize && screenX <= this.viewportWidth) {
                                    this.ctx.beginPath();
                                    this.ctx.moveTo(screenX, this.packageHeaderSize); // Start after package header
                                    this.ctx.lineTo(screenX, this.viewportHeight);
                                    this.ctx.stroke();
                                }

                                // Horizontal line at this boundary - from package header through matrix
                                if (screenY >= this.headerSize && screenY <= this.viewportHeight) {
                                    this.ctx.beginPath();
                                    this.ctx.moveTo(this.packageHeaderSize, screenY); // Start after package header
                                    this.ctx.lineTo(this.viewportWidth, screenY);
                                    this.ctx.stroke();
                                }
                            });
                        }

                        drawHeaders() {
                            const scaledSize = this.cellSize * this.zoom;
                            const visibleRange = this.getVisibleCells();

                            // Draw header backgrounds
                            this.ctx.fillStyle = '#f5f5f5';
                            this.ctx.fillRect(0, 0, this.viewportWidth, this.headerSize);
                            this.ctx.fillRect(0, 0, this.headerSize, this.viewportHeight);

                            // If we have package groups, draw two-tier headers
                            if (this.packageGroups.length > 1) {
                                this.drawTwoTierHeaders(visibleRange, scaledSize);
                            } else {
                                this.drawSingleTierHeaders(visibleRange, scaledSize);
                            }
                        }

                        drawSingleTierHeaders(visibleRange, scaledSize) {
                            const fontSize = Math.max(7, Math.min(14, this.cellSize * this.zoom * 0.6));

                            // Row labels
                            for (let i = visibleRange.startRow; i <= visibleRange.endRow; i++) {
                                const y = this.headerSize + i * scaledSize + this.viewport.y;
                                const elem = this.data.elements[i];

                                // Only draw if visible
                                if (y + scaledSize < this.headerSize || y > this.viewportHeight) continue;

                                if (i === this.highlightRow) {
                                    this.ctx.fillStyle = '#fff9c4';
                                    this.ctx.fillRect(0, y, this.headerSize, scaledSize);
                                }

                                this.ctx.fillStyle = '#2c3e50';
                                this.ctx.font = `${"$"}{fontSize}px Arial`;
                                this.ctx.textAlign = 'right';
                                this.ctx.textBaseline = 'middle';

                                // Always show full label - header size is calculated to fit
                                this.ctx.fillText(elem.label, this.headerSize - 5, y + scaledSize / 2);
                            }

                            // Column labels
                            for (let j = visibleRange.startCol; j <= visibleRange.endCol; j++) {
                                const x = this.headerSize + j * scaledSize + this.viewport.x;
                                const elem = this.data.elements[j];

                                // Only draw if visible
                                if (x + scaledSize < this.headerSize || x > this.viewportWidth) continue;

                                if (j === this.highlightCol) {
                                    this.ctx.fillStyle = '#fff9c4';
                                    this.ctx.fillRect(x, 0, scaledSize, this.headerSize);
                                }

                                this.ctx.save();
                                this.ctx.translate(x + scaledSize / 2, this.headerSize - 5);
                                this.ctx.rotate(-Math.PI / 2);
                                this.ctx.fillStyle = '#2c3e50';
                                this.ctx.font = `${"$"}{fontSize}px Arial`;
                                this.ctx.textAlign = 'left';
                                this.ctx.textBaseline = 'middle';

                                // Always show full label - header size is calculated to fit
                                this.ctx.fillText(elem.label, 0, 0);
                                this.ctx.restore();
                            }
                        }

                        drawTwoTierHeaders(visibleRange, scaledSize) {
                            const classFontSize = Math.max(7, Math.min(14, this.cellSize * this.zoom * 0.6));
                            const pkgFontSize = Math.max(8, Math.min(12, 9 * this.zoom));

                            // First, draw package group headers in the outer tier
                            this.drawPackageGroupHeaders(scaledSize, pkgFontSize);

                            // Then draw individual class labels in the inner tier
                            for (let i = visibleRange.startRow; i <= visibleRange.endRow; i++) {
                                const y = this.headerSize + i * scaledSize + this.viewport.y;
                                const elem = this.data.elements[i];

                                // Only draw if visible
                                if (y + scaledSize < this.headerSize || y > this.viewportHeight) continue;

                                if (i === this.highlightRow) {
                                    this.ctx.fillStyle = '#fff9c4';
                                    this.ctx.fillRect(this.packageHeaderSize, y, this.classHeaderSize, scaledSize);
                                }

                                this.ctx.fillStyle = '#2c3e50';
                                this.ctx.font = `${"$"}{classFontSize}px Arial`;
                                this.ctx.textAlign = 'right';
                                this.ctx.textBaseline = 'middle';

                                // Always show full label - header size is calculated to fit
                                this.ctx.fillText(elem.label, this.headerSize - 5, y + scaledSize / 2);
                            }

                            // Column class labels
                            for (let j = visibleRange.startCol; j <= visibleRange.endCol; j++) {
                                const x = this.headerSize + j * scaledSize + this.viewport.x;
                                const elem = this.data.elements[j];

                                // Only draw if visible
                                if (x + scaledSize < this.headerSize || x > this.viewportWidth) continue;

                                if (j === this.highlightCol) {
                                    this.ctx.fillStyle = '#fff9c4';
                                    this.ctx.fillRect(x, this.packageHeaderSize, scaledSize, this.classHeaderSize);
                                }

                                this.ctx.save();
                                this.ctx.translate(x + scaledSize / 2, this.headerSize - 5);
                                this.ctx.rotate(-Math.PI / 2);
                                this.ctx.fillStyle = '#2c3e50';
                                this.ctx.font = `${"$"}{classFontSize}px Arial`;
                                this.ctx.textAlign = 'left';
                                this.ctx.textBaseline = 'middle';

                                // Always show full label - header size is calculated to fit
                                this.ctx.fillText(elem.label, 0, 0);
                                this.ctx.restore();
                            }
                        }

                        drawPackageGroupHeaders(scaledSize, fontSize) {
                            // Draw package group headers in the outer tier (like colspan in HTML tables)
                            this.packageGroups.forEach(group => {
                                const startIdx = group.startIdx;
                                const endIdx = group.endIdx;
                                const groupSize = (endIdx - startIdx + 1) * scaledSize;
                                const fullName = group.packageName;

                                // Calculate text size to determine if we need to abbreviate
                                this.ctx.font = 'bold ' + fontSize + 'px Arial';
                                const textWidth = this.ctx.measureText(fullName).width;

                                // Determine label to show based on available space
                                let label = fullName;
                                const availableSpace = groupSize - 20; // padding

                                // If text doesn't fit in group size, use abbreviation
                                if (textWidth > availableSpace) {
                                    const parts = fullName.split('.');
                                    if (parts.length > 2) {
                                        label = parts.slice(-2).join('.');
                                        if (this.ctx.measureText(label).width > availableSpace && parts.length > 1) {
                                            label = parts[parts.length - 1];
                                        }
                                    }
                                }

                                // Row package header (left outer tier)
                                const rowStartY = this.headerSize + startIdx * scaledSize + this.viewport.y;
                                const rowEndY = this.headerSize + (endIdx + 1) * scaledSize + this.viewport.y;

                                // Only draw if any part of the group is visible
                                if (rowEndY > this.headerSize && rowStartY < this.viewportHeight) {
                                    const visibleStartY = Math.max(this.headerSize, rowStartY);
                                    const visibleEndY = Math.min(this.viewportHeight, rowEndY);
                                    const visibleHeight = visibleEndY - visibleStartY;

                                    if (visibleHeight > 10) {
                                        // Background aligned with cells
                                        this.ctx.fillStyle = '#e8eaf6';
                                        this.ctx.fillRect(0, visibleStartY, this.packageHeaderSize, visibleHeight);

                                        // Border
                                        this.ctx.strokeStyle = '#c5cae9';
                                        this.ctx.lineWidth = 1;
                                        this.ctx.strokeRect(0, visibleStartY, this.packageHeaderSize, visibleHeight);

                                        // Only draw text if we can see the center of the group
                                        const groupCenterY = rowStartY + groupSize / 2;
                                        if (groupCenterY >= this.headerSize && groupCenterY <= this.viewportHeight) {
                                            // Draw rotated label (vertical text) at group center
                                            this.ctx.save();
                                            this.ctx.translate(this.packageHeaderSize / 2, groupCenterY);
                                            this.ctx.rotate(-Math.PI / 2);
                                            this.ctx.fillStyle = '#3f51b5';
                                            this.ctx.font = 'bold ' + fontSize + 'px Arial';
                                            this.ctx.textAlign = 'center';
                                            this.ctx.textBaseline = 'middle';
                                            this.ctx.fillText(label, 0, 0);
                                            this.ctx.restore();
                                        }
                                    }
                                }

                                // Column package header (top outer tier)
                                const colStartX = this.headerSize + startIdx * scaledSize + this.viewport.x;
                                const colEndX = this.headerSize + (endIdx + 1) * scaledSize + this.viewport.x;

                                // Only draw if any part of the group is visible
                                if (colEndX > this.headerSize && colStartX < this.viewportWidth) {
                                    const visibleStartX = Math.max(this.headerSize, colStartX);
                                    const visibleEndX = Math.min(this.viewportWidth, colEndX);
                                    const visibleWidth = visibleEndX - visibleStartX;

                                    if (visibleWidth > 10) {
                                        // Background aligned with cells
                                        this.ctx.fillStyle = '#e8eaf6';
                                        this.ctx.fillRect(visibleStartX, 0, visibleWidth, this.packageHeaderSize);

                                        // Border
                                        this.ctx.strokeStyle = '#c5cae9';
                                        this.ctx.lineWidth = 1;
                                        this.ctx.strokeRect(visibleStartX, 0, visibleWidth, this.packageHeaderSize);

                                        // Only draw text if we can see the center of the group
                                        const groupCenterX = colStartX + groupSize / 2;
                                        if (groupCenterX >= this.headerSize && groupCenterX <= this.viewportWidth) {
                                            // Draw horizontal label at group center
                                            this.ctx.fillStyle = '#3f51b5';
                                            this.ctx.font = 'bold ' + fontSize + 'px Arial';
                                            this.ctx.textAlign = 'center';
                                            this.ctx.textBaseline = 'middle';
                                            this.ctx.fillText(label, groupCenterX, this.packageHeaderSize / 2);
                                        }
                                    }
                                }
                            });
                        }

                        getCellAtPosition(x, y) {
                            const scaledSize = this.cellSize * this.zoom;
                            const col = Math.floor((x - this.headerSize - this.viewport.x) / scaledSize);
                            const row = Math.floor((y - this.headerSize - this.viewport.y) / scaledSize);

                            if (row >= 0 && row < this.data.elements.length &&
                                col >= 0 && col < this.data.elements.length) {
                                return { row, col };
                            }
                            return null;
                        }

                        setHighlight(row, col) {
                            if (this.highlightRow === row && this.highlightCol === col) {
                                return false; // No change
                            }
                            this.highlightRow = row;
                            this.highlightCol = col;
                            return true; // Changed
                        }

                        setZoom(newZoom) {
                            this.zoom = Math.max(this.minZoom, Math.min(this.maxZoom, newZoom));
                            // Recalculate header sizes for new zoom level
                            this.updateHeaderSizes();
                        }

                        setColorMode(mode) {
                            this.colorMode = mode;
                        }

                        updateData(dsmData) {
                            this.data = dsmData;
                            this.packageGroups = this.detectPackageGroups();

                            // Recalculate header sizes based on new data
                            this.updateHeaderSizes();

                            this.highlightRow = -1;
                            this.highlightCol = -1;
                            this.viewport = { x: 0, y: 0 };
                            this.resizeCanvas();
                            this.render();
                        }
                    }

                    function renderDsmTable(dsmData) {
                        if (!dsmData || !dsmData.elements || dsmData.elements.length === 0) {
                            const wrapper = document.getElementById('dsm-canvas-wrapper');
                            wrapper.innerHTML = '<p style="padding: 2rem; text-align: center; color: #666;">No packages to display</p>';
                            return;
                        }

                        // Store current DSM data globally for export and color mode changes
                        window.currentDsmData = dsmData;

                        const canvas = document.getElementById('dsm-canvas');

                        // If renderer already exists, just update data
                        if (window.dsmRenderer) {
                            window.dsmRenderer.updateData(dsmData);
                        } else {
                            // Create new renderer and setup event listeners once
                            window.dsmRenderer = new DsmCanvasRenderer(canvas, dsmData);
                            setupCanvasDsmEventListeners();
                        }

                        // Update zoom controls
                        updateZoomDisplay();
                    }

                    function setupCanvasDsmEventListeners() {
                        const canvas = document.getElementById('dsm-canvas');
                        const tooltip = document.getElementById('dsm-tooltip');
                        const renderer = window.dsmRenderer;

                        // Mouse move - highlight and tooltip
                        canvas.addEventListener('mousemove', (e) => {
                            const rect = canvas.getBoundingClientRect();
                            const x = e.clientX - rect.left;
                            const y = e.clientY - rect.top;

                            const cellPos = renderer.getCellAtPosition(x, y);

                            if (cellPos) {
                                const changed = renderer.setHighlight(cellPos.row, cellPos.col);
                                if (changed) {
                                    renderer.render();
                                }

                                // Show tooltip only if there's content
                                const cell = renderer.data.matrix[cellPos.row][cellPos.col];
                                const fromElem = renderer.data.elements[cellPos.row];
                                const toElem = renderer.data.elements[cellPos.col];
                                const tooltipText = buildCellTooltip(cell, fromElem, toElem);

                                if (tooltipText) {
                                    tooltip.innerHTML = tooltipText;
                                    tooltip.style.display = 'block';
                                    tooltip.style.left = (e.clientX + 10) + 'px';
                                    tooltip.style.top = (e.clientY + 10) + 'px';
                                } else {
                                    tooltip.style.display = 'none';
                                }
                            } else {
                                const changed = renderer.setHighlight(-1, -1);
                                if (changed) {
                                    renderer.render();
                                }
                                tooltip.style.display = 'none';
                            }
                        });

                        // Mouse leave - hide tooltip
                        canvas.addEventListener('mouseleave', () => {
                            const changed = renderer.setHighlight(-1, -1);
                            if (changed) {
                                renderer.render();
                            }
                            tooltip.style.display = 'none';
                        });

                        // Click - drill down
                        canvas.addEventListener('click', (e) => {
                            if (window.dsmBreadcrumb) return; // Already in class view

                            const rect = canvas.getBoundingClientRect();
                            const x = e.clientX - rect.left;
                            const y = e.clientY - rect.top;

                            const cellPos = renderer.getCellAtPosition(x, y);

                            if (cellPos) {
                                const cell = renderer.data.matrix[cellPos.row][cellPos.col];

                                if (cell.type !== 'NONE' && cell.type !== 'SELF') {
                                    const fromPkg = renderer.data.elements[cellPos.row].id;
                                    const toPkg = renderer.data.elements[cellPos.col].id;
                                    drillDownToClasses(fromPkg, toPkg);
                                }
                            }
                        });

                        // Pan with mouse drag
                        let isPanning = false;
                        let panStart = { x: 0, y: 0 };

                        canvas.addEventListener('mousedown', (e) => {
                            isPanning = true;
                            panStart = { x: e.clientX - renderer.viewport.x, y: e.clientY - renderer.viewport.y };
                            canvas.style.cursor = 'grabbing';
                        });

                        canvas.addEventListener('mousemove', (e) => {
                            if (isPanning) {
                                renderer.viewport.x = e.clientX - panStart.x;
                                renderer.viewport.y = e.clientY - panStart.y;
                                renderer.render();
                            }
                        });

                        canvas.addEventListener('mouseup', () => {
                            isPanning = false;
                            canvas.style.cursor = 'grab';
                        });

                        // Zoom with mouse wheel
                        canvas.addEventListener('wheel', (e) => {
                            e.preventDefault();

                            const zoomFactor = e.deltaY < 0 ? 1.1 : 0.9;
                            const oldZoom = renderer.zoom;
                            renderer.setZoom(renderer.zoom * zoomFactor);

                            // Zoom toward mouse position
                            const rect = canvas.getBoundingClientRect();
                            const mouseX = e.clientX - rect.left;
                            const mouseY = e.clientY - rect.top;

                            const zoomRatio = renderer.zoom / oldZoom;
                            renderer.viewport.x = mouseX - (mouseX - renderer.viewport.x) * zoomRatio;
                            renderer.viewport.y = mouseY - (mouseY - renderer.viewport.y) * zoomRatio;

                            renderer.render();
                            updateZoomDisplay();
                        });

                        // Window resize
                        let resizeTimeout;
                        window.addEventListener('resize', () => {
                            clearTimeout(resizeTimeout);
                            resizeTimeout = setTimeout(() => {
                                if (renderer) {
                                    renderer.resizeCanvas();
                                    renderer.render();
                                }
                            }, 100);
                        });
                    }

                    function updateZoomDisplay() {
                        const zoomLevel = document.getElementById('dsm-zoom-level');
                        if (window.dsmRenderer) {
                            zoomLevel.textContent = Math.round(window.dsmRenderer.zoom * 100) + '%';
                        }
                    }

                    /**
                     * Analyze class-level DSM to find layers (like package-level partition analysis).
                     */
                    function analyzeClassDsmLayers(classDsm) {
                        // Build class name list
                        const classes = classDsm.elements.map(el => el.id);

                        // Build dependency map
                        const deps = [];
                        classDsm.matrix.forEach((row, i) => {
                            row.forEach((cell, j) => {
                                if (cell.value > 0 && cell.type !== 'SELF') {
                                    deps.push({
                                        from: classDsm.elements[i].id,
                                        to: classDsm.elements[j].id,
                                        count: cell.value
                                    });
                                }
                            });
                        });

                        // Simple layering: count backward deps (feedback)
                        const backwardDeps = deps.filter((d, idx) => {
                            const fromIdx = classes.indexOf(d.from);
                            const toIdx = classes.indexOf(d.to);
                            return fromIdx > toIdx; // Below diagonal
                        });

                        const totalDeps = deps.length;
                        const feedbackCount = backwardDeps.length;
                        const layerQuality = totalDeps > 0 ? 1 - (feedbackCount / totalDeps) : 1.0;

                        // Create simple layer structure based on current ordering
                        const layers = [
                            {
                                packages: classes,
                                level: 0
                            }
                        ];

                        return {
                            ordering: classes,
                            layers: layers,
                            tangles: [],
                            feedbackDependencies: backwardDeps,
                            layerQuality: layerQuality
                        };
                    }

                    /**
                     * Analyze class-level DSM for clusters (like package-level cluster analysis).
                     */
                    function analyzeClassDsmClusters(classDsm) {
                        // Group classes by package (use packageName from elements)
                        const packageGroups = new Map();

                        classDsm.elements.forEach(el => {
                            const pkgName = el.packageName || el.id.substring(0, el.id.lastIndexOf('.'));
                            if (!packageGroups.has(pkgName)) {
                                packageGroups.set(pkgName, []);
                            }
                            packageGroups.get(pkgName).push(el.id);
                        });

                        // Build clusters from package groups
                        const clusters = Array.from(packageGroups.entries()).map(([name, classes]) => ({
                            name: name,
                            packages: classes
                        }));

                        // Calculate modularity (classes within same package / total classes)
                        const totalClasses = classDsm.elements.length;
                        const intraPackageClasses = Math.max(...Array.from(packageGroups.values()).map(g => g.length));
                        const modularity = intraPackageClasses / totalClasses;

                        return {
                            ordering: classDsm.elements.map(el => el.id),
                            clusters: clusters,
                            modularity: modularity
                        };
                    }

                    function buildCellTooltip(cell, fromElement, toElement) {
                        if (cell.type === 'SELF') {
                            return `${"$"}{fromElement.label}: ${"$"}{cell.value} internal coupling`;
                        } else if (cell.value > 0) {
                            const direction = cell.type === 'FORWARD' ? '→' : (cell.type === 'CYCLE' ? '⟲' : '←');
                            let tooltip = `${"$"}{fromElement.label} ${"$"}{direction} ${"$"}{toElement.label}: ${"$"}{cell.value} dependencies`;

                            // Add class-level details if available
                            if (cell.classDependencies && cell.classDependencies.length > 0) {
                                tooltip += '\n';
                                cell.classDependencies.forEach(dep => {
                                    const fromShort = dep.from.split('.').pop();
                                    const toShort = dep.to.split('.').pop();
                                    const countStr = dep.count > 1 ? ` (${"$"}{dep.count})` : '';
                                    tooltip += `\n• ${"$"}{fromShort} → ${"$"}{toShort}${"$"}{countStr}`;
                                });

                                if (cell.classDependencies.length === 5 && cell.value > 5) {
                                    tooltip += '\n\n... and more';
                                }

                                tooltip += '\n\nClick cell to drill down';
                            }

                            return tooltip;
                        }
                        return '';
                    }

                    // Old table-based rendering removed - using Canvas now
                    // Stub kept for backwards compatibility
                    function attachDsmEventListeners() {
                        // Deprecated - using Canvas events now - all event handling is in setupCanvasDsmEventListeners()
                    }

                    function drillDownToClasses(fromPkg, toPkg) {
                        if (!window.analysisResult || !window.analysisResult.packages) {
                            alert('Package data not available for drill-down');
                            return;
                        }

                        // Find package data
                        const fromPackage = window.analysisResult.packages.find(p => p.name === fromPkg);
                        const toPackage = window.analysisResult.packages.find(p => p.name === toPkg);

                        if (!fromPackage || !toPackage) {
                            alert('Package not found: ' + fromPkg + ' or ' + toPkg);
                            return;
                        }

                        // Store packages for class-level ordering changes
                        window.classLevelPackages = { fromPackage, toPackage };

                        // Get current ordering (default to alphabetical for first drill-down)
                        const ordering = document.getElementById('dsm-ordering').value;

                        // Build class-level DSM data with current ordering
                        const classDsm = buildClassDsmData(fromPackage, toPackage, ordering);

                        // Store current package-level state
                        window.previousDsmData = window.currentDsmData;
                        window.currentDsmData = classDsm;
                        window.dsmBreadcrumb = { from: fromPkg, to: toPkg };

                        // Update UI
                        showBackButton();
                        updateBreadcrumb(`Packages > ${"$"}{fromPkg.split('.').slice(-2).join('.')} → ${"$"}{toPkg.split('.').slice(-2).join('.')}`);
                        renderDsmTable(classDsm);

                        // Show analysis panel for class-level if not alphabetical
                        let analysisData = null;
                        if (ordering === 'layered') {
                            analysisData = analyzeClassDsmLayers(classDsm);
                        } else if (ordering === 'clustered') {
                            analysisData = analyzeClassDsmClusters(classDsm);
                        }
                        renderAnalysisPanel(ordering, analysisData);

                        // Keep ordering selector enabled for class-level
                        document.getElementById('dsm-ordering').disabled = false;

                        // Update cell cursor style to indicate non-clickable
                        document.querySelectorAll('.dsm-cell').forEach(cell => {
                            if (!cell.classList.contains('dsm-none') && !cell.classList.contains('dsm-self')) {
                                cell.style.cursor = 'default';
                            }
                        });
                    }

                    /**
                     * Sort classes topologically to reveal architectural layers.
                     * Uses Tarjan's algorithm for SCC detection, then topological sort.
                     */
                    function sortClassesTopologically(classes) {
                        if (classes.length === 0) return [];

                        // Build adjacency list from class dependencies
                        const adjList = new Map();
                        const classSet = new Set(classes.map(c => c.name));

                        classes.forEach(cls => {
                            adjList.set(cls.name, []);
                        });

                        classes.forEach(cls => {
                            cls.outgoingDependencies.forEach(dep => {
                                // Only include dependencies to classes in our set
                                if (classSet.has(dep.to)) {
                                    adjList.get(cls.name).push(dep.to);
                                }
                            });
                        });

                        // Find strongly connected components using Tarjan's algorithm
                        const sccs = tarjanSCC(classes.map(c => c.name), adjList);

                        // Build SCC graph and topologically sort
                        const sccGraph = buildSccGraphForClasses(sccs, classes, adjList);
                        const layeredSccs = topologicalSortSCCs(sccs, sccGraph);

                        // Flatten SCCs back to classes (alphabetically sorted within SCC)
                        const orderedNames = layeredSccs.flatMap(scc =>
                            scc.sort((a, b) => a.localeCompare(b))
                        );

                        // Map back to class objects in topological order
                        const classMap = new Map(classes.map(c => [c.name, c]));
                        return orderedNames.map(name => classMap.get(name));
                    }

                    /**
                     * Tarjan's algorithm for finding strongly connected components.
                     */
                    function tarjanSCC(nodes, adjList) {
                        const index = new Map();
                        const lowLink = new Map();
                        const onStack = new Set();
                        const stack = [];
                        const sccs = [];
                        let currentIndex = 0;

                        function strongConnect(v) {
                            index.set(v, currentIndex);
                            lowLink.set(v, currentIndex);
                            currentIndex++;
                            stack.push(v);
                            onStack.add(v);

                            // Consider successors
                            (adjList.get(v) || []).forEach(w => {
                                if (!index.has(w)) {
                                    // Successor w has not yet been visited; recurse on it
                                    strongConnect(w);
                                    lowLink.set(v, Math.min(lowLink.get(v), lowLink.get(w)));
                                } else if (onStack.has(w)) {
                                    // Successor w is in stack and hence in the current SCC
                                    lowLink.set(v, Math.min(lowLink.get(v), index.get(w)));
                                }
                            });

                            // If v is a root node, pop the stack and create an SCC
                            if (lowLink.get(v) === index.get(v)) {
                                const scc = [];
                                let w;
                                do {
                                    w = stack.pop();
                                    onStack.delete(w);
                                    scc.push(w);
                                } while (w !== v);

                                sccs.push(scc);
                            }
                        }

                        // Run Tarjan from each unvisited node
                        nodes.forEach(node => {
                            if (!index.has(node)) {
                                strongConnect(node);
                            }
                        });

                        return sccs;
                    }

                    /**
                     * Build SCC graph (condensation graph) where nodes are SCCs.
                     */
                    function buildSccGraphForClasses(sccs, classes, adjList) {
                        // Map class name to its SCC index
                        const classToScc = new Map();
                        sccs.forEach((scc, idx) => {
                            scc.forEach(className => {
                                classToScc.set(className, idx);
                            });
                        });

                        // Build SCC adjacency list
                        const sccAdj = new Map();
                        sccs.forEach((scc, idx) => {
                            sccAdj.set(idx, new Set());
                        });

                        classes.forEach(cls => {
                            const fromScc = classToScc.get(cls.name);
                            cls.outgoingDependencies.forEach(dep => {
                                const toScc = classToScc.get(dep.to);
                                // Only add edge if it's between different SCCs
                                if (fromScc !== undefined && toScc !== undefined && fromScc !== toScc) {
                                    sccAdj.get(fromScc).add(toScc);
                                }
                            });
                        });

                        // Convert Sets to Arrays
                        const result = new Map();
                        sccAdj.forEach((deps, idx) => {
                            result.set(idx, Array.from(deps));
                        });

                        return result;
                    }

                    /**
                     * Topologically sort SCCs to determine layering (foundation first).
                     */
                    function topologicalSortSCCs(sccs, sccGraph) {
                        const visited = new Set();
                        const result = [];

                        function visit(sccIdx) {
                            if (visited.has(sccIdx)) return;
                            visited.add(sccIdx);

                            // Visit dependencies first (reverse post-order)
                            (sccGraph.get(sccIdx) || []).forEach(depIdx => {
                                visit(depIdx);
                            });

                            result.push(sccs[sccIdx]);
                        }

                        // Visit all SCCs
                        sccs.forEach((scc, idx) => visit(idx));

                        return result;
                    }

                    function buildClassDsmData(fromPackage, toPackage, ordering = 'alphabetical') {
                        // IMPORTANT: Keep packages grouped together (max 2 groups)
                        // Sort within each package, but maintain package boundaries

                        let fromClasses = fromPackage.classes.map(c => ({ ...c, pkg: fromPackage.name }));
                        let toClasses = toPackage.classes.map(c => ({ ...c, pkg: toPackage.name }));

                        // Build set of package-to-package dependencies that are in cycles
                        const cyclicPackageDeps = new Set();
                        if (window.analysisResult && window.analysisResult.cycles) {
                            window.analysisResult.cycles.forEach(cycle => {
                                // For each cycle, create pairs of consecutive packages
                                for (let i = 0; i < cycle.length - 1; i++) {
                                    cyclicPackageDeps.add(cycle[i] + '->' + cycle[i + 1]);
                                }
                            });
                        }

                        // Sort each package's classes independently
                        if (ordering === 'topological' || ordering === 'layered') {
                            fromClasses = sortClassesTopologically(fromClasses);
                            toClasses = sortClassesTopologically(toClasses);
                        } else {
                            // Alphabetical (default) - sort by class name within each package
                            fromClasses.sort((a, b) => a.name.localeCompare(b.name));
                            toClasses.sort((a, b) => a.name.localeCompare(b.name));
                        }

                        // Combine: all classes from first package, then all from second package
                        // This ensures exactly 2 package groups in the header
                        const sortedClasses = [...fromClasses, ...toClasses];

                        const elements = sortedClasses.map(cls => ({
                            id: cls.name,
                            label: cls.name.split('.').pop(),
                            size: cls.internalCoupling || 0,
                            metrics: null,
                            packageName: cls.pkg  // Add package for grouping
                        }));

                        const classIndex = new Map(elements.map((el, i) => [el.id, i]));

                        const matrix = elements.map((rowEl, rowIdx) => {
                            return elements.map((colEl, colIdx) => {
                                if (rowIdx === colIdx) {
                                    return {
                                        value: rowEl.size,
                                        type: 'SELF',
                                        fromElement: rowEl.id,
                                        toElement: colEl.id
                                    };
                                }

                                const rowClass = sortedClasses[rowIdx];
                                const colClass = sortedClasses[colIdx];
                                const depCount = rowClass.outgoingDependencies.filter(d => d.to === colEl.id).length;

                                if (depCount === 0) {
                                    return {
                                        value: 0,
                                        type: 'NONE',
                                        fromElement: rowEl.id,
                                        toElement: colEl.id
                                    };
                                }

                                // Check if this dependency crosses packages AND is part of a package cycle
                                const fromPkg = rowEl.packageName;
                                const toPkg = colEl.packageName;
                                const crossesPackages = fromPkg !== toPkg;
                                const isPackageCycleDep = cyclicPackageDeps.has(fromPkg + '->' + toPkg);

                                let type;
                                if (isPackageCycleDep && crossesPackages) {
                                    // This dependency contributes to a package cycle
                                    type = 'CYCLE';
                                } else if (rowIdx < colIdx) {
                                    type = 'FORWARD';
                                } else {
                                    type = 'BACKWARD';
                                }

                                return {
                                    value: depCount,
                                    type: type,
                                    fromElement: rowEl.id,
                                    toElement: colEl.id
                                };
                            });
                        });

                        return { elements, matrix };
                    }

                    function showBackButton() {
                        let backBtn = document.getElementById('dsm-back-btn');
                        if (!backBtn) {
                            const header = document.querySelector('.dsm-modal-header h2');
                            backBtn = document.createElement('button');
                            backBtn.id = 'dsm-back-btn';
                            backBtn.className = 'btn-icon';
                            backBtn.textContent = '←';
                            backBtn.title = 'Back to packages';
                            backBtn.onclick = backToPackages;

                            // Store current header text before clearing
                            const currentText = header.textContent;

                            // Clear header and add button first, then text
                            header.innerHTML = '';
                            header.appendChild(backBtn);

                            const textSpan = document.createElement('span');
                            textSpan.id = 'dsm-breadcrumb-text';
                            textSpan.textContent = currentText;
                            header.appendChild(textSpan);
                        }
                        backBtn.style.display = 'inline-block';
                    }

                    function updateBreadcrumb(text) {
                        const header = document.querySelector('.dsm-modal-header h2');
                        const textSpan = document.getElementById('dsm-breadcrumb-text');

                        if (textSpan) {
                            textSpan.textContent = text;
                        } else {
                            header.textContent = text;
                        }
                    }

                    function backToPackages() {
                        window.currentDsmData = window.previousDsmData;
                        delete window.dsmBreadcrumb;
                        delete window.classLevelPackages;

                        updateBreadcrumb('Dependency Structure Matrix (DSM)');
                        renderDsmTable(window.currentDsmData);

                        document.getElementById('dsm-back-btn').style.display = 'none';
                        document.getElementById('dsm-ordering').disabled = false;

                        // Get current ordering and render analysis panel for package-level
                        // Use filtered DSM if available
                        const dsm = window.currentFilteredDsm || dsmAnalysis;
                        const ordering = document.getElementById('dsm-ordering').value;
                        let analysisData = null;
                        if (ordering === 'layered') {
                            analysisData = dsm.partitionResult;
                        } else if (ordering === 'clustered') {
                            analysisData = dsm.clusterResult;
                        }
                        renderAnalysisPanel(ordering, analysisData);

                        // Restore clickable cursor for package-level cells
                        document.querySelectorAll('.dsm-cell').forEach(cell => {
                            if (!cell.classList.contains('dsm-none') && !cell.classList.contains('dsm-self')) {
                                cell.style.cursor = 'pointer';
                            }
                        });
                    }

                    function setupColorMode() {
                        const selector = document.getElementById('dsm-color-mode');
                        if (!selector) return;

                        selector.addEventListener('change', function(e) {
                            const mode = e.target.value;
                            window.dsmColorMode = mode;
                            applyColorMode(mode);
                        });

                        // Apply default mode
                        window.dsmColorMode = 'type';
                    }

                    function applyColorMode(mode) {
                        if (window.dsmRenderer) {
                            // Canvas-based rendering
                            window.dsmRenderer.setColorMode(mode);
                            window.dsmRenderer.render();
                        } else {
                            // Fallback for table-based rendering
                            const cells = document.querySelectorAll('.dsm-cell');

                            // Find max dependency count for normalization (strength mode)
                            let maxDeps = 0;
                            if (mode === 'strength') {
                                cells.forEach(cell => {
                                    const val = parseInt(cell.dataset.value) || 0;
                                    if (val > maxDeps) maxDeps = val;
                                });
                            }

                            cells.forEach(cell => {
                                const row = parseInt(cell.dataset.row);
                                const col = parseInt(cell.dataset.col);
                                const value = parseInt(cell.dataset.value) || 0;

                                // Determine original type
                                let type = 'none';
                                if (cell.classList.contains('dsm-self')) type = 'self';
                                else if (cell.classList.contains('dsm-forward')) type = 'forward';
                                else if (cell.classList.contains('dsm-backward')) type = 'backward';
                                else if (cell.classList.contains('dsm-cycle')) type = 'cycle';

                                // Remove all color classes
                                cell.className = 'dsm-cell';

                                if (mode === 'type') {
                                    // Default type-based coloring
                                    cell.classList.add(`dsm-${"$"}{type}`);
                                } else if (mode === 'strength') {
                                    if (type === 'self') {
                                        cell.classList.add('dsm-self');
                                    } else if (value === 0) {
                                        cell.classList.add('dsm-strength-0');
                                    } else {
                                        const intensity = Math.min(9, Math.ceil((value / maxDeps) * 9));
                                        cell.classList.add(`dsm-strength-${"$"}{intensity}`);
                                    }
                                } else if (mode === 'instability') {
                                    if (type === 'self') {
                                        cell.classList.add('dsm-self');
                                    } else if (value > 0 && window.currentDsmData) {
                                        const element = window.currentDsmData.elements[row];
                                        const instability = element.metrics?.instability || 0.5;

                                        if (instability < ${thresholds.js("instabilityNode", 0)}) {
                                            cell.classList.add('dsm-inst-stable');
                                        } else if (instability < ${thresholds.js("instabilityNode", 1)}) {
                                            cell.classList.add('dsm-inst-balanced');
                                        } else {
                                            cell.classList.add('dsm-inst-unstable');
                                        }
                                    } else {
                                        cell.classList.add('dsm-none');
                                    }
                                }
                            });
                        }
                    }

                    function setupDsmExport() {
                        const exportBtn = document.getElementById('dsm-export-btn');
                        if (!exportBtn) {
                            console.error('Export button not found');
                            return;
                        }

                        // Create wrapper div for dropdown
                        const wrapper = document.createElement('div');
                        wrapper.className = 'export-dropdown';

                        // Move button into wrapper
                        exportBtn.parentNode.insertBefore(wrapper, exportBtn);
                        wrapper.appendChild(exportBtn);

                        // Create export menu
                        const menu = document.createElement('div');
                        menu.className = 'export-menu';
                        menu.id = 'dsm-export-menu';
                        menu.innerHTML = `
                            <a href="#" data-format="csv">CSV</a>
                            <a href="#" data-format="json">JSON</a>
                            <a href="#" data-format="svg">SVG</a>
                            <a href="#" data-format="png">PNG Image</a>
                        `;

                        // Add menu to wrapper
                        wrapper.appendChild(menu);

                        // Toggle menu
                        exportBtn.addEventListener('click', function(e) {
                            e.stopPropagation();
                            menu.classList.toggle('active');
                            console.log('Export button clicked, menu toggled');
                        });

                        // Close menu on outside click
                        document.addEventListener('click', function() {
                            menu.classList.remove('active');
                        });

                        // Handle export format selection
                        menu.querySelectorAll('a').forEach(link => {
                            link.addEventListener('click', function(e) {
                                e.preventDefault();
                                e.stopPropagation();
                                const format = this.dataset.format;
                                menu.classList.remove('active');
                                exportDsm(format);
                            });
                        });
                    }

                    function exportDsm(format) {
                        console.log('Exporting DSM as:', format);
                        if (format === 'csv') {
                            exportDsmCsv();
                        } else if (format === 'json') {
                            exportDsmJson();
                        } else if (format === 'svg') {
                            exportDsmSvg();
                        } else if (format === 'png') {
                            exportDsmPng();
                        }
                    }

                    function exportDsmCsv() {
                        if (!window.currentDsmData) {
                            alert('No DSM data available for export');
                            return;
                        }

                        const dsmData = window.currentDsmData;
                        const lines = [];

                        // Header
                        lines.push('# DSM Matrix');
                        lines.push(`# Generated: ${"$"}{new Date().toISOString()}`);
                        lines.push('');

                        // Column headers
                        const headers = [''].concat(dsmData.elements.map(e => e.label));
                        lines.push(headers.join(','));

                        // Matrix rows
                        dsmData.matrix.forEach((row, i) => {
                            const rowLabel = dsmData.elements[i].label;
                            const values = row.map(cell => cell.value);
                            lines.push([rowLabel].concat(values).join(','));
                        });

                        const csv = lines.join('\n');
                        downloadFile(csv, 'dsm-matrix.csv', 'text/csv');
                    }

                    function exportDsmJson() {
                        if (!window.currentDsmData) {
                            alert('No DSM data available for export');
                            return;
                        }

                        const ordering = document.getElementById('dsm-ordering').value;
                        const totalDeps = countTotalDependencies(window.currentDsmData.matrix);

                        const jsonData = {
                            ordering: ordering,
                            elements: window.currentDsmData.elements,
                            matrix: window.currentDsmData.matrix,
                            metadata: {
                                generatedAt: new Date().toISOString(),
                                totalElements: window.currentDsmData.elements.length,
                                totalDependencies: totalDeps
                            }
                        };

                        const json = JSON.stringify(jsonData, null, 2);
                        downloadFile(json, 'dsm-matrix.json', 'application/json');
                    }

                    function exportDsmSvg() {
                        if (!window.currentDsmData) {
                            alert('No DSM data available for export');
                            return;
                        }

                        const canvas = document.getElementById('dsm-canvas');
                        if (!canvas) {
                            alert('DSM canvas not found');
                            return;
                        }

                        try {
                            // Convert canvas to data URL (PNG format)
                            const dataUrl = canvas.toDataURL('image/png');

                            // Create SVG with embedded image
                            const svgNS = 'http://www.w3.org/2000/svg';
                            const svg = document.createElementNS(svgNS, 'svg');
                            svg.setAttribute('width', canvas.width);
                            svg.setAttribute('height', canvas.height);
                            svg.setAttribute('xmlns', svgNS);
                            svg.setAttribute('xmlns:xlink', 'http://www.w3.org/1999/xlink');

                            const image = document.createElementNS(svgNS, 'image');
                            image.setAttribute('width', canvas.width);
                            image.setAttribute('height', canvas.height);
                            image.setAttribute('href', dataUrl);
                            svg.appendChild(image);

                            // Serialize to string
                            const serializer = new XMLSerializer();
                            const svgString = serializer.serializeToString(svg);

                            downloadFile(svgString, 'dsm-matrix.svg', 'image/svg+xml');
                        } catch (error) {
                            alert('SVG export failed: ' + error.message);
                        }
                    }

                    function exportDsmPng() {
                        if (!window.currentDsmData) {
                            alert('No DSM data available for export');
                            return;
                        }

                        const canvas = document.getElementById('dsm-canvas');
                        if (!canvas) {
                            alert('DSM canvas not found');
                            return;
                        }

                        try {
                            // Convert canvas to blob and download
                            canvas.toBlob(blob => {
                                if (blob) {
                                    downloadFile(blob, 'dsm-matrix.png', 'image/png');
                                } else {
                                    alert('Failed to generate PNG image');
                                }
                            }, 'image/png');
                        } catch (error) {
                            alert('PNG export failed: ' + error.message);
                        }
                    }

                    function countTotalDependencies(matrix) {
                        let count = 0;
                        matrix.forEach(row => {
                            row.forEach(cell => {
                                if (cell.type !== 'SELF' && cell.type !== 'NONE') {
                                    count += cell.value;
                                }
                            });
                        });
                        return count;
                    }

                    function downloadFile(content, filename, mimeType) {
                        try {
                            const blob = content instanceof Blob ? content : new Blob([content], { type: mimeType });
                            const url = URL.createObjectURL(blob);
                            const a = document.createElement('a');
                            a.href = url;
                            a.download = filename;
                            a.style.display = 'none';
                            document.body.appendChild(a);
                            a.click();

                            // Clean up after a short delay
                            setTimeout(() => {
                                document.body.removeChild(a);
                                URL.revokeObjectURL(url);
                            }, 100);
                        } catch (error) {
                            alert('Download failed: ' + error.message);
                        }
                    }

                    function renderAnalysisPanel(ordering, analysisData) {
                        const panel = document.getElementById('dsm-analysis-panel');

                        if (!analysisData) {
                            panel.innerHTML = '';
                            panel.style.display = 'none';
                            return;
                        }

                        // Show panel and render content
                        panel.style.display = 'block';

                        if (ordering === 'layered') {
                            renderLayerAnalysis(panel, analysisData);
                        } else if (ordering === 'clustered') {
                            renderClusterAnalysis(panel, analysisData);
                        }
                    }

                    function renderLayerAnalysis(panel, result) {
                        const qualityPercent = (result.layerQuality * 100).toFixed(1);
                        const qualityClass = result.layerQuality > ${thresholds.js(
                        "jarLayerQuality",
                        0
                    )} ? 'metric-low' :
                                             result.layerQuality > ${thresholds.js(
                        "jarLayerQuality",
                        1
                    )} ? 'metric-medium' : 'metric-high';

                        let html = '';

                        // Metrics column
                        html += '<div class="dsm-analysis-section">';
                        html += '<h3>Layer Analysis</h3>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Layer Quality:</span>';
                        html += `<span class="dsm-analysis-metric-value ${"$"}{qualityClass}">${"$"}{qualityPercent}%</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Feedback Dependencies:</span>';
                        html += `<span class="dsm-analysis-metric-value">${"$"}{result.feedbackDependencies.length}</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Tangles Detected:</span>';
                        html += `<span class="dsm-analysis-metric-value">${"$"}{result.tangles.length}</span>`;
                        html += '</div>';
                        html += '</div>';

                        // Layers column
                        if (result.layers.length > 0) {
                            html += '<div class="dsm-analysis-section">';
                            html += '<h3>Layers (Foundation → Top)</h3>';
                            result.layers.forEach((layer, idx) => {
                                html += `<h4>Layer ${"$"}{idx}</h4>`;
                                html += '<ul style="list-style: none; padding-left: 0.5rem;">';
                                layer.packages.forEach(pkg => {
                                    const shortName = pkg.split('.').slice(-2).join('.');
                                    html += `<li style="margin-bottom: 0.25rem; font-size: 0.85rem; overflow-wrap: break-word;">• ${"$"}{shortName}</li>`;
                                });
                                html += '</ul>';
                            });
                            html += '</div>';
                        }

                        // Tangles column
                        if (result.tangles.length > 0) {
                            html += '<div class="dsm-analysis-section">';
                            html += '<h3>Tangles (Circular Dependencies)</h3>';
                            html += '<ul style="list-style: none; padding-left: 0;">';
                            result.tangles.forEach(tangle => {
                                const shortNames = tangle.packages.map(p => p.split('.').slice(-2).join('.'));
                                html += `<li class="tangle-item" style="margin-bottom: 0.5rem; overflow-wrap: break-word;">`;
                                html += `${"$"}{shortNames.join(' ↔ ')} `;
                                html += `<span class="tangle-detail">(${"$"}{tangle.internalDependencies} deps)</span></li>`;
                            });
                            html += '</ul>';
                            html += '</div>';
                        }

                        panel.innerHTML = html;
                    }

                    function renderClusterAnalysis(panel, result) {
                        const modularityPercent = (result.modularity * 100).toFixed(1);
                        const modularityClass = result.modularity > ${thresholds.js(
                        "jarModularity",
                        0
                    )} ? 'metric-low' :
                                                result.modularity > ${thresholds.js(
                        "jarModularity",
                        1
                    )} ? 'metric-medium' : 'metric-high';

                        let html = '';

                        // Metrics column
                        html += '<div class="dsm-analysis-section">';
                        html += '<h3>Cluster Analysis</h3>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Modularity:</span>';
                        html += `<span class="dsm-analysis-metric-value ${"$"}{modularityClass}">${"$"}{modularityPercent}%</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Clusters:</span>';
                        html += `<span class="dsm-analysis-metric-value">${"$"}{result.clusters.length}</span>`;
                        html += '</div>';
                        html += '</div>';

                        // Modules column
                        if (result.clusters.length > 0) {
                            html += '<div class="dsm-analysis-section">';
                            html += '<h3>Identified Modules</h3>';
                            result.clusters.forEach(cluster => {
                                const shortName = cluster.name.split('.').slice(-2).join('.');
                                html += `<h4>${"$"}{shortName}</h4>`;
                                html += '<ul style="list-style: none; padding-left: 0.5rem;">';
                                cluster.packages.forEach(pkg => {
                                    const pkgShortName = pkg.split('.').slice(-2).join('.');
                                    html += `<li style="margin-bottom: 0.25rem; font-size: 0.85rem; overflow-wrap: break-word;">• ${"$"}{pkgShortName}</li>`;
                                });
                                html += '</ul>';
                            });
                            html += '</div>';
                        }

                        panel.innerHTML = html;
                    }

                    // ========== Visualization Utility Functions ==========

                    function getPackageMetric(pkg, metricName) {
                        const metricMap = {
                            // Size metrics
                            'classes': pkg.classCount || 0,
                            'instructions': pkg.totalInstructionCount || 0,
                            'avgInstructions': pkg.averageInstructionCount || 0,
                            'maxInstructions': pkg.maxInstructionCount || 0,

                            // Coupling metrics
                            'ca': pkg.afferentCoupling || 0,
                            'ce': pkg.efferentCoupling || 0,
                            'coupling': (pkg.afferentCoupling || 0) + (pkg.efferentCoupling || 0),
                            'instability': pkg.instability || 0,
                            'internal': pkg.internalDependencies || 0,

                            // Complexity metrics
                            'wmc': pkg.averageClassWMC || 0,
                            'maxWMC': pkg.maxClassWMC || 0,
                            'maxCC': pkg.maxMethodComplexity || 0,

                            // Cohesion metrics
                            'lcom4': pkg.averageClassLCOM4 || 0,
                            'cohesion': pkg.relationalCohesion || 0
                        };
                        return metricMap[metricName] || 0;
                    }

                    function getVisiblePackages() {
                        const table = document.getElementById('package-metrics-table');
                        const visibleRows = Array.from(table.querySelectorAll('tbody tr:not(.page-hidden):not(.hidden)'));
                        const packageNames = visibleRows.map(row => row.cells[0].textContent.trim());
                        return window.analysisResult.packages.filter(pkg =>
                            packageNames.includes(pkg.packageName || pkg.name)
                        );
                    }

                    function getColorForValue(value, max) {
                        const ratio = max > 0 ? Math.min(value / max, 1) : 0;
                        if (ratio < 0.25) return '#27ae60'; // green
                        if (ratio < 0.5) return '#f39c12'; // yellow
                        if (ratio < 0.75) return '#e67e22'; // orange
                        return '#e74c3c'; // red
                    }

                    // ========== Treemap Renderer ==========

                    class TreemapRenderer {
                        constructor(canvas, packages, sizeMetric, colorMetric) {
                            this.canvas = canvas;
                            this.ctx = canvas.getContext('2d');
                            this.packages = packages;
                            this.sizeMetric = sizeMetric;
                            this.colorMetric = colorMetric;
                            this.cells = [];
                        }

                        render() {
                            const data = this.packages.map(pkg => ({
                                pkg: pkg,
                                name: pkg.packageName,
                                value: Math.max(getPackageMetric(pkg, this.sizeMetric), 1),
                                colorValue: getPackageMetric(pkg, this.colorMetric)
                            })).filter(d => d.value > 0);

                            data.sort((a, b) => b.value - a.value);

                            const totalValue = data.reduce((sum, d) => sum + d.value, 0);
                            if (totalValue === 0) {
                                this.ctx.clearRect(0, 0, this.canvas.width, this.canvas.height);
                                this.ctx.fillStyle = '#666';
                                this.ctx.font = '16px Segoe UI';
                                this.ctx.textAlign = 'center';
                                this.ctx.fillText('No data to display', this.canvas.width / 2, this.canvas.height / 2);
                                return;
                            }

                            this.cells = this.squarify(data, 0, 0, this.canvas.width, this.canvas.height);

                            this.ctx.clearRect(0, 0, this.canvas.width, this.canvas.height);
                            const maxColor = Math.max(...data.map(d => d.colorValue));
                            this.cells.forEach(cell => this.drawCell(cell, maxColor));
                        }

                        squarify(data, x, y, width, height) {
                            if (data.length === 0) return [];

                            const cells = [];
                            const totalValue = data.reduce((sum, d) => sum + d.value, 0);
                            if (totalValue === 0) return [];

                            // Simple recursive subdivision approach
                            this.layoutItems(data, x, y, width, height, totalValue, cells);
                            return cells;
                        }

                        layoutItems(items, x, y, width, height, totalValue, cells) {
                            if (items.length === 0) return;

                            if (items.length === 1) {
                                cells.push({
                                    x: x,
                                    y: y,
                                    width: width,
                                    height: height,
                                    ...items[0]
                                });
                                return;
                            }

                            // Layout in rows if wider than tall, columns if taller than wide
                            const isWide = width >= height;

                            // Take items for first row/column
                            let rowValue = 0;
                            let rowItems = [];
                            const targetRatio = 0.5; // Try to split area roughly in half for better aspect ratios

                            for (let i = 0; i < items.length; i++) {
                                rowItems.push(items[i]);
                                rowValue += items[i].value;

                                // Stop when we've taken roughly the target proportion
                                if (rowValue / totalValue >= targetRatio || i === items.length - 1) {
                                    break;
                                }
                            }

                            const remaining = items.slice(rowItems.length);
                            const rowRatio = rowValue / totalValue;

                            if (isWide) {
                                // Vertical strip on the left
                                const stripWidth = width * rowRatio;
                                this.layoutStrip(rowItems, x, y, stripWidth, height, rowValue, cells, false);

                                // Recurse for remaining items on the right
                                if (remaining.length > 0) {
                                    this.layoutItems(remaining, x + stripWidth, y, width - stripWidth, height, totalValue - rowValue, cells);
                                }
                            } else {
                                // Horizontal strip on top
                                const stripHeight = height * rowRatio;
                                this.layoutStrip(rowItems, x, y, width, stripHeight, rowValue, cells, true);

                                // Recurse for remaining items below
                                if (remaining.length > 0) {
                                    this.layoutItems(remaining, x, y + stripHeight, width, height - stripHeight, totalValue - rowValue, cells);
                                }
                            }
                        }

                        layoutStrip(items, x, y, width, height, totalValue, cells, isHorizontal) {
                            if (items.length === 0) return;

                            let offset = 0;
                            items.forEach(item => {
                                const ratio = item.value / totalValue;

                                if (isHorizontal) {
                                    const w = width * ratio;
                                    cells.push({
                                        x: x + offset,
                                        y: y,
                                        width: w,
                                        height: height,
                                        ...item
                                    });
                                    offset += w;
                                } else {
                                    const h = height * ratio;
                                    cells.push({
                                        x: x,
                                        y: y + offset,
                                        width: width,
                                        height: h,
                                        ...item
                                    });
                                    offset += h;
                                }
                            });
                        }

                        drawCell(cell, maxColor) {
                            const color = getColorForValue(cell.colorValue, maxColor);

                            this.ctx.fillStyle = color;
                            this.ctx.fillRect(cell.x, cell.y, cell.width, cell.height);

                            this.ctx.strokeStyle = '#fff';
                            this.ctx.lineWidth = 2;
                            this.ctx.strokeRect(cell.x, cell.y, cell.width, cell.height);

                            if (cell.width > 60 && cell.height > 40) {
                                this.ctx.fillStyle = '#fff';
                                this.ctx.font = 'bold 11px Segoe UI';
                                this.ctx.textAlign = 'center';
                                this.ctx.textBaseline = 'middle';
                                const shortName = cell.name.split('.').pop();
                                this.ctx.fillText(shortName, cell.x + cell.width/2, cell.y + cell.height/2);
                            }
                        }

                        update(sizeMetric, colorMetric) {
                            this.sizeMetric = sizeMetric;
                            this.colorMetric = colorMetric;
                            this.render();
                        }

                        getCellAt(x, y) {
                            return this.cells.find(cell =>
                                x >= cell.x && x < cell.x + cell.width &&
                                y >= cell.y && y < cell.y + cell.height
                            );
                        }
                    }

                    // ========== Scatter Plot Renderer ==========

                    class ScatterPlotRenderer {
                        constructor(canvas, packages, xMetric, yMetric, sizeMetric, showTrend) {
                            this.canvas = canvas;
                            this.ctx = canvas.getContext('2d');
                            this.packages = packages;
                            this.xMetric = xMetric;
                            this.yMetric = yMetric;
                            this.sizeMetric = sizeMetric;
                            this.showTrend = showTrend;
                            this.points = [];
                        }

                        render() {
                            const padding = 80;
                            const width = this.canvas.width;
                            const height = this.canvas.height;

                            this.ctx.clearRect(0, 0, width, height);

                            this.points = this.packages.map(pkg => ({
                                x: getPackageMetric(pkg, this.xMetric),
                                y: getPackageMetric(pkg, this.yMetric),
                                size: getPackageMetric(pkg, this.sizeMetric),
                                pkg: pkg
                            }));

                            const maxX = Math.max(...this.points.map(p => p.x), 1);
                            const maxY = Math.max(...this.points.map(p => p.y), 1);
                            const maxSize = Math.max(...this.points.map(p => p.size), 1);

                            this.drawGrid(padding, width, height);
                            this.drawAxes(padding, width, height, maxX, maxY);

                            if (this.showTrend && this.points.length > 1) {
                                this.drawTrendLine(padding, width, height, maxX, maxY);
                            }

                            this.points.forEach(point => {
                                const screenX = padding + (point.x / maxX) * (width - 2*padding);
                                const screenY = height - padding - (point.y / maxY) * (height - 2*padding);
                                const radius = (5 + (point.size / maxSize) * 25) * 1.2; // 20% larger

                                const color = getColorForValue(point.size, maxSize);
                                this.ctx.fillStyle = color;
                                this.ctx.beginPath();
                                this.ctx.arc(screenX, screenY, radius, 0, 2 * Math.PI);
                                this.ctx.fill();

                                this.ctx.strokeStyle = '#fff';
                                this.ctx.lineWidth = 2;
                                this.ctx.stroke();

                                point.screenX = screenX;
                                point.screenY = screenY;
                                point.radius = radius;
                            });

                            // Draw labels after all bubbles to ensure they appear on top
                            this.points.forEach(point => {
                                this.ctx.fillStyle = '#333';
                                this.ctx.font = '11px Segoe UI';
                                this.ctx.textAlign = 'left';
                                this.ctx.textBaseline = 'middle';
                                const shortName = point.pkg.packageName.split('.').pop();
                                this.ctx.fillText(shortName, point.screenX + point.radius + 4, point.screenY);
                            });
                        }

                        drawGrid(padding, width, height) {
                            this.ctx.strokeStyle = '#e0e0e0';
                            this.ctx.lineWidth = 1;
                            for (let i = 0; i <= 5; i++) {
                                const x = padding + i * (width - 2*padding) / 5;
                                const y = height - padding - i * (height - 2*padding) / 5;
                                this.ctx.beginPath();
                                this.ctx.moveTo(x, padding);
                                this.ctx.lineTo(x, height - padding);
                                this.ctx.stroke();
                                this.ctx.beginPath();
                                this.ctx.moveTo(padding, y);
                                this.ctx.lineTo(width - padding, y);
                                this.ctx.stroke();
                            }
                        }

                        drawAxes(padding, width, height, maxX, maxY) {
                            this.ctx.strokeStyle = '#333';
                            this.ctx.lineWidth = 2;
                            this.ctx.beginPath();
                            this.ctx.moveTo(padding, height - padding);
                            this.ctx.lineTo(width - padding, height - padding);
                            this.ctx.moveTo(padding, padding);
                            this.ctx.lineTo(padding, height - padding);
                            this.ctx.stroke();

                            // Draw tick marks and labels
                            this.ctx.fillStyle = '#666';
                            this.ctx.font = '11px Segoe UI';
                            this.ctx.strokeStyle = '#666';
                            this.ctx.lineWidth = 1;

                            // X-axis ticks and labels
                            const numXTicks = 5;
                            for (let i = 0; i <= numXTicks; i++) {
                                const x = padding + i * (width - 2*padding) / numXTicks;
                                const value = (i * maxX / numXTicks).toFixed(1);

                                // Tick mark
                                this.ctx.beginPath();
                                this.ctx.moveTo(x, height - padding);
                                this.ctx.lineTo(x, height - padding + 5);
                                this.ctx.stroke();

                                // Label
                                this.ctx.textAlign = 'center';
                                this.ctx.fillText(value, x, height - padding + 18);
                            }

                            // Y-axis ticks and labels
                            const numYTicks = 5;
                            for (let i = 0; i <= numYTicks; i++) {
                                const y = height - padding - i * (height - 2*padding) / numYTicks;
                                const value = (i * maxY / numYTicks).toFixed(0);

                                // Tick mark
                                this.ctx.beginPath();
                                this.ctx.moveTo(padding, y);
                                this.ctx.lineTo(padding - 5, y);
                                this.ctx.stroke();

                                // Label
                                this.ctx.textAlign = 'right';
                                this.ctx.fillText(value, padding - 10, y + 4);
                            }

                            // Axis titles
                            this.ctx.fillStyle = '#333';
                            this.ctx.font = 'bold 13px Segoe UI';
                            this.ctx.textAlign = 'center';
                            this.ctx.fillText(this.xMetric, width / 2, height - 10);

                            this.ctx.save();
                            this.ctx.translate(15, height / 2);
                            this.ctx.rotate(-Math.PI / 2);
                            this.ctx.fillText(this.yMetric, 0, 0);
                            this.ctx.restore();
                        }

                        drawTrendLine(padding, width, height, maxX, maxY) {
                            const n = this.points.length;
                            let sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;

                            this.points.forEach(p => {
                                sumX += p.x;
                                sumY += p.y;
                                sumXY += p.x * p.y;
                                sumX2 += p.x * p.x;
                            });

                            const slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX);
                            const intercept = (sumY - slope * sumX) / n;

                            this.ctx.strokeStyle = 'rgba(231, 76, 60, 0.5)';
                            this.ctx.lineWidth = 2;
                            this.ctx.setLineDash([5, 5]);
                            this.ctx.beginPath();

                            const x1 = padding;
                            const y1 = height - padding - (intercept / maxY) * (height - 2*padding);
                            const x2 = width - padding;
                            const y2 = height - padding - ((slope * maxX + intercept) / maxY) * (height - 2*padding);

                            this.ctx.moveTo(x1, y1);
                            this.ctx.lineTo(x2, y2);
                            this.ctx.stroke();
                            this.ctx.setLineDash([]);
                        }

                        update(xMetric, yMetric, sizeMetric, showTrend) {
                            this.xMetric = xMetric;
                            this.yMetric = yMetric;
                            this.sizeMetric = sizeMetric;
                            this.showTrend = showTrend;
                            this.render();
                        }

                        getPointAt(x, y) {
                            return this.points.find(point => {
                                const dx = x - point.screenX;
                                const dy = y - point.screenY;
                                return Math.sqrt(dx*dx + dy*dy) <= point.radius;
                            });
                        }
                    }

                    // ========== Treemap Wizard ==========

                    function initializeTreemapWizard() {
                        const openBtn = document.getElementById('open-treemap-btn');
                        const modal = document.getElementById('treemap-modal');
                        const closeBtn = document.getElementById('close-treemap-btn');
                        const generateBtn = document.getElementById('treemap-generate-btn');
                        const canvas = document.getElementById('treemap-canvas');
                        const tooltip = document.getElementById('treemap-tooltip');

                        let renderer = null;

                        openBtn.addEventListener('click', function() {
                            modal.classList.add('active');
                            const wrapper = canvas.parentElement;
                            canvas.width = wrapper.clientWidth - 20;
                            canvas.height = wrapper.clientHeight - 20;
                            generateTreemap();
                        });

                        closeBtn.addEventListener('click', function() {
                            modal.classList.remove('active');
                        });

                        modal.addEventListener('click', function(e) {
                            if (e.target === modal) modal.classList.remove('active');
                        });

                        generateBtn.addEventListener('click', generateTreemap);
                        document.getElementById('treemap-size-metric').addEventListener('change', generateTreemap);
                        document.getElementById('treemap-color-metric').addEventListener('change', generateTreemap);

                        canvas.addEventListener('mousemove', function(e) {
                            if (!renderer) return;
                            const rect = canvas.getBoundingClientRect();
                            const x = e.clientX - rect.left;
                            const y = e.clientY - rect.top;
                            const cell = renderer.getCellAt(x, y);

                            if (cell) {
                                tooltip.classList.add('active');
                                tooltip.innerHTML = `
                                    <strong>${"$"}{cell.name}</strong><br>
                                    ${"$"}{document.getElementById('treemap-size-metric').selectedOptions[0].text}: ${"$"}{Math.round(cell.value)}<br>
                                    ${"$"}{document.getElementById('treemap-color-metric').selectedOptions[0].text}: ${"$"}{cell.colorValue.toFixed(2)}
                                `;

                                // Position top-left corner of tooltip 10px to the left of cursor
                                tooltip.style.left = (e.clientX - 10) + 'px';
                                tooltip.style.top = e.clientY + 'px';
                            } else {
                                tooltip.classList.remove('active');
                            }
                        });

                        canvas.addEventListener('mouseleave', function() {
                            tooltip.classList.remove('active');
                        });

                        function generateTreemap() {
                            const sizeMetric = document.getElementById('treemap-size-metric').value;
                            const colorMetric = document.getElementById('treemap-color-metric').value;
                            const useFilter = document.getElementById('treemap-use-filter').checked;

                            let packages = window.analysisResult.packages;
                            if (useFilter) {
                                packages = getVisiblePackages();
                            }

                            if (renderer) {
                                renderer.packages = packages;
                                renderer.update(sizeMetric, colorMetric);
                            } else {
                                renderer = new TreemapRenderer(canvas, packages, sizeMetric, colorMetric);
                                renderer.render();
                            }
                        }

                        setupExportHandlers('treemap', canvas);
                    }

                    // ========== Scatter Plot Wizard ==========

                    function initializeScatterWizard() {
                        const openBtn = document.getElementById('open-scatter-btn');
                        const modal = document.getElementById('scatter-modal');
                        const closeBtn = document.getElementById('close-scatter-btn');
                        const generateBtn = document.getElementById('scatter-generate-btn');
                        const canvas = document.getElementById('scatter-canvas');
                        const tooltip = document.getElementById('scatter-tooltip');

                        let renderer = null;

                        openBtn.addEventListener('click', function() {
                            modal.classList.add('active');
                            const wrapper = canvas.parentElement;
                            canvas.width = wrapper.clientWidth - 20;
                            canvas.height = wrapper.clientHeight - 20;
                            generateScatter();
                        });

                        closeBtn.addEventListener('click', function() {
                            modal.classList.remove('active');
                        });

                        modal.addEventListener('click', function(e) {
                            if (e.target === modal) modal.classList.remove('active');
                        });

                        generateBtn.addEventListener('click', generateScatter);
                        ['scatter-x-metric', 'scatter-y-metric', 'scatter-size-metric'].forEach(id => {
                            document.getElementById(id).addEventListener('change', generateScatter);
                        });
                        document.getElementById('scatter-show-trend').addEventListener('change', generateScatter);

                        canvas.addEventListener('mousemove', function(e) {
                            if (!renderer) return;
                            const rect = canvas.getBoundingClientRect();
                            const x = e.clientX - rect.left;
                            const y = e.clientY - rect.top;
                            const point = renderer.getPointAt(x, y);

                            if (point) {
                                tooltip.classList.add('active');
                                tooltip.innerHTML = `
                                    <strong>${"$"}{point.pkg.packageName}</strong><br>
                                    ${"$"}{document.getElementById('scatter-x-metric').selectedOptions[0].text}: ${"$"}{point.x.toFixed(2)}<br>
                                    ${"$"}{document.getElementById('scatter-y-metric').selectedOptions[0].text}: ${"$"}{Math.round(point.y)}<br>
                                    ${"$"}{document.getElementById('scatter-size-metric').selectedOptions[0].text}: ${"$"}{point.size.toFixed(2)}
                                `;

                                // Position top-left corner of tooltip 10px to the left of cursor
                                tooltip.style.left = (e.clientX - 10) + 'px';
                                tooltip.style.top = e.clientY + 'px';
                            } else {
                                tooltip.classList.remove('active');
                            }
                        });

                        canvas.addEventListener('mouseleave', function() {
                            tooltip.classList.remove('active');
                        });

                        function generateScatter() {
                            const xMetric = document.getElementById('scatter-x-metric').value;
                            const yMetric = document.getElementById('scatter-y-metric').value;
                            const sizeMetric = document.getElementById('scatter-size-metric').value;
                            const showTrend = document.getElementById('scatter-show-trend').checked;
                            const useFilter = document.getElementById('scatter-use-filter').checked;

                            let packages = window.analysisResult.packages;
                            if (useFilter) {
                                packages = getVisiblePackages();
                            }

                            if (renderer) {
                                renderer.packages = packages;
                                renderer.update(xMetric, yMetric, sizeMetric, showTrend);
                            } else {
                                renderer = new ScatterPlotRenderer(canvas, packages, xMetric, yMetric, sizeMetric, showTrend);
                                renderer.render();
                            }
                        }

                        setupExportHandlers('scatter', canvas);
                    }

                    // ========== Export Functionality ==========

                    function setupExportHandlers(vizType, canvas) {
                        const exportBtns = document.querySelectorAll(`#${"$"}{vizType}-modal .btn-export`);

                        exportBtns.forEach(btn => {
                            btn.addEventListener('click', function() {
                                const format = this.dataset.format;

                                if (format === 'png') {
                                    canvas.toBlob(function(blob) {
                                        const url = URL.createObjectURL(blob);
                                        const a = document.createElement('a');
                                        a.href = url;
                                        a.download = `${"$"}{vizType}-visualization.png`;
                                        a.click();
                                        URL.revokeObjectURL(url);
                                    });
                                } else if (format === 'html') {
                                    const dataUrl = canvas.toDataURL();
                                    const html = `<!DOCTYPE html>
<html>
<head>
    <title>${"$"}{vizType.charAt(0).toUpperCase() + vizType.slice(1)} Visualization</title>
    <style>body { margin: 0; display: flex; justify-content: center; align-items: center; min-height: 100vh; background: #f5f5f5; }</style>
</head>
<body>
    <img src="${"$"}{dataUrl}" alt="${"$"}{vizType} visualization">
</body>
</html>`;
                                    const blob = new Blob([html], {type: 'text/html'});
                                    const url = URL.createObjectURL(blob);
                                    const a = document.createElement('a');
                                    a.href = url;
                                    a.download = `${"$"}{vizType}-${"$"}{Date.now()}.html`;
                                    a.click();
                                    URL.revokeObjectURL(url);
                                }
                            });
                        });
                    }
                """
                )
            }
        }
    }

    /**
     * Build unified hierarchical graph JSON for Cytoscape embedding.
     */
    private fun buildUnifiedGraphJson(result: AnalysisResult.Success): String {
        val graphData = buildUnifiedHierarchicalGraph(result)
        return json.encodeToString(graphData)
    }

    /**
     * Serialize DSM analysis to JSON for embedding in HTML.
     */
    private fun serializeDsmAnalysis(dsmAnalysis: com.jarlens.export.dsm.DsmAnalysis): String {
        return json.encodeToString(dsmAnalysis)
    }

    private fun serializePackagesWithMetrics(
        packages: List<Package>,
        packageValues: Map<String, MetricValues>,
        graph: CodeGraph,
        classValues: Map<String, MetricValues>
    ): String {
        val packagesJson = packages.joinToString(",\n") { pkg ->
            val values = packageValues.getValue(pkg.name)
            val classesJson = pkg.classes.joinToString(",\n") { cls ->
                val depsJson = graph.dependenciesOf(cls.name).entries.joinToString(",") { (to, type) ->
                    """{"from":"${cls.name}","to":"$to","type":"$type"}"""
                }
                val methodsCount = cls.methods.size
                val intCoupling = classValues.getValue(cls.name).int(MetricMetadata.INTERNAL_COUPLING)
                """{"name":"${cls.name}","outgoingDependencies":[$depsJson],""" +
                    """"methods":{"length":$methodsCount},"internalCoupling":$intCoupling}"""
            }

            // Compute metrics from package data
            val classMetrics = pkg.classes.map { classValues.getValue(it.name) }
            val totalInstructions = classMetrics.sumOf { it.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS) }
            val classCount = pkg.classes.size
            val afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_PKG)
            val efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_PKG)
            val instability = values[MetricMetadata.INSTABILITY_PKG]
            val avgWMC = classMetrics.map { it.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS) }.averageOrZero()
            val maxCC = pkg.classes.flatMap { it.methods }.maxOfOrNull { it.cyclomaticComplexity } ?: 0
            val avgLCOM4 = classMetrics.map { it.int(MetricMetadata.LCOM4) }.averageOrZero()

            """{"name":"${pkg.name}","packageName":"${pkg.name}","classes":[$classesJson],""" +
                """"totalInstructionCount":$totalInstructions,""" +
                """"classCount":$classCount,""" +
                """"afferentCoupling":$afferentCoupling,""" +
                """"efferentCoupling":$efferentCoupling,""" +
                """"instability":$instability,""" +
                """"averageClassWMC":$avgWMC,""" +
                """"maxMethodComplexity":$maxCC,""" +
                """"averageClassLCOM4":$avgLCOM4}"""
        }
        return "[$packagesJson]"
    }

    private fun List<Int>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()

    private fun serializeCycles(cycles: List<List<String>>): String {
        // Serialize package cycles as array of arrays
        val cyclesJson = cycles.joinToString(",") { cycle ->
            val cycleElements = cycle.joinToString(",") { "\"$it\"" }
            "[$cycleElements]"
        }
        return "[$cyclesJson]"
    }

    /**
     * Format metric value for display with appropriate CSS class.
     *
     * @param value Metric value (may be NaN)
     * @return Pair of (display string, CSS class)
     */
    private fun formatMetric(metricId: String, value: Double): Pair<String, String> {
        return if (value.isNaN()) {
            "N/A" to "metric-na"
        } else {
            "%.3f".format(Locale.US, value) to thresholds.cssClass(metricId, value)
        }
    }

    /**
     * Format coupling value for display with appropriate CSS class.
     *
     * @param coupling Coupling value (Ca + Ce)
     * @return Pair of (display string, CSS class)
     */
    private fun formatCoupling(metricId: String, coupling: Int): Pair<String, String> =
        coupling.toString() to thresholds.cssClass(metricId, coupling.toDouble())

    /**
     * Format relational cohesion value for display with appropriate CSS class.
     * Recommended range is 1.5-4.0 per research literature.
     *
     * @param value Relational cohesion value H = (R + 1) / N
     * @return Pair of (display string, CSS class)
     */
    /**
     * Maps each node to the cycles it belongs to (each cycle once per node, in cycle order).
     * Replaces per-row scans over all cycles, which were O(nodes x cycles).
     */
    private fun indexCyclesByNode(cycles: List<List<String>>): Map<String, List<List<String>>> {
        val index = mutableMapOf<String, MutableList<List<String>>>()
        cycles.forEach { cycle ->
            cycle.toSet().forEach { node ->
                index.getOrPut(
                    node
                ) { mutableListOf() }.add(cycle)
            }
        }
        return index
    }

    private fun formatRelationalCohesion(value: Double): Pair<String, String> =
        "%.2f".format(Locale.US, value) to thresholds.cssClass("relationalCohesion", value)

    /**
     * Format distance from main sequence for display with appropriate CSS class.
     * Distance: D = |A + I - 1|. Lower is better (balanced). High indicates Zone of Pain or Zone of Uselessness.
     *
     * @param value Distance value
     * @return Pair of (display string, CSS class)
     */
    private fun formatDistance(value: Double): Pair<String, String> {
        return if (value.isNaN()) {
            "N/A" to "metric-na"
        } else {
            "%.3f".format(Locale.US, value) to thresholds.cssClass("distance", value)
        }
    }

    /**
     * Format depth of inheritance tree for display with appropriate CSS class.
     * Sweet spot: 2-5. Too deep (>5) = fragile hierarchy, too shallow (0-1) = potential duplication.
     *
     * @param depth DIT value
     * @return Pair of (display string, CSS class)
     */
    private fun formatDIT(depth: Int): Pair<String, String> =
        depth.toString() to thresholds.cssClass("depthOfInheritance", depth.toDouble())

    /**
     * Format a metric value with color coding based on MetricMetadata thresholds.
     * Generic function that replaces specialized formatters.
     */
    @Suppress("ReturnCount")
    private fun formatWithThresholds(
        value: Double,
        metadata: MetricMetadata,
        decimalPlaces: Int = 1,
        forceInteger: Boolean = false
    ): Pair<String, String> {
        if (value.isNaN()) return "N/A" to "metric-na"

        val formatted = if (forceInteger && value == value.toInt().toDouble()) {
            value.toInt().toString()
        } else {
            "%.${decimalPlaces}f".format(Locale.US, value)
        }

        return formatted to thresholds.cssClass(metadata.id, value)
    }

    /**
     * Format cyclomatic complexity with color coding.
     */
    private fun formatCyclomaticComplexity(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.CYCLOMATIC_COMPLEXITY)

    /**
     * Format generic complexity metric (WMC, avg complexity).
     */
    private fun formatComplexity(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.WEIGHTED_METHODS_PER_CLASS)

    /**
     * Format LCOM4 metric with color coding.
     */
    private fun formatLCOM4(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.LCOM4)

    private fun formatParameterCount(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.MAX_METHOD_PARAMETER_COUNT, decimalPlaces = 2, forceInteger = true)

    private fun formatRFC(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.RESPONSE_FOR_CLASS, decimalPlaces = 0, forceInteger = true)

    private fun formatCBO(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.COUPLING_BETWEEN_OBJECTS, decimalPlaces = 0, forceInteger = true)

    private fun formatTCC(value: Double): Pair<String, String> =
        formatWithThresholds(value, MetricMetadata.TIGHT_CLASS_COHESION, decimalPlaces = 3)
}
