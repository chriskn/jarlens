package com.github.chriskn.jarlens.model.findings

/**
 * Catalog of all violations detected during analysis.
 */
data class ViolationCatalog(
    val summary: ViolationSummary,
    val byCategory: Map<String, List<Violation>>,
    val byPackage: Map<String, List<Violation>>,
    val topCritical: List<Violation> // Top 10 most severe
) {
    /** The counts per package, class and method without the suppressed violations, made once for all writers. */
    val placeCounts: PlaceViolationCounts by lazy { PlaceViolationCounts.of(this) }
}

/**
 * Summary of violation counts by severity.
 */
data class ViolationSummary(
    val total: Int,
    val critical: Int,
    val high: Int,
    val medium: Int,
    val low: Int
)
