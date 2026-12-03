package com.github.chriskn.jarlens.model.graph

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.PackageDependency
import org.jgrapht.Graph
import org.jgrapht.graph.AsUnmodifiableGraph
import org.jgrapht.graph.MaskSubgraph
import org.jgrapht.graph.builder.GraphTypeBuilder

/** A node of the code graph: a package or a class. */
sealed interface CodeNode

/** A package of the JAR; equal by name. */
data class PackageNode(val name: String) : CodeNode

/** A class of the JAR. It holds the class element and is equal by the class name. */
class ClassNode(val element: Class) : CodeNode {
    val name: String get() = element.name

    override fun equals(other: Any?): Boolean = other is ClassNode && other.name == name
    override fun hashCode(): Int = name.hashCode()
    override fun toString(): String = "ClassNode($name)"
}

/**
 * An edge of the code graph. Edges are compared by identity: JGraphT keeps every edge object, so two edges of the
 * same kind between different nodes never collide.
 */
sealed class CodeEdge

/** Package to class. */
class Contains : CodeEdge()

/** Outer class to nested class. */
class Nests : CodeEdge()

/** Class to its superclass or an interface, both inside the JAR. */
class Inherits(val kind: InheritanceKind) : CodeEdge()

enum class InheritanceKind { EXTENDS, IMPLEMENTS }

/**
 * Class to class: one edge per class pair, with the strongest dependency type and the [weight]: the number of members
 * of the first class (header, fields, methods) that name the second.
 */
class DependsOn(val strength: DependencyType, val weight: Int = 1) : CodeEdge()

/** Package to package: [count] class dependencies cross from one package to the other. */
class PackageDependsOn(val count: Int) : CodeEdge()

/** The JAR the graph describes: its file name and the classes its `META-INF/services` files list. */
data class JarInfo(val name: String, val serviceEntries: Set<String>)

/**
 * The code graph of one JAR (`18-DOMAIN.md`): packages and classes as nodes; `Contains`, `Nests`, `Inherits`,
 * `DependsOn` and `PackageDependsOn` as edges. The JAR is the graph itself ([jar]). Read-only; every query returns
 * nodes and edges in the order they were added.
 */
@Suppress("TooManyFunctions") // one typed query per relation of the code graph
class CodeGraph private constructor(private val graph: Graph<CodeNode, CodeEdge>, val jar: JarInfo) {

    private val classesByName: Map<String, ClassNode> =
        graph.vertexSet().filterIsInstance<ClassNode>().associateBy { it.name }

    fun packages(): List<PackageNode> = graph.vertexSet().filterIsInstance<PackageNode>()

    fun classes(): List<ClassNode> = graph.vertexSet().filterIsInstance<ClassNode>()

    fun classNamed(name: String): ClassNode? = classesByName[name]

    /** The classes [cls] depends on, with the strength of each dependency. */
    fun dependenciesOf(cls: ClassNode): Map<ClassNode, DependencyType> =
        graph.outgoingEdgesOf(cls).filterIsInstance<DependsOn>()
            .associate { graph.getEdgeTarget(it) as ClassNode to it.strength }

    /** The weight of the dependency of the class named [from] on the class named [to]; 0 if there is none. */
    fun weightOf(from: String, to: String): Int {
        val source = classNamed(from) ?: return 0
        return graph.outgoingEdgesOf(source).filterIsInstance<DependsOn>()
            .firstOrNull { (graph.getEdgeTarget(it) as ClassNode).name == to }?.weight ?: 0
    }

    /** The weight of each dependency of [cls], in the order of [dependenciesOf]. */
    fun weightsOf(cls: ClassNode): Map<ClassNode, Int> =
        graph.outgoingEdgesOf(cls).filterIsInstance<DependsOn>()
            .associate { graph.getEdgeTarget(it) as ClassNode to it.weight }

    /** The classes the class named [className] depends on, by name, with the strength; empty for an unknown class. */
    fun dependenciesOf(className: String): Map<String, DependencyType> =
        classNamed(className)?.let { cls -> dependenciesOf(cls).mapKeys { it.key.name } }.orEmpty()

    /**
     * The name of the top-level class that holds the class named [className]: the class itself, or the outermost class
     * it is nested in (following the `Nests` edges). An unknown class is its own outermost class.
     */
    fun outermostClassName(className: String): String {
        var current = classNamed(className) ?: return className
        while (true) {
            val outer = graph.incomingEdgesOf(current).firstOrNull { it is Nests } ?: return current.name
            current = graph.getEdgeSource(outer) as ClassNode
        }
    }

    /** The classes that depend on [cls], with the strength of each dependency. */
    fun dependentsOf(cls: ClassNode): Map<ClassNode, DependencyType> =
        graph.incomingEdgesOf(cls).filterIsInstance<DependsOn>()
            .associate { graph.getEdgeSource(it) as ClassNode to it.strength }

    /** The package dependencies, in the order they were added. */
    fun packageDependencies(): List<PackageDependency> =
        graph.edgeSet().filterIsInstance<PackageDependsOn>().map { edge ->
            PackageDependency(
                from = (graph.getEdgeSource(edge) as PackageNode).name,
                to = (graph.getEdgeTarget(edge) as PackageNode).name,
                classCount = edge.count
            )
        }

    /** The classes and their `DependsOn` edges, as a view without copying. */
    fun classDependencyGraph(): Graph<CodeNode, CodeEdge> =
        MaskSubgraph(graph, { it !is ClassNode }, { it !is DependsOn })

    /** The packages and their `PackageDependsOn` edges, as a view without copying. */
    fun packageGraph(): Graph<CodeNode, CodeEdge> =
        MaskSubgraph(graph, { it !is PackageNode }, { it !is PackageDependsOn })

    /** Adds the nodes and edges of one graph; [build] makes it read-only. */
    class Builder {
        private val graph: Graph<CodeNode, CodeEdge> = GraphTypeBuilder.directed<CodeNode, CodeEdge>()
            .allowingMultipleEdges(true)
            .allowingSelfLoops(false)
            .weighted(false)
            .buildGraph()

        fun addPackage(pkg: PackageNode): Builder = apply { graph.addVertex(pkg) }

        /** Adds [cls] to the graph and to [pkg], which must be added already. */
        fun addClass(pkg: PackageNode, cls: ClassNode): Builder = apply {
            graph.addVertex(cls)
            graph.addEdge(pkg, cls, Contains())
        }

        fun nests(outer: ClassNode, nested: ClassNode): Builder = apply { graph.addEdge(outer, nested, Nests()) }

        fun inherits(cls: ClassNode, supertype: ClassNode, kind: InheritanceKind): Builder =
            apply { graph.addEdge(cls, supertype, Inherits(kind)) }

        fun dependsOn(from: ClassNode, to: ClassNode, strength: DependencyType, weight: Int = 1): Builder =
            apply { graph.addEdge(from, to, DependsOn(strength, weight)) }

        fun packageDependsOn(from: PackageNode, to: PackageNode, count: Int): Builder =
            apply { graph.addEdge(from, to, PackageDependsOn(count)) }

        fun build(jar: JarInfo): CodeGraph = CodeGraph(AsUnmodifiableGraph(graph), jar)
    }
}
