package com.github.chriskn.jarlens.cli

import com.github.ajalt.clikt.testing.test
import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.testdata.OutputComparison
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory

/**
 * `--thresholds` end to end: the CLI on the Java fixture JAR with every kind of config, and the effect
 * in every format. Each case compares with the run without a file: only what the config changes may change.
 */
class ThresholdsOptionIntegrationTest : FunSpec({

    val jar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
    val work = createTempDirectory("thresholds-it").toFile()
    var counter = 0

    /** One CLI run with all formats; [yaml] is written to a file and passed as --thresholds. */
    fun run(yaml: String?): Pair<Int, File> {
        val out = File(work, "run-${counter++}")
        val args = mutableListOf("--input", jar.path, "--output-dir", out.path, "--format", "csv,xlsx,json,html")
        if (yaml != null) {
            val file = File(work, "thresholds-$counter.yaml").apply { writeText(yaml) }
            args += listOf("--thresholds", file.path)
        }
        val result = AnalyzeCommand().test(args)
        if (result.statusCode != 0) {
            out.mkdirs()
            File(out, "stderr.txt").writeText(result.output)
        }
        return result.statusCode to out
    }

    fun ok(yaml: String?): File = run(yaml).also { it.first shouldBe 0 }.second

    fun json(dir: File, name: String = "summary.json"): JsonObject =
        Json.parseToJsonElement(File(dir, "json/$name").readText()).jsonObject

    fun differing(a: File, b: File): List<String> = OutputComparison.compareTrees(a, b)

    /** The color steps of every column that the report reads from its legend (html/data/legend.js). */
    fun legendColors(dir: File): List<String> {
        val text = File(dir, "html/data/legend.js").readText()
        val legend = Json.parseToJsonElement(text.substringAfter("] = ").trim().removeSuffix(";")).jsonObject
        return legend.getValue("files").jsonArray.flatMap { file ->
            val name = file.jsonObject.getValue("file")
            file.jsonObject.getValue("columns").jsonArray.map { column ->
                "$name.${column.jsonObject.getValue("key")}=${column.jsonObject["colors"]}"
            }
        }
    }

    fun withoutViolations(csv: File): List<List<String>> {
        val rows = csvReader().readAll(csv)
        val column = rows.first().indexOf("Violations")
        return rows.map { row -> row.filterIndexed { i, _ -> i != column } }
    }

    fun violationCounts(csv: File): List<Int> {
        val rows = csvReader().readAll(csv)
        val column = rows.first().indexOf("Violations")
        return rows.drop(1).map { it[column].toInt() }
    }

    fun violations(dir: File): JsonArray = json(dir, "violations.json").getValue("violations").jsonArray

    fun healthScore(dir: File, part: String): Int =
        json(dir).getValue("health").jsonObject.getValue("${part}Health").jsonPrimitive.content.toInt()

    val defaultsRun by lazy { ok(null) }

    test("no file and a copy of the defaults give the same reports") {
        val copy = checkNotNull(
            FixtureJar::class.java.classLoader.getResource("default-thresholds.yaml")
        ).readText()

        val withCopy = ok(copy)

        // The summary names the thresholds file (and the date), so it differs in its provenance and in nothing else
        val summaries = listOf(defaultsRun, withCopy).map { dir ->
            File(dir, "csv/summary.csv").readLines().filterNot { it.startsWith("Provenance,") } to
                json(dir).toMutableMap().apply { remove("provenance") }
        }
        differing(defaultsRun, withCopy)
            .filterNot { path ->
                listOf(
                    "csv/summary.",
                    "json/summary.",
                    "html/data/summary.js",
                    "metrics.xlsx"
                ).any { path.startsWith(it) }
            }
            .shouldBeEmpty()
        summaries[0] shouldBe summaries[1]
        json(withCopy).getValue("provenance").jsonObject.getValue("thresholdsFile").jsonPrimitive.content
            .endsWith(".yaml") shouldBe true
    }

    test("one metric: a stricter WMC limit makes more god classes in violations.json and on the Health sheet") {
        val strict = ok("weightedMethodsPerClass:\n  acceptable: \"<= 1\"\n")

        violations(strict).size shouldNotBe violations(defaultsRun).size
        XSSFWorkbook(FileInputStream(File(strict, "metrics.xlsx"))).use { workbook ->
            val health = workbook.getSheet("Health")
            val header = health.getRow(0).map { it.stringCellValue }
            health.getRow(1).getCell(header.indexOf("Threshold WMC")).numericCellValue shouldBe 1.0
        }
        // the CSV files judge only in the Violations column; every other column stays
        listOf("packages.csv", "classes.csv", "methods.csv").forEach {
            withoutViolations(File(strict, "csv/$it")) shouldBe withoutViolations(File(defaultsRun, "csv/$it"))
        }
        val strictSum = violationCounts(File(strict, "csv/classes.csv")).sum()
        strictSum shouldNotBe violationCounts(File(defaultsRun, "csv/classes.csv")).sum()
    }

    test("several metrics in one file") {
        val both = ok("weightedMethodsPerClass:\n  acceptable: \"<= 1\"\nlcom4:\n  acceptable: \"<= 0\"\n")
        val wmcOnly = ok("weightedMethodsPerClass:\n  acceptable: \"<= 1\"\n")

        violations(both).size shouldNotBe violations(wmcOnly).size
        violations(both).size shouldNotBe violations(defaultsRun).size
    }

    test("one part only: the colors of the metric stay") {
        val stricter = ok("lcom4:\n  acceptable: \"<= 0\"\n")

        violations(stricter).size shouldNotBe violations(defaultsRun).size
        legendColors(stricter) shouldBe legendColors(defaultsRun)
    }

    test("colors: the colors of the report change, the judgment does not") {
        val red = ok("lcom4:\n  colors: [\"else: HIGH\"]\n")

        legendColors(red) shouldNotBe legendColors(defaultsRun)
        OutputComparison.compareFile(
            "violations.json",
            File(defaultsRun, "json/violations.json"),
            File(red, "json/violations.json")
        ) shouldBe null
    }

    test("fixed severities: every god class violation gets the one severity") {
        val high = ok("weightedMethodsPerClass:\n  acceptable: \"<= 1\"\n  severity: [\"else: HIGH\"]\n")

        val godClasses = violations(high).map { it.jsonObject }
            .filter { it.getValue("type").jsonPrimitive.content == "GOD_CLASS" }
        godClasses.isNotEmpty() shouldBe true
        godClasses.map { it.getValue("severity").jsonPrimitive.content }.distinct() shouldBe listOf("HIGH")
    }

    test("the data holder classification: every class holds data") {
        val all = ok("accessorRatio:\n  classification: [\">= 0.0: DATA_HOLDER\"]\n")

        fun shares(dir: File): List<Double> {
            val lines = File(dir, "csv/packages.csv").readLines()
            val column = lines.first().split(',').indexOf("Data Class Share")
            return lines.drop(1).map { it.split(',')[column].toDoubleOrNull() ?: 0.0 }
        }

        // classes without behaviour have no accessor ratio, so they stay out; every other class now holds data
        val before = shares(defaultsRun)
        val after = shares(all)
        after.zip(before).all { (now, then) -> now >= then || now.isNaN() } shouldBe true
        after.zip(before).any { (now, then) -> now > then } shouldBe true
    }

    test("health points: the points of a metric change the health score") {
        val none = ok("jarAvgCbo:\n  healthPoints: [\"else: 0\"]\n")

        healthScore(none, "coupling") shouldBe healthScore(defaultsRun, "coupling") - defaultCboPoints(defaultsRun)
    }

    context("every error stops the run before a report is written, with a message naming the file") {
        mapOf(
            "an unknown metric" to ("nonsense:\n  acceptable: \"<= 1\"\n" to "unknown metric 'nonsense'"),
            "an unknown part" to ("lcom4:\n  limit: \"<= 1\"\n" to "thresholds"),
            "a malformed rule" to ("lcom4:\n  colors: [\"> many: HIGH\"]\n" to "metric 'lcom4', part 'colors'"),
            "an unknown color" to ("lcom4:\n  colors: [\"else: RED\"]\n" to "NONE, LOW, MEDIUM, HIGH"),
            "an unknown severity" to ("lcom4:\n  severity: [\"else: BAD\"]\n" to "CRITICAL"),
            "broken YAML" to ("lcom4: [unclosed" to "thresholds")
        ).forEach { (name, case) ->
            test(name) {
                val (status, dir) = run(case.first)

                status shouldNotBe 0
                File(dir, "stderr.txt").readText() shouldContain case.second
                (dir.walkTopDown().filter { it.isFile && it.name != "stderr.txt" }.toList()).shouldBeEmpty()
            }
        }

        test("a missing file") {
            val out = File(work, "missing")
            val result = AnalyzeCommand().test(
                listOf("--input", jar.path, "--output-dir", out.path, "--thresholds", File(work, "none.yaml").path)
            )

            result.statusCode shouldNotBe 0
            result.output shouldContain "none.yaml"
            out.exists().let { it && out.walkTopDown().any { f -> f.isFile } } shouldBe false
        }
    }

    test("--help names the option") {
        AnalyzeCommand().test("--help").output shouldContain "--thresholds"
    }

    test("the defaults give violations with their fixed severities") {
        val severities = violations(defaultsRun)
            .map { it.jsonObject.getValue("severity").jsonPrimitive.content }.distinct()
        severities shouldContain "CRITICAL"
    }
})

/** The points the default config gives the average CBO of a run: the coupling score minus the other two parts. */
private fun defaultCboPoints(dir: File): Int {
    val config = com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader.defaults()
    val avgCbo = XSSFWorkbook(FileInputStream(File(dir, "metrics.xlsx"))).use { workbook ->
        val sheet = workbook.getSheet("Summary")
        val header = sheet.getRow(0).map { it.stringCellValue }
        sheet.getRow(1).getCell(header.indexOf("Avg CBO")).numericCellValue
    }
    return checkNotNull(config.evaluate("jarAvgCbo", avgCbo).healthPoints)
}
