package com.github.chriskn.jarlens.export.report

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A layered layout of one level of the package tree (D4): what depends on something stands above it. Cycles are
 * broken at the edges that close a path (they are drawn, but do not count for the layer); the order inside a layer
 * follows the neighbours (barycenter sweeps); a layer wider than a row is folded into rows. No dependency, no
 * randomness: the same level gives the same picture on every run.
 */
internal object LayeredLayout {
    const val NODE_WIDTH = 160.0
    const val NODE_HEIGHT = 48.0

    /** A package box has three lines of label: its name, its classes and its sub-packages. */
    const val PACKAGE_HEIGHT = 84.0
    private const val GAP_X = 40.0
    private const val GAP_Y = 70.0
    private const val SWEEPS = 8
    private const val MIN_PER_ROW = 6

    class Point(val x: Double, val y: Double)

    /** Centres of the nodes around the centre of the picture, and the size of the picture. */
    class Result(val positions: Map<String, Point>, val width: Double, val height: Double)

    /**
     * [edges] go from the node that depends on another to that one; unknown nodes and self loops are ignored. A node
     * is [NODE_WIDTH] wide unless [widths] gives its own, and [nodeHeight] high.
     */
    fun layout(
        ids: List<String>,
        edges: List<Pair<String, String>>,
        widths: Map<String, Double> = emptyMap(),
        nodeHeight: Double = NODE_HEIGHT
    ): Result {
        if (ids.isEmpty()) return Result(emptyMap(), 0.0, 0.0)
        val index = ids.withIndex().associate { (i, id) -> id to i }
        val out = List(ids.size) { mutableSetOf<Int>() }
        edges.forEach { (from, to) ->
            val a = index[from]
            val b = index[to]
            if (a != null && b != null && a != b) out[a].add(b)
        }
        val layers = layers(out)
        val rows = order(layers, out)
        return place(ids, rows, widths, nodeHeight)
    }

    /** Longest path from the top over the edges that are no back edges of a depth-first walk. */
    private fun layers(out: List<Set<Int>>): List<List<Int>> {
        val back = backEdges(out)
        val incoming = IntArray(out.size)
        out.forEachIndexed { a, targets -> targets.forEach { b -> if (a to b !in back) incoming[b]++ } }
        val layer = IntArray(out.size)
        val queue = ArrayDeque(out.indices.filter { incoming[it] == 0 })
        while (queue.isNotEmpty()) {
            val a = queue.removeFirst()
            out[a].filter { a to it !in back }.forEach { b ->
                layer[b] = max(layer[b], layer[a] + 1)
                if (--incoming[b] == 0) queue.addLast(b)
            }
        }
        return out.indices.groupBy { layer[it] }.toSortedMap().values.toList()
    }

    private fun backEdges(out: List<Set<Int>>): Set<Pair<Int, Int>> {
        val state = IntArray(out.size) // 0 new, 1 on the path, 2 done
        val back = mutableSetOf<Pair<Int, Int>>()
        for (start in out.indices) {
            if (state[start] != 0) continue
            val stack = ArrayDeque<Pair<Int, Iterator<Int>>>()
            state[start] = 1
            stack.addLast(start to out[start].sorted().iterator())
            while (stack.isNotEmpty()) {
                val (node, targets) = stack.last()
                if (!targets.hasNext()) {
                    state[node] = 2
                    stack.removeLast()
                    continue
                }
                val next = targets.next()
                when (state[next]) {
                    0 -> {
                        state[next] = 1
                        stack.addLast(next to out[next].sorted().iterator())
                    }
                    1 -> back.add(node to next)
                }
            }
        }
        return back
    }

    /** Orders every layer by the average place of its neighbours, down and up in turn; returns the rows. */
    private fun order(layers: List<List<Int>>, out: List<Set<Int>>): List<List<Int>> {
        val neighbours = List(out.size) { mutableSetOf<Int>() }
        out.forEachIndexed { a, targets ->
            targets.forEach { b ->
                neighbours[a].add(b)
                neighbours[b].add(a)
            }
        }
        val layerOf = IntArray(out.size)
        layers.forEachIndexed { l, nodes -> nodes.forEach { layerOf[it] = l } }
        val ordered = layers.map { it.sorted() }.toMutableList()
        val place = DoubleArray(out.size)

        fun refresh(l: Int) = ordered[l].forEachIndexed { i, node ->
            place[node] = i.toDouble() / max(1, ordered[l].size - 1)
        }

        ordered.indices.forEach(::refresh)
        repeat(SWEEPS) { sweep ->
            val down = sweep % 2 == 0
            val sequence = if (down) ordered.indices else ordered.indices.reversed()
            for (l in sequence) {
                val key = ordered[l].associateWith { node ->
                    val near = neighbours[node].filter { if (down) layerOf[it] < l else layerOf[it] > l }
                    if (near.isEmpty()) place[node] else near.map { place[it] }.average()
                }
                ordered[l] = ordered[l].sortedBy { key.getValue(it) }
                refresh(l)
            }
        }
        val perRow = max(MIN_PER_ROW, ceil(sqrt(out.size * 2.0)).toInt())
        val rows = ordered.flatMap { it.chunked(perRow) }
        return if (rows.size > perRow) pack(rows, perRow) else rows
    }

    /**
     * A long chain (a cycle-ridden level gives one node per layer) would stand as a tower: neighbouring rows are
     * joined while they fit one row, so the picture is about as wide as it is high.
     */
    private fun pack(rows: List<List<Int>>, perRow: Int): List<List<Int>> {
        val packed = mutableListOf<List<Int>>()
        rows.forEach { row ->
            val last = packed.lastOrNull()
            if (last != null && last.size + row.size <= perRow) {
                packed[packed.size - 1] = last + row
            } else {
                packed.add(row)
            }
        }
        return packed
    }

    private fun place(
        ids: List<String>,
        rows: List<List<Int>>,
        widths: Map<String, Double>,
        nodeHeight: Double
    ): Result {
        fun widthOf(node: Int) = widths[ids[node]] ?: NODE_WIDTH
        fun rowWidth(row: List<Int>) = row.sumOf(::widthOf) + (row.size - 1) * GAP_X
        val width = rows.maxOf(::rowWidth)
        val height = rows.size * nodeHeight + (rows.size - 1) * GAP_Y
        val positions = HashMap<String, Point>(ids.size * 2)
        rows.forEachIndexed { r, row ->
            var left = -rowWidth(row) / 2
            row.forEach { node ->
                val top = -height / 2 + nodeHeight / 2 + r * (nodeHeight + GAP_Y)
                positions[ids[node]] = Point(left + widthOf(node) / 2, top)
                left += widthOf(node) + GAP_X
            }
        }
        return Result(positions, width, height)
    }
}
