package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Detailed report for a single package.
 */
@Serializable
data class PackageReport(
    val name: String,
    val metrics: PackageMetrics,
    val violations: List<ViolationDto>,
    val classes: List<ClassReport>
)

/**
 * Metrics for a package.
 * Nullable fields represent metrics that may be undefined (e.g., instability when no coupling exists).
 */
@Serializable
data class PackageMetrics(
    val classCount: Int,
    val publicClassCount: Int,
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val instability: Double?, // Null when Ca + Ce = 0
    val internalDependencies: Int,
    val relationalCohesion: Double,
    val abstractness: Double,
    val distance: Double?, // Null when instability is undefined
    val dataClassShare: Double?, // Data classes, records and Accessor Ratio >= 0.5 over classes; null if empty
    val averageClassWMC: Double,
    val maxClassWMC: Int,
    val averageClassLCOM4: Double,
    val maxMethodComplexity: Int,
    val totalInstructionCount: Int,
    val averageInstructionCount: Double,
    val maxInstructionCount: Int
)
