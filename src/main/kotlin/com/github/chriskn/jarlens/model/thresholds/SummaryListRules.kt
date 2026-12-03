package com.github.chriskn.jarlens.model.thresholds

/**
 * The numbers that decide how long the top lists of the summary and of the violations are (the `summaryLists:` section
 * of the thresholds). A part that is null is not set: the list it belongs to is not cut by it.
 * - [zoneOfPainMinClasses]: a package needs at least this many classes to be listed under Zone of Pain.
 * - [mostDependentMinClasses]: a package needs at least this many classes to be listed under Most Dependent.
 * - [topCriticalCount]: how many violations `topCritical` of the violation catalog holds.
 */
data class SummaryListRules(
    val zoneOfPainMinClasses: Int? = null,
    val mostDependentMinClasses: Int? = null,
    val topCriticalCount: Int? = null
) {
    /** These rules with the parts of [overrides] that are set. */
    fun overriddenBy(overrides: SummaryListRules) = SummaryListRules(
        zoneOfPainMinClasses = overrides.zoneOfPainMinClasses ?: zoneOfPainMinClasses,
        mostDependentMinClasses = overrides.mostDependentMinClasses ?: mostDependentMinClasses,
        topCriticalCount = overrides.topCriticalCount ?: topCriticalCount
    )

    companion object {
        /** The largest number a file may set. */
        const val MAX_NUMBER = 1_000_000
    }
}
