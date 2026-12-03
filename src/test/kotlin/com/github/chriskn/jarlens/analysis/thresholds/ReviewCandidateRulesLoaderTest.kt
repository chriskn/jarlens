package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.model.thresholds.ReviewCandidateRules
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The `reviewCandidates:` section of the thresholds: its defaults, the parts a file can change, and the errors. */
class ReviewCandidateRulesLoaderTest : FunSpec({

    fun refused(yaml: String): String =
        shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(yaml, "t.yaml") }.message.orEmpty()

    context("the bundled defaults") {
        val rules = ThresholdLoader.defaults().reviewCandidates

        test("a dominant method: max method CC of 20, and a hotspot top method of CC 15 with 16 locals") {
            rules.maxMethodCc!!.test(20.0) shouldBe true
            rules.maxMethodCc.test(19.0) shouldBe false
            rules.hotspotMethodCc!!.test(15.0) shouldBe true
            rules.hotspotMethodCc.test(14.0) shouldBe false
            rules.hotspotMaxLocals!!.test(16.0) shouldBe true
            rules.hotspotMaxLocals.test(15.0) shouldBe false
        }

        test("a broad class: WMC of 100 with 40 methods") {
            rules.wmc!!.test(100.0) shouldBe true
            rules.wmc.test(99.0) shouldBe false
            rules.methodCount!!.test(40.0) shouldBe true
            rules.methodCount.test(39.0) shouldBe false
        }

        test("the list has 25 rows") {
            rules.rows shouldBe 25
        }

        test("every rule is echoed with its id and its text") {
            val entries = rules.entries { it.limit.toString() }.toMap()

            entries["reviewCandidates.maxMethodCc"] shouldBe "20.0"
            entries["reviewCandidates.hotspotMaxLocals"] shouldBe "16.0"
            entries["reviewCandidates.rows"] shouldBe "25"
        }
    }

    context("a file") {
        test("changes the parts it names; the rest of the defaults stay") {
            val file = ThresholdLoader.parse(
                "reviewCandidates:\n  maxMethodCc: \">= 30\"\n  rows: 40\n",
                "t.yaml"
            )

            val rules = ThresholdLoader.defaults().overriddenBy(file).reviewCandidates

            rules.maxMethodCc!!.test(29.0) shouldBe false
            rules.maxMethodCc.test(30.0) shouldBe true
            rules.rows shouldBe 40
            rules.wmc!!.test(100.0) shouldBe true
        }

        test("can name metrics, suppression and review candidates together") {
            val file = ThresholdLoader.parse(
                "lcom4:\n  acceptable: \"<= 4\"\n" +
                    "suppression:\n  highComplexityMethod:\n    generatedMethods: false\n" +
                    "reviewCandidates:\n  rows: 30\n",
                "t.yaml"
            )

            file.evaluate("lcom4", 5.0).acceptable shouldBe false
            file.suppression.generatedMethods shouldBe false
            file.reviewCandidates.rows shouldBe 30
        }

        test("a file without the section leaves the rules alone") {
            val without = ThresholdLoader.parse("lcom4:\n  acceptable: \"<= 4\"\n", "t.yaml")

            without.reviewCandidates shouldBe ReviewCandidateRules()
            ThresholdLoader.defaults().overriddenBy(without).reviewCandidates shouldBe
                ThresholdLoader.defaults().reviewCandidates
        }
    }

    context("errors name the file and the part") {
        test("an unknown part lists the known ones") {
            val message = refused("reviewCandidates:\n  colour: 3\n")

            message shouldContain "t.yaml"
            message shouldContain "reviewCandidates"
            message shouldContain "colour"
            message shouldContain "maxMethodCc"
        }

        test("a malformed condition") {
            val message = refused("reviewCandidates:\n  wmc: \"about 100\"\n")

            message shouldContain "reviewCandidates"
            message shouldContain "wmc"
            message shouldContain "about 100"
        }

        test("rows must be a whole number from 1 to 100") {
            refused("reviewCandidates:\n  rows: many\n") shouldContain "part 'rows'"
            refused("reviewCandidates:\n  rows: 0\n") shouldContain "part 'rows'"
            refused("reviewCandidates:\n  rows: 101\n") shouldContain "part 'rows'"
            refused("reviewCandidates:\n  rows: [1]\n") shouldContain "part 'rows'"
        }

        test("a section that is not a map") {
            refused("reviewCandidates: [20]\n") shouldContain "expected a map"
        }
    }
})
