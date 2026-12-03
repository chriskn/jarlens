package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
import com.github.chriskn.jarlens.export.html.reportHtml
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

private const val P = "fixtures.classkinds"

/** The Source File column: the file a class was compiled from, the fallback key for joining with gitlens. */
class SourceFileRegressionTest : FunSpec({

    // class (without package) to the file of the SourceFile attribute, hand-checked against javap of the fixtures
    val expected = mapOf(
        "KData" to "KKinds.kt",
        "KWithCompanion\$Companion" to "KKinds.kt",
        "KFacadeKt" to "KFacade.kt",
        "JRecord" to "JRecord.java",
        "JHolder\$Companion" to "JHolder.java"
    )

    context("merged and unmerged") {
        for (merge in listOf(false, true)) {
            val result = FixtureJar.analyze("fixtures/classkinds", mergeNested = merge)
            val dir = Files.createTempDirectory("source-file").toFile().apply { deleteOnExit() }
            CsvExporter().exportWithExcel(result, dir.path)
            val header = File(dir, "classes.csv").readLines().first().split(',')
            val column = header.indexOf("Source File")

            test("classes.csv ends with Source File (mergeNested=$merge)") {
                column shouldBe header.lastIndex
                File(dir, CsvExporter.LEGEND_FILE).readText() shouldContain "classes.csv,Source File,"
            }

            test("every format has the file of each class (mergeNested=$merge)") {
                val csv = File(dir, "classes.csv").readLines().drop(1).map { it.split(',') }.associateBy { it.first() }
                val json = ReportJson.table(
                    result,
                    "classes"
                ).associateBy { it.getValue("class").jsonPrimitive.content }
                val html = HtmlReportGenerator().reportHtml(result)
                XSSFWorkbook(File(dir, "metrics.xlsx")).use { workbook ->
                    val sheet = workbook.getSheet("Classes")
                    sheet.getRow(0).getCell(column).stringCellValue shouldBe "Source File"
                    val xlsx = (1..sheet.lastRowNum).associate {
                        sheet.getRow(it).getCell(0).stringCellValue to sheet.getRow(it).getCell(column).stringCellValue
                    }
                    for ((name, file) in expected) {
                        val fqn = "$P.$name"
                        if (fqn !in csv) continue // merged away
                        csv.getValue(fqn)[column] shouldBe file
                        xlsx.getValue(fqn) shouldBe file
                        json.getValue(fqn).getValue("sourceFile").jsonPrimitive.content shouldBe file
                        html shouldContain ">$file</td>"
                    }
                }
                csv.getValue("$P.KData")[column] shouldBe "KKinds.kt"
            }
        }
    }
})
