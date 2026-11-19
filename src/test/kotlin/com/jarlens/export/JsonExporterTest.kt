package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Visibility
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aMethod
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.anAnalysisResult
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
            val iface = aClass("com.example.IFoo", emptyList(), emptySet(), emptySet(), isInterface = true)
            val abstractCls = aClass("com.example.Base", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(iface, abstractCls))),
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
            val cls = aClass(
                "com.example.Pkg",
                emptyList(),
                emptySet(),
                emptySet(),
                visibility = Visibility.PACKAGE_PRIVATE
            )
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"visibility\": \"PACKAGE_PRIVATE\""
        }

        test("includes depthOfInheritance and numberOfChildren in class output") {
            val cls = aClass(
                "com.example.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 2,
                numberOfChildren = 4
            )
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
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
                aMethod("pub", "()V", visibility = Visibility.PUBLIC),
                aMethod("priv", "()V", visibility = Visibility.PRIVATE)
            )
            val cls = aClass("com.example.Svc", methods, emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val jsonString = exporter.exportToString(result)

            jsonString shouldContain "\"publicMethodCount\": 1"
        }

        test("includes publicClassCount in package output") {
            val pkg = aPackage(
                "com.example",
                listOf(
                    aClass("com.example.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    aClass("com.example.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val result = anAnalysisResult(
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
            val method = aMethod("add", "(II)I") // 2 params
            val cls = aClass("com.example.Calc", listOf(method), emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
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
            val result = anAnalysisResult(
                packages = listOf(
                    aPackage("com.example.foo", emptyList()),
                    aPackage("com.example.bar", emptyList())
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
            val class1 = aClass("TestClass1", emptyList(), emptySet(), emptySet())
            val class2 = aClass("TestClass2", emptyList(), emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(class1, class2))),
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
            val result = anAnalysisResult(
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
            val classWithNaN = aClass("IsolatedClass", emptyList(), emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(classWithNaN))),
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
            val result = anAnalysisResult(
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
            val pkg1 = aPackage(
                "com.example.a",
                listOf(
                    aClass("Class1", emptyList(), emptySet(), emptySet()),
                    aClass("Class2", emptyList(), emptySet(), emptySet())
                )
            )
            val pkg2 = aPackage(
                "com.example.b",
                listOf(
                    aClass("Class3", emptyList(), emptySet(), emptySet())
                )
            )
            val result = anAnalysisResult(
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
            val pkg = aPackage("com.example.tëst", emptyList())
            val result = anAnalysisResult(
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
    val method1 = aMethod("testMethod", "()V", emptySet(), emptySet())
    val class1 = aClass("TestClass", listOf(method1), emptySet(), emptySet())
    val pkg = aPackage("com.example.test", listOf(class1))
    return anAnalysisResult(
        packages = listOf(pkg),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}
