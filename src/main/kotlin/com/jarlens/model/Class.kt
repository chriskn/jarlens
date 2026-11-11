package com.jarlens.model

/**
 * Represents a class with coupling metrics and visibility tracking.
 */
data class Class(
    val name: String, // Fully qualified name
    val methods: List<Method>,
    val incomingDependencies: Set<Dependency>, // Other classes depending on this
    val outgoingDependencies: Set<Dependency>, // This class depends on others
    val isAbstract: Boolean = false, // True if class is abstract
    val isInterface: Boolean = false, // True if this is an interface
    val isEnum: Boolean = false, // True if this is an enum
    val superClassName: String? = null, // Fully qualified superclass name for inheritance metrics
    val depthOfInheritance: Int = 0, // DIT: Max length from class to root of hierarchy
    val numberOfChildren: Int = 0, // NOC: Count of direct subclasses
    val visibility: Visibility = Visibility.PUBLIC, // Class visibility level (defaults to PUBLIC)
    val fields: List<Field> = emptyList(), // Fields declared in this class
    val constructors: List<Constructor> = emptyList() // Constructors (Phase 10: from ASM)
) {
    /** Afferent coupling: number of classes that depend on this class */
    val afferentCoupling: Int
        get() = incomingDependencies.map { it.from }.distinct().size

    /** Efferent coupling: number of classes this class depends on */
    val efferentCoupling: Int
        get() = outgoingDependencies.map { it.to }.distinct().size

    /** Instability: I = Ce / (Ca + Ce). Range 0.0 (stable) to 1.0 (unstable). NaN if no dependencies. */
    val instability: Double
        get() = if (afferentCoupling + efferentCoupling == 0) {
            Double.NaN
        } else {
            efferentCoupling.toDouble() / (afferentCoupling + efferentCoupling)
        }

    /**
     * Internal coupling: number of method-to-method calls within this class.
     * Counts calls where both fromClass and toClass equal this class name.
     */
    val internalCoupling: Int
        get() = methods.sumOf { method ->
            method.outgoingCalls.count { call ->
                call.fromClass == this.name && call.toClass == this.name
            }
        }

    /**
     * Count of non-private methods (publicly accessible or package-visible).
     * Useful for measuring the exposed API surface of a class.
     */
    val nonPrivateMethodCount: Int
        get() = methods.count { it.visibility != Visibility.PRIVATE }

    /**
     * Count of public methods.
     * Measures the class's exposed public API.
     */
    val publicMethodCount: Int
        get() = methods.count { it.visibility == Visibility.PUBLIC }

    /**
     * Weighted Methods per Class (WMC): sum of cyclomatic complexity across all methods.
     * High WMC indicates class is doing too much (SRP violation).
     * Threshold: WMC > 50 is considered high complexity.
     */
    val weightedMethodsPerClass: Int
        get() = methods.sumOf { it.cyclomaticComplexity }

    /**
     * Average method complexity.
     * Useful for identifying classes with consistently complex methods.
     */
    val averageMethodComplexity: Double
        get() = if (methods.isEmpty()) {
            0.0
        } else {
            methods.map { it.cyclomaticComplexity }.average()
        }

    /**
     * Maximum method complexity in class.
     * Identifies the single most complex method.
     */
    val maxMethodComplexity: Int
        get() = methods.maxOfOrNull { it.cyclomaticComplexity } ?: 0

    /**
     * Average parameter count across all methods.
     * Indicates overall API design complexity.
     */
    val averageMethodParameterCount: Double
        get() = if (methods.isEmpty()) {
            0.0
        } else {
            methods.map { it.parameterCount }.average()
        }

    /**
     * Maximum parameter count in any method.
     * High values (>5) may indicate constructor over-injection or complex APIs.
     */
    val maxMethodParameterCount: Int
        get() = methods.maxOfOrNull { it.parameterCount } ?: 0

    /**
     * Total instruction count: sum of bytecode instructions across all methods.
     * Direct measure of class implementation size.
     * Higher values indicate larger, potentially more complex classes.
     */
    val totalInstructionCount: Int
        get() = methods.sumOf { it.instructionCount }

    /** Maximum JVM operand stack depth in any method (peak expression complexity). */
    val maxMethodStack: Int
        get() = methods.maxOfOrNull { it.maxStack } ?: 0

    /** Maximum local variable slot count in any method (this + params + locals). */
    val maxMethodLocals: Int
        get() = methods.maxOfOrNull { it.maxLocals } ?: 0

    /**
     * Response For Class (RFC): Total methods potentially executed in response to message.
     * RFC = methods in class + distinct external methods called directly.
     *
     * From Chidamber & Kemerer metrics suite (1994).
     * Threshold: <20 (simple), 20-100 (moderate), >100 (complex, harder to test/maintain).
     */
    val responseForClass: Int
        get() {
            // Count distinct external method calls (where toClass != this class)
            val externalCalls = methods.flatMap { method ->
                method.outgoingCalls
                    .filter { it.toClass != this.name }
                    .map { "${it.toClass}#${it.toMethod}" }
            }.distinct().size

            return methods.size + externalCalls
        }

    /**
     * Coupling Between Objects (CBO): Count of distinct classes coupled to this class.
     * Includes both afferent (classes depending on this) and efferent (classes this depends on).
     *
     * Different from efferentCoupling which counts dependency instances.
     * Threshold: 1-4 (good), 5-9 (acceptable), >9 (high coupling, fragile).
     */
    val couplingBetweenObjects: Int
        get() {
            val afferentClasses = incomingDependencies.map { it.from }.distinct()
            val efferentClasses = outgoingDependencies.map { it.to }.distinct()

            // Union of both sets (a class can be both afferent and efferent)
            return (afferentClasses + efferentClasses).distinct().size
        }

    /**
     * Tight Class Cohesion (TCC): Percentage of method pairs sharing field access.
     *
     * Formula: TCC = NP / (N × (N-1) / 2) where:
     * - NP = number of directly connected method pairs (share ≥1 field)
     * - N = number of methods
     *
     * Range: 0.0 (no cohesion) to 1.0 (perfect cohesion).
     * Only instance fields count. NaN (N/A) if the class has no instance fields or fewer than
     * 2 methods: there is no method pair or no state, so cohesion is undefined.
     */
    val tightClassCohesion: Double
        get() = calculateTCC()

    /**
     * Lack of Cohesion of Methods 4 (LCOM4):
     * Counts number of connected components in method-field access graph.
     *
     * Algorithm:
     * 1. Build graph where nodes = methods, edges = shared field access
     * 2. Count connected components using DFS
     *
     * Interpretation:
     * - LCOM4 = 1: Highly cohesive (all methods work together)
     * - LCOM4 > 1: Class should be split into LCOM4 separate classes
     *
     * Returns 1 if class has no fields or no methods (by definition cohesive).
     */
    val lackOfCohesionOfMethods4: Int
        get() = calculateLCOM4()

    private fun calculateLCOM4(): Int {
        val lcom4Methods = cohesionMethods()
        val instanceFieldNames = instanceFieldNames()
        // No methods or no instance state: undefined, reported as 1 (treated as cohesive)
        if (lcom4Methods.isEmpty() || instanceFieldNames.isEmpty()) return 1

        // Build field access graph: method -> set of instance fields accessed
        val methodFieldAccess = buildMethodFieldAccessMap(lcom4Methods, instanceFieldNames)

        // Build method connectivity graph
        val methodConnections = buildMethodConnectivityGraph(lcom4Methods, methodFieldAccess)

        // Count connected components using DFS
        return countConnectedComponents(methodConnections)
    }

    private fun isKotlinDataClassGenerated(name: String): Boolean =
        name.matches(Regex("component\\d+")) || name == "copy" || name == "copy\$default"

    private fun isConstructor(name: String): Boolean = name == "<init>"

    /**
     * Methods considered for cohesion: constructors (they initialize every field) and Kotlin
     * data-class generated methods are behaviorally meaningless here.
     */
    private fun cohesionMethods(): List<Method> =
        methods.filter { !isKotlinDataClassGenerated(it.name) && !isConstructor(it.name) }

    /** Cohesion is about shared instance state; static fields do not count. */
    private fun instanceFieldNames(): Set<String> =
        fields.filter { !it.isStatic }.map { it.name }.toSet()

    private fun calculateTCC(): Double {
        val tccMethods = cohesionMethods()
        val instanceFieldNames = instanceFieldNames()

        // Undefined without a method pair or without instance state
        if (tccMethods.size < 2 || instanceFieldNames.isEmpty()) return Double.NaN

        // Reuse field access map from LCOM4
        val methodFieldAccess = buildMethodFieldAccessMap(tccMethods, instanceFieldNames)

        // Count method pairs sharing at least one field
        val methodSignatures = tccMethods.map { it.signature }
        var connectedPairs = 0

        for (i in methodSignatures.indices) {
            val fields1 = methodFieldAccess[methodSignatures[i]] ?: continue

            for (j in (i + 1) until methodSignatures.size) {
                val fields2 = methodFieldAccess[methodSignatures[j]] ?: continue

                if (fields1.intersect(fields2).isNotEmpty()) {
                    connectedPairs++
                }
            }
        }

        // Total possible pairs: N × (N-1) / 2
        val totalPairs = tccMethods.size * (tccMethods.size - 1) / 2

        return if (methodFieldAccess.isEmpty()) 0.0 else connectedPairs.toDouble() / totalPairs
    }

    /**
     * Builds map of method -> fields accessed by that method.
     * Uses selfFieldAccesses recorded during bytecode parsing.
     */
    private fun buildMethodFieldAccessMap(
        methodList: List<Method>,
        instanceFieldNames: Set<String>
    ): Map<String, Set<String>> {
        return methodList
            .associate { it.signature to it.selfFieldAccesses.intersect(instanceFieldNames) }
            .filterValues { it.isNotEmpty() }
    }

    /**
     * Builds adjacency list: method -> set of connected methods.
     * Two methods are connected if they share at least one field or if one calls the other
     * (LCOM4 definition, Hitz & Montazeri 1995).
     */
    private fun buildMethodConnectivityGraph(
        methodList: List<Method>,
        methodFieldAccess: Map<String, Set<String>>
    ): Map<String, Set<String>> {
        val graph = mutableMapOf<String, MutableSet<String>>()
        val methodSignatures = methodList.map { it.signature }

        // Initialize all methods in graph
        methodSignatures.forEach { graph[it] = mutableSetOf() }

        // Add edges between methods that call each other
        methodList.forEach { caller ->
            caller.outgoingCalls
                .filter { call -> call.toClass == name && call.toMethod in graph && call.toMethod != caller.signature }
                .forEach { call ->
                    graph.getValue(caller.signature).add(call.toMethod)
                    graph.getValue(call.toMethod).add(caller.signature)
                }
        }

        // Add edges between methods that share fields
        methodSignatures.forEach { method1 ->
            val fields1 = methodFieldAccess[method1] ?: emptySet()
            if (fields1.isEmpty()) return@forEach

            methodSignatures.forEach { method2 ->
                if (method1 == method2) return@forEach
                val fields2 = methodFieldAccess[method2] ?: emptySet()
                if (fields1.intersect(fields2).isEmpty()) return@forEach

                graph[method1]?.add(method2)
                graph[method2]?.add(method1)
            }
        }

        return graph
    }

    /**
     * Counts connected components in undirected graph using DFS.
     */
    private fun countConnectedComponents(graph: Map<String, Set<String>>): Int {
        val visited = mutableSetOf<String>()
        var componentCount = 0

        graph.keys.forEach { node ->
            if (node !in visited) {
                componentCount++
                dfs(node, graph, visited)
            }
        }

        return componentCount
    }

    private fun dfs(
        node: String,
        graph: Map<String, Set<String>>,
        visited: MutableSet<String>
    ) {
        visited.add(node)
        graph[node]?.forEach { neighbor ->
            if (neighbor !in visited) {
                dfs(neighbor, graph, visited)
            }
        }
    }
}
