package com.github.chriskn.jarlens.filter

/**
 * Filter for excluding packages and classes from JAR analysis.
 *
 * Filtered items are completely removed from results and do not influence any metrics.
 *
 * @property packagePrefixes List of package prefixes to exclude (e.g., "com.generated")
 * @property classPatterns List of class name patterns with glob support (e.g., "*.Builder")
 */
data class ExclusionFilter(
    val packagePrefixes: List<String> = emptyList(),
    val classPatterns: List<String> = emptyList()
) {
    /**
     * Check if a class should be excluded from analysis.
     *
     * @param internalName Class name in ASM internal format (com/example/Foo)
     * @return true if the class should be excluded
     */
    fun shouldExclude(internalName: String): Boolean {
        val dottedName = internalName.replace('/', '.')

        // Check package prefixes
        val matchesPackagePrefix = packagePrefixes.any { prefix ->
            dottedName.startsWith("$prefix.") || dottedName == prefix
        }
        if (matchesPackagePrefix) {
            return true
        }

        // Check glob patterns (* wildcard)
        return classRegexes.any { regex -> regex.matches(dottedName) }
    }

    val isEmpty: Boolean get() = packagePrefixes.isEmpty() && classPatterns.isEmpty()

    // Compiled once; declared in the class body, so not part of equals/hashCode
    private val classRegexes: List<Regex> = classPatterns.map { globToRegex(it) }

    companion object {
        val NONE = ExclusionFilter()

        /** Only `*` is a wildcard; every other character is matched literally. */
        private fun globToRegex(pattern: String): Regex =
            Regex(pattern.split('*').joinToString(".*") { Regex.escape(it) })
    }
}
