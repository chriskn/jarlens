package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.priority
import com.github.chriskn.jarlens.parser.DependencyWeights
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod

/**
 * Merges nested/inner classes with their parent classes.
 *
 * Companion objects and other named nested classes are merged into their enclosing class
 * (the Kotlin artifacts $WhenMappings and $$serializer are dropped by the DropKotlinArtifacts step before).
 * Dependencies are rewritten so that A$B -> X$Y becomes A -> X.
 */
@Suppress("TooManyFunctions") // one small helper per part of a class that a merge rewrites
object ClassMerger {
    /**
     * Merges anonymous, lambda and local classes into the class that encloses them.
     * They are implementation details and are always merged, regardless of user preference
     * for named nested classes.
     *
     * The merge target is the nearest enclosing class that is itself neither anonymous nor local
     * (e.g. `A$B$1` merges into `A$B`, not into `A`). Only references to the merged classes are
     * rewritten, in every class (a member class of a local class names it); dependencies on named nested
     * classes keep their identity.
     *
     * The tables javac generates for a `switch` over an enum are anonymous classes too, but no code of the
     * enclosing class: they are left out, so neither their initializer nor their enums count for it.
     *
     * @param all List of parsed classes, may include anonymous and local classes
     * @return List with anonymous and local classes merged into their enclosing classes
     */
    fun mergeAnonymousClasses(all: List<ParsedClass>): List<ParsedClass> {
        val classes = all.filterNot { it.isCompilerHelper() }
        val embedded = classes.filter { it.isAnonymousOrLocal() }
        if (embedded.isEmpty()) {
            return classes
        }

        val byName = classes.associateBy { it.name }
        val mergeTargets = embedded.associate { it.name to resolveHost(it, byName) }

        return classes
            .groupBy { mergeTargets[it.name] ?: it.name }
            .map { (hostName, group) ->
                if (group.size == 1 && group.single().name == hostName) {
                    group.single().withReferences(mergeTargets)
                } else {
                    mergeIntoHost(hostName, group, mergeTargets)
                }
            }
    }

    private fun ParsedClass.isAnonymousOrLocal(): Boolean =
        innerClassInfo?.isAnonymous == true || innerClassInfo?.isLocal == true

    /** A synthetic anonymous class without methods of its own: a switch table or a constructor access tag. */
    private fun ParsedClass.isCompilerHelper(): Boolean =
        isSynthetic && innerClassInfo?.isAnonymous == true && methods.all { it.name == "<clinit>" }

    /**
     * Follows the enclosing-class chain until it reaches a class that is neither anonymous nor local.
     * Returns the last known enclosing name if the chain leaves the JAR.
     */
    private fun resolveHost(cls: ParsedClass, byName: Map<String, ParsedClass>): String {
        var current = cls
        val visited = mutableSetOf<String>()
        while (current.isAnonymousOrLocal() && visited.add(current.name)) {
            val enclosing = current.enclosingClass
                ?: current.innerClassInfo?.outerName
                ?: NestNames.enclosing(current.name)
            current = byName[enclosing] ?: return enclosing
        }
        return current.name
    }

    /**
     * Merges anonymous/local classes into their host. The host keeps its identity, including its
     * framework reasons; if the host is not in the JAR, the first class of the group is renamed to
     * the host name.
     */
    private fun mergeIntoHost(
        hostName: String,
        group: List<ParsedClass>,
        mergeTargets: Map<String, String>
    ): ParsedClass {
        val host = group.find { it.name == hostName } ?: group.first()
        val embedded = group.filter { it !== host }

        return host.copy(
            name = hostName,
            methods = rewriteInvokes(host.methods + embedded.flatMap { it.methods }, mergeTargets),
            fields = host.fields + embedded.flatMap { it.fields },
            dependencies = mergeDependencies(group, mergeTargets),
            typedDependencies = mergeTypedDependencies(group, mergeTargets),
            dependencyWeights = DependencyWeights.merge(group, mergeTargets, hostName),
            mergedTypes = group.flatMap { it.originalTypes }
        )
    }

    /**
     * Merges nested classes into their parent classes.
     *
     * @param classes List of parsed classes, may include nested classes like A$B
     * @return List of merged classes where nested classes are combined with parents
     */
    fun mergeNestedClasses(classes: List<ParsedClass>): List<ParsedClass> {
        // Build parent mapping: "A$B$C" -> "A"
        val parentMap = buildParentMap(classes)

        // Group classes by root parent
        val grouped = classes.groupBy { parentMap[it.name] ?: it.name }

        // The names the merge replaces: members of groups with more than one class. A class that is not merged
        // keeps its name, but its references to merged nested classes of other classes must follow the merge,
        // or its dependencies on them would be lost.
        val renamed = grouped.filterValues { it.size > 1 }
            .flatMap { (parent, group) -> group.map { it.name to parent } }
            .toMap()

        // For each group, merge if needed; a class that is not merged keeps its name, its references follow
        return grouped.values.map { group ->
            if (group.size > 1) mergeClassGroup(group, parentMap) else group.single().withReferences(renamed)
        }
    }

    /** A class that is not merged keeps its name; its references to the classes [renamed] by a merge follow it. */
    private fun ParsedClass.withReferences(renamed: Map<String, String>): ParsedClass {
        if (renamed.isEmpty()) return this
        val group = listOf(this)
        return copy(
            methods = rewriteInvokes(methods, renamed),
            dependencies = mergeDependencies(group, renamed),
            typedDependencies = mergeTypedDependencies(group, renamed),
            dependencyWeights = DependencyWeights.merge(group, renamed, name)
        )
    }

    /**
     * Builds a map from nested class names to their parent class names.
     *
     * Examples:
     * - "com/example/A$B" -> "com/example/A"
     * - "com/example/A$B$C" -> "com/example/A"
     * - "com/example/A" -> "com/example/A"
     */
    private fun buildParentMap(classes: List<ParsedClass>): Map<String, String> {
        return classes.associate { cls ->
            cls.name to NestNames.root(cls.name)
        }
    }

    /**
     * Merges a group of classes that share the same parent.
     *
     * @param group List of classes where one is the parent and others are nested
     * @param parentMap Mapping from any class name to its parent name
     * @return Merged class with all methods, fields, and rewritten dependencies
     */
    private fun mergeClassGroup(
        group: List<ParsedClass>,
        parentMap: Map<String, String>
    ): ParsedClass {
        // Find the parent (class without $) or use first nested class as base
        val parent = group.firstOrNull { parentMap[it.name] == it.name } ?: group.first()
        val nested = group.filter { it.name != parent.name }

        // Merge methods from all classes with rewritten method calls
        val allMethods = (parent.methods + nested.flatMap { it.methods })
            .let { rewriteInvokes(it, parentMap) }

        // Merge fields from all classes
        val allFields = parent.fields + nested.flatMap { it.fields }

        // Merge dependencies with rewriting
        val mergedDependencies = mergeDependencies(group, parentMap)
        val mergedTypedDependencies = mergeTypedDependencies(group, parentMap)

        return parent.copy(
            name = parentMap[parent.name] ?: parent.name, // Ensure parent name even if using nested as base
            methods = allMethods,
            fields = allFields,
            dependencies = mergedDependencies,
            typedDependencies = mergedTypedDependencies,
            dependencyWeights = DependencyWeights.merge(group, parentMap, parentMap[parent.name] ?: parent.name),
            frameworkReasons = FrameworkResolver.merge((listOf(parent) + nested).map { it.frameworkReasons }),
            mergedTypes = group.flatMap { it.originalTypes }
        )
    }

    /**
     * Merges dependencies from all classes in the group, rewrites them to parent names, and deduplicates.
     *
     * Example: A$B depends on X$Y becomes A depends on X
     */
    private fun mergeDependencies(
        group: List<ParsedClass>,
        parentMap: Map<String, String>
    ): Set<String> {
        return group.flatMap { cls ->
            cls.dependencies.map { dep ->
                // Rewrite: A$B -> A, X$Y -> X
                parentMap[dep] ?: dep
            }
        }.toSet() // Auto-deduplicates
    }

    /**
     * Merges typed dependencies from all classes in the group.
     * When multiple dependency types exist for the same target, keeps the highest priority.
     *
     * Example: If A$B -> X (DEPENDENCY) and A$C -> X (INHERITANCE),
     * result is A -> X (INHERITANCE) because it has higher priority.
     */
    private fun mergeTypedDependencies(
        group: List<ParsedClass>,
        parentMap: Map<String, String>
    ): Map<String, DependencyType> {
        val allDeps = mutableMapOf<String, DependencyType>()

        group.forEach { cls ->
            cls.typedDependencies.forEach { (dep, type) ->
                val rewritten = parentMap[dep] ?: dep
                val current = allDeps[rewritten]

                // Keep highest priority type
                if (current == null || type.priority > current.priority) {
                    allDeps[rewritten] = type
                }
            }
        }

        return allDeps
    }

    /**
     * Rewrites method calls and field references to use parent class names instead of nested class names.
     *
     * Example: Method in A$B calls method in X$Y becomes method in A calls method in X
     */
    private fun rewriteInvokes(
        methods: List<ParsedMethod>,
        parentMap: Map<String, String>
    ): List<ParsedMethod> {
        fun FieldRef.rewritten() = parentMap[owner]?.let { copy(owner = it) } ?: this

        return methods.map { method ->
            method.copy(
                invokes = method.invokes.map { call ->
                    call.copy(
                        fromClass = parentMap[call.fromClass] ?: call.fromClass,
                        toClass = parentMap[call.toClass] ?: call.toClass
                    )
                },
                accessedField = method.accessedField?.rewritten(),
                foreignDataAccesses = method.foreignDataAccesses.map { it.rewritten() }.toSet(),
                resolvedAccessorData = method.resolvedAccessorData.map { it.rewritten() }.toSet()
            )
        }
    }
}
