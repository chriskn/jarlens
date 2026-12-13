package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files

/** Methods and class dependencies as one script per package: every row in exactly one, the manifest names them. */
class ReportShardsTest : FunSpec({

    val result = anAnalysisResult(
        packages = listOf(
            aPackage(
                "app.a",
                listOf(
                    aClass(
                        "app.a.A",
                        (1..12).map { aMethod("method$it") },
                        outgoingDependencies = setOf(aDependency("app.a.A", "app.b.B"))
                    ),
                    aClass(
                        "app.a.C",
                        listOf(aMethod("run")),
                        outgoingDependencies = setOf(aDependency("app.a.C", "app.a.A"))
                    )
                )
            ),
            aPackage("app.empty"),
            aPackage(
                "app.b",
                listOf(
                    aClass(
                        "app.b.B",
                        listOf(aMethod("go")),
                        incomingDependencies = setOf(aDependency("app.a.A", "app.b.B"))
                    )
                )
            )
        )
    )

    fun written(maxChars: Int): File {
        val dir = Files.createTempDirectory("report-shards").toFile().apply { deleteOnExit() }
        ReportDataWriter(maxChars).write(result, File(dir, "html"))
        JsonReportWriter().write(result, dir)
        return dir
    }

    fun payload(file: File): JsonElement {
        val text = file.readText()
        return Json.parseToJsonElement(text.substringAfter("] = ").removeSuffix(";\n"))
    }

    fun rows(dir: File, keys: List<String>, array: String): List<JsonObject> =
        keys.flatMap {
            payload(
                File(dir, "html/data/$it.js")
            ).jsonObject[array]!!.jsonArray.map { r -> r.jsonObject }
        }

    fun jsonRows(dir: File, file: String, array: String): List<JsonObject> =
        Json.parseToJsonElement(File(dir, file).readText()).jsonObject[array]!!.jsonArray.map { it.jsonObject }

    fun manifest(dir: File, table: String): List<JsonObject> =
        payload(File(dir, "html/data/shards.js")).jsonObject[table]!!.jsonArray.map { it.jsonObject }

    fun keys(entry: JsonObject): List<String> = (entry["keys"] as JsonArray).map { it.jsonPrimitive.content }

    test("every method is in the shard of its package and in no other") {
        val dir = written(ShardWriter.MAX_CHARS)
        val entries = manifest(dir, "methods")

        entries.map { it["package"]!!.jsonPrimitive.content } shouldBe listOf("app.a", "app.b")
        entries.map { keys(it) } shouldBe listOf(listOf("methods/0"), listOf("methods/2"))
        entries.map { it["rows"]!!.jsonPrimitive.content.toInt() } shouldBe listOf(13, 1)
        entries.forEach { entry ->
            rows(dir, keys(entry), "methods").forEach {
                it["package"]!!.jsonPrimitive.content shouldBe entry["package"]!!.jsonPrimitive.content
            }
        }
        // the shards carry the four severity columns that methods.json does not have
        val severityKeys = setOf("violationsCritical", "violationsHigh", "violationsMedium", "violationsLow")
        rows(dir, entries.flatMap { keys(it) }, "methods")
            .map { row -> JsonObject(row.filterKeys { it !in severityKeys }) } shouldContainExactlyInAnyOrder
            jsonRows(dir, "methods.json", "methods")
    }

    test("every class dependency is in the shard of the package of its source class") {
        val dir = written(ShardWriter.MAX_CHARS)
        val entries = manifest(dir, "classDependencies")

        entries.map { it["package"]!!.jsonPrimitive.content } shouldBe listOf("app.a")
        rows(dir, entries.flatMap { keys(it) }, "dependencies") shouldContainExactlyInAnyOrder
            jsonRows(dir, "class-dependencies.json", "dependencies")
        rows(dir, keys(entries.single()), "dependencies").map { it["from"]!!.jsonPrimitive.content }
            .all { it.startsWith("app.a.") } shouldBe true
    }

    test("a package over the limit is split into parts, all rows kept, every part under the limit") {
        val limit = 1_500
        val dir = written(limit)
        val entry = manifest(dir, "methods").first()

        keys(entry).size shouldBe keys(entry).distinct().size
        (keys(entry).size > 1) shouldBe true
        keys(entry).first() shouldBe "methods/0-0"
        keys(entry).forEach { File(dir, "html/data/$it.js").length() shouldBeLessThan limit * 2L }
        rows(dir, keys(entry), "methods").size shouldBe 13
    }

    test("no file of the folder report is written for the unsharded names") {
        val data = File(written(ShardWriter.MAX_CHARS), "html/data")

        File(data, "methods.js").exists() shouldBe false
        File(data, "class-dependencies.js").exists() shouldBe false
        File(data, "shards.js").exists() shouldBe true
    }
})
