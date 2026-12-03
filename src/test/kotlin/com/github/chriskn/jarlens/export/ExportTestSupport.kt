package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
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
