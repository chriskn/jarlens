package com.jarlens.export

import com.jarlens.model.AnalysisResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Exports LLM-optimized analysis reports to JSON.
 */
class LlmJsonExporter : ReportWriter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    companion object {
        const val FILE = "analysis.json"
    }

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        export(result, outputDir.path)
        return listOf(FILE)
    }

    /**
     * Export analysis result as LLM-optimized JSON to directory.
     * @param result The successful analysis result
     * @param outputDir Directory to write JSON file (creates "analysis.json")
     * @return Absolute path to the created file
     */
    fun export(result: AnalysisResult.Success, outputDir: String, jarName: String = result.summary.jarName): String {
        val dir = File(outputDir)
        val report = LlmReportBuilder().build(result, jarName)

        val file = File(dir, FILE)
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Cannot create output directory: ${parent.absolutePath}")
        }
        file.writeText(json.encodeToString(report))

        return file.absolutePath
    }

    /**
     * Export analysis result as LLM-optimized JSON string.
     * @param result The successful analysis result
     * @return JSON string representation
     */
    fun exportToString(result: AnalysisResult.Success, jarName: String = result.summary.jarName): String {
        val report = LlmReportBuilder().build(result, jarName)
        return json.encodeToString(report)
    }
}
