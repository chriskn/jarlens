package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.report.ReportDataWriter
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.testdata.shown
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files
import java.util.Locale

/**
 * One fixture, written to every output format, every shared metric cross-checked against
 * `classes.csv` / `packages.csv`. Keeps every later refactoring step honest: a value that
 * disagrees between formats fails here before it reaches a real JAR (18-01, step 1,
 * `18-RESEARCH.md` bug 1 — the Cycles column of the old HTML report diverged from `classes.csv` on every
 * real JAR tested). The data scripts of the folder report are checked like the other formats.
 *
 * Metric precision differs legitimately by design (CSV/Excel use 3 decimals), so numeric comparisons round
 * to 3 decimals before comparing.
 */
private const val DECIMALS = 3

/** An undefined value is an empty field in CSV and Excel and null in JSON. */
private const val NOT_AVAILABLE = ""

class CrossFormatConsistencyTest : FunSpec({

    // Package + class cycles (fixtures/cycles), cross-package coupling (fixtures/coupling),
    // and cohesion variety (fixtures/cohesion), so every compared metric takes more than one value.
    val fixturePackages = listOf(
        "fixtures/cycles/zeta",
        "fixtures/cycles/alpha",
        "fixtures/cycles/p1",
        "fixtures/cycles/p2",
        "fixtures/cycles/p3",
        "fixtures/coupling/pkga",
        "fixtures/coupling/pkgb",
        "fixtures/cohesion"
    )
    val result = FixtureJar.analyze(*fixturePackages.toTypedArray())

    val dir = Files.createTempDirectory("cross-format").toFile().apply { deleteOnExit() }
    CsvExporter().exportWithExcel(result, dir.path)
    JsonReportWriter().write(result, dir)
    ReportDataWriter().write(result, dir)

    val classRows = csvReader().readAllWithHeader(File(dir, "classes.csv"))
    val packageRows = csvReader().readAllWithHeader(File(dir, "packages.csv"))

    test("fixture is non-trivial: several classes, several packages, at least one cycle of each kind") {
        classRows.size shouldBe result.packages.sumOf { it.classes.size }
        packageRows.size shouldBe result.packages.size
        result.cycles.isNotEmpty() shouldBe true
        result.classCycles.isNotEmpty() shouldBe true
    }

    context("class metrics agree across every format") {
        val workbook = XSSFWorkbook(File(dir, "metrics.xlsx"))
        val classesSheet = workbook.getSheet("Classes")
        val classesSheetByName = indexSheetByColumn(classesSheet, "Class")

        val jsonClassesByName = Json.parseToJsonElement(File(dir, "classes.json").readText())
            .jsonObject.getValue("classes").jsonArray
            .associateBy { it.jsonObject.getValue("class").jsonPrimitive.content }

        for (row in classRows) {
            val name = row.getValue("Class")
            test("class $name agrees across formats") {
                val csvCycles = row.getValue("Cycles").toInt()
                val csvWmc = row.getValue("WMC").toInt()
                val csvLcom4 = row.getValue("LCOM4").toInt()
                val csvCbo = row.getValue("CBO").toInt()
                val csvRfc = row.getValue("RFC").toInt()
                val csvTcc = row.getValue("TCC")
                val csvCa = row.getValue("Afferent Coupling").toInt()
                val csvCe = row.getValue("Efferent Coupling").toInt()
                val csvInstability = row.getValue("Instability")
                val csvDit = row.getValue("DIT").toInt()
                val csvNoc = row.getValue("NOC").toInt()
                val csvKind = row.getValue("Kind")

                // --- Excel "Classes" sheet ---
                val xlsxRow = classesSheetByName.getValue(name)
                withClue("Classes sheet") {
                    textOf(xlsxRow, classesSheet, "Cycles").toInt() shouldBe csvCycles
                    textOf(xlsxRow, classesSheet, "WMC").toInt() shouldBe csvWmc
                    textOf(xlsxRow, classesSheet, "LCOM4").toInt() shouldBe csvLcom4
                    textOf(xlsxRow, classesSheet, "CBO").toInt() shouldBe csvCbo
                    textOf(xlsxRow, classesSheet, "RFC").toInt() shouldBe csvRfc
                    textOf(xlsxRow, classesSheet, "TCC") shouldBe csvTcc
                    textOf(xlsxRow, classesSheet, "Afferent Coupling").toInt() shouldBe csvCa
                    textOf(xlsxRow, classesSheet, "Efferent Coupling").toInt() shouldBe csvCe
                    textOf(xlsxRow, classesSheet, "Instability") shouldBe csvInstability
                    textOf(xlsxRow, classesSheet, "DIT").toInt() shouldBe csvDit
                    textOf(xlsxRow, classesSheet, "NOC").toInt() shouldBe csvNoc
                    textOf(xlsxRow, classesSheet, "Kind") shouldBe csvKind
                }

                // --- classes.json, the same columns as classes.csv ---
                val jsonClass = jsonClassesByName.getValue(name).jsonObject
                withClue("classes.json") {
                    jsonClass.getValue("cycles").jsonPrimitive.int shouldBe csvCycles
                    jsonClass.getValue("wmc").jsonPrimitive.int shouldBe csvWmc
                    jsonClass.getValue("lcom4").jsonPrimitive.int shouldBe csvLcom4
                    jsonClass.getValue("cbo").jsonPrimitive.int shouldBe csvCbo
                    jsonClass.getValue("rfc").jsonPrimitive.int shouldBe csvRfc
                    jsonDoubleOrNa(jsonClass, "tcc") shouldBe csvTcc
                    jsonClass.getValue("afferentCoupling").jsonPrimitive.int shouldBe csvCa
                    jsonClass.getValue("efferentCoupling").jsonPrimitive.int shouldBe csvCe
                    jsonDoubleOrNa(jsonClass, "instability") shouldBe csvInstability
                    jsonClass.getValue("dit").jsonPrimitive.int shouldBe csvDit
                    jsonClass.getValue("noc").jsonPrimitive.int shouldBe csvNoc
                    jsonClass.getValue("kind").jsonPrimitive.content shouldBe csvKind
                }
            }
        }
        workbook.close()
    }

    context("package metrics agree across every format") {
        val workbook = XSSFWorkbook(File(dir, "metrics.xlsx"))
        val packagesSheet = workbook.getSheet("Packages")
        val packagesSheetByName = indexSheetByColumn(packagesSheet, "Package")

        val jsonPackagesByName = Json.parseToJsonElement(File(dir, "packages.json").readText())
            .jsonObject.getValue("packages").jsonArray
            .associateBy { it.jsonObject.getValue("package").jsonPrimitive.content }

        for (row in packageRows) {
            val name = row.getValue("Package")
            test("package $name agrees across formats") {
                val csvCycles = row.getValue("Cycles").toInt()
                val csvCa = row.getValue("Ca").toInt()
                val csvCe = row.getValue("Ce").toInt()
                val csvInstability = row.getValue("Instability")
                val csvAbstractness = row.getValue("Abstractness")
                val csvDistance = row.getValue("Distance")
                val csvCohesion = row.getValue("Cohesion")

                val xlsxRow = packagesSheetByName.getValue(name)
                withClue("Packages sheet") {
                    textOf(xlsxRow, packagesSheet, "Cycles").toInt() shouldBe csvCycles
                    textOf(xlsxRow, packagesSheet, "Ca").toInt() shouldBe csvCa
                    textOf(xlsxRow, packagesSheet, "Ce").toInt() shouldBe csvCe
                    textOf(xlsxRow, packagesSheet, "Instability") shouldBe csvInstability
                    textOf(xlsxRow, packagesSheet, "Abstractness") shouldBe csvAbstractness
                    textOf(xlsxRow, packagesSheet, "Distance") shouldBe csvDistance
                    textOf(xlsxRow, packagesSheet, "Cohesion") shouldBe csvCohesion
                }

                val jsonPackage = jsonPackagesByName.getValue(name).jsonObject
                withClue("packages.json") {
                    jsonPackage.getValue("cycles").jsonPrimitive.int shouldBe csvCycles
                    jsonPackage.getValue("ca").jsonPrimitive.int shouldBe csvCa
                    jsonPackage.getValue("ce").jsonPrimitive.int shouldBe csvCe
                    jsonDoubleOrNa(jsonPackage, "instability") shouldBe csvInstability
                    jsonDoubleOrNa(jsonPackage, "abstractness") shouldBe csvAbstractness
                    jsonDoubleOrNa(jsonPackage, "distance") shouldBe csvDistance
                    jsonDoubleOrNa(jsonPackage, "cohesion") shouldBe csvCohesion
                }
            }
        }
        workbook.close()
    }

    context("the instruction, WMC and LCOM4 columns show the registry values in every format") {
        val workbook = XSSFWorkbook(File(dir, "metrics.xlsx"))

        // CSV header, and whether the value is a ratio (three decimals) or a whole number
        val packageColumns = listOf(
            Pair("Avg WMC", true),
            Pair("Max WMC", false),
            Pair("Avg LCOM4", true),
            Pair("Max Method CC", false),
            Pair("Total Instructions", false),
            Pair("Avg Instructions", true),
            Pair("Max Instructions", false)
        )

        test("package table: Avg and Max WMC, Avg LCOM4, Max Method CC and the instruction columns") {
            val sheet = workbook.getSheet("Packages")
            val xlsxRows = indexSheetByColumn(sheet, "Package")
            val jsonRows = Json.parseToJsonElement(File(dir, "packages.json").readText())
                .jsonObject.getValue("packages").jsonArray
                .associateBy { it.jsonObject.getValue("package").jsonPrimitive.content }

            packageRows.forEach { row ->
                val name = row.getValue("Package")
                packageColumns.forEach { (csvHeader, ratio) ->
                    withClue("$name, $csvHeader") {
                        val csv = row.getValue(csvHeader)
                        textOf(xlsxRows.getValue(name), sheet, csvHeader) shouldBe csv
                        jsonShown(jsonRows.getValue(name).jsonObject, csvHeader, ratio) shouldBe csv
                    }
                }
            }
        }

        test("class table: the method count is the public, protected, package-private and private methods") {
            val sheet = workbook.getSheet("Classes")
            val xlsxRows = indexSheetByColumn(sheet, "Class")
            val jsonRows = Json.parseToJsonElement(File(dir, "classes.json").readText())
                .jsonObject.getValue("classes").jsonArray
                .associateBy { it.jsonObject.getValue("class").jsonPrimitive.content }

            classRows.forEach { row ->
                val name = row.getValue("Class")
                withClue(name) {
                    val methods = row.getValue("Method Count")
                    textOf(xlsxRows.getValue(name), sheet, "Method Count") shouldBe methods
                    jsonShown(jsonRows.getValue(name).jsonObject, "Method Count", false) shouldBe methods

                    val nonPrivate = listOf("Public Methods", "Protected Methods", "Package-Private Methods")
                        .sumOf { row.getValue(it).toInt() }
                    val total = nonPrivate + row.getValue("Private Methods").toInt()
                    methods.toInt() shouldBe total
                }
            }
        }
        workbook.close()
    }

    context("the report data scripts show the CSV values") {
        fun script(key: String): JsonObject {
            val text = File(dir, "report/data/$key.js").readText()
            return Json.parseToJsonElement(text.substringAfter("] = ").removeSuffix(";\n")).jsonObject
        }

        fun rows(key: String, array: String) = script(key).getValue(array).jsonArray.map { it.jsonObject }

        test("packages.js: the same ratios, counts and violation count as packages.csv") {
            val scripts = rows("packages", "packages").associateBy { it.getValue("package").jsonPrimitive.content }

            packageRows.forEach { row ->
                val name = row.getValue("Package")
                listOf(
                    "Avg WMC" to true,
                    "Max WMC" to false,
                    "Cycles" to false,
                    "Ca" to false,
                    "Ce" to false,
                    "Instability" to true,
                    "Violations" to false,
                    "Classes" to false
                ).forEach { (header, ratio) ->
                    withClue("$name, $header") {
                        jsonShown(scripts.getValue(name), header, ratio) shouldBe row.getValue(header)
                    }
                }
            }
        }

        test("classes.js: the same metrics and violation count as classes.csv") {
            val scripts = rows("classes", "classes").associateBy { it.getValue("class").jsonPrimitive.content }

            classRows.forEach { row ->
                val name = row.getValue("Class")
                listOf(
                    "WMC" to false,
                    "CBO" to false,
                    "Cycles" to false,
                    "Method Count" to false,
                    "Afferent Coupling" to false,
                    "Violations" to false,
                    "Kind" to false,
                    "Instability" to true
                ).forEach { (header, ratio) ->
                    withClue("$name, $header") {
                        jsonShown(scripts.getValue(name), header, ratio) shouldBe row.getValue(header)
                    }
                }
            }
        }

        test("the method shards hold every row of methods.csv, each in the shard of its package") {
            val manifest = rows("shards", "methods")
            val shardRows = manifest.flatMap { entry ->
                entry.getValue("keys").jsonArray.flatMap { rows(it.jsonPrimitive.content, "methods") }
            }

            shardRows.size shouldBe csvReader().readAllWithHeader(File(dir, "methods.csv")).size
            manifest.forEach { entry ->
                val shard = entry.getValue("keys").jsonArray.flatMap { rows(it.jsonPrimitive.content, "methods") }
                shard.map { it.getValue("package").jsonPrimitive.content }.distinct() shouldBe
                    listOf(entry.getValue("package").jsonPrimitive.content)
            }
        }

        test("graph.js and its shards: the class counts of packages.csv, the Ca and Ce of classes.csv") {
            val nodes = rows("graph", "nodes").associateBy { it.getValue("package").jsonPrimitive.content }
            packageRows.forEach { row ->
                withClue(row.getValue("Package")) {
                    nodes.getValue(row.getValue("Package")).getValue("ownClasses").jsonPrimitive.content shouldBe
                        row.getValue("Classes")
                }
            }
            val shardClasses = rows("shards", "graph")
                .flatMap { entry ->
                    entry.getValue(
                        "keys"
                    ).jsonArray.flatMap { rows(it.jsonPrimitive.content, "classes") }
                }
                .associateBy { it.getValue("class").jsonPrimitive.content }
            classRows.forEach { row ->
                withClue(row.getValue("Class")) {
                    val shown = shardClasses.getValue(row.getValue("Class"))
                    shown.getValue("ca").jsonPrimitive.content shouldBe row.getValue("Afferent Coupling")
                    shown.getValue("ce").jsonPrimitive.content shouldBe row.getValue("Efferent Coupling")
                    shown.getValue("violations").jsonPrimitive.content shouldBe row.getValue("Violations")
                }
            }
        }
    }
})

// --- Excel helpers --------------------------------------------------------------------------

private fun indexSheetByColumn(sheet: org.apache.poi.ss.usermodel.Sheet, keyColumn: String): Map<String, Row> {
    val header = sheet.getRow(0)
    val keyIndex = (0 until header.lastCellNum).first { header.getCell(it).stringCellValue == keyColumn }
    return (1..sheet.lastRowNum).associate { r ->
        val row = sheet.getRow(r)
        row.getCell(keyIndex).stringCellValue to row
    }
}

private fun textOf(row: Row, sheet: org.apache.poi.ss.usermodel.Sheet, column: String): String {
    val header = sheet.getRow(0)
    val index = (0 until header.lastCellNum).first { header.getCell(it).stringCellValue == column }
    return row.getCell(index).shown()
}

// --- JSON helpers ----------------------------------------------------------------------------

private fun formatMetric(value: Double): String =
    if (value.isNaN()) NOT_AVAILABLE else String.format(Locale.US, "%.${DECIMALS}f", value)

/** A nullable JSON double, formatted exactly like CsvExporter/ExcelExporter's formatMetric. */
private fun jsonDoubleOrNa(obj: JsonObject, field: String): String {
    val value = obj[field]?.takeIf { it.jsonPrimitive.content != "null" }?.jsonPrimitive?.doubleOrNull
    return formatMetric(value ?: Double.NaN)
}

/** The text of a JSON value as the CSV writes it: a ratio with three decimals, a count as a whole number. */
private fun jsonShown(obj: JsonObject, field: String, ratio: Boolean): String =
    if (ratio) {
        jsonDoubleOrNa(
            obj,
            SummaryReport.camel(field)
        )
    } else {
        obj.getValue(SummaryReport.camel(field)).jsonPrimitive.content
    }
