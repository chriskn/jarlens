package com.github.chriskn.jarlens.export.table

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

/**
 * The legend of the reports: the description of every column of the tables, defined once. `metrics-legend.csv` lists
 * them under the file name, the sheet `Legend` of the workbook under the name of the sheet.
 */
internal object ReportLegend {
    /** The columns of one table: the CSV file, the Excel sheet it is on, and the columns with their descriptions. */
    class Entry(val file: String, val sheet: String, val columns: List<Pair<String, String>>)

    val ENTRIES: List<Entry> = listOf(
        Entry("packages.csv", "Packages", PackageRows.COLUMNS),
        Entry("classes.csv", "Classes", ClassRows.COLUMNS),
        Entry("methods.csv", "Methods", MethodRows.COLUMNS),
        Entry("violations.csv", "Violations", ViolationRows.COLUMNS),
        Entry("package-dependencies.csv", "Package Dependencies", PackageDependencyRows.COLUMNS),
        Entry("class-dependencies.csv", "Class Dependencies", ClassDependencyRows.COLUMNS),
        Entry("cycle-components.csv", CycleComponentRows.SHEET, CycleComponentRows.COLUMNS),
        Entry("cycle-members.csv", CycleMemberRows.SHEET, CycleMemberRows.COLUMNS),
        Entry("cycle-back-edges.csv", CycleBackEdgeRows.SHEET, CycleBackEdgeRows.COLUMNS),
        Entry("external-dependencies.csv", ExternalDependencyRows.SHEET, ExternalDependencyRows.COLUMNS),
        Entry("nodes.csv", NodeRows.SHEET, NodeRows.COLUMNS),
        Entry("synthetic-methods.csv", SyntheticMethodRows.SHEET, SyntheticMethodRows.COLUMNS),
        Entry("summary.csv", "Overview", SummaryReport.COLUMNS + SummaryReport.DISTRIBUTION_COLUMNS)
    )

    const val SHEET = "Legend"

    /** The columns of `metrics-legend.csv`. */
    val CSV_COLUMNS: List<Pair<String, String>> = listOf(
        "File" to "The CSV file the column belongs to",
        "Column" to "Name of the column",
        "Description" to "What the column holds"
    )

    /** The columns of the sheet `Legend`. */
    val EXCEL_COLUMNS: List<Pair<String, String>> = listOf(
        "Sheet" to "The sheet of the workbook the column belongs to",
        "Column" to "Name of the column",
        "Description" to "What the column holds"
    )

    /** One row per column: the file, the column and its description. */
    fun csvRows(): List<List<String>> = rows { it.file }

    /** One row per column: the sheet, the column and its description. */
    fun excelRows(): List<List<String>> = rows { it.sheet }

    private fun rows(owner: (Entry) -> String): List<List<String>> =
        ENTRIES.flatMap { entry ->
            entry.columns.map { (column, description) ->
                listOf(
                    owner(entry),
                    column,
                    description
                )
            }
        }
}
