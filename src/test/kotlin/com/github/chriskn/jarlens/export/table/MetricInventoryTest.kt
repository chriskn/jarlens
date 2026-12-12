package com.github.chriskn.jarlens.export.table

import com.github.chriskn.jarlens.export.excelPath
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.report.ReportDataWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

/*
 * The inventory of 18-04 step 1 (see 18-04-INVENTORY.md): every column of the tabular outputs (CSV and Excel) is
 * a metric of the registry on the level of its table, a value descriptor (property, classification, relation), or an
 * identity column named here, so that a new column cannot appear unclassified. The Health sheet is the one open
 * part: its values join the registry (category HEALTH) in 18-05.
 */

// Identity and owner columns: not metrics and not descriptors of a property or classification.
private val IDENTITY = mapOf(
    "packages.csv" to setOf("Package", "Violations", "Hotspot Count", "Hotspot Lists", "Component"),
    "classes.csv" to setOf("Class", "Package", "Violations", "Hotspot Count", "Hotspot Lists", "Component"),
    "methods.csv" to setOf("Package", "Class", "Method", "Descriptor", "Violations")
)

// The Summary sheet: identity, then 33 JAR-level metrics, all of them in the registry (level JAR).
private val SUMMARY_IDENTITY = listOf("JAR", "Analysis Date")
private val SUMMARY_METRICS = listOf(
    "Packages", "Classes", "Abstract Classes", "Interfaces", "Enums",
    "Methods", "Public Methods", "Protected Methods", "Package-Private Methods", "Private Methods",
    "Total Instructions", "Avg Instructions Per Class", "Max Instructions Per Class",
    "Cycles", "Packages In Cycles", "Package Tangle %",
    "Avg Ca", "Max Ca", "Avg Ce", "Max Ce", "Avg Instability", "Min Instability", "Max Instability",
    "Avg WMC", "Max WMC", "Avg Method CC", "Max Method CC",
    "Avg LCOM4", "Max LCOM4", "Avg Package Cohesion",
    "Avg CBO", "Max CBO", "Public Classes %"
)

// The Health sheet: identity, then the health scores, violation counts and threshold values (HEALTH, 18-05).
private val HEALTH_IDENTITY = listOf("JAR", "Analysis Date")
private val HEALTH_VALUES = listOf(
    "Overall Health", "Coupling Health", "Complexity Health", "Cohesion Health", "Design Quality Health",
    "Total Violations", "Structural Violations", "Coupling Violations", "Complexity Violations", "Cohesion Violations",
    "Cycle Paths", "Unstable Packages", "Highly Coupled Packages", "God Classes",
    "High Complexity Classes", "Low Cohesion Classes", "Complex Methods",
    "Threshold WMC", "Threshold CC", "Threshold I", "Threshold CBO", "Threshold LCOM4",
    "Threshold H Min", "Threshold H Max"
)

private val LEVELS = mapOf(
    "packages.csv" to MetricLevel.PACKAGE,
    "classes.csv" to MetricLevel.CLASS,
    "methods.csv" to MetricLevel.METHOD
)
private val SHEETS = mapOf("packages.csv" to "Packages", "classes.csv" to "Classes", "methods.csv" to "Methods")

@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class MetricInventoryTest : FunSpec({
    lateinit var dir: File
    lateinit var export: CsvExporter.CsvExportResult

    beforeSpec {
        dir = createTempDirectory("metric-inventory").toFile()
        val result = anAnalysisResult(
            packages = listOf(aPackage("com.a", listOf(aClass("com.a.A", listOf(aMethod("m")))))),
            cycles = listOf(listOf("com.a", "com.b", "com.a"))
        )
        export = CsvExporter().exportWithExcel(result, dir.path)
    }

    afterSpec { dir.toPath().deleteRecursively() }

    fun csvHeader(file: String): List<String> {
        val path = when (file) {
            "packages.csv" -> export.packagesPath
            "classes.csv" -> export.classesPath
            else -> export.methodsPath
        }
        return csvReader().readAll(File(path)).first()
    }

    fun sheetHeader(sheet: String): List<String> =
        XSSFWorkbook(FileInputStream(export.excelPath)).use { wb ->
            wb.getSheet(sheet).getRow(0).map { it.stringCellValue }
        }

    fun metrics(level: MetricLevel) = MetricMetadata.entries.filter { it.level == level }.map { it.csvHeader }.toSet()

    fun descriptors(level: MetricLevel) =
        ValueDescriptor.entries.filter { it.level == level }.map { it.csvHeader }.toSet()

    fun unclassified(file: String, header: List<String>): List<String> {
        val level = LEVELS.getValue(file)
        val known = metrics(level) + descriptors(level) + IDENTITY.getValue(file)
        return header.filter { it !in known }
    }

    context("every column of a CSV file and of its Excel sheet is a registry metric or a named value") {
        LEVELS.keys.forEach { file ->
            test(file) {
                unclassified(file, csvHeader(file)).shouldBeEmpty()
                unclassified(file, sheetHeader(SHEETS.getValue(file))).shouldBeEmpty()
                sheetHeader(SHEETS.getValue(file)) shouldBe csvHeader(file)
            }
        }
    }

    test("the identity list holds no stale name, no metric and no descriptor") {
        LEVELS.forEach { (file, level) ->
            val named = IDENTITY.getValue(file)
            (named - csvHeader(file).toSet()).shouldBeEmpty()
            named.intersect(metrics(level) + descriptors(level)).shouldBeEmpty()
        }
    }

    test("the report data names the columns of the three tables as the CSV files do, so none is unclassified") {
        val reportDir = createTempDirectory("metric-inventory-report").toFile()
        val result = anAnalysisResult(
            packages = listOf(aPackage("com.a", listOf(aClass("com.a.A", listOf(aMethod("m")))))),
            cycles = listOf(listOf("com.a", "com.b", "com.a"))
        )
        ReportDataWriter().write(result, reportDir)
        val legend = Json.parseToJsonElement(
            File(reportDir, "report/data/legend.js").readText().substringAfter("] = ").removeSuffix(";\n")
        ).jsonObject.getValue("files").jsonArray.map { it.jsonObject }

        LEVELS.keys.forEach { file ->
            val keys = legend.single { it.getValue("file").jsonPrimitive.content == file.removeSuffix(".csv") }
                .getValue("columns").jsonArray.map { it.jsonObject.getValue("key").jsonPrimitive.content }

            // the report adds the violations per severity to the CSV columns
            keys.filter { !it.startsWith("violations") || it == "violations" } shouldBe
                csvHeader(file).map { SummaryReport.camel(it) }
        }
        reportDir.toPath().deleteRecursively()
    }

    test("the Summary sheet has 2 identity columns and 33 JAR metrics, in this order") {
        sheetHeader("Summary") shouldBe SUMMARY_IDENTITY + SUMMARY_METRICS
        SUMMARY_METRICS.size shouldBe 33
        (SUMMARY_METRICS.toSet() - metrics(MetricLevel.JAR)).shouldBeEmpty()
    }

    test("the Health sheet has 2 identity columns and the health values, in this order") {
        sheetHeader("Health") shouldBe HEALTH_IDENTITY + HEALTH_VALUES
    }
})
