package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.graph.ClassNode
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.graph.InheritanceKind
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.model.graph.PackageNode
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.asm.TypeConverter
import com.github.chriskn.jarlens.parser.mergedNames
import com.github.chriskn.jarlens.parser.resolve.NestNames

/**
 * The BuildCodeGraph step of the Model stage: one code graph of the packages and classes of the domain model.
 * - `Contains`: every package to its classes, in the order of the domain model.
 * - `Nests` and `Inherits`: from the parsed classes, where both ends are inside the JAR; a supertype that was merged
 *   into another class is that class, and no class inherits from itself.
 * - `DependsOn`: from the typed dependencies of the parsed classes, to classes of the JAR other than the class
 *   itself, class by class in the order of the domain model.
 * - `PackageDependsOn`: from every `DependsOn` edge between two packages, counted per package pair.
 */
internal object CodeGraphs {

    fun build(packages: List<Package>, analysedClasses: List<ParsedClass>, jar: JarInfo): CodeGraph {
        val builder = CodeGraph.Builder()
        val classes = LinkedHashMap<String, ClassNode>()
        packages.forEach { pkg ->
            val packageNode = PackageNode(pkg.name)
            builder.addPackage(packageNode)
            pkg.classes.forEach { cls -> builder.addClass(packageNode, ClassNode(cls).also { classes[cls.name] = it }) }
        }
        fun node(internalName: String): ClassNode? = classes[TypeConverter.internalToClassName(internalName)]

        /**
         * The node of [internalName], or, for an anonymous or local class that was merged into its host, the longest
         * `$` prefix of its name that is a class of the JAR (`Outer$1` is merged into `Outer`).
         */
        fun hostNode(internalName: String): ClassNode? =
            generateSequence(internalName) { name -> NestNames.enclosing(name).takeIf { it != name } }
                .firstNotNullOfOrNull(::node)

        val mergedNames = analysedClasses.mergedNames()
        fun supertypeNode(internalName: String): ClassNode? = mergedNames[internalName]?.let(::node)

        analysedClasses.forEach { parsed ->
            val cls = node(parsed.name) ?: return@forEach
            val outer = parsed.innerClassInfo?.outerName?.let(::hostNode)
            val superclass = parsed.superName?.let(::supertypeNode)?.takeIf { it != cls }
            outer?.let { builder.nests(it, cls) }
            superclass?.let { builder.inherits(cls, it, InheritanceKind.EXTENDS) }
            parsed.interfaces.mapNotNull(::supertypeNode).distinct().filter { it != cls }
                .forEach { builder.inherits(cls, it, InheritanceKind.IMPLEMENTS) }
        }
        addDependencies(builder, packages, analysedClasses, classes)
        return builder.build(jar)
    }

    /** The `DependsOn` edges class by class, and the `PackageDependsOn` edges counted from them (first seen first). */
    private fun addDependencies(
        builder: CodeGraph.Builder,
        packages: List<Package>,
        analysedClasses: List<ParsedClass>,
        classes: Map<String, ClassNode>
    ) {
        val parsedByName = analysedClasses.associateBy { TypeConverter.internalToClassName(it.name) }
        val edges = packages.flatMap { it.classes }.flatMap { cls ->
            parsedByName.getValue(cls.name).typedDependencies.mapNotNull { (internalName, type) ->
                val target = classes[TypeConverter.internalToClassName(internalName)]?.takeIf { it.name != cls.name }
                target?.let {
                    DependencyEdge(
                        cls.name,
                        it,
                        type,
                        weightOf(parsedByName.getValue(cls.name), internalName)
                    )
                }
            }
        }
        edges.forEach { builder.dependsOn(classes.getValue(it.from), it.to, it.type, it.weight) }
        edges.map { packageOf(it.from) to packageOf(it.to.name) }
            .filter { (from, to) -> from != to && to.isNotEmpty() }
            .groupingBy { it }.eachCount()
            .forEach { (key, count) ->
                builder.packageDependsOn(
                    PackageNode(key.first),
                    PackageNode(key.second),
                    count
                )
            }
    }

    private class DependencyEdge(val from: String, val to: ClassNode, val type: DependencyType, val weight: Int)

    /** The weight the parser counted; 1 for a class that carries none (every edge weighs at least 1). */
    private fun weightOf(parsed: ParsedClass, internalName: String): Int =
        parsed.dependencyWeights[internalName]?.coerceAtLeast(1) ?: 1

    private fun packageOf(className: String): String = className.substringBeforeLast('.', "")
}
