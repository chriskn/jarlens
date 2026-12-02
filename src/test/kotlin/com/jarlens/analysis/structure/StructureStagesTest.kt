package com.jarlens.analysis.structure

import com.jarlens.analysis.graph.GraphStages
import com.jarlens.pipeline.Pipeline
import com.jarlens.pipeline.PipelineInput
import com.jarlens.pipeline.PipelineRun
import com.jarlens.pipeline.PipelineRunner
import com.jarlens.pipeline.StageMode
import com.jarlens.testdata.aCodeGraph
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class StructureStagesTest : FunSpec({

    test("the Structure stage runs its steps one after another, in this order") {
        val stage = StructureStages.structure()

        stage.name shouldBe "Structure"
        stage.mode shouldBe StageMode.SEQUENTIAL
        stage.steps.map { it.name } shouldBe listOf(
            "PackageCycles", "ClassCycles", "PackageCycleCounts", "ClassCycleCounts",
            "DsmLayers", "DsmClusters"
        )
    }

    test("the DSM layers and clusters follow the package dependencies of the code graph") {
        val packages = listOf(aPackage("com.a"), aPackage("com.b"), aPackage("com.c"))
        val graph = aCodeGraph(
            packages,
            listOf(aPackageDependency("com.a", "com.b"), aPackageDependency("com.b", "com.a"))
        )
        val input = PipelineInput.Builder()
            .with(GraphStages.PACKAGES, packages)
            .with(GraphStages.CODE_GRAPH, graph)
            .build()

        val run = PipelineRunner().run(Pipeline(listOf(StructureStages.structure()), input))

        val results = run.shouldBeInstanceOf<PipelineRun.Completed>().results
        results[StructureStages.DSM_LAYERS].tangles.map { it.packages.toSet() } shouldBe
            listOf(setOf("com.a", "com.b"))
        results[StructureStages.DSM_CLUSTERS].ordering shouldBe listOf("com.a", "com.b", "com.c")
    }
})
