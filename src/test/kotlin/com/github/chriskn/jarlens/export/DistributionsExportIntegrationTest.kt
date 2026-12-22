package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.MetricText
import com.github.chriskn.jarlens.export.table.ReportLegend
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The distributions of the summary in JSON, CSV and Excel: one definition, the same numbers. */
class DistributionsExportIntegrationTest : FunSpec({

    val jar = FixtureJar.build(
        listOf("fixtures/cycles/p1", "fixtures/coupling/pkga", "fixtures/coupling/pkgb", "fixtures/metrics")
    )
    val result = JarAnalyzer(info = RunInfo("1.2.3", top = 3)).analyze(jar.path) as AnalysisResult.Success
    val dir = Files.createTempDirectory("distributions-export").toFile().apply { deleteOnExit() }.also {
        CsvExporter().write(result, it)
        XlsxReportWriter().write(result, it)
        JsonReportWriter().write(result, it)
    }
    val distributions = result.report.distributions
    val summaryFile = File(dir, "summary.json")
    val json = Json.parseToJsonElement(summaryFile.readText()).jsonObject["distributions"]!!.jsonObject
    val rows = csvReader().readAll(File(dir, "summary.csv")).filter { it[0] == "Distributions" }

    fun cell(subject: String, metric: String): String? = rows.firstOrNull { it[2] == subject && it[3] == metric }?.get(
        4
    )

    test("the JSON block has the shape of the requirements") {
        json.keys.toList() shouldBe
            listOf("population", "percentileMethod", "confidence", "minN", "bins", "class", "method")
        json["population"]!!.jsonObject.keys.toList() shouldBe listOf(
            "logicKinds", "classes", "logicClasses", "instructions", "logicInstructions", "methods", "methodRule"
        )
        json["class"]!!.jsonObject.keys.toList() shouldBe listOf("wmc", "cbo", "ce")
        json["method"]!!.jsonObject.keys.toList() shouldBe listOf("cc")
        json["method"]!!.jsonObject["cc"]!!.jsonObject.keys.toList() shouldBe listOf(
            "n", "lowN", "p75", "p90", "max", "limit", "shareAbove", "instructionShareAbove", "histogram"
        )
        json["class"]!!.jsonObject["wmc"]!!.jsonObject["p50"]!!.jsonObject.keys.toList() shouldBe
            listOf("value", "lo", "hi", "loOpen", "hiOpen")
    }

    test("the JSON numbers are those of the summary") {
        val wmc = json["class"]!!.jsonObject["wmc"]!!.jsonObject
        val expected = distributions.classMetrics.getValue("wmc")

        wmc["n"]!!.jsonPrimitive.int shouldBe expected.n
        wmc["lowN"]!!.jsonPrimitive.boolean shouldBe expected.lowN
        wmc["max"]!!.jsonPrimitive.double shouldBe expected.max
        wmc["limit"]!!.jsonPrimitive.double shouldBe expected.limit
        val p90 = checkNotNull(expected.percentiles["p90"])
        wmc["p90"]!!.jsonObject["value"]!!.jsonPrimitive.double shouldBe MetricText.round(p90.value)
        wmc["p90"]!!.jsonObject["hiOpen"]!!.jsonPrimitive.boolean shouldBe p90.interval.hiOpen
        json["confidence"]!!.jsonPrimitive.double shouldBe distributions.confidence
        json["minN"]!!.jsonPrimitive.int shouldBe distributions.minN
    }

    test("summary.csv has a row for every number of the JSON block") {
        cell("population", "Logic Classes") shouldBe distributions.population.logicClasses.toString()
        cell("settings", "Min N") shouldBe distributions.minN.toString()
        val wmc = distributions.classMetrics.getValue("wmc")
        cell("class.wmc", "N") shouldBe wmc.n.toString()
        cell("class.wmc", "Low N") shouldBe wmc.lowN.toString()
        cell("class.wmc", "p50 Hi Open") shouldBe checkNotNull(wmc.percentiles["p50"]).interval.hiOpen.toString()
        cell("class.wmc", "Limit") shouldBe com.github.chriskn.jarlens.export.table.MetricText.format(100.0)
        cell("method.cc", "p75 Lo") shouldBe
            com.github.chriskn.jarlens.export.table.MetricText.format(
                checkNotNull(distributions.methodMetrics.getValue("cc").percentiles["p75"]).interval.lo
            )
        cell("method.cc", "p50") shouldBe null
        cell("class.ce", "Limit") shouldBe ""
    }

    test("the Excel overview carries the same rows") {
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            val sheet = workbook.getSheet("Overview")
            val found = (0..sheet.lastRowNum).map { sheet.getRow(it) }.filter {
                it.getCell(0).toString() == "Distributions"
            }
            found.size shouldBe rows.size
        }
    }

    test("the bins are written once, the histogram of a metric is its counts in the order of the bins") {
        val expected = distributions.classMetrics.getValue("wmc").histogram
        val bins = json["bins"]!!.jsonArray
        val counts = json["class"]!!.jsonObject["wmc"]!!.jsonObject["histogram"]!!.jsonArray

        bins.size shouldBe expected.size
        bins.first().jsonObject.keys.toList() shouldBe listOf("from", "to")
        bins.last().jsonObject["to"] shouldBe JsonNull
        counts.map { it.jsonPrimitive.int } shouldBe expected
        cell("settings", "Bins") shouldBe "0; 1; 2; 3-4; 5-9; 10-14; 15-19; 20-29; 30-49; 50-99; 100-199; 200+"
        cell("class.wmc", "Histogram") shouldBe expected.joinToString("; ")
    }

    test("a null statistic is JSON null: no limit gives no shares") {
        val ce = json["class"]!!.jsonObject["ce"]!!.jsonObject

        ce["limit"] shouldBe JsonNull
        ce["shareAbove"] shouldBe JsonNull
    }

    test("the legend describes the fields of the block") {
        val described = ReportLegend.csvRows().filter { it[0] == "summary.csv" }.map { it[1] }

        described shouldContain "Low N"
        described shouldContain "Instruction Share Above"
    }

    test("summary.json stays below 50 KB") {
        (summaryFile.length() < 50 * 1024) shouldBe true
    }
})
