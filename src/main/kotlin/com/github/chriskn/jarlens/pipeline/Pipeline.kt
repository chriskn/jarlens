package com.github.chriskn.jarlens.pipeline

/** How the steps of a stage run. */
enum class StageMode {
    /** One after another; a step may also need the results of earlier steps of the same stage. */
    SEQUENTIAL,

    /** Independent of each other; a step may only need results of earlier stages. */
    PARALLEL
}

/** A named group of steps. */
class Stage(val name: String, val steps: List<Step<*>>, val mode: StageMode = StageMode.SEQUENTIAL)

/** The values a run starts from, such as the JAR path and the options. Steps read them like results. */
class PipelineInput private constructor(internal val values: Map<ResultKey<*>, Any>) {

    /** Collects the input values, each under its key. */
    class Builder {
        private val values = LinkedHashMap<ResultKey<*>, Any>()

        fun <T : Any> with(key: ResultKey<T>, value: T): Builder = apply {
            require(key !in values) { "Input '$key' is given twice" }
            values[key] = value
        }

        fun build(): PipelineInput = PipelineInput(values.toMap())
    }

    companion object {
        val NONE = PipelineInput(emptyMap())
    }
}

/**
 * An ordered list of stages and the input they start from. A pipeline lives for one run and always starts from the
 * beginning. It is checked when it is built, before any step runs:
 * - every key is produced once, by the input or by one step;
 * - a step needs only keys of the input or of earlier stages, or, in a [StageMode.SEQUENTIAL] stage, of earlier steps
 *   of its own stage.
 */
class Pipeline(val stages: List<Stage>, val input: PipelineInput = PipelineInput.NONE) {

    init {
        val available = input.values.keys.toMutableSet()
        stages.forEach { stage ->
            val producedInStage = mutableSetOf<ResultKey<*>>()
            stage.steps.forEach { step ->
                step.needs.forEach { key -> checkNeed(stage, step, key, available, producedInStage) }
                require(step.produces !in available && step.produces !in producedInStage) {
                    "Step '${step.name}' produces '${step.produces}', which is already produced"
                }
                producedInStage += step.produces
                if (stage.mode == StageMode.SEQUENTIAL) available += step.produces
            }
            available += producedInStage
        }
    }

    private fun checkNeed(
        stage: Stage,
        step: Step<*>,
        key: ResultKey<*>,
        available: Set<ResultKey<*>>,
        producedInStage: Set<ResultKey<*>>
    ) {
        require(key !in producedInStage || stage.mode == StageMode.SEQUENTIAL) {
            "Step '${step.name}' of the parallel stage '${stage.name}' needs '$key' from its own stage"
        }
        // In a sequential stage, the keys produced so far are already available
        require(key in available) {
            "Step '${step.name}' needs '$key', which no earlier step or input produces"
        }
    }
}
