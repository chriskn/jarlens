package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import java.io.File

/** The CSV and TXT files plus the Excel workbook, as the CLI writes them for the human audience. */
fun CsvExporter.exportWithExcel(
    result: AnalysisResult.Success,
    outputDir: String
): CsvExporter.CsvExportResult {
    val exported = export(result, outputDir)
    XlsxReportWriter().write(result, File(outputDir))
    return exported
}

/** Path of `metrics.xlsx` next to the CSV files of this export. */
val CsvExporter.CsvExportResult.excelPath: String
    get() = File(File(packagesPath).parentFile, XlsxReportWriter.FILE).absolutePath

/**
 * Helper function to create a sample analysis result for testing.
 */
fun createSampleAnalysisResult(): AnalysisResult.Success {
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
