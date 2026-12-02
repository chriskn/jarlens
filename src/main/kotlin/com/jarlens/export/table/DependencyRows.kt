package com.jarlens.export.table

import com.jarlens.analysis.AnalysisResult

private val COMPONENT_OF_EDGE: Pair<String, String> =
    "Component" to "Id of the cycle component both ends are in (cycle-components.csv); empty if the ends are in " +
        "different components or in none"

private val CYCLIC: Pair<String, String> =
    "Cyclic" to "true if both ends are in the same cycle component: the dependency is part of a tangle"

/** The component both ends are in, empty if they are in different components or in none. */
private fun sharedComponent(from: String, to: String, componentOf: (String) -> String): String =
    componentOf(from).takeIf { it.isNotEmpty() && it == componentOf(to) }.orEmpty()

/**
 * The package dependencies for package-dependencies.csv, the Excel sheet `Package Dependencies` and
 * package-dependencies.json: one row per pair of packages with a class dependency from the first to the second.
 */
internal object PackageDependencyRows {
    val COLUMNS: List<Pair<String, String>> = listOf(
        "From" to "Package that depends on the other",
        "To" to "Package it depends on",
        "Classes" to "Number of class dependencies from the first package to the second",
        COMPONENT_OF_EDGE,
        CYCLIC
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The edges of the package graph, in the order the code graph holds them. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.graph.packageDependencies().map {
            val component = sharedComponent(it.from, it.to, result.cycleComponents::packageComponent)
            listOf(it.from, it.to, it.classCount, component, component.isNotEmpty())
        }
}

/**
 * The class dependencies for class-dependencies.csv, the Excel sheet `Class Dependencies` and
 * class-dependencies.json: one row per pair of classes, with the strongest dependency type between them.
 */
internal object ClassDependencyRows {
    val COLUMNS: List<Pair<String, String>> = listOf(
        "From" to "Class that depends on the other",
        "To" to "Class it depends on",
        "Type" to "Strongest dependency from the first class to the second: INHERITANCE, COMPOSITION, ANNOTATION or " +
            "DEPENDENCY",
        COMPONENT_OF_EDGE,
        CYCLIC,
        "Weight" to "Members of the first class (class header, each field, each method incl. lambda bodies) that " +
            "name the second class; a member counts once however often it names it"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The edges of the class graph, class by class in the order of the code graph. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.graph.classes().flatMap { cls ->
            val weights = result.graph.weightsOf(cls)
            result.graph.dependenciesOf(cls).map { (target, type) ->
                val component = sharedComponent(cls.name, target.name, result.cycleComponents::classComponent)
                listOf(cls.name, target.name, type.name, component, component.isNotEmpty(), weights.getValue(target))
            }
        }
}

/**
 * The dependencies on classes outside the JAR for external-dependencies.csv, the Excel sheet `External Dependencies`
 * and external-dependencies.json: one row per class of the JAR and class it depends on outside the JAR.
 */
internal object ExternalDependencyRows {
    const val SHEET = "External Dependencies"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "From" to "Class of the JAR that depends on the other",
        "To" to "Class outside the JAR it depends on (a nested class keeps the $ of its bytecode name)",
        "To Package" to "Package of the class outside the JAR",
        "Type" to "Strongest dependency from the first class to the second: INHERITANCE, COMPOSITION, ANNOTATION or " +
            "DEPENDENCY",
        "Weight" to "Members of the first class (class header, each field, each method incl. lambda bodies) that " +
            "name the second class; a member counts once however often it names it",
        "JDK" to "true if the second class is in java., javax., jdk. or sun."
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The dependencies in the order of the classes of classes.csv. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.externalDependencies.map { listOf(it.from, it.to, it.toPackage, it.type.name, it.weight, it.jdk) }
}
