package com.jarlens.export.dto

import kotlinx.serialization.Serializable

/**
 * Root data transfer object for complete analysis results.
 * Includes summary metrics and full package details.
 */
@Serializable
data class AnalysisReportDto(
    val timestamp: String, // ISO-8601 format
    val totalPackages: Int,
    val totalClasses: Int,
    val cycleCount: Int,
    val packages: List<PackageMetricsDto>,
    val packageDependencies: List<PackageDependencyDto>,
    val cycles: List<List<String>> // Each cycle is list of package names
)

/**
 * Data transfer object for package-to-package dependency.
 */
@Serializable
data class PackageDependencyDto(
    val from: String,
    val to: String,
    val classCount: Int
)
