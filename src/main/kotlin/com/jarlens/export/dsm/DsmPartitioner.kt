package com.jarlens.export.dsm

import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import kotlinx.serialization.Serializable

/**
 * Partitions and reorders packages to reveal architectural layers and identify tangles.
 */
class DsmPartitioner {

    /**
     * Reorder packages to reveal layering by minimizing below-diagonal dependencies.
     * Uses Tarjan's algorithm to find strongly connected components (tangles),
     * then performs topological sort on the condensation graph.
     *
     * @param packages All packages to analyze
     * @param dependencies Package dependencies
     * @return Partitioning result with layered ordering and tangle information
     */
    fun partitionByLayers(
        packages: List<Package>,
        dependencies: List<PackageDependency>
    ): PartitionResult {
        // Build adjacency list for graph traversal
        val adjList = buildAdjacencyList(packages, dependencies)

        // Find strongly connected components using Tarjan's algorithm
        val sccs = findStronglyConnectedComponents(packages, adjList)

        // Create SCC graph (condensation graph) and topologically sort
        val sccGraph = buildSccGraph(sccs, dependencies)
        val layeredSccs = topologicalSort(sccs, sccGraph)

        // Flatten SCCs back to packages (packages within SCC are alphabetically sorted)
        val orderedPackages = layeredSccs.flatMap { scc ->
            scc.packages.sortedBy { it }
        }

        // Identify tangles (SCCs with more than one package)
        val tangles = sccs.filter { it.packages.size > 1 }

        // Identify feedback dependencies (below-diagonal deps)
        val feedbackDeps = identifyFeedbackDependencies(orderedPackages, dependencies)

        // Calculate layer quality metric
        val totalDeps = dependencies.size
        val feedbackCount = feedbackDeps.size
        val layerQuality = if (totalDeps > 0) {
            1.0 - (feedbackCount.toDouble() / totalDeps)
        } else {
            1.0
        }

        // Build layers from topologically sorted SCCs
        val layers = layeredSccs.mapIndexed { idx, scc ->
            Layer(
                packages = scc.packages,
                level = idx
            )
        }

        return PartitionResult(
            ordering = orderedPackages,
            layers = layers,
            tangles = tangles.map { scc ->
                Tangle(
                    packages = scc.packages,
                    internalDependencies = countInternalDependencies(scc, dependencies)
                )
            },
            feedbackDependencies = feedbackDeps,
            layerQuality = layerQuality
        )
    }

    /**
     * Build adjacency list from dependencies.
     */
    private fun buildAdjacencyList(
        packages: List<Package>,
        dependencies: List<PackageDependency>
    ): Map<String, List<String>> {
        val adjList = packages.associate { it.name to mutableListOf<String>() }.toMutableMap()

        dependencies.forEach { dep ->
            adjList[dep.from]?.add(dep.to)
        }

        return adjList
    }

    /**
     * Find strongly connected components using Tarjan's algorithm.
     * Returns list of SCCs, each containing one or more packages.
     */
    private fun findStronglyConnectedComponents(
        packages: List<Package>,
        adjList: Map<String, List<String>>
    ): List<Scc> {
        val index = mutableMapOf<String, Int>()
        val lowLink = mutableMapOf<String, Int>()
        val onStack = mutableSetOf<String>()
        val stack = mutableListOf<String>()
        val sccs = mutableListOf<Scc>()
        var currentIndex = 0

        fun strongConnect(v: String) {
            index[v] = currentIndex
            lowLink[v] = currentIndex
            currentIndex++
            stack.add(v)
            onStack.add(v)

            // Consider successors
            adjList[v]?.forEach { w ->
                when {
                    !index.containsKey(w) -> {
                        // Successor w has not yet been visited; recurse on it
                        strongConnect(w)
                        lowLink[v] = minOf(lowLink.getValue(v), lowLink.getValue(w))
                    }
                    onStack.contains(w) -> {
                        // Successor w is in stack and hence in the current SCC
                        lowLink[v] = minOf(lowLink.getValue(v), index.getValue(w))
                    }
                }
            }

            // If v is a root node, pop the stack and create an SCC
            if (lowLink[v] == index[v]) {
                val sccPackages = mutableListOf<String>()
                var w: String
                do {
                    w = stack.removeLast()
                    onStack.remove(w)
                    sccPackages.add(w)
                } while (w != v)

                sccs.add(Scc(packages = sccPackages))
            }
        }

        // Run Tarjan from each unvisited node
        packages.forEach { pkg ->
            if (!index.containsKey(pkg.name)) {
                strongConnect(pkg.name)
            }
        }

        return sccs
    }

    /**
     * Build SCC graph (condensation graph) where nodes are SCCs and edges are dependencies between SCCs.
     * Returns adjacency list of SCC index -> List of SCC indices it depends on.
     */
    private fun buildSccGraph(
        sccs: List<Scc>,
        dependencies: List<PackageDependency>
    ): Map<Int, List<Int>> {
        // Map package name to its SCC index
        val packageToScc = mutableMapOf<String, Int>()
        sccs.forEachIndexed { idx, scc ->
            scc.packages.forEach { pkg ->
                packageToScc[pkg] = idx
            }
        }

        // Build SCC adjacency list
        val sccAdj = sccs.indices.associateWith { mutableSetOf<Int>() }

        dependencies.forEach { dep ->
            val fromScc = packageToScc[dep.from]
            val toScc = packageToScc[dep.to]

            // Only add edge if it's between different SCCs
            if (fromScc != null && toScc != null && fromScc != toScc) {
                sccAdj[fromScc]?.add(toScc)
            }
        }

        return sccAdj.mapValues { it.value.toList() }
    }

    /**
     * Topologically sort SCCs to determine layering.
     * Returns SCCs in layer order (foundation to top).
     */
    private fun topologicalSort(
        sccs: List<Scc>,
        sccGraph: Map<Int, List<Int>>
    ): List<Scc> {
        val visited = mutableSetOf<Int>()
        val result = mutableListOf<Scc>()

        fun visit(sccIdx: Int) {
            if (sccIdx in visited) return
            visited.add(sccIdx)

            // Visit dependencies first (reverse post-order)
            sccGraph[sccIdx]?.forEach { depIdx ->
                visit(depIdx)
            }

            result.add(sccs[sccIdx])
        }

        // Visit all SCCs
        sccs.indices.forEach { visit(it) }

        return result
    }

    /**
     * Identify dependencies that go backward (below diagonal) in the given ordering.
     */
    private fun identifyFeedbackDependencies(
        ordering: List<String>,
        dependencies: List<PackageDependency>
    ): List<PackageDependency> {
        val orderMap = ordering.withIndex().associate { it.value to it.index }

        return dependencies.filter { dep ->
            val fromIdx = orderMap[dep.from] ?: return@filter false
            val toIdx = orderMap[dep.to] ?: return@filter false
            fromIdx > toIdx // Backward dependency
        }
    }

    /**
     * Count dependencies internal to an SCC.
     */
    private fun countInternalDependencies(
        scc: Scc,
        dependencies: List<PackageDependency>
    ): Int {
        val packageSet = scc.packages.toSet()
        return dependencies.count { dep ->
            dep.from in packageSet && dep.to in packageSet
        }
    }
}

/**
 * Strongly Connected Component - a set of packages that form a cycle.
 */
data class Scc(
    val packages: List<String>
)

/**
 * Result of partitioning analysis.
 */
@Serializable
data class PartitionResult(
    val ordering: List<String>, // Package names in layered order
    val layers: List<Layer>, // Packages grouped by layer
    val tangles: List<Tangle>, // Detected cycles (SCCs with >1 package)
    val feedbackDependencies: List<PackageDependency>, // Below-diagonal dependencies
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
