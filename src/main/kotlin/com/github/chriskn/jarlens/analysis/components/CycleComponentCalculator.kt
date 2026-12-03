package com.github.chriskn.jarlens.analysis.components

import com.github.chriskn.jarlens.analysis.structure.TarjanScc
import com.github.chriskn.jarlens.analysis.structure.cycleMembershipCounts
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.CycleBackEdge
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleHub
import com.github.chriskn.jarlens.model.structure.CycleLevel

/**
 * The Components step: the tangles of the package graph and of the class graph, from the cycles and the metric values
 * of the earlier stages. A tangle is a strongly connected component of two or more nodes.
 */
internal object CycleComponentCalculator {
    // Limits of one tangle's listing: the 5 members that lie on most cycle paths (the hubs) and the first 10 back-edges
    // (the dependencies to cut first); `backEdgeTotal` still holds the number of all back-edges, `members` all nodes
    private const val MAX_HUBS = 5
    private const val MAX_BACK_EDGES = 10
    private val UNKNOWN = Stats(0, 0, Double.NaN)

    /** A dependency between two nodes; [references] is the number of class dependencies it stands for. */
    data class Edge(val from: String, val to: String, val references: Int)

    /** What the hubs and the back-edge order need to know of a node; [instability] is NaN when undefined. */
    data class Stats(val ca: Int, val ce: Int, val instability: Double)

    fun calculate(
        graph: CodeGraph,
        packageCycles: List<List<String>>,
        classCycles: List<List<String>>,
        packageValues: Map<String, MetricValues>,
        classValues: Map<String, MetricValues>
    ): CycleComponents {
        val packageEdges = graph.packageDependencies().map { Edge(it.from, it.to, it.classCount) }
        val classEdges = graph.classes().flatMap { cls ->
            graph.dependenciesOf(cls).keys.map { Edge(cls.name, it.name, 1) }
        }
        return CycleComponents(
            packages = components(
                level = CycleLevel.PACKAGE,
                edges = packageEdges,
                cycles = packageCycles,
                stats = { name -> packageValues[name]?.let(::packageStats) ?: UNKNOWN },
                parentChildOnly = ::parentChildPackages
            ),
            classes = components(
                level = CycleLevel.CLASS,
                edges = classEdges,
                cycles = classCycles,
                stats = { name -> classValues[name]?.let(::classStats) ?: UNKNOWN },
                parentChildOnly = { members, _ -> sameTopLevelClass(members, graph) }
            )
        )
    }

    /**
     * The components of the graph given by [edges] (self-loops are ignored), largest first, then by first member.
     * [cycles] are the reported cycles (closed paths); [parentChildOnly] judges the sorted members of a component and
     * the edges inside it.
     */
    fun components(
        level: CycleLevel,
        edges: List<Edge>,
        cycles: List<List<String>>,
        stats: (String) -> Stats,
        parentChildOnly: (List<String>, List<Edge>) -> Boolean
    ): List<CycleComponent> {
        val arcs = edges.filter { it.from != it.to }.distinctBy { it.from to it.to }
        val adjacency = sortedMapOf<String, MutableSet<String>>()
        arcs.forEach { arc ->
            adjacency.getOrPut(arc.from) { sortedSetOf() }.add(arc.to)
            adjacency.getOrPut(arc.to) { sortedSetOf() }
        }
        val tangles = TarjanScc(adjacency.mapValues { (_, targets) -> targets.toList() }).components()
            .filter { it.size > 1 }
            .map { it.sorted() }
            .sortedWith(compareBy<List<String>> { -it.size }.thenBy { it.first() })

        val tangleOf = tangles.withIndex().flatMap { (index, members) -> members.map { it to index } }.toMap()
        val pathsPerTangle = IntArray(tangles.size)
        cycles.filter { it.toSet().size > 1 }.forEach { cycle -> tangleOf[cycle.first()]?.let { pathsPerTangle[it]++ } }
        val inCycles = cycleMembershipCounts(cycles)

        return tangles.mapIndexed { index, members ->
            val inside = members.toSet()
            val arcsInside = arcs.filter { it.from in inside && it.to in inside }
            val backEdges = backEdges(members, arcsInside, stats)
            CycleComponent(
                id = "%s_%03d".format(level.idPrefix, index + 1),
                level = level,
                members = members,
                paths = pathsPerTangle[index],
                parentChildOnly = parentChildOnly(members, arcsInside),
                hubs = hubs(members, inCycles, stats),
                backEdges = backEdges.take(MAX_BACK_EDGES),
                backEdgeTotal = backEdges.size
            )
        }
    }

    private fun hubs(members: List<String>, inCycles: Map<String, Int>, stats: (String) -> Stats): List<CycleHub> =
        members.sortedWith(compareBy<String> { -(inCycles[it] ?: 0) }.thenBy { it })
            .take(MAX_HUBS)
            .map { CycleHub(it, inCycles[it] ?: 0, stats(it).ca, stats(it).ce) }

    /**
     * The dependencies to cut first: the arcs that point backwards in a greedy feedback-arc-set order (Eades, Lin and
     * Smyth), those against the instability direction first (a stable node depending on a less stable one), then
     * those holding the fewest class dependencies. All of them, in that order; the caller lists the first
     * [MAX_BACK_EDGES].
     */
    private fun backEdges(members: List<String>, arcs: List<Edge>, stats: (String) -> Stats): List<CycleBackEdge> {
        val instability = members.associateWith { stats(it).instability }
        val position = FeedbackOrder(
            members,
            arcs,
            instability
        ).order().withIndex().associate { (i, name) -> name to i }
        fun against(arc: Edge): Boolean {
            val from = instability.getValue(arc.from)
            val to = instability.getValue(arc.to)
            return !from.isNaN() && !to.isNaN() && from < to
        }
        return arcs.filter { position.getValue(it.from) > position.getValue(it.to) }
            .sortedWith(
                compareBy<Edge> { if (against(it)) 0 else 1 }
                    .thenBy { it.references }
                    .thenBy { it.from }
                    .thenBy { it.to }
            )
            .map { CycleBackEdge(it.from, it.to, it.references) }
    }

    private fun packageStats(values: MetricValues) = Stats(
        values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
        values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
        values[MetricMetadata.INSTABILITY_PKG]
    )

    private fun classStats(values: MetricValues) = Stats(
        values.int(MetricMetadata.AFFERENT_COUPLING_CLASS),
        values.int(MetricMetadata.EFFERENT_COUPLING_CLASS),
        values[MetricMetadata.INSTABILITY_CLASS]
    )

    /**
     * A hub package with its direct sub-packages, the smallest case being a package and one direct sub-package: one
     * member is the direct parent of every other member, and every dependency inside the tangle touches it, so there
     * is no dependency between two children. Cutting it is one remedy (move what the children share out of the
     * parent), whatever the number of children.
     */
    fun parentChildPackages(members: List<String>, arcs: List<Edge>): Boolean {
        val hub = members.singleOrNull { candidate -> members.all { it == candidate || isDirectParent(candidate, it) } }
        return hub != null && arcs.all { it.from == hub || it.to == hub }
    }

    private fun isDirectParent(parent: String, child: String) = child.substringBeforeLast('.', "") == parent

    /** All classes belong to one top-level class: the outer class and the classes nested in it, at any depth. */
    fun sameTopLevelClass(members: List<String>, graph: CodeGraph): Boolean =
        members.map { graph.outermostClassName(it) }.distinct().size == 1
}

/**
 * Orders [members] so that few arcs point backwards (greedy feedback arc set of Eades, Lin and Smyth): sinks go to the
 * end, sources to the front, otherwise the node with the largest out-degree minus in-degree goes to the front. Ties:
 * the more unstable node first (an undefined instability last), then the name, so the order does not depend on the
 * order of [arcs].
 */
private class FeedbackOrder(
    private val members: List<String>,
    arcs: List<CycleComponentCalculator.Edge>,
    private val instability: Map<String, Double>
) {
    private val successors = Array(members.size) { mutableListOf<Int>() }
    private val predecessors = Array(members.size) { mutableListOf<Int>() }
    private val outDegree: IntArray
    private val inDegree: IntArray
    private val removed = BooleanArray(members.size)
    private val front = mutableListOf<Int>()
    private val back = mutableListOf<Int>()
    private var remaining = members.size

    init {
        val index = members.withIndex().associate { (i, name) -> name to i }
        arcs.forEach { arc ->
            successors[index.getValue(arc.from)].add(index.getValue(arc.to))
            predecessors[index.getValue(arc.to)].add(index.getValue(arc.from))
        }
        outDegree = IntArray(members.size) { successors[it].size }
        inDegree = IntArray(members.size) { predecessors[it].size }
    }

    fun order(): List<String> {
        while (remaining > 0) {
            while (takeSinksAndSources()) continue
            if (remaining > 0) {
                val next = members.indices.filter { !removed[it] }
                    .maxWith(compareBy<Int> { outDegree[it] - inDegree[it] }.thenBy { unstable(it) }.thenBy { -it })
                remove(next)
                front.add(next)
            }
        }
        return (front + back.reversed()).map { members[it] }
    }

    /** Moves every sink to the end and every source to the front; true if it moved any. */
    private fun takeSinksAndSources(): Boolean {
        val sinks = members.indices.filter { !removed[it] && outDegree[it] == 0 }
        sinks.forEach {
            remove(it)
            back.add(it)
        }
        val sources = members.indices.filter { !removed[it] && inDegree[it] == 0 }
        sources.forEach {
            remove(it)
            front.add(it)
        }
        return sinks.isNotEmpty() || sources.isNotEmpty()
    }

    private fun remove(node: Int) {
        removed[node] = true
        remaining--
        successors[node].forEach { inDegree[it]-- }
        predecessors[node].forEach { outDegree[it]-- }
    }

    private fun unstable(node: Int): Double = instability.getValue(members[node]).let { if (it.isNaN()) -1.0 else it }
}
