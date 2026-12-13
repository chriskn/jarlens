package com.github.chriskn.jarlens.export.report

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty

class SettingTextsTest : FunSpec({

    test("a meaning ends without a full stop, like every description of the legend") {
        SettingTexts.TEXTS.filterValues { it.meaning.endsWith(".") }.keys.shouldBeEmpty()
    }

    test("a title names the violation type or the list it belongs to, in the case of the report") {
        SettingTexts.TEXTS.filterValues { it.title.contains("Zone of pain") || it.title.contains("High coupling") }
            .keys.shouldBeEmpty()
    }
})
