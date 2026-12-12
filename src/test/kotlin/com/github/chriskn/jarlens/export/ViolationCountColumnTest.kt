package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.model.findings.Location
import com.github.chriskn.jarlens.model.findings.MetricViolation
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationCategory
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/**
 * The Violations column of packages, classes and methods: the violations without the suppressed ones, counted by the
 * package, the class or the method they sit at, the same in CSV, JSON and Excel.
 */
class ViolationCountColumnTest : FunSpec({

    fun violation(id: String, location: Location, suppressed: String? = null) = Violation(
        id, ViolationType.GOD_CLASS, Severity.HIGH, ViolationCategory.COMPLEXITY, "title $id", "description",
        location, MetricViolation("WMC", 60.0, 50.0), "impact", suppressed = suppressed
    )

    val a = "app.A"
    val b = "app.B"
    val violations = listOf(
        violation("CLASS_A", Location("app", a)),
        violation("METHOD_A_FOO", Location("app", a, "foo", "()V", a)),
        violation("METHOD_A_FOO_AGAIN", Location("app", a, "foo", "()V", a)),
        violation("METHOD_A_FOO_INT", Location("app", a, "foo", "(I)V", a)),
        violation("METHOD_A_BAR_SUPPRESSED", Location("app", a, "bar", "()V", a), suppressed = "generated-method"),
        violation("CLASS_B_SUPPRESSED", Location("app", b), suppressed = "kind:DataClass"),
        violation("PACKAGE_APP", Location("app"))
    )
    val result = anAnalysisResult(
        packages = listOf(
            aPackage(
                "app",
                listOf(
                    aClass(
                        a,
                        listOf(aMethod("foo"), aMethod("foo", "(I)V"), aMethod("bar"), aMethod("quiet"))
                    ),
                    aClass(b, listOf(aMethod("run")))
                )
            ),
            aPackage("lib", listOf(aClass("lib.C", listOf(aMethod("run")))))
        ),
        violations = ViolationCatalog(
            ViolationSummary(7, 1, 6, 0, 0),
            mapOf("COMPLEXITY" to violations),
            emptyMap(),
            emptyList()
        )
    )
    val dir = Files.createTempDirectory("violation-count").toFile().apply { deleteOnExit() }.also {
        CsvExporter().write(result, it)
        JsonReportWriter().write(result, it)
        XlsxReportWriter().write(result, it)
    }

    val packageCounts = mapOf("app" to 5, "lib" to 0)
    val classCounts = mapOf(a to 4, b to 0, "lib.C" to 0)
    val methodCounts = mapOf(
        listOf(a, "foo", "()V") to 2,
        listOf(a, "foo", "(I)V") to 1,
        listOf(a, "bar", "()V") to 0,
        listOf(a, "quiet", "()V") to 0,
        listOf(b, "run", "()V") to 0,
        listOf("lib.C", "run", "()V") to 0
    )

    fun csv(file: String): Pair<List<String>, List<List<String>>> =
        csvReader().readAll(File(dir, file)).let { it.first() to it.drop(1) }

    fun json(file: String, key: String) = Json.parseToJsonElement(File(dir, file).readText())
        .jsonObject[key]!!.jsonArray.map { it.jsonObject }

    test("packages: Violations sits before the hotspot columns and Component") {
        PackageRows.HEADERS.takeLast(4) shouldBe listOf("Violations", "Hotspot Count", "Hotspot Lists", "Component")
    }

    test("classes: Violations sits before the hotspot columns and Component, Source File stays last") {
        ClassRows.HEADERS.takeLast(5) shouldBe
            listOf("Violations", "Hotspot Count", "Hotspot Lists", "Component", "Source File")
    }

    test("methods: Violations is the last column") {
        MethodRows.HEADERS.last() shouldBe "Violations"
    }

    test("packages.csv counts the violations of the package, class and method ones included") {
        val (header, rows) = csv("packages.csv")
        val column = header.indexOf("Violations")

        rows.associate { it[0] to it[column].toInt() } shouldBe packageCounts
    }

    test("classes.csv counts the violations of the class, its methods included, without the suppressed ones") {
        val (header, rows) = csv("classes.csv")
        val column = header.indexOf("Violations")

        rows.associate { it[0] to it[column].toInt() } shouldBe classCounts
    }

    test("methods.csv counts the violations by class, name and descriptor") {
        val (header, rows) = csv("methods.csv")
        val column = header.indexOf("Violations")

        rows.associate { listOf(it[1], it[2], it[3]) to it[column].toInt() } shouldBe methodCounts
    }

    test("every count equals the unsuppressed rows of violations.csv at the same place") {
        val (header, rows) = csv("violations.csv")
        val active = rows.filter { it[header.indexOf("Suppressed")].isEmpty() }

        active.count { it[header.indexOf("Package")] == "app" } shouldBe packageCounts.getValue("app")
        active.count { it[header.indexOf("Class")] == a } shouldBe classCounts.getValue(a)
    }

    test("JSON has the same counts as numbers under violations") {
        fun count(row: JsonObject) = row["violations"]!!.jsonPrimitive.content.toInt()
        fun text(row: JsonObject, key: String) = row[key]!!.jsonPrimitive.content

        json("packages.json", "packages").associate { text(it, "package") to count(it) } shouldBe packageCounts
        json("classes.json", "classes").associate { text(it, "class") to count(it) } shouldBe classCounts
        json("methods.json", "methods").associate {
            listOf(text(it, "class"), text(it, "method"), text(it, "descriptor")) to count(it)
        } shouldBe methodCounts
    }

    test("Excel has the same counts") {
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            fun counts(sheetName: String, key: (org.apache.poi.ss.usermodel.Row) -> Any): Map<Any, Int> {
                val sheet = workbook.getSheet(sheetName)
                val column = sheet.getRow(0).map { it.stringCellValue }.indexOf("Violations")
                return (1..sheet.lastRowNum).associate {
                    val row = sheet.getRow(it)
                    key(row) to row.getCell(column).numericCellValue.toInt()
                }
            }

            counts("Packages") { it.getCell(0).stringCellValue } shouldBe packageCounts
            counts("Classes") { it.getCell(0).stringCellValue } shouldBe classCounts
            counts("Methods") {
                listOf(it.getCell(1), it.getCell(2), it.getCell(3)).map { c -> c.stringCellValue }
            } shouldBe methodCounts
        }
    }

    test("the legend names the column for the three files") {
        val legend = csvReader().readAll(File(dir, CsvExporter.LEGEND_FILE)).drop(1)

        listOf("packages.csv", "classes.csv", "methods.csv").forEach { file ->
            legend.count { it[0] == file && it[1] == "Violations" } shouldBe 1
        }
    }
})
