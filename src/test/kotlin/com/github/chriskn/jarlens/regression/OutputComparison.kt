package com.github.chriskn.jarlens.regression

import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

private const val CONTEXT_WIDTH = 70

/**
 * The comparison rules of `18-REGRESSION.md` section 1, with the masks of `tools/compare_reports.py`: every file byte
 * for byte, apart from the run-dependent timestamps.
 * - `.json`: the `timestamp` and `analysisDate` values;
 * - `.csv`: the ISO analysis date;
 * - `.html`: the `Generated:` timestamp;
 * - `.xlsx`: part by part; `dcterms:created` and `modified` in `docProps/core.xml`, the Analysis Date in
 *   `xl/sharedStrings.xml` and in the worksheets;
 * - everything else, including the `.json.gz` files of `--server`, byte for byte.
 *
 * Masks use the replacements of `compare_reports.py`, so masking a masked file changes nothing.
 */
object OutputComparison {

    private val TIMESTAMP = Regex(""""timestamp"\s*:\s*"[^"]*"""")
    private val ANALYSIS_DATE = Regex(""""analysisDate"\s*:\s*"[^"]*"""")
    private val GENERATED = Regex("""Generated:\s*\d{4}-\d{2}-\d{2}T[\d:.]+""")
    private val DCTERMS = Regex("""(<dcterms:(?:created|modified)[^>]*>)[^<]*(</dcterms:(?:created|modified)>)""")
    private val XLSX_ANALYSIS_DATE = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")
    private val ISO_ANALYSIS_DATE = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}[\d.]*""")

    /** Every difference between two case trees, the file set and each file's content; empty when they are equal. */
    fun compareTrees(expected: File, actual: File): List<String> {
        val expectedFiles = relativeFiles(expected)
        val actualFiles = relativeFiles(actual)
        val missing = (expectedFiles - actualFiles).map { path -> "$path: missing in the run" }
        val extra = (actualFiles - expectedFiles).map { path -> "$path: not in the golden files" }
        val changed = expectedFiles.intersect(actualFiles).mapNotNull { path ->
            compareFile(path, File(expected, path), File(actual, path))?.let { difference -> "$path: $difference" }
        }
        return missing + extra + changed
    }

    /** The difference of one file under the rules of its format, or null when there is none. */
    fun compareFile(relativePath: String, expected: File, actual: File): String? {
        val expectedBytes = expected.readBytes()
        val actualBytes = actual.readBytes()
        return when {
            expectedBytes.contentEquals(actualBytes) -> null
            relativePath.endsWith(".xlsx") -> compareXlsx(expected, actual)
            relativePath.endsWith(".gz") ->
                "gzip bytes differ; decompressed: " +
                    (describe(gunzip(expectedBytes), gunzip(actualBytes)) ?: "equal")
            else -> describe(masked(relativePath, expectedBytes), masked(relativePath, actualBytes))
        }
    }

    /** [bytes] with the run-dependent values of [relativePath]'s format masked. */
    fun masked(relativePath: String, bytes: ByteArray): ByteArray = when {
        relativePath.endsWith(".json") -> bytes.replace(TIMESTAMP, "\"timestamp\": \"<MASKED>\"")
            .replace(ANALYSIS_DATE, "\"analysisDate\": \"<MASKED>\"")
        relativePath.endsWith(".html") -> bytes.replace(GENERATED, "Generated: <MASKED>")
        relativePath.endsWith(".csv") -> bytes.replace(ISO_ANALYSIS_DATE, "<MASKED>")
        else -> bytes
    }

    /** The files below [dir] as `/`-separated relative paths; empty when [dir] does not exist. */
    fun relativeFiles(dir: File): Set<String> =
        dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).invariantSeparatorsPath }.toSortedSet()

    private fun maskedPart(part: String, bytes: ByteArray): ByteArray = when (part) {
        "docProps/core.xml" -> bytes.replace(DCTERMS, "$1<MASKED>$2")
        "xl/sharedStrings.xml" -> bytes.replace(XLSX_ANALYSIS_DATE, "<MASKED>")
        else -> if (part.startsWith("xl/worksheets/")) bytes.replace(ISO_ANALYSIS_DATE, "<MASKED>") else bytes
    }

    private fun compareXlsx(expected: File, actual: File): String? {
        val expectedParts = readParts(expected)
        val actualParts = readParts(actual)
        if (expectedParts.keys != actualParts.keys) {
            return "part list differs: only in the golden file ${expectedParts.keys - actualParts.keys}, " +
                "only in the run ${actualParts.keys - expectedParts.keys}"
        }
        val changedParts = expectedParts.keys.sorted().mapNotNull { part ->
            describe(maskedPart(part, expectedParts.getValue(part)), maskedPart(part, actualParts.getValue(part)))
                ?.let { difference -> "part $part: $difference" }
        }
        return changedParts.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    private fun readParts(file: File): Map<String, ByteArray> = ZipFile(file).use { zip ->
        zip.entries().asSequence().associate { entry -> entry.name to zip.getInputStream(entry).readBytes() }
    }

    private fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }

    /** The first differing line of two texts, cut around its first differing character; null when equal. */
    private fun describe(expected: ByteArray, actual: ByteArray): String? {
        if (expected.contentEquals(actual)) return null
        val expectedLines = String(expected, Charsets.UTF_8).split('\n')
        val actualLines = String(actual, Charsets.UTF_8).split('\n')
        val line = expectedLines.indices.firstOrNull { it >= actualLines.size || expectedLines[it] != actualLines[it] }
            ?: expectedLines.size
        val expectedLine = expectedLines.getOrElse(line) { "<end of file>" }
        val actualLine = actualLines.getOrElse(line) { "<end of file>" }
        val column = expectedLine.zip(actualLine).indexOfFirst { (a, b) -> a != b }
            .let { if (it < 0) minOf(expectedLine.length, actualLine.length) else it }
        return "line ${line + 1} differs (golden ${expectedLines.size} lines, run ${actualLines.size} lines)\n" +
            "  golden: ${cut(expectedLine, column)}\n" +
            "  run:    ${cut(actualLine, column)}"
    }

    private fun cut(text: String, column: Int): String {
        val from = maxOf(0, column - CONTEXT_WIDTH)
        val to = minOf(text.length, column + CONTEXT_WIDTH)
        return (if (from > 0) "..." else "") + text.substring(from, to).replace("\r", "\\r") +
            (if (to < text.length) "..." else "")
    }

    /**
     * Applies [regex] to the bytes read as ISO-8859-1, which maps every byte to one character and back, so all bytes
     * outside the matches stay as they were.
     */
    private fun ByteArray.replace(regex: Regex, replacement: String): ByteArray =
        String(this, Charsets.ISO_8859_1).replace(regex, replacement).toByteArray(Charsets.ISO_8859_1)
}
