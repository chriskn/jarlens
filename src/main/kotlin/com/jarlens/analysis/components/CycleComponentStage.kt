package com.jarlens.analysis.components

import com.jarlens.analysis.graph.AnalysisStep
import com.jarlens.analysis.graph.ModelAndStructure
import com.jarlens.analysis.metrics.Metrics
import com.jarlens.model.structure.CycleComponents
import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.Stage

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
                "CycleComponents",
                CYCLE_COMPONENTS,
                setOf(
                    ModelAndStructure.CODE_GRAPH,
                    ModelAndStructure.PACKAGE_CYCLES,
                    ModelAndStructure.CLASS_CYCLES,
                    Metrics.PACKAGE_VALUES,
                    Metrics.CLASS_VALUES
                )
            ) {
                CycleComponentCalculator.calculate(
                    it[ModelAndStructure.CODE_GRAPH],
                    it[ModelAndStructure.PACKAGE_CYCLES],
                    it[ModelAndStructure.CLASS_CYCLES],
                    it[Metrics.PACKAGE_VALUES],
                    it[Metrics.CLASS_VALUES]
                )
            }
        )
    )
}
