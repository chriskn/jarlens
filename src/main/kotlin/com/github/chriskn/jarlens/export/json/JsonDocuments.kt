package com.github.chriskn.jarlens.export.json

import com.github.chriskn.jarlens.analysis.AnalysisResult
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
import java.io.Writer

/**
 * The JSON documents of a result, defined once: [JsonReportWriter] writes each as `<name>.json`, the report data
 * writer wraps the same text in a script. Every document starts with its `schemaVersion`; the tables carry every
 * column of their CSV under the camel-case name of the column, with numbers as numbers, ratios rounded to three
 * decimals, and an undefined ratio as null.
 */
internal object JsonDocuments {
    /** One JSON file of the report: its name without extension and the function that writes its content. */
    class Document(val name: String, val write: (Writer) -> Unit)

    private val pretty = Json { prettyPrint = true }
    private val compact = Json

    /** The documents in the order the CLI lists their files. */
    fun of(result: AnalysisResult.Success): List<Document> = listOf(
        Document("summary") { writeSummary(it, SummaryReport.json(result)) },
        Document("violations") { writeObject(it, ViolationRows.json(result)) },
        table("packages", "packages", PackageRows.HEADERS) { PackageRows.rows(result) },
        table("classes", "classes", ClassRows.HEADERS) { ClassRows.rows(result) },
        table("methods", "methods", MethodRows.HEADERS) { MethodRows.rows(result) },
        table("package-dependencies", "dependencies", PackageDependencyRows.HEADERS) {
            PackageDependencyRows.rows(result)
        },
        table("class-dependencies", "dependencies", ClassDependencyRows.HEADERS) { ClassDependencyRows.rows(result) },
        Document("tangles") { writeObject(it, CycleComponentRows.json(result)) },
        table("tangle-members", "tangleMembers", CycleMemberRows.HEADERS) { CycleMemberRows.rows(result) },
        table("tangle-back-edges", "tangleBackEdges", CycleBackEdgeRows.HEADERS) { CycleBackEdgeRows.rows(result) },
        table("external-dependencies", "dependencies", ExternalDependencyRows.HEADERS) {
            ExternalDependencyRows.rows(result)
        },
        table("nodes", "nodes", NodeRows.HEADERS) { NodeRows.rows(result) },
        table("synthetic-methods", "methods", SyntheticMethodRows.HEADERS) { SyntheticMethodRows.rows(result) }
    )

    private fun table(name: String, key: String, headers: List<String>, rows: () -> List<List<Any>>) =
        Document(name) { JsonTable.write(it, key, headers, rows()) }

    private fun writeObject(out: Writer, content: JsonObject) {
        out.write(pretty.encodeToString(JsonObject.serializer(), content))
    }

    /**
     * summary: the scalar sections are indented as usual; a ranked list has one compact object per line, so the
     * file stays under 50 KB with up to 25 review candidates of each group on a large JAR.
     */
    private fun writeSummary(out: Writer, content: JsonObject) {
        out.write("{\n")
        content.entries.forEachIndexed { index, (key, value) ->
            out.write("  ${compact.encodeToString(JsonElement.serializer(), JsonPrimitive(key))}: ")
            out.write(if (value is JsonArray) rankedRows(value) else indented(value))
            out.write(if (index < content.size - 1) ",\n" else "\n")
        }
        out.write("}\n")
    }

    private fun rankedRows(rows: JsonArray): String =
        if (rows.isEmpty()) {
            "[]"
        } else {
            rows.joinToString(",\n", "[\n", "\n  ]") { "    " + compact.encodeToString(JsonElement.serializer(), it) }
        }

    private fun indented(value: JsonElement): String =
        pretty.encodeToString(JsonElement.serializer(), value).replace("\n", "\n  ")
}
