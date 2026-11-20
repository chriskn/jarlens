package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Overall health assessment of the codebase.
 */
@Serializable
data class HealthAssessment(
    val overall: HealthScore,
    val coupling: HealthScore,
    val complexity: HealthScore,
    val cohesion: HealthScore,
    val designQuality: HealthScore,
    val interpretation: String // e.g., "Good - 70-89"
)

/**
 * Individual health score component.
 */
@Serializable
data class HealthScore(
    val score: Int, // 0-100
    val grade: String, // "Excellent", "Good", "Acceptable", "Poor"
    val factors: List<String> // Contributing factors
)
