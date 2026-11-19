package com.jarlens.model

import com.jarlens.model.dsm.DsmClusters
import com.jarlens.model.dsm.DsmLayers
import com.jarlens.model.graph.CodeGraph
import com.jarlens.model.graph.JarInfo
import com.jarlens.model.llm.ViolationCatalog
import com.jarlens.model.llm.ViolationSummary
import com.jarlens.model.thresholds.ThresholdConfig
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty

class AnalysisResultTest : FunSpec({

    // Tests build results through the test data builders, which pass every value; this pins the constructor default.
    test("a successful result has no warnings unless given") {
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
            jarValues = MetricValues.Builder(MetricLevel.JAR)
                .apply { MetricMetadata.forLevel(MetricLevel.JAR).forEach { this[it] = 0 } }.build(),
            thresholds = ThresholdConfig(emptyMap()),
            violations = ViolationCatalog(ViolationSummary(0, 0, 0, 0, 0), emptyMap(), emptyMap(), emptyList())
        ).warnings.shouldBeEmpty()
    }
})
