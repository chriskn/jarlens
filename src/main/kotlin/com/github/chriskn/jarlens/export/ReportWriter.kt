package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.analysis.AnalysisResult
import java.io.File

/**
 * Writes one report format of an analysis. A writer only reads the result; it neither computes nor judges.
 */
interface ReportWriter {
    /**
     * The folder of the output directory this writer writes into (named like its format), or null when it writes
     * its single file straight into the output directory.
     */
    val folder: String?

    /**
     * Writes the report into [outputDir] (which exists): the output directory itself, or its [folder].
     * @return the names of the files written, relative to [outputDir], as the CLI lists them
     */
    fun write(result: AnalysisResult.Success, outputDir: File): List<String>
}
