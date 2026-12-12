package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmClusterer
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmPartitioner
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.testdata.aCodeGraph
import io.kotest.matchers.types.shouldBeInstanceOf

/** The Metrics stage on hand-built packages, their dependencies and package cycles. */
internal fun metricsOf(
    packages: List<Package>,
    dependencies: List<PackageDependency> = emptyList(),
    packageCycles: List<List<String>> = emptyList()
): Results {
    val input = PipelineInput.Builder()
        .with(GraphStages.PACKAGES, packages)
        .with(GraphStages.CODE_GRAPH, aCodeGraph(packages, dependencies))
        .with(StructureStages.CLASS_CYCLE_COUNTS, emptyMap())
        .with(
            StructureStages.PACKAGE_CYCLE_COUNTS,
            packageCycles.flatMap { it.toSet() }.groupingBy { it }.eachCount()
        )
        .with(StructureStages.PACKAGE_CYCLES, packageCycles)
        .with(StructureStages.DSM_LAYERS, DsmPartitioner().partitionByLayers(packages, dependencies))
        .with(StructureStages.DSM_CLUSTERS, DsmClusterer().clusterByModularity(packages, dependencies))
        .with(MetricsStage.THRESHOLDS, ThresholdLoader.defaults())
        .build()
    return PipelineRunner().run(Pipeline(listOf(MetricsStage.stage()), input))
        .shouldBeInstanceOf<PipelineRun.Completed>().results
}
