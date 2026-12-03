package com.github.chriskn.jarlens.parser

/** The weights of the class dependencies (see [ParsedClass.dependencyWeights]) after classes are merged. */
internal object DependencyWeights {
    /**
     * Sums the weights of the classes in the group under the rewritten names. A reference to the merged class
     * itself is dropped, as the dependency is. Members of the group are counted separately, so a member that names
     * two classes merged into one target counts twice for it.
     */
    fun merge(group: List<ParsedClass>, parentMap: Map<String, String>, mergedName: String): Map<String, Int> {
        val weights = mutableMapOf<String, Int>()
        group.forEach { cls ->
            cls.dependencyWeights.forEach { (dep, weight) ->
                val rewritten = parentMap[dep] ?: dep
                if (rewritten != mergedName) weights.merge(rewritten, weight, Int::plus)
            }
        }
        return weights
    }
}
