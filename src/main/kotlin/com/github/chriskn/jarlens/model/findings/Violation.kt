package com.github.chriskn.jarlens.model.findings

/**
 * Represents a code quality violation detected during analysis.
 */
data class Violation(
    val id: String, // e.g., "GOD_CLASS_001"
    val type: ViolationType,
    val severity: Severity,
    val category: ViolationCategory,
    val title: String, // e.g., "God class detected: UserService"
    val description: String, // Explanation
    val location: Location,
    val metric: MetricViolation,
    val impact: String, // What problems this causes
    val suggestion: String? = null, // Actionable recommendation
    val relatedViolations: List<String> = emptyList(), // Related violation IDs
    val cycle: List<String> = emptyList(), // The closed path of a circular dependency; empty for other violations
    // Why the violation is expected for the kind of class (kind:DataClass, rule:wmc-cbo, ...); null if it is a finding
    val suppressed: String? = null,
    val frameworkInstantiated: List<String> = emptyList() // How a framework creates the class of the violation
)

/**
 * Types of violations that can be detected.
 */
enum class ViolationType {
    GOD_CLASS,
    HIGH_COMPLEXITY_METHOD,
    LOW_COHESION_CLASS,
    CIRCULAR_DEPENDENCY,
    UNSTABLE_PACKAGE,
    HIGH_COUPLING_CLASS,
    HIGH_COUPLING_PACKAGE
}

/**
 * Severity levels for violations.
 */
enum class Severity { CRITICAL, HIGH, MEDIUM, LOW }

/**
 * Categories of violations.
 */
enum class ViolationCategory { STRUCTURAL, COUPLING, COMPLEXITY, COHESION }

/**
 * Location of a violation in the codebase.
 */
data class Location(
    val `package`: String,
    val `class`: String? = null,
    val method: String? = null,
    val descriptor: String? = null, // JVM descriptor of the method (tells overloads apart); null for others
    val declaringClass: String? = null, // Class the method was compiled into (tells merged methods apart)
    val classKind: String? = null // Kind of the class (FileFacade, DataClass, ...); null for package violations
)

/**
 * Metric that triggered the violation.
 */
data class MetricViolation(
    val name: String, // e.g., "WMC"
    val value: Double,
    val threshold: Double,
    val unit: String? = null
)
