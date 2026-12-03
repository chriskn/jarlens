package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.testdata.weightedMethodsPerClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File

class AnonymousClassesTest : FunSpec({
    val projectJarPath = JarFixture.JAR_PATH

    test(
        "ViolationDetector includes lambda complexity without merge flag"
    ).config(enabled = File(projectJarPath).exists()) {
        // Parse WITHOUT --merge-nested
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val violationDetector = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .find { it.name == "com.jarlens.analyzer.ViolationDetector" }

        violationDetector shouldNotBe null

        // Should have 17 methods (13 original + 4 constructors from merged lambda classes)
        // JAR contains: ViolationDetector + Companion + WhenMappings + 2 lambda classes
        // Lambda classes are merged, WhenMappings is filtered (compiler artifact), Companion remains separate.
        // The synthetic accessor access$severityOrder (CC 1) is not counted (B7).
        violationDetector!!.methods.size shouldBe 17

        // Should have WMC of 78 (74 original + 4 from merged lambda constructors)
        violationDetector.weightedMethodsPerClass shouldBe 78

        // Verify lambda methods are included
        violationDetector.methods.map { it.name } shouldContain "compare"
    }

    test("no anonymous classes in output without merge flag").config(enabled = File(projectJarPath).exists()) {
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        // No $1, $2, etc. (anonymous classes)
        allClassNames.none { it.matches(Regex(".*\\\$\\d+$")) } shouldBe true

        // No lambda patterns
        allClassNames.none { it.contains("\$lambda\$") } shouldBe true
    }

    test("Companion objects remain separate without merge flag").config(enabled = File(projectJarPath).exists()) {
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        // Companion objects should still exist
        allClassNames.any { it.contains("\$Companion") } shouldBe true
    }

    // --- WhenMappings filter tests ---

    test(
        "WhenMappings classes are always filtered out without merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        // $WhenMappings are Kotlin compiler-generated ordinal lookup tables — never user code
        allClassNames.none { it.endsWith("\$WhenMappings") } shouldBe true
    }

    test(
        "WhenMappings classes are always filtered out with merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        val analyzer = JarAnalyzer(mergeNested = true)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        allClassNames.none { it.endsWith("\$WhenMappings") } shouldBe true
    }

    test("filtering WhenMappings does not affect outer class WMC").config(enabled = File(projectJarPath).exists()) {
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val cycleDetector = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .find { it.name == "com.jarlens.analyzer.CycleDetector" }

        cycleDetector shouldNotBe null
        // CycleDetector's own WMC is unaffected — WhenMappings was always a separate class
        // 26: Kotlin's `when` on an enum is a tableswitch over -1..3 whose slot 0 is an unused
        // filler jumping to default; it is not a case (B11)
        cycleDetector!!.weightedMethodsPerClass shouldBe 26
    }

    test(
        "WhenMappings content is not absorbed into parent WMC with merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        // Before fix: CycleDetector merged WMC was 35 (WhenMappings <clinit> CC=4 absorbed)
        // After fix:  CycleDetector merged WMC is  31 (WhenMappings dropped before merge)
        val analyzer = JarAnalyzer(mergeNested = true)
        val result = analyzer.analyze(projectJarPath)

        val cycleDetector = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .find { it.name == "com.jarlens.analyzer.CycleDetector" }

        cycleDetector shouldNotBe null
        // 31: the synthetic enum helper NodeColor.$values() (CC 1) is not counted (B7) and the
        // unused tableswitch filler slot of the enum `when` is not a case (B11)
        cycleDetector!!.weightedMethodsPerClass shouldBe 31
    }

    // --- $$serializer filter tests ---

    test(
        "serializer classes are always filtered out without merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        val analyzer = JarAnalyzer(mergeNested = false)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        // $$serializer classes are kotlinx.serialization plugin artifacts — never user code
        allClassNames.none { it.endsWith("\$\$serializer") } shouldBe true
    }

    test(
        "serializer classes are always filtered out with merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        val analyzer = JarAnalyzer(mergeNested = true)
        val result = analyzer.analyze(projectJarPath)

        val allClassNames = (result as AnalysisResult.Success)
            .packages
            .flatMap { it.classes }
            .map { it.name }

        allClassNames.none { it.endsWith("\$\$serializer") } shouldBe true
    }

    test(
        "serializer content is not absorbed into parent WMC with merge flag"
    ).config(
        enabled = File(projectJarPath).exists()
    ) {
        // Before fix: GraphData merged WMC was 43 ($$serializer 8 methods + WMC≈14 absorbed)
        // After fix:  GraphData merged WMC is  29 (only $Companion's 1 method absorbed)
        val analyzerPlain = JarAnalyzer(mergeNested = false)
        val analyzerMerged = JarAnalyzer(mergeNested = true)
        val classes = { p: JarAnalyzer ->
            (p.analyze(projectJarPath) as AnalysisResult.Success)
                .packages.flatMap { it.classes }
        }

        val graphDataPlain = classes(analyzerPlain).find { it.name == "com.jarlens.export.GraphData" }
        val graphDataMerged = classes(analyzerMerged).find { it.name == "com.jarlens.export.GraphData" }

        graphDataPlain shouldNotBe null
        graphDataMerged shouldNotBe null
        // 18: copy$default, write$Self, serializer accessors and anonymous serializer lambdas
        // (CC 11 in total) are compiler/plugin-generated and not counted (B7)
        graphDataPlain!!.weightedMethodsPerClass shouldBe 18
        graphDataMerged!!.weightedMethodsPerClass shouldBe 20 // +2 from GraphData <init> + $Companion <init>
    }
})
