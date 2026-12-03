package com.github.chriskn.jarlens.analysis.components

import com.github.chriskn.jarlens.analysis.AnalysisStep
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Stage

/**
 * The Components stage: the tangles of the packages and classes, from the code graph, the cycles and the metric values
 * (hubs need Ca and Ce, the back-edge order the instability), so it runs after the Metrics stage.
 */
object CycleComponentStage {
    val CYCLE_COMPONENTS = ResultKey<CycleComponents>("cycleComponents")

    fun stage(): Stage = Stage(
        "Components",
        listOf(
            AnalysisStep(
                name = "CycleComponents",
                produces = CYCLE_COMPONENTS,
                needs = setOf(
                    GraphStages.CODE_GRAPH,
                    StructureStages.PACKAGE_CYCLES,
                    StructureStages.CLASS_CYCLES,
                    MetricsStage.PACKAGE_VALUES,
                    MetricsStage.CLASS_VALUES
                )
            ) {
                CycleComponentCalculator.calculate(
                    graph = it[GraphStages.CODE_GRAPH],
                    packageCycles = it[StructureStages.PACKAGE_CYCLES],
                    classCycles = it[StructureStages.CLASS_CYCLES],
                    packageValues = it[MetricsStage.PACKAGE_VALUES],
                    classValues = it[MetricsStage.CLASS_VALUES]
                )
            }
        )
    )
}
