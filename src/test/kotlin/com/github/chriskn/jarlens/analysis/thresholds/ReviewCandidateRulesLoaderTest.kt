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

        test("a dominant method: max method CC of 20, and a top method of CC 15 with 16 locals") {
            rules.maxMethodCc!!.test(20.0) shouldBe true
            rules.maxMethodCc.test(19.0) shouldBe false
            rules.topMethodCc!!.test(15.0) shouldBe true
            rules.topMethodCc.test(14.0) shouldBe false
            rules.topMethodMaxLocals!!.test(16.0) shouldBe true
            rules.topMethodMaxLocals.test(15.0) shouldBe false
        }

        test("a broad class: WMC of 100 with 40 methods") {
            rules.wmc!!.test(100.0) shouldBe true
            rules.wmc.test(99.0) shouldBe false
            rules.methodCount!!.test(40.0) shouldBe true
            rules.methodCount.test(39.0) shouldBe false
        }

        test("every rule is echoed with its id and its text") {
            val entries = rules.entries { it.limit.toString() }.toMap()

            entries["reviewCandidates.maxMethodCc"] shouldBe "20.0"
            entries["reviewCandidates.topMethodMaxLocals"] shouldBe "16.0"
        }
    }

    context("a file") {
        test("changes the parts it names; the rest of the defaults stay") {
            val file = ThresholdLoader.parse(
                "reviewCandidates:\n  maxMethodCc: \">= 30\"\n  wmc: \">= 150\"\n",
                "t.yaml"
            )

            val rules = ThresholdLoader.defaults().overriddenBy(file).reviewCandidates

            rules.maxMethodCc!!.test(29.0) shouldBe false
            rules.maxMethodCc.test(30.0) shouldBe true
            rules.wmc!!.test(149.0) shouldBe false
            rules.methodCount!!.test(40.0) shouldBe true
        }

        test("can name metrics, suppression and review candidates together") {
            val file = ThresholdLoader.parse(
                "lcom4:\n  acceptable: \"<= 4\"\n" +
                    "suppression:\n  highComplexityMethod:\n    generatedMethods: false\n" +
                    "reviewCandidates:\n  methodCount: \">= 30\"\n",
                "t.yaml"
            )

            file.evaluate("lcom4", 5.0).acceptable shouldBe false
            file.suppression.generatedMethods shouldBe false
            file.reviewCandidates.methodCount!!.test(30.0) shouldBe true
        }

        test("a file without the section leaves the rules alone") {
            val without = ThresholdLoader.parse("lcom4:\n  acceptable: \"<= 4\"\n", "t.yaml")

            without.reviewCandidates shouldBe ReviewCandidateRules()
            ThresholdLoader.defaults().overriddenBy(without).reviewCandidates shouldBe
                ThresholdLoader.defaults().reviewCandidates
        }
    }

    context("the old names of the top method parts") {
        val old = "reviewCandidates:\n  hotspotMethodCc: \">= 30\"\n  hotspotMaxLocals: \">= 20\"\n"

        test("are read as the new parts, with a warning for each") {
            val warnings = mutableListOf<String>()

            val rules = ThresholdLoader.parse(old, "t.yaml", warnings::add).reviewCandidates

            rules.topMethodCc!!.test(30.0) shouldBe true
            rules.topMethodCc.test(29.0) shouldBe false
            rules.topMethodMaxLocals!!.test(20.0) shouldBe true
            warnings shouldBe listOf(
                "t.yaml: reviewCandidates.hotspotMethodCc is now reviewCandidates.topMethodCc; " +
                    "the old name will be removed in a later release",
                "t.yaml: reviewCandidates.hotspotMaxLocals is now reviewCandidates.topMethodMaxLocals; " +
                    "the old name will be removed in a later release"
            )
        }

        test("the new names give no warning") {
            val warnings = mutableListOf<String>()

            ThresholdLoader.parse("reviewCandidates:\n  topMethodCc: \">= 30\"\n", "t.yaml", warnings::add)

            warnings shouldBe emptyList()
        }

        test("the old and the new name of one part in a file stop the run") {
            val message = refused("reviewCandidates:\n  hotspotMethodCc: \">= 30\"\n  topMethodCc: \">= 20\"\n")

            message shouldContain "t.yaml"
            message shouldContain "hotspotMethodCc"
            message shouldContain "topMethodCc"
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

        test("rows is gone: --top sets the length of the list, so the part is an unknown part") {
            val message = refused("reviewCandidates:\n  rows: 30\n")

            message shouldContain "part 'rows'"
            message shouldContain "unknown part"
        }

        test("a section that is not a map") {
            refused("reviewCandidates: [20]\n") shouldContain "expected a map"
        }
    }
})
