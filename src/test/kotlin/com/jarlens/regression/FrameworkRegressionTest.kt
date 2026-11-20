package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.CsvExporter
import com.jarlens.export.HtmlReportGenerator
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.export.exportWithExcel
import com.jarlens.export.reportHtml
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.parser.FrameworkAnnotations
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

private const val P = "fixtures.framework"

/** The service file of the fixture JAR: a comment, a nested class by binary name and a class not in the JAR. */
private val services = mapOf(
    "META-INF/services/$P.Plugin" to
        "# Plugins of the fixture\n$P.JsonPlugin\n$P.Outer\$Registered   # nested\n\n$P.Missing\n"
)

/** Reasons per class (unmerged names, without package), hand-checked against the fixture sources. */
private val expected: Map<String, List<String>> = mapOf(
    // Java
    "Plugin" to emptyList(),
    "Codec" to listOf("spi-factory"),
    "JsonCodec" to emptyList(),
    "JsonPlugin" to listOf("services", "spi-factory", "annotation:Named"),
    "Settings" to listOf("spi-factory"),
    "Helper" to emptyList(),
    "Marker" to emptyList(),
    "Outer" to emptyList(),
    "Outer\$Registered" to listOf("services"),
    "Greeter" to listOf("annotation:Component"),
    "Greeter\$Builder" to emptyList(),
    "AppConfig" to listOf("annotation:Configuration"),
    "Clock" to listOf("bean"),
    "Resource" to listOf("annotation:Path"),
    "Endpoint" to listOf("annotation:GET"),
    "Order" to listOf("annotation:JsonProperty"),
    "Line" to emptyList(),
    // Kotlin
    "KGreeter" to listOf("annotation:Component"),
    "KGreeter\$Companion" to emptyList(),
    "KOrder" to listOf("annotation:JsonProperty"),
    "KClock" to listOf("bean"),
    "KConfig" to listOf("annotation:Configuration")
)

private fun analyze(
    mergeNested: Boolean = false,
    exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT
): AnalysisResult.Success = FixtureJar.analyze(
    "fixtures/framework",
    mergeNested = mergeNested,
    exclusionFilter = exclusionFilter,
    resources = services,
    frameworkAnnotations = frameworkAnnotations
)

private fun AnalysisResult.Success.reasons(): Map<String, List<String>> =
    packages.flatMap { it.classes }.associate { it.name.removePrefix("$P.") to it.frameworkInstantiated }

class FrameworkRegressionTest : FunSpec({

    test("reasons per class") {
        analyze().reasons() shouldBe expected
    }

    test("with --merge-nested, nested reasons are united into the top-level class") {
        val merged = expected
            .filterKeys { !it.contains('$') }
            .plus("Outer" to listOf("services"))

        analyze(mergeNested = true).reasons() shouldBe merged
    }

    test("an excluded services class creates nothing") {
        val reasons = analyze(
            exclusionFilter = ExclusionFilter(classPatterns = listOf("$P.Outer\$Registered"))
        ).reasons()

        reasons["JsonPlugin"] shouldBe listOf("services", "annotation:Named")
        reasons["Codec"] shouldBe listOf("spi-factory") // still returned by JsonPlugin
    }

    test("a user annotation list adds prefixes") {
        val user = FrameworkAnnotations.parse("class fixtures/framework/Marker", "custom")
        val custom = FrameworkAnnotations.DEFAULT + user

        analyze(frameworkAnnotations = custom).reasons()["Helper"] shouldBe listOf("annotation:Marker")
    }

    context("exports") {
        val result = analyze()
        val jsonPluginReasons = listOf("services", "spi-factory", "annotation:Named")

        test("classes.csv and the Classes sheet have the reasons right after Cycles, joined with ';'") {
            val dir = Files.createTempDirectory("framework").toFile().apply { deleteOnExit() }
            CsvExporter().exportWithExcel(result, dir.path)
            val lines = File(dir, "classes.csv").readLines()
            val header = lines.first().split(',')
            val column = header.indexOf("Framework Instantiated")

            header[column - 1] shouldBe "Cycles"
            lines.single { it.startsWith("$P.JsonPlugin,") }.split(',')[column] shouldBe
                jsonPluginReasons.joinToString(";")
            lines.single { it.startsWith("$P.JsonCodec,") }.split(',')[column] shouldBe ""
            File(dir, CsvExporter.LEGEND_FILE).readText() shouldContain "classes.csv,Framework Instantiated,"

            File(dir, "metrics.xlsx").inputStream().use(::XSSFWorkbook).use { workbook ->
                val sheet = workbook.getSheet("Classes")
                val headerCell = sheet.getRow(0).getCell(column)
                headerCell.stringCellValue shouldBe "Framework Instantiated"
                headerCell.cellComment.string.string shouldContain "META-INF/services"
                val row = (1..sheet.lastRowNum).map { sheet.getRow(it) }
                    .single { it.getCell(0).stringCellValue == "$P.JsonPlugin" }
                row.getCell(column).stringCellValue shouldBe jsonPluginReasons.joinToString(";")
            }
        }

        test("app-data.json has frameworkInstantiated per class, empty when none") {
            val classes = Json.parseToJsonElement(JsonExporter().exportToString(result)).jsonObject
                .getValue("packages").jsonArray
                .flatMap { it.jsonObject.getValue("classes").jsonArray }
                .map { it.jsonObject }
                .associateBy { it.getValue("name").jsonPrimitive.content }

            classes.getValue("$P.JsonPlugin").getValue("frameworkInstantiated").jsonArray
                .map { it.jsonPrimitive.content } shouldBe jsonPluginReasons
            classes.getValue("$P.JsonCodec").getValue("frameworkInstantiated").jsonArray.size shouldBe 0
        }

        test("analysis.json has frameworkInstantiated per class") {
            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")

            llm shouldContain "\"frameworkInstantiated\""
            llm shouldContain "\"annotation:Named\""
        }

        test("the HTML report shows the reasons as a tooltip on the class") {
            val html = HtmlReportGenerator().reportHtml(result)

            html shouldContain "title=\"Framework instantiated: services; spi-factory; annotation:Named\""
        }

        test("the server report shows the reasons as a tooltip on the class") {
            val dir = Files.createTempDirectory("framework-server").toFile().apply { deleteOnExit() }
            MultiFileReportGenerator().generate(result, dir.path)

            File(dir, "index.html").readText() shouldContain "cls.frameworkInstantiated"
        }

        test("the domain class carries the reasons") {
            result.classNamed("$P.Clock").frameworkInstantiated shouldBe listOf("bean")
        }
    }
})
