package com.github.chriskn.jarlens.export.table.csv

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.ReportWriter
import com.github.chriskn.jarlens.export.table.MetricText
import com.github.chriskn.jarlens.export.table.ReportLegend
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.row.ClassDependencyRows
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.ExternalDependencyRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.NodeRows
import com.github.chriskn.jarlens.export.table.row.PackageDependencyRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.SyntheticMethodRows
import com.github.chriskn.jarlens.export.table.row.TangleBackEdgeRows
import com.github.chriskn.jarlens.export.table.row.TangleMemberRows
import com.github.chriskn.jarlens.export.table.row.TangleRows
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import java.io.File
import java.io.IOException

/**
 * Exports analysis results to CSV and TXT formats.
 * Creates the CSV files (packages, classes, methods, legend) and the TXT files of the cycles.
 * Ratios are written with three decimals; an undefined value (NaN) is an empty field.
 */
class CsvExporter : ReportWriter {
    override val folder = "csv"

    companion object {
        private const val SEPARATOR_LENGTH = 60
        const val LEGEND_FILE = "metrics-legend.csv"

        /** The files written, in the order the CLI lists them. */
        private val FILES = listOf(
            "packages.csv",
            "classes.csv",
            "methods.csv",
            "violations.csv",
            "package-dependencies.csv",
            "class-dependencies.csv",
            "tangles.csv",
            "tangle-members.csv",
            "tangle-back-edges.csv",
            "external-dependencies.csv",
            "nodes.csv",
            "synthetic-methods.csv",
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
        val packageCyclesPath: String,
        val classCyclesPath: String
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

        val tables = listOf(
            Table("packages.csv", PackageRows.COLUMNS, PackageRows.rows(result)),
            Table("classes.csv", ClassRows.COLUMNS, ClassRows.rows(result)),
            Table("methods.csv", MethodRows.COLUMNS, MethodRows.rows(result)),
            Table("violations.csv", ViolationRows.COLUMNS, ViolationRows.rows(result)),
            Table("package-dependencies.csv", PackageDependencyRows.COLUMNS, PackageDependencyRows.rows(result)),
            Table("class-dependencies.csv", ClassDependencyRows.COLUMNS, ClassDependencyRows.rows(result)),
            Table("tangles.csv", TangleRows.COLUMNS, TangleRows.rows(result)),
            Table("tangle-members.csv", TangleMemberRows.COLUMNS, TangleMemberRows.rows(result)),
            Table("tangle-back-edges.csv", TangleBackEdgeRows.COLUMNS, TangleBackEdgeRows.rows(result)),
            Table("external-dependencies.csv", ExternalDependencyRows.COLUMNS, ExternalDependencyRows.rows(result)),
            Table("nodes.csv", NodeRows.COLUMNS, NodeRows.rows(result)),
            Table("synthetic-methods.csv", SyntheticMethodRows.COLUMNS, SyntheticMethodRows.rows(result)),
            Table("summary.csv", SummaryReport.COLUMNS, SummaryReport.rows(result))
        )
        val paths = tables.associate { it.file to writeTable(dir, it) }

        // The column descriptions of every table
        csvWriter().open(File(dir, LEGEND_FILE).absolutePath) {
            writeRow(ReportLegend.CSV_COLUMNS.map { it.first })
            ReportLegend.csvRows().forEach { writeRow(it) }
        }

        val packageCyclesPath = File(dir, "package-cycles.txt").absolutePath
        val classCyclesPath = File(dir, "class-cycles.txt").absolutePath
        writePackageCyclesToFile(result, packageCyclesPath)
        writeClassCyclesToFile(result, classCyclesPath)

        return CsvExportResult(
            paths.getValue("packages.csv"),
            paths.getValue("classes.csv"),
            paths.getValue("methods.csv"),
            packageCyclesPath,
            classCyclesPath
        )
    }

    /** A CSV file: its columns (header and description) and the rows under them. */
    private class Table(val file: String, val columns: List<Pair<String, String>>, val rows: List<List<Any>>)

    /** Writes the header row and the rows of [table] and returns the path of the file. */
    private fun writeTable(dir: File, table: Table): String {
        val path = File(dir, table.file).absolutePath
        csvWriter().open(path) {
            writeRow(table.columns.map { it.first })
            table.rows.forEach { row -> writeRow(row.map(::csvValue)) }
        }
        return path
    }

    /** A ratio is written with three decimals, empty when undefined; everything else as it is. */
    private fun csvValue(value: Any): Any = if (value is Double) MetricText.format(value) else value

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
