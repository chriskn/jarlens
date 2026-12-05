package com.github.chriskn.jarlens.export.table

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/*
 * The tables of the reports have one definition each (the COLUMNS of a rows object, listed in ReportLegend). This
 * test keeps the writers and the texts to that definition: every column has a legend text, CSV, Excel and JSON carry
 * the same columns in the same order, and a column that is a metric of the registry or a value descriptor says what
 * the registry says (no second text beside it).
 */

/** The columns whose text is blank. */
private fun withoutText(columns: List<Pair<String, String>>): List<String> =
    columns.filter { (_, text) -> text.isBlank() }.map { it.first }

/**
 * The columns that name a metric or a descriptor of the registry on [level] but say something else than the registry.
 * Only the tables of packages, classes and methods hold registry metrics; the other tables hold the attributes of a
 * relation or a finding, whose names (Type, Kind, Classes) only coincide with a metric of another level.
 */
private fun otherTextThanRegistry(level: MetricLevel, columns: List<Pair<String, String>>): List<String> =
    columns.filter { (name, text) ->
        val registry = MetricMetadata.entries.filter { it.level == level && it.csvHeader == name }
            .map { it.description } +
            ValueDescriptor.entries.filter { it.level == level && it.csvHeader == name }.map { it.description }
        registry.isNotEmpty() && text !in registry
    }.map { it.first }

private val ENTITY_LEVELS = mapOf(
    "packages.csv" to MetricLevel.PACKAGE,
    "classes.csv" to MetricLevel.CLASS,
    "methods.csv" to MetricLevel.METHOD
)

/**
 * The one column that has its own text: the registry text of Cycles is the tooltip of the HTML report ("Hover over the
 * number"), the legend of the files says where the cycles are listed.
 */
private val OWN_TEXT = setOf("Cycles")

class TableColumnsIntegrationTest : FunSpec({

    val result = FixtureJar.analyze(
        "fixtures/cycles/zeta",
        "fixtures/cycles/alpha",
        "fixtures/cycles/p1",
        "fixtures/cycles/p2",
        "fixtures/cycles/p3",
        "fixtures/coupling/pkga",
        "fixtures/coupling/pkgb",
        "fixtures/cohesion",
        "fixtures/synthetics",
        "fixtures/externals"
    )
    val dir = Files.createTempDirectory("table-columns").toFile().apply { deleteOnExit() }
    CsvExporter().exportWithExcel(result, dir.path)
    JsonReportWriter().write(result, dir)
    val workbook = XSSFWorkbook(File(dir, "metrics.xlsx"))

    // The summary is a list of sections, not one table: it has a legend text per column only.
    val tables = ReportLegend.ENTRIES.filter { it.file != "summary.csv" }

    context("the guards see a broken definition") {
        test("a column without text is found") {
            withoutText(listOf("Class" to "a class", "Size" to " ")) shouldContainExactly listOf("Size")
        }

        test("a column with its own text beside the registry is found, one with the registry text is not") {
            val metric = MetricMetadata.METHOD_COUNT
            otherTextThanRegistry(metric.level, listOf(metric.csvHeader to "Count of methods")) shouldContainExactly
                listOf(metric.csvHeader)
            otherTextThanRegistry(metric.level, listOf(metric.csvHeader to metric.description)).shouldBeEmpty()
        }
    }

    context("every column has a legend text") {
        ReportLegend.ENTRIES.forEach { entry ->
            test(entry.file) {
                withoutText(entry.columns).shouldBeEmpty()
                entry.columns.map { it.first }.toSet().size shouldBe entry.columns.size
            }
        }
    }

    context("a column that is a registry metric or a value descriptor says what the registry says") {
        ENTITY_LEVELS.forEach { (file, level) ->
            test(file) {
                val columns = ReportLegend.ENTRIES.single { it.file == file }.columns
                otherTextThanRegistry(level, columns).toSet() - OWN_TEXT shouldBe emptySet()
            }
        }

        test("the own texts are not stale: each is a column that differs from the registry") {
            val differing = ENTITY_LEVELS.flatMap { (file, level) ->
                otherTextThanRegistry(level, ReportLegend.ENTRIES.single { it.file == file }.columns)
            }.toSet()

            differing shouldBe OWN_TEXT
        }
    }

    context("CSV, Excel and JSON carry the same columns in the same order") {
        tables.forEach { entry ->
            val names = entry.columns.map { it.first }

            test("${entry.file}: CSV") {
                csvReader().readAll(File(dir, entry.file)).first() shouldBe names
            }

            test("${entry.file}: Excel sheet ${entry.sheet}") {
                workbook.getSheet(entry.sheet).getRow(0).map { it.stringCellValue } shouldBe names
            }

            test("${entry.file}: JSON") {
                val rows = Json.parseToJsonElement(File(dir, entry.file.removeSuffix(".csv") + ".json").readText())
                    .jsonObject.values.filterIsInstance<JsonArray>().single()
                check(rows.isNotEmpty()) { "${entry.file} has no row in the fixture, its JSON keys cannot be read" }
                rows.first().jsonObject.keys.toList() shouldBe names.map { SummaryReport.camel(it) }
            }
        }
    }
})
