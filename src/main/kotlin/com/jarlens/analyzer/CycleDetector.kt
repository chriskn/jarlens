package com.jarlens.analyzer

import com.jarlens.model.PackageDependency
import com.jarlens.model.graph.ClassNode
import com.jarlens.model.graph.CodeEdge
import com.jarlens.model.graph.CodeNode
import com.jarlens.model.graph.PackageNode
import org.jgrapht.Graph

class CycleDetector {
    /**
     * Detect the cycles of a dependency graph.
     *
     * The graph is split into strongly connected components (tangles). For every edge inside a
     * tangle, the shortest cycle through that edge is reported. Every cyclic edge and every node
     * of a tangle therefore appears in at least one cycle, and the result does not depend on the
     * order of [dependencies]. Self-loops are reported as `[A, A]`.
     *
     * @param dependencies List of package-to-package (or class-to-class) dependencies
     * @return Distinct cycles as closed paths starting at their lexicographically smallest node
     *         (e.g. `[A, B, A]`), shortest first
     */
    fun detectCycles(dependencies: List<PackageDependency>): List<List<String>> =
        cyclesOf(dependencies.map { it.from to it.to })

    /** The cycles of a view of the code graph ([com.jarlens.model.graph.CodeGraph.packageGraph] or the class view). */
    fun detectCycles(view: Graph<CodeNode, CodeEdge>): List<List<String>> =
        cyclesOf(view.edgeSet().map { nameOf(view.getEdgeSource(it)) to nameOf(view.getEdgeTarget(it)) })

    private fun nameOf(node: CodeNode): String = when (node) {
        is PackageNode -> node.name
        is ClassNode -> node.name
    }

    private fun cyclesOf(edges: List<Pair<String, String>>): List<List<String>> {
        val graph = buildAdjacencyList(edges)
        val cycles = mutableSetOf<List<String>>()

        graph.forEach { (node, targets) ->
            if (node in targets) cycles.add(listOf(node, node))
        }
        TarjanScc(graph).components()
            .filter { it.size > 1 }
            .forEach { component -> cycles.addAll(shortestCyclesThroughEdges(graph, component)) }

        return cycles.sortedWith(compareBy<List<String>> { it.size }.thenBy { it.joinToString("\u0000") })
    }

    /** Adjacency list with sorted, distinct successors so that traversal order is deterministic. */
    private fun buildAdjacencyList(edges: List<Pair<String, String>>): Map<String, List<String>> {
        val graph = sortedMapOf<String, MutableSet<String>>()
        edges.forEach { (from, to) ->
            graph.getOrPut(from) { sortedSetOf() }.add(to)
            graph.getOrPut(to) { sortedSetOf() }
        }
        return graph.mapValues { (_, targets) -> targets.toList() }
    }

    /**
     * For each node `v` of the component, one BFS (restricted to the component) yields the shortest
     * paths `v -> ... -> u`; each edge `u -> v` closes such a path into the cycle `u, v, ..., u`.
     */
    private fun shortestCyclesThroughEdges(
        graph: Map<String, List<String>>,
        component: Set<String>
    ): List<List<String>> {
        val nodes = component.sorted()
        val indexOf = nodes.withIndex().associate { (index, node) -> node to index }
        val successors = nodes.map { node ->
            graph.getValue(node).mapNotNull { indexOf[it] }.filter { it != indexOf.getValue(node) }.toIntArray()
        }
        val predecessors = Array(nodes.size) { mutableListOf<Int>() }
        successors.forEachIndexed { from, targets -> targets.forEach { to -> predecessors[to].add(from) } }

        val cycles = mutableListOf<List<String>>()
        nodes.indices.forEach { start ->
            val parent = breadthFirstParents(successors, start)
            predecessors[start].forEach { last ->
                val path = pathFromParents(parent, start, last).map { nodes[it] }
                cycles.add(normalize(listOf(nodes[last]) + path))
            }
        }
        return cycles
    }

    /** BFS from [start]; returns the parent of each reached node (-1 if unreached, start is its own parent). */
    private fun breadthFirstParents(successors: List<IntArray>, start: Int): IntArray {
        val parent = IntArray(successors.size) { UNREACHED }
        parent[start] = start
        val queue = ArrayDeque<Int>().apply { addLast(start) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            successors[node].forEach { next ->
                if (parent[next] == UNREACHED) {
                    parent[next] = node
                    queue.addLast(next)
                }
            }
        }
        return parent
    }

    /** Path `start -> ... -> end` reconstructed from BFS parents. */
    private fun pathFromParents(parent: IntArray, start: Int, end: Int): List<Int> {
        val reversed = mutableListOf(end)
        var current = end
        while (current != start) {
            current = parent[current]
            reversed.add(current)
        }
        return reversed.asReversed()
    }

    /** Rotates a closed path to start at its smallest node and closes it with that node. */
    private fun normalize(cycle: List<String>): List<String> {
        val path = cycle.dropLast(1)
        val minIndex = path.withIndex().minByOrNull { it.value }?.index ?: 0
        val rotated = path.drop(minIndex) + path.take(minIndex)
        return rotated + rotated.first()
    }

    /** Iterative Tarjan algorithm (no recursion, so deep class graphs cannot overflow the stack). */
    private class TarjanScc(private val graph: Map<String, List<String>>) {
        private val index = HashMap<String, Int>()
        private val lowLink = HashMap<String, Int>()
        private val onStack = HashSet<String>()
        private val stack = ArrayDeque<String>()
        private val work = ArrayDeque<Pair<String, Iterator<String>>>()
        private val result = mutableListOf<Set<String>>()

        fun components(): List<Set<String>> {
            graph.keys.forEach { root ->
                if (root !in index) {
                    open(root)
                    while (work.isNotEmpty()) step()
                }
            }
            return result
        }

        private fun open(node: String) {
            index[node] = index.size
            lowLink[node] = index.getValue(node)
            stack.addLast(node)
            onStack.add(node)
            work.addLast(node to graph.getValue(node).iterator())
        }

        private fun step() {
            val (node, successors) = work.last()
            if (successors.hasNext()) {
                val next = successors.next()
                when {
                    next !in index -> open(next)
                    next in onStack -> lowLink[node] = minOf(lowLink.getValue(node), index.getValue(next))
                }
                return
            }
            work.removeLast()
            work.lastOrNull()?.let { (caller, _) ->
                lowLink[caller] = minOf(lowLink.getValue(caller), lowLink.getValue(node))
            }
            if (lowLink.getValue(node) == index.getValue(node)) {
                result.add(popComponent(node))
            }
        }

        private fun popComponent(root: String): Set<String> {
            val component = mutableSetOf<String>()
            do {
                val member = stack.removeLast()
                onStack.remove(member)
                component.add(member)
            } while (member != root)
            return component
        }
    }

    private companion object {
        const val UNREACHED = -1
    }
}

/**
 * Number of cycles each node belongs to. Cycles are closed paths (`[A, B, A]`),
 * so each cycle counts once per distinct node.
 */
fun cycleMembershipCounts(cycles: List<List<String>>): Map<String, Int> =
    cycles.flatMap { it.toSet() }.groupingBy { it }.eachCount()
