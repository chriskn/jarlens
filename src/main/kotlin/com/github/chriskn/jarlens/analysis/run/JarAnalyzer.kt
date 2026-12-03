package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.components.CycleComponentStage
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.judgment.HealthScoreCalculator
import com.github.chriskn.jarlens.analysis.judgment.Judgment
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.summary.JarSummaryCalculator
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.summary.ReportSummary
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.parser.ParseClassesStep
import com.github.chriskn.jarlens.parser.ParseOptions
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.pipeline.StepListener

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
