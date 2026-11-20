package com.jarlens.export

import com.jarlens.export.dsm.buildDsmAnalysis
import com.jarlens.model.AnalysisResult
import com.jarlens.model.MetricMetadata
import com.jarlens.model.ValueDescriptor
import com.jarlens.model.thresholds.ThresholdConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream

/**
 * Multi-file HTML report generator that creates separate HTML template and JSON data files.
 *
 * Output structure:
 * - {outputPath}/index.html (HTML template with JavaScript loader)
 * - {outputPath}/data/cycles.json (Package and class cycles)
 * - {outputPath}/data/graph.json (Cytoscape graph data)
 * - {outputPath}/data/packages.json (Package metrics, DSM, and summary)
 * - {outputPath}/data/classes.json (Class metrics)
 */
@Suppress("LargeClass", "TooManyFunctions") // Contains complete HTML template with embedded JavaScript
class MultiFileReportGenerator : ReportWriter {
    // The thresholds of the result being reported; set at the start of each report
    private var thresholds = ThresholdConfig(emptyMap())

    companion object {
        private const val COMPRESSION_THRESHOLD_BYTES = 5120 // 5KB
        private const val BUFFER_SIZE = 8192 // 8KB buffer for optimal compression
    }

    private val json = Json {
        prettyPrint = false // Minimize file size
        encodeDefaults = true
        allowSpecialFloatingPointValues = true // Handle NaN/Infinity in instability
    }

    /**
     * Helper function to generate HTML table header for a metric.
     * Handles escaping of description text for HTML attributes.
     */
    private fun metricTh(metric: MetricMetadata, sortType: String = "number"): String {
        val escapedDesc = metric.description
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """<th data-sort="$sortType" title="$escapedDesc">${metric.displayName}""" +
            """<span class="sort-indicator" aria-hidden="true"></span></th>"""
    }

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        generate(result, outputDir.path)
        return listOf("index.html", "data/*.json")
    }

    /**
     * Generate multi-file report from analysis result.
     *
     * @param result Analysis result to report on
     * @param outputPath Path to output directory (will be created if doesn't exist)
     */
    fun generate(result: AnalysisResult.Success, outputPath: String) {
        thresholds = result.thresholds
        val outputDir = File(outputPath)
        val dataDir = File(outputDir, "data")

        // Create directories
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw IOException("Cannot create output directory: ${outputDir.absolutePath}")
        }
        if (!dataDir.exists() && !dataDir.mkdirs()) {
            throw IOException("Cannot create data directory: ${dataDir.absolutePath}")
        }

        // Write HTML template
        File(outputDir, "index.html").writeText(generateHtmlTemplate())

        // Write JSON data files using streaming
        writeCyclesJson(result, dataDir)
        writeGraphJson(result, dataDir)
        writePackagesJson(result, dataDir)
        writeClassesJson(result, dataDir)
        writeDsmJson(result, dataDir)
    }

    /**
     * Write JSON content to file, compressing if size exceeds threshold.
     * Files >= 5KB are written as .json.gz, smaller files as .json.
     *
     * @param jsonContent The JSON string to write
     * @param dataDir The data directory
     * @param baseName The base filename without extension (e.g., "cycles", "graph")
     * @return The actual filename written (either baseName.json or baseName.json.gz)
     */
    private fun writeJsonWithCompression(jsonContent: String, dataDir: File, baseName: String): String {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)

        if (bytes.size < COMPRESSION_THRESHOLD_BYTES) {
            // Write uncompressed .json
            File(dataDir, "$baseName.json").writeText(jsonContent)
            return "$baseName.json"
        }

        // Write compressed .json.gz
        val gzFile = File(dataDir, "$baseName.json.gz")
        FileOutputStream(gzFile).use { fos ->
            BufferedOutputStream(fos, BUFFER_SIZE).use { bos ->
                GZIPOutputStream(bos).use { gzos ->
                    gzos.write(bytes)
                    gzos.finish() // Critical: flush compression state before close
                }
            }
        }
        return "$baseName.json.gz"
    }

    /**
     * Write cycles.json containing package and class cycles.
     */
    private fun writeCyclesJson(result: AnalysisResult.Success, dataDir: File) {
        val cyclesData = CyclesData(
            packageCycles = result.cycles,
            classCycles = result.classCycles
        )

        val jsonString = json.encodeToString(cyclesData)
        writeJsonWithCompression(jsonString, dataDir, "cycles")
    }

    /**
     * Write graph.json containing Cytoscape graph data.
     */
    private fun writeGraphJson(result: AnalysisResult.Success, dataDir: File) {
        val graphData = buildUnifiedHierarchicalGraph(result)

        val jsonString = json.encodeToString(graphData)
        writeJsonWithCompression(jsonString, dataDir, "graph")
    }

    /**
     * Write packages.json containing package metrics and summary.
     */
    private fun writePackagesJson(result: AnalysisResult.Success, dataDir: File) {
        // Pre-compute package cycle counts
        val packageCycleCounts = result.packageCycleCounts

        val packagesData = PackagesData(
            packages = result.packages.map { pkg ->
                pkg.toSummaryDto(result.valuesOf(pkg), packageCycleCounts[pkg.name] ?: 0)
            },
            summary = SummaryMetrics(
                packageCount = result.packages.size,
                classCount = result.packages.sumOf { it.classes.size },
                cycleCount = result.cycles.size
            )
        )

        val jsonString = json.encodeToString(packagesData)
        writeJsonWithCompression(jsonString, dataDir, "packages")
    }

    /**
     * Write classes.json containing class metrics for all classes.
     */
    private fun writeClassesJson(result: AnalysisResult.Success, dataDir: File) {
        // Pre-compute class cycle counts
        val classCycleCounts = result.classCycleCounts

        val classesData = result.packages.flatMap { pkg ->
            pkg.classes.map { cls ->
                cls.toDto(
                    classCycleCounts[cls.name] ?: 0,
                    result.valuesOf(cls),
                    result.methodValues.getValue(cls.name)
                )
            }
        }

        val jsonString = json.encodeToString(classesData)
        writeJsonWithCompression(jsonString, dataDir, "classes")
    }

    /**
     * Write dsm.json containing DSM analysis data.
     * Loaded on-demand when user views DSM tab.
     */
    private fun writeDsmJson(result: AnalysisResult.Success, dataDir: File) {
        val dsmData = buildDsmAnalysis(result)

        val jsonString = json.encodeToString(dsmData)
        writeJsonWithCompression(jsonString, dataDir, "dsm")
    }

    /**
     * Generate minimal HTML template with placeholder for JavaScript data loading.
     */
    @Suppress("LongMethod") // HTML template generation is naturally verbose
    private fun generateHtmlTemplate(): String {
        return """
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>JarLens - Dependency Analysis Report</title>

    <!-- Cytoscape.js -->
    <script src="https://cdnjs.cloudflare.com/ajax/libs/cytoscape/3.28.1/cytoscape.min.js"></script>

    <!-- Cytoscape.js layout extensions -->
    <script src="https://unpkg.com/layout-base/layout-base.js"></script>
    <script src="https://unpkg.com/cose-base/cose-base.js"></script>
    <script src="https://unpkg.com/cytoscape-fcose/cytoscape-fcose.js"></script>

    <!-- Dagre layout (hierarchical) -->
    <script src="https://unpkg.com/dagre@0.8.5/dist/dagre.min.js"></script>
    <script src="https://unpkg.com/cytoscape-dagre@2.5.0/cytoscape-dagre.js"></script>

    <!-- Expand/collapse extension for compound nodes -->
    <script src="https://unpkg.com/cytoscape-expand-collapse@4.1.0/cytoscape-expand-collapse.js"></script>

    <style>
        ${ReportStyles.css}

        /* Skeleton loading styles */
        .skeleton {
            background: linear-gradient(90deg,
                #f0f0f0 25%,
                #e0e0e0 50%,
                #f0f0f0 75%
            );
            background-size: 200% 100%;
            animation: shimmer 1.5s ease-in-out infinite;
            border-radius: 4px;
        }

        @keyframes shimmer {
            0% { background-position: 200% 0; }
            100% { background-position: -200% 0; }
        }

        @keyframes spin {
            0% { transform: rotate(0deg); }
            100% { transform: rotate(360deg); }
        }

        .skeleton-graph {
            width: 100%;
            height: 600px;
            margin-bottom: 20px;
        }

        .skeleton-table-header {
            width: 100%;
            height: 40px;
            margin-bottom: 8px;
        }

        .skeleton-table-row {
            width: 100%;
            height: 48px;
            margin-bottom: 4px;
        }

        @media (prefers-reduced-motion: reduce) {
            .skeleton {
                animation: none;
            }
        }

        /* Error display */
        .error-box {
            background-color: #fee;
            border: 1px solid #fcc;
            border-radius: 4px;
            padding: 20px;
            margin: 20px 0;
        }

        .error-box h3 {
            margin-top: 0;
            color: #c33;
        }

        .warning-box {
            background-color: #ffc;
            border: 1px solid #fc9;
            border-radius: 4px;
            padding: 15px;
            margin: 20px 0;
        }

        .warning-box h3 {
            margin-top: 0;
            color: #c90;
        }

        #file-protocol-warning {
            display: none;
        }
    </style>
</head>
<body>
    <div class="container">
        <!-- File protocol warning -->
        <div id="file-protocol-warning" class="warning-box">
            <h3>⚠ CORS Restriction Detected</h3>
            <p><strong>This report must be served via HTTP to load data files.</strong></p>
            <p>Serve this directory using:</p>
            <pre style="background: #333; color: #fff; padding: 10px; border-radius: 4px;">python -m http.server</pre>
            <p>or</p>
            <pre style="background: #333; color: #fff; padding: 10px; border-radius: 4px;">npx serve</pre>
        </div>

        <!-- Error container -->
        <div id="error-container" style="display: none;"></div>

        <!-- Header -->
        <header>
            <h1>jarlens - Coupling Analysis Report</h1>
            <p>Generated: <span id="generation-timestamp">Loading...</span></p>
        </header>

        <!-- Summary Cards -->
        <div class="summary">
            <div class="summary-card">
                <div class="summary-value skeleton skeleton-table-header" id="package-count">-</div>
                <div class="summary-label">Packages</div>
            </div>
            <div class="summary-card">
                <div class="summary-value skeleton skeleton-table-header" id="class-count">-</div>
                <div class="summary-label">Classes</div>
            </div>
            <div class="summary-card">
                <div class="summary-value skeleton skeleton-table-header" id="cycle-count">-</div>
                <div class="summary-label">Cycles Detected</div>
            </div>
        </div>

        <!-- Cycle Warnings Section (hidden by default, shown if cycles > 0) -->
        <div class="section warning" id="cycle-warnings-section" style="display: none;">
            <div class="section-header">
                <h3>⚠ Dependency Cycles Detected</h3>
                <div class="section-actions">
                    <button class="btn-icon" id="collapse-cycles-btn" title="Collapse section">−</button>
                </div>
            </div>
            <div class="cycles-content" id="cycles-content">
                <div class="cycle-filter">
                    <label for="cycle-search">Filter cycles: </label>
                    <input type="text" id="cycle-search" placeholder="Search by package name...">
                    <button class="btn-icon" id="clear-cycle-filter-btn" title="Clear filter">×</button>
                    <span id="cycle-count-display" class="cycle-count"></span>
                </div>
                <div class="cycles-list" id="cycles-list">
                    <!-- Cycles populated by JavaScript -->
                </div>
            </div>
        </div>

        <!-- Graph Section -->
        <div class="section graph-section">
            <div class="section-header">
                <h2>Dependency Graph</h2>
                <div class="section-actions">
                    <button class="btn-icon" id="fullscreen-btn" title="Open in fullscreen">⛶</button>
                    <button class="btn-icon" id="collapse-graph-btn" title="Collapse section">−</button>
                </div>
            </div>
            <div class="graph-content" id="graph-content">
                <div style="display: flex; gap: 0; height: 700px; position: relative; overflow: hidden;">
                    <!-- Graph Main Area (left side) -->
                    <div id="graph-main-area" style="flex: 1; display: flex; flex-direction: column; min-width: 0; border: 1px solid #ddd; border-radius: 8px 0 0 8px; overflow: hidden; position: relative; z-index: 1;">
                        <!-- Top info bar -->
                        <div class="graph-controls" style="padding: 10px; background: #f8f9fa; flex-shrink: 0;">
                            <span class="view-indicator" id="current-view" style="font-size: 0.9rem;">Hierarchical View - Double-click packages to expand/collapse</span>
                        </div>

                        <!-- Graph canvas -->
                        <div id="dependency-graph" class="skeleton skeleton-graph" style="flex: 1; background: #fff; min-height: 0; opacity: 0; transition: opacity 0.3s ease; position: relative;">
                            <!-- Loading spinner overlay -->
                            <div id="graph-loading-spinner" style="position: absolute; top: 0; left: 0; right: 0; bottom: 0; background: rgba(255,255,255,0.95); display: flex; flex-direction: column; align-items: center; justify-content: center; z-index: 1000;">
                                <div style="width: 50px; height: 50px; border: 4px solid #f3f3f3; border-top: 4px solid #3498db; border-radius: 50%; animation: spin 1s linear infinite;"></div>
                                <div id="loading-status" style="margin-top: 20px; font-size: 14px; color: #666;">Loading graph...</div>
                            </div>
                        </div>

                        <!-- Legend at bottom -->
                        <div class="graph-legend" style="padding: 8px; background: #f8f9fa; border-top: 1px solid #ddd; font-size: 0.85rem; color: #666; flex-shrink: 0; display: flex; flex-wrap: wrap; gap: 12px; align-items: center;">
                            <span class="legend-item" style="font-weight: 500;">Edge Styles:</span>
                            <span class="legend-item" style="display: flex; align-items: center; gap: 4px;"><span style="width: 24px; height: 2px; background: #2c3e50; border-top: 2px solid #2c3e50;"></span>Inheritance</span>
                            <span class="legend-item" style="display: flex; align-items: center; gap: 4px;"><span style="width: 24px; height: 1px; border-top: 1.5px dashed #7f8c8d;"></span>Method Call</span>
                            <span class="legend-item" style="display: flex; align-items: center; gap: 4px;"><span style="width: 24px; height: 1px; border-top: 1.5px dotted #16a085;"></span>Field Access</span>
                            <span class="legend-item" style="display: flex; align-items: center; gap: 4px;"><span style="width: 24px; height: 1px; border-top: 1.5px dashed #e67e22;"></span>Annotation</span>
                            <span class="legend-item" style="display: flex; align-items: center; gap: 4px;"><span style="width: 24px; height: 3px; background: #9b59b6;"></span>Cycle</span>
                        </div>
                    </div>

                    <!-- Floating button to show sidebar when collapsed -->
                    <button id="show-sidebar-btn" style="display: none; position: absolute; top: 50%; right: 10px; transform: translateY(-50%); background: #3498db; color: white; border: none; border-radius: 4px 0 0 4px; padding: 12px 8px; cursor: pointer; font-size: 1rem; box-shadow: -2px 2px 6px rgba(0,0,0,0.2); z-index: 1000; transition: all 0.2s; pointer-events: auto;" title="Show controls">»</button>

                    <!-- Controls Sidebar (right side) -->
                    <div id="graph-controls-sidebar" style="width: 350px; min-width: 350px; max-width: 350px; height: 100%; background: #f8f9fa; border: 1px solid #ddd; border-radius: 0 8px 8px 0; display: flex; flex-direction: column; flex-shrink: 0; overflow: hidden;">
                        <!-- Sidebar header with collapse button -->
                        <div style="padding: 10px 15px; background: #e9ecef; border-bottom: 1px solid #ddd; display: flex; justify-content: space-between; align-items: center; flex-shrink: 0;">
                            <span style="font-weight: 600; color: #2c3e50; font-size: 0.95rem;">Graph Controls</span>
                            <button class="btn-icon" id="toggle-sidebar-btn" title="Collapse sidebar" style="padding: 4px 8px; font-size: 1rem;">«</button>
                        </div>

                        <!-- Controls area with scrolling -->
                        <div class="graph-filters" id="sidebar-content" style="padding: 15px; flex: 1; overflow-y: auto; min-height: 0;">
                            <!-- Explore section -->
                            <h3 style="margin-top: 0; margin-bottom: 12px; font-size: 16px; color: #333;">Explore</h3>

                            <!-- Expand/Collapse All -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <button class="btn" id="expand-all-btn">Expand All Packages</button>
                                <button class="btn" id="collapse-all-btn">Collapse All Packages</button>
                            </div>

                            <!-- Coupling percentile filter -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label for="coupling-filter">Show Top: </label>
                                <input type="range" id="coupling-filter" min="0" max="100" value="10" style="width: 200px; vertical-align: middle;">
                                <span id="coupling-filter-value" style="margin-left: 10px; font-weight: bold;">10%</span>
                            </div>

                            <!-- Search & select -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label for="node-search">Search: </label>
                                <input type="text" id="node-search" placeholder="Search packages/classes..." style="width: 250px; padding: 4px 8px;">
                                <button class="btn" id="clear-search-btn">Clear</button>
                            </div>

                            <!-- Focus mode -->
                            <div class="filter-control">
                                <label for="focus-depth">Focus Depth: </label>
                                <input type="range" id="focus-depth" min="0" max="3" value="0" style="width: 150px; vertical-align: middle;">
                                <span id="focus-depth-value" style="margin-left: 10px; font-weight: bold;">Off</span>
                            </div>

                            <!-- Analysis section -->
                            <h3 style="margin-top: 20px; margin-bottom: 12px; font-size: 16px; color: #333;">Analysis</h3>

                            <!-- Cycle highlighter -->
                            <div class="filter-control" style="margin-bottom: 10px; display: flex; align-items: center;">
                                <label style="display: flex; align-items: center; cursor: pointer;">
                                    <input type="checkbox" id="highlight-cycles" checked style="margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;">
                                    <span style="display: inline-block; width: 20px; height: 20px; background: #9b59b6; border: 1px solid #333; margin-right: 8px; border-radius: 3px;"></span>
                                    Highlight Cycle Dependencies
                                </label>
                            </div>

                            <!-- Top 5 packages highlighter -->
                            <div class="filter-control" style="margin-bottom: 10px; display: flex; align-items: center;">
                                <label style="display: flex; align-items: center; cursor: pointer;">
                                    <input type="checkbox" id="highlight-top5-packages" checked style="margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;">
                                    <span style="display: inline-block; width: 20px; height: 20px; background: #ff6b6b; border: 1px solid #333; margin-right: 8px; border-radius: 3px;"></span>
                                    Highlight Top 5 Coupled Packages
                                </label>
                            </div>

                            <!-- Top 5 classes highlighter -->
                            <div class="filter-control" style="margin-bottom: 10px; display: flex; align-items: center;">
                                <label style="display: flex; align-items: center; cursor: pointer;">
                                    <input type="checkbox" id="highlight-top5-classes" style="margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;">
                                    <span style="display: inline-block; width: 20px; height: 20px; background: #ff6b6b; border: 1px solid #333; margin-right: 8px; border-radius: 3px;"></span>
                                    Highlight Top 5 Coupled Classes (relative)
                                </label>
                            </div>

                            <!-- Hide isolated nodes -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label>
                                    <input type="checkbox" id="hide-isolated" style="margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;">
                                    Hide Isolated Nodes
                                </label>
                            </div>

                            <!-- Hide internal dependencies -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label>
                                    <input type="checkbox" id="hide-internal-deps" style="margin-right: 8px; width: 18px; height: 18px; vertical-align: middle;">
                                    Hide Internal Package Dependencies
                                </label>
                            </div>

                            <!-- Layout section -->
                            <h3 style="margin-top: 20px; margin-bottom: 12px; font-size: 16px; color: #333;">Layout</h3>

                            <!-- Layout algorithm selector -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label for="layout-algorithm">Algorithm: </label>
                                <select id="layout-algorithm" style="padding: 4px 8px; margin-left: 8px;">
                                    <option value="dagre">Dagre</option>
                                    <option value="fcose" selected>fCoSE</option>
                                    <option value="cose">CoSE</option>
                                    <option value="breadthfirst">Breadthfirst</option>
                                    <option value="circle">Circle</option>
                                    <option value="grid">Grid</option>
                                </select>
                                <button class="btn" id="apply-layout-btn">Apply</button>
                            </div>

                            <!-- Node separation control -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <label for="node-spacing">Node Spacing: </label>
                                <input type="range" id="node-spacing" min="50" max="300" value="150" style="width: 200px; vertical-align: middle;">
                                <span id="node-spacing-value" style="margin-left: 10px; font-weight: bold;">150</span>
                            </div>

                            <!-- Fit graph button -->
                            <div class="filter-control" style="margin-bottom: 10px;">
                                <button class="btn" id="fit-graph-control-btn" style="padding: 8px 16px; font-weight: bold; width: 100%;">Fit Graph to View</button>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </div>

        <!-- Package Metrics Section -->
        <div class="section">
            <div class="section-header">
                <h2>Package Metrics</h2>
                <div class="section-actions">
                    <button class="btn-icon" id="collapse-packages-btn" title="Collapse section">−</button>
                </div>
            </div>
            <div class="packages-content" id="packages-content">
                <div class="table-filter">
                    <label for="package-table-filter">Filter: </label>
                    <input type="text" id="package-table-filter" placeholder="Regex filter for packages...">
                    <button class="btn-icon" id="clear-package-filter-btn" title="Clear filter">×</button>
                    <button class="btn" id="open-dsm-btn" style="margin-left: auto;" title="Open Dependency Structure Matrix for visible packages">Open DSM</button>
                    <button class="btn" id="open-treemap-btn" style="margin-left: 8px;" title="Open Treemap visualization wizard">📊 Treemap</button>
                    <button class="btn" id="open-scatter-btn" style="margin-left: 8px;" title="Open Scatter Plot visualization wizard">📈 Scatter</button>
                </div>
                <table id="package-metrics-table">
                    <thead>
                        <tr>
                            <th data-sort="text">Package Name<span class="sort-indicator" aria-hidden="true"></span></th>
                            ${metricTh(MetricMetadata.CLASS_COUNT)}
                            ${metricTh(MetricMetadata.NON_PRIVATE_CLASS_COUNT)}
                            ${metricTh(MetricMetadata.INTERNAL_DEPENDENCIES)}
                            ${metricTh(MetricMetadata.RELATIONAL_COHESION)}
                            ${metricTh(MetricMetadata.AVG_CLASS_WMC)}
                            ${metricTh(MetricMetadata.MAX_CLASS_WMC)}
                            ${metricTh(MetricMetadata.AVG_LCOM4)}
                            ${metricTh(MetricMetadata.MAX_METHOD_CC_PKG)}
                            ${metricTh(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG)}
                            ${metricTh(MetricMetadata.AVG_INSTRUCTION_COUNT_PKG)}
                            ${metricTh(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG)}
                            ${metricTh(MetricMetadata.AFFERENT_COUPLING_PKG)}
                            ${metricTh(MetricMetadata.EFFERENT_COUPLING_PKG)}
                            ${metricTh(MetricMetadata.TOTAL_COUPLING_PKG)}
                            ${metricTh(MetricMetadata.INSTABILITY_PKG)}
                            ${metricTh(MetricMetadata.ABSTRACTNESS)}
                            ${metricTh(MetricMetadata.DISTANCE)}
                            <th data-sort="text">In Cycle<span class="sort-indicator" aria-hidden="true"></span></th>
                        </tr>
                    </thead>
                    <tbody id="package-metrics-tbody">
                        <!-- Skeleton loading -->
                        <tr><td colspan="16"><div class="skeleton skeleton-table-row"></div></td></tr>
                        <tr><td colspan="12"><div class="skeleton skeleton-table-row"></div></td></tr>
                        <tr><td colspan="12"><div class="skeleton skeleton-table-row"></div></td></tr>
                    </tbody>
                </table>
                <div class="pagination-controls">
                    <div class="page-size-selector">
                        <label for="package-page-size">Rows per page: </label>
                        <select id="package-page-size">
                            <option value="5">5</option>
                            <option value="10" selected>10</option>
                            <option value="25">25</option>
                            <option value="50">50</option>
                            <option value="100">100</option>
                            <option value="all">All</option>
                        </select>
                    </div>
                    <div class="pagination-info">
                        <span id="package-page-info">-</span>
                    </div>
                    <div class="pagination-buttons">
                        <button id="package-first-page" class="btn-icon" title="First page">⟪</button>
                        <button id="package-prev-page" class="btn-icon" title="Previous page">‹</button>
                        <button id="package-next-page" class="btn-icon" title="Next page">›</button>
                        <button id="package-last-page" class="btn-icon" title="Last page">⟫</button>
                    </div>
                </div>
            </div>
        </div>

        <!-- Class Metrics Section -->
        <div class="section">
            <div class="section-header">
                <h2>Class Metrics</h2>
                <div class="section-actions">
                    <button class="btn-icon" id="collapse-classes-btn" title="Collapse section">−</button>
                </div>
            </div>
            <div class="classes-content" id="classes-content">
                <div class="table-filter">
                    <label for="class-table-filter">Filter: </label>
                    <input type="text" id="class-table-filter" placeholder="Regex filter for classes...">
                    <button class="btn-icon" id="clear-class-filter-btn" title="Clear filter">×</button>
                </div>
                <table id="class-metrics-table">
                    <thead>
                        <tr>
                            <th data-sort="text">Class Name<span class="sort-indicator" aria-hidden="true"></span></th>
                            ${metricTh(MetricMetadata.METHOD_COUNT)}
                            ${metricTh(MetricMetadata.NON_PRIVATE_METHOD_COUNT)}
                            ${metricTh(MetricMetadata.INTERNAL_COUPLING)}
                            ${metricTh(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)}
                            ${metricTh(MetricMetadata.AVG_METHOD_COMPLEXITY)}
                            ${metricTh(MetricMetadata.MAX_METHOD_COMPLEXITY)}
                            ${metricTh(MetricMetadata.LCOM4)}
                            ${metricTh(MetricMetadata.AVG_METHOD_PARAMETER_COUNT)}
                            ${metricTh(MetricMetadata.MAX_METHOD_PARAMETER_COUNT)}
                            ${metricTh(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS)}
                            ${metricTh(MetricMetadata.RESPONSE_FOR_CLASS)}
                            ${metricTh(MetricMetadata.COUPLING_BETWEEN_OBJECTS)}
                            ${metricTh(MetricMetadata.TIGHT_CLASS_COHESION)}
                            ${metricTh(MetricMetadata.AFFERENT_COUPLING_CLASS)}
                            ${metricTh(MetricMetadata.EFFERENT_COUPLING_CLASS)}
                            ${metricTh(MetricMetadata.TOTAL_COUPLING_CLASS)}
                            <th data-sort="text">In Cycle<span class="sort-indicator" aria-hidden="true"></span></th>
                            <th data-sort="text" title="${ValueDescriptor.CLASS_KIND.description}">${ValueDescriptor.CLASS_KIND.displayName}<span class="sort-indicator" aria-hidden="true"></span></th>
                        </tr>
                    </thead>
                    <tbody id="class-metrics-tbody">
                        <!-- Skeleton loading -->
                        <tr><td colspan="8"><div class="skeleton skeleton-table-row"></div></td></tr>
                        <tr><td colspan="8"><div class="skeleton skeleton-table-row"></div></td></tr>
                        <tr><td colspan="8"><div class="skeleton skeleton-table-row"></div></td></tr>
                    </tbody>
                </table>
                <div class="pagination-controls">
                    <div class="page-size-selector">
                        <label for="class-page-size">Rows per page: </label>
                        <select id="class-page-size">
                            <option value="5">5</option>
                            <option value="10" selected>10</option>
                            <option value="25">25</option>
                            <option value="50">50</option>
                            <option value="100">100</option>
                            <option value="all">All</option>
                        </select>
                    </div>
                    <div class="pagination-info">
                        <span id="class-page-info">-</span>
                    </div>
                    <div class="pagination-buttons">
                        <button id="class-first-page" class="btn-icon" title="First page">⟪</button>
                        <button id="class-prev-page" class="btn-icon" title="Previous page">‹</button>
                        <button id="class-next-page" class="btn-icon" title="Next page">›</button>
                        <button id="class-last-page" class="btn-icon" title="Last page">⟫</button>
                    </div>
                </div>
            </div>
        </div>
    </div>

    <!-- DSM Modal (outside container for overlay) -->
    <div id="dsm-modal" class="dsm-modal">
        <div class="dsm-modal-content">
            <!-- Header with controls -->
            <div class="dsm-modal-header">
                <h2>Dependency Structure Matrix (DSM)</h2>
                <div class="dsm-modal-controls">
                    <label>Ordering:
                        <select id="dsm-ordering">
                            <option value="alphabetical" selected>Alphabetical</option>
                            <option value="layered">Layered (Minimize Feedback)</option>
                            <option value="clustered">Clustered (Maximize Modularity)</option>
                        </select>
                    </label>
                    <label>Color by:
                        <select id="dsm-color-mode">
                            <option value="type" selected>Type (Default)</option>
                            <option value="strength">Dependency Strength</option>
                            <option value="instability">Instability</option>
                        </select>
                    </label>
                    <div class="dsm-zoom-controls">
                        <button class="btn-icon" id="dsm-zoom-out" title="Zoom out">−</button>
                        <span id="dsm-zoom-level" style="min-width: 3rem; text-align: center; font-weight: 600; color: #2c3e50;">100%</span>
                        <button class="btn-icon" id="dsm-zoom-in" title="Zoom in">+</button>
                        <button class="btn-icon" id="dsm-zoom-reset" title="Reset zoom">⊙</button>
                    </div>
                    <button class="btn" id="dsm-export-btn">Export ▼</button>
                    <button class="btn" id="close-dsm-btn">Close</button>
                </div>
            </div>

            <!-- Main content area: canvas and analysis side-by-side -->
            <div style="display: flex; flex: 1; min-height: 0; overflow: hidden;">
                <!-- DSM Canvas Container (left side) -->
                <div class="dsm-canvas-wrapper" id="dsm-canvas-wrapper" style="position: relative; flex: 1; overflow: hidden; min-width: 400px;">
                    <canvas id="dsm-canvas" style="display: block; cursor: grab;"></canvas>
                    <!-- Cell tooltip -->
                    <div id="dsm-tooltip" style="position: absolute; background: rgba(0,0,0,0.9); color: white; padding: 8px 12px; border-radius: 4px; font-size: 12px; pointer-events: none; white-space: nowrap; z-index: 10000; display: none;"></div>
                </div>

                <!-- Analysis Panel (right side) -->
                <div class="dsm-analysis-panel" id="dsm-analysis-panel" style="width: 350px; min-width: 350px; background: #f8f9fa; border-left: 1px solid #ddd; overflow-y: auto; padding: 20px;">
                    <h3 style="margin-top: 0;">DSM Analysis</h3>
                    <div id="dsm-analysis-content">
                        <p style="color: #666;">Click on a package to see detailed metrics and dependencies.</p>
                    </div>
                </div>
            </div>
        </div>
    </div>

    <!-- Treemap Visualization Modal -->
    <div id="treemap-modal" class="viz-modal">
        <div class="viz-modal-content">
            <div class="viz-modal-header">
                <h2>Treemap Visualization</h2>
                <button id="close-treemap-btn" class="btn">Close</button>
            </div>
            <div style="display: flex; flex: 1; min-height: 0; overflow: hidden;">
                <div class="viz-wizard-panel">
                    <div class="wizard-section">
                        <label for="treemap-size-metric">Size by:</label>
                        <select id="treemap-size-metric">
                            <option value="instructions" selected>Instructions</option>
                            <option value="classes">Class Count</option>
                            <option value="coupling">Coupling (Ca+Ce)</option>
                            <option value="wmc">Weighted Methods (WMC)</option>
                        </select>
                    </div>
                    <div class="wizard-section">
                        <label for="treemap-color-metric">Color by:</label>
                        <select id="treemap-color-metric">
                            <option value="wmc" selected>Avg WMC</option>
                            <option value="instability">Instability</option>
                            <option value="maxCC">Max Cyclomatic Complexity</option>
                            <option value="lcom4">LCOM4</option>
                        </select>
                    </div>
                    <div class="wizard-section">
                        <label>
                            <input type="checkbox" id="treemap-use-filter" checked>
                            Use current package filter
                        </label>
                    </div>
                    <button id="treemap-generate-btn" class="btn btn-primary">Generate Treemap</button>
                    <div class="wizard-section">
                        <label>Export:</label>
                        <div style="display: flex; gap: 5px; flex-wrap: wrap;">
                            <button class="btn-export" data-format="png">PNG</button>
                            <button class="btn-export" data-format="html">HTML</button>
                        </div>
                    </div>
                </div>
                <div class="viz-canvas-wrapper">
                    <canvas id="treemap-canvas" style="display: block;"></canvas>
                    <div id="treemap-tooltip" class="viz-tooltip"></div>
                </div>
            </div>
        </div>
    </div>

    <!-- Scatter Plot Visualization Modal -->
    <div id="scatter-modal" class="viz-modal">
        <div class="viz-modal-content">
            <div class="viz-modal-header">
                <h2>Scatter Plot Visualization</h2>
                <button id="close-scatter-btn" class="btn">Close</button>
            </div>
            <div style="display: flex; flex: 1; min-height: 0; overflow: hidden;">
                <div class="viz-wizard-panel">
                    <div class="wizard-section">
                        <label for="scatter-x-metric">X-Axis:</label>
                        <select id="scatter-x-metric">
                            <option value="coupling" selected>Coupling (Ca+Ce)</option>
                            <option value="instability">Instability</option>
                            <option value="ca">Afferent Coupling</option>
                            <option value="ce">Efferent Coupling</option>
                        </select>
                    </div>
                    <div class="wizard-section">
                        <label for="scatter-y-metric">Y-Axis:</label>
                        <select id="scatter-y-metric">
                            <option value="instructions" selected>Instructions</option>
                            <option value="classes">Class Count</option>
                            <option value="wmc">Avg WMC</option>
                        </select>
                    </div>
                    <div class="wizard-section">
                        <label for="scatter-size-metric">Bubble Size:</label>
                        <select id="scatter-size-metric">
                            <option value="maxCC" selected>Max Method CC</option>
                            <option value="lcom4">Avg LCOM4</option>
                        </select>
                    </div>
                    <div class="wizard-section">
                        <label>
                            <input type="checkbox" id="scatter-show-trend">
                            Show trend line
                        </label>
                    </div>
                    <div class="wizard-section">
                        <label>
                            <input type="checkbox" id="scatter-use-filter" checked>
                            Use current package filter
                        </label>
                    </div>
                    <button id="scatter-generate-btn" class="btn btn-primary">Generate Scatter Plot</button>
                    <div class="wizard-section">
                        <label>Export:</label>
                        <div style="display: flex; gap: 5px; flex-wrap: wrap;">
                            <button class="btn-export" data-format="png">PNG</button>
                            <button class="btn-export" data-format="html">HTML</button>
                        </div>
                    </div>
                </div>
                <div class="viz-canvas-wrapper">
                    <canvas id="scatter-canvas" style="display: block;"></canvas>
                    <div id="scatter-tooltip" class="viz-tooltip"></div>
                </div>
            </div>
        </div>
    </div>

    <script>
        // Typed error class for fetch/parse failures
        class FetchError extends Error {
            constructor(file, type, message) {
                super(message);
                this.file = file;
                this.type = type; // '404', 'timeout', 'network', 'parse'
            }
        }

        // Feature detection for native browser decompression
        const supportsDecompressionStream = typeof DecompressionStream !== 'undefined';

        // Fetch JSON with timeout and error classification
        async function fetchJSON(url, timeout = 10000) {
            const controller = new AbortController();
            const timeoutId = setTimeout(() => controller.abort(), timeout);

            try {
                const response = await fetch(url, { signal: controller.signal });
                clearTimeout(timeoutId);

                if (!response.ok) {
                    if (response.status === 404) {
                        throw new FetchError(url, '404', 'File not found: ' + url);
                    }
                    throw new FetchError(url, 'network', 'HTTP ' + response.status + ': ' + url);
                }

                try {
                    return await response.json();
                } catch (e) {
                    throw new FetchError(url, 'parse', 'Invalid JSON in ' + url + ': ' + e.message);
                }
            } catch (error) {
                clearTimeout(timeoutId);
                if (error.name === 'AbortError') {
                    throw new FetchError(url, 'timeout', 'Timeout loading ' + url);
                }
                if (error instanceof FetchError) {
                    throw error;
                }
                throw new FetchError(url, 'network', 'Network error loading ' + url + ': ' + error.message);
            }
        }

        /**
         * Fetch a gzip-compressed JSON file and decompress using native browser API.
         * @param {string} url - URL to the .json.gz file
         * @returns {Promise<Object>} Parsed JSON object
         */
        async function fetchCompressedJSON(url, timeout = 10000) {
            const controller = new AbortController();
            const timeoutId = setTimeout(() => controller.abort(), timeout);

            try {
                const response = await fetch(url, { signal: controller.signal });
                clearTimeout(timeoutId);

                if (!response.ok) {
                    if (response.status === 404) {
                        throw new FetchError(url, '404', 'File not found: ' + url);
                    }
                    throw new FetchError(url, 'network', 'HTTP ' + response.status + ': ' + url);
                }

                // Decompress using native DecompressionStream
                const ds = new DecompressionStream('gzip');
                const decompressedStream = response.body.pipeThrough(ds);
                const decompressedResponse = new Response(decompressedStream);

                try {
                    // CRITICAL: Use .text() then JSON.parse() instead of .json() directly
                    // Response.json() can fail on large files (>10MB) with incomplete stream errors
                    // like "unexpected character at line 1 column 11704507"
                    // .text() ensures the entire decompressed stream is consumed before parsing
                    const text = await decompressedResponse.text();
                    return JSON.parse(text);
                } catch (e) {
                    throw new FetchError(url, 'parse', 'Invalid JSON in ' + url + ': ' + e.message);
                }
            } catch (error) {
                clearTimeout(timeoutId);
                if (error.name === 'AbortError') {
                    throw new FetchError(url, 'timeout', 'Timeout loading ' + url);
                }
                if (error instanceof FetchError) {
                    throw error;
                }
                throw new FetchError(url, 'network', 'Network error loading ' + url + ': ' + error.message);
            }
        }

        /**
         * Fetch JSON data file, trying compressed version first.
         * @param {string} baseName - Base filename without extension (e.g., "cycles", "graph")
         * @returns {Promise<Object>} Parsed JSON data
         */
        async function fetchDataFile(baseName) {
            const gzUrl = 'data/' + baseName + '.json.gz';
            const jsonUrl = 'data/' + baseName + '.json';

            // If browser supports DecompressionStream, try .gz first
            if (supportsDecompressionStream) {
                try {
                    return await fetchCompressedJSON(gzUrl);
                } catch (error) {
                    // If .gz not found, fall back to .json
                    if (error.type === '404') {
                        console.log(baseName + '.json.gz not found, trying ' + baseName + '.json');
                        return await fetchJSON(jsonUrl);
                    }
                    throw error;
                }
            }

            // No DecompressionStream support - try .json only
            return await fetchJSON(jsonUrl);
        }

        // Show section-level error
        function showSectionError(sectionId, fileName, errorType, errorMessage) {
            const section = document.getElementById(sectionId);
            if (!section) return;

            // Hide skeleton
            section.querySelectorAll('.skeleton').forEach(el => el.style.display = 'none');

            // Show error message
            let helpText = '';
            if (errorType === '404') {
                helpText = 'The data file <code>' + fileName + '</code> was not found. Ensure the report was generated completely.';
            } else if (errorType === 'timeout') {
                helpText = 'Loading <code>' + fileName + '</code> took too long. Try refreshing or check your network connection.';
            } else if (errorType === 'parse') {
                helpText = 'The file <code>' + fileName + '</code> contains invalid JSON. The report may be corrupted.';
            } else {
                helpText = 'Failed to load <code>' + fileName + '</code>. Check browser console for details.';
            }

            section.innerHTML = '<div class="section-error"><h4>Failed to load this section</h4><p>' + helpText + '</p><p><small>' + errorMessage + '</small></p></div>';
        }

        // Fetch API data loading for multi-file report
        (async function initializeReport() {
            // Detect file:// protocol
            if (window.location.protocol === 'file:') {
                document.getElementById('file-protocol-warning').style.display = 'block';
                console.error('CORS restriction: Cannot load JSON files from file:// protocol. Please serve via HTTP.');
                return;
            }

            try {
                console.time('TOTAL: Load all data files');
                console.time('1. Fetch data files');
                // Load all data files in parallel with timeout
                const [cyclesData, graphData, packagesData, classesData] = await Promise.all([
                    fetchDataFile('cycles'),
                    fetchDataFile('graph'),
                    fetchDataFile('packages'),
                    fetchDataFile('classes')
                ]);
                console.timeEnd('1. Fetch data files');

                const unifiedGraphData = graphData;

                console.time('2. Build package structure');
                // DSM data will be loaded on-demand when user opens DSM modal
                let dsmAnalysis = null;

                // Helper to reconstruct package structure
                function buildPackagesFromData(pkgDtos, classDtos) {
                    return pkgDtos.map(pkg => {
                        const pkgClasses = classDtos.filter(cls => cls.name.startsWith(pkg.name + '.'));
                        return {
                            name: pkg.name,
                            classes: pkgClasses.map(cls => ({
                                name: cls.name,
                                outgoingDependencies: [],
                                methods: { length: cls.methodCount || 0 },
                                internalCoupling: cls.internalCoupling || 0
                            }))
                        };
                    });
                }

                window.analysisResult = {
                    packages: buildPackagesFromData(packagesData.packages, classesData),
                    cycles: cyclesData.packageCycles
                };
                console.timeEnd('2. Build package structure');

                console.time('3. Pre-compute cycle edges');
                // Pre-compute cycle edges for O(1) lookup (fixes O(n^2) timeout on large reports)
                function precomputeCycleEdges(cyclesData) {
                    const packageCycleEdges = new Set();
                    const classCycleEdges = new Set();

                    // Process package cycles
                    if (cyclesData.packageCycles) {
                        cyclesData.packageCycles.forEach(cycle => {
                            for (let i = 0; i < cycle.length; i++) {
                                const from = cycle[i];
                                const to = cycle[(i + 1) % cycle.length];
                                packageCycleEdges.add(from + '->' + to);
                            }
                        });
                    }

                    // Process class cycles
                    if (cyclesData.classCycles) {
                        cyclesData.classCycles.forEach(cycle => {
                            for (let i = 0; i < cycle.length; i++) {
                                const from = cycle[i];
                                const to = cycle[(i + 1) % cycle.length];
                                classCycleEdges.add(from + '->' + to);
                            }
                        });
                    }

                    console.log('Pre-computed cycle edges: packages=' + packageCycleEdges.size + ', classes=' + classCycleEdges.size);
                    return { packageCycleEdges, classCycleEdges };
                }

                // Pre-compute cycle edges after loading data
                const cycleEdgeSets = precomputeCycleEdges(cyclesData);
                console.timeEnd('3. Pre-compute cycle edges');

                console.time('4. Graph initialization (skipped)');
                // === RENDERING LOGIC FROM HtmlReportGenerator ===

                    // Cytoscape instance and API
                    let cy = null;
                    let api = null;

                    // Convert graph data to Cytoscape format
                    function buildCytoscapeElements(cycleEdgeSets) {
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
                            // Determine if this is a package-level or class-level edge
                            const fromNode = unifiedGraphData.nodes.find(n => n.id === edge.from);
                            const toNode = unifiedGraphData.nodes.find(n => n.id === edge.to);
                            const isPackageEdge = fromNode && toNode && fromNode.level === 0 && toNode.level === 0;

                            // O(1) cycle edge lookup using pre-computed Sets
                            const edgeKey = edge.from + '->' + edge.to;
                            const isCycle = isPackageEdge
                                ? cycleEdgeSets.packageCycleEdges.has(edgeKey)
                                : cycleEdgeSets.classCycleEdges.has(edgeKey);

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
                        originalElements = buildCytoscapeElements(cycleEdgeSets);

                        // Auto-detect optimal layout based on graph size
                        // Count nodes (elements with group='nodes', not group='edges')
                        const nodeCount = originalElements.filter(el => el.group === 'nodes').length;
                        const isLargeGraph = nodeCount > 1000;
                        // Use 'fcose' as default - better for hierarchical graphs with compound nodes
                        const defaultAlgorithm = 'fcose';

                        console.log('Graph size detection:', nodeCount, 'nodes, isLargeGraph:', isLargeGraph, 'algorithm:', defaultAlgorithm);

                        // Update algorithm dropdown to show selected algorithm
                        const algorithmSelect = document.getElementById('layout-algorithm');
                        if (algorithmSelect) {
                            algorithmSelect.value = defaultAlgorithm;
                        }

                        // Show graph metadata message if graph was limited
                        if (unifiedGraphData.metadata && unifiedGraphData.metadata.isLimited) {
                            const container = document.getElementById('graph-container');
                            if (container) {
                                const message = document.createElement('div');
                                message.style.cssText = 'background: #fff3cd; color: #856404; padding: 12px 16px; margin-bottom: 12px; border-left: 4px solid #ffc107; font-size: 14px; border-radius: 4px;';
                                message.innerHTML = '<strong>Graph Limited:</strong> ' + unifiedGraphData.metadata.limitReason;
                                container.insertBefore(message, container.firstChild);
                            }
                        }

                        // Show notification for large graphs
                        if (isLargeGraph) {
                            const notification = document.createElement('div');
                            notification.style.cssText = 'position: fixed; top: 80px; right: 20px; background: #2196f3; color: white; padding: 15px 20px; border-radius: 4px; box-shadow: 0 2px 8px rgba(0,0,0,0.2); z-index: 1000; font-size: 14px; max-width: 400px;';
                            notification.innerHTML = '<strong>Large graph detected</strong><br>' + nodeCount.toLocaleString() + ' nodes — using fCoSE layout for performance';
                            document.body.appendChild(notification);

                            // Auto-hide notification after 5 seconds
                            setTimeout(() => {
                                notification.style.transition = 'opacity 0.5s';
                                notification.style.opacity = '0';
                                setTimeout(() => notification.remove(), 500);
                            }, 5000);
                        }

                        // Build layout config based on detected algorithm
                        let initialLayout = {
                            name: 'fcose',
                            animate: false,
                            fit: true,
                            padding: 30,
                            nodeRepulsion: 8000,
                            idealEdgeLength: 100,
                            edgeElasticity: 100,
                            nestingFactor: 1.2,
                            gravity: 1,
                            numIter: 1000,
                            initialTemp: 200,
                            coolingFactor: 0.95,
                            minTemp: 1.0
                        };

                        // Initialize Cytoscape with auto-detected layout
                        cy = cytoscape({
                            container: container,
                            elements: originalElements,

                            // WebGL renderer for better performance (EXPERIMENTAL)
                            renderer: {
                                name: 'canvas', // Will try to use WebGL if available, falls back to canvas
                                options: {
                                    webgl: true // Enable WebGL rendering
                                }
                            },

                            // Viewport optimizations for smooth pan/zoom (VIEW-07 requirement)
                            hideEdgesOnViewport: true,    // Hide edges during pan/zoom for performance
                            textureOnViewport: true,      // Cache viewport as texture during interaction
                            pixelRatio: 1,                // Use 1:1 pixel ratio (faster rendering)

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
                                        'min-zoomed-font-size': 12,  // Hide package labels when effective size < 12px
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
                                        'min-zoomed-font-size': 6,   // Hide class labels when effective size < 6px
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

                        // Log viewport optimizations configuration
                        console.log('Viewport optimizations enabled:', {
                            hideEdgesOnViewport: true,
                            textureOnViewport: true,
                            pixelRatio: 1,
                            minZoomedFontSize: { package: 12, class: 6 }
                        });

                        // Wait for layout to complete before any custom viewport logic (VIEW-07)
                        cy.one('layoutstop', function(event) {
                            console.log('Layout complete, viewport optimizations active');

                            // Fit the graph to viewport after layout is stable
                            cy.fit(50);  // 50px padding

                            // Built-in optimizations (hideEdgesOnViewport, textureOnViewport, min-zoomed-font-size)
                            // are already applied via config and don't need additional setup after layoutstop
                        });

                        // Debug: Log zoom level changes (can be removed in production)
                        cy.on('zoom', function() {
                            const zoom = cy.zoom();
                            // Only log occasionally to avoid console spam
                            if (Math.random() < 0.1) {  // Log ~10% of zoom events
                                console.log('Zoom level:', zoom.toFixed(2));
                            }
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

                                    // Update loading status
                                    const loadingStatus = document.getElementById('loading-status');
                                    if (loadingStatus) {
                                        loadingStatus.textContent = 'Layout complete, viewport optimizations active';
                                    }

                                    // Show graph after layout is complete
                                    document.getElementById('dependency-graph').style.opacity = '1';

                                    // Hide loading spinner
                                    setTimeout(() => {
                                        const spinner = document.getElementById('graph-loading-spinner');
                                        if (spinner) {
                                            spinner.style.transition = 'opacity 0.3s ease';
                                            spinner.style.opacity = '0';
                                            setTimeout(() => spinner.remove(), 300);
                                        }
                                    }, 500);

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
                        // TEMPORARILY DISABLED FOR TESTING
                        setTimeout(() => {
                            // if (cy && document.getElementById('highlight-cycles').checked) {
                            //     cy.edges('[isCycle]').style({
                            //         'line-color': '#9b59b6',
                            //         'target-arrow-color': '#9b59b6',
                            //         'width': 5,
                            //         'z-index': 999
                            //     });
                            // }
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

                    // Metric formatting functions matching HtmlReportGenerator.kt
                    function formatRelationalCohesion(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = value.toFixed(2);
                        if (value < ${thresholds.js(
            "relationalCohesion",
            0,
            1
        )}) return { text: formatted, className: 'metric-low' };
                        if (value > ${thresholds.js(
            "relationalCohesion",
            1,
            1
        )}) return { text: formatted, className: 'metric-high' };
                        return { text: formatted, className: 'metric-medium' };
                    }

                    function formatCoupling(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        if (value <= ${thresholds.js(
            "totalCouplingPkg",
            1
        )}) return { text: value.toString(), className: 'metric-low' };
                        if (value >= ${thresholds.js(
            "totalCouplingPkg",
            0
        )}) return { text: value.toString(), className: 'metric-high' };
                        return { text: value.toString(), className: 'metric-medium' };
                    }

                    function formatMetric(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        return { text: value.toFixed(2), className: '' };
                    }

                    function formatInstability(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = value.toFixed(2);
                        // Note: Both high and low instability can be problematic depending on context
                        // For now, we'll just mark extremes
                        return { text: formatted, className: '' };
                    }

                    function formatDistance(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = value.toFixed(3);
                        if (value >= ${thresholds.js(
            "distance",
            0
        )}) return { text: formatted, className: 'metric-high' };
                        return { text: formatted, className: 'metric-low' };
                    }

                    function formatCyclomaticComplexity(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const rounded = Math.round(value * 10) / 10;
                        const formatted = rounded.toFixed(1);
                        if (rounded > ${thresholds.js(
            "cyclomaticComplexity",
            0
        )}) return { text: formatted, className: 'metric-high' }; // Red - refactor needed
                        if (rounded > ${thresholds.js(
            "cyclomaticComplexity",
            1
        )}) return { text: formatted, className: 'metric-medium' }; // Orange - moderate complexity
                        return { text: formatted, className: 'metric-low' }; // Green - simple
                    }

                    function formatComplexity(value) {
                        // Generic complexity formatter for WMC, avg complexity
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const rounded = Math.round(value * 10) / 10;
                        const formatted = rounded.toFixed(1);
                        if (rounded > ${thresholds.js(
            "weightedMethodsPerClass",
            0
        )}) return { text: formatted, className: 'metric-high' };
                        if (rounded > ${thresholds.js(
            "weightedMethodsPerClass",
            1
        )}) return { text: formatted, className: 'metric-medium' };
                        return { text: formatted, className: 'metric-low' };
                    }

                    function formatLCOM4(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const rounded = Math.round(value * 10) / 10;
                        const formatted = rounded.toFixed(1);
                        if (rounded > ${thresholds.js(
            "lcom4",
            0
        )}) return { text: formatted, className: 'metric-high' }; // Red - should be split
                        if (rounded > ${thresholds.js(
            "lcom4",
            1
        )}) return { text: formatted, className: 'metric-medium' }; // Orange - multiple responsibilities
                        return { text: formatted, className: 'metric-low' }; // Green - cohesive (LCOM4 = 1)
                    }

                    function formatParameterCount(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = Number.isInteger(value) ? value.toString() : value.toFixed(2);
                        if (value > ${thresholds.js(
            "maxMethodParameterCount",
            0
        )}) return { text: formatted, className: 'metric-high' };
                        if (value > ${thresholds.js(
            "maxMethodParameterCount",
            1
        )}) return { text: formatted, className: 'metric-medium' };
                        return { text: formatted, className: 'metric-low' };
                    }

                    function formatRFC(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = Math.floor(value).toString();
                        if (value > ${thresholds.js(
            "responseForClass",
            0
        )}) return { text: formatted, className: 'metric-high' };
                        if (value > ${thresholds.js(
            "responseForClass",
            1
        )}) return { text: formatted, className: 'metric-medium' };
                        return { text: formatted, className: 'metric-low' };
                    }

                    function formatCBO(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = Math.floor(value).toString();
                        if (value > ${thresholds.js(
            "couplingBetweenObjects",
            0
        )}) return { text: formatted, className: 'metric-high' };
                        if (value > ${thresholds.js(
            "couplingBetweenObjects",
            1
        )}) return { text: formatted, className: 'metric-medium' };
                        return { text: formatted, className: 'metric-low' };
                    }

                    function formatTCC(value) {
                        if (value === null || value === undefined || isNaN(value)) {
                            return { text: 'N/A', className: 'metric-na' };
                        }
                        const formatted = value.toFixed(3);
                        // Inverted: high TCC is good (green), low TCC is bad (red)
                        if (value >= ${thresholds.js(
            "tightClassCohesion",
            1
        )}) return { text: formatted, className: 'metric-low' };
                        if (value >= ${thresholds.js(
            "tightClassCohesion",
            0
        )}) return { text: formatted, className: 'metric-medium' };
                        return { text: formatted, className: 'metric-high' };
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
                        return str.replace(/[.*+?^{}()|[\]\\]/g, '\\&');
                    }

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
                        openBtn.addEventListener('click', async function() {
                            // Load DSM data on first click if not already loaded
                            if (!dsmAnalysis) {
                                try {
                                    openBtn.disabled = true;
                                    openBtn.textContent = 'Loading DSM...';
                                    dsmAnalysis = await fetchDataFile('dsm');
                                    openBtn.textContent = 'Open DSM';
                                    openBtn.disabled = false;
                                } catch (error) {
                                    console.error('Failed to load DSM data:', error);
                                    openBtn.textContent = 'Open DSM (Load Failed)';
                                    openBtn.disabled = false;
                                    alert('Failed to load DSM data. Please check the console for details.');
                                    return;
                                }
                            }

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
                                this.ctx.font = `bold {fontSize}px Arial`;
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
                                this.ctx.font = `{fontSize}px Arial`;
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
                                this.ctx.font = `{fontSize}px Arial`;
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
                                this.ctx.font = `{classFontSize}px Arial`;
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
                                this.ctx.font = `{classFontSize}px Arial`;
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
                            return `{fromElement.label}: {cell.value} internal coupling`;
                        } else if (cell.value > 0) {
                            const direction = cell.type === 'FORWARD' ? '→' : (cell.type === 'CYCLE' ? '⟲' : '←');
                            let tooltip = `{fromElement.label} {direction} {toElement.label}: {cell.value} dependencies`;

                            // Add class-level details if available
                            if (cell.classDependencies && cell.classDependencies.length > 0) {
                                tooltip += '\n';
                                cell.classDependencies.forEach(dep => {
                                    const fromShort = dep.from.split('.').pop();
                                    const toShort = dep.to.split('.').pop();
                                    const countStr = dep.count > 1 ? ` ({dep.count})` : '';
                                    tooltip += `\n• {fromShort} → {toShort}{countStr}`;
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
                                    cell.classList.add(`dsm-{type}`);
                                } else if (mode === 'strength') {
                                    if (type === 'self') {
                                        cell.classList.add('dsm-self');
                                    } else if (value === 0) {
                                        cell.classList.add('dsm-strength-0');
                                    } else {
                                        const intensity = Math.min(9, Math.ceil((value / maxDeps) * 9));
                                        cell.classList.add(`dsm-strength-{intensity}`);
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
                        lines.push(`# Generated: {new Date().toISOString()}`);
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
                        html += `<span class="dsm-analysis-metric-value {qualityClass}">{qualityPercent}%</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Feedback Dependencies:</span>';
                        html += `<span class="dsm-analysis-metric-value">{result.feedbackDependencies.length}</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Tangles Detected:</span>';
                        html += `<span class="dsm-analysis-metric-value">{result.tangles.length}</span>`;
                        html += '</div>';
                        html += '</div>';

                        // Layers column
                        if (result.layers.length > 0) {
                            html += '<div class="dsm-analysis-section">';
                            html += '<h3>Layers (Foundation → Top)</h3>';
                            result.layers.forEach((layer, idx) => {
                                html += `<h4>Layer {idx}</h4>`;
                                html += '<ul style="list-style: none; padding-left: 0.5rem;">';
                                layer.packages.forEach(pkg => {
                                    const shortName = pkg.split('.').slice(-2).join('.');
                                    html += `<li style="margin-bottom: 0.25rem; font-size: 0.85rem; overflow-wrap: break-word;">• {shortName}</li>`;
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
                                html += `{shortNames.join(' ↔ ')} `;
                                html += `<span class="tangle-detail">({tangle.internalDependencies} deps)</span></li>`;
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
                        html += `<span class="dsm-analysis-metric-value {modularityClass}">{modularityPercent}%</span>`;
                        html += '</div>';
                        html += '<div class="dsm-analysis-metric">';
                        html += '<span class="dsm-analysis-metric-label">Clusters:</span>';
                        html += `<span class="dsm-analysis-metric-value">{result.clusters.length}</span>`;
                        html += '</div>';
                        html += '</div>';

                        // Modules column
                        if (result.clusters.length > 0) {
                            html += '<div class="dsm-analysis-section">';
                            html += '<h3>Identified Modules</h3>';
                            result.clusters.forEach(cluster => {
                                const shortName = cluster.name.split('.').slice(-2).join('.');
                                html += `<h4>{shortName}</h4>`;
                                html += '<ul style="list-style: none; padding-left: 0.5rem;">';
                                cluster.packages.forEach(pkg => {
                                    const pkgShortName = pkg.split('.').slice(-2).join('.');
                                    html += `<li style="margin-bottom: 0.25rem; font-size: 0.85rem; overflow-wrap: break-word;">• {pkgShortName}</li>`;
                                });
                                html += '</ul>';
                            });
                            html += '</div>';
                        }

                        panel.innerHTML = html;
                    }

                // === RENDER SUMMARY AND TABLES ===

                // Render summary statistics
                const packageCountEl = document.getElementById('package-count');
                const classCountEl = document.getElementById('class-count');
                const cycleCountEl = document.getElementById('cycle-count');

                if (packageCountEl) {
                    packageCountEl.textContent = packagesData.summary.packageCount;
                    packageCountEl.classList.remove('skeleton', 'skeleton-table-header');
                }
                if (classCountEl) {
                    classCountEl.textContent = packagesData.summary.classCount;
                    classCountEl.classList.remove('skeleton', 'skeleton-table-header');
                }
                if (cycleCountEl) {
                    cycleCountEl.textContent = packagesData.summary.cycleCount;
                    cycleCountEl.classList.remove('skeleton', 'skeleton-table-header');
                }

                // Show cycle warnings section if cycles exist
                if (cyclesData.packageCycles.length > 0) {
                    const cycleWarningsSection = document.getElementById('cycle-warnings-section');
                    const cyclesList = document.getElementById('cycles-list');
                    const cycleCountDisplay = document.getElementById('cycle-count-display');

                    if (cycleWarningsSection && cyclesList) {
                        // Build cycle list HTML
                        const cycleItems = cyclesData.packageCycles.map((cycle, index) => {
                            const cyclePath = cycle.join(' → ') + ' → ' + cycle[0];
                            return '<div class="cycle-item" data-cycle-index="' + index + '">' +
                                '<div class="cycle-path"><code>' + cyclePath + '</code></div>' +
                                '</div>';
                        }).join('');

                        cyclesList.innerHTML = cycleItems;

                        if (cycleCountDisplay) {
                            cycleCountDisplay.textContent = 'Showing ' + cyclesData.packageCycles.length + ' of ' + cyclesData.packageCycles.length;
                        }

                        // Show the section
                        cycleWarningsSection.style.display = 'block';
                    }
                }

                console.timeEnd('4. Graph initialization (skipped)');
                console.time('5. Pre-compute cycle tooltips');
                // NOTE: Cycle counts are now pre-computed on backend in DTOs
                // Build limited cycle tooltip maps (max 5 cycles shown to avoid huge tooltips)
                const MAX_TOOLTIP_CYCLES = 5;
                const packageCycleTooltips = new Map(); // packageName -> tooltip string
                const classCycleTooltips = new Map();   // className -> tooltip string

                cyclesData.packageCycles.forEach(cycle => {
                    const cyclePath = cycle.join(' → ');
                    cycle.forEach(pkgName => {
                        if (!packageCycleTooltips.has(pkgName)) {
                            packageCycleTooltips.set(pkgName, []);
                        }
                        const tooltips = packageCycleTooltips.get(pkgName);
                        if (tooltips.length < MAX_TOOLTIP_CYCLES) {
                            tooltips.push(cyclePath);
                        }
                    });
                });

                cyclesData.classCycles.forEach(cycle => {
                    const cyclePath = cycle.join(' → ');
                    cycle.forEach(className => {
                        if (!classCycleTooltips.has(className)) {
                            classCycleTooltips.set(className, []);
                        }
                        const tooltips = classCycleTooltips.get(className);
                        if (tooltips.length < MAX_TOOLTIP_CYCLES) {
                            tooltips.push(cyclePath);
                        }
                    });
                });

                console.log('Pre-computed tooltips for', packageCycleTooltips.size, 'packages and', classCycleTooltips.size, 'classes in cycles');
                console.timeEnd('5. Pre-compute cycle tooltips');

                console.time('6. Render package table');
                // Render package metrics table
                const packageTbody = document.getElementById('package-metrics-tbody');
                if (packageTbody) {
                    // Get abstractness and distance from DSM data
                    const dsmMetricsMap = new Map();
                    if (packagesData.dsm && packagesData.dsm.alphabetical) {
                        packagesData.dsm.alphabetical.elements.forEach(elem => {
                            if (elem.metrics) {
                                dsmMetricsMap.set(elem.id, elem.metrics);
                            }
                        });
                    }

                    // Render all packages
                    const packagesToRender = packagesData.packages;
                    console.log('Rendering', packagesToRender.length, 'packages');

                    const packageRows = packagesToRender.map(pkg => {
                        // Use pre-computed cycle count from DTO
                        const cycleCount = pkg.cycleCount;
                        let cycleTooltip = 'No cycles';
                        if (cycleCount > 0) {
                            const tooltips = packageCycleTooltips.get(pkg.name) || [];
                            cycleTooltip = tooltips.join('; ');
                            if (cycleCount > tooltips.length) {
                                cycleTooltip += '; ... and ' + (cycleCount - tooltips.length) + ' more cycles';
                            }
                        }

                        const dsmMetrics = dsmMetricsMap.get(pkg.name);
                        const abstractnessValue = dsmMetrics && dsmMetrics.abstractness !== undefined
                            ? dsmMetrics.abstractness
                            : null;
                        const distanceValue = dsmMetrics && dsmMetrics.distance !== undefined
                            ? dsmMetrics.distance
                            : null;

                        // Count non-private classes (estimate from total classes)
                        const nonPrivateClasses = pkg.classCount; // Simplified: assume all non-private

                        const coupling = pkg.afferentCoupling + pkg.efferentCoupling;

                        // Format metrics with color coding
                        const cohesion = formatRelationalCohesion(pkg.relationalCohesion);
                        const couplingFormatted = formatCoupling(coupling);
                        const instability = formatMetric(pkg.instability);
                        const abstractness = formatMetric(abstractnessValue);
                        const distance = formatDistance(distanceValue);
                        const avgWMC = formatComplexity(pkg.averageClassWMC);
                        const maxWMC = formatComplexity(pkg.maxClassWMC);
                        const avgLCOM4 = formatLCOM4(pkg.averageClassLCOM4);
                        const maxMethodCC = formatCyclomaticComplexity(pkg.maxMethodComplexity);
                        const totalInst = pkg.totalInstructionCount;
                        const avgInst = Math.round(pkg.averageInstructionCount);
                        const maxInst = pkg.maxInstructionCount;

                        return '<tr class="package-row clickable" data-package="' + pkg.name + '">' +
                            '<td>' + pkg.name + '</td>' +
                            '<td>' + pkg.classCount + '</td>' +
                            '<td>' + nonPrivateClasses + '</td>' +
                            '<td>' + pkg.internalDependencies + '</td>' +
                            '<td><span class="' + cohesion.className + '">' + cohesion.text + '</span></td>' +
                            '<td><span class="' + avgWMC.className + '">' + avgWMC.text + '</span></td>' +
                            '<td><span class="' + maxWMC.className + '">' + maxWMC.text + '</span></td>' +
                            '<td><span class="' + avgLCOM4.className + '">' + avgLCOM4.text + '</span></td>' +
                            '<td><span class="' + maxMethodCC.className + '">' + maxMethodCC.text + '</span></td>' +
                            '<td>' + totalInst + '</td>' +
                            '<td>' + avgInst + '</td>' +
                            '<td>' + maxInst + '</td>' +
                            '<td>' + pkg.afferentCoupling + '</td>' +
                            '<td>' + pkg.efferentCoupling + '</td>' +
                            '<td><span class="' + couplingFormatted.className + '">' + couplingFormatted.text + '</span></td>' +
                            '<td><span class="' + instability.className + '">' + instability.text + '</span></td>' +
                            '<td><span class="' + abstractness.className + '">' + abstractness.text + '</span></td>' +
                            '<td><span class="' + distance.className + '">' + distance.text + '</span></td>' +
                            '<td title="' + cycleTooltip + '">' +
                                (cycleCount > 0 ? '<span class="cycle-count">' + cycleCount + '</span>' : cycleCount) +
                            '</td>' +
                        '</tr>';
                    }).join('');

                    packageTbody.innerHTML = packageRows;
                }
                console.timeEnd('6. Render package table');

                console.time('7. Render class table');
                // Render class metrics table
                const classTbody = document.getElementById('class-metrics-tbody');
                if (classTbody) {
                    // Render all classes
                    const classesToRender = classesData;
                    console.log('Rendering', classesToRender.length, 'classes');

                    const classRows = classesToRender.map(cls => {
                        // Use pre-computed cycle count from DTO
                        const cycleCount = cls.cycleCount;
                        let cycleTooltip = 'No cycles';
                        if (cycleCount > 0) {
                            const tooltips = classCycleTooltips.get(cls.name) || [];
                            cycleTooltip = tooltips.join('; ');
                            if (cycleCount > tooltips.length) {
                                cycleTooltip += '; ... and ' + (cycleCount - tooltips.length) + ' more cycles';
                            }
                        }

                        // Count non-private methods (estimate from total methods)
                        const nonPrivateMethods = cls.publicMethodCount;

                        // Internal coupling from DTO
                        const internalCoupling = cls.internalCoupling;

                        const coupling = cls.afferentCoupling + cls.efferentCoupling;
                        const couplingFormatted = formatCoupling(coupling);
                        const wmc = formatComplexity(cls.weightedMethodsPerClass);
                        const avgCC = formatComplexity(cls.averageMethodComplexity);
                        const maxCC = formatCyclomaticComplexity(cls.maxMethodComplexity);
                        const lcom4 = formatLCOM4(cls.lackOfCohesionOfMethods4);
                        const avgParams = formatParameterCount(cls.averageMethodParameterCount);
                        const maxParams = formatParameterCount(cls.maxMethodParameterCount);
                        const rfc = formatRFC(cls.responseForClass);
                        const cbo = formatCBO(cls.couplingBetweenObjects);
                        const tcc = formatTCC(cls.tightClassCohesion);

                        const pkgName = cls.name.substring(0, cls.name.lastIndexOf('.'));

                        // How a framework creates the class (services, spi-factory, bean, annotation:<Name>)
                        const framework = cls.frameworkInstantiated || [];
                        const nameTitle = framework.length > 0
                            ? ' title="Framework instantiated: ' + framework.join('; ') + '"'
                            : '';

                        return '<tr data-package="' + pkgName + '">' +
                            '<td' + nameTitle + '>' + cls.name + '</td>' +
                            '<td>' + cls.methodCount + '</td>' +
                            '<td>' + nonPrivateMethods + '</td>' +
                            '<td>' + internalCoupling + '</td>' +
                            '<td><span class="' + wmc.className + '">' + wmc.text + '</span></td>' +
                            '<td><span class="' + avgCC.className + '">' + avgCC.text + '</span></td>' +
                            '<td><span class="' + maxCC.className + '">' + maxCC.text + '</span></td>' +
                            '<td><span class="' + lcom4.className + '">' + lcom4.text + '</span></td>' +
                            '<td><span class="' + avgParams.className + '">' + avgParams.text + '</span></td>' +
                            '<td><span class="' + maxParams.className + '">' + maxParams.text + '</span></td>' +
                            '<td>' + cls.totalInstructionCount + '</td>' +
                            '<td><span class="' + rfc.className + '">' + rfc.text + '</span></td>' +
                            '<td><span class="' + cbo.className + '">' + cbo.text + '</span></td>' +
                            '<td><span class="' + tcc.className + '">' + tcc.text + '</span></td>' +
                            '<td>' + cls.afferentCoupling + '</td>' +
                            '<td>' + cls.efferentCoupling + '</td>' +
                            '<td><span class="' + couplingFormatted.className + '">' + couplingFormatted.text + '</span></td>' +
                            '<td title="' + cycleTooltip + '">' +
                                (cycleCount > 0 ? '<span class="cycle-count">' + cycleCount + '</span>' : cycleCount) +
                            '</td>' +
                            '<td>' + cls.kind + '</td>' +
                        '</tr>';
                    }).join('');

                    classTbody.innerHTML = classRows;
                }
                console.timeEnd('7. Render class table');

                console.time('8. Initialize table features (pagination, sorting, filtering)');
                // Initialize table features AFTER tables are populated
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

                // Make package rows clickable to filter class table
                document.querySelectorAll('.package-row').forEach(row => {
                    row.addEventListener('click', function() {
                        const packageName = this.getAttribute('data-package');
                        const filterInput = document.getElementById('class-table-filter');
                        if (filterInput) {
                            // Set filter to package name (will show only classes from this package)
                            // Use regex to match package prefix exactly
                            filterInput.value = '^' + packageName.replace(/\./g, '\\.') + '\\.';
                            filterInput.dispatchEvent(new Event('input'));
                        }
                    });
                });

                // ========== Visualization Utility Functions ==========

                function getPackageMetric(pkg, metricName) {
                    const metricMap = {
                        'instructions': pkg.totalInstructionCount || 0,
                        'classes': pkg.classCount || 0,
                        'coupling': (pkg.afferentCoupling || 0) + (pkg.efferentCoupling || 0),
                        'ca': pkg.afferentCoupling || 0,
                        'ce': pkg.efferentCoupling || 0,
                        'instability': pkg.instability || 0,
                        'wmc': pkg.averageClassWMC || 0,
                        'maxCC': pkg.maxMethodComplexity || 0,
                        'lcom4': pkg.averageClassLCOM4 || 0
                    };
                    return metricMap[metricName] || 0;
                }

                function getVisiblePackages() {
                    const table = document.getElementById('package-metrics-table');
                    const visibleRows = Array.from(table.querySelectorAll('tbody tr:not(.page-hidden):not(.hidden)'));
                    const packageNames = visibleRows.map(row => row.cells[0].textContent.trim());
                    return window.analysisResult.packages.filter(pkg => packageNames.includes(pkg.packageName || pkg.name));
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
                            name: pkg.packageName || pkg.name,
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
                            const shortName = (point.pkg.packageName || point.pkg.name).split('.').pop();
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
                            tooltip.innerHTML = '<strong>' + cell.name + '</strong><br>' +
                                document.getElementById('treemap-size-metric').selectedOptions[0].text + ': ' + Math.round(cell.value) + '<br>' +
                                document.getElementById('treemap-color-metric').selectedOptions[0].text + ': ' + cell.colorValue.toFixed(2);
                            tooltip.style.left = e.clientX + 15 + 'px';
                            tooltip.style.top = e.clientY + 15 + 'px';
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
                            tooltip.innerHTML = '<strong>' + (point.pkg.packageName || point.pkg.name) + '</strong><br>' +
                                document.getElementById('scatter-x-metric').selectedOptions[0].text + ': ' + point.x.toFixed(2) + '<br>' +
                                document.getElementById('scatter-y-metric').selectedOptions[0].text + ': ' + Math.round(point.y) + '<br>' +
                                document.getElementById('scatter-size-metric').selectedOptions[0].text + ': ' + point.size.toFixed(2);
                            tooltip.style.left = e.clientX + 15 + 'px';
                            tooltip.style.top = e.clientY + 15 + 'px';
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
                    const exportBtns = document.querySelectorAll('#' + vizType + '-modal .btn-export');

                    exportBtns.forEach(btn => {
                        btn.addEventListener('click', function() {
                            const format = this.dataset.format;

                            if (format === 'png') {
                                canvas.toBlob(function(blob) {
                                    const url = URL.createObjectURL(blob);
                                    const a = document.createElement('a');
                                    a.href = url;
                                    a.download = vizType + '-visualization.png';
                                    a.click();
                                    URL.revokeObjectURL(url);
                                });
                            } else if (format === 'html') {
                                const dataUrl = canvas.toDataURL();
                                const html = '<!DOCTYPE html>\n<html>\n<head>\n' +
                                    '<title>' + vizType.charAt(0).toUpperCase() + vizType.slice(1) + ' Visualization</title>\n' +
                                    '<style>body { margin: 0; display: flex; justify-content: center; align-items: center; min-height: 100vh; background: #f5f5f5; }</style>\n' +
                                    '</head>\n<body>\n' +
                                    '<img src="' + dataUrl + '" alt="' + vizType + ' visualization">\n' +
                                    '</body>\n</html>';
                                const blob = new Blob([html], {type: 'text/html'});
                                const url = URL.createObjectURL(blob);
                                const a = document.createElement('a');
                                a.href = url;
                                a.download = vizType + '-' + Date.now() + '.html';
                                a.click();
                                URL.revokeObjectURL(url);
                            }
                        });
                    });
                }

                // DSM Modal Initialization
                initializeDsmModal();

                // Visualization Wizards Initialization
                initializeTreemapWizard();
                initializeScatterWizard();

                console.timeEnd('8. Initialize table features (pagination, sorting, filtering)');

                console.timeEnd('TOTAL: Load all data files');
                console.log('=== PERFORMANCE SUMMARY ===');
                console.log('Report fully initialized and ready');

            } catch (error) {
                console.error('Failed to load report data:', error);
                const errorContainer = document.getElementById('error-container');

                // Provide specific error message based on error type
                let errorDetails = '';
                if (error instanceof FetchError) {
                    if (error.type === '404') {
                        errorDetails = '<p>One or more data files are missing from the <code>data/</code> directory.</p>';
                        errorDetails += '<p>Expected files: <code>cycles.json[.gz]</code>, <code>graph.json[.gz]</code>, <code>packages.json[.gz]</code>, <code>classes.json[.gz]</code>, <code>dsm.json[.gz]</code></p>';
                    } else if (error.type === 'timeout') {
                        errorDetails = '<p>Loading data files took too long. Try refreshing the page or check your network connection.</p>';
                    } else if (error.type === 'parse') {
                        errorDetails = '<p>One or more data files contain invalid JSON. The report may be corrupted.</p>';
                        errorDetails += '<p>Try regenerating the report.</p>';
                    } else {
                        errorDetails = '<p>Network error loading data files. Check your network connection and ensure you are serving via HTTP.</p>';
                    }
                } else {
                    errorDetails = '<p>Ensure all data files are present in the data/ subdirectory and you are serving via HTTP.</p>';
                }

                errorContainer.innerHTML = `
                    <div class="error-box">
                        <h3>Failed to Load Report</h3>
                        <p><strong>Error:</strong> ${'$'}{error.message}</p>
                        ${'$'}{errorDetails}
                    </div>
                `;
                errorContainer.style.display = 'block';

                // Hide skeletons on error
                document.querySelectorAll('.skeleton').forEach(el => {
                    el.style.display = 'none';
                });
            }
        })();
    </script>
</body>
</html>
        """.trimIndent()
    }
}

/**
 * Container for cycles data (package and class cycles).
 */
@Serializable
data class CyclesData(
    val packageCycles: List<List<String>>,
    val classCycles: List<List<String>>
)

/**
 * Container for packages data with summary.
 * DSM data is now in separate dsm.json file for on-demand loading.
 */
@Serializable
data class PackagesData(
    val packages: List<com.jarlens.export.dto.PackageSummaryDto>,
    val summary: SummaryMetrics
)

/**
 * Summary metrics for the report.
 */
@Serializable
data class SummaryMetrics(
    val packageCount: Int,
    val classCount: Int,
    val cycleCount: Int
)
