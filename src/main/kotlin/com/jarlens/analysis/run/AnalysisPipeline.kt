package com.jarlens.analysis.run

import com.jarlens.analysis.components.CycleComponentStage
import com.jarlens.analysis.graph.GraphStages
import com.jarlens.analysis.metrics.Metrics
import com.jarlens.analysis.structure.StructureStages
import com.jarlens.analysis.thresholds.ThresholdLoader
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.parser.ParseClasses
import com.jarlens.parser.ParseOptions
import com.jarlens.parser.ResolveAndShape
import com.jarlens.parser.resolve.FrameworkAnnotations
import com.jarlens.pipeline.Pipeline
import com.jarlens.pipeline.PipelineInput
import com.jarlens.pipeline.Stage
import com.jarlens.reader.ReadJar

/** The stages of one analysis (Read, Parse, Resolve, Shape, Model, Structure, Metrics, Components) and their input. */
class AnalysisPipeline(
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    private val thresholds: ThresholdConfig = ThresholdLoader.defaults()
) {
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
                    GraphStages.model(
                        ResolveAndShape.SHAPED,
                        ResolveAndShape.CLASS_KINDS,
                        ReadJar.JAR_PATH,
                        ReadJar.JAR_CONTENTS
                    ),
                    StructureStages.structure(),
                    Metrics.stage(),
                    CycleComponentStage.stage()
                ),
            input
        )
    }
}
