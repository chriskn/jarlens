package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.summary.ReviewCandidate
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContainIgnoringCase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The review candidates in the summary: a pre-selection for a human, in every format, without a verdict. */
class ReviewCandidateExportTest : FunSpec({

    fun dominant(name: String, usedBy: Int = 0, framework: List<String> = emptyList()): Class = aClass(
        name,
        listOf(
            aMethod("hot", cyclomaticComplexity = 30, maxLocals = 20, firstLine = 12, instructionCount = 300),
            aMethod("small", cyclomaticComplexity = 1)
        ),
        incomingDependencies = (1..usedBy).map { aDependency("com.user.U$it", name) }.toSet(),
        frameworkInstantiated = framework
    )

    val broad =
        aClass("com.example.CheckUtil", (1..45).map { aMethod("m$it", cyclomaticComplexity = 3, maxLocals = 2) })
    val result = anAnalysisResult(
        packages = listOf(
            aPackage(
                "com.example",
                listOf(
                    dominant("com.example.Selector", usedBy = 3, framework = listOf("annotation:Entity", "bean")),
                    dominant("com.example.Quiet"),
                    broad
                )
            )
        )
    )
    val candidates: List<ReviewCandidate> = result.report.dominantMethod
    val dir = Files.createTempDirectory("candidates").toFile().apply { deleteOnExit() }.also {
        CsvExporter().write(result, it)
        JsonReportWriter().write(result, it)
        XlsxReportWriter().write(result, it)
    }
    val summaryText = File(dir, "summary.json").readText()
    fun rowsOf(key: String) = Json.parseToJsonElement(summaryText).jsonObject[key]!!.jsonArray.map { it.jsonObject }
    val rows = rowsOf("dominantMethod")
    val broadRows = rowsOf("broadClasses")

    test("the fixture has candidates in both lists, or the checks prove nothing") {
        result.report.broadClasses.map { it.className } shouldBe listOf("com.example.CheckUtil")
        candidates.first().className shouldBe "com.example.Selector" // the heavily used class first
    }

    test("summary.json lists one object per candidate with the fields of the requirement") {
        rows.size shouldBe candidates.size
        rows.first().keys.toList() shouldBe listOf(
            "rank", "class", "package", "kind", "reasons", "topMethod", "ca", "cbo", "lcom4",
            "frameworkInstantiated", "impact", "wmc"
        )
        val first = rows.first()
        first["class"]!!.jsonPrimitive.content shouldBe "com.example.Selector"
        first["reasons"]!!.jsonArray.map { it.jsonPrimitive.content } shouldBe
            listOf("maxCc=30", "topMethodMaxLocals=20")
        first["ca"]!!.jsonPrimitive.int shouldBe 3
        first["impact"]!!.jsonPrimitive.int shouldBe 30 * 4
        first["frameworkInstantiated"]!!.jsonArray.map { it.jsonPrimitive.content } shouldBe
            listOf("annotation:Entity", "bean")
    }

    test("the top method is an object with its name, descriptor, complexity, first line and locals") {
        val top = rows.first()["topMethod"]!!.jsonObject

        top.keys.toList() shouldBe
            listOf("name", "descriptor", "cyclomaticComplexity", "firstLine", "maxLocals", "declaringClass")
        top["declaringClass"]!!.jsonPrimitive.content shouldBe "com.example.Selector"
        top["name"]!!.jsonPrimitive.content shouldBe "hot"
        top["cyclomaticComplexity"]!!.jsonPrimitive.int shouldBe 30
        top["firstLine"]!!.jsonPrimitive.int shouldBe 12
        top["maxLocals"]!!.jsonPrimitive.int shouldBe 20
    }

    test("a method without debug info has a null first line") {
        val broadRow = broadRows.first()

        broadRow["topMethod"]!!.jsonObject["firstLine"] shouldBe JsonNull
    }

    test("every candidate is a class of classes.csv") {
        val classes = csvReader().readAll(File(dir, "classes.csv")).drop(1).map { it[0] }.toSet()

        candidates.forEach { (it.className in classes) shouldBe true }
    }

    test("summary.csv has the class as the subject and one row per field, the reasons joined") {
        val csv = csvReader().readAll(File(dir, "summary.csv")).drop(1).filter { it[0] == "Dominant method" }
        val first = csv.filter { it[1] == "1" }.associate { it[3] to it[4] }

        csv.map { it[2] }.distinct() shouldBe candidates.map { it.className }
        first["Reasons"] shouldBe "maxCc=30; topMethodMaxLocals=20"
        first["Top Method"] shouldBe "hot()V (CC 30, line 12, 20 locals)"
        first["Ca"] shouldBe "3"
        first["Impact"] shouldBe "120"
        first["Framework Instantiated"] shouldBe "annotation:Entity; bean"
    }

    test("the Overview sheet has the same rows") {
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            val sheet = workbook.getSheet("Overview")
            val sections = (1..sheet.lastRowNum).map { sheet.getRow(it).getCell(0).stringCellValue }

            sections.count { it == "Dominant method" } shouldBe candidates.size * 10
        }
    }

    test("the counts before the cut, and the classes the flat switch filter dropped, are in the summary") {
        val counts = Json.parseToJsonElement(summaryText).jsonObject["reviewCandidateCounts"]!!.jsonObject

        counts.keys.toList() shouldBe listOf("dominantMethod", "broadClasses", "droppedAsFlatSwitch")
        counts["dominantMethod"]!!.jsonPrimitive.int shouldBe 2
        counts["broadClasses"]!!.jsonPrimitive.int shouldBe 1
        counts["droppedAsFlatSwitch"]!!.jsonPrimitive.int shouldBe 0
        val csvCounts = csvReader().readAll(File(dir, "summary.csv")).filter { it[0] == "Review Candidate Counts" }
            .associate { it[3] to it[4] }
        csvCounts["Dominant Method"] shouldBe "2"
        csvCounts["Dropped As Flat Switch"] shouldBe "0"
    }

    test("a ranked row is one line of summary.json, the rest is indented, so the file stays small") {
        val lines = summaryText.lines()
        val rankedRows = lines.filter { it.startsWith("    {\"rank\":") }

        (rankedRows.size >= candidates.size + result.report.topMethods.size) shouldBe true
        rankedRows.first { it.contains("\"class\":\"com.example.Selector\"") }.trimEnd(',').endsWith("}") shouldBe true
        lines.first() shouldBe "{"
        lines.any { it.startsWith("  \"dominantMethod\": [") } shouldBe true
        lines.any { it.startsWith("  \"health\": {") } shouldBe true
    }

    test("the new section never says God class or Brain class") {
        val section = (rows + broadRows).toString()
        val csv = csvReader().readAll(File(dir, "summary.csv")).filter { it[0] == "Dominant method" }.toString()

        section shouldNotContainIgnoringCase "god class"
        section shouldNotContainIgnoringCase "brain class"
        csv shouldNotContainIgnoringCase "god class"
        csv shouldNotContainIgnoringCase "brain class"
    }

    test("summary.json stays under 50 KB with a full list of candidates and the longest names") {
        val longName = "com.example.service.implementation.AbstractMessageConverterMethodProcessorWithAVeryLongName"
        val many = (1..60).map { dominant("$longName$it", usedBy = it % 5, framework = listOf("annotation:Entity")) } +
            (1..60).map { aClass("$longName.Broad$it", (1..45).map { m -> aMethod("m$m", cyclomaticComplexity = 3) }) }
        val full = anAnalysisResult(packages = listOf(aPackage("com.example.service.implementation", many)))
        val out = Files.createTempDirectory("candidates-full").toFile().apply { deleteOnExit() }

        JsonReportWriter().write(full, out)

        full.report.dominantMethod.size shouldBe 10 // --top
        full.report.broadClasses.size shouldBe 10
        (File(out, "summary.json").length() < 50_000) shouldBe true
    }
})
