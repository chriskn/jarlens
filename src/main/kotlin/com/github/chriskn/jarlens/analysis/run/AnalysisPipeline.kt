package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.analysis.components.CycleComponentStage
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.parser.ParseClassesStep
import com.github.chriskn.jarlens.parser.ParseOptions
import com.github.chriskn.jarlens.parser.ResolveAndFilterStages
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.Stage
import com.github.chriskn.jarlens.reader.ReadJarStep

/**
 * The stages of one analysis (Read, Parse, Resolve, FilterAndMerge, Model, Structure, Metrics, Components) and their
 * input.
 */
class AnalysisPipeline(
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    private val thresholds: ThresholdConfig = ThresholdLoader.defaults()
) {
    /** The pipeline of one analysis of the JAR at [jarPath]. */
    fun pipeline(jarPath: String): Pipeline {
        val input = PipelineInput.Builder()
            .with(ReadJarStep.JAR_PATH, jarPath)
            .with(ResolveAndFilterStages.OPTIONS, ParseOptions(mergeNested, exclusionFilter, frameworkAnnotations))
            .with(MetricsStage.THRESHOLDS, thresholds)
            .build()
        return Pipeline(
            listOf(
                Stage("Read", listOf(ReadJarStep())),
                Stage("Parse", listOf(ParseClassesStep(ReadJarStep.JAR_CONTENTS)))
            ) +
                ResolveAndFilterStages.stages(ParseClassesStep.PARSED_JAR, ReadJarStep.JAR_CONTENTS) +
                listOf(
                    GraphStages.model(
                        ResolveAndFilterStages.ANALYSED_CLASSES,
                        ResolveAndFilterStages.CLASS_KINDS,
                        ReadJarStep.JAR_PATH,
                        ReadJarStep.JAR_CONTENTS
                    ),
                    StructureStages.structure(),
                    MetricsStage.stage(),
                    CycleComponentStage.stage()
                ),
            input
        )
    }
}
