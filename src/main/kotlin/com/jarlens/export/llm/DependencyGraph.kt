package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Graph of package and class dependencies.
 */
@Serializable
data class DependencyGraph(
    val packageDependencies: List<DependencyEdge>,
    val classDependencies: List<DependencyEdge>
)

/**
 * A single dependency edge.
 */
@Serializable
data class DependencyEdge(
    val from: String,
    val to: String,
    val type: String // "internal", "external"
)
