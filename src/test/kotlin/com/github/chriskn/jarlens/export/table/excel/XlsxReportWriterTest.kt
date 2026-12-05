package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.export.createSampleAnalysisResult
import com.github.chriskn.jarlens.export.excelPath
import com.github.chriskn.jarlens.export.exportWithExcel
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import com.github.chriskn.jarlens.testdata.shown
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively

/** The sheets of the workbook written next to the CSV files. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class XlsxReportWriterTest : FunSpec({
    lateinit var tempDir: File
    lateinit var exporter: CsvExporter

    beforeTest {
        tempDir = createTempDirectory("csv-export-test").toFile()
        exporter = CsvExporter()
    }

    afterTest {
        tempDir.toPath().deleteRecursively()
    }

    // The comments describe the scores that exist, tangle (not abstractness), and violation parts that add up.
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
