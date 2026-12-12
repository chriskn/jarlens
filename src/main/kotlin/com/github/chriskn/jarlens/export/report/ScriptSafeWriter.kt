package com.github.chriskn.jarlens.export.report

import java.io.Writer

/**
 * Passes JSON text on so that it can sit in a script: the less-than sign becomes the JSON escape u003c (so a closing
 * script tag and an HTML comment cannot occur) and the line separators U+2028 and U+2029 become escapes as well. In
 * JSON these characters are only ever inside strings, where the escape means the same character.
 */
internal class ScriptSafeWriter(private val target: Writer) : Writer() {
    override fun write(cbuf: CharArray, off: Int, len: Int) {
        val end = off + len
        var runStart = off
        for (i in off until end) {
            val escape = escapeOf(cbuf[i]) ?: continue
            target.write(cbuf, runStart, i - runStart)
            target.write(escape)
            runStart = i + 1
        }
        target.write(cbuf, runStart, end - runStart)
    }

    private fun escapeOf(c: Char): String? = when (c) {
        '<' -> ESCAPE_LESS_THAN
        LINE_SEPARATOR -> ESCAPE_LINE_SEPARATOR
        PARAGRAPH_SEPARATOR -> ESCAPE_PARAGRAPH_SEPARATOR
        else -> null
    }

    override fun flush() = target.flush()

    override fun close() = target.close()

    private companion object {
        val LINE_SEPARATOR = Char(0x2028)
        val PARAGRAPH_SEPARATOR = Char(0x2029)
        val BACKSLASH = Char(0x5C)
        val ESCAPE_LESS_THAN = "${BACKSLASH}u003c"
        val ESCAPE_LINE_SEPARATOR = "${BACKSLASH}u2028"
        val ESCAPE_PARAGRAPH_SEPARATOR = "${BACKSLASH}u2029"
    }
}
