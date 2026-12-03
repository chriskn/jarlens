package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_INSTRUCTION_COUNT_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_METHOD_PARAMETER_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.GENERATED_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.INSTRUCTION_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_ABSTRACT_CLASSES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_INSTRUCTIONS_PER_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_CLASSES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_ENUMS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_INTERFACES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_INSTRUCTIONS_PER_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_METHODS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PACKAGES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_TOTAL_INSTRUCTIONS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_INSTRUCTION_COUNT_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.MAX_METHOD_PARAMETER_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PARAMETER_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG
import com.github.chriskn.jarlens.model.metrics.MetricValues

/** SIZE: counts of elements and bytecode instructions. */
internal object SizeMetrics {
    fun method(method: Method, out: MetricValues.Builder) {
        out[INSTRUCTION_COUNT] = method.instructionCount
        out[PARAMETER_COUNT] = method.parameterCount
    }

    fun cls(input: ClassInput, out: MetricValues.Builder) {
        val parameters = input.methods.map { it.int(PARAMETER_COUNT) }
        out[METHOD_COUNT] = input.cls.methods.size
        out[TOTAL_INSTRUCTION_COUNT_CLASS] = input.methods.sumOf { it.int(INSTRUCTION_COUNT) }
        out[AVG_METHOD_PARAMETER_COUNT] = average(parameters)
        out[MAX_METHOD_PARAMETER_COUNT] = parameters.maxOrNull() ?: 0
        out[GENERATED_METHOD_COUNT] = input.cls.generatedMethodCount
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        val totals = input.classes.map { it.int(TOTAL_INSTRUCTION_COUNT_CLASS) }
        out[CLASS_COUNT] = input.pkg.classes.size
        out[TOTAL_INSTRUCTION_COUNT_PKG] = totals.sum()
        out[AVG_INSTRUCTION_COUNT_PKG] = average(totals)
        out[MAX_INSTRUCTION_COUNT_PKG] = totals.maxOrNull() ?: 0
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val classes = input.packages.flatMap { it.classes }
        val totals = input.classes.map { it.int(TOTAL_INSTRUCTION_COUNT_CLASS) }
        out[JAR_PACKAGES] = input.packages.size
        out[JAR_CLASSES] = classes.size
        out[JAR_ABSTRACT_CLASSES] = classes.count { it.isAbstract }
        out[JAR_INTERFACES] = classes.count { it.isInterface }
        out[JAR_ENUMS] = classes.count { it.isEnum }
        out[JAR_METHODS] = input.methods.size
        out[JAR_TOTAL_INSTRUCTIONS] = totals.sumOf { it.toLong() }
        out[JAR_AVG_INSTRUCTIONS_PER_CLASS] = average(totals)
        out[JAR_MAX_INSTRUCTIONS_PER_CLASS] = totals.maxOfOrNull { it.toLong() } ?: 0L
    }
}

/** The average of [values], 0.0 for none (the quirk of 18-RESEARCH.md section 5, kept). */
internal fun average(values: List<Int>): Double = if (values.isEmpty()) 0.0 else values.average()
