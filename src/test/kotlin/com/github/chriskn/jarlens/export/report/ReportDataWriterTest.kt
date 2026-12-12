package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.nio.file.Files

private const val LINE_SEPARATOR = 0x2028
private const val PARAGRAPH_SEPARATOR = 0x2029
private const val E_ACUTE = 0xE9
private const val BACKSLASH = 0x5C

/** The scripts in `report/data`: the JSON documents as scripts, safe in a script, with the legend of the columns. */
class ReportDataWriterTest : FunSpec({

    val separators = "" + Char(LINE_SEPARATOR) + Char(PARAGRAPH_SEPARATOR)
    val awkward = "pkg.</script><!--" + separators + Char(E_ACUTE) + "\"q\\"
    val result = anAnalysisResult(
        packages = listOf(
            aPackage(awkward, listOf(aClass("$awkward.Cls", listOf(aMethod("run")))))
        )
    )
    val dir = Files.createTempDirectory("report-data").toFile().apply { deleteOnExit() }
    val written = ReportDataWriter().write(result, dir)
    JsonReportWriter().write(result, dir)
    val data = File(dir, "report/data")

    fun script(name: String): String = File(data, "$name.js").readText()

    fun payload(name: String): JsonElement {
        val text = script(name)
        val prefix = "window.JARLENS = window.JARLENS || {};\nwindow.JARLENS[\"$name\"] = "
        text shouldStartWith prefix
        text.endsWith(";\n") shouldBe true
        return Json.parseToJsonElement(text.removePrefix(prefix).removeSuffix(";\n"))
    }

    fun packageNames(element: JsonElement): List<String> =
        element.jsonObject["packages"]!!.jsonArray.map { it.jsonObject.getValue("package").jsonPrimitive.content }

    fun scripts(): List<File> = data.walkTopDown().filter { it.isFile }.toList()

    test("writes one script per JSON document, the legend and the manifest, and the shards of the two big tables") {
        written shouldBe listOf(
            "summary", "violations", "packages", "classes", "package-dependencies", "cycle-components",
            "cycle-members", "cycle-back-edges", "nodes", "scoring", "graph", "legend", "shards"
        ).map { "report/data/$it.js" } + listOf(
            "report/data/methods/ (1 files)",
            "report/data/class-dependencies/ (0 files)",
            "report/data/graph/ (1 files)"
        ) + written.last()
        written.last().startsWith("report/ (") shouldBe true
        val scriptNames = written.take(13).map { it.substringAfterLast('/') }
        data.list()!!.toSet() shouldBe scriptNames.toSet() + listOf("methods", "graph")
    }

    // packages.js and classes.js have the four severity columns the JSON files do not have
    val withSeverities = setOf("packages", "classes")

    test("every script holds the content of the JSON file of the same name") {
        written.take(9).map { it.substringAfterLast('/').removeSuffix(".js") }
            .filter { it !in withSeverities }.forEach { name ->
                payload(name) shouldBe Json.parseToJsonElement(File(dir, "$name.json").readText())
            }
    }

    test("the tables of packages and classes carry the violations per severity, the JSON files do not") {
        withSeverities.forEach { name ->
            val keys = payload(name).jsonObject.getValue(name).jsonArray.first().jsonObject.keys.toList()
            val at = keys.indexOf("violations")

            keys.subList(at, at + 5) shouldBe
                listOf("violations", "violationsCritical", "violationsHigh", "violationsMedium", "violationsLow")
            val plain = Json.parseToJsonElement(File(dir, "$name.json").readText()).jsonObject.getValue(name)
            val severityKeys = setOf("violationsCritical", "violationsHigh", "violationsMedium", "violationsLow")
            plain.jsonArray.first().jsonObject.keys shouldBe (keys - severityKeys).toSet()
        }
    }

    test("strings keep their value, and no script holds a character that could end it") {
        scripts().forEach { file ->
            val text = file.readText()
            text shouldNotContain "<"
            text shouldNotContain Char(LINE_SEPARATOR).toString()
            text shouldNotContain Char(PARAGRAPH_SEPARATOR).toString()
        }
        script("packages") shouldContain Char(BACKSLASH).toString() + "u003c/script>"
        packageNames(payload("packages")) shouldContain awkward
    }

    test("a folder that cannot be created is an IOException that names it") {
        val blocked = Files.createTempDirectory("blocked").toFile().apply { deleteOnExit() }
        File(blocked, "report").writeText("in the way")

        val error = shouldThrow<IOException> { ReportDataWriter().write(result, blocked) }

        error.message shouldContain "Cannot create output directory"
        error.message shouldContain File(blocked, "report").path
    }

    test("files of an earlier report are gone, the files of other folders stay") {
        val again = Files.createTempDirectory("report-again").toFile().apply { deleteOnExit() }
        File(again, "report/data/methods").mkdirs()
        File(again, "report/review.html").writeText("old")
        File(again, "report/data/methods/57-1.js").writeText("old")
        File(again, "notes.txt").writeText("mine")

        ReportDataWriter().write(result, again)

        File(again, "report/review.html").exists() shouldBe false
        File(again, "report/data/methods/57-1.js").exists() shouldBe false
        File(again, "report/index.html").exists() shouldBe true
        File(again, "notes.txt").readText() shouldBe "mine"
    }

    test("the legend lists the columns of the written tables under their JSON keys") {
        val legend = payload("legend").jsonObject
        legend["schemaVersion"]!!.jsonPrimitive.content shouldBe "1"
        val columns = legend["files"]!!.jsonArray.associate { f ->
            f.jsonObject["file"]!!.jsonPrimitive.content to f.jsonObject["columns"]!!.jsonArray.map { it.jsonObject }
        }
        columns.keys shouldBe setOf(
            "packages", "classes", "methods", "violations", "package-dependencies", "class-dependencies",
            "cycle-components", "cycle-members", "cycle-back-edges", "nodes"
        )
        val packageKeys = payload("packages").jsonObject["packages"]!!.jsonArray.first().jsonObject.keys.toList()
        columns.getValue("packages").map { it["key"]!!.jsonPrimitive.content } shouldBe packageKeys
        columns.values.flatten().all { it["description"]!!.jsonPrimitive.content.isNotEmpty() } shouldBe true
    }
})
