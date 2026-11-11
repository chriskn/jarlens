package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.export.toReportDto
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream

/**
 * Regression tests for cycle reporting, based on Java fixtures in src/test/java/fixtures/cycles.
 */
class CycleRegressionTest : FunSpec({

    context("B3: cycle paths are closed by their own first node") {
        // zeta is written first, so detection starts at zeta and the path must be rotated to alpha
        val result = FixtureJar.analyze("fixtures/cycles/zeta", "fixtures/cycles/alpha")

        test("package cycle") {
            result.cycles shouldBe listOf(
                listOf("fixtures.cycles.alpha", "fixtures.cycles.zeta", "fixtures.cycles.alpha")
            )
        }

        test("class cycle") {
            result.classCycles shouldBe listOf(
                listOf("fixtures.cycles.alpha.A", "fixtures.cycles.zeta.Z", "fixtures.cycles.alpha.A")
            )
        }
    }

    context("B2: cycle detection is complete and independent of JAR entry order") {
        val p1 = "fixtures.cycles.p1"
        val p2 = "fixtures.cycles.p2"
        val p3 = "fixtures.cycles.p3"
        val expected = listOf(listOf(p1, p2, p3, p1), listOf(p1, p3, p1))

        test("both package cycles are reported") {
            val result = FixtureJar.analyze("fixtures/cycles/p1", "fixtures/cycles/p2", "fixtures/cycles/p3")
            result.cycles shouldContainExactlyInAnyOrder expected
        }

        test("reverse JAR entry order gives the same cycles") {
            val result = FixtureJar.analyze("fixtures/cycles/p3", "fixtures/cycles/p2", "fixtures/cycles/p1")
            result.cycles shouldContainExactlyInAnyOrder expected
        }
    }

    context("B15: cycle membership counts each cycle once per node") {
        // One cycle: alpha -> zeta -> alpha (classes alpha.A -> zeta.Z -> alpha.A)
        val result = FixtureJar.analyze("fixtures/cycles/zeta", "fixtures/cycles/alpha")

        test("app-data.json class cycleCount") {
            val classes = result.toReportDto().packages.flatMap { it.classes }.associateBy { it.name }
            classes.getValue("fixtures.cycles.alpha.A").cycleCount shouldBe 1
            classes.getValue("fixtures.cycles.zeta.Z").cycleCount shouldBe 1
        }

        test("--server report counts the first node of a cycle once") {
            val dir = Files.createTempDirectory("b15").toFile().apply { deleteOnExit() }
            MultiFileReportGenerator().generate(result, dir.path)

            val packages = readJson(File(dir, "data/packages.json")).jsonObject.getValue("packages").jsonArray
            cycleCountOf(packages, "fixtures.cycles.alpha") shouldBe 1
            cycleCountOf(packages, "fixtures.cycles.zeta") shouldBe 1

            val classes = readJson(File(dir, "data/classes.json")).jsonArray
            cycleCountOf(classes, "fixtures.cycles.alpha.A") shouldBe 1
            cycleCountOf(classes, "fixtures.cycles.zeta.Z") shouldBe 1
        }
    }
})

/** Reads a data file of the --server report, which may be gzip-compressed (file.json.gz). */
private fun readJson(file: File): JsonElement {
    val gz = File(file.path + ".gz")
    val text = if (gz.exists()) {
        GZIPInputStream(gz.inputStream()).bufferedReader().use { it.readText() }
    } else {
        file.readText()
    }
    return Json.parseToJsonElement(text)
}

private fun cycleCountOf(items: JsonArray, name: String): Int =
    items.map { it.jsonObject }
        .single { it.getValue("name").jsonPrimitive.content == name }
        .getValue("cycleCount").jsonPrimitive.int
