package com.jarlens.export.table

import com.jarlens.model.AnalysisResult

/**
 * The package dependencies for package-dependencies.csv, the Excel sheet `Package Dependencies` and
 * package-dependencies.json: one row per pair of packages with a class dependency from the first to the second.
 */
internal object PackageDependencyRows {
    val COLUMNS: List<Pair<String, String>> = listOf(
        "From" to "Package that depends on the other",
        "To" to "Package it depends on",
        "Classes" to "Number of class dependencies from the first package to the second"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The edges of the package graph, in the order the code graph holds them. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.graph.packageDependencies().map { listOf(it.from, it.to, it.classCount) }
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
            "DEPENDENCY"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** The edges of the class graph, class by class in the order of the code graph. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.graph.classes().flatMap { cls ->
            result.graph.dependenciesOf(cls).map { (target, type) -> listOf(cls.name, target.name, type.name) }
        }
}
