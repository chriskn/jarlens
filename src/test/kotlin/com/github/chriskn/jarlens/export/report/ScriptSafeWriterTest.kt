package com.github.chriskn.jarlens.export.report

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.StringWriter

private const val LINE_SEPARATOR = 0x2028
private const val PARAGRAPH_SEPARATOR = 0x2029

/** The text that reaches a script: the less-than sign and the line separators are escapes, all else stays. */
class ScriptSafeWriterTest : FunSpec({

    fun safe(text: String): String {
        val out = StringWriter()
        ScriptSafeWriter(out).apply {
            write(text)
            flush()
        }
        return out.toString()
    }

    val backslash = Char(0x5C)
    val lineSeparator = Char(LINE_SEPARATOR)
    val paragraphSeparator = Char(PARAGRAPH_SEPARATOR)

    test("a text without a special character is passed on as it is") {
        safe("") shouldBe ""
        safe("{\"a\": [1, 2]}") shouldBe "{\"a\": [1, 2]}"
    }

    test("the less-than sign and the line separators are escapes, at the start, inside and at the end") {
        safe("<a<b<") shouldBe "${backslash}u003ca${backslash}u003cb${backslash}u003c"
        safe("x${lineSeparator}y${paragraphSeparator}z") shouldBe "x${backslash}u2028y${backslash}u2029z"
        safe("<<") shouldBe "${backslash}u003c${backslash}u003c"
    }

    test("only the given part of a buffer is written") {
        val out = StringWriter()
        val chars = "ab<cd<ef".toCharArray()

        ScriptSafeWriter(out).apply {
            write(chars, 1, 5)
            flush()
        }

        out.toString() shouldBe "b${backslash}u003ccd${backslash}u003c"
    }
})
