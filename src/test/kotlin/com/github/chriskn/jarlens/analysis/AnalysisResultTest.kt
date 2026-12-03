package com.github.chriskn.jarlens.analysis

import com.github.chriskn.jarlens.analysis.judgment.HealthScoreCalculator
import com.github.chriskn.jarlens.analysis.summary.JarSummaryCalculator
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.model.summary.ReportSummary
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.testdata.metricsOfLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty

class AnalysisResultTest : FunSpec({

    // Tests build results through the test data builders, which pass every value; this pins the constructor default.
    test("a successful result has no warnings unless given") {
        val jarValues = MetricValues.Builder(MetricLevel.JAR)
            .apply { metricsOfLevel(MetricLevel.JAR).forEach { this[it] = 0 } }.build()
        val summary = JarSummaryCalculator.calculate(jarValues, "a.jar")
        AnalysisResult.Success(
            packages = emptyList(),
            cycles = emptyList(),
            classCycles = emptyList(),
            graph = CodeGraph.Builder().build(JarInfo("a.jar", emptySet())),
            dsmLayers = DsmLayers(emptyList(), emptyList(), emptyList(), emptyList(), 1.0),
            dsmClusters = DsmClusters(emptyList(), emptyList(), 0.0),
            packageCycleCounts = emptyMap(),
            classCycleCounts = emptyMap(),
            methodValues = emptyMap(),
            classValues = emptyMap(),
            packageValues = emptyMap(),
            jarValues = jarValues,
            thresholds = ThresholdConfig(emptyMap()),
            violations = ViolationCatalog(ViolationSummary(0, 0, 0, 0, 0), emptyMap(), emptyMap(), emptyList()),
            summary = summary,
            health = HealthScoreCalculator.pending(summary),
            report = ReportSummary.PENDING
        ).warnings.shouldBeEmpty()
    }
})
