package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.analysis.judgment.HealthScoreCalculator
import com.github.chriskn.jarlens.analysis.summary.JarSummaryCalculator
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

class ExcelCommentsTest : FunSpec({

    fun workbook(): XSSFWorkbook {
        val result = anAnalysisResult()
        val summary = JarSummaryCalculator.calculate(result, "test.jar")
        val health = HealthScoreCalculator.calculate(summary, result)
        val file = Files.createTempFile("comments", ".xlsx").toFile().also(File::deleteOnExit)
        ExcelExporter().export(result, summary, health, file.absolutePath)
        return XSSFWorkbook(file.inputStream())
    }

    fun comments(sheet: Sheet): Map<String, String> {
        val header = sheet.getRow(0)
        return header.associate { it.stringCellValue to (it.cellComment?.string?.string ?: "") }
    }

    test("the Summary comments of JAR values say the JAR, not a package") {
        val summary = comments(workbook().getSheet("Summary"))

        summary.getValue("Classes") shouldBe "Total number of classes in the JAR"
        listOf("Total Instructions", "Avg WMC", "Max WMC", "Max Method CC").forEach {
            summary.getValue(it) shouldContain "the JAR"
            summary.getValue(it) shouldNotContain "package"
        }
    }

    test("the Summary sheet explains Max LCOM4, Avg CBO and Max CBO") {
        val summary = comments(workbook().getSheet("Summary"))

        summary.getValue("Max LCOM4") shouldBe "Maximum LCOM4 of any class"
        summary.getValue("Avg CBO") shouldBe "Average CBO (coupling between objects) of all classes"
        summary.getValue("Max CBO") shouldBe "Maximum CBO of any class"
    }

    test("the Health comments of the threshold columns name the threshold used, not a default") {
        val health = comments(workbook().getSheet("Health"))

        listOf(
            "Threshold WMC",
            "Threshold CC",
            "Threshold I",
            "Threshold CBO",
            "Threshold LCOM4",
            "Threshold H Min",
            "Threshold H Max"
        ).forEach {
            health.getValue(it) shouldContain "(used in this analysis: "
            health.getValue(it) shouldNotContain "default"
        }
    }

    test("the Packages sheet keeps its package wording") {
        comments(workbook().getSheet("Packages")).getValue("Classes") shouldBe "Total number of classes in package"
    }
})
