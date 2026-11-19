package com.jarlens.model

import java.time.LocalDateTime

/**
 * Architecture health scores and violation counts.
 * Contains 25 columns of health metrics and threshold-based violations.
 */
data class HealthScores(
    // Identification (2 columns)
    val jarName: String,
    val analysisDate: LocalDateTime,

    // Health scores (5 columns) - range 0-100
    val overallHealth: Int,
    val couplingHealth: Int,
    val complexityHealth: Int,
    val cohesionHealth: Int,
    val designQualityHealth: Int,

    // Violation summary (5 columns)
    val totalViolations: Int,
    val structuralViolations: Int,
    val couplingViolations: Int,
    val complexityViolations: Int,
    val cohesionViolations: Int,

    // Violation details (7 columns)
    val cyclesCount: Int,
    val unstablePackages: Int,
    val highlyCoupledPackages: Int,
    val godClasses: Int,
    val highComplexityClasses: Int,
    val lowCohesionClasses: Int,
    val complexMethods: Int,

    // Thresholds (7 columns): the ones the violations were counted with
    val thresholdWMC: Int,
    val thresholdCC: Int,
    val thresholdI: Double,
    val thresholdCBO: Int,
    val thresholdLCOM4: Int,
    val thresholdHMin: Double,
    val thresholdHMax: Double
)
