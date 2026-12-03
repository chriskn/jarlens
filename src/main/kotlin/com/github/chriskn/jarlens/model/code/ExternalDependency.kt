package com.github.chriskn.jarlens.model.code

/**
 * A dependency of a class of the JAR on a class outside the JAR (a JDK class or a library).
 * The graph stays inside the JAR, so these dependencies change no cycle, Ca or Ce.
 *
 * @property from the class of the JAR (binary name)
 * @property to the class outside the JAR (binary name; a nested class keeps the `$` of its bytecode name)
 * @property toPackage the package of [to]
 * @property type the strongest dependency type from [from] to [to]
 * @property weight the members of [from] (header, fields, methods) that name [to], as for a class dependency
 * @property jdk true if [to] is in `java.`, `javax.`, `jdk.` or `sun.`
 */
data class ExternalDependency(
    val from: String,
    val to: String,
    val toPackage: String,
    val type: DependencyType,
    val weight: Int,
    val jdk: Boolean
) {
    companion object {
        private val JDK_PREFIXES = listOf("java.", "javax.", "jdk.", "sun.")

        fun isJdk(className: String): Boolean = JDK_PREFIXES.any { className.startsWith(it) }
    }
}
