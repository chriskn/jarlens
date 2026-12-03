package com.github.chriskn.jarlens.model.thresholds

import com.github.chriskn.jarlens.model.code.ClassKind

/**
 * The kinds of method the distributions can leave out of the method population (`distributions.methodExclude`).
 *
 * @property label the name in the thresholds file and in the output
 */
enum class ExcludedMethod(val label: String) {
    LAMBDA("lambda"),
    GENERATED("generated"),
    BODILESS("bodiless"), // abstract and native methods
    CONSTRUCTOR("constructor"),
    GETTER("getter"),
    SETTER("setter"),
    FACTORY("factory"),
    DELEGATE("delegate")
}

/**
 * The settings of the distributions of the summary (the `distributions:` section of the thresholds). A part that is
 * null is not set.
 * - [logicKinds]: the kinds of class that make up the logic population the class metrics are taken over.
 * - [methodExclude]: the kinds of method left out of the method population; an empty set keeps every method.
 * - [minN]: a population of fewer entities than this is flagged as small (`lowN`).
 * - [confidence]: the level of the interval around each percentile, above 0 and below 1.
 */
data class DistributionRules(
    val logicKinds: Set<ClassKind>? = null,
    val methodExclude: Set<ExcludedMethod>? = null,
    val minN: Int? = null,
    val confidence: Double? = null
) {
    /** These rules with the parts of [overrides] that are set; a part is replaced as a whole. */
    fun overriddenBy(overrides: DistributionRules) = DistributionRules(
        logicKinds = overrides.logicKinds ?: logicKinds,
        methodExclude = overrides.methodExclude ?: methodExclude,
        minN = overrides.minN ?: minN,
        confidence = overrides.confidence ?: confidence
    )

    /** The parts that are set, as id and text, for the thresholds a report echoes. */
    fun entries(): List<Pair<String, String>> = listOfNotNull(
        logicKinds?.let { "distributions.logicKinds" to it.joinToString(";") { kind -> kind.label } },
        methodExclude?.let { "distributions.methodExclude" to it.joinToString(";") { method -> method.label } },
        minN?.let { "distributions.minN" to it.toString() },
        confidence?.let { "distributions.confidence" to it.toString() }
    )

    companion object {
        /** The largest `minN` a file may set. */
        const val MAX_MIN_N = 1_000_000
    }
}
