package com.github.chriskn.jarlens.model.thresholds

/**
 * The rules that pick the review candidates of the summary (the `reviewCandidates:` section of the thresholds): a
 * class that deserves a human look, not a verdict. A part that is null is not set: the rule it belongs to does not
 * fire.
 * - A **dominant method**: the class has a method with a cyclomatic complexity satisfying [maxMethodCc], and its top
 *   method passes the flat switch filter: [topMethodCc] for its complexity and [topMethodMaxLocals] for its local
 *   variable slots.
 * - A **broad** class: [wmc] for its weighted methods and [methodCount] for its number of methods.
 */
data class ReviewCandidateRules(
    val maxMethodCc: Condition? = null,
    val topMethodCc: Condition? = null,
    val topMethodMaxLocals: Condition? = null,
    val wmc: Condition? = null,
    val methodCount: Condition? = null
) {
    /** These rules with the parts of [overrides] that are set. */
    fun overriddenBy(overrides: ReviewCandidateRules) = ReviewCandidateRules(
        maxMethodCc = overrides.maxMethodCc ?: maxMethodCc,
        topMethodCc = overrides.topMethodCc ?: topMethodCc,
        topMethodMaxLocals = overrides.topMethodMaxLocals ?: topMethodMaxLocals,
        wmc = overrides.wmc ?: wmc,
        methodCount = overrides.methodCount ?: methodCount
    )

    /** The rules that are set, as id and text, for the thresholds a report echoes; [describe] writes a condition. */
    fun entries(describe: (Condition) -> String): List<Pair<String, String>> = listOfNotNull(
        maxMethodCc?.let { "reviewCandidates.maxMethodCc" to describe(it) },
        topMethodCc?.let { "reviewCandidates.topMethodCc" to describe(it) },
        topMethodMaxLocals?.let { "reviewCandidates.topMethodMaxLocals" to describe(it) },
        wmc?.let { "reviewCandidates.wmc" to describe(it) },
        methodCount?.let { "reviewCandidates.methodCount" to describe(it) }
    )
}
