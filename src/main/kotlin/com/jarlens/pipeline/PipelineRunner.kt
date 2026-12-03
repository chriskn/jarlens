package com.jarlens.pipeline

import kotlin.time.Duration
import kotlin.time.TimeSource

/** Learns when each step starts and ends; the runner itself prints nothing. */
interface StepListener {
    fun stepStarted(stage: Stage, step: Step<*>) {}

    /** Called when [step] ends, also when it fails. */
    fun stepFinished(stage: Stage, step: Step<*>, duration: Duration) {}

    companion object {
        val NONE = object : StepListener {}
    }
}

/** The outcome of one run. */
sealed interface PipelineRun {
    /** Every step produced its result; [results] gives access to all of them. */
    class Completed(val results: Results) : PipelineRun

    /** [step] threw a [StepFailure]; later steps did not run. */
    data class Failed(val step: String, val message: String) : PipelineRun
}

/**
 * Runs the stages of a [Pipeline] in order and the steps of a stage one after another (a [StageMode.PARALLEL] stage
 * too: the parallel runner was dropped). A [StepFailure] stops the run with its message; any other exception
 * propagates unchanged.
 */
class PipelineRunner(private val listener: StepListener = StepListener.NONE) {

    fun run(pipeline: Pipeline): PipelineRun {
        val store = LinkedHashMap<ResultKey<*>, Any>(pipeline.input.values)
        for (stage in pipeline.stages) {
            for (step in stage.steps) {
                listener.stepStarted(stage, step)
                val start = TimeSource.Monotonic.markNow()
                try {
                    store[step.produces] = step.run(StepResults(step, store))
                } catch (failure: StepFailure) {
                    return PipelineRun.Failed(step.name, failure.message)
                } finally {
                    listener.stepFinished(stage, step, start.elapsedNow())
                }
            }
        }
        return PipelineRun.Completed(AllResults(store))
    }

    /** What [step] may read: the results it declared, once produced. */
    private class StepResults(private val step: Step<*>, private val store: Map<ResultKey<*>, Any>) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T {
            check(key in step.needs) { "Step '${step.name}' reads '$key' without declaring it" }
            return read(store, key)
        }
    }

    private class AllResults(private val store: Map<ResultKey<*>, Any>) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T = read(store, key)
    }
}

// TODO Refactor: check the codebase for @Suppress. Here we are pressing an real design issue
@Suppress("UNCHECKED_CAST") // a value is stored only under the key of its own type
private fun <T : Any> read(store: Map<ResultKey<*>, Any>, key: ResultKey<T>): T =
    checkNotNull(store[key]) { "Result '$key' was not produced" } as T
