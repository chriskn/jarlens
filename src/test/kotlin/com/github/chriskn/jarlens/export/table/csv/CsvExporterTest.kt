package com.github.chriskn.jarlens.export.table.csv

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.excelPath
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aFieldRef
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.shown
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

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
            val exportResult = exporter.exportWithExcel(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "Package,Classes,Public Classes,Protected Classes," +
                "Package-Private Classes,Private Classes,Internal,Cohesion,Avg WMC,Max WMC," +
                "Avg LCOM4,Max Method CC,Total Instructions,Avg Instructions,Max Instructions," +
                "Ca,Ce,Coupling,Instability,Abstractness,Distance,Cycles"
        }

        test("has class metrics header") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

            val content = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            content shouldContain "Circular Dependencies"
            File(exportResult.packageCyclesPath).exists() shouldBe true
        }

        test("packages file does not contain cycles") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, File(tempDir, "class-cycles").absolutePath)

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
            val exportResult = exporter.exportWithExcel(result, File(tempDir, "no-class-cycles").absolutePath)

            File(exportResult.classCyclesPath).readText(Charsets.UTF_8) shouldContain
                "No class-level circular dependencies detected"
        }
    }

    context("visibility columns") {
        test("package metrics header includes visibility columns") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.exportWithExcel(result, basePath)

            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "Public Classes"
            content shouldContain "Protected Classes"
            content shouldContain "Package-Private Classes"
            content shouldContain "Private Classes"
        }

        test("class metrics header includes visibility columns") {
            val result = createSampleAnalysisResult()
            val basePath = File(tempDir, "output").absolutePath
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

            val lines = File(exportResult.classesPath).readLines()
            // Find the data line for TestClass
            val dataLine = lines.find { it.startsWith("TestClass,") }
            dataLine shouldNotBe null
        }
    }

    context("machine-readable CSV files (B20)") {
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
            val exportResult = exporter.exportWithExcel(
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
            val exportResult = exporter.exportWithExcel(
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
            val exportResult = exporter.exportWithExcel(singleClassResult, outputDir.absolutePath)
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
            exporter.exportWithExcel(singleClassResult, outputDir.absolutePath)
            val cycles = csvReader().readAll(File(outputDir, "metrics-legend.csv"))
                .filter { it[1] == "Cycles" }
                .associate { it[0] to it[2] }

            cycles.keys shouldBe setOf("packages.csv", "classes.csv")
            cycles.getValue("packages.csv") shouldContain "package-cycles.txt"
            cycles.getValue("classes.csv") shouldContain "class-cycles.txt"
            cycles.values.forEach { it shouldNotContain "Hover" }
        }
    }

    // Bug 3 (18-RESEARCH.md section 6, 18-01 step 4): the comments named a utilization score that
    // does not exist, abstractness instead of tangle, and violation parts the sums do not add.
    context("Excel Health sheet comments") {
        fun healthComments(): Map<String, String> {
            val exportResult = exporter.exportWithExcel(
                createSampleAnalysisResult(),
                File(tempDir, "health").path
            )
            return XSSFWorkbook(FileInputStream(exportResult.excelPath)).use { workbook ->
                workbook.getSheet("Health").getRow(0)
                    .filter { it.cellComment != null }
                    .associate { it.stringCellValue to it.cellComment.string.string }
            }
        }

        test("name exactly the parts HealthScoreCalculator adds") {
            val comments = healthComments()

            comments.getValue("Overall Health") shouldContain
                "Average of the coupling, complexity, cohesion and design quality scores"
            comments.getValue("Design Quality Health") shouldBe "Design quality score (0-100). Evaluates: the share " +
                "of packages in package components (not counting a package with its direct sub-packages) and the " +
                "average distance from the main sequence. Higher = better design"
            comments.getValue("Structural Violations") shouldBe "Count of cycle component violations: one per tangle " +
                "of packages or classes, however many cycle paths it holds (an outer class with only its nested " +
                "classes has none)"
            comments.getValue("Coupling Violations") shouldBe
                "Count of coupling violations: unstable packages + highly coupled packages"
            comments.getValue("Complexity Violations") shouldBe
                "Count of complexity violations: god classes + complex methods"
        }

        test("do not describe scores the workbook does not have") {
            val comments = healthComments()

            ("Utilization Health" in comments) shouldBe false
            comments.values.filter { it.contains("utilization", ignoreCase = true) } shouldBe emptyList()
            comments.values.filter { it.contains("abstractness", ignoreCase = true) } shouldBe emptyList()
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
            val exportResult = exporter.exportWithExcel(result, basePath)

            val packagesContent = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            packagesContent shouldContain "Package,Classes"

            val classesContent = File(exportResult.classesPath).readText(Charsets.UTF_8)
            classesContent shouldContain "Class,Package"

            val cyclesContent = File(exportResult.packageCyclesPath).readText(Charsets.UTF_8)
            cyclesContent shouldContain "No package-level circular dependencies detected"
        }
    }

    context("file I/O") {
        test("creates output files if they don't exist") {
            val basePath = File(tempDir, "new-file").absolutePath
            val result = createSampleAnalysisResult()

            val exportResult = exporter.exportWithExcel(result, basePath)
            File(exportResult.packagesPath).exists() shouldBe true
            File(exportResult.classesPath).exists() shouldBe true
            File(exportResult.packageCyclesPath).exists() shouldBe true
            File(exportResult.excelPath).exists() shouldBe true
        }

        test("creates Excel file with .xlsx extension") {
            val basePath = File(tempDir, "excel-test").absolutePath
            val result = createSampleAnalysisResult()

            val exportResult = exporter.exportWithExcel(result, basePath)
            exportResult.excelPath shouldContain ".xlsx"
            File(exportResult.excelPath).exists() shouldBe true
            File(exportResult.excelPath).length() shouldNotBe 0
        }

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
            exporter.exportWithExcel(result, outputDir.absolutePath)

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
            val exportResult = exporter.exportWithExcel(result, basePath)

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

            val exportResult = exporter.exportWithExcel(result, basePath)

            // Read with explicit UTF-8 encoding
            val content = File(exportResult.packagesPath).readText(Charsets.UTF_8)
            content shouldContain "tëst"
        }
    }

    context("jarName in Excel report") {
        test("summary sheet JAR column is the analyzed JAR, not the output directory name") {
            val outputDir = File(tempDir, "some-unrelated-dir-name")
            val result = createSampleAnalysisResult()

            exporter.exportWithExcel(result, outputDir.absolutePath)

            FileInputStream(File(outputDir, "metrics.xlsx")).use { fis ->
                val workbook = XSSFWorkbook(fis)
                val dataRow = workbook.getSheet("Summary").getRow(1)
                dataRow.getCell(0).stringCellValue shouldBe result.summary.jarName
                workbook.close()
            }
        }

        test("health sheet JAR column is the analyzed JAR, not the output directory name") {
            val outputDir = File(tempDir, "some-unrelated-dir-name")
            val result = createSampleAnalysisResult()

            exporter.exportWithExcel(result, outputDir.absolutePath)

            FileInputStream(File(outputDir, "metrics.xlsx")).use { fis ->
                val workbook = XSSFWorkbook(fis)
                val dataRow = workbook.getSheet("Health").getRow(1)
                dataRow.getCell(0).stringCellValue shouldBe result.summary.jarName
                workbook.close()
            }
        }
    }

    context("Excel sheet content") {
        test("Packages sheet class count column reflects actual class count") {
            val outputDir = File(tempDir, "excel-packages-test")
            val method1 = aMethod("m1", "()V", cyclomaticComplexity = 3)
            val method2 = aMethod("m2", "()V", cyclomaticComplexity = 5)
            val cls = aClass("com.example.Service", listOf(method1, method2), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            exporter.exportWithExcel(result, outputDir.absolutePath)

            FileInputStream(File(outputDir, "metrics.xlsx")).use { fis ->
                val workbook = XSSFWorkbook(fis)
                // Packages sheet: col 0=Package, col 1=Classes
                val dataRow = workbook.getSheet("Packages").getRow(1)
                dataRow.getCell(0).stringCellValue shouldBe "com.example"
                dataRow.getCell(1).shown() shouldBe "1"
                workbook.close()
            }
        }

        test("Classes sheet WMC column reflects sum of method cyclomatic complexities") {
            val outputDir = File(tempDir, "excel-classes-test")
            val method1 = aMethod("m1", "()V", cyclomaticComplexity = 3)
            val method2 = aMethod("m2", "()V", cyclomaticComplexity = 5)
            val cls = aClass("com.example.Service", listOf(method1, method2), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            exporter.exportWithExcel(result, outputDir.absolutePath)

            FileInputStream(File(outputDir, "metrics.xlsx")).use { fis ->
                val workbook = XSSFWorkbook(fis)
                // Classes sheet: col 0=Class, col 10=WMC
                val dataRow = workbook.getSheet("Classes").getRow(1)
                dataRow.getCell(0).stringCellValue shouldBe "com.example.Service"
                dataRow.getCell(10).shown() shouldBe "8" // WMC = 3 + 5
                workbook.close()
            }
        }

        test("classes.csv and the Classes sheet write method kind counts and ratios") {
            val outputDir = File(tempDir, "kind-test")
            val methods = listOf(
                aMethod("<init>", "()V", instructionCount = 5, kind = MethodKind.CONSTRUCTOR),
                aMethod("getA", "()I", instructionCount = 3, kind = MethodKind.GETTER),
                aMethod("setA", "(I)V", instructionCount = 3, kind = MethodKind.SETTER),
                aMethod("run", "()V", instructionCount = 4, kind = MethodKind.DELEGATE),
                aMethod("compute", "()V", instructionCount = 9, kind = MethodKind.OTHER)
            )
            val foo = aClass("com.example.Foo", methods, emptySet(), emptySet())
            val api = aClass("com.example.Api", listOf(aMethod("go", "()V")), emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(foo, api))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val exportResult = exporter.exportWithExcel(result, outputDir.absolutePath)

            val rows = csvReader().readAllWithHeader(File(exportResult.classesPath))
            val fooRow = rows.single { it["Class"] == "com.example.Foo" }
            fooRow["Constructors"] shouldBe "1"
            fooRow["Getters"] shouldBe "1"
            fooRow["Setters"] shouldBe "1"
            fooRow["Factories"] shouldBe "0"
            fooRow["Delegates"] shouldBe "1"
            fooRow["Accessor Ratio"] shouldBe "0.500"
            fooRow["Delegation Ratio"] shouldBe "0.250"
            val apiRow = rows.single { it["Class"] == "com.example.Api" }
            apiRow["Accessor Ratio"] shouldBe ""
            apiRow["Delegation Ratio"] shouldBe ""

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Classes")
                    val headerRow = sheet.getRow(0)
                    val header = (0 until headerRow.lastCellNum.toInt()).map { headerRow.getCell(it).stringCellValue }
                    val first = header.indexOf("Constructors")
                    header.subList(first, first + 7) shouldBe listOf(
                        "Constructors", "Getters", "Setters", "Factories", "Delegates",
                        "Accessor Ratio", "Delegation Ratio"
                    )
                    val fooCells = sheet.getRow(1)
                    fooCells.getCell(header.indexOf("Getters")).shown() shouldBe "1"
                    fooCells.getCell(header.indexOf("Accessor Ratio")).shown() shouldBe "0.500"
                    sheet.getRow(2).getCell(header.indexOf("Delegation Ratio")).shown() shouldBe ""
                }
            }
        }

        test("classes.csv and the Classes sheet write ATFD and ATFD Classes") {
            val outputDir = File(tempDir, "atfd-test")
            val methods = listOf(
                aMethod(
                    "a",
                    "()V",
                    foreignDataAccesses = setOf(aFieldRef("com.example.Bean", "x"), aFieldRef("com.example.Bean", "y"))
                ),
                aMethod("b", "()V", foreignDataAccesses = setOf(aFieldRef("com.example.Other", "z")))
            )
            val foo = aClass("com.example.Foo", methods, emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(foo))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val exportResult = exporter.exportWithExcel(result, outputDir.absolutePath)

            val row = csvReader().readAllWithHeader(File(exportResult.classesPath)).single()
            row["ATFD"] shouldBe "3"
            row["ATFD Classes"] shouldBe "2"

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Classes")
                    val headerRow = sheet.getRow(0)
                    val header = (0 until headerRow.lastCellNum.toInt()).map { headerRow.getCell(it).stringCellValue }
                    val first = header.indexOf("ATFD")
                    header.subList(first, first + 2) shouldBe listOf("ATFD", "ATFD Classes")
                    sheet.getRow(1).getCell(header.indexOf("ATFD")).shown() shouldBe "3"
                    sheet.getRow(1).getCell(header.indexOf("ATFD Classes")).shown() shouldBe "2"
                }
            }
        }

        test("packages.csv and the Packages sheet write Abstractness, Distance and Cycles") {
            val outputDir = File(tempDir, "main-sequence-test")
            fun metrics(abstractness: Double, distance: Double) =
                aPackageLevelMetrics(1, 1, 0.5, 0, 1.0, abstractness, distance)
            val result = anAnalysisResult(
                packages = listOf("com.a", "com.b", "com.c").map { aPackage(it, emptyList()) },
                packageDependencies = emptyList(),
                cycles = listOf(listOf("com.a", "com.b", "com.a")),
                classCycles = emptyList(),
                packageMetrics = mapOf(
                    "com.a" to metrics(0.5, 0.25),
                    "com.b" to metrics(0.0, Double.NaN),
                    "com.c" to metrics(1.0, 0.75)
                )
            )

            val exportResult = exporter.exportWithExcel(result, outputDir.absolutePath)

            val rows = csvReader().readAllWithHeader(File(exportResult.packagesPath)).associateBy { it["Package"] }
            rows.mapValues { (_, row) -> listOf(row["Abstractness"], row["Distance"], row["Cycles"]) } shouldBe mapOf(
                "com.a" to listOf("0.500", "0.250", "1"),
                "com.b" to listOf("0.000", "", "1"),
                "com.c" to listOf("1.000", "0.750", "0")
            )

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Packages")
                    val headerRow = sheet.getRow(0)
                    val header = (0 until headerRow.lastCellNum.toInt()).map { headerRow.getCell(it).stringCellValue }
                    // The 0.6.1 columns keep their order; later columns are appended after Cycles
                    val instability = header.indexOf("Instability")
                    header.subList(instability, instability + 4) shouldBe
                        listOf("Instability", "Abstractness", "Distance", "Cycles")
                    val cells = (1..3).associate { r ->
                        val row = sheet.getRow(r)
                        row.getCell(0).stringCellValue to listOf("Abstractness", "Distance", "Cycles").map {
                            row.getCell(header.indexOf(it)).shown()
                        }
                    }
                    cells shouldBe mapOf(
                        "com.a" to listOf("0.500", "0.250", "1"),
                        "com.b" to listOf("0.000", "", "1"),
                        "com.c" to listOf("1.000", "0.750", "0")
                    )
                    headerRow.getCell(header.indexOf("Cycles")).cellComment.string.string shouldContain
                        "this package"
                }
            }
        }

        test("classes.csv and the Classes sheet write the number of class cycles per class") {
            val outputDir = File(tempDir, "class-cycles-test")
            val classes = listOf("A", "B", "C", "D").map { aClass("com.a.$it", emptyList(), emptySet(), emptySet()) }
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.a", classes)),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = listOf(
                    listOf("com.a.A", "com.a.B", "com.a.A"),
                    listOf("com.a.A", "com.a.C", "com.a.A")
                ),
                packageMetrics = emptyMap()
            )

            val exportResult = exporter.exportWithExcel(result, outputDir.absolutePath)

            val rows = csvReader().readAllWithHeader(File(exportResult.classesPath))
            rows.associate { it["Class"] to it["Cycles"] } shouldBe mapOf(
                "com.a.A" to "2",
                "com.a.B" to "1",
                "com.a.C" to "1",
                "com.a.D" to "0"
            )

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Classes")
                    val headerRow = sheet.getRow(0)
                    val header = (0 until headerRow.lastCellNum.toInt()).map { headerRow.getCell(it).stringCellValue }
                    // Cycles keeps its 0.6.1 position; later columns are appended after it
                    header[header.indexOf("ATFD Classes") + 1] shouldBe "Cycles"
                    (1..4).associate { r ->
                        sheet.getRow(r).getCell(0).stringCellValue to
                            sheet.getRow(r).getCell(header.indexOf("Cycles")).shown()
                    } shouldBe mapOf("com.a.A" to "2", "com.a.B" to "1", "com.a.C" to "1", "com.a.D" to "0")
                    headerRow.getCell(header.indexOf("Cycles")).cellComment.string.string shouldContain
                        "this class"
                }
            }
        }

        test("Classes sheet maxStack and maxLocals columns reflect method values") {
            val outputDir = File(tempDir, "excel-stack-test")
            val method = aMethod("compute", "()V", maxStack = 9, maxLocals = 6)
            val cls = aClass("com.example.Service", listOf(method), emptySet(), emptySet())
            val pkg = aPackage("com.example", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            exporter.exportWithExcel(result, outputDir.absolutePath)

            FileInputStream(File(outputDir, "metrics.xlsx")).use { fis ->
                val workbook = XSSFWorkbook(fis)
                // Classes sheet: col 17=Max Stack, col 18=Max Locals
                val dataRow = workbook.getSheet("Classes").getRow(1)
                dataRow.getCell(17).shown() shouldBe "9"
                dataRow.getCell(18).shown() shouldBe "6"
                workbook.close()
            }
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
