package com.jarlens.analysis

import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.Results
import com.jarlens.pipeline.Step

/** A step of the Model, Structure, Metrics or Components stage. */
internal class AnalysisStep<T : Any>(
    override val name: String,
    override val produces: ResultKey<T>,
    override val needs: Set<ResultKey<*>>,
    private val compute: (Results) -> T
) : Step<T> {
    override fun run(results: Results): T = compute(results)
}
