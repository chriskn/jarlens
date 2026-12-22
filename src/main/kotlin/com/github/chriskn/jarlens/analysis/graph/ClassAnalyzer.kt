package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodCall
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.TypeHierarchy
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.parser.asm.TypeConverter

/**
 * Analyzes class and method-level coupling by building the method call graph.
 */
class ClassAnalyzer {

    /**
     * Enrich packages with method call relationships.
     * Builds bidirectional method call graph from parsed method call records.
     *
     * @param packages List of packages with classes containing ParsedMethod call records
     * @param allMethodCalls All method call records from parsing
     * @param hierarchy Supertypes of the JAR's classes before any merge, used to resolve calls to inherited methods
     * @return Enriched packages with Method objects containing call relationships
     */
    fun enrichWithMethodCalls(
        packages: List<Package>,
        allMethodCalls: List<Invocation>,
        hierarchy: TypeHierarchy = TypeHierarchy()
    ): List<Package> {
        // Step 1: Build the keys of all methods in the JAR for filtering
        val methodClasses = buildMethodClasses(packages)

        // Step 2: Build bidirectional call graph
        val callGraph = buildMethodCallGraph(allMethodCalls, MethodIndex(methodClasses, hierarchy))

        // Step 3: Enrich each package with method call info
        return packages.map { pkg ->
            enrichPackage(pkg, callGraph)
        }
    }

    /** The key of every method, mapped to the internal name of the class that holds it. */
    private fun buildMethodClasses(packages: List<Package>): Map<String, String> =
        packages.flatMap { it.classes }
            .flatMap { cls -> cls.methods.map { methodKey(cls, it) to cls.name.replace('.', '/') } }
            .toMap()

    /**
     * `declaringClass#signature` with the internal class name: merged classes can hold several methods of one
     * signature, the class each was compiled into tells them apart.
     */
    private fun methodKey(cls: Class, method: Method): String =
        "${cls.declaringClassOf(method).replace('.', '/')}#${method.signature}"

    private fun buildMethodCallGraph(
        allMethodCalls: List<Invocation>,
        index: MethodIndex
    ): Map<String, MethodCallInfo> {
        val graph = mutableMapOf<String, MethodCallInfo>()

        // Initialize entries for all valid methods
        index.keys.forEach { key ->
            graph[key] = MethodCallInfo()
        }

        // Process each method call record
        allMethodCalls.forEach { record ->
            val fromKey = "${record.fromDeclaringClass}#${record.fromMethod}"
            val toKey = index.resolve(record.toDeclaringClass, record.toMethod)

            // Only include calls between methods within the JAR
            if (fromKey in index.keys && toKey != null && fromKey != toKey) {
                // Convert to domain model MethodCall
                val methodCall = MethodCall(
                    fromClass = TypeConverter.internalToClassName(index.classOf(fromKey)),
                    fromMethod = record.fromMethod,
                    toClass = TypeConverter.internalToClassName(index.classOf(toKey)),
                    toMethod = toKey.substringAfter('#'),
                    type = record.type,
                    fromDeclaringClass = TypeConverter.internalToClassName(record.fromDeclaringClass),
                    toDeclaringClass = TypeConverter.internalToClassName(toKey.substringBefore('#'))
                )

                // Add outgoing edge from caller
                graph[fromKey]?.outgoing?.add(methodCall)

                // Add incoming edge to callee
                graph[toKey]?.incoming?.add(methodCall)
            }
        }

        return graph
    }

    /**
     * Method keys (`declaringClass#signature`, internal class names) of the JAR, with call target resolution.
     */
    private class MethodIndex(private val classes: Map<String, String>, private val hierarchy: TypeHierarchy) {
        val keys: Set<String> = classes.keys

        /** The class that holds the method [key]: its declaring class, or the class that one was merged into. */
        fun classOf(key: String): String = classes.getValue(key)

        private val signaturesByName = keys.groupBy(
            keySelector = { key -> key.substringBefore('(') },
            valueTransform = { key -> key.substringAfter('#') }
        )

        /**
         * Resolves the key of the method a call targets, or null if it is not in the JAR.
         * - The owner of the call may inherit the method: supertypes are searched in JVM resolution order.
         * - Calls to Kotlin default-argument stubs (`foo$default`), which are not counted as methods,
         *   are attributed to `foo` when that name is unambiguous in the class.
         */
        fun resolve(owner: String, signature: String): String? =
            resolveInHierarchy(owner, signature) ?: resolveDefaultStub(owner, signature)

        private fun resolveInHierarchy(owner: String, signature: String): String? =
            hierarchy.firstDeclaring(owner) { "$it#$signature" in keys }?.let { "$it#$signature" }

        private fun resolveDefaultStub(owner: String, signature: String): String? {
            val stubName = signature.substringBefore('(')
            if (!stubName.endsWith(DEFAULT_STUB_SUFFIX)) return null
            return signaturesByName["$owner#${stubName.removeSuffix(DEFAULT_STUB_SUFFIX)}"]
                ?.singleOrNull()
                ?.let { "$owner#$it" }
        }
    }

    private fun enrichPackage(pkg: Package, callGraph: Map<String, MethodCallInfo>): Package {
        val enrichedClasses = pkg.classes.map { cls ->
            enrichClass(cls, callGraph)
        }
        return pkg.copy(classes = enrichedClasses)
    }

    private fun enrichClass(cls: Class, callGraph: Map<String, MethodCallInfo>): Class {
        val enrichedMethods = cls.methods.map { method ->
            val callInfo = callGraph[methodKey(cls, method)]

            if (callInfo != null) {
                method.copy(
                    incomingCalls = callInfo.incoming.toSet(),
                    outgoingCalls = callInfo.outgoing.toSet()
                )
            } else {
                // Method not in graph (shouldn't happen, but safe fallback)
                method
            }
        }

        return cls.copy(methods = enrichedMethods)
    }

    private companion object {
        const val DEFAULT_STUB_SUFFIX = "\$default"
    }

    private class MethodCallInfo {
        val incoming: MutableSet<MethodCall> = mutableSetOf()
        val outgoing: MutableSet<MethodCall> = mutableSetOf()
    }
}
