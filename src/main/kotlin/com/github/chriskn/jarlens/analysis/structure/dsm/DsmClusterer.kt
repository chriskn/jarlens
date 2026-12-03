package com.github.chriskn.jarlens.analysis.structure.dsm

import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.structure.DsmCluster
import com.github.chriskn.jarlens.model.structure.DsmClusters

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
    ): DsmClusters {
        // Group packages by common prefix (module boundary heuristic)
        val clusters = groupByPrefix(packages)

        // Order clusters by inter-cluster dependency strength
        val orderedClusters = orderClusters(clusters)

        // Flatten to ordered package list (alphabetical within each cluster)
        val orderedPackages = orderedClusters.flatMap { cluster ->
            cluster.packages.sorted()
        }

        // Calculate modularity score
        val modularity = calculateModularity(clusters, dependencies)

        return DsmClusters(
            ordering = orderedPackages,
            clusters = orderedClusters,
            modularity = modularity
        )
    }

    /**
     * Group packages by common prefix.
     * Uses longest common prefix up to second-to-last component.
     * Example: com.example.export, com.example.model -> cluster "com.example"
     */
    private fun groupByPrefix(packages: List<Package>): List<DsmCluster> {
        val clusterMap = mutableMapOf<String, MutableList<String>>()

        packages.forEach { pkg ->
            val prefix = extractPrefix(pkg.name)
            clusterMap.getOrPut(prefix) { mutableListOf() }.add(pkg.name)
        }

        return clusterMap.map { (prefix, pkgs) ->
            DsmCluster(
                name = prefix,
                packages = pkgs
            )
        }.sortedBy { it.name }
    }

    /**
     * Extract package prefix for clustering.
     * Takes up to the second-to-last component.
     * Examples:
     * - "com.example.export.dto" -> "com.example.export"
     * - "com.example.export" -> "com.example"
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

    /** The clusters in alphabetical order. */
    private fun orderClusters(clusters: List<DsmCluster>): List<DsmCluster> = clusters.sortedBy { it.name }

    /**
     * Calculate modularity: ratio of intra-cluster to total dependencies.
     * Higher modularity = more cohesive modules.
     */
    private fun calculateModularity(
        clusters: List<DsmCluster>,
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
