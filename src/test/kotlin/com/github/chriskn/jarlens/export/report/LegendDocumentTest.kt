package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The legend of the report: the column descriptions, the groups of the grids, the limits and the rules. */
class LegendDocumentTest : FunSpec({

    val result = anAnalysisResult(
        packages = listOf(aPackage("a", listOf(aClass("a.One", listOf(aMethod("m"))))))
    )
    val legend = LegendDocument.json(result, listOf("packages", "classes", "methods", "violations"))

    fun JsonObject.groups(file: String): Map<String, List<String>> =
        getValue("groups").jsonObject.getValue(file).jsonArray.associate { group ->
            val pair = group.jsonArray
            pair[0].jsonPrimitive.content to (pair[1] as JsonArray).map { it.jsonPrimitive.content }
        }

    fun keys(headers: List<String>) = headers.map(SummaryReport::camel)

    test("the schema version and the descriptions of the listed files are kept") {
        legend.getValue("schemaVersion").jsonPrimitive.content shouldBe SummaryReport.SCHEMA_VERSION.toString()
        legend.getValue("files").jsonArray.map { it.jsonObject.getValue("file").jsonPrimitive.content } shouldBe
            listOf("packages", "classes", "methods", "violations")
    }

    test("every column of a metric table is in exactly one group, except Violations, which the page adds") {
        mapOf(
            "packages" to PackageRows.HEADERS,
            "classes" to ClassRows.HEADERS,
            "methods" to MethodRows.HEADERS
        ).forEach { (file, headers) ->
            legend.groups(file).values.flatten() shouldContainExactlyInAnyOrder keys(headers - "Violations")
        }
    }

    test("metric columns are grouped by the category of the registry, identity first") {
        val classes = legend.groups("classes")

        classes.keys.first() shouldBe "Identity"
        classes.getValue("Identity") shouldContain "class"
        classes.getValue("Complexity") shouldContain "wmc"
        classes.getValue("Coupling") shouldContain "cbo"
        classes.getValue("Cohesion") shouldContain "lcom4"
        legend.groups("methods").getValue("Complexity") shouldContain "cyclomaticComplexity"
        legend.groups("packages").getValue("Coupling") shouldContain "instability"
    }

    test("the violations grid has fixed groups that hold every column") {
        val groups = legend.groups("violations")

        groups.keys.toList() shouldBe listOf("Identity", "Location", "Metric", "Details")
        groups.getValue("Identity") shouldBe keys(listOf("ID", "Type", "Severity", "Category"))
        groups.values.flatten() shouldContainExactlyInAnyOrder keys(ViolationRows.HEADERS)
    }

    fun JsonObject.column(file: String, key: String): JsonObject =
        getValue("files").jsonArray.map { it.jsonObject }.first { it.getValue("file").jsonPrimitive.content == file }
            .getValue(
                "columns"
            ).jsonArray.map { it.jsonObject }.first { it.getValue("key").jsonPrimitive.content == key }

    test("a metric column is labelled with the display name of the model, the others with their header") {
        legend.column("classes", "afferentCoupling").getValue("label").jsonPrimitive.content shouldBe "Ca"
        legend.column("classes", "efferentCoupling").getValue("label").jsonPrimitive.content shouldBe "Ce"
        legend.column("classes", "class").getValue("label").jsonPrimitive.content shouldBe "Class"
    }

    test("a metric with colour steps carries them, in the order the thresholds check them") {
        val steps = legend.column("classes", "wmc").getValue("colors").jsonArray.map { it.jsonObject }

        steps.map { it.getValue("color").jsonPrimitive.content } shouldBe listOf("HIGH", "MEDIUM", "LOW")
        steps.first().getValue("op").jsonPrimitive.content shouldBe "gt"
        steps.last().getValue("op").jsonPrimitive.content shouldBe "else"
    }

    test("packages, classes and methods list the violations per severity behind the total") {
        listOf("packages", "classes", "methods").forEach { file ->
            val keys = legend.getValue("files").jsonArray.map { it.jsonObject }
                .first { it.getValue("file").jsonPrimitive.content == file }
                .getValue("columns").jsonArray.map { it.jsonObject.getValue("key").jsonPrimitive.content }
            val at = keys.indexOf("violations")

            keys.subList(at, at + 5) shouldBe
                listOf("violations", "violationsCritical", "violationsHigh", "violationsMedium", "violationsLow")
        }
    }

    test("the limits are the acceptable ranges with their severity, by the name of the metric") {
        val limits = legend.getValue("thresholds").jsonArray.map { it.jsonObject }
        val wmc = limits.first { it.getValue("metric").jsonPrimitive.content == "WMC" }

        wmc.getValue("acceptable").jsonPrimitive.content shouldBe "<= 100"
        wmc.getValue("severity").jsonPrimitive.content.isNotBlank() shouldBe true
        limits.map { it.getValue("severity").jsonPrimitive.content }.none { "any" in it } shouldBe true
    }

    test("the rules are the suppression and review settings, by id") {
        val rules = legend.getValue("rules").jsonArray.map { it.jsonObject }

        rules.map { it.getValue("id").jsonPrimitive.content } shouldContain "suppression.dataPackage.share"
        rules.first { it.getValue("id").jsonPrimitive.content == "suppression.dataPackage.share" }
            .getValue("text").jsonPrimitive.content shouldBe ">= 0.5"
    }
})
