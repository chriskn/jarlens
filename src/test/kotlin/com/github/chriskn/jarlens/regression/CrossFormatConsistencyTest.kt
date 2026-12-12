package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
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
 * `18-RESEARCH.md` bug 1 — the HTML class Cycles column diverged from `classes.csv` on every
 * real JAR tested, because both HTML generators detected class cycles themselves instead of
 * reading `result.classCycles`).
 *
 * Metric precision differs legitimately by design (CSV/Excel use 3 decimals, HTML uses 1-3
 * depending on the metric), so numeric comparisons round to 3 decimals before comparing, and
 * the HTML class/package tables are checked only for the two columns that are exact integers
 * or plain text there (Cycles, Kind) — the columns the 2026-11-13 investigation (`cmp_html_cycles.py`)
 * showed could silently diverge.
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
    HtmlReportGenerator().generate(result, dir.path)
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

        val htmlClasses = parseHtmlClassRows(File(dir, "report.html").readText())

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

                // --- single-file report.html class table (bug 1: this is exactly where it diverged) ---
                val htmlRow = htmlClasses.getValue(name)
                withClue("report.html") {
                    htmlRow.cycles shouldBe csvCycles
                    htmlRow.kind shouldBe csvKind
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

        val htmlPackages = parseHtmlPackageRows(File(dir, "report.html").readText())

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

                val htmlRow = htmlPackages.getValue(name)
                withClue("report.html") {
                    htmlRow.cycles shouldBe csvCycles
                }
            }
        }
        workbook.close()
    }

    context("the columns the HTML tables once worked out themselves show the registry values in every format") {
        val html = File(dir, "report.html").readText()
        val workbook = XSSFWorkbook(File(dir, "metrics.xlsx"))

        // HTML header -> CSV header, and whether the value is a ratio (three decimals) or a whole number
        val packageColumns = listOf(
            Triple("Avg WMC", "Avg WMC", true),
            Triple("Max WMC", "Max WMC", false),
            Triple("Avg LCOM4", "Avg LCOM4", true),
            Triple("Max Method CC", "Max Method CC", false),
            Triple("Total Inst", "Total Instructions", false),
            Triple("Avg Inst", "Avg Instructions", true),
            Triple("Max Inst", "Max Instructions", false)
        )

        test("package table: Avg and Max WMC, Avg LCOM4, Max Method CC and the instruction columns") {
            val htmlRows = htmlTable(html, "Package Metrics", "Package Name")
            val sheet = workbook.getSheet("Packages")
            val xlsxRows = indexSheetByColumn(sheet, "Package")
            val jsonRows = Json.parseToJsonElement(File(dir, "packages.json").readText())
                .jsonObject.getValue("packages").jsonArray
                .associateBy { it.jsonObject.getValue("package").jsonPrimitive.content }

            packageRows.forEach { row ->
                val name = row.getValue("Package")
                packageColumns.forEach { (htmlHeader, csvHeader, ratio) ->
                    withClue("$name, $csvHeader") {
                        val csv = row.getValue(csvHeader)
                        htmlRows.getValue(name).getValue(htmlHeader) shouldBe csv
                        textOf(xlsxRows.getValue(name), sheet, csvHeader) shouldBe csv
                        jsonShown(jsonRows.getValue(name).jsonObject, csvHeader, ratio) shouldBe csv
                    }
                }
            }
        }

        test("class table: the method count, and the non-private methods as public, protected and package-private") {
            val htmlRows = htmlTable(html, "id=\"classes-content\"", "Class Name")
            val sheet = workbook.getSheet("Classes")
            val xlsxRows = indexSheetByColumn(sheet, "Class")
            val jsonRows = Json.parseToJsonElement(File(dir, "classes.json").readText())
                .jsonObject.getValue("classes").jsonArray
                .associateBy { it.jsonObject.getValue("class").jsonPrimitive.content }

            classRows.forEach { row ->
                val name = row.getValue("Class")
                withClue(name) {
                    val methods = row.getValue("Method Count")
                    htmlRows.getValue(name).getValue("Methods") shouldBe methods
                    textOf(xlsxRows.getValue(name), sheet, "Method Count") shouldBe methods
                    jsonShown(jsonRows.getValue(name).jsonObject, "Method Count", false) shouldBe methods

                    val nonPrivate = listOf("Public Methods", "Protected Methods", "Package-Private Methods")
                        .sumOf { row.getValue(it).toInt() }
                    htmlRows.getValue(name).getValue("Non-Private").toInt() shouldBe nonPrivate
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

// --- HTML helpers ------------------------------------------------------------------------------

/** The rows of the table after [marker]: the text of each cell by the text of its header ([firstHeader] is the key). */
private fun htmlTable(html: String, marker: String, firstHeader: String): Map<String, Map<String, String>> {
    val start = html.indexOf(marker)
    val head = html.substring(html.indexOf("<thead", start), html.indexOf("</thead>", start))
    val headers = Regex("<th[^>]*>(.*?)</th>", RegexOption.DOT_MATCHES_ALL).findAll(head)
        .map { cellText(it.groupValues[1]) }.toList()
    check(headers.first() == firstHeader) { "Unexpected table after $marker: $headers" }
    val tbodyStart = html.indexOf("<tbody", start)
    val body = html.substring(tbodyStart, html.indexOf("</tbody>", tbodyStart))
    return Regex("<tr[^>]*>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL).findAll(body).associate { row ->
        val cells = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL).findAll(row.groupValues[1])
            .map { cellText(it.groupValues[1]) }.toList()
        cells.first() to headers.zip(cells).toMap()
    }
}

private data class HtmlClassRow(val cycles: Int, val kind: String)
private data class HtmlPackageRow(val cycles: Int)

private val TAG_RE = Regex("<[^>]+>")

private fun cellText(cell: String): String = TAG_RE.replace(cell, "").trim()

/**
 * Parses the class table body of the single-file report. Column order (`renderClassMetricsSection`):
 * Class, Package, Afferent Coupling, Efferent Coupling, Method Count, Public Methods, WMC,
 * Avg Method CC, Max Method CC, LCOM4, Avg Params, Max Params, Instructions, Max Stack, Max
 * Locals, RFC, CBO, TCC, Internal Coupling, Ca+Ce (Coupling), Instability, DIT, NOC, Cycles,
 * Kind, Source File — Cycles is third-to-last, Kind second-to-last, Source File last (all plain, unformatted
 * text, unlike the metric cells before them which carry a `<span class="metric-...">` wrapper).
 */
private fun parseHtmlClassRows(html: String): Map<String, HtmlClassRow> {
    val sectionStart = html.indexOf("id=\"classes-content\"")
    val tbodyStart = html.indexOf("<tbody", sectionStart)
    val tbodyEnd = html.indexOf("</tbody>", tbodyStart)
    val body = html.substring(tbodyStart, tbodyEnd)
    val rowRe = Regex("<tr[^>]*>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL)
    val cellRe = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL)
    return rowRe.findAll(body).associate { row ->
        val cells = cellRe.findAll(row.groupValues[1]).map { cellText(it.groupValues[1]) }.toList()
        val name = cells.first()
        name to HtmlClassRow(cycles = cells[cells.size - 3].toInt(), kind = cells[cells.size - 2])
    }
}

/**
 * Parses the package table body. Column order (`renderPackageTable`) ends with ... Distance,
 * Cycles — Cycles is the last column (no Kind column at package level).
 */
private fun parseHtmlPackageRows(html: String): Map<String, HtmlPackageRow> {
    val sectionStart = html.indexOf("Package Metrics")
    val tbodyStart = html.indexOf("<tbody", sectionStart)
    val tbodyEnd = html.indexOf("</tbody>", tbodyStart)
    val body = html.substring(tbodyStart, tbodyEnd)
    val rowRe = Regex("<tr[^>]*>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL)
    val cellRe = Regex("<td[^>]*>(.*?)</td>", RegexOption.DOT_MATCHES_ALL)
    return rowRe.findAll(body).associate { row ->
        val cells = cellRe.findAll(row.groupValues[1]).map { cellText(it.groupValues[1]) }.toList()
        val name = cells.first()
        name to HtmlPackageRow(cycles = cells.last().toInt())
    }
}
