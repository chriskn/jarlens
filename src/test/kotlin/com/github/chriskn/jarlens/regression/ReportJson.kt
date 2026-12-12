package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.report.ReportDataWriter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files

/** The JSON reports of a result, written as the CLI writes them, for tests that check values in them. */
object ReportJson {
    /** Writes the JSON reports of [result] into a new temporary directory. */
    fun write(result: AnalysisResult.Success): File =
        Files.createTempDirectory("report-json").toFile().apply {
            deleteOnExit()
            JsonReportWriter().write(result, this)
        }

    /** The text of `<name>.json`. */
    fun text(result: AnalysisResult.Success, name: String): String = File(write(result), "$name.json").readText()

    /** The text of the data script `report/data/<name>.js` that the folder report reads. */
    fun reportScript(result: AnalysisResult.Success, name: String): String {
        val dir = Files.createTempDirectory("report-script").toFile().apply { deleteOnExit() }
        ReportDataWriter().write(result, dir)
        return File(dir, "report/data/$name.js").readText()
    }

    /** The objects of the entity file `packages`, `classes` or `methods`. */
    fun table(result: AnalysisResult.Success, name: String): List<JsonObject> =
        Json.parseToJsonElement(text(result, name)).jsonObject.getValue(name).jsonArray.map { it.jsonObject }

    /** The summary as an object. */
    fun summary(result: AnalysisResult.Success): JsonObject =
        Json.parseToJsonElement(text(result, "summary")).jsonObject
}
