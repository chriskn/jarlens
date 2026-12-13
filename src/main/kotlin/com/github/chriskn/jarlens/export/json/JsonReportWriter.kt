package com.github.chriskn.jarlens.export.json

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.ReportWriter
import java.io.File

/**
 * The JSON reports: `summary.json`, `violations.json`, the entity files `packages.json`, `classes.json` and
 * `methods.json`, the dependency files and the cycle files. The content of each is defined in [JsonDocuments].
 */
class JsonReportWriter : ReportWriter {
    override val folder = "json"

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> =
        JsonDocuments.of(result).map { document ->
            val file = "${document.name}.json"
            File(outputDir, file).bufferedWriter(Charsets.UTF_8).use(document.write)
            file
        }
}
