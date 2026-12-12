package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.export.json.JsonTable
import com.github.chriskn.jarlens.export.table.SummaryReport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.StringWriter

/**
 * The tables that are too big for one script (methods, class dependencies) as one script per package: the rows of
 * the package in `<folder>/<n>.js` (n = position of the package in packages.js), under the key `<folder>/<n>`. A
 * package whose rows would pass [maxChars] is split into parts `<n>-<part>`, so no script is bigger than the limit
 * (a single row excepted). A page reads the manifest `shards.js` to know which scripts to load for a package.
 */
internal class ShardWriter(private val dataDir: File, private val maxChars: Int = MAX_CHARS) {
    /** The scripts of one package: their keys and the number of rows in all of them. */
    class Shards(val packageName: String, val keys: List<String>, val rows: Int)

    /**
     * Writes the shards of one table. [rowsOfPackage] holds the rows of every package by position in [packages]
     * (packages without rows may be left out).
     */
    fun write(
        folder: String,
        key: String,
        headers: List<String>,
        packages: List<String>,
        rowsOfPackage: Map<Int, List<List<Any>>>
    ): List<Shards> =
        rowsOfPackage.entries.sortedBy { it.key }.filter { it.value.isNotEmpty() }.map { (index, rows) ->
            val texts = parts(key, headers, rows)
            val keys = texts.mapIndexed { part, text ->
                val name = if (texts.size == 1) "$folder/$index" else "$folder/$index-$part"
                ScriptFile.write(dataDir, name) { it.write(text) }
                name
            }
            Shards(packages[index], keys, rows.size)
        }

    /** Writes one script with several tables for the package at [index], as `<folder>/<index>`; never split. */
    fun writeTables(folder: String, index: Int, packageName: String, tables: List<JsonTable.Table>, rows: Int): Shards {
        val name = "$folder/$index"
        ScriptFile.write(dataDir, name) { JsonTable.writeAll(it, tables) }
        return Shards(packageName, listOf(name), rows)
    }

    /** Writes the manifest `shards.js`: per table the packages with their scripts and row counts. */
    fun writeManifest(tables: Map<String, List<Shards>>): String =
        ScriptFile.write(dataDir, MANIFEST) { out ->
            val content = JsonObject(
                linkedMapOf<String, JsonElement>("schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION))
                    .apply { tables.forEach { (table, shards) -> put(table, JsonArray(shards.map(::entry))) } }
            )
            out.write(Json.encodeToString(JsonObject.serializer(), content))
        }

    private fun entry(shards: Shards): JsonElement = JsonObject(
        mapOf(
            "package" to JsonPrimitive(shards.packageName),
            "rows" to JsonPrimitive(shards.rows),
            "keys" to JsonArray(shards.keys.map(::JsonPrimitive))
        )
    )

    private fun parts(key: String, headers: List<String>, rows: List<List<Any>>): List<String> {
        val text = StringWriter().also { JsonTable.write(it, key, headers, rows) }.toString()
        if (text.length <= maxChars || rows.size <= 1) return listOf(text)
        val half = rows.size / 2
        return parts(key, headers, rows.take(half)) + parts(key, headers, rows.drop(half))
    }

    companion object {
        const val MANIFEST = "shards"

        /** The most characters of one script; the pages parse a script in one go (26-01: 8 MB). */
        const val MAX_CHARS = 8_000_000
    }
}
