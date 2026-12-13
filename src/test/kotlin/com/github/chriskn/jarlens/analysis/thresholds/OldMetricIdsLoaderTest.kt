package com.github.chriskn.jarlens.analysis.thresholds

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The thresholds that said component or package cohesion before the tangle names: still read, with a warning. */
class OldMetricIdsLoaderTest : FunSpec({

    val old = "packageComponentSize:\n  acceptable: \"<= 1\"\n"

    test("an old id is read as the new one, with a warning") {
        val warnings = mutableListOf<String>()

        val config = ThresholdLoader.parse(old, "t.yaml", warnings::add)

        config.acceptableLimit("packageTangleSize") shouldBe 1.0
        shouldThrow<IllegalStateException> { config.acceptableLimit("packageComponentSize") }
        warnings shouldBe listOf(
            "t.yaml: packageComponentSize is now packageTangleSize. The old name will be removed in a later release"
        )
    }

    test("every old id has a new id of the registry or the judgments") {
        ThresholdLoader.OLD_METRIC_IDS.values.forEach {
            ThresholdLoader.parse("$it:\n  acceptable: \"<= 1\"\n", "t.yaml").acceptableLimit(it) shouldBe 1.0
        }
    }

    test("the new id gives no warning") {
        val warnings = mutableListOf<String>()

        ThresholdLoader.parse("packageTangleSize:\n  acceptable: \"<= 1\"\n", "t.yaml", warnings::add)

        warnings shouldBe emptyList()
    }

    test("the old and the new id in one file stop the run") {
        val text = old + "packageTangleSize:\n  acceptable: \"<= 2\"\n"

        val message = shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(text, "t.yaml") }.message.orEmpty()

        message shouldContain "packageComponentSize"
        message shouldContain "packageTangleSize"
    }
})
