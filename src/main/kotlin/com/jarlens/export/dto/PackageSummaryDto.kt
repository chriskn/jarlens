package com.jarlens.export.dto

import kotlinx.serialization.Serializable

/**
 * Lightweight data transfer object for package-level metrics without nested class data.
 * Used in multi-file reports where class data is provided separately in classes.json.
 */
@Serializable
data class PackageSummaryDto(
    val name: String,
    val instability: Double?, // null if no dependencies (Ca + Ce = 0)
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val classCount: Int,
    val publicClassCount: Int,
    val protectedClassCount: Int,
    val packagePrivateClassCount: Int,
    val privateClassCount: Int,
    val internalDependencies: Int, // Number of intra-package dependencies
    val relationalCohesion: Double, // H = (R + 1) / N
    val cycleCount: Int, // Number of package-level cycles this package participates in
    val averageClassWMC: Double, // Average WMC across classes in package
    val maxClassWMC: Int, // Maximum WMC in package
    val averageClassLCOM4: Double, // Average LCOM4 across classes in package
    val maxMethodComplexity: Int, // Maximum method complexity in package
    val totalInstructionCount: Int, // Total instruction count across all classes
    val averageInstructionCount: Double, // Average instruction count per class
    val maxInstructionCount: Int // Maximum instruction count in package
)
