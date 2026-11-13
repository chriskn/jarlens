package com.jarlens.export.dto

import kotlinx.serialization.Serializable

/**
 * Data transfer object for package-level coupling and complexity metrics.
 * Materializes computed properties from domain model Package.
 */
@Serializable
data class PackageMetricsDto(
    val name: String,
    val instability: Double?, // null if no dependencies (Ca + Ce = 0)
    val abstractness: Double?, // A = (abstract classes + interfaces) / classes
    val distance: Double?, // D = |A + I - 1|, null if instability is undefined
    val dataClassShare: Double?, // Data classes, records and Accessor Ratio >= 0.5 over classes; null if empty
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val classCount: Int,
    val publicClassCount: Int,
    val protectedClassCount: Int,
    val packagePrivateClassCount: Int,
    val privateClassCount: Int,
    val internalDependencies: Int, // Number of intra-package dependencies
    val relationalCohesion: Double, // H = (R + 1) / N
    val classes: List<ClassMetricsDto>,
    val averageClassWMC: Double, // Average WMC across classes in package
    val maxClassWMC: Int, // Maximum WMC in package
    val averageClassLCOM4: Double, // Average LCOM4 across classes in package
    val maxMethodComplexity: Int, // Maximum method complexity in package
    val totalInstructionCount: Int, // Total instruction count across all classes
    val averageInstructionCount: Double, // Average instruction count per class
    val maxInstructionCount: Int // Maximum instruction count in package
)
