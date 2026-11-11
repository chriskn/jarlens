package com.jarlens.export.dto

import kotlinx.serialization.Serializable

/**
 * Data transfer object for method-level coupling and complexity metrics.
 * Materializes computed properties from domain model Method.
 */
@Serializable
data class MethodMetricsDto(
    val name: String,
    val descriptor: String,
    val visibility: com.jarlens.model.Visibility,
    val fanIn: Int,
    val fanOut: Int,
    val couplingFactor: Double?, // null if no calls (NaN in domain model)
    val cyclomaticComplexity: Int,
    val instructionCount: Int,
    val loopCount: Int,
    val maxLoopNestingDepth: Int,
    val maxStack: Int,
    val maxLocals: Int,
    val parameterCount: Int
)
