package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Package
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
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
})

private fun minimalResult() = AnalysisResult.Success(
    packages = listOf(Package("com.example", listOf(Class("com.example.Foo", emptyList(), emptySet(), emptySet())))),
    packageDependencies = emptyList(),
    cycles = emptyList(),
    classCycles = emptyList(),
    packageMetrics = emptyMap()
)
