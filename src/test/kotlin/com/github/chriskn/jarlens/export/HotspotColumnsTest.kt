package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.model.summary.CandidateMethod
import com.github.chriskn.jarlens.model.summary.ComplexAndWidelyUsedClass
import com.github.chriskn.jarlens.model.summary.CycleHub
import com.github.chriskn.jarlens.model.summary.MostDependentPackage
import com.github.chriskn.jarlens.model.summary.ReviewCandidate
import com.github.chriskn.jarlens.model.summary.ZoneOfPainPackage
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/**
 * The columns Hotspot Count and Hotspot Lists of packages and classes: in how many of the hotspot lists of the summary
 * (as the report shows them, the first `--top` of each) a place is, and in which, the same in CSV, JSON and Excel.
 */
class HotspotColumnsTest : FunSpec({

    val a = "app.A"
    val b = "app.B"
    val c = "app.C"
    val base = anAnalysisResult(
        packages = listOf(
            aPackage("app", listOf(aClass(a, listOf(aMethod("run"))), aClass(b, listOf(aMethod("run"))), aClass(c))),
            aPackage("lib", listOf(aClass("lib.D", listOf(aMethod("run"))))),
            aPackage("util", listOf(aClass("util.E", listOf(aMethod("run")))))
        )
    )
    val candidate = ReviewCandidate(
        a, "app", "Class", emptyList(), CandidateMethod("run", "()V", 30, 1, 20, a),
        0, 0, 0, emptyList(), 30, 30
    )
    val result = base.copy(
        report = base.report.copy(
            complexAndWidelyUsed = listOf(
                ComplexAndWidelyUsedClass(a, "Class", 10, 2, false, 30),
                ComplexAndWidelyUsedClass(b, "Class", 5, 1, false, 10)
            ),
            dominantMethod = listOf(candidate),
            broadClasses = listOf(candidate),
            cycleHubs = listOf(CycleHub("app", 3, 1, 1, 3)),
            zoneOfPain = listOf(ZoneOfPainPackage("app", 0.5, 2, 1.0, 0.0, 3)),
            mostDependent = listOf(MostDependentPackage("lib", 4, 0, 0, 1))
        )
    )
    val classCounts = mapOf(a to 3, b to 1, c to 0, "lib.D" to 0, "util.E" to 0)
    val classLists = mapOf(
        a to "complexAndWidelyUsed;dominantMethod;broadClasses",
        b to "complexAndWidelyUsed",
        c to "",
        "lib.D" to "",
        "util.E" to ""
    )
    val packageCounts = mapOf("app" to 2, "lib" to 1, "util" to 0)
    val packageLists = mapOf("app" to "cycleHubs;zoneOfPain", "lib" to "mostDependent", "util" to "")
    val dir = Files.createTempDirectory("hotspot-columns").toFile().apply { deleteOnExit() }.also {
        CsvExporter().write(result, it)
        JsonReportWriter().write(result, it)
        XlsxReportWriter().write(result, it)
    }

    fun csv(file: String): Pair<List<String>, List<List<String>>> =
        csvReader().readAll(File(dir, file)).let { it.first() to it.drop(1) }

    test("both columns sit behind Violations, before Component") {
        PackageRows.HEADERS.takeLast(4) shouldBe listOf("Violations", "Hotspot Count", "Hotspot Lists", "Component")
        ClassRows.HEADERS.takeLast(5) shouldBe
            listOf("Violations", "Hotspot Count", "Hotspot Lists", "Component", "Source File")
    }

    test("classes.csv counts the lists of the summary that hold the class, and names them") {
        val (header, rows) = csv("classes.csv")

        rows.associate { it[0] to it[header.indexOf("Hotspot Count")].toInt() } shouldBe classCounts
        rows.associate { it[0] to it[header.indexOf("Hotspot Lists")] } shouldBe classLists
    }

    test("packages.csv counts the lists of the summary that hold the package, and names them") {
        val (header, rows) = csv("packages.csv")

        rows.associate { it[0] to it[header.indexOf("Hotspot Count")].toInt() } shouldBe packageCounts
        rows.associate { it[0] to it[header.indexOf("Hotspot Lists")] } shouldBe packageLists
    }

    test("JSON has the same values under hotspotCount and hotspotLists") {
        fun rows(file: String, key: String) = Json.parseToJsonElement(File(dir, file).readText())
            .jsonObject[key]!!.jsonArray.map { it.jsonObject }

        rows("classes.json", "classes").associate {
            it["class"]!!.jsonPrimitive.content to
                (it["hotspotCount"]!!.jsonPrimitive.content.toInt() to it["hotspotLists"]!!.jsonPrimitive.content)
        } shouldBe classCounts.mapValues { (name, count) -> count to classLists.getValue(name) }
        rows("packages.json", "packages").associate {
            it["package"]!!.jsonPrimitive.content to it["hotspotCount"]!!.jsonPrimitive.content.toInt()
        } shouldBe packageCounts
    }

    test("Excel has the same values") {
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            fun column(sheetName: String, header: String, text: Boolean): Map<String, Any> {
                val sheet = workbook.getSheet(sheetName)
                val at = sheet.getRow(0).map { it.stringCellValue }.indexOf(header)
                return (1..sheet.lastRowNum).associate {
                    val row = sheet.getRow(it)
                    val cell = row.getCell(at)
                    row.getCell(0).stringCellValue to
                        (if (text) cell?.stringCellValue.orEmpty() else cell.numericCellValue.toInt())
                }
            }

            column("Classes", "Hotspot Count", false) shouldBe classCounts
            column("Classes", "Hotspot Lists", true) shouldBe classLists
            column("Packages", "Hotspot Count", false) shouldBe packageCounts
        }
    }
})
