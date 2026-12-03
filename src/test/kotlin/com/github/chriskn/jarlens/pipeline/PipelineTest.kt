package com.github.chriskn.jarlens.pipeline

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration

private val A = ResultKey<String>("a")
private val B = ResultKey<String>("b")
private val C = ResultKey<String>("c")
private val INPUT = ResultKey<Int>("input")

/** A step from a lambda; [ran] records the order in which steps run. */
private class TestStep<T : Any>(
    override val name: String,
    override val produces: ResultKey<T>,
    override val needs: Set<ResultKey<*>> = emptySet(),
    private val ran: MutableList<String> = mutableListOf(),
    private val body: (Results) -> T
) : Step<T> {
    override fun run(results: Results): T {
        ran += name
        return body(results)
    }
}

private fun completed(run: PipelineRun): Results = run.shouldBeInstanceOf<PipelineRun.Completed>().results

class PipelineTest : FunSpec({

    context("order") {
        test("stages run in order and the steps of a stage one after another, each reading earlier results") {
            val ran = mutableListOf<String>()
            val pipeline = Pipeline(
                listOf(
                    Stage("first", listOf(TestStep("a", A, ran = ran) { "a" })),
                    Stage(
                        "second",
                        listOf(
                            TestStep("b", B, setOf(A), ran) { it[A] + "b" },
                            TestStep("c", C, setOf(A, B), ran) { it[B] + "c" }
                        )
                    )
                )
            )

            val results = completed(PipelineRunner().run(pipeline))

            ran shouldBe listOf("a", "b", "c")
            results[C] shouldBe "abc"
        }

        test("steps read the input like results") {
            val input = PipelineInput.Builder().with(INPUT, 2).build()
            val pipeline =
                Pipeline(listOf(Stage("s", listOf(TestStep("a", A, setOf(INPUT)) { "x".repeat(it[INPUT]) }))), input)

            completed(PipelineRunner().run(pipeline))[A] shouldBe "xx"
        }

        test("a parallel stage may need the results of earlier stages") {
            val pipeline = Pipeline(
                listOf(
                    Stage("first", listOf(TestStep("a", A) { "a" })),
                    Stage(
                        "second",
                        listOf(TestStep("b", B, setOf(A)) { it[A] + "b" }, TestStep("c", C, setOf(A)) { it[A] + "c" }),
                        StageMode.PARALLEL
                    )
                )
            )

            val results = completed(PipelineRunner().run(pipeline))

            results[B] shouldBe "ab"
            results[C] shouldBe "ac"
        }
    }

    context("validation before the first step runs") {
        test("a needed key that nothing produces") {
            val ran = mutableListOf<String>()
            shouldThrow<IllegalArgumentException> {
                Pipeline(
                    listOf(
                        Stage("first", listOf(TestStep("a", A, ran = ran) { "a" })),
                        Stage("second", listOf(TestStep("c", C, setOf(B), ran) { "c" }))
                    )
                )
            }.message shouldBe "Step 'c' needs 'b', which no earlier step or input produces"
            ran shouldBe emptyList()
        }

        test("a key needed from a later step of the same stage") {
            shouldThrow<IllegalArgumentException> {
                Pipeline(listOf(Stage("s", listOf(TestStep("b", B, setOf(A)) { "b" }, TestStep("a", A) { "a" }))))
            }.message shouldBe "Step 'b' needs 'a', which no earlier step or input produces"
        }

        test("a key produced twice") {
            val first = TestStep("a", A) { "a" }
            val again = TestStep("again", A) { "a" }
            shouldThrow<IllegalArgumentException> {
                Pipeline(listOf(Stage("first", listOf(first)), Stage("second", listOf(again))))
            }.message shouldBe "Step 'again' produces 'a', which is already produced"
        }

        test("a key produced twice in one parallel stage") {
            val first = TestStep("a", A) { "a" }
            val again = TestStep("again", A) { "a" }
            shouldThrow<IllegalArgumentException> {
                Pipeline(listOf(Stage("s", listOf(first, again), StageMode.PARALLEL)))
            }.message shouldBe "Step 'again' produces 'a', which is already produced"
        }

        test("a step that produces an input key") {
            val input = PipelineInput.Builder().with(INPUT, 1).build()
            shouldThrow<IllegalArgumentException> {
                Pipeline(listOf(Stage("s", listOf(TestStep("input", INPUT) { 2 }))), input)
            }.message shouldBe "Step 'input' produces 'input', which is already produced"
        }

        test("a dependency inside a parallel stage") {
            val a = TestStep("a", A) { "a" }
            val b = TestStep("b", B, setOf(A)) { "b" }
            shouldThrow<IllegalArgumentException> {
                Pipeline(listOf(Stage("s", listOf(a, b), StageMode.PARALLEL)))
            }.message shouldBe "Step 'b' of the parallel stage 's' needs 'a' from its own stage"
        }

        test("an input key given twice") {
            shouldThrow<IllegalArgumentException> {
                PipelineInput.Builder().with(INPUT, 1).with(INPUT, 2)
            }.message shouldBe "Input 'input' is given twice"
        }
    }

    context("errors") {
        test("a step failure stops the run with the step's message") {
            val ran = mutableListOf<String>()
            val pipeline = Pipeline(
                listOf(
                    Stage("first", listOf(TestStep("a", A, ran = ran) { throw StepFailure("Not a ZIP file") })),
                    Stage("second", listOf(TestStep("b", B, ran = ran) { "b" }))
                )
            )

            PipelineRunner().run(pipeline) shouldBe PipelineRun.Failed("a", "Not a ZIP file")
            ran shouldBe listOf("a")
        }

        test("any other exception propagates unchanged") {
            val bug = IllegalStateException("bug")
            val pipeline = Pipeline(listOf(Stage("s", listOf(TestStep<String>("a", A) { throw bug }))))

            shouldThrow<IllegalStateException> { PipelineRunner().run(pipeline) } shouldBe bug
        }

        test("a step cannot read a result it did not declare") {
            val pipeline = Pipeline(
                listOf(Stage("s", listOf(TestStep("a", A) { "a" }, TestStep("b", B) { it[A] })))
            )

            shouldThrow<IllegalStateException> { PipelineRunner().run(pipeline) }
                .message shouldBe "Step 'b' reads 'a' without declaring it"
        }

        test("the results of a run hold only what was produced") {
            val results =
                completed(PipelineRunner().run(Pipeline(listOf(Stage("s", listOf(TestStep("a", A) { "a" }))))))

            shouldThrow<IllegalStateException> { results[B] }.message shouldBe "Result 'b' was not produced"
        }
    }

    context("listener") {
        test("reports the start and end of every step, also of a failing one, with its duration") {
            val events = mutableListOf<String>()
            val durations = mutableListOf<Duration>()
            val listener = object : StepListener {
                override fun stepStarted(stage: Stage, step: Step<*>) {
                    events += "start ${stage.name}/${step.name}"
                }

                override fun stepFinished(stage: Stage, step: Step<*>, duration: Duration) {
                    events += "end ${stage.name}/${step.name}"
                    durations += duration
                }
            }
            val pipeline = Pipeline(
                listOf(
                    Stage("first", listOf(TestStep("a", A) { "a" })),
                    Stage("second", listOf(TestStep<String>("b", B) { throw StepFailure("failed") }))
                )
            )

            PipelineRunner(listener).run(pipeline)

            events shouldBe listOf("start first/a", "end first/a", "start second/b", "end second/b")
            durations.all { !it.isNegative() } shouldBe true
        }

        test("the default listener ignores the events") {
            val pipeline = Pipeline(listOf(Stage("s", listOf(TestStep("a", A) { "a" }))))

            completed(PipelineRunner(StepListener.NONE).run(pipeline))[A] shouldBe "a"
        }
    }

    test("a key prints as its name") {
        A.toString() shouldBe "a"
    }
})
