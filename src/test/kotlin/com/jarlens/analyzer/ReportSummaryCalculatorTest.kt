package com.jarlens.analyzer

import com.jarlens.model.ClassKind
import com.jarlens.model.findings.Severity
import com.jarlens.model.findings.ViolationType
import com.jarlens.model.summary.RunOptions
import com.jarlens.model.thresholds.Condition
import com.jarlens.model.thresholds.Threshold
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aMethod
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageLevelMetrics
import com.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeSortedBy
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank

class ReportSummaryCalculatorTest : FunSpec({

    val service = aClass(
        "app.Service",
        listOf(
            aMethod("small", "()V", cyclomaticComplexity = 2, instructionCount = 10),
            aMethod("big", "(I)V", cyclomaticComplexity = 30, instructionCount = 200),
            aMethod("medium", "()I", cyclomaticComplexity = 9, instructionCount = 50)
        ),
        frameworkInstantiated = listOf("bean")
    )
    val dto = aClass(
        "app.Dto",
        listOf(aMethod("getX", "()I", cyclomaticComplexity = 1)),
        kind = ClassKind.DATA_CLASS,
        generatedMethodCount = 4
    )
    val api = aClass(
        "lib.Api",
        listOf(aMethod("call", "()V", cyclomaticComplexity = 30, instructionCount = 5)),
        isInterface = true,
        kind = ClassKind.INTERFACE
    )
    val result = anAnalysisResult(
        packages = listOf(aPackage("app", listOf(service, dto)), aPackage("lib", listOf(api))),
        warnings = listOf("skipped a/Broken.class")
    )
    val options = RunOptions(true, listOf("app.gen"), listOf("*Builder"), "extra.txt", "limits.yaml", 2)

    fun summary(top: Int = 2) =
        ReportSummaryCalculator.calculate(result, RunInfo("9.9.9", "extra.txt", "limits.yaml", top), options, 3)

    test("provenance carries the JAR, the version, the options and what was left out") {
        val provenance = summary().provenance

        provenance.jarName shouldBe result.summary.jarName
        provenance.jarlensVersion shouldBe "9.9.9"
        provenance.analysisDate shouldBe result.summary.analysisDate
        provenance.options shouldBe options
        provenance.dataQuality.excludedClasses shouldBe 3
        provenance.dataQuality.skippedClasses shouldBe 1
        provenance.dataQuality.warnings shouldBe listOf("skipped a/Broken.class")
    }

    test("the effective thresholds are listed by id with their acceptable range") {
        val entries = summary().provenance.thresholds

        entries.shouldBeSortedBy { it.id }
        entries.forEach { it.acceptable.shouldNotBeBlank() }
        entries.map { it.id }.toSet() shouldBe
            result.thresholds.ids.filter { result.thresholds[it]?.acceptable != null }.toSet()
    }

    test("every kind of acceptable range is written as text") {
        val config = ThresholdConfig(
            mapOf(
                "a" to Threshold(acceptable = Condition.GreaterThan(1.0)),
                "b" to Threshold(acceptable = Condition.GreaterOrEqual(2.0)),
                "c" to Threshold(acceptable = Condition.LessThan(0.5)),
                "d" to Threshold(acceptable = Condition.LessOrEqual(100.0)),
                "e" to Threshold(acceptable = Condition.Between(1.0, 1.5)),
                "f" to Threshold(acceptable = Condition.Equals(3.0)),
                "g" to Threshold(acceptable = Condition.Else),
                "h" to Threshold()
            )
        )

        val entries = ReportSummaryCalculator
            .calculate(result.copy(thresholds = config), RunInfo(), options, 0).provenance.thresholds

        entries.map { it.id to it.acceptable } shouldBe listOf(
            "a" to "> 1", "b" to ">= 2", "c" to "< 0.5", "d" to "<= 100", "e" to "1 to 1.5", "f" to "= 3", "g" to "any"
        )
    }

    test("violation counts add up by type and by severity, and every type and severity is present") {
        val counts = summary().violations

        counts.total shouldBe result.violations.summary.total
        counts.byType.keys shouldBe ViolationType.entries.toSet()
        counts.bySeverity.keys shouldBe Severity.entries.toSet()
        counts.byType.values.sum() shouldBe counts.total
        counts.bySeverity.values.sum() shouldBe counts.total
    }

    test("classes are counted by kind, in the order of the kinds, with the framework and generated counts") {
        val counts = summary().classes

        counts.byKind shouldBe mapOf("Interface" to 1, "DataClass" to 1, "Class" to 1)
        counts.byKind.keys.toList() shouldBe listOf("Interface", "DataClass", "Class")
        counts.frameworkInstantiated shouldBe 1
        counts.generatedMethods shouldBe 4
    }

    test("the top methods are the most complex, ties broken by instructions, then by name; --top cuts the list") {
        val top = summary(top = 3).topMethods

        top.map { "${it.className}.${it.methodName}" } shouldBe
            listOf("app.Service.big", "lib.Api.call", "app.Service.medium")
        top.first().cyclomaticComplexity shouldBe 30
        top.first().instructions shouldBe 200
        top.first().descriptor shouldBe "(I)V"
        summary(top = 1).topMethods shouldHaveSize 1
        summary(top = 100).topMethods shouldHaveSize 5
    }

    test("the largest classes are ordered by WMC and carry kind, CBO and LCOM4") {
        val largest = summary().largestClasses

        largest shouldHaveSize 2
        largest.first().className shouldBe "app.Service"
        largest.first().kind shouldBe "Class"
        largest.first().wmc shouldBe 41
        (largest[0].wmc >= largest[1].wmc) shouldBe true
    }

    context("the package lists") {
        fun pkg(name: String, classes: Int) = aPackage(name, (1..classes).map { aClass("$name.C$it") })

        val packages = listOf(
            pkg("a.found", 6), // stable, concrete, used: the zone of pain
            pkg("b.tiny", 2), // too small for the zone of pain and for most dependent
            pkg("c.dto", 6), // a data package
            pkg("d.orch", 5), // many outgoing dependencies, no dependents
            pkg("e.cyc1", 0),
            pkg("f.cyc2", 0),
            pkg("g.x", 0),
            pkg("h.ndef", 6), // undefined instability
            pkg("i.core", 5),
            pkg("j.twin", 5), // the same score as a.found: ties by distance, then by name
            pkg("k.alt", 5)
        )
        val metrics = mapOf(
            "a.found" to aPackageLevelMetrics(10, 1, 0.1, abstractness = 0.0, distance = 0.9),
            "b.tiny" to aPackageLevelMetrics(5, 9, 0.6, abstractness = 0.0, distance = 1.0),
            "c.dto" to aPackageLevelMetrics(20, 2, 0.1, abstractness = 0.0, distance = 0.8, dataClassShare = 0.7),
            "d.orch" to aPackageLevelMetrics(0, 50, 1.0, abstractness = 0.0, distance = 0.2),
            "h.ndef" to aPackageLevelMetrics(3, 0, Double.NaN, abstractness = 0.0, distance = 0.9),
            "i.core" to aPackageLevelMetrics(2, 3, 0.6, abstractness = 0.0, distance = 0.9),
            "j.twin" to aPackageLevelMetrics(10, 0, 0.1, abstractness = 0.0, distance = 0.9),
            "k.alt" to aPackageLevelMetrics(18, 0, 0.1, abstractness = 0.0, distance = 0.5)
        )
        val result = anAnalysisResult(
            packages = packages,
            cycles = listOf(
                listOf("e.cyc1", "f.cyc2", "e.cyc1"),
                listOf("e.cyc1", "g.x", "e.cyc1")
            ),
            packageMetrics = metrics
        )

        fun lists(top: Int = 10) = ReportSummaryCalculator
            .calculate(result, RunInfo("1", top = top), options, 0)

        test("cycle hubs are the packages in cycles, the most cycles first, ties by name") {
            val hubs = lists().cycleHubs

            hubs.map { it.packageName to it.cycles } shouldBe listOf("e.cyc1" to 2, "f.cyc2" to 1, "g.x" to 1)
            lists(top = 2).cycleHubs.map { it.packageName } shouldBe listOf("e.cyc1", "f.cyc2")
        }

        test("a project without cycles has no cycle hubs") {
            val quiet = anAnalysisResult(packages = packages, packageMetrics = metrics)

            ReportSummaryCalculator.calculate(quiet, RunInfo("1"), options, 0).cycleHubs shouldBe emptyList()
        }

        test("the zone of pain leaves out tiny packages, data packages, undefined instability and unused ones") {
            val zone = lists().zoneOfPain

            zone.map { it.packageName } shouldBe listOf("a.found", "j.twin", "k.alt", "i.core")
            zone.first().distance shouldBe 0.9
            zone.first().afferent shouldBe 10
            zone.first().classes shouldBe 6
        }

        test("most dependent ranks by Ce among packages of at least three classes, with the cycles beside it") {
            val dependent = lists().mostDependent

            dependent.map { it.packageName to it.efferent } shouldBe
                listOf("d.orch" to 50, "i.core" to 3, "c.dto" to 2, "a.found" to 1)
            dependent.first().cycles shouldBe 0
            dependent.first().classes shouldBe 5
        }
    }
})
