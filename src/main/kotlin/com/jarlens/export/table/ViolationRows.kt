package com.jarlens.export.table

import com.jarlens.model.AnalysisResult
import com.jarlens.model.findings.Violation
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One row per violation for violations.csv, the Excel "Violations" sheet and violations.json. Defines columns and
 * values once, so the formats stay identical.
 */
internal object ViolationRows {
    /** Column header to description, in output order. Descriptions feed metrics-legend.csv and Excel comments. */
    val COLUMNS: List<Pair<String, String>> = listOf(
        "ID" to "Identifier of the violation, such as GOD_CLASS_001",
        "Type" to "What was found: GOD_CLASS, HIGH_COMPLEXITY_METHOD, LOW_COHESION_CLASS, CIRCULAR_DEPENDENCY, " +
            "UNSTABLE_PACKAGE, HIGH_COUPLING_CLASS or HIGH_COUPLING_PACKAGE",
        "Severity" to "CRITICAL, HIGH, MEDIUM or LOW, from the thresholds",
        "Category" to "STRUCTURAL, COUPLING, COMPLEXITY or COHESION",
        "Package" to "Package of the finding; for a cycle, its first package",
        "Class" to "Fully qualified class name; empty for package violations",
        "Method" to "Method name; empty for class and package violations",
        "Descriptor" to "JVM descriptor of the method (tells overloads apart); empty for other violations",
        "Declaring Class" to "Class the method was compiled into (tells merged methods apart); " +
            "empty for other violations",
        "Class Kind" to "Kind of the class (FileFacade, DataClass, ...); empty for package violations",
        "Metric" to "Name of the metric that is out of range, such as WMC",
        "Value" to "The value of the metric",
        "Threshold" to "The limit of the metric that the value breaks",
        "Unit" to "Unit of the value, if it has one",
        "Title" to "One-line summary of the finding",
        "Cycle" to "The packages of a circular dependency as a closed path (the first package is repeated at the " +
            "end), joined with \" -> \"; empty for other violations"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The violations of the result, in the order of the catalog (by category, then as detected). */
    fun violations(result: AnalysisResult.Success): List<Violation> = result.violations.byCategory.values.flatten()

    /** Values in [COLUMNS] order; Strings, with "" for what a violation does not have. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> = violations(result).map { v ->
        listOf(
            v.id,
            v.type.name,
            v.severity.name,
            v.category.name,
            v.location.`package`,
            v.location.`class`.orEmpty(),
            v.location.method.orEmpty(),
            v.location.descriptor.orEmpty(),
            v.location.declaringClass.orEmpty(),
            v.location.classKind.orEmpty(),
            v.metric.name,
            MetricText.number(v.metric.value),
            MetricText.number(v.metric.threshold),
            v.metric.unit.orEmpty(),
            v.title,
            v.cycle.joinToString(" -> ")
        )
    }

    /** `{ "schemaVersion": 1, "violations": [ ... ] }`; absent parts are null, values are numbers. */
    fun json(result: AnalysisResult.Success): JsonObject = JsonObject(
        mapOf(
            "schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION),
            "violations" to JsonArray(
                violations(result).map { v ->
                    JsonObject(
                        linkedMapOf(
                            "id" to JsonPrimitive(v.id),
                            "type" to JsonPrimitive(v.type.name),
                            "severity" to JsonPrimitive(v.severity.name),
                            "category" to JsonPrimitive(v.category.name),
                            "package" to JsonPrimitive(v.location.`package`),
                            "class" to text(v.location.`class`),
                            "method" to text(v.location.method),
                            "descriptor" to text(v.location.descriptor),
                            "declaringClass" to text(v.location.declaringClass),
                            "classKind" to text(v.location.classKind),
                            "metric" to JsonPrimitive(v.metric.name),
                            "value" to JsonPrimitive(v.metric.value),
                            "threshold" to JsonPrimitive(v.metric.threshold),
                            "unit" to text(v.metric.unit),
                            "title" to JsonPrimitive(v.title),
                            "cycle" to cycle(v.cycle)
                        )
                    )
                }
            )
        )
    )

    private fun text(value: String?): JsonElement = value?.let { JsonPrimitive(it) } ?: JsonNull

    /** The path as an array of package names; null for a violation that is no cycle. */
    private fun cycle(path: List<String>): JsonElement =
        if (path.isEmpty()) JsonNull else JsonArray(path.map { JsonPrimitive(it) })
}
