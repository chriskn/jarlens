package com.github.chriskn.jarlens.testdata

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
import java.io.File
import java.nio.file.Files

/**
 * The single-file HTML report as production writes it: [HtmlReportGenerator.generate] streams it into `report.html`.
 * Tests read the report through this.
 */
fun HtmlReportGenerator.reportHtml(result: AnalysisResult.Success): String {
    val dir = Files.createTempDirectory("html-report").toFile()
    try {
        return File(generate(result, dir.path)).readText(Charsets.UTF_8)
    } finally {
        dir.deleteRecursively()
    }
}
