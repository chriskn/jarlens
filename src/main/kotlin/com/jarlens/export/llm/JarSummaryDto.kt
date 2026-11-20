package com.jarlens.export.llm

import com.jarlens.model.JarSummary
import kotlinx.serialization.Serializable

/**
 * Serializable version of JAR-level aggregated metrics.
 * Identification fields (jarName, analysisDate) live in ReportMetadata, not here.
 */
@Serializable
data class JarSummaryDto(
    // Size metrics (13 columns)
    val packages: Int,
    val classes: Int,
    val abstractClasses: Int,
    val interfaces: Int,
    val enums: Int,
    val methods: Int,
    val publicMethods: Int,
    val protectedMethods: Int,
    val packagePrivateMethods: Int,
    val privateMethods: Int,
    val totalInstructions: Long,
    val avgInstructionsPerClass: Double,
    val maxInstructionsPerClass: Long,

    // Structural metrics (3 columns)
    val cycles: Int,
    val packagesInCycles: Int,
    val packageTanglePercent: Double,

    // Coupling metrics (9 columns)
    val avgCa: Double,
    val maxCa: Int,
    val avgCe: Double,
    val maxCe: Int,
    val avgInstability: Double?, // Null when no packages have coupling
    val minInstability: Double?,
    val maxInstability: Double?,
    val avgCBO: Double,
    val maxCBO: Int,

    // Complexity metrics (4 columns)
    val avgWMC: Double,
    val maxWMC: Int,
    val avgMethodCC: Double,
    val maxMethodCC: Int,

    // Cohesion metrics (3 columns)
    val avgLCOM4: Double,
    val maxLCOM4: Int,
    val avgPackageCohesion: Double,

    // Visibility metrics (1 column)
    val publicClassesPercent: Double
)

/**
 * Convert JarSummary to serializable DTO.
 */
fun JarSummary.toDto(): JarSummaryDto = JarSummaryDto(
    packages = packages,
    classes = classes,
    abstractClasses = abstractClasses,
    interfaces = interfaces,
    enums = enums,
    methods = methods,
    publicMethods = publicMethods,
    protectedMethods = protectedMethods,
    packagePrivateMethods = packagePrivateMethods,
    privateMethods = privateMethods,
    totalInstructions = totalInstructions,
    avgInstructionsPerClass = avgInstructionsPerClass,
    maxInstructionsPerClass = maxInstructionsPerClass,
    cycles = cycles,
    packagesInCycles = packagesInCycles,
    packageTanglePercent = packageTanglePercent,
    avgCa = avgCa,
    maxCa = maxCa,
    avgCe = avgCe,
    maxCe = maxCe,
    avgInstability = if (avgInstability.isNaN()) null else avgInstability,
    minInstability = if (minInstability.isNaN()) null else minInstability,
    maxInstability = if (maxInstability.isNaN()) null else maxInstability,
    avgCBO = avgCBO,
    maxCBO = maxCBO,
    avgWMC = avgWMC,
    maxWMC = maxWMC,
    avgMethodCC = avgMethodCC,
    maxMethodCC = maxMethodCC,
    avgLCOM4 = avgLCOM4,
    maxLCOM4 = maxLCOM4,
    avgPackageCohesion = avgPackageCohesion,
    publicClassesPercent = publicClassesPercent
)
