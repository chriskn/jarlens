package com.github.chriskn.jarlens.export.html.dsm

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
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
    val packageDependencies = result.graph.packageDependencies()

    // Layers and clusters of the Structure stage
    val partitionResult = result.dsmLayers.toReport()
    val clusterResult = result.dsmClusters.toReport()

    // Identify cycle dependencies from tangles
    val cycleDeps = identifyCycleDependencies(partitionResult, packageDependencies)

    // Build DSM for each ordering
    val alphabeticalOrdering = result.packages.map { it.name }.sorted()

    val alphabeticalDsm = builder.buildPackageDsm(
        result.packages,
        packageDependencies,
        result.packageValues,
        alphabeticalOrdering,
        cycleDeps,
        result.graph
    )

    val layeredDsm = builder.buildPackageDsm(
        result.packages,
        packageDependencies,
        result.packageValues,
        partitionResult.ordering,
        cycleDeps,
        result.graph
    )

    val clusteredDsm = builder.buildPackageDsm(
        result.packages,
        packageDependencies,
        result.packageValues,
        clusterResult.ordering,
        cycleDeps,
        result.graph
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
    allDeps: List<PackageDependency>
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

/**
 * Result of partitioning analysis.
 */
@Serializable
data class PartitionResult(
    val ordering: List<String>, // Package names in layered order
    val layers: List<Layer>, // Packages grouped by layer
    val tangles: List<Tangle>, // Detected cycles (SCCs with >1 package)
    val feedbackDependencies: List<PackageDependencyDto>, // Below-diagonal dependencies
    val layerQuality: Double // 0-1, higher = better layering
)

/**
 * A layer in the architectural hierarchy.
 */
@Serializable
data class Layer(
    val packages: List<String>,
    val level: Int // 0 = foundation, higher = more dependent
)

/**
 * A tangle (circular dependency between packages).
 */
@Serializable
data class Tangle(
    val packages: List<String>,
    val internalDependencies: Int
)

/**
 * Result of clustering analysis.
 */
@Serializable
data class ClusterResult(
    val ordering: List<String>, // Package names in clustered order
    val clusters: List<Cluster>, // Identified clusters/modules
    val modularity: Double // 0-1, higher = better clustering
)

/**
 * A cluster of related packages (module).
 */
@Serializable
data class Cluster(
    val name: String, // Cluster identifier (common prefix)
    val packages: List<String> // Package names in this cluster
)

private fun DsmLayers.toReport() = PartitionResult(
    ordering = ordering,
    layers = layers.map { Layer(it.packages, it.level) },
    tangles = tangles.map { Tangle(it.packages, it.internalDependencies) },
    feedbackDependencies = feedbackDependencies.map { it.toDto() },
    layerQuality = layerQuality
)

private fun DsmClusters.toReport() = ClusterResult(
    ordering = ordering,
    clusters = clusters.map { Cluster(it.name, it.packages) },
    modularity = modularity
)

/** A package-to-package dependency in the DSM report. */
@Serializable
data class PackageDependencyDto(
    val from: String,
    val to: String,
    val classCount: Int
)

private fun PackageDependency.toDto() = PackageDependencyDto(from, to, classCount)
