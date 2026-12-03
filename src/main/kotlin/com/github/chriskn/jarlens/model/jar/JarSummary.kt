package com.github.chriskn.jarlens.model.jar

import java.time.LocalDateTime

/**
 * JAR-level aggregated metrics summary.
 * Contains 35 columns of metrics aggregated across entire JAR file.
 */
data class JarSummary(
    // Identification (2 columns)
    val jarName: String,
    val analysisDate: LocalDateTime,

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
    val avgInstability: Double,
    val minInstability: Double,
    val maxInstability: Double,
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
