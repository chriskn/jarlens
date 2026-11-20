package com.jarlens.export.llm

import com.jarlens.model.findings.Severity
import kotlinx.serialization.Serializable

/**
 * Report of circular dependencies found in the codebase.
 */
@Serializable
data class CycleReport(
    val packageCycles: List<Cycle>,
    val classCycles: List<Cycle>
)

/**
 * A single circular dependency.
 */
@Serializable
data class Cycle(
    val id: String,
    val path: List<String>,
    val severity: Severity,
    val impact: String,
    val suggestion: String
)
