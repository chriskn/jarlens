package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.json.JsonDocuments
import com.github.chriskn.jarlens.export.json.JsonTable
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.VIOLATIONS_COLUMN
import com.github.chriskn.jarlens.export.table.row.ViolationCounts

/**
 * The report tables of packages, classes and methods carry the violations of a place per severity next to the total
 * (`Violations Critical`, `High`, `Medium`, `Low`), so a table shows where the serious ones are. The CSV, Excel and
 * JSON tables keep their columns; only the report adds these four.
 */
internal object SeverityColumns {
    private val SEVERITIES = listOf("Critical", "High", "Medium", "Low")

    /** Header and description of the four columns, in the order of the severities. */
    val COLUMNS: List<Pair<String, String>> = SEVERITIES.map { severity ->
        "Violations $severity" to "Number of the violations of the column Violations that have the severity " +
            severity.uppercase()
    }

    /** The columns of a table with the severity columns behind the total; other tables stay as they are. */
    fun withSeverities(file: String, columns: List<Pair<String, String>>): List<Pair<String, String>> =
        if (file in FILES) {
            val at = columns.indexOfFirst { it.first == VIOLATIONS_COLUMN.first } + 1
            columns.take(at) + COLUMNS + columns.drop(at)
        } else {
            columns
        }

    /** The documents of the result with `packages`, `classes` and (for the shards) the methods extended. */
    fun documents(result: AnalysisResult.Success): List<JsonDocuments.Document> =
        JsonDocuments.of(result).map { document ->
            when (document.name) {
                "packages" -> table("packages", "packages", PackageRows.HEADERS, packages(result))
                "classes" -> table("classes", "classes", ClassRows.HEADERS, classes(result))
                else -> document
            }
        }

    val PACKAGE_HEADERS: List<String> = headers(PackageRows.HEADERS)
    val CLASS_HEADERS: List<String> = headers(ClassRows.HEADERS)
    val METHOD_HEADERS: List<String> = headers(MethodRows.HEADERS)

    fun packages(result: AnalysisResult.Success): List<List<Any>> {
        val counts = ViolationCounts.of(result)
        return extend(PackageRows.HEADERS, PackageRows.rows(result)) { counts.rowOfPackage(it[0] as String) }
    }

    fun classes(result: AnalysisResult.Success): List<List<Any>> {
        val counts = ViolationCounts.of(result)
        return extend(ClassRows.HEADERS, ClassRows.rows(result)) { counts.rowOfClass(it[0] as String) }
    }

    fun methods(result: AnalysisResult.Success): List<List<Any>> {
        val counts = ViolationCounts.of(result)
        val declaring = MethodRows.HEADERS.indexOf("Declaring Class")
        return extend(MethodRows.HEADERS, MethodRows.rows(result)) {
            val owner = it[CLASS] as String
            counts.rowOfMethod(owner, it[NAME] as String, it[DESCRIPTOR] as String, it[declaring] as String)
        }
    }

    // the first of the counts of a place is its total, which the table has already
    private const val TOTAL = 1

    // the first columns of a method row: package, class, method, descriptor
    private const val CLASS = 1
    private const val NAME = 2
    private const val DESCRIPTOR = 3

    private val FILES = setOf("packages", "classes", "methods")

    private fun table(name: String, key: String, headers: List<String>, rows: List<List<Any>>) =
        JsonDocuments.Document(name) { JsonTable.write(it, key, headers(headers), rows) }

    private fun headers(base: List<String>): List<String> {
        val at = base.indexOf(VIOLATIONS_COLUMN.first) + 1
        return base.take(at) + COLUMNS.map { it.first } + base.drop(at)
    }

    /** Each row with the four severity counts behind its total of violations. */
    private fun extend(
        base: List<String>,
        rows: List<List<Any>>,
        counts: (List<Any>) -> List<Int>
    ): List<List<Any>> {
        val at = base.indexOf(VIOLATIONS_COLUMN.first) + 1
        return rows.map { row -> row.take(at) + counts(row).drop(TOTAL) + row.drop(at) }
    }
}
