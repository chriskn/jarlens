package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.findings.PlaceViolationCounts
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor

/**
 * One row per method for the tabular exports (methods.csv and the Excel "Methods" sheet).
 * Defines columns and values once, so both formats stay identical.
 */
internal object MethodRows {
    /** Column header to description, in output order. Descriptions feed metrics-legend.csv and Excel comments. */
    val COLUMNS: List<Pair<String, String>> = listOf(
        "Package" to "Package of the declaring class",
        "Class" to "Fully qualified name of the class. Anonymous classes, and nested classes when they " +
            "are merged, are merged into it (see Declaring Class)",
        "Method" to "Method name (lambda bodies keep their compiler-generated name)",
        "Descriptor" to "JVM descriptor: parameter and return types, e.g. (II)I. Distinguishes overloads",
        ValueDescriptor.METHOD_VISIBILITY.column(),
        ValueDescriptor.IS_LAMBDA.column(),
        ValueDescriptor.METHOD_KIND.column(),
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
        ValueDescriptor.IS_STATIC.column(),
        ValueDescriptor.HAS_BODY.column(),
        ValueDescriptor.IS_GENERATED.column(),
        ValueDescriptor.ENCLOSING_METHOD.column(),
        ValueDescriptor.FIRST_LINE.column(),
        ValueDescriptor.DECLARING_CLASS.column(),
        VIOLATIONS_COLUMN
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** All methods of the result with their package and class, in package/class/method order. */
    fun rows(result: Success): List<List<Any>> =
        result.violations.placeCounts.let { violations ->
            result.packages.flatMap { pkg ->
                pkg.classes.flatMap { cls ->
                    cls.methods.zip(result.methodValues.getValue(cls.name)) { method, values ->
                        row(pkg, cls, method, values, violations)
                    }
                }
            }
        }

    /**
     * Values in [COLUMNS] order: Int, Boolean, String, or Double (coupling; NaN when undefined).
     * Enclosing method and first line are empty strings when unknown.
     */
    private fun row(
        pkg: Package,
        cls: Class,
        method: Method,
        values: MetricValues,
        violations: PlaceViolationCounts
    ): List<Any> = listOf(
        pkg.name,
        cls.name,
        method.name,
        method.descriptor,
        method.visibility.name,
        method.isLambda,
        method.kind.name,
        values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
        values.int(MetricMetadata.INSTRUCTION_COUNT),
        values.int(MetricMetadata.LOOP_COUNT),
        values.int(MetricMetadata.MAX_LOOP_NESTING_DEPTH),
        values.int(MetricMetadata.SWITCH_CASE_COUNT),
        values.int(MetricMetadata.MAX_STACK),
        values.int(MetricMetadata.MAX_LOCALS),
        values.int(MetricMetadata.PARAMETER_COUNT),
        values.int(MetricMetadata.FAN_IN),
        values.int(MetricMetadata.FAN_OUT),
        values[MetricMetadata.COUPLING_FACTOR],
        values.int(MetricMetadata.DISTINCT_CALLED_CLASSES),
        values.int(MetricMetadata.ATFD_METHOD),
        values.int(MetricMetadata.ATFD_RESOLVED_METHOD),
        method.isStatic,
        method.hasBody,
        method.isGenerated,
        method.enclosingMethod.orEmpty(),
        method.firstLine ?: "",
        cls.declaringClassOf(method),
        violations.ofMethod(cls.name, method.name, method.descriptor, cls.declaringClassOf(method))
    )

    private fun MetricMetadata.column(): Pair<String, String> = columnName to description

    private fun ValueDescriptor.column(): Pair<String, String> = columnName to description
}
