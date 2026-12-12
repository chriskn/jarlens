package com.github.chriskn.jarlens.export.table

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.excelPath
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aFieldRef
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aMethodCall
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.shown
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

/** methods.csv and the Excel "Methods" sheet: one row per method. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class MethodExportTest : FunSpec({
    lateinit var tempDir: File
    lateinit var exporter: CsvExporter

    beforeTest {
        tempDir = createTempDirectory("method-export-test").toFile()
        exporter = CsvExporter()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    context("methods.csv and Methods sheet") {
        val expectedHeader = listOf(
            "Package", "Class", "Method", "Descriptor", "Visibility", "Is Lambda", "Kind",
            "Cyclomatic Complexity", "Instructions", "Loops", "Max Loop Nesting", "Switch Cases",
            "Max Stack", "Max Locals", "Parameters", "Fan-In", "Fan-Out", "Instability",
            "Distinct Called Classes", "ATFD", "ATFD Resolved",
            "Is Static", "Has Body", "Is Generated", "Enclosing Method", "First Line", "Declaring Class",
            "Violations"
        )

        fun methodResult(): AnalysisResult.Success {
            val call =
                aMethodCall("com.example.Service", "run(I)V", "com.example.Other", "go()V", DependencyType.DEPENDENCY)
            val run = aMethod(
                "run",
                "(I)V",
                outgoingCalls = setOf(call),
                visibility = Visibility.PROTECTED,
                cyclomaticComplexity = 12,
                instructionCount = 80,
                loopCount = 2,
                maxLoopNestingDepth = 2,
                maxStack = 4,
                maxLocals = 6,
                switchCaseCount = 3,
                kind = MethodKind.DELEGATE,
                foreignDataAccesses = setOf(aFieldRef("com.example.Other", "a"), aFieldRef("com.example.Other", "b")),
                resolvedAccessorData = setOf(aFieldRef("com.example.Impl", "c")),
                firstLine = 17,
                declaringClass = "com.example.Service$1"
            )
            val lambda = aMethod(
                "lambda\$run\$0",
                "()V",
                visibility = Visibility.PRIVATE,
                isStatic = true,
                enclosingMethod = "run(I)V"
            )
            val cls = aClass("com.example.Service", listOf(run, lambda), emptySet(), emptySet())
            return anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
        }

        test("methods.csv has one row per method with the documented header") {
            val exportResult = exporter.exportWithExcel(methodResult(), File(tempDir, "out").absolutePath)

            File(exportResult.methodsPath).name shouldBe "methods.csv"
            val rows = csvReader().readAll(File(exportResult.methodsPath))
            rows[0] shouldBe expectedHeader
            rows.size shouldBe 3
        }

        test("methods.csv writes metric values per method") {
            val exportResult = exporter.exportWithExcel(methodResult(), File(tempDir, "out").absolutePath)

            val rows = csvReader().readAllWithHeader(File(exportResult.methodsPath))
            val run = rows.single { it["Method"] == "run" }
            run["Package"] shouldBe "com.example"
            run["Class"] shouldBe "com.example.Service"
            run["Descriptor"] shouldBe "(I)V"
            run["Visibility"] shouldBe "PROTECTED"
            run["Is Lambda"] shouldBe "false"
            run["Kind"] shouldBe "DELEGATE"
            run["Cyclomatic Complexity"] shouldBe "12"
            run["Instructions"] shouldBe "80"
            run["Loops"] shouldBe "2"
            run["Max Loop Nesting"] shouldBe "2"
            run["Switch Cases"] shouldBe "3"
            run["Max Stack"] shouldBe "4"
            run["Max Locals"] shouldBe "6"
            run["Parameters"] shouldBe "1"
            run["Fan-In"] shouldBe "0"
            run["Fan-Out"] shouldBe "1"
            run["Instability"] shouldBe "1.000"
            run["Distinct Called Classes"] shouldBe "1"
            run["ATFD"] shouldBe "2"
            run["ATFD Resolved"] shouldBe "3"
            run["Is Static"] shouldBe "false"
            run["Has Body"] shouldBe "true"
            run["Is Generated"] shouldBe "false"
            run["Enclosing Method"] shouldBe ""
            run["First Line"] shouldBe "17"
            run["Declaring Class"] shouldBe "com.example.Service$1"
        }

        test("methods.csv marks lambda bodies and writes an empty field for undefined coupling") {
            val exportResult = exporter.exportWithExcel(methodResult(), File(tempDir, "out").absolutePath)

            val lambda = csvReader().readAllWithHeader(File(exportResult.methodsPath))
                .single { it["Method"] == "lambda\$run\$0" }
            lambda["Is Lambda"] shouldBe "true"
            lambda["Kind"] shouldBe "OTHER"
            lambda["Instability"] shouldBe ""
            lambda["Is Static"] shouldBe "true"
            lambda["Enclosing Method"] shouldBe "run(I)V"
            lambda["First Line"] shouldBe "" // no debug info
            lambda["Declaring Class"] shouldBe "com.example.Service" // not parsed: its own class
        }

        test("metrics-legend.csv describes every column of methods.csv") {
            val outputDir = File(tempDir, "out")
            val exportResult = exporter.exportWithExcel(methodResult(), outputDir.absolutePath)

            val legend = csvReader().readAll(File(outputDir, "metrics-legend.csv"))
            val documented = legend.drop(1).filter { it[2].isNotBlank() }.map { it[0] to it[1] }.toSet()
            csvReader().readAll(File(exportResult.methodsPath))[0].forEach { column ->
                ("methods.csv" to column in documented) shouldBe true
            }
        }

        test("Excel workbook has a Methods sheet with numeric metric cells") {
            val exportResult = exporter.exportWithExcel(methodResult(), File(tempDir, "out").absolutePath)

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Methods")
                    sheet shouldNotBe null
                    val headerRow = sheet.getRow(0)
                    val header = (0 until headerRow.lastCellNum.toInt()).map { headerRow.getCell(it).stringCellValue }
                    header shouldBe expectedHeader
                    sheet.lastRowNum shouldBe 2
                    val run = sheet.getRow(1)
                    run.getCell(2).stringCellValue shouldBe "run"
                    run.getCell(6).stringCellValue shouldBe "DELEGATE"
                    run.getCell(7).numericCellValue shouldBe 12.0
                    run.getCell(11).numericCellValue shouldBe 3.0
                    sheet.getRow(2).getCell(17).shown() shouldBe ""
                    run.getCell(header.indexOf("ATFD")).numericCellValue shouldBe 2.0
                    run.getCell(header.indexOf("Has Body")).booleanCellValue shouldBe true
                    run.getCell(header.indexOf("First Line")).numericCellValue shouldBe 17.0
                    sheet.getRow(2).getCell(header.indexOf("Enclosing Method")).stringCellValue shouldBe "run(I)V"
                    sheet.paneInformation shouldNotBe null
                }
            }
        }

        test("the Methods sheet comes right after the Classes sheet") {
            val exportResult = exporter.exportWithExcel(methodResult(), File(tempDir, "out").absolutePath)

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    (0 until workbook.numberOfSheets).map { workbook.getSheetName(it) } shouldBe listOf(
                        "Summary", "Health", "Packages", "Classes", "Methods", "Package Cycles", "Class Cycles",
                        "Violations", "Package Dependencies", "Class Dependencies", "Cycle Components", "Cycle Members",
                        "Cycle Back Edges", "External Dependencies", "Nodes", "Synthetic Methods", "Overview",
                        "Legend"
                    )
                }
            }
        }

        test("Methods sheet columns fit their content, capped at 60 characters") {
            val longDescriptor = "(" + "Lcom/example/VeryLongParameterTypeName;".repeat(4) + ")V"
            val method = aMethod("go", longDescriptor)
            val cls = aClass("com.example.Service", listOf(method), emptySet(), emptySet())
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.example", listOf(cls))),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val exportResult = exporter.exportWithExcel(result, File(tempDir, "out").absolutePath)

            FileInputStream(exportResult.excelPath).use { fis ->
                XSSFWorkbook(fis).use { workbook ->
                    val sheet = workbook.getSheet("Methods")
                    val charWidth = 256
                    sheet.getColumnWidth(expectedHeader.indexOf("Descriptor")) shouldBe 60 * charWidth
                    sheet.getColumnWidth(expectedHeader.indexOf("Class")) shouldBeGreaterThan
                        "com.example.Service".length * charWidth
                    sheet.getColumnWidth(expectedHeader.indexOf("Cyclomatic Complexity")) shouldBeGreaterThan
                        "Cyclomatic Complexity".length * charWidth
                }
            }
        }
    }
})
