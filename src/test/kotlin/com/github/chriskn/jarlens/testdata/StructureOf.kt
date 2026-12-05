package com.github.chriskn.jarlens.testdata

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.components.CycleComponentStage
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * The Structure, Metrics and cycle component stages on hand-built packages, with the result assembled as
 * [JarAnalyzer.analyze] assembles it.
 */
fun structureOf(packages: List<Package>): AnalysisResult.Success {
    val graph = aCodeGraph(packages, derivedPackageDependencies(packages))
    val input = PipelineInput.Builder()
        .with(GraphStages.PACKAGES, packages)
        .with(GraphStages.CODE_GRAPH, graph)
        .with(MetricsStage.THRESHOLDS, ThresholdLoader.defaults())
        .build()
    val stages = listOf(StructureStages.structure(), MetricsStage.stage(), CycleComponentStage.stage())
    val run = PipelineRunner().run(Pipeline(stages, input))
    val results = run.shouldBeInstanceOf<PipelineRun.Completed>().results
    return anAnalysisResult(
        packages = packages,
        packageDependencies = graph.packageDependencies(),
        cycles = results[StructureStages.PACKAGE_CYCLES],
        classCycles = results[StructureStages.CLASS_CYCLES],
        graph = graph,
        dsmLayers = results[StructureStages.DSM_LAYERS],
        dsmClusters = results[StructureStages.DSM_CLUSTERS],
        packageCycleCounts = results[StructureStages.PACKAGE_CYCLE_COUNTS],
        classCycleCounts = results[StructureStages.CLASS_CYCLE_COUNTS],
        methodValues = results[MetricsStage.METHOD_VALUES],
        classValues = results[MetricsStage.CLASS_VALUES],
        packageValues = results[MetricsStage.PACKAGE_VALUES],
        jarValues = results[MetricsStage.JAR_VALUES],
        cycleComponents = results[CycleComponentStage.CYCLE_COMPONENTS]
    )
}
