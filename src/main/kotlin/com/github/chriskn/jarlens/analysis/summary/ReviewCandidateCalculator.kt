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
 * The two hotspot lists of classes that are hard to read inside: classes that deserve a human look, not a verdict. By
 * the rules of the thresholds (`reviewCandidates:`), a class has a **dominant method** (the most complex method is
 * complex enough, and its top method passes the flat switch filter: complex, with many local variable slots; the
 * filter drops the flat switches) or it is **broad** (many weighted methods in many methods). A class that is both is
 * in both lists. A class of a kind whose God class violation is expected (a data class, an enum, ...) is skipped.
 *
 * Each list is ranked by its own key and cut to `top` rows: the dominant methods by the complexity of the top method
 * weighted by the number of classes that use the class, the broad classes by WMC. Ties by class name.
 */
internal object ReviewCandidateCalculator {

    /** A class judged by the rules: what it is, and whether the flat switch filter dropped it. */
    private class Assessment(
        val candidate: ReviewCandidate?,
        val methodCount: Int,
        val dominant: Boolean,
        val broad: Boolean,
        val droppedAsFlatSwitch: Boolean
    )

    /** The classes with a dominant method, the highest impact first. */
    fun dominantMethod(result: AnalysisResult.Success, top: Int): List<ReviewCandidate> =
        assess(result).filter { it.dominant }.mapNotNull { a ->
            a.candidate?.let {
                it.copy(
                    reasons = listOf(
                        "maxCc=${it.topMethod.cyclomaticComplexity}",
                        "topMethodMaxLocals=${it.topMethod.maxLocals}"
                    )
                )
            }
        }.sortedWith(compareByDescending<ReviewCandidate> { it.impact }.thenBy { it.className }).take(top)

    /** The broad classes, the highest WMC first. */
    fun broad(result: AnalysisResult.Success, top: Int): List<ReviewCandidate> =
        assess(result).filter { it.broad }.mapNotNull { a ->
            a.candidate?.copy(reasons = listOf("wmc=${a.candidate.wmc}", "methodCount=${a.methodCount}"))
        }.sortedWith(compareByDescending<ReviewCandidate> { it.wmc }.thenBy { it.className }).take(top)

    /** How many classes are in each list before it is cut, and how many the flat switch filter dropped. */
    fun counts(result: AnalysisResult.Success): ReviewCandidateCounts {
        val assessed = assess(result)
        return ReviewCandidateCounts(
            dominantMethod = assessed.count { it.dominant },
            broad = assessed.count { it.broad },
            droppedAsFlatSwitch = assessed.count { it.droppedAsFlatSwitch }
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
        val dominant = complex && passesFlatSwitchFilter(rules, top)
        val broad = holds(rules.wmc, wmc) && holds(rules.methodCount, methodCount)
        val afferent = values.int(MetricMetadata.AFFERENT_COUPLING_CLASS)

        val candidate = top?.takeIf { dominant || broad }?.let {
            ReviewCandidate(
                className = cls.name,
                packageName = packageName,
                kind = cls.kind.label,
                reasons = emptyList(),
                topMethod = it,
                afferent = afferent,
                cbo = values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                lcom4 = values.int(MetricMetadata.LCOM4),
                frameworkInstantiated = cls.frameworkInstantiated,
                impact = it.cyclomaticComplexity * (1 + afferent),
                wmc = wmc
            )
        }
        return Assessment(candidate, methodCount, dominant, broad, droppedAsFlatSwitch = complex && !dominant && !broad)
    }

    /** The class has a method of the complexity of a dominant method (it need not pass the flat switch filter). */
    private fun isComplex(rules: ReviewCandidateRules, top: CandidateMethod?, maxCc: Int): Boolean =
        top != null && holds(rules.maxMethodCc, maxCc)

    /** The top method is complex enough and has enough local variable slots: not a flat switch. */
    private fun passesFlatSwitchFilter(rules: ReviewCandidateRules, top: CandidateMethod?): Boolean =
        top != null && holds(rules.topMethodCc, top.cyclomaticComplexity) &&
            holds(rules.topMethodMaxLocals, top.maxLocals)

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
