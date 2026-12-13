package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success

/**
 * The compiler-generated methods that methods.csv leaves out, for synthetic-methods.csv, the Excel sheet
 * `Synthetic Methods` and synthetic-methods.json. The key columns are those of methods.csv, so a tool that joins a
 * finding of another analyzer (SpotBugs: `equals(Object)`, `compareTo(Object)`) by class, method and descriptor finds
 * the method in one of the two files. No metric is computed for these methods.
 */
internal object SyntheticMethodRows {
    const val SHEET = "Synthetic Methods"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Package" to "Package of the class",
        "Class" to "Fully qualified name of the class. Anonymous classes, and nested classes when they " +
            "are merged, are merged into it (see Declaring Class)",
        "Method" to "Method name, e.g. compareTo (bridge), \$values, access\$000, foo\$default",
        "Descriptor" to "JVM descriptor: parameter and return types, e.g. (Ljava/lang/Object;)I",
        "Kind" to "BRIDGE (ACC_BRIDGE: a generic or covariant override) or SYNTHETIC (ACC_SYNTHETIC: accessor, " +
            "enum \$values, Kotlin default-argument stub). Lambda bodies are in the method table",
        "Declaring Class" to "Class the method was compiled into: the class itself, or a merged anonymous or " +
            "nested class"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** In package, class and method order, as methods.csv. */
    fun rows(result: Success): List<List<Any>> =
        result.packages.flatMap { pkg ->
            pkg.classes.flatMap { cls ->
                cls.syntheticMethods.map { method ->
                    listOf(
                        pkg.name,
                        cls.name,
                        method.name,
                        method.descriptor,
                        method.kind.name,
                        method.declaringClass ?: cls.name
                    )
                }
            }
        }
}
