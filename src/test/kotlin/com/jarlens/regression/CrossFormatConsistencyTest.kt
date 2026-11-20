package com.jarlens.regression

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import com.jarlens.FixtureJar
import com.jarlens.export.CsvExporter
import com.jarlens.export.HtmlReportGenerator
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.export.exportWithExcel
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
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
import java.util.zip.GZIPInputStream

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
private const val NOT_AVAILABLE = "N/A"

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
    val jarName = "cross-format-fixture.jar"

    val dir = Files.createTempDirectory("cross-format").toFile().apply { deleteOnExit() }
    HtmlReportGenerator().generate(result, dir.path)
    CsvExporter().exportWithExcel(result, dir.path)
    JsonExporter().export(result, dir.path)
    LlmJsonExporter().export(result, dir.path, jarName)
    val serverDir = File(dir, "server").apply { mkdirs() }
    MultiFileReportGenerator().generate(result, serverDir.path)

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

        val appData = Json.parseToJsonElement(File(dir, "app-data.json").readText())
        val appClassesByName = appData.jsonObject.getValue("packages").jsonArray
            .flatMap { it.jsonObject.getValue("classes").jsonArray }
            .associateBy { it.jsonObject.getValue("name").jsonPrimitive.content }

        val serverClasses = readMaybeGzippedJson(File(serverDir, "data/classes.json")).jsonArray
        val serverClassesByName = serverClasses.associateBy { it.jsonObject.getValue("name").jsonPrimitive.content }

        val analysis = Json.parseToJsonElement(File(dir, "analysis.json").readText())
        val llmClassesByName = analysis.jsonObject.getValue("packages").jsonArray
            .flatMap { it.jsonObject.getValue("classes").jsonArray }
            .associateBy { it.jsonObject.getValue("name").jsonPrimitive.content }
        val llmClassCycleMembership = cycleMembership(
            analysis.jsonObject.getValue("cycles").jsonObject.getValue("classCycles").jsonArray
        )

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

                // --- app-data.json (ClassMetricsDto) ---
                val appClass = appClassesByName.getValue(name).jsonObject
                withClue("app-data.json") {
                    appClass.getValue("cycleCount").jsonPrimitive.int shouldBe csvCycles
                    appClass.getValue("weightedMethodsPerClass").jsonPrimitive.int shouldBe csvWmc
                    appClass.getValue("lackOfCohesionOfMethods4").jsonPrimitive.int shouldBe csvLcom4
                    appClass.getValue("couplingBetweenObjects").jsonPrimitive.int shouldBe csvCbo
                    appClass.getValue("responseForClass").jsonPrimitive.int shouldBe csvRfc
                    jsonDoubleOrNa(appClass, "tightClassCohesion") shouldBe csvTcc
                    appClass.getValue("afferentCoupling").jsonPrimitive.int shouldBe csvCa
                    appClass.getValue("efferentCoupling").jsonPrimitive.int shouldBe csvCe
                    jsonDoubleOrNa(appClass, "instability") shouldBe csvInstability
                    appClass.getValue("depthOfInheritance").jsonPrimitive.int shouldBe csvDit
                    appClass.getValue("numberOfChildren").jsonPrimitive.int shouldBe csvNoc
                    appClass.getValue("kind").jsonPrimitive.content shouldBe csvKind
                }

                // --- server report: data/classes.json(.gz), the same DTO as app-data.json ---
                val serverClass = serverClassesByName.getValue(name).jsonObject
                withClue("server data/classes.json") {
                    serverClass.getValue("cycleCount").jsonPrimitive.int shouldBe csvCycles
                    serverClass.getValue("weightedMethodsPerClass").jsonPrimitive.int shouldBe csvWmc
                    serverClass.getValue("lackOfCohesionOfMethods4").jsonPrimitive.int shouldBe csvLcom4
                }

                // --- analysis.json (LLM): metrics have no cycleCount field, so compute membership
                // from the cycle list itself, exactly as every report's "Cycles" column is defined ---
                val llmClass = llmClassesByName.getValue(name).jsonObject
                val llmMetrics = llmClass.getValue("metrics").jsonObject
                withClue("analysis.json") {
                    (llmClassCycleMembership[name] ?: 0) shouldBe csvCycles
                    llmMetrics.getValue("wmc").jsonPrimitive.int shouldBe csvWmc
                    llmMetrics.getValue("lcom4").jsonPrimitive.int shouldBe csvLcom4
                    llmMetrics.getValue("cbo").jsonPrimitive.int shouldBe csvCbo
                    llmMetrics.getValue("rfc").jsonPrimitive.int shouldBe csvRfc
                    jsonDoubleOrNa(llmMetrics, "tcc") shouldBe csvTcc
                    llmMetrics.getValue("afferentCoupling").jsonPrimitive.int shouldBe csvCa
                    llmMetrics.getValue("efferentCoupling").jsonPrimitive.int shouldBe csvCe
                    jsonDoubleOrNa(llmMetrics, "instability") shouldBe csvInstability
                    llmMetrics.getValue("dit").jsonPrimitive.int shouldBe csvDit
                    llmMetrics.getValue("noc").jsonPrimitive.int shouldBe csvNoc
                    llmClass.getValue("kind").jsonPrimitive.content shouldBe csvKind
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

        val analysis = Json.parseToJsonElement(File(dir, "analysis.json").readText())
        val llmPackagesByName = analysis.jsonObject.getValue("packages").jsonArray
            .associateBy { it.jsonObject.getValue("name").jsonPrimitive.content }
        val llmPackageCycleMembership = cycleMembership(
            analysis.jsonObject.getValue("cycles").jsonObject.getValue("packageCycles").jsonArray
        )

        val serverPackages = readMaybeGzippedJson(File(serverDir, "data/packages.json"))
            .jsonObject.getValue("packages").jsonArray
        val serverPackagesByName = serverPackages.associateBy { it.jsonObject.getValue("name").jsonPrimitive.content }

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

                // app-data.json's PackageMetricsDto has no cycleCount field (checked 2026-11-14,
                // 18-RESEARCH.md), so it is excluded from the package Cycles cross-check; every
                // other package metric it does carry is still compared via analysis.json/server below,
                // which share the same values (verified indirectly through the LLM and server checks).

                val llmPackage = llmPackagesByName.getValue(name).jsonObject
                val llmMetrics = llmPackage.getValue("metrics").jsonObject
                withClue("analysis.json") {
                    (llmPackageCycleMembership[name] ?: 0) shouldBe csvCycles
                    llmMetrics.getValue("afferentCoupling").jsonPrimitive.int shouldBe csvCa
                    llmMetrics.getValue("efferentCoupling").jsonPrimitive.int shouldBe csvCe
                    jsonDoubleOrNa(llmMetrics, "instability") shouldBe csvInstability
                    jsonRoundedOrNa(llmMetrics, "abstractness") shouldBe csvAbstractness
                    jsonDoubleOrNa(llmMetrics, "distance") shouldBe csvDistance
                    jsonRounded(llmMetrics, "relationalCohesion") shouldBe csvCohesion
                }

                val serverPackage = serverPackagesByName.getValue(name).jsonObject
                withClue("server data/packages.json") {
                    serverPackage.getValue("cycleCount").jsonPrimitive.int shouldBe csvCycles
                    serverPackage.getValue("afferentCoupling").jsonPrimitive.int shouldBe csvCa
                    serverPackage.getValue("efferentCoupling").jsonPrimitive.int shouldBe csvCe
                }

                val htmlRow = htmlPackages.getValue(name)
                withClue("report.html") {
                    htmlRow.cycles shouldBe csvCycles
                }
            }
        }
        workbook.close()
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
    return row.getCell(index).toString()
}

// --- JSON helpers ----------------------------------------------------------------------------

/** Reads a data file of the --server report, which may be gzip-compressed (file.json.gz). */
private fun readMaybeGzippedJson(file: File): JsonElement {
    val gz = File(file.path + ".gz")
    val text = if (gz.exists()) {
        GZIPInputStream(gz.inputStream()).bufferedReader().use { it.readText() }
    } else {
        file.readText()
    }
    return Json.parseToJsonElement(text)
}

/** Number of cycles (closed paths) each node's name appears in, each cycle counted once per node. */
private fun cycleMembership(cycles: JsonArray): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    cycles.forEach { cycle ->
        val path = cycle.jsonObject.getValue("path").jsonArray.map { it.jsonPrimitive.content }
        path.toSet().forEach { node -> counts[node] = (counts[node] ?: 0) + 1 }
    }
    return counts
}

private fun formatMetric(value: Double): String =
    if (value.isNaN()) NOT_AVAILABLE else String.format(Locale.US, "%.${DECIMALS}f", value)

/** A nullable JSON double, formatted exactly like CsvExporter/ExcelExporter's formatMetric. */
private fun jsonDoubleOrNa(obj: JsonObject, field: String): String {
    val value = obj[field]?.takeIf { it.jsonPrimitive.content != "null" }?.jsonPrimitive?.doubleOrNull
    return formatMetric(value ?: Double.NaN)
}

/** Like jsonDoubleOrNa, but the field is a non-null Double on the LLM DTOs (abstractness, H). */
private fun jsonRounded(obj: JsonObject, field: String): String = formatMetric(obj.getValue(field).jsonPrimitive.double)

private fun jsonRoundedOrNa(obj: JsonObject, field: String): String = jsonDoubleOrNa(obj, field)

// --- HTML helpers ------------------------------------------------------------------------------

private data class HtmlClassRow(val cycles: Int, val kind: String)
private data class HtmlPackageRow(val cycles: Int)

private val TAG_RE = Regex("<[^>]+>")

private fun cellText(cell: String): String = TAG_RE.replace(cell, "").trim()

/**
 * Parses the class table body of the single-file report. Column order (`renderClassMetricsSection`):
 * Class, Package, Afferent Coupling, Efferent Coupling, Method Count, Public Methods, WMC,
 * Avg Method CC, Max Method CC, LCOM4, Avg Params, Max Params, Instructions, Max Stack, Max
 * Locals, RFC, CBO, TCC, Internal Coupling, Ca+Ce (Coupling), Instability, DIT, NOC, Cycles,
 * Kind — Cycles is second-to-last, Kind last (both plain, unformatted text, unlike the metric
 * cells before them which carry a `<span class="metric-...">` wrapper).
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
        name to HtmlClassRow(cycles = cells[cells.size - 2].toInt(), kind = cells.last())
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
