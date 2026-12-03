package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.export.table.MetricText
import com.github.chriskn.jarlens.testdata.shown
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.xssf.usermodel.XSSFWorkbook

class ExcelCellsTest : FunSpec({
    test("whole numbers, ratios, flags and text each get the cell type and format that sorts and reads right") {
        XSSFWorkbook().use { workbook ->
            val row = workbook.createSheet("t").createRow(0)
            val cells = ExcelCells(workbook)
            listOf(7, 5_000_000_000L, 0.12345, 2.0, true, "text", Double.NaN, null, Double.POSITIVE_INFINITY)
                .forEachIndexed { i, value -> cells.write(row, i, value) }

            row.getCell(0).cellType shouldBe CellType.NUMERIC
            row.getCell(0).cellStyle.dataFormatString shouldBe "0"
            row.getCell(1).numericCellValue shouldBe 5_000_000_000.0
            row.getCell(1).cellStyle.dataFormatString shouldBe "0"
            row.getCell(2).numericCellValue shouldBe 0.123
            row.getCell(2).cellStyle.dataFormatString shouldBe "0.000"
            row.getCell(3).shown() shouldBe "2.000"
            row.getCell(4).booleanCellValue shouldBe true
            row.getCell(5).stringCellValue shouldBe "text"
            listOf(6, 7, 8).forEach { row.getCell(it).cellType shouldBe CellType.BLANK }
            (0..8).map { row.getCell(it).shown() } shouldBe
                listOf("7", "5000000000", "0.123", "2.000", "TRUE", "text", "", "", "")
        }
    }

    test("a ratio is rounded half up to three decimals, the same in every format") {
        listOf(0.1235, 0.0005, 1.0005, 2.675, 0.9995, 12.3456789, 0.0).forEach { value ->
            MetricText.format(value) shouldBe "%.3f".format(java.util.Locale.US, MetricText.round(value))
        }
        MetricText.round(0.1235) shouldBe 0.124
        MetricText.round(Double.NaN).isNaN() shouldBe true
        MetricText.format(Double.NaN) shouldBe ""
    }
})
