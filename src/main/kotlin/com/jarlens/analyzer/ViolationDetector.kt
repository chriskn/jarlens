package com.jarlens.analyzer

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.JarSummary
import com.jarlens.model.llm.Location
import com.jarlens.model.llm.MetricViolation
import com.jarlens.model.llm.Severity
import com.jarlens.model.llm.Violation
import com.jarlens.model.llm.ViolationCatalog
import com.jarlens.model.llm.ViolationCategory
import com.jarlens.model.llm.ViolationSummary
import com.jarlens.model.llm.ViolationType

/**
 * Detects code quality violations based on metric thresholds.
 */
@Suppress("MagicNumber", "MaxLineLength")
class ViolationDetector(
    private val thresholds: ViolationThresholds = ViolationThresholds()
) {
    private var violationCounter = 0

    /**
     * Detect all violations in the analysis result.
     */
    fun detectAll(
        result: AnalysisResult.Success,
        summary: JarSummary
    ): ViolationCatalog {
        violationCounter = 0
        val violations = mutableListOf<Violation>()

        // Detect by category
        violations.addAll(detectStructuralViolations(result))
        violations.addAll(detectCouplingViolations(result, summary))
        violations.addAll(detectComplexityViolations(result))
        violations.addAll(detectCohesionViolations(result))

        return buildCatalog(violations)
    }

    /**
     * Detect structural violations (cycles, unstable packages).
     */
    private fun detectStructuralViolations(result: AnalysisResult.Success): List<Violation> {
        val violations = mutableListOf<Violation>()

        // Package cycles
        result.cycles.forEachIndexed { index, cycle ->
            violations.add(
                Violation(
                    id = "CYCLE_PKG_${String.format(java.util.Locale.US, "%03d", index + 1)}",
                    type = ViolationType.CIRCULAR_DEPENDENCY,
                    severity = Severity.CRITICAL,
                    category = ViolationCategory.STRUCTURAL,
                    title = "Circular dependency between packages",
                    description = "Packages ${cycle.joinToString(" → ")} form a circular dependency",
                    location = Location(`package` = cycle.first()),
                    metric = MetricViolation(
                        name = "Cycle Length",
                        value = cycle.cycleLength().toDouble(),
                        threshold = 0.0,
                        unit = "packages"
                    ),
                    impact = "Makes packages hard to test independently, prevents modularization, increases coupling",
                    suggestion = "Introduce a shared interface package or use dependency inversion to break the cycle",
                    relatedViolations = emptyList()
                )
            )
        }

        // Unstable packages
        result.packageMetrics.forEach { (packageName, metrics) ->
            if (metrics.instability > thresholds.instability) {
                violations.add(
                    Violation(
                        id = nextId("UNSTABLE_PKG"),
                        type = ViolationType.UNSTABLE_PACKAGE,
                        severity = Severity.MEDIUM,
                        category = ViolationCategory.COUPLING,
                        title = "Unstable package: $packageName",
                        description = "Package has instability of ${
                            String.format(java.util.Locale.US, "%.2f", metrics.instability)
                        }, exceeding threshold of ${thresholds.instability}",
                        location = Location(`package` = packageName),
                        metric = MetricViolation(
                            name = "Instability",
                            value = metrics.instability,
                            threshold = thresholds.instability
                        ),
                        impact = "High instability makes packages fragile and prone to breaking changes",
                        suggestion = "Reduce efferent coupling or increase afferent coupling to stabilize the package"
                    )
                )
            }
        }

        return violations
    }

    /**
     * Detect coupling violations (high CBO, high coupling packages).
     */
    @Suppress("LongMethod", "UnusedParameter")
    private fun detectCouplingViolations(
        result: AnalysisResult.Success,
        summary: JarSummary
    ): List<Violation> {
        val violations = mutableListOf<Violation>()
        val allClasses = result.packages.flatMap { it.classes }

        // High coupling classes
        allClasses.forEach { clazz ->
            if (clazz.couplingBetweenObjects > thresholds.cbo) {
                violations.add(
                    Violation(
                        id = nextId("HIGH_CBO"),
                        type = ViolationType.HIGH_COUPLING_CLASS,
                        severity = determineSeverity(
                            clazz.couplingBetweenObjects.toDouble(),
                            thresholds.cbo.toDouble(),
                            thresholds.cbo * 2.0
                        ),
                        category = ViolationCategory.COUPLING,
                        title = "High coupling class: ${clazz.name}",
                        description = "Class has CBO of ${clazz.couplingBetweenObjects}, exceeding threshold of ${thresholds.cbo}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "CBO",
                            value = clazz.couplingBetweenObjects.toDouble(),
                            threshold = thresholds.cbo.toDouble()
                        ),
                        impact = "High coupling makes classes hard to change and test in isolation",
                        suggestion = "Apply dependency inversion, introduce interfaces, or split responsibilities"
                    )
                )
            }
        }

        // Highly coupled packages
        result.packages.forEach { pkg ->
            if (pkg.classes.isNotEmpty()) {
                val avgCBO = pkg.classes.map { it.couplingBetweenObjects }.average()
                if (avgCBO > thresholds.cbo) {
                    violations.add(
                        Violation(
                            id = nextId("HIGH_PKG_COUPLING"),
                            type = ViolationType.HIGH_COUPLING_PACKAGE,
                            severity = Severity.MEDIUM,
                            category = ViolationCategory.COUPLING,
                            title = "Highly coupled package: ${pkg.name}",
                            description = "Package has average CBO of ${
                                String.format(java.util.Locale.US, "%.1f", avgCBO)
                            }, exceeding threshold of ${thresholds.cbo}",
                            location = Location(`package` = pkg.name),
                            metric = MetricViolation(
                                name = "Average CBO",
                                value = avgCBO,
                                threshold = thresholds.cbo.toDouble()
                            ),
                            impact = "Package-level coupling makes the package hard to reuse and maintain",
                            suggestion = "Refactor to reduce inter-class dependencies within the package"
                        )
                    )
                }
            }
        }

        return violations
    }

    /**
     * Detect complexity violations (god classes, high complexity methods).
     */
    @Suppress("LongMethod")
    private fun detectComplexityViolations(result: AnalysisResult.Success): List<Violation> {
        val violations = mutableListOf<Violation>()
        val allClasses = result.packages.flatMap { it.classes }
        val allMethods = allClasses.flatMap { clazz -> clazz.methods.map { clazz to it } }

        // God classes
        allClasses.forEach { clazz ->
            if (clazz.weightedMethodsPerClass > thresholds.wmc) {
                violations.add(
                    Violation(
                        id = nextId("GOD_CLASS"),
                        type = ViolationType.GOD_CLASS,
                        severity = determineSeverity(
                            clazz.weightedMethodsPerClass.toDouble(),
                            thresholds.wmc.toDouble(),
                            thresholds.wmc * 2.0
                        ),
                        category = ViolationCategory.COMPLEXITY,
                        title = "God class detected: ${clazz.name}",
                        description = "Class has WMC of ${clazz.weightedMethodsPerClass}, far exceeding threshold of ${thresholds.wmc}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "WMC",
                            value = clazz.weightedMethodsPerClass.toDouble(),
                            threshold = thresholds.wmc.toDouble()
                        ),
                        impact = "God classes are hard to test, maintain, and understand. They violate Single Responsibility Principle.",
                        suggestion = "Consider splitting into multiple cohesive classes based on responsibility groups"
                    )
                )
            }
        }

        // High complexity methods
        allMethods.forEach { (clazz, method) ->
            if (method.cyclomaticComplexity > thresholds.cc) {
                violations.add(
                    Violation(
                        id = nextId("HIGH_CC"),
                        type = ViolationType.HIGH_COMPLEXITY_METHOD,
                        severity = determineSeverity(
                            method.cyclomaticComplexity.toDouble(),
                            thresholds.cc.toDouble(),
                            thresholds.cc * 2.0
                        ),
                        category = ViolationCategory.COMPLEXITY,
                        title = "High complexity method: ${method.name}",
                        description = "Method has cyclomatic complexity of ${method.cyclomaticComplexity}, exceeding threshold of ${thresholds.cc}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            method = method.name,
                            descriptor = method.descriptor,
                            declaringClass = clazz.declaringClassOf(method),
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "Cyclomatic Complexity",
                            value = method.cyclomaticComplexity.toDouble(),
                            threshold = thresholds.cc.toDouble()
                        ),
                        impact = "High complexity methods are hard to test and understand, increasing bug risk",
                        suggestion = "Extract logic into smaller methods or use polymorphism to reduce branches"
                    )
                )
            }
        }

        return violations
    }

    /**
     * Detect cohesion violations (low cohesion classes).
     */
    private fun detectCohesionViolations(result: AnalysisResult.Success): List<Violation> {
        val violations = mutableListOf<Violation>()
        val allClasses = result.packages.flatMap { it.classes }

        // Low cohesion classes
        allClasses.forEach { clazz ->
            if (clazz.lackOfCohesionOfMethods4 > thresholds.lcom4) {
                violations.add(
                    Violation(
                        id = nextId("LOW_COHESION"),
                        type = ViolationType.LOW_COHESION_CLASS,
                        severity = determineSeverity(
                            clazz.lackOfCohesionOfMethods4.toDouble(),
                            thresholds.lcom4.toDouble(),
                            thresholds.lcom4 * 3.0
                        ),
                        category = ViolationCategory.COHESION,
                        title = "Low cohesion class: ${clazz.name}",
                        description = "Class has LCOM4 of ${clazz.lackOfCohesionOfMethods4}, exceeding threshold of ${thresholds.lcom4}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "LCOM4",
                            value = clazz.lackOfCohesionOfMethods4.toDouble(),
                            threshold = thresholds.lcom4.toDouble()
                        ),
                        impact = "Low cohesion indicates the class has unrelated responsibilities that should be separated",
                        suggestion = "Split the class into multiple cohesive classes, each with a single responsibility"
                    )
                )
            }
        }

        return violations
    }

    /**
     * Build violation catalog from list of violations.
     */
    private fun buildCatalog(violations: List<Violation>): ViolationCatalog {
        val summary = ViolationSummary(
            total = violations.size,
            critical = violations.count { it.severity == Severity.CRITICAL },
            high = violations.count { it.severity == Severity.HIGH },
            medium = violations.count { it.severity == Severity.MEDIUM },
            low = violations.count { it.severity == Severity.LOW }
        )

        val byCategory = violations.groupBy { it.category.name }
        val byPackage = violations.groupBy { it.location.`package` }
        val topCritical = violations
            .sortedWith(
                compareBy<Violation> { severityOrder(it.severity) }
                    .thenByDescending { it.metric.value }
            )
            .take(TOP_CRITICAL_COUNT)

        return ViolationCatalog(
            summary = summary,
            byCategory = byCategory,
            byPackage = byPackage,
            topCritical = topCritical
        )
    }

    private fun findPackageName(result: AnalysisResult.Success, clazz: Class): String {
        return result.packages.find { it.classes.contains(clazz) }?.name ?: "unknown"
    }

    private fun determineSeverity(value: Double, threshold: Double, criticalThreshold: Double): Severity {
        return when {
            value >= criticalThreshold -> Severity.HIGH
            value >= threshold * 1.5 -> Severity.MEDIUM
            else -> Severity.LOW
        }
    }

    private fun severityOrder(severity: Severity): Int = when (severity) {
        Severity.CRITICAL -> 0
        Severity.HIGH -> 1
        Severity.MEDIUM -> 2
        Severity.LOW -> 3
    }

    private fun nextId(prefix: String): String {
        violationCounter++
        return "${prefix}_${String.format(java.util.Locale.US, "%03d", violationCounter)}"
    }

    companion object {
        private const val TOP_CRITICAL_COUNT = 10
    }
}

/**
 * Violation detection thresholds.
 */
data class ViolationThresholds(
    val wmc: Int = 50,
    val cc: Int = 10,
    val instability: Double = 0.8,
    val cbo: Int = 10,
    val lcom4: Int = 2,
    val cohesionMin: Double = 1.5,
    val cohesionMax: Double = 4.0
)
