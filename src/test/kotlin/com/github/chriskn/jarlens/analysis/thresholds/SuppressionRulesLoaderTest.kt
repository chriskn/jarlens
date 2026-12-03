package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.thresholds.SuppressionRules
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The `suppression:` section of the thresholds: its defaults, the parts a file can change, and the errors. */
class SuppressionRulesLoaderTest : FunSpec({

    fun refused(yaml: String): String =
        shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(yaml, "t.yaml") }.message.orEmpty()

    context("the bundled defaults") {
        val rules = ThresholdLoader.defaults().suppression

        test("a God class is not reported for a data kind; the rule for a big class with low CBO is off") {
            rules.godClassKinds shouldBe setOf(
                ClassKind.DATA_CLASS, ClassKind.RECORD, ClassKind.ENUM, ClassKind.ANNOTATION, ClassKind.SYNTHETIC,
                ClassKind.COMPANION
            )
            rules.godClassMaxCbo!!.test(0.0) shouldBe false
            rules.godClassMaxCbo.test(15.0) shouldBe false
        }

        test("low cohesion is not reported for the data kinds, nor for an entity with accessors") {
            rules.lowCohesionKinds shouldBe setOf(
                ClassKind.DATA_CLASS, ClassKind.RECORD, ClassKind.ENUM, ClassKind.OBJECT, ClassKind.COMPANION,
                ClassKind.FILE_FACADE, ClassKind.SYNTHETIC
            )
            rules.entityAnnotations shouldBe
                setOf("Entity", "Embeddable", "DynamoDbBean", "JsonProperty", "Serializable")
        }

        test("high coupling is not reported for a synthetic class") {
            rules.highCouplingKinds shouldBe setOf(ClassKind.SYNTHETIC)
        }

        test("a leaf package has no dependents and at least one dependency; a data package has a share of 0.5") {
            rules.leafAfferent!!.test(0.0) shouldBe true
            rules.leafAfferent.test(1.0) shouldBe false
            rules.leafEfferent!!.test(1.0) shouldBe true
            rules.leafEfferent.test(0.0) shouldBe false
            rules.dataPackageShare!!.test(0.5) shouldBe true
            rules.dataPackageShare.test(0.49) shouldBe false
        }

        test("a generated method is not reported for complexity") {
            rules.generatedMethods shouldBe true
        }

        test("every rule is echoed with its id and its text") {
            val entries = rules.entries { it.limit.toString() }
                .toMap()

            entries["suppression.godClass.kinds"] shouldBe "DataClass;Record;Enum;Annotation;Synthetic;Companion"
            entries["suppression.godClass.maxCbo"] shouldBe "-1.0"
            entries["suppression.lowCohesionClass.entityAnnotations"] shouldBe
                "Entity;Embeddable;DynamoDbBean;JsonProperty;Serializable"
            entries["suppression.highComplexityMethod.generatedMethods"] shouldBe "true"
        }
    }

    context("a file") {
        test("changes the parts it names; the rest of the defaults stay") {
            val file = ThresholdLoader.parse(
                """
                suppression:
                  godClass:
                    maxCbo: "<= 20"
                  lowCohesionClass:
                    entityAnnotations: [Entity]
                """.trimIndent(),
                "t.yaml"
            )

            val rules = ThresholdLoader.defaults().overriddenBy(file).suppression

            rules.godClassMaxCbo!!.test(20.0) shouldBe true
            rules.godClassMaxCbo.test(21.0) shouldBe false
            rules.entityAnnotations shouldBe setOf("Entity")
            rules.godClassKinds!! shouldContain ClassKind.DATA_CLASS
            rules.lowCohesionKinds!! shouldContain ClassKind.FILE_FACADE
        }

        test("replaces a list as a whole, and an empty list switches that rule off") {
            val file = ThresholdLoader.parse(
                "suppression:\n  godClass:\n    kinds: []\n",
                "t.yaml"
            )

            ThresholdLoader.defaults().overriddenBy(file).suppression.godClassKinds shouldBe emptySet()
        }

        test("can name metrics and suppression together, and a file without suppression leaves the rules alone") {
            val both = ThresholdLoader.parse(
                "lcom4:\n  acceptable: \"<= 4\"\nsuppression:\n  highComplexityMethod:\n    generatedMethods: false\n",
                "t.yaml"
            )
            val without = ThresholdLoader.parse("lcom4:\n  acceptable: \"<= 4\"\n", "t.yaml")

            both.evaluate("lcom4", 5.0).acceptable shouldBe false
            both.suppression.generatedMethods shouldBe false
            without.suppression shouldBe SuppressionRules()
            ThresholdLoader.defaults().overriddenBy(without).suppression shouldBe ThresholdLoader.defaults().suppression
        }
    }

    context("errors name the file and the rule") {
        test("an unknown class kind lists the known ones") {
            val message = refused("suppression:\n  godClass:\n    kinds: [DataClass, Hologram]\n")

            message shouldContain "t.yaml"
            message shouldContain "Hologram"
            message shouldContain "godClass"
            message shouldContain "FileFacade"
        }

        test("an unknown rule or part") {
            refused("suppression:\n  badClass:\n    kinds: [Enum]\n") shouldContain "t.yaml"
            refused("suppression:\n  godClass:\n    colour: [Enum]\n") shouldContain "t.yaml"
        }

        test("a malformed condition names the rule and the part") {
            val message = refused("suppression:\n  godClass:\n    maxCbo: \"about 15\"\n")

            message shouldContain "godClass"
            message shouldContain "maxCbo"
            message shouldContain "about 15"
        }

        test("a section or a rule that is not a map") {
            refused("suppression: [godClass]\n") shouldContain "expected a map"
            refused("suppression:\n  godClass: 5\n") shouldContain "rule 'godClass': expected a map"
        }

        test("a list that is not a list of names") {
            refused("suppression:\n  godClass:\n    kinds: DataClass\n") shouldContain "part 'kinds': expected a list"
            refused("suppression:\n  godClass:\n    kinds: [[Enum]]\n") shouldContain "expected a list of names"
        }

        test("a condition that is not a text") {
            refused("suppression:\n  godClass:\n    maxCbo: [15]\n") shouldContain "part 'maxCbo': expected a condition"
        }

        test("the unknown rule and the unknown part say which they are") {
            refused("suppression:\n  badClass:\n    kinds: [Enum]\n") shouldContain "rule 'badClass': unknown rule"
            refused("suppression:\n  godClass:\n    colour: [Enum]\n") shouldContain "part 'colour': unknown part"
        }

        test("a flag that is not a flag") {
            refused("suppression:\n  highComplexityMethod:\n    generatedMethods: maybe\n") shouldContain "t.yaml"
        }
    }
})
