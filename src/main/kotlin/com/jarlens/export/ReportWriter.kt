package com.jarlens.export

import com.jarlens.analysis.AnalysisResult
import java.io.File

/**
 * Writes one report format of an analysis. A writer only reads the result; it neither computes nor judges.
 */
interface ReportWriter {
    /**
     * Writes the report into [outputDir] (which exists).
     * @return the names of the files written, as the CLI lists them
     */
    fun write(result: AnalysisResult.Success, outputDir: File): List<String>
}
