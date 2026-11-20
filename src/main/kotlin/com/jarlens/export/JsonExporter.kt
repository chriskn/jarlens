package com.jarlens.export

import com.jarlens.model.AnalysisResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Exports analysis results to JSON format.
 * Handles NaN values in floating-point metrics (instability, coupling factor).
 */
class JsonExporter : ReportWriter {
    private val json = Json {
        prettyPrint = true
        allowSpecialFloatingPointValues = true // CRITICAL: handles NaN
        encodeDefaults = true
    }

    companion object {
        const val FILE = "app-data.json"
    }

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        export(result, outputDir.path)
        return listOf(FILE)
    }

    /**
     * Export analysis result to JSON file in directory.
     * @param result The successful analysis result to export
     * @param outputDir Directory to write JSON file (creates "app-data.json")
     * @return Absolute path to generated file
     */
    fun export(result: AnalysisResult.Success, outputDir: String): String {
        val outputFile = File(outputDir, FILE)
        val parent = outputFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Cannot create output directory: ${parent.absolutePath}")
        }
        val dto = result.toReportDto()
        val jsonString = json.encodeToString(dto)
        outputFile.writeText(jsonString, Charsets.UTF_8)
        return outputFile.absolutePath
    }

    /**
     * Convert analysis result to JSON string without writing to file.
     * Useful for testing and programmatic access.
     * @param result The successful analysis result to export
     * @return JSON string representation
     */
    fun exportToString(result: AnalysisResult.Success): String {
        val dto = result.toReportDto()
        return json.encodeToString(dto)
    }
}
