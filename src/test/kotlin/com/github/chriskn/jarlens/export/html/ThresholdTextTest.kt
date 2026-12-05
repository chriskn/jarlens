package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.thresholds.ThresholdColor
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ThresholdTextTest : FunSpec({

    test("every color has the CSS class of the reports") {
        ThresholdColor.HIGH.cssClass() shouldBe "metric-high"
        ThresholdColor.MEDIUM.cssClass() shouldBe "metric-medium"
        ThresholdColor.LOW.cssClass() shouldBe "metric-low"
        ThresholdColor.NONE.cssClass() shouldBe "metric-na"
    }

    test("the class of a value follows the color rule of its metric") {
        val config = ThresholdLoader.defaults()

        config.cssClass("cyclomaticComplexity", 16.0) shouldBe "metric-high"
        config.cssClass("cyclomaticComplexity", 11.0) shouldBe "metric-medium"
        config.cssClass("cyclomaticComplexity", 7.0) shouldBe "metric-low"
        config.cssClass("cyclomaticComplexity", 2.0) shouldBe "metric-low"
        config.cssClass("cyclomaticComplexity", Double.NaN) shouldBe "metric-na"
        config.cssClass("metricWithoutThreshold", 5.0) shouldBe "metric-na"
    }

    test("a limit is written as the JavaScript literal the report uses") {
        val config = ThresholdLoader.defaults()

        config.js("cyclomaticComplexity", 0) shouldBe "15"
        config.js("instabilityNode", 0) shouldBe "0.3"
        config.js("relationalCohesion", 1, 1) shouldBe "4.0"
        config.js("relationalCohesion", 0, 1) shouldBe "1.5"
    }
})
