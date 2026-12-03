package com.github.chriskn.jarlens.model.thresholds

/**
 * The rules that pick the review candidates of the summary (the `reviewCandidates:` section of the thresholds): a
 * class that deserves a human look, not a verdict. A part that is null is not set: the rule it belongs to does not
 * fire.
 * - A **dominant method**: the class has a method with a cyclomatic complexity satisfying [maxMethodCc], and its top
 *   method is a hotspot: [hotspotMethodCc] for its complexity and [hotspotMaxLocals] for its local variable slots.
 * - A **broad** class: [wmc] for its weighted methods and [methodCount] for its number of methods.
 * - [rows]: how many candidates the summary lists.
 */
data class ReviewCandidateRules(
    val maxMethodCc: Condition? = null,
    val hotspotMethodCc: Condition? = null,
    val hotspotMaxLocals: Condition? = null,
    val wmc: Condition? = null,
    val methodCount: Condition? = null,
    val rows: Int? = null
) {
    /** These rules with the parts of [overrides] that are set. */
    fun overriddenBy(overrides: ReviewCandidateRules) = ReviewCandidateRules(
        maxMethodCc = overrides.maxMethodCc ?: maxMethodCc,
        hotspotMethodCc = overrides.hotspotMethodCc ?: hotspotMethodCc,
        hotspotMaxLocals = overrides.hotspotMaxLocals ?: hotspotMaxLocals,
        wmc = overrides.wmc ?: wmc,
        methodCount = overrides.methodCount ?: methodCount,
        rows = overrides.rows ?: rows
    )

    /** The rules that are set, as id and text, for the thresholds a report echoes; [describe] writes a condition. */
    fun entries(describe: (Condition) -> String): List<Pair<String, String>> = listOfNotNull(
        maxMethodCc?.let { "reviewCandidates.maxMethodCc" to describe(it) },
        hotspotMethodCc?.let { "reviewCandidates.hotspotMethodCc" to describe(it) },
        hotspotMaxLocals?.let { "reviewCandidates.hotspotMaxLocals" to describe(it) },
        wmc?.let { "reviewCandidates.wmc" to describe(it) },
        methodCount?.let { "reviewCandidates.methodCount" to describe(it) },
        rows?.let { "reviewCandidates.rows" to it.toString() }
    )

    companion object {
        const val MAX_ROWS = 100
    }
}
