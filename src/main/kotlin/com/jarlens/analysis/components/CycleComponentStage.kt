package com.jarlens.analysis.components

import com.jarlens.analysis.AnalysisStep
import com.jarlens.analysis.graph.GraphStages
import com.jarlens.analysis.metrics.Metrics
import com.jarlens.analysis.structure.StructureStages
import com.jarlens.model.structure.CycleComponents
import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.Stage

/**
 * The Components stage: the tangles of the packages and classes, from the code graph, the cycles and the metric values
 * (hubs need Ca and Ce, the back-edge order the instability), so it runs after the Metrics stage.
 */
object CycleComponentStage {
    val CYCLE_COMPONENTS = ResultKey<CycleComponents>("cycleComponents")

    // TODO Refactor: use named parameters in complex method calls. make this a common rule and refactor all occurrences
    fun stage(): Stage = Stage(
        "Components",
        listOf(
            AnalysisStep(
                "CycleComponents",
                CYCLE_COMPONENTS,
                setOf(
                    GraphStages.CODE_GRAPH,
                    StructureStages.PACKAGE_CYCLES,
                    StructureStages.CLASS_CYCLES,
                    Metrics.PACKAGE_VALUES,
                    Metrics.CLASS_VALUES
                )
            ) {
                CycleComponentCalculator.calculate(
                    it[GraphStages.CODE_GRAPH],
                    it[StructureStages.PACKAGE_CYCLES],
                    it[StructureStages.CLASS_CYCLES],
                    it[Metrics.PACKAGE_VALUES],
                    it[Metrics.CLASS_VALUES]
                )
            }
        )
    )
}
