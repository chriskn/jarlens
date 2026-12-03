package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.summary.ReportSummaryCalculator
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.summary.RunOptions

/** The judgments of a result: the violations, the health scores and the report summary, calculated from its values. */
class Judgment(
    private val mergeNested: Boolean,
    private val exclusionFilter: ExclusionFilter,
    private val info: RunInfo
) {
    /**
     * The result with the judgments of its own values: the detector and the health calculator read the result, so
     * they are a second step.
     */
    fun withJudgment(result: AnalysisResult.Success, excludedClasses: Int): AnalysisResult.Success {
        // The health scores count the violations, so they are calculated after the detector
        val detected = result.copy(violations = ViolationDetector(result.thresholds).detectAll(result))
        val judged = detected.copy(health = HealthScoreCalculator.calculate(result.summary, detected))
        val options = RunOptions(
            mergeNested = mergeNested,
            excludePackages = exclusionFilter.packagePrefixes,
            excludeClasses = exclusionFilter.classPatterns,
            frameworkAnnotationsFile = info.frameworkAnnotationsFile,
            thresholdsFile = info.thresholdsFile,
            top = info.top
        )
        return judged.copy(report = ReportSummaryCalculator.calculate(judged, info, options, excludedClasses))
    }
}
