package com.jarlens.export.dto

import com.jarlens.model.Visibility
import kotlinx.serialization.Serializable

/**
 * Data transfer object for class-level coupling and complexity metrics.
 * Materializes computed properties from domain model Class.
 */
@Serializable
data class ClassMetricsDto(
    val name: String,
    val visibility: Visibility,
    val isAbstract: Boolean,
    val isInterface: Boolean,
    val isEnum: Boolean,
    val instability: Double?, // null if no dependencies (Ca + Ce = 0)
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val internalCoupling: Int,
    val methodCount: Int,
    val publicMethodCount: Int,
    val methods: List<MethodMetricsDto>,
    val cycleCount: Int, // Number of class-level cycles this class participates in
    val depthOfInheritance: Int, // DIT
    val numberOfChildren: Int, // NOC
    val weightedMethodsPerClass: Int,
    val averageMethodComplexity: Double,
    val maxMethodComplexity: Int,
    val lackOfCohesionOfMethods4: Int,
    val averageMethodParameterCount: Double,
    val maxMethodParameterCount: Int,
    val totalInstructionCount: Int,
    val responseForClass: Int,
    val couplingBetweenObjects: Int,
    val tightClassCohesion: Double?, // null if undefined (no instance fields or fewer than 2 methods)
    val maxMethodStack: Int,
    val maxMethodLocals: Int
)
