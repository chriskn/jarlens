package com.jarlens.analysis.run

import com.jarlens.analysis.components.CycleComponentStage
import com.jarlens.analysis.graph.GraphStages
import com.jarlens.analysis.metrics.MetricsStage
import com.jarlens.analysis.structure.StructureStages
import com.jarlens.analysis.thresholds.ThresholdLoader
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.parser.ParseClassesStep
import com.jarlens.parser.ParseOptions
import com.jarlens.parser.ResolveAndFilterStages
import com.jarlens.parser.resolve.FrameworkAnnotations
import com.jarlens.pipeline.Pipeline
import com.jarlens.pipeline.PipelineInput
import com.jarlens.pipeline.Stage
import com.jarlens.reader.ReadJarStep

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
