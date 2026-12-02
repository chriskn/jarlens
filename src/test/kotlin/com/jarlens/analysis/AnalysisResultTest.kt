package com.jarlens.analysis

import com.jarlens.analysis.judgment.HealthScoreCalculator
import com.jarlens.analysis.summary.JarSummaryCalculator
import com.jarlens.model.findings.ViolationCatalog
import com.jarlens.model.findings.ViolationSummary
import com.jarlens.model.graph.CodeGraph
import com.jarlens.model.graph.JarInfo
import com.jarlens.model.metrics.MetricLevel
import com.jarlens.model.metrics.MetricValues
import com.jarlens.model.structure.DsmClusters
import com.jarlens.model.structure.DsmLayers
import com.jarlens.model.summary.ReportSummary
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.testdata.metricsOfLevel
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
