package com.github.chriskn.jarlens.model.structure

/** The level a cycle component lives on. */
enum class CycleLevel(val label: String, val idPrefix: String) {
    PACKAGE("package", "PKGSCC"),
    CLASS("class", "CLSSCC")
}

/** A member of a component with the number of reported cycles it is in, and its afferent and efferent coupling. */
data class CycleHub(val name: String, val inCycles: Int, val ca: Int, val ce: Int)

/** A dependency inside a component that is cut first; [classEdges] counts the class dependencies it holds. */
data class CycleBackEdge(val from: String, val to: String, val classEdges: Int)

/**
 * A tangle: a strongly connected component of two or more packages or classes.
 * - [members] are sorted by name; [paths] counts the reported cycles inside it.
 * - [parentChildOnly]: package level, one hub package with its direct sub-packages (every dependency inside touches the
 *   hub; a package and one sub-package is the smallest case); class level, all
 *   members belong to one top-level class (the outer class and its nested classes).
 * - [hubs] are the members in most cycles, [backEdges] the dependencies to cut first (the first ten of them);
 *   [backEdgeTotal] is the number of all back edges, the listed ones included.
 */
data class CycleComponent(
    val id: String,
    val level: CycleLevel,
    val members: List<String>,
    val paths: Int,
    val parentChildOnly: Boolean,
    val hubs: List<CycleHub>,
    val backEdges: List<CycleBackEdge>,
    val backEdgeTotal: Int = backEdges.size
) {
    val size: Int get() = members.size
}

/** The cycle components of the packages and of the classes, largest first. */
data class CycleComponents(val packages: List<CycleComponent>, val classes: List<CycleComponent>) {
    private val packageIds: Map<String, String> = idsOf(packages)
    private val classIds: Map<String, String> = idsOf(classes)

    /** The id of the component the package belongs to, empty if it is in none. */
    fun packageComponent(name: String): String = packageIds[name].orEmpty()

    /** The id of the component the class belongs to, empty if it is in none. */
    fun classComponent(name: String): String = classIds[name].orEmpty()

    /** Packages first, then classes: the rows of cycle-components.csv. */
    fun all(): List<CycleComponent> = packages + classes

    companion object {
        val NONE = CycleComponents(emptyList(), emptyList())

        private fun idsOf(components: List<CycleComponent>): Map<String, String> =
            components.flatMap { component -> component.members.map { it to component.id } }.toMap()
    }
}
