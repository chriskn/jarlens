package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success

/** Column header and description of the violation count that packages, classes and methods carry. */
internal val VIOLATIONS_COLUMN: Pair<String, String> = "Violations" to
    "Number of violations at this place, without the suppressed ones (violations.csv lists them all). " +
    "A package counts every violation of its classes and methods, a class those of its methods."

/**
 * The violations of the result without the suppressed ones, counted once per package, class and method, so the
 * three tables agree with the summary (which counts the same violations in afterFilter).
 */
internal class ViolationCounts private constructor(
    private val byPackage: Map<String, Int>,
    private val byClass: Map<String, Int>,
    private val byMethod: Map<List<String>, Int>
) {
    fun ofPackage(name: String): Int = byPackage[name] ?: 0

    fun ofClass(name: String): Int = byClass[name] ?: 0

    /** [declaringClass] is the class the method was compiled into, as in the Declaring Class column. */
    fun ofMethod(className: String, name: String, descriptor: String, declaringClass: String): Int =
        byMethod[listOf(className, name, descriptor, declaringClass)] ?: 0

    companion object {
        fun of(result: Success): ViolationCounts {
            val active = ViolationRows.violations(result).filter { it.suppressed == null }
            return ViolationCounts(
                active.groupingBy { it.location.`package` }.eachCount(),
                active.mapNotNull { it.location.`class` }.groupingBy { it }.eachCount(),
                active.filter { it.location.`class` != null && it.location.method != null }
                    .groupingBy { v ->
                        val loc = v.location
                        listOf(
                            loc.`class`.orEmpty(),
                            loc.method.orEmpty(),
                            loc.descriptor.orEmpty(),
                            loc.declaringClass ?: loc.`class`.orEmpty()
                        )
                    }.eachCount()
            )
        }
    }
}
