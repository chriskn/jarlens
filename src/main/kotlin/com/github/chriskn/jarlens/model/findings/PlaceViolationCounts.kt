package com.github.chriskn.jarlens.model.findings

/**
 * The violations of the result without the suppressed ones, counted once per package, class and method, so the
 * three tables agree with the summary (which counts the same violations in afterFilter). The catalog holds them,
 * so the writers only read.
 */
class PlaceViolationCounts private constructor(
    private val byPackage: Map<String, Int>,
    private val byClass: Map<String, Int>,
    private val byMethod: Map<List<String>, Int>,
    private val bySeverityPackage: Map<String, Map<Severity, Int>>,
    private val bySeverityClass: Map<String, Map<Severity, Int>>,
    private val bySeverityMethod: Map<List<String>, Map<Severity, Int>>
) {
    fun ofPackage(name: String): Int = byPackage[name] ?: 0

    fun ofClass(name: String): Int = byClass[name] ?: 0

    /** The total, then the counts of critical, high, medium and low violations. */
    fun rowOfPackage(name: String): List<Int> = row(bySeverityPackage[name], ofPackage(name))

    fun rowOfClass(name: String): List<Int> = row(bySeverityClass[name], ofClass(name))

    fun rowOfMethod(className: String, name: String, descriptor: String, declaringClass: String): List<Int> =
        row(
            bySeverityMethod[listOf(className, name, descriptor, declaringClass)],
            ofMethod(className, name, descriptor, declaringClass)
        )

    private fun row(bySeverity: Map<Severity, Int>?, total: Int): List<Int> =
        listOf(total) + SEVERITIES.map { bySeverity?.get(it) ?: 0 }

    /** [declaringClass] is the class the method was compiled into, as in the Declaring Class column. */
    fun ofMethod(className: String, name: String, descriptor: String, declaringClass: String): Int =
        byMethod[listOf(className, name, descriptor, declaringClass)] ?: 0

    companion object {
        fun of(catalog: ViolationCatalog): PlaceViolationCounts {
            val active = catalog.byCategory.values.flatten().filter { it.suppressed == null }
            val withClass = active.filter { it.location.`class` != null }
            val withMethod = withClass.filter { it.location.method != null }
            return PlaceViolationCounts(
                active.groupingBy { it.location.`package` }.eachCount(),
                withClass.groupingBy { it.location.`class`.orEmpty() }.eachCount(),
                withMethod.groupingBy(::methodKey).eachCount(),
                bySeverity(active) { it.location.`package` },
                bySeverity(withClass) { it.location.`class`.orEmpty() },
                bySeverity(withMethod, ::methodKey)
            )
        }

        private val SEVERITIES = listOf(Severity.CRITICAL, Severity.HIGH, Severity.MEDIUM, Severity.LOW)

        private fun methodKey(v: Violation): List<String> {
            val loc = v.location
            return listOf(
                loc.`class`.orEmpty(),
                loc.method.orEmpty(),
                loc.descriptor.orEmpty(),
                loc.declaringClass ?: loc.`class`.orEmpty()
            )
        }

        private fun <K> bySeverity(violations: List<Violation>, key: (Violation) -> K): Map<K, Map<Severity, Int>> =
            violations.groupBy(key).mapValues { (_, group) -> group.groupingBy { it.severity }.eachCount() }
    }
}
