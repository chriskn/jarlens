package com.github.chriskn.jarlens.model.findings

import java.time.LocalDateTime

/**
 * One input of a health score: the id of its points rule, the measured [value] (NaN if undefined), the [points] the
 * rule gives for it and the place of the band that gave them ([matched], as in `StepRule.bandOf`).
 */
data class HealthInput(val id: String, val value: Double, val points: Int, val matched: Int)

/**
 * Architecture health scores and violation counts.
 * Contains 28 columns of health metrics and threshold-based violations. The violation counts are those after the
 * filter: a violation that is expected for the kind of class (suppressed) is not counted; the summary has both.
 */
data class HealthScores(
    // Identification (2 columns)
    /** The file name of the analysed JAR. */
    val jarName: String,
    /** When the analysis ran. */
    val analysisDate: LocalDateTime,

    // Health scores (5 columns) - range 0-100
    /** The mean of the coupling, complexity, cohesion and design scores. */
    val overallHealth: Int,
    /** From the average instability, the average CBO and [classTanglePercent]. */
    val couplingHealth: Int,
    val complexityHealth: Int,
    val cohesionHealth: Int,
    /** From [packageTanglePercentWithoutParentChild] and the average distance from the main sequence. */
    val designQualityHealth: Int,

    // Violation summary (5 columns): the violations by category, without the suppressed ones
    /** The sum of the four categories below. */
    val totalViolations: Int,
    /** Circular dependencies (tangles). */
    val structuralViolations: Int,
    /** Unstable packages and highly coupled packages. */
    val couplingViolations: Int,
    /** God classes and complex methods. */
    val complexityViolations: Int,
    /** Classes with low cohesion. */
    val cohesionViolations: Int,

    // Violation details (7 columns)
    /** The number of package cycle paths (package-cycles.txt), as information; it is not a violation count. */
    val cyclesCount: Int,
    val unstablePackages: Int,
    val highlyCoupledPackages: Int,
    val godClasses: Int,
    /** The same as [godClasses] (same threshold); reported, but not added to the totals. */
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
    val thresholdHMax: Double,

    // The input of the coupling score that replaced the path count: the share of the classes that are in class
    // tangles, without the tangles of an outer class and its nested classes (percent)
    val classTanglePercent: Double = 0.0,

    // The input of the design score that replaced the share of the packages in cycles: the share of the packages in
    // package components, without the parent/child ones (percent)
    val packageTanglePercentWithoutParentChild: Double = 0.0,

    /** The inputs of the four scores by score id (`couplingHealth`, ...), in the order of the score. */
    val inputs: Map<String, List<HealthInput>> = emptyMap()
) {
    companion object {
        const val COUPLING = "couplingHealth"
        const val COMPLEXITY = "complexityHealth"
        const val COHESION = "cohesionHealth"
        const val DESIGN = "designQualityHealth"
    }
}
