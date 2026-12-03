package com.jarlens.pipeline

/** The typed name of a result; each key is one constant, compared by identity. */
class ResultKey<T : Any>(private val name: String) {
    override fun toString(): String = name
}

// TODO Refactor: I dont like how result works with string keys. Why not data classes as results?
/** The results a step may read: the pipeline input and the results of earlier steps that it [Step.needs]. */
interface Results {
    /** The result of [key]; fails when it was not produced or the step did not declare it. */
    operator fun <T : Any> get(key: ResultKey<T>): T
}

/**
 * One unit of work of a [Stage]. It reads the results it [needs] and produces exactly one result, [produces]. Steps
 * never call each other; results flow forward through the result store.
 */
interface Step<T : Any> {
    val name: String
    val produces: ResultKey<T>
    val needs: Set<ResultKey<*>>

    fun run(results: Results): T
}

/** Thrown by a step that cannot produce its result. It stops the run, which fails with [message]. */
class StepFailure(override val message: String) : RuntimeException(message)
