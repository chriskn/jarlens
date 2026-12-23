package com.github.chriskn.jarlens.model.structure

/** The level a cycle component lives on. */
enum class CycleLevel(val label: String, val idPrefix: String) {
    PACKAGE("package", "PKGSCC"),
    CLASS("class", "CLSSCC")
}

/** A member of a component with the number of reported cycles it is in, and its afferent and efferent coupling. */
data class CycleHub(val name: String, val inCycles: Int, val ca: Int, val ce: Int)

/** A dependency inside a component that is cut first; [classEdges] counts the class dependencies it holds. */
data class TangleBackEdge(val from: String, val to: String, val classEdges: Int)

/**
 * A tangle: a strongly connected component of two or more packages or classes.
 * - [members] are sorted by name; [cycles] counts the reported cycles inside it.
 * - [parentChildOnly]: package level, one hub package with its direct sub-packages (every dependency inside touches the
 *   hub; a package and one sub-package is the smallest case); class level, all
 *   members belong to one top-level class (the outer class and its nested classes).
 * - [hubs] are the members in most cycles, [backEdges] the dependencies to cut first (the first ten of them);
 *   [backEdgeTotal] is the number of all back edges, the listed ones included, and
 *   [backEdgeClassDependencies] the class dependencies they hold together.
 */
data class Tangle(
    val id: String,
    val level: CycleLevel,
    val members: List<String>,
    val cycles: Int,
    val parentChildOnly: Boolean,
    val hubs: List<CycleHub>,
    val backEdges: List<TangleBackEdge>,
    val backEdgeTotal: Int = backEdges.size,
    val backEdgeClassDependencies: Int = backEdges.sumOf { it.classEdges }
) {
    val size: Int get() = members.size
}

/** The cycle components of the packages and of the classes, largest first. */
data class Tangles(val packages: List<Tangle>, val classes: List<Tangle>) {
    private val packageIds: Map<String, String> = idsOf(packages)
    private val classIds: Map<String, String> = idsOf(classes)

    /** The id of the component the package belongs to, empty if it is in none. */
    fun packageTangle(name: String): String = packageIds[name].orEmpty()

    /** The id of the component the class belongs to, empty if it is in none. */
    fun classTangle(name: String): String = classIds[name].orEmpty()

    /** Packages first, then classes: the rows of tangles.csv. */
    fun all(): List<Tangle> = packages + classes

    companion object {
        val NONE = Tangles(emptyList(), emptyList())

        private fun idsOf(components: List<Tangle>): Map<String, String> =
            components.flatMap { component -> component.members.map { it to component.id } }.toMap()
    }
}
