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
    val maxStack: Int,
    val maxLocals: Int,
    val fanIn: Int,
    val fanOut: Int,
    val couplingFactor: Double? // Null when no calls
)
