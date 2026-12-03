package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.export.table.row.CycleComponentRows
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** A tangle of thousands of classes does not fit into one Excel cell (32,767 characters); the CSV keeps all of it. */
class CycleComponentExcelTest : FunSpec({

    val members = (1..2000).map { "com.example.generated.package%04d.SomeLongClassName%04d".format(it, it) }
    val component = CycleComponent(
        id = "CLSSCC_001",
        level = CycleLevel.CLASS,
        members = members,
        paths = 7,
        parentChildOnly = false,
        hubs = emptyList(),
        backEdges = emptyList()
    )
    val result = anAnalysisResult(cycleComponents = CycleComponents(emptyList(), listOf(component)))

    test("the CSV row keeps every member") {
        CycleComponentRows.rows(result).single().last() shouldBe members.joinToString(";")
    }

    test("the Excel cell of the members is cut below the cell limit, at a member, with a marker") {
        val dir = Files.createTempDirectory("long-members").toFile().apply { deleteOnExit() }
        XlsxReportWriter().write(result, dir)

        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            val row = workbook.getSheet(CycleComponentRows.SHEET).getRow(1)
            val cell = row.getCell(CycleComponentRows.HEADERS.size - 1)
            val text = cell.stringCellValue

            (text.length <= ExcelText.MAX_CELL_LENGTH) shouldBe true
            text shouldStartWith members.first()
            text shouldEndWith "(cut: the whole text is in the CSV and JSON files)"
            text.substringBefore(" ... (cut").split(";").all { it in members } shouldBe true
        }
    }

    test("a text that fits is left alone") {
        ExcelText.fit("a;b;c", "see csv") shouldBe "a;b;c"
    }

    test("a text without a separator is cut at the limit") {
        val text = ExcelText.fit("x".repeat(40_000), "see csv")

        text.length shouldBe ExcelText.MAX_CELL_LENGTH
        text shouldEndWith " ... (cut: see csv)"
    }
})
