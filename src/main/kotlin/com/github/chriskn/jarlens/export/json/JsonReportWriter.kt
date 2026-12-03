package com.github.chriskn.jarlens.export.json

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.ReportWriter
import com.github.chriskn.jarlens.export.table.MetricText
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.Writer

/**
 * The JSON reports: `summary.json`, `violations.json`, the entity files `packages.json`, `classes.json` and
 * `methods.json`, and the dependency files `package-dependencies.json` and `class-dependencies.json`. Every file starts
 * with its `schemaVersion`. The entity and dependency files carry every column of their CSV under the camel-case name
 * of the column, with numbers as numbers, ratios rounded to three decimals, and an undefined ratio as null.
 */
class JsonReportWriter : ReportWriter {
    private val json = Json { prettyPrint = true }
    private val compact = Json

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        writeSummary(outputDir, SummaryReport.json(result))
        write(outputDir, "violations.json", ViolationRows.json(result))
        write(outputDir, "cycle-components.json", CycleComponentRows.json(result))
        writeTable(outputDir, "packages", "packages", PackageRows.HEADERS, PackageRows.rows(result))
        writeTable(outputDir, "classes", "classes", ClassRows.HEADERS, ClassRows.rows(result))
        writeTable(outputDir, "methods", "methods", MethodRows.HEADERS, MethodRows.rows(result))
        writeTable(
            outputDir,
            "package-dependencies",
            "dependencies",
            PackageDependencyRows.HEADERS,
            PackageDependencyRows.rows(result)
        )
        writeTable(
            outputDir,
            "class-dependencies",
            "dependencies",
            ClassDependencyRows.HEADERS,
            ClassDependencyRows.rows(result)
        )
        writeTable(outputDir, "cycle-members", "members", CycleMemberRows.HEADERS, CycleMemberRows.rows(result))
        writeTable(
            outputDir,
            "cycle-back-edges",
            "backEdges",
            CycleBackEdgeRows.HEADERS,
            CycleBackEdgeRows.rows(result)
        )
        writeTable(
            outputDir,
            "external-dependencies",
            "dependencies",
            ExternalDependencyRows.HEADERS,
            ExternalDependencyRows.rows(result)
        )
        writeTable(outputDir, "nodes", "nodes", NodeRows.HEADERS, NodeRows.rows(result))
        writeTable(
            outputDir,
            "synthetic-methods",
            "methods",
            SyntheticMethodRows.HEADERS,
            SyntheticMethodRows.rows(result)
        )
        return FILES
    }

    /**
     * summary.json: the scalar sections are indented as usual; a ranked list has one compact object per line, so the
     * file stays under 50 KB with up to 25 review candidates of each group on a large JAR.
     */
    private fun writeSummary(dir: File, content: JsonObject) {
        File(dir, "summary.json").bufferedWriter(Charsets.UTF_8).use { out ->
            out.write("{\n")
            content.entries.forEachIndexed { index, (key, value) ->
                out.write("  ${compact.encodeToString(JsonElement.serializer(), JsonPrimitive(key))}: ")
                out.write(if (value is JsonArray) rankedRows(value) else indented(value))
                out.write(if (index < content.size - 1) ",\n" else "\n")
            }
            out.write("}\n")
        }
    }

    private fun rankedRows(rows: JsonArray): String =
        if (rows.isEmpty()) {
            "[]"
        } else {
            rows.joinToString(",\n", "[\n", "\n  ]") { "    " + compact.encodeToString(JsonElement.serializer(), it) }
        }

    private fun indented(value: JsonElement): String =
        json.encodeToString(JsonElement.serializer(), value).replace("\n", "\n  ")
    private fun write(dir: File, name: String, content: JsonObject) {
        File(dir, name).writeText(json.encodeToString(JsonObject.serializer(), content), Charsets.UTF_8)
    }

    /** `{ "schemaVersion": 1, "<key>": [` and one object per line, so a large JAR is not held in memory twice. */
    private fun writeTable(dir: File, file: String, key: String, headers: List<String>, rows: List<List<Any>>) {
        val keys = headers.map { SummaryReport.camel(it) }
        check(keys.toSet().size == keys.size) { "Two columns of $file have the same JSON name: $keys" }
        File(dir, "$file.json").bufferedWriter(Charsets.UTF_8).use { out ->
            out.write("{\n  \"schemaVersion\": ${SummaryReport.SCHEMA_VERSION},\n  \"$key\": [")
            rows.forEachIndexed { index, row ->
                out.write(if (index == 0) "\n    " else ",\n    ")
                writeRow(out, keys, row)
            }
            out.write(if (rows.isEmpty()) "]\n}\n" else "\n  ]\n}\n")
        }
    }

    private fun writeRow(out: Writer, keys: List<String>, row: List<Any>) {
        val entries = LinkedHashMap<String, JsonElement>(keys.size * 2)
        keys.forEachIndexed { i, key -> entries[key] = value(row[i]) }
        out.write(compact.encodeToString(JsonObject.serializer(), JsonObject(entries)))
    }

    private fun value(cell: Any): JsonElement = when {
        cell is Double -> MetricText.json(cell)
        cell is Number -> JsonPrimitive(cell)
        cell is Boolean -> JsonPrimitive(cell)
        else -> JsonPrimitive(cell.toString())
    }

    private companion object {
        val FILES = listOf(
            "summary.json",
            "violations.json",
            "packages.json",
            "classes.json",
            "methods.json",
            "package-dependencies.json",
            "class-dependencies.json",
            "cycle-components.json",
            "cycle-members.json",
            "cycle-back-edges.json",
            "external-dependencies.json",
            "nodes.json",
            "synthetic-methods.json"
        )
    }
}
