package com.jarlens.analysis.judgment

import com.jarlens.analysis.AnalysisResult
import com.jarlens.analysis.thresholds.ThresholdLoader
import com.jarlens.model.code.Class
import com.jarlens.model.findings.Location
import com.jarlens.model.findings.MetricViolation
import com.jarlens.model.findings.Severity
import com.jarlens.model.findings.Violation
import com.jarlens.model.findings.ViolationCatalog
import com.jarlens.model.findings.ViolationCategory
import com.jarlens.model.findings.ViolationSummary
import com.jarlens.model.findings.ViolationType
import com.jarlens.model.metrics.MetricMetadata
import com.jarlens.model.structure.CycleComponent
import com.jarlens.model.structure.CycleLevel
import com.jarlens.model.thresholds.ThresholdConfig

/**
 * Detects code quality violations based on metric thresholds.
 */
@Suppress("MagicNumber", "MaxLineLength", "TooManyFunctions") // one function per violation family
class ViolationDetector(
    private val thresholds: ThresholdConfig = ThresholdLoader.defaults()
) {
    private var violationCounter = 0
    private val suppression = ViolationSuppression(thresholds.suppression, thresholds::isDataHolder)

    private fun isAcceptable(id: String, value: Double) = thresholds.evaluate(id, value).acceptable

    /** The severity the threshold of [id] gives a value outside its acceptable range. */
    private fun severityOf(id: String, value: Double): Severity =
        thresholds.evaluate(id, value).severity?.let { Severity.valueOf(it.name) } ?: Severity.LOW

    /** The number the acceptable range of [id] compares with (`<` and `<=` alike): the limit the violation texts name. */
    private fun limitOf(id: String): Double =
        checkNotNull(thresholds[id]?.acceptable) { "No acceptable range for $id" }.limit

    private fun limitText(id: String): String =
        limitOf(id).let { if (it == it.toInt().toDouble()) it.toInt().toString() else it.toString() }

    /**
     * Detect all violations in the analysis result.
     */
    fun detectAll(result: AnalysisResult.Success): ViolationCatalog {
        violationCounter = 0
        val violations = mutableListOf<Violation>()

        // Detect by category
        violations.addAll(detectStructuralViolations(result))
        violations.addAll(detectCouplingViolations(result))
        violations.addAll(detectComplexityViolations(result))
        violations.addAll(detectCohesionViolations(result))

        return buildCatalog(suppression.mark(result, violations))
    }

    /**
     * Detect structural violations (cycles, unstable packages).
     */
    private fun detectStructuralViolations(result: AnalysisResult.Success): List<Violation> {
        val violations = mutableListOf<Violation>()

        // Cycle components: one violation per tangle, not per path; an outer class with only its nested classes has none
        result.cycleComponents.packages.forEach { violations.add(componentViolation(it)) }
        result.cycleComponents.classes.filterNot { it.parentChildOnly }.forEach {
            violations.add(
                componentViolation(it)
            )
        }

        // Unstable packages
        result.packages.forEach { pkg ->
            val packageName = pkg.name
            val instability = result.valuesOf(pkg)[MetricMetadata.INSTABILITY_PKG]
            if (!isAcceptable("instabilityPkg", instability)) {
                violations.add(
                    Violation(
                        id = nextId("UNSTABLE_PKG"),
                        type = ViolationType.UNSTABLE_PACKAGE,
                        severity = Severity.MEDIUM,
                        category = ViolationCategory.COUPLING,
                        title = "Unstable package: $packageName",
                        description = "Package has instability of ${
                            String.format(java.util.Locale.US, "%.2f", instability)
                        }, exceeding threshold of ${limitText("instabilityPkg")}",
                        location = Location(`package` = packageName),
                        metric = MetricViolation(
                            name = "Instability",
                            value = instability,
                            threshold = limitOf("instabilityPkg")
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
    // TODO Refactor: extract violation creation. remove suppress
    @Suppress("LongMethod")
    private fun detectCouplingViolations(result: AnalysisResult.Success): List<Violation> {
        val violations = mutableListOf<Violation>()
        val allClasses = result.packages.flatMap { it.classes }

        // High coupling classes
        allClasses.forEach { clazz ->
            if (!isAcceptable(
                    "couplingBetweenObjects",
                    // TODO Refactor: thats complicated. refactor. at least asign to variable

                    (result.valuesOf(clazz).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS)).toDouble()
                )
            ) {
                violations.add(
                    Violation(
                        id = nextId("HIGH_CBO"),
                        type = ViolationType.HIGH_COUPLING_CLASS,
                        severity = severityOf(
                            "couplingBetweenObjects",
                            result.valuesOf(clazz).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS).toDouble()
                        ),
                        category = ViolationCategory.COUPLING,
                        title = "High coupling class: ${clazz.name}",
                        description = "Class has CBO of ${result.valuesOf(
                            clazz
                        ).int(
                            MetricMetadata.COUPLING_BETWEEN_OBJECTS
                        )}, exceeding threshold of ${limitText("couplingBetweenObjects")}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "CBO",
                            value = result.valuesOf(clazz).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS).toDouble(),
                            threshold = limitOf("couplingBetweenObjects")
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
                val avgCBO = result.valuesOf(pkg)[MetricMetadata.AVG_CBO_PKG]
                if (!isAcceptable("avgCboPkg", avgCBO)) {
                    violations.add(
                        Violation(
                            id = nextId("HIGH_PKG_COUPLING"),
                            type = ViolationType.HIGH_COUPLING_PACKAGE,
                            severity = severityOf("avgCboPkg", avgCBO),
                            category = ViolationCategory.COUPLING,
                            title = "Highly coupled package: ${pkg.name}",
                            description = "Package has average CBO of ${
                                String.format(java.util.Locale.US, "%.1f", avgCBO)
                            }, exceeding threshold of ${limitText("avgCboPkg")}",
                            location = Location(`package` = pkg.name),
                            metric = MetricViolation(
                                name = "Average CBO",
                                value = avgCBO,
                                threshold = limitOf("avgCboPkg")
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
            if (!isAcceptable(
                    "weightedMethodsPerClass",
                    (result.valuesOf(clazz).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)).toDouble()
                )
            ) {
                violations.add(
                    Violation(
                        id = nextId("GOD_CLASS"),
                        type = ViolationType.GOD_CLASS,
                        severity = severityOf(
                            "weightedMethodsPerClass",
                            result.valuesOf(clazz).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS).toDouble()
                        ),
                        category = ViolationCategory.COMPLEXITY,
                        title = "God class detected: ${clazz.name}",
                        description = "Class has WMC of ${result.valuesOf(
                            clazz
                        ).int(
                            MetricMetadata.WEIGHTED_METHODS_PER_CLASS
                        )}, far exceeding threshold of ${limitText("weightedMethodsPerClass")}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "WMC",
                            value = result.valuesOf(clazz).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS).toDouble(),
                            threshold = limitOf("weightedMethodsPerClass")
                        ),
                        impact = "God classes are hard to test, maintain, and understand. They violate Single Responsibility Principle.",
                        suggestion = "Consider splitting into multiple cohesive classes based on responsibility groups"
                    )
                )
            }
        }

        // High complexity methods
        allMethods.forEach { (clazz, method) ->
            if (!isAcceptable("cyclomaticComplexity", (method.cyclomaticComplexity).toDouble())) {
                violations.add(
                    Violation(
                        id = nextId("HIGH_CC"),
                        type = ViolationType.HIGH_COMPLEXITY_METHOD,
                        severity = severityOf("cyclomaticComplexity", method.cyclomaticComplexity.toDouble()),
                        category = ViolationCategory.COMPLEXITY,
                        title = "High complexity method: ${method.name}",
                        description = "Method has cyclomatic complexity of ${method.cyclomaticComplexity}, exceeding threshold of ${limitText(
                            "cyclomaticComplexity"
                        )}",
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
                            threshold = limitOf("cyclomaticComplexity")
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
            if (!isAcceptable("lcom4", (result.valuesOf(clazz).int(MetricMetadata.LCOM4)).toDouble())) {
                violations.add(
                    Violation(
                        id = nextId("LOW_COHESION"),
                        type = ViolationType.LOW_COHESION_CLASS,
                        severity = severityOf("lcom4", result.valuesOf(clazz).int(MetricMetadata.LCOM4).toDouble()),
                        category = ViolationCategory.COHESION,
                        title = "Low cohesion class: ${clazz.name}",
                        description = "Class has LCOM4 of ${result.valuesOf(
                            clazz
                        ).int(MetricMetadata.LCOM4)}, exceeding threshold of ${limitText("lcom4")}",
                        location = Location(
                            `package` = findPackageName(result, clazz),
                            `class` = clazz.name,
                            classKind = clazz.kind.label
                        ),
                        metric = MetricViolation(
                            name = "LCOM4",
                            value = result.valuesOf(clazz).int(MetricMetadata.LCOM4).toDouble(),
                            threshold = limitOf("lcom4")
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
            .let { sorted -> thresholds.summaryLists.topCriticalCount?.let(sorted::take) ?: sorted }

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

    private fun severityOrder(severity: Severity): Int = when (severity) {
        Severity.CRITICAL -> 0
        Severity.HIGH -> 1
        Severity.MEDIUM -> 2
        Severity.LOW -> 3
    }

    /**
     * The circular dependency violation of one cycle component. Its value is the size of the component, its cycle the
     * hubs; the threshold that gives its severity depends on the level, on the kind of tangle (a package with its
     * direct sub-packages is the cheapest to fix) and, for classes, on whether the classes share a package.
     */
    private fun componentViolation(component: CycleComponent): Violation {
        val packages = component.level == CycleLevel.PACKAGE
        val unit = if (packages) "packages" else "classes"
        val thresholdId = when {
            packages && component.parentChildOnly -> "packageParentChildComponent"
            packages -> "packageComponentSize"
            component.members.map(::packageOf).distinct().size == 1 -> "classComponentWithinPackage"
            else -> "classComponentAcrossPackages"
        }
        val hubs = component.hubs.map { it.name }
        return Violation(
            id = component.id,
            type = ViolationType.CIRCULAR_DEPENDENCY,
            severity = severityOf(thresholdId, component.size.toDouble()),
            category = ViolationCategory.STRUCTURAL,
            title = "Circular dependency between ${component.size} $unit",
            description = "${component.size} $unit form a tangle of ${component.paths} cycles; " +
                "the hubs are ${hubs.joinToString(", ")}",
            location = Location(`package` = hubs.firstOrNull()?.let { if (packages) it else packageOf(it) }.orEmpty()),
            metric = MetricViolation(
                name = "Component Size",
                value = component.size.toDouble(),
                threshold = limitOf(thresholdId),
                unit = unit
            ),
            impact = "Makes the $unit hard to test independently, prevents modularization, increases coupling",
            suggestion = "Cut the back edges of the component in cycle-components first; introduce a shared " +
                "interface package or use dependency inversion",
            cycle = hubs
        )
    }

    private fun packageOf(className: String): String = className.substringBeforeLast('.', "")
    private fun nextId(prefix: String): String {
        violationCounter++
        return "${prefix}_${String.format(java.util.Locale.US, "%03d", violationCounter)}"
    }
}
