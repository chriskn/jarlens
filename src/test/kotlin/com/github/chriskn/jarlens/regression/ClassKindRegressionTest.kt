package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
import com.github.chriskn.jarlens.export.html.reportHtml
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.testdata.accessorRatio
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

private const val P = "fixtures.classkinds"

/** Kind per class (unmerged names, without package), hand-checked against javap of the fixtures. */
private val expected: Map<String, String> = mapOf(
    // Java
    "JRecord" to "Record",
    "JAnnotation" to "Annotation",
    "JEnum" to "Enum",
    "JInterface" to "Interface",
    "JAbstract" to "Abstract",
    "JSingleton" to "Class",
    "JHolder" to "Class",
    "JHolder\$Companion" to "Class",
    // Kotlin
    "KFacadeKt" to "FileFacade",
    "KObject" to "Object",
    "KWithCompanion" to "Class",
    "KWithCompanion\$Companion" to "Companion",
    "KNamedCompanion" to "Class",
    "KNamedCompanion\$Factory" to "Companion",
    "KData" to "DataClass",
    "KDataObject" to "Object",
    "KSealed" to "Abstract",
    "KSealed\$Leaf" to "Class",
    "KValue" to "Class",
    "KHolder" to "Class",
    "KHolder\$Config" to "Class",
    "KHolder\$Companion" to "Companion",
    "KEnum" to "Enum",
    "KInterface" to "Interface",
    "KAnnotation" to "Annotation",
    "KAbstract" to "Abstract"
)

/** Kind labels per class; the multi-file facade KMulti and its parts (KMulti__...) are checked separately. */
private fun AnalysisResult.Success.kinds(): Map<String, String> =
    packages.flatMap { it.classes }.associate { it.name.removePrefix("$P.") to it.kind.label }

class ClassKindRegressionTest : FunSpec({

    test("kind per class") {
        val actual = analyze().kinds()

        actual.filterKeys { !it.startsWith("KMulti") } shouldBe expected
    }

    test("a multi-file facade and its parts are file facades") {
        val multi = analyze().kinds().filterKeys { it.startsWith("KMulti") }

        multi.keys.size shouldBe 3 // KMulti (k = 4) and one part per file (k = 5)
        multi.values.toSet() shouldBe setOf("FileFacade")
    }

    test("with --merge-nested the merged class keeps the kind of the top-level class") {
        val merged = analyze(mergeNested = true).kinds().filterKeys { !it.startsWith("KMulti") }

        merged shouldBe expected.filterKeys { !it.contains('$') }
    }

    context("generated methods") {
        val result = analyze()

        test("counted per class, including synthetic methods that are not in Method Count") {
            // KData: component1, component2, copy, copy$default (synthetic), equals, hashCode, toString
            result.classNamed("$P.KData").generatedMethodCount shouldBe 7
            result.classNamed("$P.JRecord").generatedMethodCount shouldBe 3
            // JEnum: values, valueOf and the synthetic $values
            result.classNamed("$P.JEnum").generatedMethodCount shouldBe 3
            result.classNamed("$P.JSingleton").generatedMethodCount shouldBe 0
        }

        test("flagged per method") {
            result.classNamed("$P.KData").methods.filter { it.isGenerated }.map { it.name }.toSet() shouldBe
                setOf("component1", "component2", "copy", "equals", "hashCode", "toString")
        }

        test("data classes and records are pure data holders once generated methods are left out") {
            result.classNamed("$P.KData").accessorRatio shouldBe 1.0
            result.classNamed("$P.JRecord").accessorRatio shouldBe 1.0
            result.classNamed("$P.JEnum").accessorRatio.isNaN() shouldBe true
        }

        test("exported as Generated Methods after Kind, and as generatedMethodCount") {
            val dir = Files.createTempDirectory("generated").toFile().apply { deleteOnExit() }
            CsvExporter().exportWithExcel(result, dir.path)
            val lines = File(dir, "classes.csv").readLines()
            val header = lines.first().split(',')
            val column = header.indexOf("Generated Methods")

            header[column - 1] shouldBe "Kind"
            lines.single { it.startsWith("$P.KData,") }.split(',')[column] shouldBe "7"
            File(dir, CsvExporter.LEGEND_FILE).readText() shouldContain "classes.csv,Generated Methods,"

            ReportJson.text(result, "classes") shouldContain "\"generatedMethods\":7"
        }
    }

    context("exports") {
        val result = analyze()

        test("classes.csv and the Classes sheet have Kind after Framework Instantiated") {
            val dir = Files.createTempDirectory("kinds").toFile().apply { deleteOnExit() }
            CsvExporter().exportWithExcel(result, dir.path)
            val lines = File(dir, "classes.csv").readLines()
            val header = lines.first().split(',')
            val column = header.indexOf("Kind")

            header[column - 1] shouldBe "Framework Instantiated"
            lines.single { it.startsWith("$P.KData,") }.split(',')[column] shouldBe "DataClass"
            File(dir, CsvExporter.LEGEND_FILE).readText() shouldContain "classes.csv,Kind,"

            File(dir, "metrics.xlsx").inputStream().use(::XSSFWorkbook).use { workbook ->
                val headerCell = workbook.getSheet("Classes").getRow(0).getCell(column)
                headerCell.stringCellValue shouldBe "Kind"
                headerCell.cellComment.string.string shouldContain "kotlin.Metadata"
            }
        }

        test("classes.json has the kind per class") {
            val classes = ReportJson.table(result, "classes").associateBy { it.getValue("class").jsonPrimitive.content }
            classes.getValue("$P.KObject").getValue("kind").jsonPrimitive.content shouldBe "Object"
            classes.getValue("$P.JRecord").getValue("kind").jsonPrimitive.content shouldBe "Record"
            classes.getValue("$P.KData").getValue("kind").jsonPrimitive.content shouldBe "DataClass"
        }

        test("the HTML report shows the kind in the class table") {
            HtmlReportGenerator().reportHtml(result) shouldContain ">FileFacade</td>"
        }
    }
})

private fun analyze(mergeNested: Boolean = false): AnalysisResult.Success =
    FixtureJar.analyze("fixtures/classkinds", mergeNested = mergeNested)
