package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** A limit of a thresholds file may be written with `<` or `<=`; the violation names the number either way. */
class ViolationDetectorLimitFormTest : FunSpec({

    fun godClassLimit(condition: String): Double {
        val thresholds = ThresholdLoader.defaults().overriddenBy(
            ThresholdLoader.parse("weightedMethodsPerClass:\n  acceptable: \"$condition\"\n", "t.yaml")
        )
        val methods = (1..5).map { aMethod("m$it", cyclomaticComplexity = 15) }
        val result = anAnalysisResult(listOf(aPackage("app", listOf(aClass("app.Big", methods)))))

        return ViolationDetector(thresholds).detectAll(result).byPackage.values.flatten()
            .single { it.type == ViolationType.GOD_CLASS }.metric.threshold
    }

    test("a limit written with <= is reported as it is") {
        godClassLimit("<= 30") shouldBe 30.0
    }

    test("a limit written with < is reported as it is") {
        godClassLimit("< 30") shouldBe 30.0
    }
})
