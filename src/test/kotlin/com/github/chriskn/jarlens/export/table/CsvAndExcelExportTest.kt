package com.github.chriskn.jarlens.export.table

import com.github.chriskn.jarlens.export.createSampleAnalysisResult
import com.github.chriskn.jarlens.export.excelPath
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.testdata.aClass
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
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

/** The CSV files and the workbook of one export: the files that are written and the columns they share. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class CsvAndExcelExportTest : FunSpec({
    lateinit var tempDir: File
    lateinit var exporter: CsvExporter

    beforeTest {
        tempDir = createTempDirectory("csv-export-test").toFile()
        exporter = CsvExporter()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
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
    }

    context("Excel sheet content") {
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
                    // The existing columns keep their order; new columns are appended after Cycles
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
                    // Cycles keeps its position; new columns are appended after it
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
    }
})
