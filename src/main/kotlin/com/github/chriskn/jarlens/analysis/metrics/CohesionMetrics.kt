package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_LCOM4
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_LCOM4
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_PACKAGE_COHESION
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_LCOM4
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.LCOM4
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.RELATIONAL_COHESION
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.TIGHT_CLASS_COHESION
import com.github.chriskn.jarlens.model.metrics.MetricValues

/**
 * COHESION: LCOM4 and TCC of a class (shared instance fields and calls between its methods), and the relational
 * cohesion of a package.
 */
@Suppress("TooManyFunctions") // The LCOM4 and TCC algorithms, one small helper each
internal object CohesionMetrics {
    fun cls(input: ClassInput, out: MetricValues.Builder) {
        out[LCOM4] = lackOfCohesion(input.cls)
        out[TIGHT_CLASS_COHESION] = tightClassCohesion(input.cls)
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        val classCount = input.pkg.classes.size
        out[AVG_LCOM4] = average(input.classes.map { it.int(LCOM4) })
        // H = (R + 1) / N; 0.0 for an empty package (the quirk of 18-RESEARCH.md section 5, kept)
        out[RELATIONAL_COHESION] =
            if (classCount > 0) (CouplingMetrics.internalDependencies(input) + 1).toDouble() / classCount else 0.0
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val lcom4s = input.classes.map { it.int(LCOM4) }
        val cohesions = input.packageValues.map { it[RELATIONAL_COHESION] }
        out[JAR_AVG_LCOM4] = average(lcom4s)
        out[JAR_MAX_LCOM4] = lcom4s.maxOrNull() ?: 0
        out[JAR_AVG_PACKAGE_COHESION] = if (cohesions.isEmpty()) 0.0 else cohesions.average()
    }

    /** Number of connected components of the method graph; 1 (cohesive) without methods or instance fields. */
    private fun lackOfCohesion(cls: Class): Int {
        val methods = cohesionMethods(cls)
        val fields = instanceFields(cls)
        if (methods.isEmpty() || fields.isEmpty()) return 1
        val graph = connectivityGraph(cls, methods, fieldAccess(cls, methods, fields))
        return countConnectedComponents(graph)
    }

    /** Share of method pairs that use a common instance field; NaN without a method pair or instance state. */
    private fun tightClassCohesion(cls: Class): Double {
        val methods = cohesionMethods(cls)
        val fields = instanceFields(cls)
        if (methods.size < 2 || fields.isEmpty()) return Double.NaN

        val access = fieldAccess(cls, methods, fields)
        val keys = methods.map { key(cls, it) }
        var connectedPairs = 0
        for (i in keys.indices) {
            val first = access[keys[i]] ?: continue
            for (j in (i + 1) until keys.size) {
                val second = access[keys[j]] ?: continue
                if (first.intersect(second).isNotEmpty()) connectedPairs++
            }
        }
        val totalPairs = methods.size * (methods.size - 1) / 2
        return if (access.isEmpty()) 0.0 else connectedPairs.toDouble() / totalPairs
    }

    /** Constructors and the methods Kotlin generates for data classes say nothing about cohesion. */
    private fun cohesionMethods(cls: Class): List<Method> =
        cls.methods.filter { !it.isKotlinDataClassGenerated && it.name != "<init>" }

    private fun key(cls: Class, method: Method) = Member(cls.declaringClassOf(method), method.signature)

    /** Cohesion is about shared instance state; static fields do not count. */
    private fun instanceFields(cls: Class): Set<Member> =
        cls.fields.filter { !it.isStatic }.map { Member(it.declaringClass ?: cls.name, it.name) }.toSet()

    private fun fieldAccess(cls: Class, methods: List<Method>, instanceFields: Set<Member>): Map<Member, Set<Member>> =
        methods.associate { method ->
            val declaring = cls.declaringClassOf(method)
            val accessed = method.selfFieldAccesses.map { Member(declaring, it) }
            key(cls, method) to accessed.filterTo(HashSet()) { it in instanceFields }
        }.filterValues { it.isNotEmpty() }

    /** Two methods are connected if they share a field or one calls the other (Hitz & Montazeri 1995). */
    private fun connectivityGraph(
        cls: Class,
        methods: List<Method>,
        access: Map<Member, Set<Member>>
    ): Map<Member, Set<Member>> {
        val graph = mutableMapOf<Member, MutableSet<Member>>()
        val keys = methods.map { key(cls, it) }
        keys.forEach { graph[it] = mutableSetOf() }

        methods.forEach { method ->
            val caller = key(cls, method)
            method.outgoingCalls
                .filter { it.toClass == cls.name }
                .map { Member(it.toDeclaringClass, it.toMethod) }
                .filter { it in graph && it != caller }
                .forEach { callee ->
                    graph.getValue(caller).add(callee)
                    graph.getValue(callee).add(caller)
                }
        }

        keys.forEach { first ->
            val firstFields = access[first] ?: return@forEach
            keys.forEach { second ->
                if (first == second) return@forEach
                if (firstFields.intersect(access[second] ?: emptySet()).isEmpty()) return@forEach
                graph[first]?.add(second)
                graph[second]?.add(first)
            }
        }
        return graph
    }

    private fun countConnectedComponents(graph: Map<Member, Set<Member>>): Int {
        val visited = mutableSetOf<Member>()
        var components = 0
        graph.keys.forEach { node ->
            if (node !in visited) {
                components++
                visit(node, graph, visited)
            }
        }
        return components
    }

    private fun visit(node: Member, graph: Map<Member, Set<Member>>, visited: MutableSet<Member>) {
        visited.add(node)
        graph[node]?.forEach { neighbor -> if (neighbor !in visited) visit(neighbor, graph, visited) }
    }

    /** A method (signature) or field (name) of the class it was compiled into; merged classes share names. */
    private data class Member(val declaringClass: String, val name: String)
}
