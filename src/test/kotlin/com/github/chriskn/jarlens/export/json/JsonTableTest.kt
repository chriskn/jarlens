package com.github.chriskn.jarlens.export.json

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.StringWriter

class JsonTableTest : FunSpec({

    fun table(headers: List<String>, rows: List<List<Any>>) =
        StringWriter().also { JsonTable.write(it, "things", headers, rows) }.toString()

    test("one object per line under the camel-case names, numbers and booleans as such, NaN as null") {
        table(
            listOf("Package", "Max CC", "Is Lambda", "Ratio"),
            listOf(listOf("a.b", 3, true, 0.5), listOf("c", 0, false, Double.NaN))
        ) shouldBe """
            |{
            |  "schemaVersion": 1,
            |  "things": [
            |    {"package":"a.b","maxCc":3,"isLambda":true,"ratio":0.5},
            |    {"package":"c","maxCc":0,"isLambda":false,"ratio":null}
            |  ]
            |}
            |
        """.trimMargin()
    }

    test("no rows give an empty array") {
        table(listOf("Package"), emptyList()) shouldBe "{\n  \"schemaVersion\": 1,\n  \"things\": []\n}\n"
    }

    test("two columns with the same JSON name are refused") {
        shouldThrow<IllegalStateException> { table(listOf("Max CC", "Max cc"), emptyList()) }
    }
})
