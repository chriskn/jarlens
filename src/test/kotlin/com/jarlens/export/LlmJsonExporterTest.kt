package com.jarlens.export

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class LlmJsonExporterTest : FunSpec({
    lateinit var tempDir: File

    beforeTest {
        tempDir = createTempDirectory("llm-export-test").toFile()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    context("jarName in metadata") {
        test("export uses passed jarName not output directory name") {
            val outputDir = File(tempDir, "some-unrelated-dir-name")
            outputDir.mkdirs()
            val result = minimalResult()

            LlmJsonExporter().export(result, outputDir.absolutePath, "myapp-1.2.3.jar")

            val json = File(outputDir, "analysis.json").readText()
            json shouldContain "\"jarName\": \"myapp-1.2.3.jar\""
            json shouldNotContain "\"jarName\": \"some-unrelated-dir-name\""
        }

        test("exportToString uses passed jarName") {
            val result = minimalResult()

            val json = LlmJsonExporter().exportToString(result, "widget-service.jar")

            json shouldContain "\"jarName\": \"widget-service.jar\""
        }
    }

    // Bug 4 (18-RESEARCH.md section 6, 18-01 step 3): method reports picked their violations by
    // method name only, so every overload of a complex method showed that method's violation.
    context("method violations of overloaded methods") {
        test("only the overload that exceeds the threshold carries the violation") {
            val result = FixtureJar.analyze("fixtures/overload")
            val overloads = result.classNamed("fixtures.overload.Overloads").methods.filter { it.name == "m" }
            overloads.associate { it.descriptor to it.cyclomaticComplexity } shouldBe
                mapOf("(I)I" to 12, "(Ljava/lang/String;)I" to 1)

            LlmJsonExporter().export(result, tempDir.path, "overload.jar")

            val report = Json.parseToJsonElement(File(tempDir, "analysis.json").readText()).jsonObject
            val methods = report.getValue("packages").jsonArray
                .flatMap { it.jsonObject.getValue("classes").jsonArray }
                .single { it.jsonObject.getValue("name").jsonPrimitive.content == "fixtures.overload.Overloads" }
                .jsonObject.getValue("methods").jsonArray.map { it.jsonObject }
                .filter { it.getValue("name").jsonPrimitive.content == "m" }
            val violationsBySignature = methods.associate { method ->
                method.getValue("signature").jsonPrimitive.content to method.getValue("violations").jsonArray.map {
                    val location = it.jsonObject.getValue("location").jsonObject
                    it.jsonObject.getValue("type").jsonPrimitive.content to
                        location["descriptor"]?.jsonPrimitive?.contentOrNull
                }
            }
            violationsBySignature shouldBe mapOf(
                "(I)I" to listOf("HIGH_COMPLEXITY_METHOD" to "(I)I"),
                "(Ljava/lang/String;)I" to emptyList()
            )
        }
    }
})

private fun minimalResult() = anAnalysisResult(
    packages = listOf(aPackage("com.example", listOf(aClass("com.example.Foo", emptyList(), emptySet(), emptySet())))),
    packageDependencies = emptyList(),
    cycles = emptyList(),
    classCycles = emptyList(),
    packageMetrics = emptyMap()
)
