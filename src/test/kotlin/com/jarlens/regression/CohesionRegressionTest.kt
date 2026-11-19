package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.export.toReportDto
import com.jarlens.testdata.lackOfCohesionOfMethods4
import com.jarlens.testdata.tightClassCohesion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream

/**
 * Regression tests for cohesion metrics, based on Java fixtures in src/test/java/fixtures/cohesion.
 */
class CohesionRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/cohesion")

    context("B9: LCOM4 links methods that call each other") {
        test("a method that reads state through a getter belongs to the getter's component") {
            result.classNamed("fixtures.cohesion.Getter").lackOfCohesionOfMethods4 shouldBe 1
        }

        test("unrelated field groups still form separate components") {
            result.classNamed("fixtures.cohesion.TwoGroups").lackOfCohesionOfMethods4 shouldBe 2
        }
    }

    context("B10: cohesion is measured on instance fields and is N/A without them") {
        test("TCC of a class without instance fields is N/A") {
            result.classNamed("fixtures.cohesion.StaticUtil").tightClassCohesion.shouldBeNaN()
        }

        test("static fields do not connect methods") {
            val counter = result.classNamed("fixtures.cohesion.StaticCounter")
            counter.lackOfCohesionOfMethods4 shouldBe 2
            counter.tightClassCohesion shouldBe 0.0
        }

        test("app-data.json writes null for N/A TCC") {
            val dto = result.toReportDto().packages
                .flatMap { it.classes }
                .single { it.name == "fixtures.cohesion.StaticUtil" }
            dto.tightClassCohesion shouldBe null
        }

        test("analysis.json can be written and contains null for N/A TCC") {
            LlmJsonExporter().exportToString(result, "fixture.jar") shouldContain "\"tcc\": null"
        }

        test("--server classes.json stays valid JSON with null for N/A TCC") {
            val dir = Files.createTempDirectory("b10").toFile().apply { deleteOnExit() }
            MultiFileReportGenerator().generate(result, dir.path)
            val plain = File(dir, "data/classes.json")
            val text = if (plain.exists()) {
                plain.readText()
            } else {
                GZIPInputStream(File(dir, "data/classes.json.gz").inputStream()).bufferedReader().use { it.readText() }
            }
            val util = Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
                .single { it.getValue("name").jsonPrimitive.content == "fixtures.cohesion.StaticUtil" }
            util.getValue("tightClassCohesion") shouldBe JsonNull
        }
    }
})
