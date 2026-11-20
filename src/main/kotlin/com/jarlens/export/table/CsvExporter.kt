package com.jarlens.export.table

import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import com.jarlens.export.ReportWriter
import com.jarlens.model.AnalysisResult
import java.io.File
import java.io.IOException

/**
 * Exports analysis results to CSV and TXT formats.
 * Creates the CSV files (packages, classes, methods, legend) and the TXT files of the cycles.
 * NaN values are formatted as "N/A" for spreadsheet compatibility.
 */
class CsvExporter : ReportWriter {
    companion object {
        private const val SEPARATOR_LENGTH = 60
        const val LEGEND_FILE = "metrics-legend.csv"

        /** The files written, in the order the CLI lists them. */
        private val FILES = listOf(
            "packages.csv",
            "classes.csv",
            "methods.csv",
            "violations.csv",
            "summary.csv",
            LEGEND_FILE,
            "package-cycles.txt",
            "class-cycles.txt"
        )
    }

    /**
     * Result object containing paths to all generated files.
     */
    data class CsvExportResult(
        val packagesPath: String,
        val classesPath: String,
        val methodsPath: String,
        val violationsPath: String,
        val summaryPath: String,
        val packageCyclesPath: String,
        val classCyclesPath: String,
        val legendPath: String
    )

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        export(result, outputDir.path)
        return FILES
    }

    /**
     * Export analysis result to CSV and TXT files in a directory.
     * Generates files in the output directory:
     * - packages.csv: package-level metrics
     * - classes.csv: class-level metrics
     * - methods.csv: one row per method
     * - package-cycles.txt: package-level circular dependencies
     * - class-cycles.txt: class-level circular dependencies
     * - metrics-legend.csv: description of every column of packages.csv, classes.csv and methods.csv
     * @param result The successful analysis result to export
     * @param outputDir Directory to write files to
     * @return CsvExportResult containing paths to all generated files
     */
    fun export(result: AnalysisResult.Success, outputDir: String): CsvExportResult {
        val dir = File(outputDir)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Cannot create output directory: ${dir.absolutePath}")
        }

        val packagesPath = File(dir, "packages.csv").absolutePath
        val classesPath = File(dir, "classes.csv").absolutePath
        val methodsPath = File(dir, "methods.csv").absolutePath
        val packageCyclesPath = File(dir, "package-cycles.txt").absolutePath
        val classCyclesPath = File(dir, "class-cycles.txt").absolutePath

        // Write packages CSV
        csvWriter().open(packagesPath) {
            this@CsvExporter.writePackageMetrics(this, result)
        }

        // Write classes CSV
        csvWriter().open(classesPath) {
            this@CsvExporter.writeClassMetrics(this, result)
        }

        // Write methods CSV
        csvWriter().open(methodsPath) {
            this@CsvExporter.writeMethodMetrics(this, result)
        }

        // Write the violations and the summary
        val violationsPath = File(dir, "violations.csv").absolutePath
        csvWriter().open(violationsPath) {
            writeRow(ViolationRows.HEADERS)
            ViolationRows.rows(result).forEach { writeRow(it) }
        }
        val summaryPath = File(dir, "summary.csv").absolutePath
        csvWriter().open(summaryPath) {
            writeRow(SummaryReport.HEADERS)
            SummaryReport.rows(result).forEach { writeRow(it) }
        }

        // Write column descriptions
        val legendPath = File(dir, LEGEND_FILE).absolutePath
        csvWriter().open(legendPath) {
            writeRow("File", "Column", "Description")
            PackageRows.COLUMNS.forEach { (column, description) -> writeRow("packages.csv", column, description) }
            ClassRows.COLUMNS.forEach { (column, description) -> writeRow("classes.csv", column, description) }
            MethodRows.COLUMNS.forEach { (column, description) -> writeRow("methods.csv", column, description) }
            ViolationRows.COLUMNS.forEach { (column, description) -> writeRow("violations.csv", column, description) }
            SummaryReport.COLUMNS.forEach { (column, description) -> writeRow("summary.csv", column, description) }
        }

        // Write package cycles TXT
        writePackageCyclesToFile(result, packageCyclesPath)

        // Write class cycles TXT
        writeClassCyclesToFile(result, classCyclesPath)

        return CsvExportResult(
            packagesPath,
            classesPath,
            methodsPath,
            violationsPath,
            summaryPath,
            packageCyclesPath,
            classCyclesPath,
            legendPath
        )
    }

    /** A ratio is written with three decimals, N/A when undefined; everything else as it is. */
    private fun csvValue(value: Any): Any = if (value is Double) MetricText.format(value) else value

    private fun writeMethodMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(MethodRows.HEADERS)
        MethodRows.rows(result).forEach { row ->
            writeRow(row.map(::csvValue))
        }
    }

    private fun writePackageMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(PackageRows.HEADERS)
        PackageRows.rows(result).forEach { row -> writeRow(row.map(::csvValue)) }
    }

    private fun writeClassMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(ClassRows.HEADERS)
        ClassRows.rows(result).forEach { row -> writeRow(row.map(::csvValue)) }
    }

    /**
     * Write package-level cycles to a plain text file.
     * Format: One cycle per line with arrow notation.
     */
    private fun writePackageCyclesToFile(result: AnalysisResult.Success, path: String) {
        File(path).bufferedWriter().use { writer ->
            writer.write("Package-Level Circular Dependencies\n")
            writer.write("=".repeat(SEPARATOR_LENGTH))
            writer.write("\n\n")

            if (result.cycles.isEmpty()) {
                writer.write("No package-level circular dependencies detected.\n")
            } else {
                writer.write("Total package cycles detected: ${result.cycles.size}\n\n")
                result.cycles.forEach { cycle ->
                    writer.write("${cycle.joinToString(" -> ")}\n")
                }
            }
        }
    }

    /**
     * Write class-level cycles to a plain text file.
     * Format: One cycle per line with arrow notation.
     */
    private fun writeClassCyclesToFile(result: AnalysisResult.Success, path: String) {
        File(path).bufferedWriter().use { writer ->
            writer.write("Class-Level Circular Dependencies\n")
            writer.write("=".repeat(SEPARATOR_LENGTH))
            writer.write("\n\n")

            if (result.classCycles.isEmpty()) {
                writer.write("No class-level circular dependencies detected.\n")
            } else {
                writer.write("Total class cycles detected: ${result.classCycles.size}\n\n")
                result.classCycles.forEach { cycle ->
                    writer.write("${cycle.joinToString(" -> ")}\n")
                }
            }
        }
    }
}
