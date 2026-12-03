package com.github.chriskn.jarlens.analysis.structure

/**
 * The strongly connected components of a directed graph given as an adjacency list that names every node as a key.
 * Iterative Tarjan algorithm (no recursion, so deep class graphs cannot overflow the stack). The order of the
 * components follows the order of the keys and of the successors.
 */
internal class TarjanScc(private val graph: Map<String, List<String>>) {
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
