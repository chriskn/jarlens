package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_CLASS_WMC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_METHOD_COMPLEXITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.CYCLOMATIC_COMPLEXITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_METHOD_CC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_WMC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_METHOD_CC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_WMC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.LOOP_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_CLASS_WMC
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_LOCALS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_LOCALS_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_LOOP_NESTING_DEPTH
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_METHOD_CC_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_METHOD_COMPLEXITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_STACK
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_STACK_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.SWITCH_CASE_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.WEIGHTED_METHODS_PER_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricValues

/** COMPLEXITY: cyclomatic complexity, loops, stack and locals, and their class, package and JAR aggregates. */
internal object ComplexityMetrics {
    fun method(method: Method, out: MetricValues.Builder) {
        out[CYCLOMATIC_COMPLEXITY] = method.cyclomaticComplexity
        out[LOOP_COUNT] = method.loopCount
        out[MAX_LOOP_NESTING_DEPTH] = method.maxLoopNestingDepth
        out[MAX_STACK] = method.maxStack
        out[MAX_LOCALS] = method.maxLocals
        out[SWITCH_CASE_COUNT] = method.switchCaseCount
    }

    fun cls(input: ClassInput, out: MetricValues.Builder) {
        val complexities = input.methods.map { it.int(CYCLOMATIC_COMPLEXITY) }
        out[WEIGHTED_METHODS_PER_CLASS] = complexities.sum()
        out[AVG_METHOD_COMPLEXITY] = average(complexities)
        out[MAX_METHOD_COMPLEXITY] = complexities.maxOrNull() ?: 0
        out[MAX_STACK_CLASS] = input.methods.maxOfOrNull { it.int(MAX_STACK) } ?: 0
        out[MAX_LOCALS_CLASS] = input.methods.maxOfOrNull { it.int(MAX_LOCALS) } ?: 0
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        val wmcs = input.classes.map { it.int(WEIGHTED_METHODS_PER_CLASS) }
        out[AVG_CLASS_WMC] = average(wmcs)
        out[MAX_CLASS_WMC] = wmcs.maxOrNull() ?: 0
        out[MAX_METHOD_CC_PKG] = input.methods.maxOfOrNull { it.int(CYCLOMATIC_COMPLEXITY) } ?: 0
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val wmcs = input.classes.map { it.int(WEIGHTED_METHODS_PER_CLASS) }
        val complexities = input.methods.map { it.int(CYCLOMATIC_COMPLEXITY) }
        out[JAR_AVG_WMC] = average(wmcs)
        out[JAR_MAX_WMC] = wmcs.maxOrNull() ?: 0
        out[JAR_AVG_METHOD_CC] = average(complexities)
        out[JAR_MAX_METHOD_CC] = complexities.maxOrNull() ?: 0
    }
}
