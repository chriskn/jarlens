package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor

/**
 * One row per class for the tabular exports (classes.csv and the Excel "Classes" sheet).
 * Defines columns and values once, so both formats stay identical.
 */
internal object ClassRows {
    val COLUMNS: List<Pair<String, String>> = listOf(
        "Class" to "Fully qualified class name",
        "Package" to "Package of the class",
        MetricMetadata.INSTABILITY_CLASS.column(),
        MetricMetadata.AFFERENT_COUPLING_CLASS.column(),
        MetricMetadata.EFFERENT_COUPLING_CLASS.column(),
        MetricMetadata.METHOD_COUNT.column(),
        MetricMetadata.PUBLIC_METHOD_COUNT.column(),
        MetricMetadata.PROTECTED_METHOD_COUNT.column(),
        MetricMetadata.PACKAGE_PRIVATE_METHOD_COUNT.column(),
        MetricMetadata.PRIVATE_METHOD_COUNT.column(),
        MetricMetadata.WEIGHTED_METHODS_PER_CLASS.column(),
        MetricMetadata.AVG_METHOD_COMPLEXITY.column(),
        MetricMetadata.MAX_METHOD_COMPLEXITY.column(),
        MetricMetadata.LCOM4.column(),
        MetricMetadata.AVG_METHOD_PARAMETER_COUNT.column(),
        MetricMetadata.MAX_METHOD_PARAMETER_COUNT.column(),
        MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS.column(),
        MetricMetadata.MAX_STACK_CLASS.column(),
        MetricMetadata.MAX_LOCALS_CLASS.column(),
        MetricMetadata.RESPONSE_FOR_CLASS.column(),
        MetricMetadata.COUPLING_BETWEEN_OBJECTS.column(),
        MetricMetadata.TIGHT_CLASS_COHESION.column(),
        MetricMetadata.INTERNAL_COUPLING.column(),
        ValueDescriptor.CLASS_VISIBILITY.column(),
        ValueDescriptor.CLASS_TYPE.column(),
        MetricMetadata.DEPTH_OF_INHERITANCE.column(),
        MetricMetadata.NUMBER_OF_CHILDREN.column(),
        MetricMetadata.CONSTRUCTOR_COUNT.column(),
        MetricMetadata.GETTER_COUNT.column(),
        MetricMetadata.SETTER_COUNT.column(),
        MetricMetadata.FACTORY_COUNT.column(),
        MetricMetadata.DELEGATE_COUNT.column(),
        MetricMetadata.ACCESSOR_RATIO.column(),
        MetricMetadata.DELEGATION_RATIO.column(),
        MetricMetadata.ATFD_CLASS.column(),
        MetricMetadata.ATFD_CLASSES.column(),
        MetricMetadata.CLASS_CYCLE_COUNT.csvHeader to
            "Number of class-level dependency cycles this class participates in " +
            "(listed in class-cycles.txt). Zero is ideal.",
        ValueDescriptor.FRAMEWORK_INSTANTIATED.column(),
        ValueDescriptor.CLASS_KIND.column(),
        MetricMetadata.GENERATED_METHOD_COUNT.column(),
        MetricMetadata.ATFD_RESOLVED_CLASS.column(),
        MetricMetadata.ATFD_CLASSES_RESOLVED.column(),
        VIOLATIONS_COLUMN,
        HOTSPOT_COUNT_COLUMN,
        HOTSPOT_LISTS_COLUMN,
        COMPONENT_COLUMN,
        ValueDescriptor.SOURCE_FILE.column()
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /**
     * All classes of the result in package/class order; values in [COLUMNS] order: Int, String, or Double for the
     * ratios (NaN when undefined).
     */
    fun rows(result: Success): List<List<Any>> {
        val cycleCounts = result.classCycleCounts
        val violations = result.violations.placeCounts
        val hotspots = HotspotMembership.of(result)
        return result.packages.flatMap { pkg ->
            pkg.classes.map { cls ->
                listOf(
                    cls.name,
                    pkg.name,
                    result.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS],
                    result.valuesOf(cls).int(MetricMetadata.AFFERENT_COUPLING_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.EFFERENT_COUPLING_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.METHOD_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.PUBLIC_METHOD_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.PROTECTED_METHOD_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.PACKAGE_PRIVATE_METHOD_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.PRIVATE_METHOD_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
                    result.valuesOf(cls)[MetricMetadata.AVG_METHOD_COMPLEXITY],
                    result.valuesOf(cls).int(MetricMetadata.MAX_METHOD_COMPLEXITY),
                    result.valuesOf(cls).int(MetricMetadata.LCOM4),
                    result.valuesOf(cls)[MetricMetadata.AVG_METHOD_PARAMETER_COUNT],
                    result.valuesOf(cls).int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.MAX_STACK_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.MAX_LOCALS_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.RESPONSE_FOR_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                    result.valuesOf(cls)[MetricMetadata.TIGHT_CLASS_COHESION],
                    result.valuesOf(cls).int(MetricMetadata.INTERNAL_COUPLING),
                    cls.visibility.name,
                    cls.coarseType.label,
                    cls.depthOfInheritance,
                    cls.numberOfChildren,
                    result.valuesOf(cls).int(MetricMetadata.CONSTRUCTOR_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.GETTER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.SETTER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.FACTORY_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.DELEGATE_COUNT),
                    result.valuesOf(cls)[MetricMetadata.ACCESSOR_RATIO],
                    result.valuesOf(cls)[MetricMetadata.DELEGATION_RATIO],
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASSES),
                    cycleCounts.getOrDefault(cls.name, 0),
                    cls.frameworkInstantiated.joinToString(";"),
                    cls.kind.label,
                    cls.generatedMethodCount,
                    result.valuesOf(cls).int(MetricMetadata.ATFD_RESOLVED_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASSES_RESOLVED),
                    violations.ofClass(cls.name),
                    hotspots.ofClass(cls.name).size,
                    hotspots.ofClass(cls.name).joinToString(";"),
                    result.cycleComponents.classComponent(cls.name),
                    cls.sourceFile
                )
            }
        }
    }
}

private fun MetricMetadata.column(): Pair<String, String> = csvHeader to description

private fun ValueDescriptor.column(): Pair<String, String> = csvHeader to description
