package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success

/**
 * Every package dependency of the analysis, from one package to another, with the class dependencies behind it. The
 * browser adds them up for any two boxes of a picture, so an unfolded package draws its sub-packages' dependencies
 * from the sub-packages and not from itself.
 */
internal object PackagePairs {
    val HEADERS = listOf("From", "To", "Classes", "Cyclic")

    fun of(result: Success): List<List<Any>> = result.graph.packageDependencies().map { dep ->
        val component = result.cycleComponents.packageComponent(dep.from)
        listOf(
            GraphRows.id(dep.from),
            GraphRows.id(dep.to),
            dep.classCount,
            component.isNotEmpty() && component == result.cycleComponents.packageComponent(dep.to)
        )
    }
}
