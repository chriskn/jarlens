package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.ReportWriter
import java.io.File

/** The Excel workbook `metrics.xlsx`: every table of the analysis in its own sheet. */
class XlsxReportWriter : ReportWriter {
    override val folder: String? = null

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        ExcelExporter().export(result, result.summary, result.health, File(outputDir, FILE).absolutePath)
        return listOf(FILE)
    }

    companion object {
        const val FILE = "metrics.xlsx"
    }
}
