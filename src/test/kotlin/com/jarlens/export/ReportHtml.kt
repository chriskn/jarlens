package com.jarlens.export

import com.jarlens.model.AnalysisResult
import java.io.File
import java.nio.file.Files

/**
 * The single-file HTML report as production writes it: [HtmlReportGenerator.generate] streams it into `report.html`
 * (18-02 step 1a). Tests read the report through this, not through [HtmlReportGenerator.generateHtml].
 */
fun HtmlReportGenerator.reportHtml(result: AnalysisResult.Success): String {
    val dir = Files.createTempDirectory("html-report").toFile()
    try {
        return File(generate(result, dir.path)).readText(Charsets.UTF_8)
    } finally {
        dir.deleteRecursively()
    }
}
