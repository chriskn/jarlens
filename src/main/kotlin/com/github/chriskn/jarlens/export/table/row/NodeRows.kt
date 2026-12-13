package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success

/**
 * The nodes of the graph for nodes.csv, the Excel sheet `Nodes` and nodes.json: one row per package, per class and per
 * class outside the JAR that a class depends on (external-dependencies.csv). With class-dependencies.csv and
 * external-dependencies.csv as edges, a graph tool loads the graph without a join on classes.csv; the metrics join by
 * name.
 */
internal object NodeRows {
    const val SHEET = "Nodes"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Name" to "Package, class or external class (the name used in the other files)",
        "Level" to "package, class or external (a class outside the JAR)",
        "Kind" to "Class kind of a class (the Kind of the class table). Empty for a package and an external class",
        "Package" to "Package of a class or external class. Empty for a package",
        "External" to "true for a class outside the JAR"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** Packages, then classes (the order of packages.csv and classes.csv), then the external classes. */
    fun rows(result: Success): List<List<Any>> {
        val packages = result.packages.map { listOf(it.name, "package", "", "", false) }
        val classes = result.packages.flatMap { pkg ->
            pkg.classes.map { listOf(it.name, "class", it.kind.label, pkg.name, false) }
        }
        val externals = result.externalDependencies.distinctBy { it.to }
            .map { listOf(it.to, "external", "", it.toPackage, true) }
        return packages + classes + externals
    }
}
