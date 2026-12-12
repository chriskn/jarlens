package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.MetricText
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.model.findings.HealthInput
import com.github.chriskn.jarlens.model.findings.HealthScores
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.Step
import com.github.chriskn.jarlens.model.thresholds.StepRule
import com.github.chriskn.jarlens.model.thresholds.describe
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The scoring page of the report: for each of the four health scores its inputs with the measured value, the points
 * and the bands of the thresholds in effect (the matched one marked), then the grade bands. The inputs come from the
 * health calculator, so the page shows the numbers the scores were made of.
 *
 * ```
 * { "schemaVersion", "overall": { "id", "score", "grade", "formula" }, "gradeBands": [ { "rule", "label" } ],
 *   "components": [ { "id", "title", "score", "grade", "maxPoints",
 *     "inputs": [ { "id", "title", "note" (null if none), "value", "points", "maxPoints", "matched",
 *       "bands": [ { "rule", "points" } ] } ] } ] }
 * ```
 */
internal object ScoringDocument {
    private const val UNDEFINED = "undefined"
    private const val OVERALL = "overallHealth"

    private val COMPONENT_TITLES = mapOf(
        HealthScores.COUPLING to "Coupling",
        HealthScores.COMPLEXITY to "Complexity",
        HealthScores.COHESION to "Cohesion",
        HealthScores.DESIGN to "Design quality"
    )

    private val INPUT_TITLES = mapOf(
        "jarAvgInstability" to "Average instability of the packages",
        "jarAvgCbo" to "Average CBO of the classes",
        "jarClassTanglePercent" to "Share of the classes that are in a class tangle (%)",
        "jarAvgWmc" to "Average WMC of the classes",
        "jarAvgMethodCc" to "Average cyclomatic complexity of the methods",
        "jarMaxWmc" to "Largest WMC of a class",
        "jarAvgLcom4" to "Average LCOM4 of the classes",
        "jarAvgPackageCohesion" to "Average relational cohesion of the packages",
        "jarPackageComponentPercent" to "Share of the packages that are in a package tangle (%)",
        "jarAvgDistance" to "Average distance of the packages from the main sequence"
    )

    // What an input does not count, shown under its title
    private val INPUT_NOTES = mapOf(
        "jarClassTanglePercent" to
            "A tangle of an outer class with its own nested classes is not counted: it is no real cycle.",
        "jarPackageComponentPercent" to
            "A tangle of a package with its own sub-packages is not counted: it is no real cycle."
    )

    fun json(result: AnalysisResult.Success): JsonObject {
        val health = result.health
        val scores = mapOf(
            HealthScores.COUPLING to health.couplingHealth,
            HealthScores.COMPLEXITY to health.complexityHealth,
            HealthScores.COHESION to health.cohesionHealth,
            HealthScores.DESIGN to health.designQualityHealth
        )
        val inputs = health.inputs
        return JsonObject(
            linkedMapOf(
                "schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION),
                "overall" to JsonObject(
                    linkedMapOf(
                        "id" to JsonPrimitive(OVERALL),
                        "score" to JsonPrimitive(health.overallHealth),
                        "grade" to grade(result, OVERALL, health.overallHealth),
                        "formula" to JsonPrimitive("the average of the four health scores")
                    )
                ),
                "gradeBands" to JsonArray(
                    steps(result, OVERALL).map { band(it.condition, it.outcome) }
                ),
                "components" to JsonArray(
                    inputs.map { (id, list) -> component(result, id, scores.getValue(id), list) }
                )
            )
        )
    }

    private fun component(
        result: AnalysisResult.Success,
        id: String,
        score: Int,
        inputs: List<HealthInput>
    ): JsonObject {
        val rows = inputs.map { input(result, it) }
        return JsonObject(
            linkedMapOf(
                "id" to JsonPrimitive(id),
                "title" to JsonPrimitive(COMPONENT_TITLES.getValue(id)),
                "score" to JsonPrimitive(score),
                "grade" to grade(result, id, score),
                "maxPoints" to JsonPrimitive(rows.sumOf { it.maxPoints }),
                "inputs" to JsonArray(rows.map { it.json })
            )
        )
    }

    private class InputRow(val json: JsonObject, val maxPoints: Int)

    private fun input(result: AnalysisResult.Success, input: HealthInput): InputRow {
        val rule = checkNotNull(result.thresholds[input.id]?.healthPoints) { "No health points for ${input.id}" }
        val bands = bands(rule)
        val matched = if (input.value.isNaN()) {
            bands.indexOfFirst { it.rule == UNDEFINED }
        } else {
            bands.indexOfFirst { it.condition?.test(input.value) == true }
        }
        val maxPoints = bands.maxOf { it.points }
        return InputRow(
            JsonObject(
                linkedMapOf(
                    "id" to JsonPrimitive(input.id),
                    "title" to JsonPrimitive(INPUT_TITLES.getValue(input.id)),
                    "note" to (INPUT_NOTES[input.id]?.let(::JsonPrimitive) ?: JsonNull),
                    "value" to MetricText.json(input.value),
                    "points" to JsonPrimitive(bands[matched].points),
                    "maxPoints" to JsonPrimitive(maxPoints),
                    "matched" to JsonPrimitive(matched),
                    "bands" to JsonArray(
                        bands.map { band ->
                            JsonObject(
                                linkedMapOf("rule" to JsonPrimitive(band.rule), "points" to JsonPrimitive(band.points))
                            )
                        }
                    )
                )
            ),
            maxPoints
        )
    }

    /** One band of a points rule: the condition (null for the one that takes an undefined value), text and points. */
    private class Band(val condition: Condition?, val rule: String, val points: Int)

    /** The bands in the order of the rule: the one for an undefined value first, then the steps. */
    private fun bands(rule: StepRule<Int>): List<Band> =
        listOfNotNull(rule.missing?.let { Band(null, UNDEFINED, it) }) +
            rule.steps.map { Band(it.condition, text(it.condition), it.outcome) }

    private fun grade(result: AnalysisResult.Success, id: String, score: Int): JsonElement =
        result.thresholds.evaluate(id, score.toDouble()).classification?.let(::JsonPrimitive) ?: JsonNull

    private fun steps(result: AnalysisResult.Success, id: String): List<Step<String>> =
        result.thresholds[id]?.classification?.steps.orEmpty()

    private fun band(condition: Condition, label: String) =
        JsonObject(linkedMapOf("rule" to JsonPrimitive(text(condition)), "label" to JsonPrimitive(label)))

    /** The rule text of a condition as the thresholds file writes it: `else` for the last step. */
    fun text(condition: Condition): String =
        if (condition is Condition.Else) "else" else condition.describe()
}
