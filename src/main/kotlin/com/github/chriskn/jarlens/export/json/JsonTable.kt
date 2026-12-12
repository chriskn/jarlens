package com.github.chriskn.jarlens.export.json

import com.github.chriskn.jarlens.export.table.MetricText
import com.github.chriskn.jarlens.export.table.SummaryReport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.Writer

/**
 * One table of rows as JSON: `{ "schemaVersion": 1, "<key>": [` and one object per line, so a large JAR is not held
 * in memory twice. Every writer of a table calls [write] with its own [Writer], so a table has one mapping of a row.
 */
internal object JsonTable {
    private val compact = Json

    /** One array of rows under [key], with the columns [headers]. */
    class Table(val key: String, val headers: List<String>, val rows: List<List<Any>>)

    /** Writes the whole object, closing newline included; the keys are the camel-case names of [headers]. */
    fun write(out: Writer, key: String, headers: List<String>, rows: List<List<Any>>) {
        writeAll(out, listOf(Table(key, headers, rows)))
    }

    /** Several arrays in one object, in the order given, each written as [write] writes its one. */
    fun writeAll(out: Writer, tables: List<Table>) {
        out.write("{\n  \"schemaVersion\": ${SummaryReport.SCHEMA_VERSION}")
        tables.forEach { table ->
            val keys = table.headers.map { SummaryReport.camel(it) }
            check(keys.toSet().size == keys.size) { "Two columns of ${table.key} have the same JSON name: $keys" }
            out.write(",\n  \"${table.key}\": [")
            table.rows.forEachIndexed { index, row ->
                out.write(if (index == 0) "\n    " else ",\n    ")
                writeRow(out, keys, row)
            }
            out.write(if (table.rows.isEmpty()) "]" else "\n  ]")
        }
        out.write("\n}\n")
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
}
