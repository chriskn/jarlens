package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.testdata.aClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

class LabelWidthTest : FunSpec({

    test("a longer name needs more room, and wide letters more than narrow ones") {
        LabelWidth.of("StatisticsImplementor") shouldBeGreaterThan LabelWidth.of("Statistics")
        LabelWidth.of("WWWW") shouldBeGreaterThan LabelWidth.of("iiii")
    }

    test("a name has the room of its characters and the padding at both ends") {
        // m is 11.2 px wide at 13 px, drawn at 14.3 px: 11.2 * 1.1 * 1.05 rounded up is 13, plus 20 px each side
        LabelWidth.of("m") shouldBe 13.0 + 2 * LabelWidth.PADDING
    }

    test("a character without a measured width has a default width") {
        LabelWidth.of("é") shouldBeGreaterThan 2 * LabelWidth.PADDING
    }

    test("a short name has at least the room of its stereotype, also a plain class") {
        LabelWidth.ofClass(aClass("a.Id", kind = ClassKind.INTERFACE)) shouldBe LabelWidth.of("<<interface>>")
        LabelWidth.ofClass(aClass("a.Id")) shouldBe LabelWidth.of("<<class>>")
    }

    test("every kind has a stereotype, and no two kinds share one") {
        ClassKind.entries.map { LabelWidth.stereotype(it) }.toSet().size shouldBe ClassKind.entries.size
    }
})
