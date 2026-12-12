package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.thresholds.DistributionRules
import com.github.chriskn.jarlens.model.thresholds.ExcludedMethod
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The `distributions:` section of the thresholds: its defaults, the parts a file can change, and the errors. */
class DistributionRulesLoaderTest : FunSpec({

    fun refused(yaml: String): String =
        shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(yaml, "t.yaml") }.message.orEmpty()

    context("the bundled defaults") {
        val rules = ThresholdLoader.defaults().distributions

        test("the logic kinds are Class, Object, FileFacade and Abstract") {
            rules.logicKinds shouldBe
                setOf(ClassKind.CLASS, ClassKind.OBJECT, ClassKind.FILE_FACADE, ClassKind.ABSTRACT)
        }

        test("the method population leaves out lambdas, generated methods, getters, setters and bodiless methods") {
            rules.methodExclude shouldBe setOf(
                ExcludedMethod.LAMBDA,
                ExcludedMethod.GENERATED,
                ExcludedMethod.GETTER,
                ExcludedMethod.SETTER,
                ExcludedMethod.BODILESS
            )
        }

        test("a population of fewer than 30 entities is small, the confidence level is 0.95") {
            rules.minN shouldBe 30
            rules.confidence shouldBe 0.95
        }

        test("every part is echoed with its id and its text") {
            val entries = rules.entries().toMap()

            entries["distributions.logicKinds"] shouldBe "Class;Object;FileFacade;Abstract"
            entries["distributions.methodExclude"] shouldBe "lambda;generated;getter;setter;bodiless"
            entries["distributions.minN"] shouldBe "30"
            entries["distributions.confidence"] shouldBe "0.95"
        }

        test("the names of the excluded methods are the ones the YAML uses") {
            ExcludedMethod.entries.map { it.label } shouldBe
                listOf("lambda", "generated", "bodiless", "constructor", "getter", "setter", "factory", "delegate")
        }
    }

    context("a file") {
        test("changes the parts it names; the rest of the defaults stay") {
            val file = ThresholdLoader.parse(
                "distributions:\n  minN: 50\n  confidence: 0.9\n  methodExclude: [lambda, constructor]\n",
                "t.yaml"
            )

            val rules = ThresholdLoader.defaults().overriddenBy(file).distributions

            rules.minN shouldBe 50
            rules.confidence shouldBe 0.9
            rules.methodExclude shouldBe setOf(ExcludedMethod.LAMBDA, ExcludedMethod.CONSTRUCTOR)
            rules.logicKinds shouldBe ThresholdLoader.defaults().distributions.logicKinds
        }

        test("replaces the list of logic kinds as a whole") {
            val file = ThresholdLoader.parse("distributions:\n  logicKinds: [Class, DataClass]\n", "t.yaml")

            ThresholdLoader.defaults().overriddenBy(file).distributions.logicKinds shouldBe
                setOf(ClassKind.CLASS, ClassKind.DATA_CLASS)
        }

        test("an empty list of excluded methods keeps every method") {
            val file = ThresholdLoader.parse("distributions:\n  methodExclude: []\n", "t.yaml")

            ThresholdLoader.defaults().overriddenBy(file).distributions.methodExclude shouldBe emptySet()
        }

        test("can name metrics, suppression, review candidates and distributions together") {
            val file = ThresholdLoader.parse(
                "lcom4:\n  acceptable: \"<= 4\"\n" +
                    "reviewCandidates:\n  wmc: \">= 150\"\n" +
                    "distributions:\n  minN: 40\n",
                "t.yaml"
            )

            file.evaluate("lcom4", 5.0).acceptable shouldBe false
            file.reviewCandidates.wmc!!.test(150.0) shouldBe true
            file.distributions.minN shouldBe 40
        }

        test("a file without the section leaves the rules alone") {
            val without = ThresholdLoader.parse("lcom4:\n  acceptable: \"<= 4\"\n", "t.yaml")

            without.distributions shouldBe DistributionRules()
            ThresholdLoader.defaults().overriddenBy(without).distributions shouldBe
                ThresholdLoader.defaults().distributions
        }

        test("a custom file echoes only the parts it sets") {
            val file = ThresholdLoader.parse("distributions:\n  minN: 40\n", "t.yaml")

            file.distributions.entries() shouldBe listOf("distributions.minN" to "40")
        }
    }

    context("errors name the file and the part") {
        test("an unknown part lists the known ones") {
            val message = refused("distributions:\n  colour: 3\n")

            message shouldContain "t.yaml"
            message shouldContain "distributions"
            message shouldContain "colour"
            message shouldContain "logicKinds"
            message shouldContain "methodExclude"
        }

        test("an unknown class kind lists the known ones") {
            val message = refused("distributions:\n  logicKinds: [Class, Gadget]\n")

            message shouldContain "part 'logicKinds'"
            message shouldContain "Gadget"
            message shouldContain "FileFacade"
        }

        test("the logic kinds must not be empty") {
            refused("distributions:\n  logicKinds: []\n") shouldContain "part 'logicKinds'"
        }

        test("an unknown method type lists the known ones") {
            val message = refused("distributions:\n  methodExclude: [lambda, closure]\n")

            message shouldContain "part 'methodExclude'"
            message shouldContain "closure"
            message shouldContain "bodiless"
        }

        test("minN must be a whole number of 1 or more") {
            refused("distributions:\n  minN: many\n") shouldContain "part 'minN'"
            refused("distributions:\n  minN: 0\n") shouldContain "part 'minN'"
            refused("distributions:\n  minN: 2.5\n") shouldContain "part 'minN'"
            refused("distributions:\n  minN: [30]\n") shouldContain "part 'minN'"
        }

        test("the confidence level must be a number above 0 and below 1") {
            refused("distributions:\n  confidence: high\n") shouldContain "part 'confidence'"
            refused("distributions:\n  confidence: 0\n") shouldContain "part 'confidence'"
            refused("distributions:\n  confidence: 1\n") shouldContain "part 'confidence'"
            refused("distributions:\n  confidence: 95\n") shouldContain "part 'confidence'"
            refused("distributions:\n  confidence: [0.9]\n") shouldContain "part 'confidence'"
        }

        test("a list part that is not a list") {
            refused("distributions:\n  methodExclude: lambda\n") shouldContain "expected a list"
        }

        test("a section that is not a map") {
            refused("distributions: [30]\n") shouldContain "expected a map"
        }
    }
})
