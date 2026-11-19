package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.MetricMetadata
import com.jarlens.model.MetricValues
import com.jarlens.model.Package
import com.jarlens.model.graph.CodeGraph
import kotlinx.serialization.Serializable
import java.util.*

/**
 * Graph data structures for Cytoscape visualization.
 * All classes are @Serializable for JSON embedding in HTML reports.
 */

private const val TOP_COUPLED_COUNT = 5
private const val TOP_COUPLED_SIZE = 30
private const val DEFAULT_NODE_SIZE = 20
private const val CYCLE_EDGE_WIDTH = 3
private const val MAX_NODES_TARGET = 500
private const val MAX_CLASSES_PER_PACKAGE = 20
private const val EDGE_COUNT_THRESHOLD = 1000

// Dependency type priorities (lower number = higher priority)
private const val INHERITANCE_PRIORITY = 0
private const val COMPOSITION_PRIORITY = 1
private const val ANNOTATION_PRIORITY = 2
private const val DEPENDENCY_PRIORITY = 3
private const val UNKNOWN_PRIORITY = 4

@Serializable
data class GraphNode(
    val id: String, // Unique identifier (package name or class name)
    val label: String, // Display label (short name - last segment after dot)
    val coupling: Int, // Total coupling (Ca + Ce) for filtering
    val color: String? = null, // Custom color (null for default, "#ff6b6b" for top coupled)
    val size: Int? = null, // Custom size (null for default, 30 for top coupled, 20 otherwise)
    val title: String? = null, // Tooltip text showing full name and metrics
    val group: String? = null, // Package name for clustering classes (null for package nodes)
    val level: Int? = null, // Hierarchy level: 0 for packages, 1 for classes
    val parent: String? = null // Parent node ID for Cytoscape compound nodes (classes have package as parent)
)

@Serializable
data class EdgeColor(
    val color: String // Color value (e.g., "#e74c3c" for red cycle edges)
)

@Serializable
data class GraphEdge(
    val from: String, // Source node ID
    val to: String, // Target node ID
    val label: String? = null, // Edge label (e.g., dependency count)
    val color: EdgeColor? = null, // Custom color object (null for default)
    val width: Int? = null, // Custom width (null for default, 3 for cycle edges)
    val dependencyType: String? = null // Dependency type (INHERITANCE, COMPOSITION, DEPENDENCY, ANNOTATION)
)

@Serializable
data class GraphData(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val metadata: GraphMetadata? = null
)

@Serializable
data class GraphMetadata(
    val isLimited: Boolean,
    val limitReason: String? = null,
    val originalNodeCount: Int? = null,
    val originalEdgeCount: Int? = null
)

/**
 * Build package-level dependency graph.
 *
 * - Nodes represent packages
 * - Top 5 most coupled packages are highlighted with distinct color and larger size
 * - Edges represent package dependencies
 * - Cycle edges are marked with red color and thicker width
 */
fun buildPackageLevelGraph(result: AnalysisResult.Success): GraphData {
    // Sort packages by total coupling (Ca + Ce) descending
    val sortedByCoupling = result.packages.sortedByDescending { pkg ->
        result.valuesOf(pkg).int(MetricMetadata.TOTAL_COUPLING_PKG)
    }
    val topCoupledIds = sortedByCoupling.take(TOP_COUPLED_COUNT).map { it.name }.toSet()

    // Build cycle pairs set for O(1) lookup
    val cyclePairs = result.cycles.flatMap { cycle ->
        cycle.zipWithNext() + (cycle.last() to cycle.first())
    }.toSet()

    // Build nodes for all packages
    val nodes = result.packages.map { pkg ->
        val ca = result.valuesOf(pkg).int(MetricMetadata.AFFERENT_COUPLING_PKG)
        val ce = result.valuesOf(pkg).int(MetricMetadata.EFFERENT_COUPLING_PKG)
        val totalCoupling = ca + ce
        val isTopCoupled = pkg.name in topCoupledIds

        GraphNode(
            id = pkg.name,
            label = pkg.name,
            coupling = totalCoupling,
            color = if (isTopCoupled) "#ff6b6b" else null,
            size = if (isTopCoupled) TOP_COUPLED_SIZE else DEFAULT_NODE_SIZE,
            title = "Ca: $ca, Ce: $ce, I: ${formatInstability(result.valuesOf(pkg)[MetricMetadata.INSTABILITY_PKG])}"
        )
    }

    // Build edges from the package edges of the code graph
    val edges = result.graph.packageDependencies().map { dep ->
        val isCycle = (dep.from to dep.to) in cyclePairs

        GraphEdge(
            from = dep.from,
            to = dep.to,
            label = dep.classCount.toString(),
            color = if (isCycle) EdgeColor("#9b59b6") else null,
            width = if (isCycle) CYCLE_EDGE_WIDTH else null
        )
    }

    return GraphData(nodes, edges)
}

/**
 * Build class-level dependency graph for a single package.
 *
 * - Nodes represent classes within the package
 * - Edges show intra-package dependencies only
 */
fun buildClassLevelGraph(pkg: Package, graph: CodeGraph, classValues: Map<String, MetricValues>): GraphData {
    val classNamesInPackage = pkg.classes.map { it.name }.toSet()

    // Build nodes for all classes
    val nodes = pkg.classes.map { cls ->
        val ca = classValues.getValue(cls.name).int(MetricMetadata.AFFERENT_COUPLING_CLASS)
        val ce = classValues.getValue(cls.name).int(MetricMetadata.EFFERENT_COUPLING_CLASS)
        val totalCoupling = ca + ce

        GraphNode(
            id = cls.name,
            label = extractShortName(cls.name),
            coupling = totalCoupling,
            color = null,
            size = 20,
            title = "${cls.name}\nCa: $ca, Ce: $ce, I: ${formatInstability(
                classValues.getValue(cls.name)[MetricMetadata.INSTABILITY_CLASS]
            )}"
        )
    }

    // Build edges - only intra-package dependencies
    // Group by (from, to, type) to preserve dependency type with highest priority
    val edgeGroups = pkg.classes.flatMap { cls ->
        graph.dependenciesOf(cls.name)
            .filterKeys { to -> to in classNamesInPackage }
            .map { (to, type) -> Triple(cls.name, to, type.name) }
    }.groupBy { (from, to, _) -> from to to }

    val edges = edgeGroups.map { (fromTo, triples) ->
        val (from, to) = fromTo
        val count = triples.size
        // Pick the dependency type with highest priority
        val depType = triples.map { it.third }.minByOrNull { typeStr ->
            when (typeStr) {
                "INHERITANCE" -> INHERITANCE_PRIORITY
                "COMPOSITION" -> COMPOSITION_PRIORITY
                "ANNOTATION" -> ANNOTATION_PRIORITY
                "DEPENDENCY" -> DEPENDENCY_PRIORITY
                else -> UNKNOWN_PRIORITY
            }
        }

        GraphEdge(
            from = from,
            to = to,
            label = count.toString(),
            color = null,
            width = null,
            dependencyType = depType
        )
    }

    return GraphData(nodes, edges)
}

/**
 * Build class-level graphs for all packages.
 * Returns map of packageName to GraphData.
 */
fun buildClassLevelGraphsMap(result: AnalysisResult.Success): Map<String, GraphData> {
    return result.packages.associate { pkg ->
        pkg.name to buildClassLevelGraph(pkg, result.graph, result.classValues)
    }
}

/**
 * Build unified hierarchical graph with both packages and classes.
 *
 * - Package nodes at level 0 (no group - they are cluster containers)
 * - Class nodes at level 1 (grouped by package name for clustering)
 * - Package-level edges show inter-package dependencies
 * - Class-level edges show all class dependencies (both intra and inter-package)
 */
@Suppress("LongMethod", "CyclomaticComplexMethod") // Complex graph building logic - naturally verbose
fun buildUnifiedHierarchicalGraph(result: AnalysisResult.Success): GraphData {
    val sortedByCoupling = result.packages.sortedByDescending { pkg ->
        result.valuesOf(pkg).int(MetricMetadata.TOTAL_COUPLING_PKG)
    }

    // First, estimate total edge count to decide if we need limiting
    val totalEdgeCount = result.graph.packageDependencies().size +
        result.packages.sumOf { pkg -> pkg.classes.sumOf { result.graph.dependenciesOf(it.name).size } }

    val needsLimiting = totalEdgeCount > EDGE_COUNT_THRESHOLD
    val originalNodeCount = result.packages.size + result.packages.sumOf { it.classes.size }

    // Smart package selection to reach ~1000 nodes
    val selectedPackages = if (needsLimiting) {
        val packages = mutableListOf<Package>()
        var nodeCount = 0

        for (pkg in sortedByCoupling) {
            val classCount = minOf(pkg.classes.size, MAX_CLASSES_PER_PACKAGE)
            val pkgNodeCount = 1 + classCount // 1 package node + its classes

            if (nodeCount + pkgNodeCount > MAX_NODES_TARGET && packages.isNotEmpty()) {
                break
            }

            packages.add(pkg)
            nodeCount += pkgNodeCount
        }
        packages
    } else {
        sortedByCoupling
    }

    val topPackageNames = selectedPackages.map { it.name }.toSet()
    val topCoupledPackageIds = sortedByCoupling.take(TOP_COUPLED_COUNT).map { it.name }.toSet()

    val allNodes = mutableListOf<GraphNode>()
    val allEdges = mutableListOf<GraphEdge>()

    // Add package nodes (level 0, no group)
    selectedPackages.forEach { pkg ->
        val ca = result.valuesOf(pkg).int(MetricMetadata.AFFERENT_COUPLING_PKG)
        val ce = result.valuesOf(pkg).int(MetricMetadata.EFFERENT_COUPLING_PKG)
        val totalCoupling = ca + ce
        val isTopCoupled = pkg.name in topCoupledPackageIds

        allNodes.add(
            GraphNode(
                id = pkg.name,
                label = pkg.name,
                coupling = totalCoupling,
                color = if (isTopCoupled) "#ff6b6b" else null,
                size = if (isTopCoupled) TOP_COUPLED_SIZE else DEFAULT_NODE_SIZE,
                title = "Ca: $ca, Ce: $ce, I: ${formatInstability(
                    result.valuesOf(pkg)[MetricMetadata.INSTABILITY_PKG]
                )}",
                group = null,
                level = 0
            )
        )
    }

    // Add class nodes (level 1) - limit to top 50 classes per package if needed
    selectedPackages.forEach { pkg ->
        val classesToInclude = if (needsLimiting && pkg.classes.size > MAX_CLASSES_PER_PACKAGE) {
            pkg.classes.sortedByDescending {
                result.valuesOf(it).int(MetricMetadata.TOTAL_COUPLING_CLASS)
            }
                .take(MAX_CLASSES_PER_PACKAGE)
        } else {
            pkg.classes
        }

        classesToInclude.forEach { cls ->
            val ca = result.valuesOf(cls).int(MetricMetadata.AFFERENT_COUPLING_CLASS)
            val ce = result.valuesOf(cls).int(MetricMetadata.EFFERENT_COUPLING_CLASS)
            val totalCoupling = ca + ce

            allNodes.add(
                GraphNode(
                    id = cls.name,
                    label = extractShortName(cls.name),
                    coupling = totalCoupling,
                    color = null,
                    size = 15,
                    title = "${cls.name}\nCa: $ca, Ce: $ce, I: ${formatInstability(
                        result.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS]
                    )}",
                    group = pkg.name,
                    level = 1,
                    parent = pkg.name
                )
            )
        }
    }

    // Build cycle pairs set for O(1) lookup
    val cyclePairs = result.cycles.flatMap { cycle ->
        cycle.zipWithNext() + (cycle.last() to cycle.first())
    }.toSet()

    // Add package-level edges (inter-package dependencies) - only between top packages
    result.graph.packageDependencies()
        .filter { dep -> dep.from in topPackageNames && dep.to in topPackageNames }
        .forEach { dep ->
            val isCycle = (dep.from to dep.to) in cyclePairs

            allEdges.add(
                GraphEdge(
                    from = dep.from,
                    to = dep.to,
                    label = dep.classCount.toString(),
                    color = if (isCycle) EdgeColor("#9b59b6") else null,
                    width = if (isCycle) CYCLE_EDGE_WIDTH else null
                )
            )
        }

    // Build set of all class names actually in the graph
    val validClassNames = allNodes.filter { it.level == 1 }.map { it.id }.toSet()

    // Build map of class name to package name for quick lookup
    val classToPackage = mutableMapOf<String, String>()
    selectedPackages.forEach { pkg ->
        pkg.classes.forEach { cls ->
            classToPackage[cls.name] = pkg.name
        }
    }

    // Add class-level edges (all class dependencies) - only between classes in graph
    // Group by (from, to, type) to preserve dependency type with highest priority
    val classEdgeGroups = selectedPackages.flatMap { pkg ->
        val classesToInclude = if (needsLimiting && pkg.classes.size > MAX_CLASSES_PER_PACKAGE) {
            pkg.classes.sortedByDescending {
                result.valuesOf(it).int(MetricMetadata.TOTAL_COUPLING_CLASS)
            }
                .take(MAX_CLASSES_PER_PACKAGE)
        } else {
            pkg.classes
        }

        classesToInclude.flatMap { cls ->
            result.graph.dependenciesOf(cls.name)
                .filterKeys { to -> to in validClassNames } // Only edges to classes in graph
                .map { (to, type) ->
                    Triple(cls.name, to, type.name)
                }
        }
    }.groupBy { (from, to, _) -> from to to }

    classEdgeGroups.forEach { (fromTo, triples) ->
        val (from, to) = fromTo
        val count = triples.size
        // Pick the dependency type with highest priority
        val depType = triples.map { it.third }.minByOrNull { typeStr ->
            when (typeStr) {
                "INHERITANCE" -> INHERITANCE_PRIORITY
                "COMPOSITION" -> COMPOSITION_PRIORITY
                "ANNOTATION" -> ANNOTATION_PRIORITY
                "DEPENDENCY" -> DEPENDENCY_PRIORITY
                else -> UNKNOWN_PRIORITY
            }
        }

        // Check if this class-level edge crosses packages and contributes to a package cycle
        val fromPackage = classToPackage[from]
        val toPackage = classToPackage[to]
        val crossesPackages = fromPackage != null && toPackage != null && fromPackage != toPackage
        val isPackageCycleDep = crossesPackages && (fromPackage to toPackage) in cyclePairs

        allEdges.add(
            GraphEdge(
                from = from,
                to = to,
                label = count.toString(),
                color = if (isPackageCycleDep) EdgeColor("#9b59b6") else null,
                width = if (isPackageCycleDep) CYCLE_EDGE_WIDTH else null,
                dependencyType = depType
            )
        )
    }

    // Build metadata if graph was limited
    val metadata = if (needsLimiting) {
        GraphMetadata(
            isLimited = true,
            limitReason = "Graph limited to ~${allNodes.size} most coupled nodes " +
                "(${selectedPackages.size} packages, max $MAX_CLASSES_PER_PACKAGE classes per package) " +
                "for performance. Original: $originalNodeCount nodes, $totalEdgeCount edges.",
            originalNodeCount = originalNodeCount,
            originalEdgeCount = totalEdgeCount
        )
    } else {
        null
    }

    return GraphData(allNodes, allEdges, metadata)
}

/**
 * Extract short name from fully qualified name (last segment after dot).
 */
private fun extractShortName(fqn: String): String {
    return fqn.substringAfterLast('.')
}

/**
 * Format instability value for display.
 * Returns "N/A" if NaN, otherwise formats to 3 decimal places using US locale.
 */
private fun formatInstability(value: Double): String {
    return if (value.isNaN()) {
        "N/A"
    } else {
        String.format(Locale.US, "%.3f", value)
    }
}
