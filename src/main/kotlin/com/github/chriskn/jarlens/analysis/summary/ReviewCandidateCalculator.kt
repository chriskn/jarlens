package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.summary.CandidateMethod
import com.github.chriskn.jarlens.model.summary.ReviewCandidate
import com.github.chriskn.jarlens.model.summary.ReviewCandidateCounts
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.ReviewCandidateRules

/**
 * The review candidates of the summary: classes that deserve a human look, not a verdict. By the rules of the
 * thresholds (`reviewCandidates:`), a class is a candidate when it has a **dominant method** (the most complex method
 * is complex enough and a hotspot: complex, with many local variable slots; the hotspot filter drops the flat
 * switches) or when it is **broad** (many weighted methods in many methods). The type says which, or both. A class of
 * a kind whose God class violation is expected (a data class, an enum, ...) is skipped.
 *
 * Each group is ranked by its own key and cut to the number of rows by itself, so many broad classes cannot push out
 * the dominant ones: the dominant methods and the classes that are both first, by the complexity of the top method
 * weighted by the number of classes that use the class; then the broad ones, by WMC. Ties by class name.
 */
internal object ReviewCandidateCalculator {
    private const val DEFAULT_ROWS = 25
    const val DOMINANT = "dominant method"
    const val BROAD = "broad"
    const val BOTH = "both"

    /** A class judged by the rules: the candidate it makes, or the fact that the hotspot filter dropped it. */
    private class Assessment(val candidate: ReviewCandidate?, val droppedByHotspotFilter: Boolean)

    fun calculate(result: AnalysisResult.Success): List<ReviewCandidate> {
        val rows = result.thresholds.reviewCandidates.rows ?: DEFAULT_ROWS
        val found = assess(result).mapNotNull { it.candidate }
        val dominant = found.filter { it.type != BROAD }
            .sortedWith(compareByDescending<ReviewCandidate> { it.impact }.thenBy { it.className })
        val broad = found.filter { it.type == BROAD }
            .sortedWith(compareByDescending<ReviewCandidate> { it.wmc }.thenBy { it.className })
        return dominant.take(rows) + broad.take(rows)
    }

    /** How many classes are of each type before the groups are cut, and how many the hotspot filter dropped. */
    fun counts(result: AnalysisResult.Success): ReviewCandidateCounts {
        val assessed = assess(result)
        val types = assessed.mapNotNull { it.candidate }.groupingBy { it.type }.eachCount()
        return ReviewCandidateCounts(
            dominant = types[DOMINANT] ?: 0,
            broad = types[BROAD] ?: 0,
            both = types[BOTH] ?: 0,
            droppedByHotspotFilter = assessed.count { it.droppedByHotspotFilter }
        )
    }

    private fun assess(result: AnalysisResult.Success): List<Assessment> {
        val rules = result.thresholds.reviewCandidates
        val skippedKinds = result.thresholds.suppression.godClassKinds.orEmpty()
        return result.packages.flatMap { pkg -> pkg.classes.map { pkg.name to it } }
            .filter { (_, cls) -> cls.kind !in skippedKinds && cls.methods.isNotEmpty() }
            .map { (packageName, cls) -> assess(result, rules, packageName, cls) }
    }

    private fun assess(
        result: AnalysisResult.Success,
        rules: ReviewCandidateRules,
        packageName: String,
        cls: Class
    ): Assessment {
        val values = result.valuesOf(cls)
        val top = topMethod(cls, result.methodValues.getValue(cls.name))
        val maxCc = values.int(MetricMetadata.MAX_METHOD_COMPLEXITY)
        val wmc = values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)
        val methodCount = values.int(MetricMetadata.METHOD_COUNT)

        val complex = isComplex(rules, top, maxCc)
        val dominant = complex && isHotspot(rules, top)
        val broad = holds(rules.wmc, wmc) && holds(rules.methodCount, methodCount)
        val reasons = buildList {
            if (dominant) addAll(listOf("maxCc=$maxCc", "topMethodMaxLocals=${top?.maxLocals}"))
            if (broad) addAll(listOf("wmc=$wmc", "methodCount=$methodCount"))
        }
        val afferent = values.int(MetricMetadata.AFFERENT_COUPLING_CLASS)

        val candidate = top?.takeIf { dominant || broad }?.let {
            ReviewCandidate(
                className = cls.name,
                packageName = packageName,
                kind = cls.kind.label,
                type = when {
                    dominant && broad -> BOTH
                    dominant -> DOMINANT
                    else -> BROAD
                },
                reasons = reasons,
                topMethod = it,
                afferent = afferent,
                cbo = values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                lcom4 = values.int(MetricMetadata.LCOM4),
                frameworkInstantiated = cls.frameworkInstantiated,
                impact = it.cyclomaticComplexity * (1 + afferent),
                wmc = wmc
            )
        }
        return Assessment(candidate, droppedByHotspotFilter = complex && !dominant && !broad)
    }

    /** The class has a method of the complexity of a dominant method (whether or not it is a hotspot). */
    private fun isComplex(rules: ReviewCandidateRules, top: CandidateMethod?, maxCc: Int): Boolean =
        top != null && holds(rules.maxMethodCc, maxCc)

    /** The top method is a hotspot: complex enough and with enough local variable slots (not a flat switch). */
    private fun isHotspot(rules: ReviewCandidateRules, top: CandidateMethod?): Boolean =
        top != null && holds(rules.hotspotMethodCc, top.cyclomaticComplexity) &&
            holds(rules.hotspotMaxLocals, top.maxLocals)

    /** The method with the highest complexity (then the most instructions, then the name), or null without methods. */
    private fun topMethod(cls: Class, methodValues: List<MetricValues>): CandidateMethod? =
        cls.methods.zip(methodValues).maxWithOrNull(
            compareBy<Pair<Method, MetricValues>> { it.second.int(MetricMetadata.CYCLOMATIC_COMPLEXITY) }
                .thenBy { it.second.int(MetricMetadata.INSTRUCTION_COUNT) }
                .thenByDescending { it.first.name }
                .thenByDescending { it.first.descriptor }
        )?.let { (method, values) ->
            CandidateMethod(
                method.name,
                method.descriptor,
                values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
                method.firstLine,
                method.maxLocals,
                cls.declaringClassOf(method)
            )
        }

    /** True if the rule is set and the value satisfies it; a rule that is not set does not fire. */
    private fun holds(condition: Condition?, value: Int): Boolean = condition?.test(value.toDouble()) == true
}
