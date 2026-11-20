package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Metadata about the analysis report.
 */
@Serializable
data class ReportMetadata(
    val jarName: String,
    val analysisDate: String,
    val version: String? = null,
    val reportVersion: String = "1.0",
    val purpose: String = "LLM code review and recommendations"
)
