package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.StageMode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val PARSED = ResultKey<ParsedJar>("parsed")
private val CONTENTS = ResultKey<JarContents>("contents")

private fun parsedClass(name: String, inner: InnerClassInfo? = null) =
    ParsedClass(name, "java/lang/Object", emptyList(), emptyList(), emptySet(), emptyMap(), inner)

private val CLASSES = listOf(
    parsedClass("app/Outer"),
    parsedClass("app/Outer\$Inner", InnerClassInfo("app/Outer", "Inner", isAnonymous = false, isLocal = false)),
    parsedClass("app/Kind\$WhenMappings"),
    parsedClass("app/Local", InnerClassInfo(null, "Local", isAnonymous = false, isLocal = true)),
    parsedClass("gen/Generated")
)

private fun shape(options: ParseOptions): List<String> {
    val input = PipelineInput.Builder()
        .with(PARSED, ParsedJar(CLASSES, emptyList()))
        .with(CONTENTS, JarContents(emptyMap(), emptySet()))
        .with(ResolveAndFilterStages.OPTIONS, options)
        .build()
    val run = PipelineRunner().run(Pipeline(ResolveAndFilterStages.stages(PARSED, CONTENTS), input))
    val results = run.shouldBeInstanceOf<PipelineRun.Completed>().results
    return results[ResolveAndFilterStages.ANALYSED_CLASSES].map { it.name }
}

class ResolveAndFilterStagesTest : FunSpec({

    test("the Resolve and FilterAndMerge stages run their steps one after another, in this order") {
        val stages = ResolveAndFilterStages.stages(PARSED, CONTENTS)

        stages.map { it.name } shouldBe listOf("Resolve", "FilterAndMerge")
        stages.map { it.mode } shouldBe listOf(StageMode.SEQUENTIAL, StageMode.SEQUENTIAL)
        stages.map { stage -> stage.steps.map { it.name } } shouldBe listOf(
            listOf("ResolveClassKinds", "ResolveMethodKinds", "ResolveForeignData", "ResolveFramework"),
            listOf(
                "MergeAnonymousClasses",
                "DropKotlinArtifacts",
                "ApplyExclusions",
                "MergeNestedClasses",
                "DropLocalClasses"
            )
        )
    }

    test("shaping drops Kotlin artifacts, excluded classes and local classes without a host") {
        val excluded = ParseOptions(exclusionFilter = ExclusionFilter(packagePrefixes = listOf("gen")))

        shape(excluded) shouldBe listOf("app/Outer", "app/Outer\$Inner")
    }

    test("nested classes are merged only with --merge-nested") {
        shape(ParseOptions()) shouldBe listOf("app/Outer", "app/Outer\$Inner", "gen/Generated")
        shape(ParseOptions(mergeNested = true)) shouldBe listOf("app/Outer", "gen/Generated")
    }

    test("with --merge-nested, the nested classes of an excluded class are excluded too") {
        val outer = ExclusionFilter(classPatterns = listOf("app.Outer"))

        ParseOptions(mergeNested = true, exclusionFilter = outer).isExcluded("app/Outer\$Inner") shouldBe true
        ParseOptions(exclusionFilter = outer).isExcluded("app/Outer\$Inner") shouldBe false
    }
})
