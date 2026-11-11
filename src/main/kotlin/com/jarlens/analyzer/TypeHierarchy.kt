package com.jarlens.analyzer

/**
 * Supertype relations of the classes inside the JAR (internal names, e.g. `com/example/Foo`).
 * Used to resolve method calls whose owner inherits the method instead of declaring it.
 */
data class TypeHierarchy(
    val superclassOf: Map<String, String> = emptyMap(),
    val interfacesOf: Map<String, List<String>> = emptyMap()
) {
    /**
     * Supertypes of [type] in JVM method resolution order (JVMS 5.4.3.3):
     * the superclass chain first, then all superinterfaces (breadth-first).
     */
    fun supertypesInResolutionOrder(type: String): List<String> {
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
