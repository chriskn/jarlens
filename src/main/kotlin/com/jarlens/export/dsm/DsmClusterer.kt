package com.jarlens.export.dsm

import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import kotlinx.serialization.Serializable

/**
 * Clusters packages to reveal modular structure and maximize block-diagonal form.
 */
class DsmClusterer {

    /**
     * Cluster packages by common prefixes to reveal module boundaries.
     * Orders clusters to maximize intra-cluster dependencies (block diagonal structure).
     *
     * @param packages All packages to analyze
     * @param dependencies Package dependencies
     * @return Clustering result with ordered packages and modularity metric
     */
    fun clusterByModularity(
        packages: List<Package>,
        dependencies: List<PackageDependency>
    ): ClusterResult {
        // Group packages by common prefix (module boundary heuristic)
        val clusters = groupByPrefix(packages)

        // Order clusters by inter-cluster dependency strength
        val orderedClusters = orderClusters(clusters, dependencies)

        // Flatten to ordered package list (alphabetical within each cluster)
        val orderedPackages = orderedClusters.flatMap { cluster ->
            cluster.packages.sorted()
        }

        // Calculate modularity score
        val modularity = calculateModularity(clusters, dependencies)

        return ClusterResult(
            ordering = orderedPackages,
            clusters = orderedClusters,
            modularity = modularity
        )
    }

    /**
     * Group packages by common prefix.
     * Uses longest common prefix up to second-to-last component.
     * Example: com.jarlens.export, com.jarlens.model -> cluster "com.jarlens"
     */
    private fun groupByPrefix(packages: List<Package>): List<Cluster> {
        val clusterMap = mutableMapOf<String, MutableList<String>>()

        packages.forEach { pkg ->
            val prefix = extractPrefix(pkg.name)
            clusterMap.getOrPut(prefix) { mutableListOf() }.add(pkg.name)
        }

        return clusterMap.map { (prefix, pkgs) ->
            Cluster(
                name = prefix,
                packages = pkgs
            )
        }.sortedBy { it.name }
    }

    /**
     * Extract package prefix for clustering.
     * Takes up to the second-to-last component.
     * Examples:
     * - "com.jarlens.export.dto" -> "com.jarlens.export"
     * - "com.jarlens.export" -> "com.jarlens"
     * - "com.example" -> "com.example"
     */
    private fun extractPrefix(packageName: String): String {
        val parts = packageName.split('.')
        return when {
            parts.size > 2 -> parts.dropLast(1).joinToString(".")
            parts.size == 2 -> parts.joinToString(".")
            else -> packageName
        }
    }

    /**
     * Order clusters to minimize inter-cluster dependencies.
     * Simple heuristic: alphabetical order.
     * (Advanced: Could use spectral ordering or minimizing edge crossings)
     */
    @Suppress("UnusedParameter") // Reserved for future cluster ordering optimization
    private fun orderClusters(
        clusters: List<Cluster>,
        dependencies: List<PackageDependency>
    ): List<Cluster> {
        // For now, use alphabetical order
        // Future enhancement: optimize ordering to minimize inter-cluster dependencies
        return clusters.sortedBy { it.name }
    }

    /**
     * Calculate modularity: ratio of intra-cluster to total dependencies.
     * Higher modularity = more cohesive modules.
     */
    private fun calculateModularity(
        clusters: List<Cluster>,
        dependencies: List<PackageDependency>
    ): Double {
        if (dependencies.isEmpty()) return 1.0

        // Build cluster membership map
        val packageToCluster = mutableMapOf<String, String>()
        clusters.forEach { cluster ->
            cluster.packages.forEach { pkg ->
                packageToCluster[pkg] = cluster.name
            }
        }

        // Count intra-cluster dependencies
        val intraDeps = dependencies.count { dep ->
            packageToCluster[dep.from] == packageToCluster[dep.to]
        }

        return intraDeps.toDouble() / dependencies.size
    }
}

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
