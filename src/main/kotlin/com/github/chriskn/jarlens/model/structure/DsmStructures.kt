package com.github.chriskn.jarlens.model.structure

import com.github.chriskn.jarlens.model.code.PackageDependency

/**
 * The layered order of the packages (DSM partitioning, Structure step DsmLayers): strongly connected packages form
 * tangles, the rest is sorted topologically into layers.
 */
data class DsmLayers(
    val ordering: List<String>, // Package names in layered order
    val layers: List<DsmLayer>, // Packages grouped by layer
    val tangles: List<DsmTangle>, // Detected cycles (SCCs with >1 package)
    val feedbackDependencies: List<PackageDependency>, // Below-diagonal dependencies
    val layerQuality: Double // 0-1, higher = better layering
)

/** A layer in the architectural hierarchy. */
data class DsmLayer(
    val packages: List<String>,
    val level: Int // 0 = foundation, higher = more dependent
)

/** A tangle: packages that depend on each other in a circle. */
data class DsmTangle(
    val packages: List<String>,
    val internalDependencies: Int
)

/** The packages grouped into modules by their common prefix (DSM clustering, Structure step DsmClusters). */
data class DsmClusters(
    val ordering: List<String>, // Package names in clustered order
    val clusters: List<DsmCluster>, // Identified clusters/modules
    val modularity: Double // 0-1, higher = better clustering
)

/** A cluster of related packages (module). */
data class DsmCluster(
    val name: String, // Cluster identifier (common prefix)
    val packages: List<String> // Package names in this cluster
)
