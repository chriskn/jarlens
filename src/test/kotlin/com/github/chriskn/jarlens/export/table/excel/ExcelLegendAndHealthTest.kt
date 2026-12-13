package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.table.ReportLegend
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.shown
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The Excel workbook: a Health sheet that says what it counts, and a Legend sheet like metrics-legend.csv. */
class ExcelLegendAndHealthTest : FunSpec({

    val tangle = CycleComponent(
        "PKGSCC_001",
        CycleLevel.PACKAGE,
        listOf("a", "b", "c"),
        7,
        false,
        emptyList(),
        emptyList()
    )
    val result = anAnalysisResult(
        packages = listOf("a", "b", "c").map { aPackage(it, listOf(aClass("$it.C"))) },
        cycles = listOf(listOf("a", "b", "a"), listOf("b", "c", "b"), listOf("a", "c", "a")),
        cycleComponents = CycleComponents(listOf(tangle), emptyList())
    )
    val dir = Files.createTempDirectory("excel-legend").toFile().apply { deleteOnExit() }
        .also { CsvExporter().exportWithExcel(result, it.path) }
    val workbook = XSSFWorkbook(File(dir, "metrics.xlsx").inputStream())

    fun Sheet.header(): List<String> = getRow(0).map { it.stringCellValue }

    context("the Health sheet") {
        val health = workbook.getSheet("Health")

        test("the path count is labeled as paths, not as cycles") {
            ("Cycles Count" in health.header()) shouldBe false
            ("Package Cycles" in health.header()) shouldBe true
        }

        test("the column holds the path count, next to the structural violations that count the components") {
            val column = health.header().indexOf("Package Cycles")
            val structural = health.header().indexOf("Structural Violations")

            health.getRow(1).getCell(column).shown() shouldBe result.health.cyclesCount.toString()
            health.getRow(1).getCell(structural).shown() shouldBe result.health.structuralViolations.toString()
        }

        test("the header comments say what is counted: paths, components, and counts after the filter") {
            fun comment(header: String) =
                health.getRow(0).getCell(health.header().indexOf(header)).cellComment.string.string

            comment("Package Cycles") shouldContain "cycles"
            comment("Package Cycles") shouldContain "tangles"
            comment("Structural Violations") shouldContain "tangle"
            comment("Coupling Health") shouldContain "class tangles"
            comment("Design Quality Health") shouldContain "packages in tangles"
            comment("God Classes") shouldContain "after the filter"
            comment("Total Violations") shouldContain "after the filter"
        }
    }

    context("the Legend sheet") {
        val legend = workbook.getSheet("Legend")
        val rows = (1..legend.lastRowNum).map { r -> legend.getRow(r).map { it.stringCellValue } }

        test("it is the last sheet of the workbook") {
            workbook.getSheetName(workbook.numberOfSheets - 1) shouldBe "Legend"
        }

        test("it has the columns Sheet, Column and Description") {
            legend.header() shouldBe listOf("Sheet", "Column", "Description")
        }

        test("it describes every column that metrics-legend.csv describes, under the name of the sheet") {
            val csv = csvReader().readAll(File(dir, CsvExporter.LEGEND_FILE)).drop(1)

            rows.size shouldBe csv.size
            rows.map { it[1] to it[2] } shouldBe csv.map { it[1] to it[2] }
        }

        test("every sheet it names is a sheet of the workbook") {
            val sheets = (0 until workbook.numberOfSheets).map { workbook.getSheetName(it) }.toSet()

            rows.map { it[0] }.toSet().all { it in sheets } shouldBe true
            rows.map { it[0] }.toSet() shouldBe setOf(
                "Packages", "Classes", "Methods", "Violations", "Package Dependencies", "Class Dependencies",
                "Tangles", "Tangle Members", "Tangle Back Edges", "External Dependencies", "Nodes",
                "Synthetic Methods",
                "Overview"
            )
        }

        test("the file names of the CSV legend map to the sheets") {
            ReportLegend.ENTRIES.map { it.file to it.sheet }.first { it.first == "summary.csv" } shouldBe
                ("summary.csv" to "Overview")
            ReportLegend.ENTRIES.map { it.file }.toSet().size shouldBe ReportLegend.ENTRIES.size
        }
    }
})
