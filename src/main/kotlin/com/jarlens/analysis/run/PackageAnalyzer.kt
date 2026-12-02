package com.jarlens.analysis.run

import com.jarlens.analysis.RunInfo
import com.jarlens.analysis.components.CycleComponentStage
import com.jarlens.analysis.graph.ModelAndStructure
import com.jarlens.analysis.judgment.HealthScoreCalculator
import com.jarlens.analysis.judgment.ViolationDetector
import com.jarlens.analysis.metrics.Metrics
import com.jarlens.analysis.summary.JarSummaryCalculator
import com.jarlens.analysis.summary.ReportSummaryCalculator
import com.jarlens.analysis.thresholds.ThresholdLoader
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.findings.ViolationCatalog
import com.jarlens.model.findings.ViolationSummary
import com.jarlens.model.jar.JarSummary
import com.jarlens.model.summary.ReportSummary
import com.jarlens.model.summary.RunOptions
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.parser.ParseClasses
import com.jarlens.parser.ParseOptions
import com.jarlens.parser.ResolveAndShape
import com.jarlens.parser.resolve.FrameworkAnnotations
import com.jarlens.pipeline.Pipeline
import com.jarlens.pipeline.PipelineInput
import com.jarlens.pipeline.PipelineRun
import com.jarlens.pipeline.PipelineRunner
import com.jarlens.pipeline.Results
import com.jarlens.pipeline.Stage
import com.jarlens.pipeline.StepListener
import com.jarlens.reader.ReadJar

/**
 * Analyses one JAR: builds the pipeline of stages (Read, Parse, Resolve, Shape, Model, Structure, Metrics), runs it and
 * assembles the [AnalysisResult] from its results. [listener] learns when each step starts and ends.
 */
class PackageAnalyzer(
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    private val thresholds: ThresholdConfig = ThresholdLoader.defaults(),
    private val listener: StepListener = StepListener.NONE,
    private val info: RunInfo = RunInfo()
) {
    private val parseOptions = ParseOptions(mergeNested, exclusionFilter, frameworkAnnotations)

    /**
     * Analyze a JAR file for package-level metrics and circular dependencies.
     */
    fun analyze(jarPath: String): AnalysisResult = when (val run = PipelineRunner(listener).run(pipeline(jarPath))) {
        is PipelineRun.Failed -> AnalysisResult.Failure(run.message)
        is PipelineRun.Completed -> withJudgment(
            result(run.results),
            excludedClasses = run.results[ParseClasses.PARSED_JAR].classes.count { parseOptions.isExcluded(it.name) }
        )
    }

    /** The pipeline of one analysis of the JAR at [jarPath]. */
    fun pipeline(jarPath: String): Pipeline {
        val input = PipelineInput.Builder()
            .with(ReadJar.JAR_PATH, jarPath)
            .with(ResolveAndShape.OPTIONS, ParseOptions(mergeNested, exclusionFilter, frameworkAnnotations))
            .with(Metrics.THRESHOLDS, thresholds)
            .build()
        return Pipeline(
            listOf(
                Stage("Read", listOf(ReadJar())),
                Stage("Parse", listOf(ParseClasses(ReadJar.JAR_CONTENTS)))
            ) +
                ResolveAndShape.stages(ParseClasses.PARSED_JAR, ReadJar.JAR_CONTENTS) +
                listOf(
                    ModelAndStructure.model(
                        ResolveAndShape.SHAPED,
                        ResolveAndShape.CLASS_KINDS,
                        ReadJar.JAR_PATH,
                        ReadJar.JAR_CONTENTS
                    ),
                    ModelAndStructure.structure(),
                    Metrics.stage(),
                    CycleComponentStage.stage()
                ),
            input
        )
    }

    /**
     * The result with the judgments of its own values: the detector and the health calculator read the result, so
     * they are a second step.
     */
    private fun withJudgment(result: AnalysisResult.Success, excludedClasses: Int): AnalysisResult.Success {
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

    private fun result(results: Results): AnalysisResult.Success {
        val jarName = results[ModelAndStructure.CODE_GRAPH].jar.name
        val summary = JarSummaryCalculator.calculate(results[Metrics.JAR_VALUES], jarName)
        return success(results, summary)
    }

    private fun success(results: Results, summary: JarSummary) = AnalysisResult.Success(
        packages = results[ModelAndStructure.PACKAGES],
        cycles = results[ModelAndStructure.PACKAGE_CYCLES],
        classCycles = results[ModelAndStructure.CLASS_CYCLES],
        graph = results[ModelAndStructure.CODE_GRAPH],
        dsmLayers = results[ModelAndStructure.DSM_LAYERS],
        dsmClusters = results[ModelAndStructure.DSM_CLUSTERS],
        packageCycleCounts = results[ModelAndStructure.PACKAGE_CYCLE_COUNTS],
        classCycleCounts = results[ModelAndStructure.CLASS_CYCLE_COUNTS],
        methodValues = results[Metrics.METHOD_VALUES],
        classValues = results[Metrics.CLASS_VALUES],
        packageValues = results[Metrics.PACKAGE_VALUES],
        jarValues = results[Metrics.JAR_VALUES],
        thresholds = results[Metrics.THRESHOLDS],
        violations = ViolationCatalog(ViolationSummary(0, 0, 0, 0, 0), emptyMap(), emptyMap(), emptyList()),
        summary = summary,
        health = HealthScoreCalculator.pending(summary),
        report = ReportSummary.PENDING,
        warnings = results[ParseClasses.PARSED_JAR].warnings,
        cycleComponents = results[CycleComponentStage.CYCLE_COMPONENTS],
        externalDependencies = results[ModelAndStructure.EXTERNAL_DEPENDENCIES]
    )
}
