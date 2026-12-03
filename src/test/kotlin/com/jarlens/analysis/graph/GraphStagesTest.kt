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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val ANALYSED_CLASSES = ResultKey<List<ParsedClass>>("analysedClasses")
private val JAR_CLASSES = ResultKey<List<ParsedClass>>("jarClasses")
private val JAR_PATH = ResultKey<String>("jarPath")
private val CONTENTS = ResultKey<JarContents>("contents")

class GraphStagesTest : FunSpec({

    test("the Model stage runs its steps one after another, in this order") {
        val stage = GraphStages.model(ANALYSED_CLASSES, JAR_CLASSES, JAR_PATH, CONTENTS)

        stage.name shouldBe "Model"
        stage.mode shouldBe StageMode.SEQUENTIAL
        stage.steps.map { it.name } shouldBe
            listOf("BuildDomainModel", "Inheritance", "CallGraph", "BuildCodeGraph", "ExternalDependencies")
    }

    test("a constructor is a method of kind CONSTRUCTOR, with its descriptor and visibility") {
        val constructor = ParsedMethod(
            "<init>",
            "(Ljava/lang/String;I)V",
            emptySet(),
            visibility = Visibility.PRIVATE,
            kind = MethodKind.CONSTRUCTOR
        )
        val analysedClasses = listOf(
            ParsedClass("com/a/Kind", null, emptyList(), listOf(constructor), emptySet(), emptyMap(), null)
        )
        val input = PipelineInput.Builder()
            .with(ANALYSED_CLASSES, analysedClasses)
            .with(JAR_CLASSES, analysedClasses)
            .with(JAR_PATH, "a.jar")
            .with(CONTENTS, JarContents(emptyMap(), emptySet()))
            .build()

        val run = PipelineRunner().run(
            Pipeline(listOf(GraphStages.model(ANALYSED_CLASSES, JAR_CLASSES, JAR_PATH, CONTENTS)), input)
        )

        val method = run.shouldBeInstanceOf<PipelineRun.Completed>().results[GraphStages.PACKAGES]
            .single().classes.single().methods.single()
        method.kind shouldBe MethodKind.CONSTRUCTOR
        method.descriptor shouldBe "(Ljava/lang/String;I)V"
        method.visibility shouldBe Visibility.PRIVATE
    }

    test("a call to an inherited method resolves to the superclass that declares it") {
        val call = Invocation("com/a/Job", "run()V", "com/a/Job", "log()V", DependencyType.DEPENDENCY)
        val analysedClasses = listOf(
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
            .with(ANALYSED_CLASSES, analysedClasses)
            .with(JAR_CLASSES, analysedClasses)
            .with(JAR_PATH, "a.jar")
            .with(CONTENTS, JarContents(emptyMap(), emptySet()))
            .build()

        val run = PipelineRunner().run(
            Pipeline(listOf(GraphStages.model(ANALYSED_CLASSES, JAR_CLASSES, JAR_PATH, CONTENTS)), input)
        )

        val packages = run.shouldBeInstanceOf<PipelineRun.Completed>().results[GraphStages.PACKAGES]
        val classes = packages.single().classes.associateBy { it.name }
        classes.getValue("com.a.Job").methods.single().outgoingCalls.map { "${it.toClass}#${it.toMethod}" } shouldBe
            listOf("com.a.Base#log()V")
        classes.getValue("com.a.Base").methods.single().incomingCalls.map { it.fromClass } shouldBe
            listOf("com.a.Job")
    }
})
