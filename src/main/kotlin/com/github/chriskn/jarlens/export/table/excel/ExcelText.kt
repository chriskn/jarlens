package com.github.chriskn.jarlens.export.table.excel

/** Text for an Excel cell, which holds at most 32,767 characters; the CSV and JSON files keep the whole text. */
internal object ExcelText {
    const val MAX_CELL_LENGTH = 32_767
    const val NOTE = "the whole text is in the CSV and JSON files"

    /**
     * [text] itself if it fits into a cell; otherwise its start, cut after the last `;` that fits (a list stays a
     * list of whole entries), followed by a marker that says the text was cut.
     */
    fun fit(text: String, note: String = NOTE): String {
        if (text.length <= MAX_CELL_LENGTH) return text
        val marker = " ... (cut: $note)"
        val start = text.take(MAX_CELL_LENGTH - marker.length)
        val whole = start.lastIndexOf(';').takeIf { it > 0 }?.let { start.take(it) } ?: start
        return whole + marker
    }
}
