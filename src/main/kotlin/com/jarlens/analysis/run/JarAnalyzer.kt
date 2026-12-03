package com.jarlens.analysis.run

import com.jarlens.analysis.AnalysisResult
import com.jarlens.analysis.RunInfo
import com.jarlens.analysis.components.CycleComponentStage
import com.jarlens.analysis.graph.GraphStages
import com.jarlens.analysis.judgment.HealthScoreCalculator
import com.jarlens.analysis.judgment.Judgment
import com.jarlens.analysis.metrics.MetricsStage
import com.jarlens.analysis.structure.StructureStages
import com.jarlens.analysis.summary.JarSummaryCalculator
import com.jarlens.analysis.thresholds.ThresholdLoader
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.findings.ViolationCatalog
import com.jarlens.model.findings.ViolationSummary
import com.jarlens.model.jar.JarSummary
import com.jarlens.model.summary.ReportSummary
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.parser.ParseClassesStep
import com.jarlens.parser.ParseOptions
import com.jarlens.parser.resolve.FrameworkAnnotations
import com.jarlens.pipeline.PipelineRun
import com.jarlens.pipeline.PipelineRunner
import com.jarlens.pipeline.Results
import com.jarlens.pipeline.StepListener

/**
 * Analyses one JAR: runs the [AnalysisPipeline], assembles the [AnalysisResult] from its results and has [Judgment]
 * judge it. [listener] learns when each step starts and ends.
 */
class JarAnalyzer(
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    private val thresholds: ThresholdConfig = ThresholdLoader.defaults(),
    private val listener: StepListener = StepListener.NONE,
    private val info: RunInfo = RunInfo()
) {
    private val parseOptions = ParseOptions(mergeNested, exclusionFilter, frameworkAnnotations)
    private val pipeline = AnalysisPipeline(mergeNested, exclusionFilter, frameworkAnnotations, thresholds)
    private val judgment = Judgment(mergeNested, exclusionFilter, info)

    /**
     * Analyze a JAR file for package-level metrics and circular dependencies.
     */
    fun analyze(jarPath: String): AnalysisResult =
        when (val run = PipelineRunner(listener).run(pipeline.pipeline(jarPath))) {
            is PipelineRun.Failed -> AnalysisResult.Failure(run.message)
            is PipelineRun.Completed -> judgment.withJudgment(result(run.results), excludedClasses(run.results))
        }

    private fun excludedClasses(results: Results): Int =
        results[ParseClassesStep.PARSED_JAR].classes.count { parseOptions.isExcluded(it.name) }

    private fun result(results: Results): AnalysisResult.Success {
        val jarName = results[GraphStages.CODE_GRAPH].jar.name
        val summary = JarSummaryCalculator.calculate(results[MetricsStage.JAR_VALUES], jarName)
        return success(results, summary)
    }

    private fun success(results: Results, summary: JarSummary) = AnalysisResult.Success(
        packages = results[GraphStages.PACKAGES],
        cycles = results[StructureStages.PACKAGE_CYCLES],
        classCycles = results[StructureStages.CLASS_CYCLES],
        graph = results[GraphStages.CODE_GRAPH],
        dsmLayers = results[StructureStages.DSM_LAYERS],
        dsmClusters = results[StructureStages.DSM_CLUSTERS],
        packageCycleCounts = results[StructureStages.PACKAGE_CYCLE_COUNTS],
        classCycleCounts = results[StructureStages.CLASS_CYCLE_COUNTS],
        methodValues = results[MetricsStage.METHOD_VALUES],
        classValues = results[MetricsStage.CLASS_VALUES],
        packageValues = results[MetricsStage.PACKAGE_VALUES],
        jarValues = results[MetricsStage.JAR_VALUES],
        thresholds = results[MetricsStage.THRESHOLDS],
        violations = ViolationCatalog(ViolationSummary(0, 0, 0, 0, 0), emptyMap(), emptyMap(), emptyList()),
        summary = summary,
        health = HealthScoreCalculator.pending(summary),
        report = ReportSummary.PENDING,
        warnings = results[ParseClassesStep.PARSED_JAR].warnings,
        cycleComponents = results[CycleComponentStage.CYCLE_COMPONENTS],
        externalDependencies = results[GraphStages.EXTERNAL_DEPENDENCIES]
    )
}
