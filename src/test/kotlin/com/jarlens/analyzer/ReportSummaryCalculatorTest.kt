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

    test("the worst packages are ordered by total coupling, ties by name") {
        val worst = summary(top = 100).worstPackages

        worst shouldHaveSize 2
        worst.map { it.afferent + it.efferent }.zipWithNext().all { (a, b) -> a >= b } shouldBe true
    }
})
