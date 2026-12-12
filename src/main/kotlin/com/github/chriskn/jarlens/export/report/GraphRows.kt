package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.findings.PlaceViolationCounts
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import kotlin.math.roundToInt

/**
 * The data of the graph page without the 50-class cut: the package tree with its counts, the dependencies between
 * the siblings of every level, and per package its classes. The browser opens a node by reading the shard of the
 * package; every edge between nodes of a level is the number of class dependencies below its two ends. A node has the
 * place of its box (X, Y: centre, relative to the centre of the picture of its parent's children, from
 * [LayeredLayout]) and the size of the picture of its own children (Width, Height; 0 without children).
 */
internal class GraphRows private constructor(
    /** One row per package, in the order of packages.js: the tree with the counts of each node and below it. */
    val nodes: List<List<Any>>,
    /** Dependencies between siblings (same parent): the class dependencies from the subtree of one to the other. */
    val edges: List<List<Any>>,
    /** By position of the package in packages.js: its classes and their edges; only for packages with classes. */
    val shards: Map<Int, ClassShard>
) {
    /**
     * The classes of one package. [edges] are the class dependencies inside the package, [external] those to and from
     * the classes of other packages, one row per class, package and direction.
     */
    class ClassShard(val classes: List<List<Any>>, val edges: List<List<Any>>, val external: List<List<Any>>)

    companion object {
        /** The id of the package with the empty name (a Cytoscape element needs a name). */
        const val DEFAULT_PACKAGE = "(default)"

        const val OUT = "out"
        const val IN = "in"

        val NODE_HEADERS = listOf(
            "Index", "Id", "Package", "Label", "Parent", "Depth", "Children", "Own Classes", "Classes", "Violations",
            "Tangle", "Ca", "Ce", "Instability", "Shard", "X", "Y", "Width", "Height", "Class Width", "Class Height",
            "Node Width"
        )
        val EDGE_HEADERS = listOf("From", "To", "Classes", "Cyclic")
        val CLASS_HEADERS = listOf(
            "Class", "Label", "Kind", "Ca", "Ce", "Instability", "Violations", "Tangle", "X", "Y", "Isolated", "Width"
        )
        val CLASS_EDGE_HEADERS = listOf("From", "To", "Type", "Cyclic")
        val EXTERNAL_HEADERS = listOf("Class", "Package", "Direction", "Classes", "Cyclic")

        fun id(packageName: String): String = packageName.ifEmpty { DEFAULT_PACKAGE }

        fun shardKey(index: Int): String = "graph/$index"

        fun of(result: Success): GraphRows {
            val tree = Tree(result.packages.map { it.name })
            val violations = result.violations.placeCounts
            val edges = edges(result, tree)
            val below = tree.totals(result, violations)
            val pictures = pictures(tree, edges, below)
            val shards = shards(result, violations)
            val classPictures = shards.mapValues { it.value.picture }
            return GraphRows(
                nodes(result, tree, below, pictures, classPictures),
                edges,
                shards.mapValues { it.value.shard }
            )
        }

        /** The layout of the children of every node (the top-level packages are the children of the empty name). */
        private fun pictures(
            tree: Tree,
            edges: List<List<Any>>,
            below: Map<String, List<Int>>
        ): Map<String, LayeredLayout.Result> {
            val siblingEdges = edges.map { (it[0] as String) to (it[1] as String) }
            val parents = tree.names.groupBy { tree.parentOf(it)?.let(::id).orEmpty() }
            return parents.mapValues { (_, children) ->
                val ids = children.map(::id)
                LayeredLayout.layout(
                    ids,
                    siblingEdges.filter { it.first in ids && it.second in ids },
                    widths = children.associate { id(it) to tree.boxWidth(it, below.getValue(it)[0]) },
                    nodeHeight = LayeredLayout.PACKAGE_HEIGHT
                )
            }
        }

        private fun nodes(
            result: Success,
            tree: Tree,
            below: Map<String, List<Int>>,
            pictures: Map<String, LayeredLayout.Result>,
            classPictures: Map<Int, LayeredLayout.Result>
        ): List<List<Any>> {
            return result.packages.mapIndexed { index, pkg ->
                val values = result.valuesOf(pkg)
                val parent = tree.parentOf(pkg.name)
                val (classes, violationCount, tangled) = below.getValue(pkg.name)
                val position = pictures.getValue(parent?.let(::id).orEmpty()).positions.getValue(id(pkg.name))
                val children = pictures[id(pkg.name)]
                val own = classPictures[index]
                listOf(
                    index,
                    id(pkg.name),
                    pkg.name,
                    if (parent == null) id(pkg.name) else pkg.name.removePrefix("$parent."),
                    parent?.let(::id).orEmpty(),
                    tree.chain(pkg.name).size - 1,
                    tree.childCount(pkg.name),
                    pkg.classes.size,
                    classes,
                    violationCount,
                    tangled > 0,
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                    values[MetricMetadata.INSTABILITY_PKG],
                    if (pkg.classes.isEmpty()) "" else shardKey(index),
                    position.x.roundToInt(),
                    position.y.roundToInt(),
                    (children?.width ?: 0.0).roundToInt(),
                    (children?.height ?: 0.0).roundToInt(),
                    (own?.width ?: 0.0).roundToInt(),
                    (own?.height ?: 0.0).roundToInt(),
                    tree.boxWidth(pkg.name, classes).roundToInt()
                )
            }
        }

        private class Sum(var classes: Int = 0, var cyclic: Boolean = false)

        /**
         * A package dependency from p to q is counted on the edge between the two children of the lowest common
         * ancestor that contain p and q. A dependency between a package and one below it (the classes of the package
         * itself against its sub-packages) belongs to no sibling edge; the class shard of the package has it.
         */
        private fun edges(result: Success, tree: Tree): List<List<Any>> {
            val sums = LinkedHashMap<Pair<String, String>, Sum>()
            result.graph.packageDependencies().forEach { dep ->
                val from = tree.chain(dep.from)
                val to = tree.chain(dep.to)
                val at = from.zip(to).indexOfFirst { (a, b) -> a != b }
                // chains start at the top-level node of each tree; two different roots are siblings of no parent
                if (at < 0) return@forEach
                val sum = sums.getOrPut(from[at] to to[at]) { Sum() }
                sum.classes += dep.classCount
                val component = result.cycleComponents.packageComponent(dep.from)
                sum.cyclic = sum.cyclic ||
                    (component.isNotEmpty() && component == result.cycleComponents.packageComponent(dep.to))
            }
            return sums.map { (ends, sum) -> listOf(id(ends.first), id(ends.second), sum.classes, sum.cyclic) }
        }

        private class Collected {
            val internal = ArrayList<List<Any>>()
            val external = LinkedHashMap<Triple<String, String, String>, Sum>()

            fun external(cls: String, otherPackage: String, direction: String, cyclic: Boolean) {
                val sum = external.getOrPut(Triple(cls, id(otherPackage), direction)) { Sum() }
                sum.classes++
                sum.cyclic = sum.cyclic || cyclic
            }
        }

        /** A shard with the layout of its classes: the size of the picture goes to the node of the package. */
        private class Laid(val shard: ClassShard, val picture: LayeredLayout.Result)

        private fun shards(result: Success, violations: PlaceViolationCounts): Map<Int, Laid> {
            val index = result.packages.withIndex().associate { (i, pkg) -> pkg.name to i }
            val collected = result.packages.indices.associateWith { Collected() }
            collect(result, index, collected)
            return result.packages.withIndex().filter { it.value.classes.isNotEmpty() }.associate { (i, pkg) ->
                i to laid(result, pkg, collected.getValue(i), violations)
            }
        }

        private fun laid(result: Success, pkg: Package, found: Collected, violations: PlaceViolationCounts): Laid {
            val widths = pkg.classes.associate { it.name to LabelWidth.ofClass(it) }
            val picture = LayeredLayout.layout(
                pkg.classes.map { it.name },
                found.internal.map { (it[0] as String) to (it[1] as String) },
                widths
            )
            val connected = found.internal.flatMap { listOf(it[0], it[1]) }.toSet() +
                found.external.keys.map { it.first }
            val classes = pkg.classes.map {
                classRow(result, it, violations, picture.positions.getValue(it.name), it.name !in connected)
            }
            val external = found.external.map { (key, sum) ->
                listOf(key.first, key.second, key.third, sum.classes, sum.cyclic)
            }
            return Laid(ClassShard(classes, found.internal, external), picture)
        }

        /** Sorts every class dependency into the internal edges of a package or the out and in rows of two. */
        private fun collect(result: Success, index: Map<String, Int>, collected: Map<Int, Collected>) {
            val packageOf = result.packages.flatMap { pkg -> pkg.classes.map { it.name to pkg.name } }.toMap()
            val components = result.cycleComponents
            result.packages.flatMap { pkg -> pkg.classes.map { pkg.name to it.name } }.forEach { (pkg, cls) ->
                val component = components.classComponent(cls)
                result.graph.dependenciesOf(cls).forEach { (target, type) ->
                    val targetPackage = packageOf[target] ?: return@forEach
                    val cyclic = component.isNotEmpty() && component == components.classComponent(target)
                    val here = collected.getValue(index.getValue(pkg))
                    if (targetPackage == pkg) {
                        here.internal.add(listOf(cls, target, type.name, cyclic))
                    } else {
                        here.external(cls, targetPackage, OUT, cyclic)
                        collected.getValue(index.getValue(targetPackage)).external(target, pkg, IN, cyclic)
                    }
                }
            }
        }

        private fun classRow(
            result: Success,
            cls: Class,
            violations: PlaceViolationCounts,
            place: LayeredLayout.Point,
            isolated: Boolean
        ): List<Any> {
            val values = result.valuesOf(cls)
            return listOf(
                cls.name,
                cls.name.substringAfterLast('.'),
                cls.kind.label,
                values.int(MetricMetadata.AFFERENT_COUPLING_CLASS),
                values.int(MetricMetadata.EFFERENT_COUPLING_CLASS),
                values[MetricMetadata.INSTABILITY_CLASS],
                violations.ofClass(cls.name),
                result.cycleComponents.classComponent(cls.name).isNotEmpty(),
                place.x.roundToInt(),
                place.y.roundToInt(),
                isolated,
                LabelWidth.ofClass(cls).roundToInt()
            )
        }
    }

    /** The package tree: the parent of a package is the longest shorter package name that ends at a dot. */
    private class Tree(val names: List<String>) {
        private val known = names.toSet()
        private val chains = HashMap<String, List<String>>()
        private val children = HashMap<String, Int>()

        init {
            names.forEach { name -> parentOf(name)?.let { children.merge(it, 1, Int::plus) } }
        }

        fun parentOf(name: String): String? {
            var cut = name.lastIndexOf('.')
            while (cut > 0) {
                val prefix = name.substring(0, cut)
                if (prefix in known) return prefix
                cut = name.lastIndexOf('.', cut - 1)
            }
            return null
        }

        fun childCount(name: String): Int = children[name] ?: 0

        /** The width of the box of a package with [classes] classes at and below it: wide enough for its label. */
        fun boxWidth(name: String, classes: Int): Double {
            val label = parentOf(name)?.let { name.removePrefix("$it.") } ?: id(name)
            return LabelWidth.ofPackage(label, classes, childCount(name))
        }

        /** From the top-level package down to [name]; the names are package names, ids come from [id]. */
        fun chain(name: String): List<String> = chains.getOrPut(name) {
            parentOf(name)?.let { chain(it) + name } ?: listOf(name)
        }

        /** By package: classes, violations and tangled packages of it and below it. */
        fun totals(result: Success, violations: PlaceViolationCounts): Map<String, List<Int>> {
            val below = names.associateWith { mutableListOf(0, 0, 0) }
            result.packages.forEach { pkg ->
                val own = listOf(
                    pkg.classes.size,
                    violations.ofPackage(pkg.name),
                    if (result.cycleComponents.packageComponent(pkg.name).isEmpty()) 0 else 1
                )
                chain(pkg.name).forEach { name -> own.forEachIndexed { i, v -> below.getValue(name)[i] += v } }
            }
            return below
        }
    }
}
