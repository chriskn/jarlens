package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Root LLM-optimized analysis report.
 * Contains all information needed for LLM code review and recommendations.
 */
@Serializable
data class LlmAnalysisReport(
    val metadata: ReportMetadata,
    val summary: JarSummaryDto,
    val health: HealthAssessment,
    val violations: ViolationCatalogDto,
    val packages: List<PackageReport>,
    val dependencies: DependencyGraph,
    val cycles: CycleReport
)
