package com.jarlens.export

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import com.jarlens.FixtureJar
import com.jarlens.analyzer.PackageAnalyzer
import com.jarlens.analyzer.RunInfo
import com.jarlens.export.json.JsonReportWriter
import com.jarlens.export.table.ClassRows
import com.jarlens.export.table.CsvExporter
import com.jarlens.export.table.MethodRows
import com.jarlens.export.table.PackageRows
import com.jarlens.export.table.SummaryReport
import com.jarlens.export.table.ViolationRows
import com.jarlens.export.table.XlsxReportWriter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.findings.ViolationType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The summary and the violations in CSV, Excel and JSON: the same parts and the same numbers. */
class SummaryAndViolationsExportTest : FunSpec({

    val packages = listOf(
        "fixtures/cycles/zeta",
        "fixtures/cycles/alpha",
        "fixtures/cycles/p1",
        "fixtures/cycles/p2",
        "fixtures/cycles/p3",
        "fixtures/coupling/pkga",
        "fixtures/coupling/pkgb",
        "fixtures/cohesion",
        "fixtures/metrics"
    )
    val jar = FixtureJar.build(packages)
    val result: AnalysisResult.Success = PackageAnalyzer(info = RunInfo("1.2.3", top = 3))
        .analyze(jar.path) as AnalysisResult.Success

    fun outputDir(): File = Files.createTempDirectory("summary-export").toFile().apply { deleteOnExit() }

    fun csv(dir: File, name: String): List<List<String>> = csvReader().readAll(File(dir, name))

    val dir = outputDir().also {
        CsvExporter().write(result, it)
        XlsxReportWriter().write(result, it)
        JsonReportWriter().write(result, it)
    }
    val summaryJson = Json.parseToJsonElement(File(dir, "summary.json").readText()).jsonObject
    val violationsJson = Json.parseToJsonElement(File(dir, "violations.json").readText()).jsonObject

    test("the fixture has violations, or the checks below would prove nothing") {
        (result.violations.summary.total > 0) shouldBe true
    }

    test("violations.csv has one row per violation under the documented columns") {
        val rows = csv(dir, "violations.csv")

        rows.first() shouldBe ViolationRows.HEADERS
        rows.drop(1) shouldHaveSize result.violations.summary.total
        rows.drop(1).forEach { row ->
            row shouldHaveSize ViolationRows.HEADERS.size
            row[0].shouldNotBeBlank()
        }
    }

    test("summary.csv is the long table of the summary: sections in order, ranked entries with rank and subject") {
        val rows = csv(dir, "summary.csv")

        rows.first() shouldBe SummaryReport.HEADERS
        rows.drop(1).map { it[0] }.distinct() shouldBe SummaryReport.sections(result).map { it.title }
            .filter { title -> rows.any { it[0] == title } }
        val topMethods = rows.drop(1).filter { it[0] == "Top Methods" }
        topMethods.map { it[1] }.distinct() shouldBe listOf("1", "2", "3")
        topMethods.forEach { it[2].shouldNotBeBlank() }
        rows.drop(1).filter { it[0] == "Provenance" }.forEach { (it[1] to it[2]) shouldBe ("" to "") }
    }

    test("the provenance names the JAR, the version and the options") {
        val provenance = summaryJson["provenance"]!!.jsonObject

        provenance["jar"]!!.jsonPrimitive.content shouldBe jar.name
        provenance["jarlensVersion"]!!.jsonPrimitive.content shouldBe "1.2.3"
        provenance["top"]!!.jsonPrimitive.int shouldBe 3
        provenance["mergeNested"]!!.jsonPrimitive.content shouldBe "false"
        provenance["excludedClasses"]!!.jsonPrimitive.int shouldBe 0
    }

    test("summary.json starts with its schema version and nests the sections") {
        summaryJson.keys.first() shouldBe "schemaVersion"
        summaryJson["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.SCHEMA_VERSION
        summaryJson.keys.toList() shouldBe listOf("schemaVersion") + SummaryReport.sections(result)
            .map { SummaryReport.camel(it.title) }
        val first = summaryJson["topMethods"]!!.jsonArray.first().jsonObject
        first["rank"]!!.jsonPrimitive.int shouldBe 1
        first.keys.toList() shouldBe listOf("rank", "method", "cyclomaticComplexity", "instructions")
        summaryJson["topMethods"]!!.jsonArray shouldHaveSize 3
        summaryJson["violationsByType"]!!.jsonObject.keys shouldBe ViolationType.entries.map { it.name }.toSet()
    }

    test("violations.json has the schema version and one object per violation with the CSV values") {
        violationsJson["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.SCHEMA_VERSION
        val violations = violationsJson["violations"]!!.jsonArray
        violations shouldHaveSize result.violations.summary.total
        val csvRows = csv(dir, "violations.csv").drop(1)
        violations.zip(csvRows).forEach { (json, row) ->
            val obj: JsonObject = json.jsonObject
            obj["id"]!!.jsonPrimitive.content shouldBe row[0]
            obj["type"]!!.jsonPrimitive.content shouldBe row[1]
            obj["severity"]!!.jsonPrimitive.content shouldBe row[2]
            obj["title"]!!.jsonPrimitive.content shouldBe row[14]
        }
    }

    test("a cycle violation carries its whole path, in CSV and in JSON") {
        (result.cycles.isNotEmpty()) shouldBe true
        val rows = csv(dir, "violations.csv")
        val cycleColumn = rows.first().indexOf("Cycle")
        val typeColumn = rows.first().indexOf("Type")
        val cycleRows = rows.drop(1).filter { it[typeColumn] == "CIRCULAR_DEPENDENCY" }

        rows.first().last() shouldBe "Cycle"
        cycleRows.map { it[cycleColumn] } shouldBe result.cycles.map { it.joinToString(" -> ") }
        rows.drop(1).filter { it[typeColumn] != "CIRCULAR_DEPENDENCY" }.forEach { it[cycleColumn] shouldBe "" }

        val json = violationsJson["violations"]!!.jsonArray.map { it.jsonObject }
        json.filter { it["type"]!!.jsonPrimitive.content == "CIRCULAR_DEPENDENCY" }
            .map { v -> v["cycle"]!!.jsonArray.map { it.jsonPrimitive.content } } shouldBe result.cycles
        json.filter { it["type"]!!.jsonPrimitive.content != "CIRCULAR_DEPENDENCY" }
            .forEach { it["cycle"] shouldBe JsonNull }
    }

    test("the same numbers in CSV, Excel and JSON") {
        val total = result.violations.summary.total
        val summaryRows = csv(dir, "summary.csv").drop(1)
        fun scalar(section: String, metric: String) = summaryRows.first { it[0] == section && it[3] == metric }[4]

        scalar("Violations", "Total") shouldBe total.toString()
        summaryJson["violations"]!!.jsonObject["total"]!!.jsonPrimitive.int shouldBe total
        scalar("Size", "Classes") shouldBe csv(dir, "classes.csv").drop(1).size.toString()
        summaryJson["size"]!!.jsonObject["classes"]!!.jsonPrimitive.int shouldBe
            csv(dir, "classes.csv").drop(1).size

        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            workbook.getSheet("Violations").lastRowNum shouldBe total
            workbook.getSheet("Overview").lastRowNum shouldBe summaryRows.size
            val overview = workbook.getSheet("Overview")
            overview.getRow(0).getCell(0).stringCellValue shouldBe "Section"
            val totalRow = (1..overview.lastRowNum).map { overview.getRow(it) }
                .first { it.getCell(0).stringCellValue == "Violations" && it.getCell(3).stringCellValue == "Total" }
            totalRow.getCell(4).numericCellValue.toInt() shouldBe total
        }
    }

    fun entities(name: String) = Json.parseToJsonElement(File(dir, "$name.json").readText()).jsonObject

    test("packages.json, classes.json and methods.json carry every CSV column, row for row") {
        mapOf(
            "packages" to PackageRows.HEADERS,
            "classes" to ClassRows.HEADERS,
            "methods" to MethodRows.HEADERS
        ).forEach { (name, headers) ->
            val json = entities(name)
            val csvRows = csv(dir, "$name.csv").drop(1)
            val objects = json[name]!!.jsonArray

            json.keys.toList() shouldBe listOf("schemaVersion", name)
            json["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.SCHEMA_VERSION
            objects shouldHaveSize csvRows.size
            objects.first().jsonObject.keys.toList() shouldBe headers.map { SummaryReport.camel(it) }
            headers.map { SummaryReport.camel(it) }.toSet() shouldHaveSize headers.size
            objects.zip(csvRows).forEach { (obj, row) ->
                obj.jsonObject.values.first().jsonPrimitive.content shouldBe row.first()
            }
        }
    }

    test("numbers are numbers, flags are flags and an undefined ratio is null in the entity files") {
        val classes = entities("classes")["classes"]!!.jsonArray.map { it.jsonObject }
        val csvClasses = csv(dir, "classes.csv")
        val header = csvClasses.first()
        val tccColumn = header.indexOf("TCC")

        classes.first()["methodCount"]!!.jsonPrimitive.int shouldBe
            csvClasses[1][header.indexOf("Method Count")].toInt()
        classes.forEachIndexed { i, obj ->
            val text = csvClasses[i + 1][tccColumn]
            if (text == "N/A") {
                obj["tcc"] shouldBe JsonNull
            } else {
                // the CSV rounds to three decimals, the JSON keeps the value
                obj["tcc"]!!.jsonPrimitive.double shouldBe (text.toDouble() plusOrMinus 0.0005)
            }
        }
        (classes.any { it["tcc"] == JsonNull }) shouldBe true
        val methods = entities("methods")["methods"]!!.jsonArray.map { it.jsonObject }
        methods.first()["isLambda"]!!.jsonPrimitive.boolean shouldBe csv(dir, "methods.csv")[1][5].toBoolean()
    }

    test("the dependency reports list every edge of the code graph in CSV, JSON and Excel") {
        val packageEdges = result.graph.packageDependencies()
        val classEdges = result.graph.classes().sumOf { result.graph.dependenciesOf(it).size }
        (packageEdges.isNotEmpty() && classEdges > 0) shouldBe true

        val packageCsv = csv(dir, "package-dependencies.csv")
        packageCsv.first() shouldBe listOf("From", "To", "Classes")
        packageCsv.drop(1).map { Triple(it[0], it[1], it[2].toInt()) } shouldBe
            packageEdges.map { Triple(it.from, it.to, it.classCount) }

        val classCsv = csv(dir, "class-dependencies.csv")
        classCsv.first() shouldBe listOf("From", "To", "Type")
        classCsv.drop(1) shouldHaveSize classEdges
        classCsv.drop(1).forEach { it[2] shouldBe result.graph.dependenciesOf(it[0])[it[1]]!!.name }

        val packageJson = entities("package-dependencies")
        packageJson.keys.toList() shouldBe listOf("schemaVersion", "dependencies")
        packageJson["dependencies"]!!.jsonArray shouldHaveSize packageEdges.size
        packageJson["dependencies"]!!.jsonArray.first().jsonObject.keys.toList() shouldBe
            listOf("from", "to", "classes")
        val classJson = entities("class-dependencies")["dependencies"]!!.jsonArray
        classJson shouldHaveSize classEdges
        classJson.first().jsonObject.keys.toList() shouldBe listOf("from", "to", "type")

        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            workbook.getSheet("Package Dependencies").lastRowNum shouldBe packageEdges.size
            workbook.getSheet("Class Dependencies").lastRowNum shouldBe classEdges
        }
    }

    test("the legend describes the columns of violations.csv and summary.csv") {
        val legend = csv(dir, CsvExporter.LEGEND_FILE).drop(1)

        legend.filter { it[0] == "violations.csv" }.map { it[1] } shouldBe ViolationRows.HEADERS
        legend.filter { it[0] == "summary.csv" }.map { it[1] } shouldBe SummaryReport.HEADERS
        legend.filter { it[0] == "package-dependencies.csv" }.map { it[1] } shouldBe listOf("From", "To", "Classes")
        legend.filter { it[0] == "class-dependencies.csv" }.map { it[1] } shouldBe listOf("From", "To", "Type")
    }
})
