package com.github.chriskn.jarlens.export.report

import java.io.Writer

/**
 * Passes JSON text on so that it can sit in a script: the less-than sign becomes the JSON escape u003c (so a closing
 * script tag and an HTML comment cannot occur) and the line separators U+2028 and U+2029 become escapes as well. In
 * JSON these characters are only ever inside strings, where the escape means the same character.
 */
internal class ScriptSafeWriter(private val target: Writer) : Writer() {
    override fun write(cbuf: CharArray, off: Int, len: Int) {
        for (i in off until off + len) {
            when (val c = cbuf[i]) {
                '<' -> target.write(ESCAPE_LESS_THAN)
                LINE_SEPARATOR -> target.write(ESCAPE_LINE_SEPARATOR)
                PARAGRAPH_SEPARATOR -> target.write(ESCAPE_PARAGRAPH_SEPARATOR)
                else -> target.write(c.code)
            }
        }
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
