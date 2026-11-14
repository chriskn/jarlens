package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Method
import com.jarlens.model.MetricMetadata
import com.jarlens.model.Package

/**
 * One row per method for the tabular exports (methods.csv and the Excel "Methods" sheet).
 * Defines columns and values once, so both formats stay identical.
 */
internal object MethodRows {
    const val NOT_AVAILABLE = "N/A"

    /** Column header to description, in output order. Descriptions feed metrics-legend.csv and Excel comments. */
    val COLUMNS: List<Pair<String, String>> = listOf(
        "Package" to "Package of the declaring class",
        "Class" to "Fully qualified name of the class; anonymous classes, and with --merge-nested nested " +
            "classes, are merged into it (see Declaring Class)",
        "Method" to "Method name (lambda bodies keep their compiler-generated name)",
        "Descriptor" to "JVM descriptor: parameter and return types, e.g. (II)I. Distinguishes overloads",
        MetricMetadata.METHOD_VISIBILITY.column(),
        MetricMetadata.IS_LAMBDA.column(),
        MetricMetadata.METHOD_KIND.column(),
        MetricMetadata.CYCLOMATIC_COMPLEXITY.column(),
        MetricMetadata.INSTRUCTION_COUNT.column(),
        MetricMetadata.LOOP_COUNT.column(),
        MetricMetadata.MAX_LOOP_NESTING_DEPTH.column(),
        MetricMetadata.SWITCH_CASE_COUNT.column(),
        MetricMetadata.MAX_STACK.column(),
        MetricMetadata.MAX_LOCALS.column(),
        MetricMetadata.PARAMETER_COUNT.column(),
        MetricMetadata.FAN_IN.column(),
        MetricMetadata.FAN_OUT.column(),
        MetricMetadata.COUPLING_FACTOR.column(),
        MetricMetadata.DISTINCT_CALLED_CLASSES.column(),
        MetricMetadata.ATFD_METHOD.column(),
        MetricMetadata.ATFD_RESOLVED_METHOD.column(),
        MetricMetadata.IS_STATIC.column(),
        MetricMetadata.HAS_BODY.column(),
        MetricMetadata.IS_GENERATED.column(),
        MetricMetadata.ENCLOSING_METHOD.column(),
        MetricMetadata.FIRST_LINE.column(),
        MetricMetadata.DECLARING_CLASS.column()
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** All methods of the result with their package and class, in package/class/method order. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> =
        result.packages.flatMap { pkg ->
            pkg.classes.flatMap { cls -> cls.methods.map { method -> row(pkg, cls, method) } }
        }

    /**
     * Values in [COLUMNS] order: Int, Boolean, String, or Double (coupling; [NOT_AVAILABLE] when undefined).
     * Enclosing method and first line are empty strings when unknown.
     */
    private fun row(pkg: Package, cls: Class, method: Method): List<Any> = listOf(
        pkg.name,
        cls.name,
        method.name,
        method.descriptor,
        method.visibility.name,
        method.isLambda,
        method.kind.name,
        method.cyclomaticComplexity,
        method.instructionCount,
        method.loopCount,
        method.maxLoopNestingDepth,
        method.switchCaseCount,
        method.maxStack,
        method.maxLocals,
        method.parameterCount,
        method.fanIn,
        method.fanOut,
        if (method.couplingFactor.isNaN()) NOT_AVAILABLE else method.couplingFactor,
        method.distinctCalledClasses,
        method.atfd,
        method.atfdResolved,
        method.isStatic,
        method.hasBody,
        method.isGenerated,
        method.enclosingMethod.orEmpty(),
        method.firstLine ?: "",
        cls.declaringClassOf(method)
    )

    private fun MetricMetadata.column(): Pair<String, String> = csvHeader to description
}
