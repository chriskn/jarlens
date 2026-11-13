package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.HealthScores
import com.jarlens.model.JarSummary
import com.jarlens.model.MetricMetadata
import com.jarlens.model.Visibility
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.streaming.SXSSFWorkbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exports analysis results to Excel (.xlsx) format with multiple sheets.
 * Generates a single workbook with sheets for summary, health, packages, classes, and cycles.
 */
@Suppress("TooManyFunctions")
class ExcelExporter {
    /**
     * Export analysis result to Excel file with multiple sheets.
     * @param result The successful analysis result to export
     * @param summary JAR-level aggregated metrics
     * @param health Health scores and violations
     * @param outputPath Path to output Excel file
     * @return Absolute path to generated Excel file
     */
    fun export(
        result: AnalysisResult.Success,
        summary: JarSummary,
        health: HealthScores,
        outputPath: String
    ): String {
        val workbook = XSSFWorkbook()

        // Create header cell style
        val headerStyle = workbook.createCellStyle().apply {
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            borderBottom = BorderStyle.THIN
            borderTop = BorderStyle.THIN
            borderLeft = BorderStyle.THIN
            borderRight = BorderStyle.THIN
            alignment = HorizontalAlignment.CENTER
            val font = workbook.createFont()
            font.bold = true
            setFont(font)
        }

        // Create sheets
        createSummarySheet(workbook, summary, headerStyle)
        createHealthSheet(workbook, health, headerStyle)
        createPackagesSheet(workbook, result, headerStyle)
        createClassesSheet(workbook, result, headerStyle)
        createPackageCyclesSheet(workbook, result, headerStyle)
        createClassCyclesSheet(workbook, result, headerStyle)

        // The Methods sheet has one row per method (Hibernate: 76,000). It is streamed to temporary files
        // instead of held in memory, which would double the heap needed for the workbook.
        val streaming = SXSSFWorkbook(workbook, STREAMING_WINDOW_ROWS)
        createMethodsSheet(streaming, result, headerStyle)
        streaming.setSheetOrder("Methods", METHODS_SHEET_INDEX)

        // Write to file
        val file = File(outputPath)
        try {
            FileOutputStream(file).use { streaming.write(it) }
        } finally {
            streaming.dispose()
            streaming.close()
        }

        return file.absolutePath
    }

    /**
     * Add AutoFilter to a sheet for the header row.
     */
    private fun addAutoFilter(sheet: Sheet, headerRowIndex: Int, columnCount: Int) {
        if (columnCount > 0) {
            sheet.setAutoFilter(CellRangeAddress(headerRowIndex, headerRowIndex, 0, columnCount - 1))
        }
    }

    /**
     * Add comment/note to a cell with description text.
     */
    @Suppress("MagicNumber")
    private fun addCellComment(cell: Cell, description: String) {
        val sheet = cell.sheet
        val drawing = sheet.createDrawingPatriarch()
        // Comment box dimensions: 3 columns wide, 4 rows tall
        val anchor = drawing.createAnchor(
            0,
            0,
            0,
            0,
            cell.columnIndex,
            cell.rowIndex,
            cell.columnIndex + 3,
            cell.rowIndex + 4
        )
        val comment = drawing.createCellComment(anchor)
        comment.string = sheet.workbook.creationHelper.createRichTextString(description)
        cell.cellComment = comment
    }

    /**
     * Get metric description for a column header.
     * Returns description from MetricMetadata if available, otherwise returns a custom description.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod", "MaxLineLength")
    private fun getMetricDescription(header: String): String? {
        return when (header) {
            // Package-level metrics
            "Package" -> null
            "Classes" -> MetricMetadata.CLASS_COUNT.description
            "Public Classes" -> MetricMetadata.PUBLIC_CLASS_COUNT.description
            "Protected Classes" -> "Number of protected classes"
            "Package-Private Classes" -> "Number of package-private classes"
            "Private Classes" -> "Number of private classes"
            "Internal" -> MetricMetadata.INTERNAL_DEPENDENCIES.description
            "Cohesion" -> MetricMetadata.RELATIONAL_COHESION.description
            "Avg WMC" -> MetricMetadata.AVG_CLASS_WMC.description
            "Max WMC" -> MetricMetadata.MAX_CLASS_WMC.description
            "Avg LCOM4" -> MetricMetadata.AVG_LCOM4.description
            "Max Method CC" -> MetricMetadata.MAX_METHOD_CC_PKG.description
            "Total Instructions" -> MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG.description
            "Avg Instructions" -> MetricMetadata.AVG_INSTRUCTION_COUNT_PKG.description
            "Max Instructions" -> MetricMetadata.MAX_INSTRUCTION_COUNT_PKG.description
            "Ca" -> MetricMetadata.AFFERENT_COUPLING_PKG.description
            "Ce" -> MetricMetadata.EFFERENT_COUPLING_PKG.description
            "Coupling" -> MetricMetadata.TOTAL_COUPLING_PKG.description
            "Instability" -> MetricMetadata.INSTABILITY_PKG.description
            "Abstractness" -> MetricMetadata.ABSTRACTNESS.description
            "Distance" -> MetricMetadata.DISTANCE.description
            "Data Class Share" -> MetricMetadata.DATA_CLASS_SHARE.description

            // Class-level metrics (note: "Instability" uses package-level description, same text)
            "Class" -> null
            "Afferent Coupling" -> MetricMetadata.AFFERENT_COUPLING_CLASS.description
            "Efferent Coupling" -> MetricMetadata.EFFERENT_COUPLING_CLASS.description
            "Method Count" -> MetricMetadata.METHOD_COUNT.description
            "Public Methods" -> MetricMetadata.PUBLIC_METHOD_COUNT.description
            "Protected Methods" -> "Number of protected methods"
            "Package-Private Methods" -> "Number of package-private methods"
            "Private Methods" -> "Number of private methods"
            "WMC" -> MetricMetadata.WEIGHTED_METHODS_PER_CLASS.description
            "Avg Method CC" -> MetricMetadata.AVG_METHOD_COMPLEXITY.description
            "LCOM4" -> MetricMetadata.LCOM4.description
            "Avg Params" -> MetricMetadata.AVG_METHOD_PARAMETER_COUNT.description
            "Max Params" -> MetricMetadata.MAX_METHOD_PARAMETER_COUNT.description
            "Instructions" -> MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS.description
            "Max Stack" -> MetricMetadata.MAX_STACK_CLASS.description
            "Max Locals" -> MetricMetadata.MAX_LOCALS_CLASS.description
            "RFC" -> MetricMetadata.RESPONSE_FOR_CLASS.description
            "CBO" -> MetricMetadata.COUPLING_BETWEEN_OBJECTS.description
            "TCC" -> MetricMetadata.TIGHT_CLASS_COHESION.description
            "Internal Coupling" -> MetricMetadata.INTERNAL_COUPLING.description
            "Visibility" -> "Class visibility level (PUBLIC, PROTECTED, PACKAGE_PRIVATE, PRIVATE)"
            "Type" -> "Class type (Class, Interface, Abstract, Enum)"
            "DIT" -> MetricMetadata.DEPTH_OF_INHERITANCE.description
            "NOC" -> MetricMetadata.NUMBER_OF_CHILDREN.description
            "Constructors" -> MetricMetadata.CONSTRUCTOR_COUNT.description
            "Getters" -> MetricMetadata.GETTER_COUNT.description
            "Setters" -> MetricMetadata.SETTER_COUNT.description
            "Factories" -> MetricMetadata.FACTORY_COUNT.description
            "Delegates" -> MetricMetadata.DELEGATE_COUNT.description
            "Accessor Ratio" -> MetricMetadata.ACCESSOR_RATIO.description
            "Delegation Ratio" -> MetricMetadata.DELEGATION_RATIO.description
            "ATFD" -> MetricMetadata.ATFD_CLASS.description
            "ATFD Classes" -> MetricMetadata.ATFD_CLASSES.description
            "Framework Instantiated" -> MetricMetadata.FRAMEWORK_INSTANTIATED.description
            "Kind" -> MetricMetadata.CLASS_KIND.description
            "Generated Methods" -> MetricMetadata.GENERATED_METHOD_COUNT.description
            "ATFD Resolved" -> MetricMetadata.ATFD_RESOLVED_CLASS.description
            "ATFD Classes Resolved" -> MetricMetadata.ATFD_CLASSES_RESOLVED.description

            // Summary sheet metrics
            "JAR" -> "JAR file name"
            "Analysis Date" -> "Timestamp when analysis was performed"
            "Packages" -> "Total number of packages analyzed"
            "Abstract Classes" -> "Number of abstract classes"
            "Interfaces" -> "Number of interfaces"
            "Enums" -> "Number of enum types"
            "Methods" -> "Total number of methods across all classes"
            "Avg Instructions Per Class" -> "Average bytecode instructions per class"
            "Max Instructions Per Class" -> "Maximum bytecode instructions in any single class"
            "Cycles" -> "Number of circular dependency cycles detected"
            "Packages In Cycles" -> "Number of packages participating in at least one cycle"
            "Package Tangle %" -> "Percentage of packages in cycles (Packages In Cycles / Packages × 100). Target: <10%"
            "Avg Ca" -> "Average afferent coupling (incoming dependencies) across packages"
            "Max Ca" -> "Maximum afferent coupling in any package"
            "Avg Ce" -> "Average efferent coupling (outgoing dependencies) across packages"
            "Max Ce" -> "Maximum efferent coupling in any package"
            "Avg Instability" -> "Average instability (Ce / (Ca + Ce)) across packages. Range: 0.0 (stable) to 1.0 (unstable)"
            "Min Instability" -> "Minimum instability value (most stable package)"
            "Max Instability" -> "Maximum instability value (most unstable package)"
            "Avg Package Cohesion" -> "Average package cohesion (H = (R+1)/N where R=internal deps, N=classes). Target: 1.5-4.0"
            "Public Classes %" -> "Percentage of classes with public visibility (API surface area)"

            // Health sheet metrics
            "Overall Health" -> "Composite architecture health score (0-100). 90-100=Excellent, 70-89=Good, 50-69=Acceptable, <50=Poor. Average of coupling, complexity, cohesion, design quality, and utilization scores"
            "Coupling Health" -> "Coupling health score (0-100). Evaluates: average instability, CBO, cycles. Higher = less coupled"
            "Complexity Health" -> "Complexity health score (0-100). Evaluates: WMC, cyclomatic complexity. Higher = less complex"
            "Cohesion Health" -> "Cohesion health score (0-100). Evaluates: LCOM4, package cohesion H. Higher = more cohesive"
            "Design Quality Health" -> "Design quality score (0-100). Evaluates: abstractness, distance from main sequence. Higher = better design"
            "Utilization Health" -> "Utilization health score (0-100). Based on method reachability from entry points. Higher = less dead code"
            "Total Violations" -> "Sum of all threshold violations (Structural + Coupling + Complexity + Cohesion)"
            "Structural Violations" -> "Count of structural issues: cycles + packages in cycles"
            "Coupling Violations" -> "Count of coupling violations: unstable packages + highly coupled packages + classes"
            "Complexity Violations" -> "Count of complexity violations: god classes + high complexity classes + complex methods"
            "Cohesion Violations" -> "Count of cohesion violations: low cohesion classes"
            "Cycles Count" -> "Number of circular dependency cycles (target: 0)"
            "Unstable Packages" -> "Number of packages with Instability > threshold (too unstable)"
            "Highly Coupled Packages" -> "Number of packages with average CBO > threshold"
            "God Classes" -> "Number of classes with WMC > threshold (too many responsibilities)"
            "High Complexity Classes" -> "Number of classes with WMC > threshold (high complexity)"
            "Low Cohesion Classes" -> "Number of classes with LCOM4 > threshold (should be split)"
            "Complex Methods" -> "Number of methods with cyclomatic complexity > threshold (hard to test)"
            "Threshold WMC" -> "WMC threshold used for violations (default: 50)"
            "Threshold CC" -> "Cyclomatic Complexity threshold used for violations (default: 10)"
            "Threshold I" -> "Instability threshold used for violations (default: 0.8)"
            "Threshold CBO" -> "CBO threshold used for violations (default: 10)"
            "Threshold LCOM4" -> "LCOM4 threshold used for violations (default: 2)"
            "Threshold H Min" -> "Minimum package cohesion H threshold (default: 1.5)"
            "Threshold H Max" -> "Maximum package cohesion H threshold (default: 4.0)"

            // Utilization metrics
            "Reachable Methods" -> "Number of methods reachable from entry points via BFS traversal"
            "Unreachable Methods" -> "Number of methods NOT reachable from entry points (potentially dead code)"
            "Utilization Rate %" -> "Percentage of methods reachable from entry points. Target: >80%"
            "Dead Code %" -> "Percentage of methods unreachable (inverse of utilization rate)"
            "Unreachable Private Methods" -> "Count of private methods never called (HIGH confidence dead code)"
            "Unreachable Package-Private Methods" -> "Count of package-private methods never called (HIGH confidence)"
            "Unreachable Public Methods" -> "Count of public methods never called (may be external API)"
            "Called Internally Methods" -> "Count of public methods reachable internally but NOT entry points (internal-only API)"

            else -> null
        }
    }

    @Suppress("LongMethod")
    private fun createSummarySheet(
        workbook: XSSFWorkbook,
        summary: JarSummary,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Summary")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        // Headers
        val headers = listOf(
            "JAR", "Analysis Date",
            "Packages", "Classes", "Abstract Classes", "Interfaces", "Enums",
            "Methods", "Public Methods", "Protected Methods", "Package-Private Methods", "Private Methods",
            "Total Instructions", "Avg Instructions Per Class", "Max Instructions Per Class",
            "Cycles", "Packages In Cycles", "Package Tangle %",
            "Avg Ca", "Max Ca", "Avg Ce", "Max Ce", "Avg Instability", "Min Instability", "Max Instability",
            "Avg WMC", "Max WMC", "Avg Method CC", "Max Method CC",
            "Avg LCOM4", "Max LCOM4", "Avg Package Cohesion",
            "Avg CBO", "Max CBO", "Public Classes %"
        )

        val headerRow = sheet.createRow(0)
        headers.forEachIndexed { i, header ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = xssfHeaderStyle
                // Add description as cell comment
                getMetricDescription(header)?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        // Data
        val dataRow = sheet.createRow(1)
        val values = listOf(
            summary.jarName,
            summary.analysisDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            summary.packages.toString(),
            summary.classes.toString(),
            summary.abstractClasses.toString(),
            summary.interfaces.toString(),
            summary.enums.toString(),
            summary.methods.toString(),
            summary.publicMethods.toString(),
            summary.protectedMethods.toString(),
            summary.packagePrivateMethods.toString(),
            summary.privateMethods.toString(),
            summary.totalInstructions.toString(),
            formatMetric(summary.avgInstructionsPerClass),
            summary.maxInstructionsPerClass.toString(),
            summary.cycles.toString(),
            summary.packagesInCycles.toString(),
            formatMetric(summary.packageTanglePercent),
            formatMetric(summary.avgCa),
            summary.maxCa.toString(),
            formatMetric(summary.avgCe),
            summary.maxCe.toString(),
            formatMetric(summary.avgInstability),
            formatMetric(summary.minInstability),
            formatMetric(summary.maxInstability),
            formatMetric(summary.avgWMC),
            summary.maxWMC.toString(),
            formatMetric(summary.avgMethodCC),
            summary.maxMethodCC.toString(),
            formatMetric(summary.avgLCOM4),
            summary.maxLCOM4.toString(),
            formatMetric(summary.avgPackageCohesion),
            formatMetric(summary.avgCBO),
            summary.maxCBO.toString(),
            formatMetric(summary.publicClassesPercent)
        )

        values.forEachIndexed { i, value ->
            dataRow.createCell(i).setCellValue(value)
        }

        // Auto-size columns
        headers.indices.forEach { sheet.autoSizeColumn(it) }

        // Freeze header row and enable AutoFilter
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    @Suppress("LongMethod")
    private fun createHealthSheet(
        workbook: XSSFWorkbook,
        health: HealthScores,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Health")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = listOf(
            "JAR", "Analysis Date",
            "Overall Health", "Coupling Health", "Complexity Health", "Cohesion Health",
            "Design Quality Health",
            "Total Violations", "Structural Violations", "Coupling Violations",
            "Complexity Violations", "Cohesion Violations",
            "Cycles Count", "Unstable Packages", "Highly Coupled Packages", "God Classes",
            "High Complexity Classes", "Low Cohesion Classes", "Complex Methods",
            "Threshold WMC", "Threshold CC", "Threshold I", "Threshold CBO",
            "Threshold LCOM4", "Threshold H Min", "Threshold H Max"
        )

        val headerRow = sheet.createRow(0)
        headers.forEachIndexed { i, header ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = xssfHeaderStyle
                // Add description as cell comment
                getMetricDescription(header)?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        val dataRow = sheet.createRow(1)
        val values = listOf(
            health.jarName,
            health.analysisDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            health.overallHealth.toString(),
            health.couplingHealth.toString(),
            health.complexityHealth.toString(),
            health.cohesionHealth.toString(),
            health.designQualityHealth.toString(),
            health.totalViolations.toString(),
            health.structuralViolations.toString(),
            health.couplingViolations.toString(),
            health.complexityViolations.toString(),
            health.cohesionViolations.toString(),
            health.cyclesCount.toString(),
            health.unstablePackages.toString(),
            health.highlyCoupledPackages.toString(),
            health.godClasses.toString(),
            health.highComplexityClasses.toString(),
            health.lowCohesionClasses.toString(),
            health.complexMethods.toString(),
            health.thresholdWMC.toString(),
            health.thresholdCC.toString(),
            formatMetric(health.thresholdI),
            health.thresholdCBO.toString(),
            health.thresholdLCOM4.toString(),
            formatMetric(health.thresholdHMin),
            formatMetric(health.thresholdHMax)
        )

        values.forEachIndexed { i, value ->
            dataRow.createCell(i).setCellValue(value)
        }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ComplexMethod")
    private fun createPackagesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Packages")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = listOf(
            "Package", "Classes", "Public Classes", "Protected Classes",
            "Package-Private Classes", "Private Classes", "Internal", "Cohesion",
            "Avg WMC", "Max WMC", "Avg LCOM4", "Max Method CC",
            "Total Instructions", "Avg Instructions", "Max Instructions",
            "Ca", "Ce", "Coupling", "Instability", "Abstractness", "Distance", "Cycles", "Data Class Share"
        )

        val headerRow = sheet.createRow(0)
        headers.forEachIndexed { i, header ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = xssfHeaderStyle
                // Add description as cell comment ("Cycles" means the total on the Summary sheet)
                val description = if (header == "Cycles") PACKAGE_CYCLES_DESCRIPTION else getMetricDescription(header)
                description?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        val cycleCounts = cycleMembershipCounts(result.cycles)
        var rowNum = 1
        result.packages.forEach { pkg ->
            val metrics = result.packageMetrics[pkg.name]
            val ca = metrics?.afferentCoupling ?: 0
            val ce = metrics?.efferentCoupling ?: 0
            val classWMCs = pkg.classes.map { it.weightedMethodsPerClass }
            val classLCOM4s = pkg.classes.map { it.lackOfCohesionOfMethods4 }
            val instructionCounts = pkg.classes.map { it.totalInstructionCount }

            val row = sheet.createRow(rowNum++)
            val values = listOf(
                pkg.name,
                pkg.classes.size.toString(),
                pkg.publicClassCount.toString(),
                pkg.classes.count { it.visibility == Visibility.PROTECTED }.toString(),
                pkg.classes.count { it.visibility == Visibility.PACKAGE_PRIVATE }.toString(),
                pkg.classes.count { it.visibility == Visibility.PRIVATE }.toString(),
                (metrics?.internalDependencies ?: 0).toString(),
                formatMetric(metrics?.relationalCohesion ?: 0.0),
                formatMetric(if (classWMCs.isEmpty()) 0.0 else classWMCs.average()),
                (classWMCs.maxOrNull() ?: 0).toString(),
                formatMetric(if (classLCOM4s.isEmpty()) 0.0 else classLCOM4s.average()),
                (pkg.classes.flatMap { it.methods }.maxOfOrNull { it.cyclomaticComplexity } ?: 0).toString(),
                instructionCounts.sum().toString(),
                formatMetric(if (instructionCounts.isEmpty()) 0.0 else instructionCounts.average()),
                (instructionCounts.maxOrNull() ?: 0).toString(),
                ca.toString(),
                ce.toString(),
                (ca + ce).toString(),
                formatMetric(metrics?.instability ?: Double.NaN),
                formatMetric(metrics?.abstractness ?: Double.NaN),
                formatMetric(metrics?.distance ?: Double.NaN),
                cycleCounts.getOrDefault(pkg.name, 0).toString(),
                formatMetric(metrics?.dataClassShare ?: Double.NaN)
            )

            values.forEachIndexed { i, value ->
                row.createCell(i).setCellValue(value)
            }
        }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    @Suppress("LongMethod")
    private fun createClassesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Classes")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = listOf(
            "Class", "Package", "Instability", "Afferent Coupling", "Efferent Coupling",
            "Method Count", "Public Methods", "Protected Methods", "Package-Private Methods",
            "Private Methods", "WMC", "Avg Method CC", "Max Method CC",
            "LCOM4", "Avg Params", "Max Params",
            "Instructions", "Max Stack", "Max Locals", "RFC", "CBO", "TCC",
            "Internal Coupling", "Visibility", "Type", "DIT", "NOC",
            "Constructors", "Getters", "Setters", "Factories", "Delegates", "Accessor Ratio", "Delegation Ratio",
            "ATFD", "ATFD Classes", "Cycles", "Framework Instantiated", "Kind", "Generated Methods",
            "ATFD Resolved", "ATFD Classes Resolved"
        )

        val headerRow = sheet.createRow(0)
        headers.forEachIndexed { i, header ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = xssfHeaderStyle
                // Add description as cell comment ("Cycles" means the total on the Summary sheet)
                val description = if (header == "Cycles") CLASS_CYCLES_DESCRIPTION else getMetricDescription(header)
                description?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        val cycleCounts = cycleMembershipCounts(result.classCycles)
        var rowNum = 1
        result.packages.forEach { pkg ->
            pkg.classes.forEach { cls ->
                val row = sheet.createRow(rowNum++)
                val values = listOf(
                    cls.name,
                    pkg.name,
                    formatMetric(cls.instability),
                    cls.afferentCoupling.toString(),
                    cls.efferentCoupling.toString(),
                    cls.methods.size.toString(),
                    cls.publicMethodCount.toString(),
                    cls.methods.count { it.visibility == Visibility.PROTECTED }.toString(),
                    cls.methods.count { it.visibility == Visibility.PACKAGE_PRIVATE }.toString(),
                    cls.methods.count { it.visibility == Visibility.PRIVATE }.toString(),
                    cls.weightedMethodsPerClass.toString(),
                    formatMetric(cls.averageMethodComplexity),
                    cls.maxMethodComplexity.toString(),
                    cls.lackOfCohesionOfMethods4.toString(),
                    formatMetric(cls.averageMethodParameterCount),
                    cls.maxMethodParameterCount.toString(),
                    cls.totalInstructionCount.toString(),
                    cls.maxMethodStack.toString(),
                    cls.maxMethodLocals.toString(),
                    cls.responseForClass.toString(),
                    cls.couplingBetweenObjects.toString(),
                    formatMetric(cls.tightClassCohesion),
                    cls.internalCoupling.toString(),
                    cls.visibility.name,
                    when {
                        cls.isInterface -> "Interface"
                        cls.isAbstract -> "Abstract"
                        cls.isEnum -> "Enum"
                        else -> "Class"
                    },
                    cls.depthOfInheritance.toString(),
                    cls.numberOfChildren.toString(),
                    cls.constructorCount.toString(),
                    cls.getterCount.toString(),
                    cls.setterCount.toString(),
                    cls.factoryCount.toString(),
                    cls.delegateCount.toString(),
                    formatMetric(cls.accessorRatio),
                    formatMetric(cls.delegationRatio),
                    cls.atfd.toString(),
                    cls.atfdClasses.toString(),
                    cycleCounts.getOrDefault(cls.name, 0).toString(),
                    cls.frameworkInstantiated.joinToString(";"),
                    cls.kind.label,
                    cls.generatedMethodCount.toString(),
                    cls.atfdResolved.toString(),
                    cls.atfdClassesResolved.toString()
                )

                values.forEachIndexed { i, value ->
                    row.createCell(i).setCellValue(value)
                }
            }
        }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    /**
     * One row per method. Metric cells are numeric (not text) so the autofilter sorts them correctly;
     * undefined coupling stays the text "N/A".
     */
    private fun createMethodsSheet(
        workbook: SXSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Methods")

        val headerRow = sheet.createRow(0)
        MethodRows.COLUMNS.forEachIndexed { i, (header, description) ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = headerStyle
                addCellComment(this, description)
            }
        }

        // Widths from the longest text per column: autoSizeColumn measures every cell, which takes about
        // a minute for a large JAR (Hibernate: 76,000 rows). Headers get room for the autofilter button.
        val widths = IntArray(MethodRows.HEADERS.size) { MethodRows.HEADERS[it].length + FILTER_BUTTON_CHARS }
        MethodRows.rows(result).forEachIndexed { index, values ->
            val row = sheet.createRow(index + 1)
            values.forEachIndexed { i, value ->
                val cell = row.createCell(i)
                when (value) {
                    is Int -> cell.setCellValue(value.toDouble())
                    is Double -> cell.setCellValue(value)
                    is Boolean -> cell.setCellValue(value)
                    else -> cell.setCellValue(value.toString())
                }
                widths[i] = maxOf(widths[i], value.toString().length)
            }
        }

        widths.forEachIndexed { i, chars -> sheet.setColumnWidth(i, minOf(chars + 1, MAX_COLUMN_CHARS) * CHAR_WIDTH) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, MethodRows.HEADERS.size)
    }

    private fun createPackageCyclesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Package Cycles")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        if (result.cycles.isEmpty()) {
            val row = sheet.createRow(0)
            row.createCell(0).setCellValue("No package-level circular dependencies detected")
            sheet.autoSizeColumn(0)
        } else {
            val headerRow = sheet.createRow(0)
            headerRow.createCell(0).apply {
                setCellValue("Packages in Cycle")
                cellStyle = xssfHeaderStyle
                addCellComment(
                    this,
                    "Circular dependency path between packages. Zero cycles is ideal for maintainability."
                )
            }

            result.cycles.forEachIndexed { index, cycle ->
                val row = sheet.createRow(index + 1)
                row.createCell(0).setCellValue(cycle.joinToString(" → "))
            }

            sheet.autoSizeColumn(0)
            sheet.createFreezePane(0, 1)
            addAutoFilter(sheet, 0, 1)
        }
    }

    private fun createClassCyclesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle
    ) {
        val sheet = workbook.createSheet("Class Cycles")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        if (result.classCycles.isEmpty()) {
            val row = sheet.createRow(0)
            row.createCell(0).setCellValue("No class-level circular dependencies detected")
            sheet.autoSizeColumn(0)
        } else {
            val headerRow = sheet.createRow(0)
            headerRow.createCell(0).apply {
                setCellValue("Classes in Cycle")
                cellStyle = xssfHeaderStyle
                addCellComment(
                    this,
                    "Circular dependency path between classes. Class cycles can indicate tight coupling."
                )
            }

            result.classCycles.forEachIndexed { index, cycle ->
                val row = sheet.createRow(index + 1)
                row.createCell(0).setCellValue(cycle.joinToString(" → "))
            }

            sheet.autoSizeColumn(0)
            sheet.createFreezePane(0, 1)
            addAutoFilter(sheet, 0, 1)
        }
    }

    private fun formatMetric(value: Double): String =
        if (value.isNaN()) "N/A" else "%.3f".format(Locale.US, value)

    private companion object {
        const val CHAR_WIDTH = 256 // Excel column width unit: 1/256 of a character
        const val MAX_COLUMN_CHARS = 60
        const val FILTER_BUTTON_CHARS = 3
        const val STREAMING_WINDOW_ROWS = 100 // Rows kept in memory while the Methods sheet is written
        const val METHODS_SHEET_INDEX = 4 // After Summary, Health, Packages and Classes
        const val PACKAGE_CYCLES_DESCRIPTION = "Number of package-level dependency cycles this package " +
            "participates in (listed on the Package Cycles sheet). Zero is ideal."
        const val CLASS_CYCLES_DESCRIPTION = "Number of class-level dependency cycles this class " +
            "participates in (listed on the Class Cycles sheet). Zero is ideal."
    }
}
