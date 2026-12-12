package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.testdata.accessorRatio
import com.github.chriskn.jarlens.testdata.packageMetrics
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

private const val P = "fixtures.datashare"

/**
 * Data Class Share: classes with kind DataClass or Record, or with Accessor Ratio >= 0.5, each once, over all
 * classes of the package. The model package has 4 data classes of 6: Point (record), Customer (bean),
 * Half (Accessor Ratio 0.5) and KOrder (data class); Repository (interface) and Pricing (logic) are not data.
 */
class DataClassShareRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/datashare/model", "fixtures/datashare/service")

    test("the fixture classes have the expected kinds and ratios") {
        result.classNamed("$P.model.Half").accessorRatio shouldBe 0.5
        result.classNamed("$P.model.KOrder").accessorRatio shouldBe 1.0 // also a data class: counted once
        result.classNamed("$P.model.Repository").accessorRatio.isNaN() shouldBe true
    }

    test("share per package") {
        result.packageMetrics.getValue("$P.model").dataClassShare shouldBe (4.0 / 6).plusOrMinus(1e-9)
        result.packageMetrics.getValue("$P.service").dataClassShare shouldBe 0.0
    }

    test("packages.csv and the Packages sheet have Data Class Share after Cycles") {
        val dir = Files.createTempDirectory("datashare").toFile().apply { deleteOnExit() }
        CsvExporter().exportWithExcel(result, dir.path)
        val lines = File(dir, "packages.csv").readLines()
        val header = lines.first().split(',')

        header.takeLast(5) shouldBe
            listOf("Data Class Share", "Violations", "Hotspot Count", "Hotspot Lists", "Component")
        val shareColumn = header.indexOf("Data Class Share")
        lines.single { it.startsWith("$P.model,") }.split(',')[shareColumn] shouldBe "0.667"
        lines.single { it.startsWith("$P.service,") }.split(',')[shareColumn] shouldBe "0.000"
        File(dir, CsvExporter.LEGEND_FILE).readText() shouldContain "packages.csv,Data Class Share,"

        File(dir, "metrics.xlsx").inputStream().use(::XSSFWorkbook).use { workbook ->
            val headerRow = workbook.getSheet("Packages").getRow(0)
            val last = headerRow.getCell(headerRow.lastCellNum - 5)
            last.stringCellValue shouldBe "Data Class Share"
            last.cellComment.string.string shouldContain "Accessor Ratio"
        }
    }

    test("packages.json has dataClassShare per package") {
        val shares = ReportJson.table(result, "packages").map { it.getValue("dataClassShare").jsonPrimitive.double }

        shares.any { it == 0.0 } shouldBe true
        shares.any { it == 0.667 } shouldBe true
    }
})
