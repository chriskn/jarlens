package com.github.chriskn.jarlens.analysis.thresholds

import com.github.chriskn.jarlens.model.thresholds.SummaryListRules
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/** The `summaryLists:` section of the thresholds: its defaults, the parts a file can change, and what they set. */
class SummaryListRulesLoaderTest : FunSpec({

    fun refused(yaml: String): String =
        shouldThrow<ThresholdConfigException> { ThresholdLoader.parse(yaml, "t.yaml") }.message.orEmpty()

    fun withFile(yaml: String) = ThresholdLoader.defaults().overriddenBy(ThresholdLoader.parse(yaml, "t.yaml"))

    context("the bundled defaults") {
        val rules = ThresholdLoader.defaults().summaryLists

        test("Zone of Pain needs 5 classes, Most Dependent 3, and the critical list has 10 entries") {
            rules.zoneOfPainMinClasses shouldBe 5
            rules.mostDependentMinClasses shouldBe 3
            rules.topCriticalCount shouldBe 10
        }

        test("Complex And Widely Used have no minimum WMC and double a class in a tangle") {
            rules.complexAndWidelyUsedMinWmc shouldBe 0
            rules.complexAndWidelyUsedTangleFactor shouldBe 2
        }
    }

    context("a file") {
        test("changes the parts it names; the rest of the defaults stay") {
            val rules = withFile("summaryLists:\n  zoneOfPainMinClasses: 8\n").summaryLists

            rules.zoneOfPainMinClasses shouldBe 8
            rules.mostDependentMinClasses shouldBe 3
            rules.topCriticalCount shouldBe 10
        }

        test("a file without the section leaves the rules alone") {
            val without = ThresholdLoader.parse("lcom4:\n  acceptable: \"<= 4\"\n", "t.yaml")

            without.summaryLists shouldBe SummaryListRules()
            ThresholdLoader.defaults().overriddenBy(without).summaryLists shouldBe
                ThresholdLoader.defaults().summaryLists
        }
    }

    context("errors name the file and the part") {
        test("an unknown part lists the known ones") {
            val message = refused("summaryLists:\n  colour: 3\n")

            message shouldContain "t.yaml"
            message shouldContain "summaryLists"
            message shouldContain "colour"
            message shouldContain "zoneOfPainMinClasses"
        }

        test("a number below 1 or not a whole number is refused") {
            refused("summaryLists:\n  topCriticalCount: 0\n") shouldContain "topCriticalCount"
            refused("summaryLists:\n  mostDependentMinClasses: two\n") shouldContain "mostDependentMinClasses"
        }

        test("the tangle factor needs a whole number from 1, the minimum WMC one from 0") {
            refused("summaryLists:\n  complexAndWidelyUsedTangleFactor: 0\n") shouldContain
                "complexAndWidelyUsedTangleFactor"
            refused("summaryLists:\n  complexAndWidelyUsedMinWmc: -1\n") shouldContain "complexAndWidelyUsedMinWmc"
            withFile("summaryLists:\n  complexAndWidelyUsedMinWmc: 0\n").summaryLists
                .complexAndWidelyUsedMinWmc shouldBe 0
        }
    }

    context("the lists follow the numbers") {
        fun pkg(name: String, classes: Int) = aPackage(name, (1..classes).map { aClass("$name.C$it") })

        val packages = listOf(pkg("a.found", 6), pkg("b.tiny", 2), pkg("d.orch", 5))
        val metrics = mapOf(
            "a.found" to aPackageLevelMetrics(10, 1, 0.1, abstractness = 0.0, distance = 0.9),
            "b.tiny" to aPackageLevelMetrics(5, 9, 0.6, abstractness = 0.0, distance = 1.0),
            "d.orch" to aPackageLevelMetrics(1, 50, 1.0, abstractness = 0.0, distance = 0.2)
        )

        fun summary(yaml: String) = anAnalysisResult(
            packages = packages,
            packageMetrics = metrics,
            thresholds = if (yaml.isEmpty()) ThresholdLoader.defaults() else withFile(yaml)
        ).report

        test("the default numbers leave the tiny package out of both lists") {
            val report = summary("")

            report.zoneOfPain.map { it.packageName } shouldBe listOf("a.found", "d.orch")
            report.mostDependent.map { it.packageName } shouldBe listOf("d.orch", "a.found")
        }

        test("a lower minimum for Zone of Pain lets the tiny package in") {
            val report = summary("summaryLists:\n  zoneOfPainMinClasses: 2\n")

            report.zoneOfPain.map { it.packageName } shouldContain "b.tiny"
        }

        test("a higher minimum for Zone of Pain empties the list") {
            summary("summaryLists:\n  zoneOfPainMinClasses: 7\n").zoneOfPain shouldHaveSize 0
        }

        test("a lower minimum for Most Dependent lets the tiny package in, a higher one keeps the small ones out") {
            summary("summaryLists:\n  mostDependentMinClasses: 2\n").mostDependent.map { it.packageName } shouldContain
                "b.tiny"
            summary("summaryLists:\n  mostDependentMinClasses: 6\n").mostDependent.map { it.packageName } shouldBe
                listOf("a.found")
        }

        test("the list definitions name the numbers of the run") {
            val definitions = summary("summaryLists:\n  zoneOfPainMinClasses: 7\n  mostDependentMinClasses: 4\n")
                .listDefinitions.associate { it.list to it.filter }

            definitions.getValue("Zone of Pain") shouldContain "at least 7 classes"
            definitions.getValue("Most Dependent") shouldContain "at least 4 classes"
        }

        test("the number of critical violations listed is set by topCriticalCount") {
            val unstable = (1..4).map { pkg("u$it", 1) }
            val unstableMetrics = unstable.associate { it.name to aPackageLevelMetrics(1, 9, 0.9, distance = 0.0) }

            fun critical(yaml: String) = anAnalysisResult(
                packages = unstable,
                packageMetrics = unstableMetrics,
                thresholds = if (yaml.isEmpty()) ThresholdLoader.defaults() else withFile(yaml)
            ).violations.topCritical

            critical("") shouldHaveSize 4
            critical("summaryLists:\n  topCriticalCount: 2\n") shouldHaveSize 2
        }
    }
})
