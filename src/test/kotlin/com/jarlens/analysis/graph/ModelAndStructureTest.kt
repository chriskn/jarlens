package com.jarlens.analysis.graph

import com.jarlens.model.code.DependencyType
import com.jarlens.model.code.MethodKind
import com.jarlens.model.code.Visibility
import com.jarlens.model.jar.JarContents
import com.jarlens.parser.Invocation
import com.jarlens.parser.ParsedClass
import com.jarlens.parser.ParsedMethod
import com.jarlens.pipeline.Pipeline
import com.jarlens.pipeline.PipelineInput
import com.jarlens.pipeline.PipelineRun
import com.jarlens.pipeline.PipelineRunner
import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.StageMode
import com.jarlens.testdata.aCodeGraph
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val SHAPED = ResultKey<List<ParsedClass>>("shaped")
private val JAR_CLASSES = ResultKey<List<ParsedClass>>("jarClasses")
private val JAR_PATH = ResultKey<String>("jarPath")
private val CONTENTS = ResultKey<JarContents>("contents")

class ModelAndStructureTest : FunSpec({

    test("the Model and Structure stages run their steps one after another, in this order") {
        val stages = listOf(
            ModelAndStructure.model(SHAPED, JAR_CLASSES, JAR_PATH, CONTENTS),
            ModelAndStructure.structure()
        )

        stages.map { it.name } shouldBe listOf("Model", "Structure")
        stages.map { it.mode } shouldBe listOf(StageMode.SEQUENTIAL, StageMode.SEQUENTIAL)
        stages.map { stage -> stage.steps.map { it.name } } shouldBe listOf(
            listOf("BuildDomainModel", "Inheritance", "CallGraph", "BuildCodeGraph", "ExternalDependencies"),
            listOf(
                "PackageCycles", "ClassCycles", "PackageCycleCounts", "ClassCycleCounts",
                "DsmLayers", "DsmClusters"
            )
        )
    }

    test("a constructor is a method of kind CONSTRUCTOR, with its descriptor and visibility") {
        val constructor = ParsedMethod(
            "<init>",
            "(Ljava/lang/String;I)V",
            emptySet(),
            visibility = Visibility.PRIVATE,
            kind = MethodKind.CONSTRUCTOR
        )
        val shaped = listOf(
            ParsedClass("com/a/Kind", null, emptyList(), listOf(constructor), emptySet(), emptyMap(), null)
        )
        val input = PipelineInput.Builder()
            .with(SHAPED, shaped)
            .with(JAR_CLASSES, shaped)
            .with(JAR_PATH, "a.jar")
            .with(CONTENTS, JarContents(emptyMap(), emptySet()))
            .build()

        val run = PipelineRunner().run(
            Pipeline(listOf(ModelAndStructure.model(SHAPED, JAR_CLASSES, JAR_PATH, CONTENTS)), input)
        )

        val method = run.shouldBeInstanceOf<PipelineRun.Completed>().results[ModelAndStructure.PACKAGES]
            .single().classes.single().methods.single()
        method.kind shouldBe MethodKind.CONSTRUCTOR
        method.descriptor shouldBe "(Ljava/lang/String;I)V"
        method.visibility shouldBe Visibility.PRIVATE
    }

    test("a call to an inherited method resolves to the superclass that declares it") {
        val call = Invocation("com/a/Job", "run()V", "com/a/Job", "log()V", DependencyType.DEPENDENCY)
        val shaped = listOf(
            // the root of the JAR's hierarchy: no superclass, as java/lang/Object or module-info
            ParsedClass(
                "com/a/Base",
                null,
                emptyList(),
                listOf(ParsedMethod("log", "()V", emptySet())),
                emptySet(),
                emptyMap(),
                null
            ),
            ParsedClass(
                "com/a/Job",
                "com/a/Base",
                emptyList(),
                listOf(ParsedMethod("run", "()V", emptySet(), invokes = listOf(call))),
                emptySet(),
                emptyMap(),
                null
            )
        )
        val input = PipelineInput.Builder()
            .with(SHAPED, shaped)
            .with(JAR_CLASSES, shaped)
            .with(JAR_PATH, "a.jar")
            .with(CONTENTS, JarContents(emptyMap(), emptySet()))
            .build()

        val run = PipelineRunner().run(
            Pipeline(listOf(ModelAndStructure.model(SHAPED, JAR_CLASSES, JAR_PATH, CONTENTS)), input)
        )

        val packages = run.shouldBeInstanceOf<PipelineRun.Completed>().results[ModelAndStructure.PACKAGES]
        val classes = packages.single().classes.associateBy { it.name }
        classes.getValue("com.a.Job").methods.single().outgoingCalls.map { "${it.toClass}#${it.toMethod}" } shouldBe
            listOf("com.a.Base#log()V")
        classes.getValue("com.a.Base").methods.single().incomingCalls.map { it.fromClass } shouldBe
            listOf("com.a.Job")
    }

    test("the DSM layers and clusters follow the package dependencies of the code graph") {
        val packages = listOf(aPackage("com.a"), aPackage("com.b"), aPackage("com.c"))
        val graph = aCodeGraph(
            packages,
            listOf(aPackageDependency("com.a", "com.b"), aPackageDependency("com.b", "com.a"))
        )
        val input = PipelineInput.Builder()
            .with(ModelAndStructure.PACKAGES, packages)
            .with(ModelAndStructure.CODE_GRAPH, graph)
            .build()

        val run = PipelineRunner().run(Pipeline(listOf(ModelAndStructure.structure()), input))

        val results = run.shouldBeInstanceOf<PipelineRun.Completed>().results
        results[ModelAndStructure.DSM_LAYERS].tangles.map { it.packages.toSet() } shouldBe
            listOf(setOf("com.a", "com.b"))
        results[ModelAndStructure.DSM_CLUSTERS].ordering shouldBe listOf("com.a", "com.b", "com.c")
    }
})
