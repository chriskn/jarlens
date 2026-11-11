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

    // Thresholds (7 columns) - configurable defaults
    val thresholdWMC: Int = 50,
    val thresholdCC: Int = 10,
    val thresholdI: Double = 0.8,
    val thresholdCBO: Int = 10,
    val thresholdLCOM4: Int = 2,
    val thresholdHMin: Double = 1.5,
    val thresholdHMax: Double = 4.0
)
