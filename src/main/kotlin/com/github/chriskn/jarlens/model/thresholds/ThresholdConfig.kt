package com.github.chriskn.jarlens.model.thresholds

/**
 * The thresholds of an analysis, by metric id, the [suppression] rules, the [reviewCandidates] rules, the
 * [distributions] settings and the [summaryLists] numbers. A metric the config does not name is not judged.
 */
class ThresholdConfig(
    private val thresholds: Map<String, Threshold>,
    val suppression: SuppressionRules = SuppressionRules(),
    val reviewCandidates: ReviewCandidateRules = ReviewCandidateRules(),
    val distributions: DistributionRules = DistributionRules(),
    val summaryLists: SummaryListRules = SummaryListRules()
) {
    /** The ids this config holds a threshold for. */
    val ids: Set<String> get() = thresholds.keys

    operator fun get(metricId: String): Threshold? = thresholds[metricId]

    /** The judgment of [value] for [metricId]; a metric without a threshold is acceptable and has no color. */
    fun evaluate(metricId: String, value: Double): ThresholdResult =
        (thresholds[metricId] ?: Threshold()).evaluate(value)

    /**
     * This config with [overrides] applied: a metric named there keeps the parts the override leaves out, and a part
     * the override gives replaces the part of this config as a whole. Metrics the overrides do not name are unchanged.
     */
    fun overriddenBy(overrides: ThresholdConfig): ThresholdConfig = ThresholdConfig(
        thresholds + overrides.thresholds.mapValues { (id, override) ->
            thresholds[id]?.let { base ->
                Threshold(
                    colors = override.colors ?: base.colors,
                    acceptable = override.acceptable ?: base.acceptable,
                    severity = override.severity ?: base.severity,
                    healthPoints = override.healthPoints ?: base.healthPoints,
                    classification = override.classification ?: base.classification
                )
            } ?: override
        },
        suppression.overriddenBy(overrides.suppression),
        reviewCandidates.overriddenBy(overrides.reviewCandidates),
        distributions.overriddenBy(overrides.distributions),
        summaryLists.overriddenBy(overrides.summaryLists)
    )

    /** True if [accessorRatio] is that of a class that holds data (the `accessorRatio` classification DATA_HOLDER). */
    fun isDataHolder(accessorRatio: Double): Boolean =
        evaluate("accessorRatio", accessorRatio).classification == DATA_HOLDER

    /** The number of the [step]-th step of the color rule of [metricId], for the limits the reports write out. */
    fun colorLimit(metricId: String, step: Int): Double =
        checkNotNull(thresholds[metricId]?.colors?.steps?.getOrNull(step)) { "No color step $step for $metricId" }
            .condition.limit

    /** The upper end of the acceptable range of [metricId]. */
    fun acceptableLimit(metricId: String): Double =
        checkNotNull(thresholds[metricId]?.acceptable) { "No acceptable range for $metricId" }.limit

    companion object {
        /** The classification of a class that holds data (`accessorRatio` in the thresholds). */
        const val DATA_HOLDER = "DATA_HOLDER"

        /**
         * Ids of judgments that are not metrics of the registry: the severity of a cycle component, the health scores
         * (HEALTH metrics, calculated by Judgment) and the node colors of the DSM and graph by instability.
         */
        val EXTRA_IDS: Set<String> = setOf(
            "jarClassTanglePercent",
            "jarPackageComponentPercent",
            "packageComponentSize",
            "packageParentChildComponent",
            "classComponentWithinPackage",
            "classComponentAcrossPackages",
            "overallHealth",
            "couplingHealth",
            "complexityHealth",
            "cohesionHealth",
            "designQualityHealth",
            "instabilityNode"
        )
    }
}
