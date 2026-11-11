package com.jarlens.export.dsm

import com.jarlens.model.AnalysisResult
import kotlinx.serialization.Serializable

/**
 * Complete DSM analysis with all orderings precomputed.
 */
@Serializable
data class DsmAnalysis(
    val alphabetical: DsmData, // Alphabetically ordered DSM
    val layered: DsmData, // Layered (partitioned) DSM
    val clustered: DsmData, // Clustered DSM
    val partitionResult: PartitionResult, // Layer analysis details
    val clusterResult: ClusterResult // Cluster analysis details
)

/**
 * Builds complete DSM analysis from analysis results.
 */
fun buildDsmAnalysis(result: AnalysisResult.Success): DsmAnalysis {
    val builder = DsmDataBuilder()
    val partitioner = DsmPartitioner()
    val clusterer = DsmClusterer()

    // Run partitioning algorithm
    val partitionResult = partitioner.partitionByLayers(
        result.packages,
        result.packageDependencies
    )

    // Run clustering algorithm
    val clusterResult = clusterer.clusterByModularity(
        result.packages,
        result.packageDependencies
    )

    // Identify cycle dependencies from tangles
    val cycleDeps = identifyCycleDependencies(partitionResult, result.packageDependencies)

    // Build DSM for each ordering
    val alphabeticalOrdering = result.packages.map { it.name }.sorted()

    val alphabeticalDsm = builder.buildPackageDsm(
        result.packages,
        result.packageDependencies,
        result.packageMetrics,
        alphabeticalOrdering,
        cycleDeps
    )

    val layeredDsm = builder.buildPackageDsm(
        result.packages,
        result.packageDependencies,
        result.packageMetrics,
        partitionResult.ordering,
        cycleDeps
    )

    val clusteredDsm = builder.buildPackageDsm(
        result.packages,
        result.packageDependencies,
        result.packageMetrics,
        clusterResult.ordering,
        cycleDeps
    )

    return DsmAnalysis(
        alphabetical = alphabeticalDsm,
        layered = layeredDsm,
        clustered = clusteredDsm,
        partitionResult = partitionResult,
        clusterResult = clusterResult
    )
}

/**
 * Identify dependencies that are part of actual cycles (tangles with >1 package).
 */
private fun identifyCycleDependencies(
    partitionResult: PartitionResult,
    allDeps: List<com.jarlens.model.PackageDependency>
): Set<Pair<String, String>> {
    val cycleDeps = mutableSetOf<Pair<String, String>>()

    // For each tangle (SCC with multiple packages), mark all internal dependencies as cycles
    partitionResult.tangles.forEach { tangle ->
        val tanglePackages = tangle.packages.toSet()

        allDeps.forEach { dep ->
            // If both ends of the dependency are in this tangle, it's a cycle dependency
            if (dep.from in tanglePackages && dep.to in tanglePackages) {
                cycleDeps.add(dep.from to dep.to)
            }
        }
    }

    return cycleDeps
}
