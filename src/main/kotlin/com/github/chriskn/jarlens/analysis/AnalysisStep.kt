package com.github.chriskn.jarlens.analysis

import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.pipeline.Step

/** A step of the Model, Structure, Metrics or Components stage. */
internal class AnalysisStep<T : Any>(
    override val name: String,
    override val produces: ResultKey<T>,
    override val needs: Set<ResultKey<*>>,
    private val compute: (Results) -> T
) : Step<T> {
    override fun run(results: Results): T = compute(results)
}
