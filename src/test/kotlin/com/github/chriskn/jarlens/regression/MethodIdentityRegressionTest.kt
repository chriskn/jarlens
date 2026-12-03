package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

private const val HOST = "fixtures.overload.AnonymousRuns"

/**
 * Anonymous classes, and with
 * `--merge-nested` also nested classes, are merged into their host, so one class can hold several
 * methods with the same name and descriptor (`run()V` of `AnonymousRuns$1` and `$2`). Every method
 * output carries the class the method was compiled into (`declaringClass`), and a method violation
 * names it too, so each `run` gets only its own violations.
 */
class MethodIdentityRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/overload")
    val dir = Files.createTempDirectory("method-identity").toFile().apply { deleteOnExit() }
    CsvExporter().exportWithExcel(result, dir.path)
    JsonReportWriter().write(result, dir)

    // run()V of the anonymous class with CC 12 and of the one with CC 1, by declaring class
    val expectedRuns = mapOf("$HOST\$1" to 17, "$HOST\$2" to 1)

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

    test("methods.json carries declaringClass per method") {
        val runs = ReportJson.table(result, "methods")
            .filter { it.text("class") == HOST && it.text("method") == "run" }
            .associate {
                it.getValue("declaringClass").jsonPrimitive.contentOrNull to
                    it.getValue("cyclomaticComplexity").jsonPrimitive.int
            }

        runs shouldBe expectedRuns
    }

    test("violations.json: each run() violation names its declaring class, the quiet run() has none") {
        val violations = Json.parseToJsonElement(File(dir, "violations.json").readText()).jsonObject
            .getValue("violations").jsonArray.map { it.jsonObject }
            .filter { it.text("class") == HOST && it.text("method") == "run" }

        violations.map { Triple(it.text("type"), it.text("descriptor"), it.text("declaringClass")) } shouldBe
            listOf(Triple("HIGH_COMPLEXITY_METHOD", "()V", "$HOST\$1"))
    }
})

private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
