package com.jarlens.regression

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.CsvExporter
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.export.exportWithExcel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream

private const val HOST = "fixtures.overload.AnonymousRuns"

/**
 * Bug 4, second part (18-01 step 3, PO decision of 2026-11-14): anonymous classes, and with
 * `--merge-nested` also nested classes, are merged into their host, so one class can hold several
 * methods with the same name and descriptor (`run()V` of `AnonymousRuns$1` and `$2`). Every method
 * output carries the class the method was compiled into (`declaringClass`), and a method violation
 * names it too, so each `run` gets only its own violations.
 */
class MethodIdentityRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/overload")
    val dir = Files.createTempDirectory("method-identity").toFile().apply { deleteOnExit() }
    CsvExporter().exportWithExcel(result, dir.path)
    JsonExporter().export(result, dir.path)
    LlmJsonExporter().export(result, dir.path, "overload.jar")
    val serverDir = File(dir, "server").apply { mkdirs() }
    MultiFileReportGenerator().generate(result, serverDir.path)

    // run()V of the anonymous class with CC 12 and of the one with CC 1, by declaring class
    val expectedRuns = mapOf("$HOST\$1" to 12, "$HOST\$2" to 1)

    test("merged methods keep the class they were compiled into") {
        val host = result.classNamed(HOST)

        host.methods.filter { it.name == "run" }.associate { it.declaringClass to it.cyclomaticComplexity } shouldBe
            expectedRuns
        host.methods.single { it.name == "complex" }.declaringClass shouldBe HOST
    }

    test("methods.csv and the Methods sheet have a Declaring Class column") {
        val rows = csvReader().readAllWithHeader(File(dir, "methods.csv")).filter { it["Class"] == HOST }
        rows.filter { it["Method"] == "run" }
            .associate { it.getValue("Declaring Class") to it["Cyclomatic Complexity"] }
            .shouldBe(expectedRuns.mapValues { it.value.toString() })

        val sheetValues = XSSFWorkbook(File(dir, "metrics.xlsx")).use { workbook ->
            val sheet = workbook.getSheet("Methods")
            val header = sheet.getRow(0).map { it.stringCellValue }
            val column = header.indexOf("Declaring Class")
            (1..sheet.lastRowNum).map { sheet.getRow(it).getCell(column).stringCellValue }
        }
        val csvValues = csvReader().readAllWithHeader(File(dir, "methods.csv")).map { it.getValue("Declaring Class") }
        sheetValues shouldBe csvValues
    }

    test("app-data.json and the server report carry declaringClass per method") {
        fun runs(classes: List<JsonElement>): Map<String?, Int> = classes
            .single { it.jsonObject.getValue("name").jsonPrimitive.content == HOST }
            .jsonObject.getValue("methods").jsonArray.map { it.jsonObject }
            .filter { it.getValue("name").jsonPrimitive.content == "run" }
            .associate {
                it.getValue("declaringClass").jsonPrimitive.contentOrNull to
                    it.getValue("cyclomaticComplexity").jsonPrimitive.int
            }

        val appData = Json.parseToJsonElement(File(dir, "app-data.json").readText()).jsonObject
        runs(appData.getValue("packages").jsonArray.flatMap { it.jsonObject.getValue("classes").jsonArray }) shouldBe
            expectedRuns
        runs(readJsonMaybeGzipped(File(serverDir, "data/classes.json")).jsonArray) shouldBe expectedRuns
    }

    test("analysis.json: each run() carries only its own violation, named by its declaring class") {
        val report = Json.parseToJsonElement(File(dir, "analysis.json").readText()).jsonObject
        val methods = report.getValue("packages").jsonArray
            .flatMap { it.jsonObject.getValue("classes").jsonArray }
            .single { it.jsonObject.getValue("name").jsonPrimitive.content == HOST }
            .jsonObject.getValue("methods").jsonArray.map { it.jsonObject }
            .filter { it.getValue("name").jsonPrimitive.content == "run" }

        methods.associate { method ->
            method.getValue("declaringClass").jsonPrimitive.contentOrNull to
                method.getValue("violations").jsonArray.map { violationLocation(it.jsonObject) }
        } shouldBe mapOf(
            "$HOST\$1" to listOf(Triple("HIGH_COMPLEXITY_METHOD", "()V", "$HOST\$1")),
            "$HOST\$2" to emptyList()
        )
    }
})

private fun violationLocation(violation: JsonObject): Triple<String, String?, String?> {
    val location = violation.getValue("location").jsonObject
    return Triple(
        violation.getValue("type").jsonPrimitive.content,
        location["descriptor"]?.jsonPrimitive?.contentOrNull,
        location["declaringClass"]?.jsonPrimitive?.contentOrNull
    )
}

private fun readJsonMaybeGzipped(file: File): JsonElement {
    val text = if (file.exists()) {
        file.readText()
    } else {
        GZIPInputStream(File(file.path + ".gz").inputStream()).bufferedReader().use { it.readText() }
    }
    return Json.parseToJsonElement(text)
}
