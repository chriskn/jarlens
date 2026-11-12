package com.jarlens.model.llm

import kotlinx.serialization.Serializable

/**
 * Detailed report for a single method.
 */
@Serializable
data class MethodReport(
    val name: String,
    val signature: String,
    val visibility: String,
    val isLambda: Boolean,
    val kind: String, // MethodKind name
    val metrics: MethodMetrics,
    val violations: List<Violation>
)

/**
 * Metrics for a method.
 */
@Serializable
data class MethodMetrics(
    val cyclomaticComplexity: Int,
    val instructionCount: Int,
    val parameterCount: Int,
    val loopCount: Int,
    val maxLoopNestingDepth: Int,
    val switchCaseCount: Int,
    val maxStack: Int,
    val maxLocals: Int,
    val fanIn: Int,
    val fanOut: Int,
    val distinctCalledClasses: Int,
    val atfd: Int, // Foreign fields accessed
    val couplingFactor: Double? // Null when no calls
)
