package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.chriskn.jarlens.model.findings.Location
import com.github.chriskn.jarlens.model.findings.MetricViolation
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationCategory
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The violations name the reason they are expected and the framework reasons of their class, in every format. */
class ViolationSuppressionExportTest : FunSpec({

    fun violation(
        id: String,
        type: ViolationType,
        suppressed: String?,
        framework: List<String> = emptyList()
    ) = Violation(
        id, type, Severity.HIGH, ViolationCategory.COMPLEXITY, "title $id", "description", Location("app", "app.$id"),
        MetricViolation("WMC", 60.0, 50.0), "impact", suppressed = suppressed, frameworkInstantiated = framework
    )

    val violations = listOf(
        violation("GOD_CLASS_001", ViolationType.GOD_CLASS, null, listOf("annotation:Entity", "bean")),
        violation("GOD_CLASS_002", ViolationType.GOD_CLASS, "kind:DataClass"),
        violation(
            "LOW_COHESION_001",
            ViolationType.LOW_COHESION_CLASS,
            "rule:entity-accessors",
            listOf("annotation:Entity")
        )
    )
    val result = anAnalysisResult(
        violations = ViolationCatalog(
            ViolationSummary(3, 0, 3, 0, 0),
            mapOf("COMPLEXITY" to violations),
            emptyMap(),
            emptyList()
        )
    )
    val dir = Files.createTempDirectory("suppressed-export").toFile().apply { deleteOnExit() }.also {
        CsvExporter().write(result, it)
        JsonReportWriter().write(result, it)
        XlsxReportWriter().write(result, it)
    }

    test("the two columns come last, after Tangle Hubs") {
        ViolationRows.HEADERS.takeLast(3) shouldBe listOf("Tangle Hubs", "Suppressed", "Framework Instantiated")
    }

    test("violations.csv has the reason or an empty cell, and the framework reasons joined with semicolons") {
        val rows = csvReader().readAll(File(dir, "violations.csv"))

        rows.first() shouldBe ViolationRows.HEADERS
        rows.drop(1).map { it[0] to it[it.size - 2] } shouldBe listOf(
            "GOD_CLASS_001" to "",
            "GOD_CLASS_002" to "kind:DataClass",
            "LOW_COHESION_001" to "rule:entity-accessors"
        )
        rows.drop(1).map { it.last() } shouldBe listOf("annotation:Entity;bean", "", "annotation:Entity")
    }

    test("violations.json has suppressed as a text or null, and the framework reasons as an array") {
        val objects = Json.parseToJsonElement(File(dir, "violations.json").readText())
            .jsonObject["violations"]!!.jsonArray.map { it.jsonObject }

        objects.map { it["suppressed"] } shouldBe
            listOf(JsonNull, JsonPrimitive("kind:DataClass"), JsonPrimitive("rule:entity-accessors"))
        objects.map { o -> o["frameworkInstantiated"]!!.jsonArray.map { it.jsonPrimitive.content } } shouldBe
            listOf(listOf("annotation:Entity", "bean"), emptyList(), listOf("annotation:Entity"))
        objects.first().keys.toList().takeLast(3) shouldBe listOf("tangleHubs", "suppressed", "frameworkInstantiated")
    }

    test("the Violations sheet has the same two columns") {
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            val sheet = workbook.getSheet("Violations")
            val header = sheet.getRow(0).map { it.stringCellValue }

            header shouldBe ViolationRows.HEADERS
            sheet.getRow(2).getCell(header.indexOf("Suppressed")).stringCellValue shouldBe "kind:DataClass"
        }
    }

    test("the legend describes the two columns") {
        val legend = csvReader().readAll(File(dir, CsvExporter.LEGEND_FILE)).drop(1)

        legend.filter { it[0] == "violations.csv" }.map { it[1] }.takeLast(2) shouldBe
            listOf("Suppressed", "Framework Instantiated")
    }
})
