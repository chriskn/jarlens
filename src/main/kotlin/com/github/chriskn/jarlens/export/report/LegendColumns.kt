package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.Step
import com.github.chriskn.jarlens.model.thresholds.ThresholdColor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The columns of one table in `legend.js`, with what the model says about each metric. */
internal object LegendColumns {
    /** The columns of [file] (the severity columns of the report included) as JSON objects. */
    fun of(result: AnalysisResult.Success, file: String, columns: List<Pair<String, String>>): List<JsonElement> =
        SeverityColumns.withSeverities(file, columns).map { (header, description) ->
            json(result, file, header, description)
        }

    private val LEVELS = mapOf(
        "packages" to MetricLevel.PACKAGE,
        "classes" to MetricLevel.CLASS,
        "methods" to MetricLevel.METHOD
    )

    /**
     * One column: its `key`, its `label` (the column name of the metric in the model, else the header), for a short
     * name its `shortLabel`, the `description`, and for a metric with colour steps `colors`, the steps the values of
     * the table are coloured by.
     */
    fun json(
        result: AnalysisResult.Success,
        file: String,
        header: String,
        description: String
    ): JsonObject {
        val metric = LEVELS[file]?.let { level ->
            MetricMetadata.entries.firstOrNull { it.level == level && it.columnName == header }
        }
        val fields = linkedMapOf<String, JsonElement>(
            "key" to JsonPrimitive(SummaryReport.camel(header)),
            "label" to JsonPrimitive(metric?.columnName ?: severityLabel(header) ?: header),
            "description" to JsonPrimitive(description)
        )
        metric?.shortName?.let { fields["shortLabel"] = JsonPrimitive(it) }
        val steps = metric?.let { result.thresholds[it.id]?.colors?.steps }.orEmpty()
        if (steps.isNotEmpty()) {
            fields["colors"] = JsonArray(steps.map { step -> colorStep(step) })
        }
        return JsonObject(fields)
    }

    /** `Violations Critical` is shown as `Critical Violations`. */
    private fun severityLabel(header: String): String? =
        header.removePrefix("Violations ").takeIf { it != header }?.let { "$it Violations" }

    /** `{ op, value, color }` (`from` and `to` for a range): the colour of the values the condition holds for. */
    private fun colorStep(step: Step<ThresholdColor>): JsonObject {
        val fields = linkedMapOf<String, JsonElement>()
        when (val condition = step.condition) {
            is Condition.GreaterThan -> fields.op("gt", condition.limit)
            is Condition.GreaterOrEqual -> fields.op("gte", condition.limit)
            is Condition.LessThan -> fields.op("lt", condition.limit)
            is Condition.LessOrEqual -> fields.op("lte", condition.limit)
            is Condition.Equals -> fields.op("eq", condition.expected)
            is Condition.Between -> {
                fields["op"] = JsonPrimitive("between")
                fields["from"] = JsonPrimitive(condition.from)
                fields["to"] = JsonPrimitive(condition.to)
            }
            Condition.Else -> fields["op"] = JsonPrimitive("else")
        }
        fields["color"] = JsonPrimitive(step.outcome.name)
        return JsonObject(fields)
    }

    private fun MutableMap<String, JsonElement>.op(name: String, value: Double) {
        this["op"] = JsonPrimitive(name)
        this["value"] = JsonPrimitive(value)
    }
}
