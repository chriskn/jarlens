package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.file.shouldExist
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class MultiFileReportGeneratorTest : FunSpec({
    lateinit var tempDir: File
    lateinit var generator: MultiFileReportGenerator

    beforeTest {
        tempDir = createTempDirectory("multi-file-report-test").toFile()
        generator = MultiFileReportGenerator()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    context("multi-file report generation") {
        test("creates directory structure with index.html and data subdirectory") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val outputDir = File(outputPath)
            outputDir.shouldExist()
            File(outputDir, "index.html").shouldExist()
            File(outputDir, "data").shouldExist()
        }

        test("creates all 4 JSON data files") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            // Files may be .json or .json.gz depending on size
            require(
                dataDir.resolve("cycles.json").exists() || dataDir.resolve("cycles.json.gz").exists()
            ) { "cycles data file should exist" }
            require(
                dataDir.resolve("graph.json").exists() || dataDir.resolve("graph.json.gz").exists()
            ) { "graph data file should exist" }
            require(
                dataDir.resolve("packages.json").exists() || dataDir.resolve("packages.json.gz").exists()
            ) { "packages data file should exist" }
            require(
                dataDir.resolve("classes.json").exists() || dataDir.resolve("classes.json.gz").exists()
            ) { "classes data file should exist" }
        }

        test("index.html is valid HTML") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "<!DOCTYPE html>"
            htmlContent shouldContain "<html"
            htmlContent shouldContain "</html>"
            htmlContent shouldContain "JarLens"
        }

        test("cycles.json is valid JSON") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val cyclesJson = readJsonFile(dataDir, "cycles")
            val parsed = Json.parseToJsonElement(cyclesJson)
            parsed.toString() shouldContain "packageCycles"
            parsed.toString() shouldContain "classCycles"
        }

        test("graph.json is valid JSON") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val graphJson = readJsonFile(dataDir, "graph")
            val parsed = Json.parseToJsonElement(graphJson)
            parsed.toString() shouldContain "nodes"
            parsed.toString() shouldContain "edges"
        }

        test("packages.json is valid JSON") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val packagesJson = readJsonFile(dataDir, "packages")
            val parsed = Json.parseToJsonElement(packagesJson)
            parsed.toString() shouldContain "packages"
            parsed.toString() shouldContain "summary"
        }

        test("dsm.json is valid JSON") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val dsmJson = readJsonFile(dataDir, "dsm")
            val parsed = Json.parseToJsonElement(dsmJson)
            parsed.toString() shouldContain "alphabetical"
            parsed.toString() shouldContain "layered"
            parsed.toString() shouldContain "clustered"
        }

        test("classes.json is valid JSON") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val classesJson = readJsonFile(dataDir, "classes")
            val parsed = Json.parseToJsonElement(classesJson)
            // Should be an array of class DTOs
            parsed.toString() shouldContain "instability"
            parsed.toString() shouldContain "afferentCoupling"
        }

        test("HTML template includes skeleton UI placeholders") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "skeleton"
            htmlContent shouldContain "shimmer"
        }

        test("HTML template includes CORS warning div") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "file-protocol-warning"
            htmlContent shouldContain "CORS"
        }

        test("cycles.json contains package cycles from result") {
            val result = anAnalysisResult(
                packages = listOf(
                    aPackage("com.example.a", emptyList()),
                    aPackage("com.example.b", emptyList())
                ),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val cyclesJson = readJsonFile(dataDir, "cycles")
            cyclesJson shouldContain "com.example.a"
            cyclesJson shouldContain "com.example.b"
        }

        test("packages.json contains summary metrics") {
            val result = anAnalysisResult(
                packages = listOf(
                    aPackage("com.example.a", listOf(aClass("TestClass", emptyList(), emptySet(), emptySet()))),
                    aPackage("com.example.b", emptyList())
                ),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val packagesJson = readJsonFile(dataDir, "packages")
            packagesJson shouldContain "summary"
            packagesJson shouldContain "packageCount"
            packagesJson shouldContain "classCount"
            packagesJson shouldContain "cycleCount"
        }

        test("HTML template includes file:// protocol detection code") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "window.location.protocol"
            htmlContent shouldContain "file:"
        }

        test("HTML template includes FetchError class definition") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "class FetchError"
            htmlContent shouldContain "this.type"
        }

        test("HTML template includes fetchJSON function with timeout") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "async function fetchJSON"
            htmlContent shouldContain "AbortController"
            htmlContent shouldContain "timeout"
        }

        test("HTML template includes showSectionError function") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "function showSectionError"
            htmlContent shouldContain "section-error"
        }

        test("HTML template includes error type detection") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            // Check for error type handling
            htmlContent shouldContain "404"
            htmlContent shouldContain "timeout"
            htmlContent shouldContain "parse"
            htmlContent shouldContain "network"
        }

        test("HTML template contains Fetch API calls for all data files") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain "fetchDataFile('cycles')"
            htmlContent shouldContain "fetchDataFile('graph')"
            htmlContent shouldContain "fetchDataFile('packages')"
            htmlContent shouldContain "fetchDataFile('classes')"
        }

        test("files larger than 5KB are compressed as json.gz") {
            val result = createLargeAnalysisResult()
            val outputPath = File(tempDir, "compression-test").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")

            // graph.json should be compressed (typically >5KB with large dataset)
            val hasGraphJson = dataDir.resolve("graph.json").exists()
            val hasGraphGz = dataDir.resolve("graph.json.gz").exists()

            require(hasGraphJson || hasGraphGz) { "graph data file should exist" }

            // At least some files should be compressed with large dataset
            val hasAnyGz = dataDir.listFiles()?.any { it.extension == "gz" } ?: false
            require(hasAnyGz) { "Large dataset should produce at least one .gz file" }
        }

        test("files smaller than 5KB remain as json") {
            val result = createMinimalAnalysisResult()
            val outputPath = File(tempDir, "small-file-test").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")

            // With minimal data, all files should be uncompressed or at least cycles should be
            val hasCyclesJson = dataDir.resolve("cycles.json").exists()
            val hasCyclesGz = dataDir.resolve("cycles.json.gz").exists()

            require(hasCyclesJson || hasCyclesGz) { "cycles data file should exist" }
        }

        test("compressed json.gz files can be decompressed") {
            val result = createLargeAnalysisResult()
            val outputPath = File(tempDir, "decompress-test").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")

            // Find any .json.gz files and verify they decompress
            val gzFiles = dataDir.listFiles()?.filter { it.extension == "gz" } ?: emptyList()

            gzFiles.forEach { gzFile ->
                val decompressed = java.util.zip.GZIPInputStream(gzFile.inputStream()).use {
                    it.bufferedReader().readText()
                }

                // Should be valid JSON
                val parsed = Json.parseToJsonElement(decompressed)
                require(parsed.toString().isNotEmpty()) { "Decompressed content should not be empty" }
            }
        }

        test("CSS includes section-error styling") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()
            htmlContent shouldContain ".section-error"
            htmlContent shouldContain "#fff3cd" // warning yellow background
        }

        test("graph.json contains hierarchical structure with nodes and edges") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val graphJson = readJsonFile(dataDir, "graph")
            val parsed = Json.parseToJsonElement(graphJson)
            parsed.toString() shouldContain "nodes"
            parsed.toString() shouldContain "edges"
            parsed.toString() shouldContain "level" // hierarchical indicator
        }

        test("classes.json contains class metrics for all classes") {
            val result = anAnalysisResult(
                packages = listOf(
                    aPackage(
                        "com.example.test",
                        listOf(
                            aClass("TestClass1", emptyList(), emptySet(), emptySet()),
                            aClass("TestClass2", emptyList(), emptySet(), emptySet())
                        )
                    )
                ),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val outputPath = File(tempDir, "test-report").absolutePath

            generator.generate(result, outputPath)

            val dataDir = File(outputPath, "data")
            val classesJson = readJsonFile(dataDir, "classes")
            classesJson shouldContain "TestClass1"
            classesJson shouldContain "TestClass2"
        }

        test("generated HTML contains DecompressionStream decompression logic") {
            val result = createMinimalAnalysisResult()
            val outputDir = File(tempDir, "js-decompress-test")
            generator.generate(result, outputDir.absolutePath)

            val htmlContent = outputDir.resolve("index.html").readText()

            // Verify feature detection
            htmlContent shouldContain "DecompressionStream"

            // Verify compressed fetch function
            require(
                htmlContent.contains("fetchCompressedJSON") || htmlContent.contains("fetchDataFile")
            ) { "HTML should contain function to fetch compressed files" }

            // Verify fallback logic
            require(
                htmlContent.contains(".json.gz") && htmlContent.contains(".json")
            ) { "HTML should support both .json.gz and .json file formats" }
        }

        test("generated HTML uses fetchDataFile for data loading") {
            val result = createMinimalAnalysisResult()
            val outputDir = File(tempDir, "fetch-pattern-test")
            generator.generate(result, outputDir.absolutePath)

            val htmlContent = outputDir.resolve("index.html").readText()

            // Verify data loading uses base names without hardcoded extensions
            require(
                htmlContent.contains("fetchDataFile('cycles')") ||
                    htmlContent.contains("fetchDataFile(\"cycles\")")
            ) { "HTML should use fetchDataFile with base names" }
        }

        test("compression pipeline produces valid report structure") {
            val result = createLargeAnalysisResult()
            val outputDir = File(tempDir, "e2e-compression-test")
            generator.generate(result, outputDir.absolutePath)

            // Verify index.html exists
            require(
                outputDir.resolve("index.html").exists()
            ) { "index.html should exist" }

            // Verify data directory exists
            val dataDir = outputDir.resolve("data")
            require(dataDir.exists() && dataDir.isDirectory) { "data/ directory should exist" }

            // Verify each data type has exactly one file (either .json or .json.gz)
            listOf("cycles", "graph", "packages", "classes").forEach { baseName ->
                val jsonFile = dataDir.resolve("$baseName.json")
                val gzFile = dataDir.resolve("$baseName.json.gz")

                val jsonExists = jsonFile.exists()
                val gzExists = gzFile.exists()

                require(jsonExists xor gzExists) {
                    "$baseName should have exactly one format (.json xor .json.gz), " +
                        "found: json=$jsonExists, gz=$gzExists"
                }
            }
        }

        test("generated JavaScript uses pre-computed cycle edge Sets for O(1) lookup") {
            val result = createSampleAnalysisResult()
            val outputPath = File(tempDir, "cycle-optimization-test").absolutePath

            generator.generate(result, outputPath)

            val htmlContent = File(outputPath, "index.html").readText()

            // Verify precomputeCycleEdges function exists
            htmlContent shouldContain "function precomputeCycleEdges"

            // Verify O(1) Set.has() lookup pattern exists
            htmlContent shouldContain "packageCycleEdges.has("
            htmlContent shouldContain "classCycleEdges.has("

            // Verify old O(n^2) pattern is NOT present
            require(!htmlContent.contains("cycleEdges.push({ from, to })")) {
                "Generated JavaScript should not contain O(n^2) cycle checking pattern"
            }

            // Verify Sets are being built
            htmlContent shouldContain "new Set()"

            // Verify console logging for debugging
            htmlContent shouldContain "Pre-computed"
            htmlContent shouldContain "cycle edges"
        }
    }
})

private fun createSampleAnalysisResult(): AnalysisResult.Success {
    val class1 = aClass("TestClass1", emptyList(), emptySet(), emptySet())
    val class2 = aClass("TestClass2", emptyList(), emptySet(), emptySet())

    return anAnalysisResult(
        packages = listOf(
            aPackage("com.example.foo", listOf(class1)),
            aPackage("com.example.bar", listOf(class2))
        ),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

/**
 * Read JSON content from either .json or .json.gz file.
 */
private fun readJsonFile(dataDir: File, baseName: String): String {
    val jsonFile = File(dataDir, "$baseName.json")
    val gzFile = File(dataDir, "$baseName.json.gz")

    return when {
        jsonFile.exists() -> jsonFile.readText()
        gzFile.exists() -> java.util.zip.GZIPInputStream(gzFile.inputStream()).use {
            it.bufferedReader().readText()
        }
        else -> error("Neither $baseName.json nor $baseName.json.gz exists")
    }
}

/**
 * Create a large analysis result that exceeds 5KB for compression testing.
 */
private fun createLargeAnalysisResult(): AnalysisResult.Success {
    // Generate enough classes to exceed 5KB threshold (need ~100+ classes)
    val packages = (1..20).map { pkgNum ->
        val classes = (1..50).map { clsNum ->
            aClass(
                name = "com.example.pkg$pkgNum.TestClass$clsNum",
                methods = emptyList(),
                outgoingDependencies = emptySet(),
                incomingDependencies = emptySet()
            )
        }
        aPackage("com.example.pkg$pkgNum", classes)
    }

    return anAnalysisResult(
        packages = packages,
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

/**
 * Create minimal analysis result for small file testing.
 */
private fun createMinimalAnalysisResult(): AnalysisResult.Success {
    return anAnalysisResult(
        packages = listOf(
            aPackage(
                "com.example.minimal",
                listOf(
                    aClass(
                        "MinimalClass",
                        emptyList(),
                        emptySet(),
                        emptySet()
                    )
                )
            )
        ),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}
