package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.ReportLegend
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.chriskn.jarlens.model.metrics.MetricCategory
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The legend of the report, `legend.js`:
 * - `files`: the description of every column of the listed tables, from [ReportLegend];
 * - `groups`: the groups of the columns menu of the grids, `[name, [keys]]` per table: the metric columns by the
 *   category of the registry, the others as identity or properties; the violations grid has fixed groups;
 * - `thresholds`: the acceptable range of every metric that has one, with the severity steps outside it;
 * - `rules`: the other settings of the thresholds in effect (suppression, review candidates, distributions).
 */
internal object LegendDocument {
    private const val IDENTITY = "Identity"
    private const val PROPERTIES = "Properties"
    private const val STRUCTURE = "Structure"
    private const val COMPONENT = "Component"

    // The page adds this column to its own group of findings
    private const val FINDINGS = "Violations"

    private val IDENTITY_COLUMNS = setOf("Package", "Class", "Method", "Descriptor", "Declaring Class", "Source File")

    private val VIOLATION_GROUPS = listOf(
        IDENTITY to listOf("ID", "Type", "Severity", "Category"),
        "Location" to listOf("Package", "Class", "Method", "Descriptor", "Declaring Class", "Class Kind"),
        "Metric" to listOf("Metric", "Value", "Threshold", "Unit")
    )

    fun json(result: AnalysisResult.Success, files: List<String>): JsonObject = JsonObject(
        linkedMapOf(
            "schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION),
            "files" to JsonArray(
                ReportLegend.ENTRIES
                    .filter { it.file.removeSuffix(".csv") in files && it.file != "summary.csv" }
                    .map { entry ->
                        JsonObject(
                            linkedMapOf(
                                "file" to JsonPrimitive(entry.file.removeSuffix(".csv")),
                                "columns" to JsonArray(
                                    entry.columns.map { (column, description) ->
                                        JsonObject(
                                            linkedMapOf(
                                                "key" to JsonPrimitive(SummaryReport.camel(column)),
                                                "description" to JsonPrimitive(description)
                                            )
                                        )
                                    }
                                )
                            )
                        )
                    }
            ),
            "groups" to JsonObject(
                linkedMapOf(
                    "packages" to groupsOf(PackageRows.HEADERS, MetricLevel.PACKAGE),
                    "classes" to groupsOf(ClassRows.HEADERS, MetricLevel.CLASS),
                    "methods" to groupsOf(MethodRows.HEADERS, MetricLevel.METHOD),
                    "violations" to violationGroups()
                )
            ),
            "thresholds" to JsonArray(limits(result)),
            "rules" to JsonArray(rules(result))
        )
    )

    /** The groups of a metric table: identity, the categories in the order of the registry, then the rest. */
    private fun groupsOf(headers: List<String>, level: MetricLevel): JsonElement {
        val categoryOf = MetricMetadata.entries.filter { it.level == level }.associate { it.csvHeader to it.category }
        val groups = linkedMapOf<String, MutableList<String>>()
        headers.filter { it != FINDINGS }.forEach { header ->
            val name = when {
                header in IDENTITY_COLUMNS -> IDENTITY
                header == COMPONENT -> STRUCTURE
                else -> categoryOf[header]?.let(::label) ?: PROPERTIES
            }
            groups.getOrPut(name) { mutableListOf() }.add(SummaryReport.camel(header))
        }
        val order = listOf(IDENTITY) + MetricCategory.entries.filter { it != MetricCategory.HEALTH }.map(::label) +
            PROPERTIES
        return JsonArray(order.distinct().filter { it in groups }.map { group(it, groups.getValue(it)) })
    }

    /** The fixed groups of the violations grid; what no group names goes to Details. */
    private fun violationGroups(): JsonElement {
        val named = VIOLATION_GROUPS.flatMap { it.second }.toSet()
        val groups = VIOLATION_GROUPS + ("Details" to ViolationRows.HEADERS.filter { it !in named })
        return JsonArray(groups.map { (name, headers) -> group(name, headers.map(SummaryReport::camel)) })
    }

    private fun group(name: String, keys: List<String>) =
        JsonArray(listOf(JsonPrimitive(name), JsonArray(keys.map(::JsonPrimitive))))

    private fun label(category: MetricCategory) = category.name.lowercase().replaceFirstChar { it.uppercase() }

    /** `{ metric, acceptable, severity }`: the severity steps read like `> 200: CRITICAL; > 100: HIGH`. */
    private fun limits(result: AnalysisResult.Success): List<JsonElement> {
        val names = MetricMetadata.entries.associate { it.id to it.csvHeader }
        return result.report.provenance.thresholds.mapNotNull { entry ->
            names[entry.id]?.let { name ->
                val severity = result.thresholds[entry.id]?.severity?.steps.orEmpty()
                    .joinToString("; ") { "${ScoringDocument.text(it.condition)}: ${it.outcome}" }
                JsonObject(
                    linkedMapOf(
                        "metric" to JsonPrimitive(name),
                        "acceptable" to JsonPrimitive(entry.acceptable),
                        "severity" to JsonPrimitive(severity)
                    )
                )
            }
        }
    }

    /** `{ id, text }` for every setting of the thresholds that is no metric limit. */
    private fun rules(result: AnalysisResult.Success): List<JsonElement> {
        val metrics = MetricMetadata.entries.map { it.id }.toSet()
        return result.report.provenance.thresholds.filter { it.id !in metrics }.map { entry ->
            JsonObject(linkedMapOf("id" to JsonPrimitive(entry.id), "text" to JsonPrimitive(entry.acceptable)))
        }
    }
}
