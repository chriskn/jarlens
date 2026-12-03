package com.github.chriskn.jarlens.analysis.structure

import com.github.chriskn.jarlens.analysis.AnalysisStep
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmClusterer
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmPartitioner
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Stage

/**
 * The Structure stage, sequential: it derives the package and class cycles, the cycle membership counts, and the
 * layers and clusters of the package DSM.
 */
object StructureStages {
    val PACKAGE_CYCLES = ResultKey<List<List<String>>>("packageCycles")
    val CLASS_CYCLES = ResultKey<List<List<String>>>("classCycles")
    val PACKAGE_CYCLE_COUNTS = ResultKey<Map<String, Int>>("packageCycleCounts")
    val CLASS_CYCLE_COUNTS = ResultKey<Map<String, Int>>("classCycleCounts")
    val DSM_LAYERS = ResultKey<DsmLayers>("dsmLayers")
    val DSM_CLUSTERS = ResultKey<DsmClusters>("dsmClusters")

    /** The Structure stage; it reads the packages and the code graph of [GraphStages]. */
    fun structure(): Stage = Stage(
        "Structure",
        listOf(
            AnalysisStep("PackageCycles", PACKAGE_CYCLES, setOf(GraphStages.CODE_GRAPH)) {
                CycleDetector().detectCycles(it[GraphStages.CODE_GRAPH].packageGraph())
            },
            AnalysisStep("ClassCycles", CLASS_CYCLES, setOf(GraphStages.CODE_GRAPH)) {
                CycleDetector().detectCycles(it[GraphStages.CODE_GRAPH].classDependencyGraph())
            },
            AnalysisStep("PackageCycleCounts", PACKAGE_CYCLE_COUNTS, setOf(PACKAGE_CYCLES)) {
                cycleMembershipCounts(it[PACKAGE_CYCLES])
            },
            AnalysisStep("ClassCycleCounts", CLASS_CYCLE_COUNTS, setOf(CLASS_CYCLES)) {
                cycleMembershipCounts(it[CLASS_CYCLES])
            },
            AnalysisStep("DsmLayers", DSM_LAYERS, setOf(GraphStages.PACKAGES, GraphStages.CODE_GRAPH)) {
                DsmPartitioner().partitionByLayers(
                    it[GraphStages.PACKAGES],
                    it[GraphStages.CODE_GRAPH].packageDependencies()
                )
            },
            AnalysisStep("DsmClusters", DSM_CLUSTERS, setOf(GraphStages.PACKAGES, GraphStages.CODE_GRAPH)) {
                DsmClusterer().clusterByModularity(
                    it[GraphStages.PACKAGES],
                    it[GraphStages.CODE_GRAPH].packageDependencies()
                )
            }
        )
    )
}
