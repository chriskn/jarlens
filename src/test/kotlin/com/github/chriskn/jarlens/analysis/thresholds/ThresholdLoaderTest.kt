package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.model.thresholds.ThresholdColor
import com.github.chriskn.jarlens.model.thresholds.ThresholdSeverity
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import kotlin.io.path.createTempDirectory

class ThresholdLoaderTest : FunSpec({

    fun refused(yaml: String): String =
        shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(yaml, "t.yaml") }.message.orEmpty()

    test("the bundled defaults load and name the metrics the reports judge") {
        val defaults = ThresholdLoader.defaults()

        defaults.ids shouldContainAll listOf(
            "cyclomaticComplexity", "lcom4", "couplingBetweenObjects", "jarLayerQuality"
        )
    }

    test("a config gives the judgment of a value") {
        val config = ThresholdLoader.parse(
            """
            weightedMethodsPerClass:
              colors: ["> 50: HIGH", "else: LOW"]
              acceptable: "<= 50"
              severity: ["else: HIGH"]
            """.trimIndent(),
            "t.yaml"
        )

        config.evaluate("weightedMethodsPerClass", 60.0).let {
            it.color shouldBe ThresholdColor.HIGH
            it.acceptable shouldBe false
            it.severity shouldBe ThresholdSeverity.HIGH
        }
        config.evaluate("lcom4", 9.0).acceptable shouldBe true
    }

    test("a file is read from its path") {
        val dir = createTempDirectory("thresholds").toFile()
        val file = File(dir, "t.yaml").apply { writeText("lcom4:\n  acceptable: \"<= 4\"\n") }

        ThresholdLoader.load(file.path).evaluate("lcom4", 5.0).acceptable shouldBe false
    }

    context("errors stop the run with a message that names the file") {
        test("a missing file") {
            shouldThrow<ThresholdConfigException> { ThresholdLoader.load("no/such/file.yaml") }
                .message shouldContain "not found"
        }

        test("broken YAML") {
            refused("lcom4: [unclosed") shouldContain "t.yaml"
        }

        test("an unknown metric id") {
            refused("nonsense:\n  acceptable: \"<= 1\"\n") shouldContain "unknown metric 'nonsense'"
        }

        test("an unknown part") {
            refused("lcom4:\n  limit: \"<= 1\"\n") shouldContain "t.yaml"
        }

        test("a malformed rule, with metric and part") {
            refused("lcom4:\n  colors: [\"> many: HIGH\"]\n") shouldContain "metric 'lcom4', part 'colors'"
        }

        test("an unknown color and an unknown severity") {
            refused("lcom4:\n  colors: [\"else: RED\"]\n") shouldContain "NONE, LOW, MEDIUM, HIGH"
            refused("lcom4:\n  severity: [\"else: BAD\"]\n") shouldContain "CRITICAL"
        }
    }

    test("the limits of a config are what the reports write out") {
        val defaults = ThresholdLoader.defaults()

        defaults.colorLimit("cyclomaticComplexity", 0) shouldBe 15.0
        defaults.colorLimit("cyclomaticComplexity", 1) shouldBe 10.0
        defaults.acceptableLimit("weightedMethodsPerClass") shouldBe 100.0
        shouldThrow<IllegalStateException> { defaults.colorLimit("cyclomaticComplexity", 9) }
        shouldThrow<IllegalStateException> { defaults.acceptableLimit("jarLayerQuality") }
        shouldThrow<IllegalStateException> { defaults.colorLimit("nonsense", 0) }
        shouldThrow<IllegalStateException> { defaults.colorLimit("accessorRatio", 0) }
        shouldThrow<IllegalStateException> { defaults.acceptableLimit("nonsense") }
    }

    context("overrides are merged per metric and per part") {
        val base = ThresholdLoader.parse(
            """
            lcom4:
              colors: ["> 3: HIGH", "else: LOW"]
              acceptable: "<= 2"
            cyclomaticComplexity:
              acceptable: "<= 10"
            """.trimIndent(),
            "base.yaml"
        )

        test("a part the override gives replaces the part as a whole, the others stay") {
            val merged = base.overriddenBy(ThresholdLoader.parse(OVERRIDE_LCOM4_5, "o.yaml"))

            merged.evaluate("lcom4", 4.0).acceptable shouldBe true
            merged.evaluate("lcom4", 4.0).color shouldBe ThresholdColor.HIGH
            merged.evaluate("cyclomaticComplexity", 11.0).acceptable shouldBe false
        }

        test("a metric the base does not know is taken as it is, and unnamed metrics stay") {
            val merged = base.overriddenBy(ThresholdLoader.parse(OVERRIDE_RFC_7, "o.yaml"))

            merged.evaluate("responseForClass", 8.0).acceptable shouldBe false
            merged.evaluate("lcom4", 3.0).acceptable shouldBe false
        }

        test("withOverrides applies a file to the bundled defaults") {
            val dir = createTempDirectory("overrides").toFile()
            val file = File(dir, "o.yaml").apply { writeText(OVERRIDE_LCOM4_9) }

            val merged = ThresholdLoader.withOverrides(file.path)

            merged.evaluate("lcom4", 9.0).acceptable shouldBe true
            merged.evaluate("weightedMethodsPerClass", 101.0).acceptable shouldBe false
        }
    }
})

private val OVERRIDE_LCOM4_5 = """
    lcom4:
      acceptable: "<= 5"
""".trimIndent() + "\n"
private val OVERRIDE_RFC_7 = """
    responseForClass:
      acceptable: "<= 7"
""".trimIndent() + "\n"
private val OVERRIDE_LCOM4_9 = """
    lcom4:
      acceptable: "<= 9"
""".trimIndent() + "\n"
