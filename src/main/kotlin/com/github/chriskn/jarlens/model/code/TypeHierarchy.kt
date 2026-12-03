package com.github.chriskn.jarlens.model.code

/**
 * Supertype relations of the classes inside the JAR (internal names, e.g. `com/example/Foo`).
 * Used to resolve method calls whose owner inherits the method instead of declaring it, and field
 * accesses whose owner inherits the field.
 */
data class TypeHierarchy(
    val superclassOf: Map<String, String> = emptyMap(),
    val interfacesOf: Map<String, List<String>> = emptyMap()
) {
    // Every call record of the JAR is resolved through here, so each type's supertypes are computed once
    private val supertypeCache = HashMap<String, List<String>>()

    /**
     * Supertypes of [type] in JVM method resolution order (JVMS 5.4.3.3):
     * the superclass chain first, then all superinterfaces (breadth-first).
     */
    fun supertypesInResolutionOrder(type: String): List<String> =
        supertypeCache.getOrPut(type) { computeSupertypes(type) }

    /**
     * The type that declares a member: [type] itself if [declares] holds for it, otherwise the first of
     * its supertypes in resolution order that does. Null if no type in the JAR declares it.
     */
    fun firstDeclaring(type: String, declares: (String) -> Boolean): String? =
        if (declares(type)) type else supertypesInResolutionOrder(type).firstOrNull(declares)

    private fun computeSupertypes(type: String): List<String> {
        val superclasses = mutableListOf<String>()
        var current = superclassOf[type]
        while (current != null && current != type && current !in superclasses) {
            superclasses.add(current)
            current = superclassOf[current]
        }

        val interfaces = LinkedHashSet<String>()
        val queue = ArrayDeque((listOf(type) + superclasses).flatMap { interfacesOf[it].orEmpty() })
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (interfaces.add(next)) {
                queue.addAll(interfacesOf[next].orEmpty())
            }
        }
        return superclasses + interfaces
    }
}
