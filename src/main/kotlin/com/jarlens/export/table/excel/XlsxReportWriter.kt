package com.jarlens.export.table.excel

import com.jarlens.analysis.AnalysisResult
import com.jarlens.export.ReportWriter
import java.io.File

/** The Excel workbook `metrics.xlsx`: every table of the analysis in its own sheet. */
class XlsxReportWriter : ReportWriter {
    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        ExcelExporter().export(result, result.summary, result.health, File(outputDir, FILE).absolutePath)
        return listOf(FILE)
    }

    companion object {
        const val FILE = "metrics.xlsx"
    }
}
