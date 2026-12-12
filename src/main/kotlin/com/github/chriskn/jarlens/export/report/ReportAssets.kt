package com.github.chriskn.jarlens.export.report

import java.io.File
import java.io.IOException

/**
 * The pages and assets of the report frontend (`report-ui/` in the jar, built by Gradle): copied into the `report`
 * folder next to its data. The build lists its files in `files.txt`, because a folder inside a jar cannot be listed.
 */
internal object ReportAssets {
    private const val ROOT = "/report-ui/"
    private const val INDEX = "files.txt"

    /** Copies every file of the frontend below [reportDir] and returns how many it copied. */
    fun copyTo(reportDir: File): Int {
        val files = resource(INDEX).bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
        files.forEach { path ->
            val target = File(reportDir, path)
            ScriptFile.createDirectory(target.parentFile)
            resource(path).use { input -> target.outputStream().use { input.copyTo(it) } }
        }
        return files.size
    }

    private fun resource(path: String) = ReportAssets::class.java.getResourceAsStream(ROOT + path)
        ?: throw IOException("The report frontend is missing from the jar: $ROOT$path")
}
