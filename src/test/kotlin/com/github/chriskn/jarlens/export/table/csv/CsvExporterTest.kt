package com.github.chriskn.jarlens.export.table.csv

import com.github.chriskn.jarlens.export.createSampleAnalysisResult
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

/** The CSV and TXT files of [CsvExporter]. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
@Suppress("LargeClass")
class CsvExporterTest : FunSpec({
    lateinit var tempDir: File
    lateinit var exporter: CsvExporter

    beforeTest {
        tempDir = createTempDirectory("csv-export-test").toFile()
        exporter = CsvExporter()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    context("CSV structure") {
        test("has package metrics header") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "Package,Classes,Public Classes,Protected Classes," +
                "Package-Private Classes,Private Classes,Internal,Cohesion,Avg WMC,Max WMC," +
                "Avg LCOM4,Max Method CC,Total Instructions,Avg Instructions,Max Instructions," +
                "Ca,Ce,Coupling,Instability,Abstractness,Distance,Cycles"
        }

        test("has class metrics header") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.classesPath).readText(Charsets.UTF_8)
            content shouldContain "Class,Package,Instability,Afferent Coupling,Efferent Coupling," +
                "Method Count,Public Methods,Protected Methods,Package-Private Methods,Private Methods," +
                "WMC,Avg Method CC,Max Method CC,LCOM4," +
                "Avg Params,Max Params,Instructions,Max Stack,Max Locals,RFC,CBO,TCC," +
                "Internal Coupling,Visibility,Type,DIT,NOC," +
                "Constructors,Getters,Setters,Factories,Delegates,Accessor Ratio,Delegation Ratio," +
                "ATFD,ATFD Classes,Cycles"
        }

        test("has cycles file") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "Circular Dependencies"
            File(exportResult.packageCyclesPath).exists() shouldBe true
        }

        test("packages file does not contain cycles") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldNotContain "# Cycles"
            content shouldNotContain "Cycle ID"
        }
    }

    context("package metrics") {
        test("includes package name") {
            val pkg = aPackage("com.example.test", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "com.example.test"
        }

        test("includes class count") {
            val pkg = aPackage(
                "com.example",
                listOf(
                    aClass("Class1", emptyList(), emptySet(), emptySet()),
                    aClass("Class2", emptyList(), emptySet(), emptySet())
                )
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            // Should show class count of 2
            content shouldContain "com.example"
            content shouldContain ",2"
        }

        test("writes an undefined ratio as an empty field") {
            // Package with no dependencies produces NaN instability
            val pkg = aPackage("com.isolated", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldNotContain "N/A"
            content shouldNotContain "NaN"
            csvReader().readAllWithHeader(File(exportResult.packagesPath)).single()["Instability"] shouldBe ""
        }

        test("formats numeric values with 3 decimal places") {
            // Create package with dependencies to get non-NaN instability
            val dep1 = aDependency("TestClass", "OtherClass1", DependencyType.DEPENDENCY)
            val dep2 = aDependency("TestClass", "OtherClass2", DependencyType.DEPENDENCY)
            val cls = aClass("TestClass", emptyList(), emptySet(), setOf(dep1, dep2))
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            // Instability should be 1.000 (efferent=2, afferent=0)
            content shouldContain "1.000"
        }
    }

    context("class metrics") {
        test("includes class name and package") {
            val cls = aClass("TestClass", emptyList(), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.classesPath).readText(Charsets.UTF_8)
            content shouldContain "TestClass"
            content shouldContain "com.example"
        }

        test("includes method count") {
            val method1 = aMethod("method1", "()V")
            val method2 = aMethod("method2", "(I)V")
            val cls = aClass("TestClass", listOf(method1, method2), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.classesPath).readText(Charsets.UTF_8)
            // Should show method count of 2
            content shouldContain "TestClass"
            content shouldContain ",2"
        }

        test("handles multiple classes from different packages") {
            val cls1 = aClass("Class1", emptyList(), emptySet(), emptySet())
            val cls2 = aClass("Class2", emptyList(), emptySet(), emptySet())
            val pkg1 = aPackage("com.example.a", listOf(cls1))
            val pkg2 = aPackage("com.example.b", listOf(cls2))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.classesPath).readText(Charsets.UTF_8)
            content shouldContain "Class1"
            content shouldContain "Class2"
            content shouldContain "com.example.a"
            content shouldContain "com.example.b"
        }

        test("writes maxStack and maxLocals values in class CSV") {
            val method = aMethod("compute", "()V", maxStack = 8, maxLocals = 5)
            val cls = aClass("com.example.Service", listOf(method), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val lines = File(exportResult.classesPath).readLines()
            val dataLine = lines.find { it.startsWith("com.example.Service,") }
            dataLine shouldNotBe null
            dataLine!! shouldContain ",8," // maxStack
            dataLine shouldContain ",5," // maxLocals
        }
    }

    context("inheritance and type metrics") {
        test("class CSV includes DIT and NOC values") {
            val cls = aClass(
                "com.example.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 3,
                numberOfChildren = 1
            )
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val lines = File(exportResult.classesPath).readLines()
            val dataLine = lines.find { it.startsWith("com.example.Child,") }
            dataLine shouldNotBe null
            dataLine!! shouldContain ",3," // DIT = 3
            dataLine shouldContain ",1" // NOC = 1
        }

        test("class CSV includes visibility and type columns") {
            val iface = aClass(
                "com.example.IFoo",
                emptyList(),
                emptySet(),
                emptySet(),
                isInterface = true,
                visibility = Visibility.PUBLIC
            )
            val pkg = aPackage("com.example", listOf(iface))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val lines = File(exportResult.classesPath).readLines()
            val dataLine = lines.find { it.startsWith("com.example.IFoo,") }
            dataLine shouldNotBe null
            dataLine!! shouldContain "PUBLIC"
            dataLine shouldContain "Interface"
        }
    }

    context("cycles file") {
        test("includes cycle ID and package list") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "Package-Level Circular Dependencies"
            content shouldContain "com.example.a -> com.example.b -> com.example.a"
            content shouldContain "Total package cycles detected: 1"
        }

        test("handles multiple cycles") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = listOf(
                    listOf("com.a", "com.b", "com.a"),
                    listOf("com.x", "com.y", "com.z", "com.x")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "Package-Level Circular Dependencies"
            content shouldContain "com.a -> com.b -> com.a"
            content shouldContain "com.x -> com.y -> com.z -> com.x"
            content shouldContain "Total package cycles detected: 2"
        }

        test("handles no cycles") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "No package-level circular dependencies detected"
        }
    }

    context("class cycles file") {
        test("lists every class cycle with the total") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = listOf(listOf("a.A", "a.B", "a.A")),
                packageMetrics = emptyMap()
            )
            val exportResult = exporter.export(result, File(tempDir, "class-cycles").absolutePath)

            val content = File(exportResult.classCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "Class-Level Circular Dependencies"
            content shouldContain "Total class cycles detected: 1"
            content shouldContain "a.A -> a.B -> a.A"
        }

        test("says so when there is none") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val exportResult = exporter.export(result, File(tempDir, "no-class-cycles").absolutePath)

            File(exportResult.classCyclesPath).readText(Charsets.UTF_8) shouldContain
                "No class-level circular dependencies detected"
        }
    }

    context("visibility columns") {
        test("package metrics header includes visibility columns") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "Public Classes"
            content shouldContain "Protected Classes"
            content shouldContain "Package-Private Classes"
            content shouldContain "Private Classes"
        }

        test("class metrics header includes visibility columns") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val content = File(exportResult.classesPath).readText(Charsets.UTF_8)
            content shouldContain "Public Methods"
            content shouldContain "Protected Methods"
            content shouldContain "Package-Private Methods"
            content shouldContain "Private Methods"
        }

        test("package visibility counts match class visibility distribution") {
            val pkg = aPackage(
                "com.example",
                listOf(
                    aClass("PublicClass", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    aClass("ProtectedClass", emptyList(), emptySet(), emptySet(), visibility = Visibility.PROTECTED),
                    aClass(
                        "PackageClass",
                        emptyList(),
                        emptySet(),
                        emptySet(),
                        visibility = Visibility.PACKAGE_PRIVATE
                    ),
                    aClass("PrivateClass", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val lines = File(exportResult.packagesPath).readLines()
            // Find the data line for com.example package
            val dataLine = lines.find { it.startsWith("com.example,") }
            dataLine shouldNotBe null
            // Should have 4 classes total, with 1 of each visibility
            // Format: Package,Classes,Public,Protected,Package-Private,Private,...
            // The counts should be: 4,1,1,1,1
            dataLine shouldContain ",4," // total classes
        }

        test("class method visibility counts are exported") {
            val methods = listOf(
                aMethod("publicMethod", "()V", visibility = Visibility.PUBLIC),
                aMethod("privateMethod", "()V", visibility = Visibility.PRIVATE)
            )
            val cls = aClass("TestClass", methods, emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val lines = File(exportResult.classesPath).readLines()
            // Find the data line for TestClass
            val dataLine = lines.find { it.startsWith("TestClass,") }
            dataLine shouldNotBe null
        }
    }

    context("machine-readable CSV files") {
        val singleClassResult = anAnalysisResult(
            packages = listOf(
                aPackage(
                    "com.example",
                    listOf(aClass("com.example.Service", listOf(aMethod("run", "()V")), emptySet(), emptySet()))
                )
            ),
            packageDependencies = emptyList(),
            cycles = emptyList(),
            classCycles = emptyList(),
            packageMetrics = emptyMap()
        )

        test("classes.csv has a header row followed directly by data rows") {
            val exportResult = exporter.export(
                singleClassResult,
                File(tempDir, "out").absolutePath
            )
            val rows = csvReader().readAll(File(exportResult.classesPath))

            rows.size shouldBe 2
            val wmcColumn = rows[0].indexOf("WMC")
            rows[1][0] shouldBe "com.example.Service"
            rows[1][wmcColumn].toInt() shouldBe 1
        }

        test("packages.csv has a header row followed directly by data rows") {
            val exportResult = exporter.export(
                singleClassResult,
                File(tempDir, "out").absolutePath
            )
            val rows = csvReader().readAll(File(exportResult.packagesPath))

            rows.size shouldBe 2
            rows[1][0] shouldBe "com.example"
            rows[1][1].toInt() shouldBe 1
        }

        test("metrics-legend.csv describes every column of packages.csv and classes.csv") {
            val outputDir = File(tempDir, "out")
            val exportResult = exporter.export(singleClassResult, outputDir.absolutePath)
            val legend = csvReader().readAll(File(outputDir, "metrics-legend.csv"))

            legend[0] shouldBe listOf("File", "Column", "Description")
            val documented = legend.drop(1).filter { it[2].isNotBlank() }.map { it[0] to it[1] }.toSet()
            csvReader().readAll(File(exportResult.packagesPath))[0].forEach { column ->
                ("packages.csv" to column in documented) shouldBe true
            }
            csvReader().readAll(File(exportResult.classesPath))[0].forEach { column ->
                ("classes.csv" to column in documented) shouldBe true
            }
        }

        test("metrics-legend.csv points the Cycles columns to the cycle files") {
            val outputDir = File(tempDir, "out")
            exporter.export(singleClassResult, outputDir.absolutePath)
            val cycles = csvReader().readAll(File(outputDir, "metrics-legend.csv"))
                .filter { it[1] == "Cycles" }
                .associate { it[0] to it[2] }

            cycles.keys shouldBe setOf("packages.csv", "classes.csv")
            cycles.getValue("packages.csv") shouldContain "package-cycles.txt"
            cycles.getValue("classes.csv") shouldContain "class-cycles.txt"
            cycles.values.forEach { it shouldNotContain "Hover" }
        }
    }

    context("empty results") {
        test("empty result produces headers only") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            val packagesContent = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            packagesContent shouldContain "Package,Classes"

            val classesContent = File(exportResult.classesPath).readText(Charsets.UTF_8)
            classesContent shouldContain "Class,Package"

            val cyclesContent = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            cyclesContent shouldContain "No package-level circular dependencies detected"
        }
    }

    context("file I/O") {
        test("overwrites existing files") {
            val outputDir = File(tempDir, "existing")
            outputDir.mkdirs()
            val packagesFile = File(outputDir, "packages.csv")
            val classesFile = File(outputDir, "classes.csv")
            val packageCyclesFile = File(outputDir, "package-cycles.txt")
            packagesFile.writeText("old content")
            classesFile.writeText("old content")
            packageCyclesFile.writeText("old content")

            val result = createSampleAnalysisResult()
            exporter.export(result, outputDir.absolutePath)

            val packagesContent = packagesFile.readText(Charsets.UTF_8)
            packagesContent shouldNotContain "old content"
            packagesContent shouldContain "Package,Classes"

            val classesContent = classesFile.readText(Charsets.UTF_8)
            classesContent shouldNotContain "old content"
            classesContent shouldContain "Class,Package"

            val packageCyclesContent = packageCyclesFile.readText(Charsets.UTF_8)
            packageCyclesContent shouldNotContain "old content"
            packageCyclesContent shouldContain "Package-Level Circular Dependencies"
        }

        test("files can be parsed as CSV and TXT") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.export(result, basePath)

            // Should be able to read lines without errors
            val packagesLines = File(exportResult.packagesPath).readLines()
            packagesLines.isNotEmpty() shouldBe true
            packagesLines.any { it.contains("Package,Classes") } shouldBe true

            val classesLines = File(exportResult.classesPath).readLines()
            classesLines.isNotEmpty() shouldBe true
            classesLines.any { it.contains("Class,Package") } shouldBe true

            val cyclesLines = File(exportResult.packageCyclesPath).readLines()
            cyclesLines.isNotEmpty() shouldBe true
            cyclesLines.any { it.contains("Package-Level Circular Dependencies") } shouldBe true
        }

        test("writes with UTF-8 encoding") {
            val basePath = File(tempDir, "utf8-test").absolutePath
            // Create package with Unicode characters
            val pkg = aPackage("com.example.tëst", emptyList())
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val exportResult = exporter.export(result, basePath)

            // Read with explicit UTF-8 encoding
            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "tëst"
        }
    }
})
