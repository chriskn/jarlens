package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Method
import com.jarlens.model.Package
import com.jarlens.model.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class JsonExporterTest : FunSpec({
    lateinit var tempDir: File
    lateinit var exporter: JsonExporter

    beforeTest {
        tempDir = createTempDirectory("json-export-test").toFile()
        exporter = JsonExporter()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    context("JSON export") {
        test("includes class type flags in output") {
            val iface = Class("com.example.IFoo", emptyList(), emptySet(), emptySet(), isInterface = true)
            val abstractCls = Class("com.example.Base", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(iface, abstractCls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"isInterface\": true"
            jsonString shouldContain "\"isAbstract\": true"
        }

        test("includes class visibility in output") {
            val cls = Class(
                "com.example.Pkg",
                emptyList(),
                emptySet(),
                emptySet(),
                visibility = Visibility.PACKAGE_PRIVATE
            )
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"visibility\": \"PACKAGE_PRIVATE\""
        }

        test("includes depthOfInheritance and numberOfChildren in class output") {
            val cls = Class(
                "com.example.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 2,
                numberOfChildren = 4
            )
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"depthOfInheritance\": 2"
            jsonString shouldContain "\"numberOfChildren\": 4"
        }

        test("includes publicMethodCount in class output") {
            val methods = listOf(
                Method("pub", "()V", visibility = Visibility.PUBLIC),
                Method("priv", "()V", visibility = Visibility.PRIVATE)
            )
            val cls = Class("com.example.Svc", methods, emptySet(), emptySet())
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"publicMethodCount\": 1"
        }

        test("includes publicClassCount in package output") {
            val pkg = Package(
                "com.example",
                listOf(
                    Class("com.example.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    Class("com.example.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val result = AnalysisResult.Success(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"publicClassCount\": 1"
        }

        test("includes parameterCount in method output") {
            val method = Method("add", "(II)I") // 2 params
            val cls = Class("com.example.Calc", listOf(method), emptySet(), emptySet())
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"parameterCount\": 2"
        }

        test("produces valid JSON that can be parsed back") {
            val result = createSampleAnalysisResult()
            val jsonString = exporter.exportToString(result)

            // Should be valid JSON (parsing doesn't throw)
            val parsed = Json.parseToJsonElement(jsonString)
            parsed shouldNotBe null
        }

        test("includes all packages in output") {
            val result = AnalysisResult.Success(
                packages = listOf(
                    Package("com.example.foo", emptyList()),
                    Package("com.example.bar", emptyList())
                ),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "com.example.foo"
            jsonString shouldContain "com.example.bar"
        }

        test("includes all classes in output") {
            val class1 = Class("TestClass1", emptyList(), emptySet(), emptySet())
            val class2 = Class("TestClass2", emptyList(), emptySet(), emptySet())
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(class1, class2))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "TestClass1"
            jsonString shouldContain "TestClass2"
        }

        test("preserves cycles array in output") {
            val result = AnalysisResult.Success(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a"),
                    listOf("com.example.x", "com.example.y", "com.example.x")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "com.example.a"
            jsonString shouldContain "com.example.b"
            jsonString shouldContain "com.example.x"
            jsonString shouldContain "com.example.y"
            jsonString shouldContain "cycles"
        }

        test("NaN values serialize as null") {
            // Class with no dependencies produces NaN instability
            val classWithNaN = Class("IsolatedClass", emptyList(), emptySet(), emptySet())
            val result = AnalysisResult.Success(
                packages = listOf(Package("com.example", listOf(classWithNaN))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            // Verify NaN converts to null in JSON (not literal "NaN", not 0.0)
            jsonString shouldContain "null"
            jsonString shouldNotContain "NaN"
        }

        test("writes file with correct content") {
            val result = createSampleAnalysisResult()

            exporter.export(result, tempDir.absolutePath)

            val file = File(tempDir, "app-data.json")
            file.exists() shouldBe true

            val content = file.readText(Charsets.UTF_8)
            content shouldContain "com.example.test"
            content shouldContain "timestamp"
            content shouldContain "totalPackages"
        }

        test("empty result produces valid JSON") {
            val result = AnalysisResult.Success(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            // Should still be valid JSON
            val parsed = Json.parseToJsonElement(jsonString)
            parsed shouldNotBe null

            jsonString shouldContain "\"totalPackages\": 0"
            jsonString shouldContain "\"totalClasses\": 0"
            jsonString shouldContain "\"cycleCount\": 0"
        }

        test("includes summary metrics") {
            val pkg1 = Package(
                "com.example.a",
                listOf(
                    Class("Class1", emptyList(), emptySet(), emptySet()),
                    Class("Class2", emptyList(), emptySet(), emptySet())
                )
            )
            val pkg2 = Package(
                "com.example.b",
                listOf(
                    Class("Class3", emptyList(), emptySet(), emptySet())
                )
            )
            val result = AnalysisResult.Success(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = listOf(listOf("com.example.a", "com.example.b", "com.example.a")),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"totalPackages\": 2"
            jsonString shouldContain "\"totalClasses\": 3"
            jsonString shouldContain "\"cycleCount\": 1"
        }

        test("includes timestamp in ISO-8601 format") {
            val result = createSampleAnalysisResult()
            val jsonString = exporter.exportToString(result)

            // Should contain timestamp field
            jsonString shouldContain "timestamp"
            // ISO-8601 format includes "T" and "Z" (e.g., "2026-02-01T18:49:24Z")
            jsonString shouldContain "T"
            jsonString shouldContain "Z"
        }

        test("pretty prints JSON for readability") {
            val result = createSampleAnalysisResult()
            val jsonString = exporter.exportToString(result)

            // Pretty-printed JSON has newlines and indentation
            jsonString shouldContain "\n"
            jsonString shouldContain "  " // Indentation
        }
    }

    context("file I/O") {
        test("creates output file if it doesn't exist") {
            val outputPath = File(tempDir, "new-file.json").absolutePath
            val result = createSampleAnalysisResult()

            File(outputPath).exists() shouldBe false
            exporter.export(result, outputPath)
            File(outputPath).exists() shouldBe true
        }

        test("overwrites existing file") {
            val outputDir = File(tempDir, "existing")
            outputDir.mkdirs()
            val outputFile = File(outputDir, "app-data.json")
            outputFile.writeText("old content")

            val result = createSampleAnalysisResult()
            exporter.export(result, outputDir.absolutePath)

            val content = outputFile.readText(Charsets.UTF_8)
            content shouldNotContain "old content"
            content shouldContain "com.example.test"
        }

        test("writes with UTF-8 encoding") {
            // Create package with Unicode characters
            val pkg = Package("com.example.tëst", emptyList())
            val result = AnalysisResult.Success(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            exporter.export(result, tempDir.absolutePath)

            // Read with explicit UTF-8 encoding
            val content = File(tempDir, "app-data.json").readText(Charsets.UTF_8)
            content shouldContain "tëst"
        }
    }
})

/**
 * Helper function to create a sample analysis result for testing.
 */
private fun createSampleAnalysisResult(): AnalysisResult.Success {
    val method1 = Method("testMethod", "()V", emptySet(), emptySet())
    val class1 = Class("TestClass", listOf(method1), emptySet(), emptySet())
    val pkg = Package("com.example.test", listOf(class1))
    return AnalysisResult.Success(
        packages = listOf(pkg),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}
