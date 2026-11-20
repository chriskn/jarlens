package com.jarlens.export.llm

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
    val isStatic: Boolean,
    val hasBody: Boolean, // False for abstract and native methods
    val isGenerated: Boolean, // Compiler-generated data class, record or enum member
    val enclosingMethod: String?, // For a lambda body: name + descriptor of the method that creates it
    val firstLine: Int?, // Smallest line number; null without debug info
    val declaringClass: String?, // Class the method was compiled into (merged anonymous or nested class)
    val metrics: MethodMetrics,
    val violations: List<ViolationDto>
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
    val atfdResolved: Int, // ATFD plus fields behind abstract accessors with plain implementations
    val couplingFactor: Double? // Null when no calls
)
