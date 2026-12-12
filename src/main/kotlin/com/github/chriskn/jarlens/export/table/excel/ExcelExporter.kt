package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.ReportLegend
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.row.ClassDependencyRows
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.CycleBackEdgeRows
import com.github.chriskn.jarlens.export.table.row.CycleComponentRows
import com.github.chriskn.jarlens.export.table.row.CycleMemberRows
import com.github.chriskn.jarlens.export.table.row.ExternalDependencyRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.NodeRows
import com.github.chriskn.jarlens.export.table.row.PackageDependencyRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.SyntheticMethodRows
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.chriskn.jarlens.model.findings.HealthScores
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor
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

/**
 * Exports analysis results to Excel (.xlsx) format with multiple sheets.
 * Generates a single workbook with sheets for summary, health, packages, classes, methods, violations, cycles,
 * dependencies, nodes and the legend.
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

        val cells = ExcelCells(workbook)

        // Create sheets
        createSummarySheet(workbook, summary, headerStyle, cells)
        createHealthSheet(workbook, health, headerStyle, cells)
        createPackagesSheet(workbook, result, headerStyle, cells)
        createClassesSheet(workbook, result, headerStyle, cells)
        createPackageCyclesSheet(workbook, result, headerStyle)
        createClassCyclesSheet(workbook, result, headerStyle)

        // The row sheets (Methods, class and external dependencies: some 100,000 rows on Hibernate) are streamed to
        // temporary files instead of held in memory, which would double the heap needed for the workbook.
        val streaming = SXSSFWorkbook(workbook, STREAMING_WINDOW_ROWS)
        listOf(
            SheetData("Violations", ViolationRows.COLUMNS, { ViolationRows.rows(result) }),
            SheetData("Package Dependencies", PackageDependencyRows.COLUMNS, { PackageDependencyRows.rows(result) }),
            SheetData("Class Dependencies", ClassDependencyRows.COLUMNS, { ClassDependencyRows.rows(result) }),
            SheetData(CycleComponentRows.SHEET, CycleComponentRows.COLUMNS, { CycleComponentRows.rows(result) }),
            SheetData(CycleMemberRows.SHEET, CycleMemberRows.COLUMNS, { CycleMemberRows.rows(result) }),
            SheetData(CycleBackEdgeRows.SHEET, CycleBackEdgeRows.COLUMNS, { CycleBackEdgeRows.rows(result) }),
            SheetData(
                ExternalDependencyRows.SHEET,
                ExternalDependencyRows.COLUMNS,
                { ExternalDependencyRows.rows(result) }
            ),
            SheetData(NodeRows.SHEET, NodeRows.COLUMNS, { NodeRows.rows(result) }),
            SheetData(SyntheticMethodRows.SHEET, SyntheticMethodRows.COLUMNS, { SyntheticMethodRows.rows(result) }),
            SheetData("Overview", SummaryReport.COLUMNS, { SummaryReport.rows(result) }),
            SheetData(ReportLegend.SHEET, ReportLegend.EXCEL_COLUMNS, { ReportLegend.excelRows() })
        ).forEach { createRowsSheet(streaming, it, headerStyle, cells) }
        createMethodsSheet(streaming, result, headerStyle, cells)
        streaming.setSheetOrder("Methods", METHODS_SHEET_INDEX)

        // Write to file
        val file = File(outputPath)
        try {
            FileOutputStream(file).use { streaming.write(it) }
        } finally {
            streaming.close() // also removes the temporary files of the streaming workbook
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

    /** The comment of a Summary sheet column: the legend text of its JAR metric (some still say "in package"). */
    private fun summaryDescription(header: String): String? = when (header) {
        "Classes" -> MetricMetadata.JAR_CLASSES.description
        "Total Instructions" -> MetricMetadata.JAR_TOTAL_INSTRUCTIONS.description
        "Avg WMC" -> MetricMetadata.JAR_AVG_WMC.description
        "Max WMC" -> MetricMetadata.JAR_MAX_WMC.description
        "Max Method CC" -> MetricMetadata.JAR_MAX_METHOD_CC.description
        "Avg LCOM4" -> MetricMetadata.JAR_AVG_LCOM4.description
        "Max LCOM4" -> MetricMetadata.JAR_MAX_LCOM4.description
        "Avg CBO" -> MetricMetadata.JAR_AVG_CBO.description
        "Max CBO" -> MetricMetadata.JAR_MAX_CBO.description
        else -> null
    }

    /** The comment of a threshold column of the Health sheet: the threshold the violations were counted with. */
    private fun healthThresholdDescription(header: String, health: HealthScores): String? = when (header) {
        "Threshold WMC" -> "WMC threshold used for violations (used in this analysis: ${health.thresholdWMC})"
        "Threshold CC" ->
            "Cyclomatic Complexity threshold used for violations (used in this analysis: ${health.thresholdCC})"
        "Threshold I" -> "Instability threshold used for violations (used in this analysis: ${health.thresholdI})"
        "Threshold CBO" -> "CBO threshold used for violations (used in this analysis: ${health.thresholdCBO})"
        "Threshold LCOM4" -> "LCOM4 threshold used for violations (used in this analysis: ${health.thresholdLCOM4})"
        "Threshold H Min" -> "Minimum package cohesion H threshold (used in this analysis: ${health.thresholdHMin})"
        "Threshold H Max" -> "Maximum package cohesion H threshold (used in this analysis: ${health.thresholdHMax})"
        else -> null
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
            "Visibility" -> ValueDescriptor.CLASS_VISIBILITY.description
            "Type" -> ValueDescriptor.CLASS_TYPE.description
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
            "Framework Instantiated" -> ValueDescriptor.FRAMEWORK_INSTANTIATED.description
            "Kind" -> ValueDescriptor.CLASS_KIND.description
            "Source File" -> ValueDescriptor.SOURCE_FILE.description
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
            "Packages In Cycles" -> "Number of packages in a tangle: a package that is part of at least one cycle is in a tangle"
            "Package Tangle %" -> "Percentage of packages in a tangle (Packages In Cycles / Packages × 100). Target: <10%"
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
            "Overall Health" -> "Composite architecture health score (0-100). 90-100=Excellent, 70-89=Good, 50-69=Acceptable, <50=Poor. Average of the coupling, complexity, cohesion and design quality scores"
            "Coupling Health" -> "Coupling health score (0-100). Evaluates: average instability, CBO, and the share of classes in class tangles (not counting an outer class with its nested classes). Higher = less coupled"
            "Complexity Health" -> "Complexity health score (0-100). Evaluates: WMC, cyclomatic complexity. Higher = less complex"
            "Cohesion Health" -> "Cohesion health score (0-100). Evaluates: LCOM4, package cohesion H. Higher = more cohesive"
            "Design Quality Health" -> "Design quality score (0-100). Evaluates: the share of packages in tangles (not counting a package with its direct sub-packages) and the average distance from the main sequence. Higher = better design"
            "Total Violations" -> "Sum of the counted violations (Structural + Coupling + Complexity + Cohesion), after the filter: a violation that is expected for the kind of class (suppressed) is not counted. Violations.csv has all of them"
            "Structural Violations" -> "Count of tangle violations: one per tangle of packages or classes, however many cycle paths it holds (an outer class with only its nested classes has none)"
            "Coupling Violations" -> "Count of coupling violations: unstable packages + highly coupled packages"
            "Complexity Violations" -> "Count of complexity violations: god classes + complex methods"
            "Cohesion Violations" -> "Count of cohesion violations: low cohesion classes"
            "Cycle Paths" -> "Number of cycle paths listed in package-cycles.txt, for information (the coupling score no longer uses it). The structural violations count the components, not the paths"
            "Unstable Packages" -> "Number of packages with Instability > threshold (too unstable), after the filter: leaf packages are not counted"
            "Highly Coupled Packages" -> "Number of packages with average CBO > threshold"
            "God Classes" -> "Number of classes with WMC > threshold (too many responsibilities), after the filter: suppressed ones are not counted"
            "High Complexity Classes" -> "Number of classes with WMC > threshold (high complexity)"
            "Low Cohesion Classes" -> "Number of classes with LCOM4 > threshold (should be split), after the filter: suppressed ones are not counted"
            "Complex Methods" -> "Number of methods with cyclomatic complexity > threshold (hard to test), after the filter: suppressed ones are not counted"

            else -> null
        }
    }

    @Suppress("LongMethod")
    private fun createSummarySheet(
        workbook: XSSFWorkbook,
        summary: JarSummary,
        headerStyle: CellStyle,
        cells: ExcelCells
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
                (summaryDescription(header) ?: getMetricDescription(header))?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        // Data
        val dataRow = sheet.createRow(1)
        val values = listOf(
            summary.jarName,
            summary.analysisDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            summary.packages,
            summary.classes,
            summary.abstractClasses,
            summary.interfaces,
            summary.enums,
            summary.methods,
            summary.publicMethods,
            summary.protectedMethods,
            summary.packagePrivateMethods,
            summary.privateMethods,
            summary.totalInstructions,
            summary.avgInstructionsPerClass,
            summary.maxInstructionsPerClass,
            summary.cycles,
            summary.packagesInCycles,
            summary.packageTanglePercent,
            summary.avgCa,
            summary.maxCa,
            summary.avgCe,
            summary.maxCe,
            summary.avgInstability,
            summary.minInstability,
            summary.maxInstability,
            summary.avgWMC,
            summary.maxWMC,
            summary.avgMethodCC,
            summary.maxMethodCC,
            summary.avgLCOM4,
            summary.maxLCOM4,
            summary.avgPackageCohesion,
            summary.avgCBO,
            summary.maxCBO,
            summary.publicClassesPercent
        )

        values.forEachIndexed { i, value -> cells.write(dataRow, i, value) }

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
        headerStyle: CellStyle,
        cells: ExcelCells
    ) {
        val sheet = workbook.createSheet("Health")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = listOf(
            "JAR", "Analysis Date",
            "Overall Health", "Coupling Health", "Complexity Health", "Cohesion Health",
            "Design Quality Health",
            "Total Violations", "Structural Violations", "Coupling Violations",
            "Complexity Violations", "Cohesion Violations",
            "Cycle Paths", "Unstable Packages", "Highly Coupled Packages", "God Classes",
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
                (getMetricDescription(header) ?: healthThresholdDescription(header, health))?.let { desc ->
                    addCellComment(this, desc)
                }
            }
        }

        val dataRow = sheet.createRow(1)
        val values = listOf(
            health.jarName,
            health.analysisDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            health.overallHealth,
            health.couplingHealth,
            health.complexityHealth,
            health.cohesionHealth,
            health.designQualityHealth,
            health.totalViolations,
            health.structuralViolations,
            health.couplingViolations,
            health.complexityViolations,
            health.cohesionViolations,
            health.cyclesCount,
            health.unstablePackages,
            health.highlyCoupledPackages,
            health.godClasses,
            health.highComplexityClasses,
            health.lowCohesionClasses,
            health.complexMethods,
            health.thresholdWMC,
            health.thresholdCC,
            health.thresholdI,
            health.thresholdCBO,
            health.thresholdLCOM4,
            health.thresholdHMin,
            health.thresholdHMax
        )

        values.forEachIndexed { i, value -> cells.write(dataRow, i, value) }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ComplexMethod")
    private fun createPackagesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle,
        cells: ExcelCells
    ) {
        val sheet = workbook.createSheet("Packages")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = PackageRows.HEADERS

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

        PackageRows.rows(result).forEachIndexed { rowIndex, values ->
            val row = sheet.createRow(rowIndex + 1)
            values.forEachIndexed { i, value ->
                cells.write(row, i, value)
            }
        }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    private fun createClassesSheet(
        workbook: XSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle,
        cells: ExcelCells
    ) {
        val sheet = workbook.createSheet("Classes")
        val xssfHeaderStyle = headerStyle as org.apache.poi.xssf.usermodel.XSSFCellStyle

        val headers = ClassRows.HEADERS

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

        ClassRows.rows(result).forEachIndexed { rowIndex, values ->
            val row = sheet.createRow(rowIndex + 1)
            values.forEachIndexed { i, value ->
                cells.write(row, i, value)
            }
        }

        headers.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, headers.size)
    }

    /**
     * One row per method. Metric cells are numeric (not text) so the autofilter sorts them correctly;
     * undefined coupling is an empty cell.
     */
    private fun createMethodsSheet(
        workbook: SXSSFWorkbook,
        result: AnalysisResult.Success,
        headerStyle: CellStyle,
        cells: ExcelCells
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
                cells.write(row, i, value)
                widths[i] = maxOf(widths[i], value.toString().length)
            }
        }

        widths.forEachIndexed { i, chars -> sheet.setColumnWidth(i, minOf(chars + 1, MAX_COLUMN_CHARS) * CHAR_WIDTH) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, MethodRows.HEADERS.size)
    }

    /** A sheet made of rows: its name, its columns (header and description) and the values under them. */
    private data class SheetData(
        val name: String,
        val columns: List<Pair<String, String>>,
        val rows: () -> List<List<Any>>
    )

    /** A sheet of [SheetData]: one row per entry; numbers are numeric cells, text is text, undefined is empty. */
    private fun createRowsSheet(
        workbook: SXSSFWorkbook,
        data: SheetData,
        headerStyle: CellStyle,
        cells: ExcelCells
    ) {
        val (name, columns, rows) = data
        val sheet = workbook.createSheet(name)
        sheet.trackAllColumnsForAutoSizing()
        val headerRow = sheet.createRow(0)
        columns.forEachIndexed { i, (header, description) ->
            headerRow.createCell(i).apply {
                setCellValue(header)
                cellStyle = headerStyle
                addCellComment(this, description)
            }
        }
        rows().forEachIndexed { index, values ->
            val row = sheet.createRow(index + 1)
            values.forEachIndexed { i, value -> cells.write(row, i, value) }
        }
        columns.indices.forEach { sheet.autoSizeColumn(it) }
        sheet.createFreezePane(0, 1)
        addAutoFilter(sheet, 0, columns.size)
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
