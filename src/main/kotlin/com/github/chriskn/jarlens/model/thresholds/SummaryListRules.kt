package com.github.chriskn.jarlens.model.thresholds

/**
 * The numbers that decide how long the top lists of the summary and of the violations are (the `summaryLists:` section
 * of the thresholds). A part that is null is not set: the list it belongs to is not cut by it.
 * - [zoneOfPainMinClasses]: a package needs at least this many classes to be listed under Zone of Pain.
 * - [mostDependentMinClasses]: a package needs at least this many classes to be listed under Most Dependent.
 * - [topCriticalCount]: how many violations `topCritical` of the violation catalog holds.
 * - [riskHotspotsMinWmc]: a class needs at least this WMC to be listed under Risk Hotspots (0: no minimum).
 * - [riskHotspotsTangleFactor]: the priority of a class in a class tangle is multiplied by this (1: no weight).
 */
data class SummaryListRules(
    val zoneOfPainMinClasses: Int? = null,
    val mostDependentMinClasses: Int? = null,
    val topCriticalCount: Int? = null,
    val riskHotspotsMinWmc: Int? = null,
    val riskHotspotsTangleFactor: Int? = null
) {
    /** These rules with the parts of [overrides] that are set. */
    fun overriddenBy(overrides: SummaryListRules) = SummaryListRules(
        zoneOfPainMinClasses = overrides.zoneOfPainMinClasses ?: zoneOfPainMinClasses,
        mostDependentMinClasses = overrides.mostDependentMinClasses ?: mostDependentMinClasses,
        topCriticalCount = overrides.topCriticalCount ?: topCriticalCount,
        riskHotspotsMinWmc = overrides.riskHotspotsMinWmc ?: riskHotspotsMinWmc,
        riskHotspotsTangleFactor = overrides.riskHotspotsTangleFactor ?: riskHotspotsTangleFactor
    )

    /** The parts that are set, as id and text, for the thresholds a report echoes. */
    fun entries(): List<Pair<String, String>> = listOfNotNull(
        zoneOfPainMinClasses?.let { "summaryLists.zoneOfPainMinClasses" to it.toString() },
        mostDependentMinClasses?.let { "summaryLists.mostDependentMinClasses" to it.toString() },
        topCriticalCount?.let { "summaryLists.topCriticalCount" to it.toString() },
        riskHotspotsMinWmc?.let { "summaryLists.riskHotspotsMinWmc" to it.toString() },
        riskHotspotsTangleFactor?.let { "summaryLists.riskHotspotsTangleFactor" to it.toString() }
    )

    companion object {
        /** The largest number a file may set. */
        const val MAX_NUMBER = 1_000_000
    }
}
