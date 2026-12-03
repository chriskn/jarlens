package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ACCESSOR_RATIO
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.CONSTRUCTOR_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DATA_CLASS_SHARE
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DELEGATE_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DELEGATION_RATIO
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.FACTORY_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.GETTER_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.SETTER_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig

/** ROLE: what the methods of a class do (constructor, getter, setter, factory, delegate) and the data class share. */
internal object RoleMetrics {
    fun cls(input: ClassInput, out: MetricValues.Builder) {
        val cls = input.cls
        val getters = count(cls, MethodKind.GETTER)
        val setters = count(cls, MethodKind.SETTER)
        val delegates = count(cls, MethodKind.DELEGATE)
        val behavioural = behaviouralMethodCount(cls)
        out[CONSTRUCTOR_COUNT] = cls.methods.count { it.kind == MethodKind.CONSTRUCTOR }
        out[GETTER_COUNT] = getters
        out[SETTER_COUNT] = setters
        out[FACTORY_COUNT] = count(cls, MethodKind.FACTORY)
        out[DELEGATE_COUNT] = delegates
        out[ACCESSOR_RATIO] = ratio(getters + setters, behavioural)
        out[DELEGATION_RATIO] = ratio(delegates, behavioural)
    }

    /** Share of the classes that hold data: Kotlin data classes, records and classes with many accessors. */
    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        out[DATA_CLASS_SHARE] = if (input.pkg.classes.isEmpty()) {
            Double.NaN
        } else {
            input.pkg.classes.indices.count { holdsData(input.pkg.classes[it], input.classes[it], input.thresholds) }
                .toDouble() / input.pkg.classes.size
        }
    }

    private fun holdsData(cls: Class, values: MetricValues, thresholds: ThresholdConfig): Boolean {
        val accessorRatio = values[ACCESSOR_RATIO]
        return cls.kind == ClassKind.DATA_CLASS || cls.kind == ClassKind.RECORD ||
            thresholds.isDataHolder(accessorRatio)
    }

    private fun count(cls: Class, kind: MethodKind): Int =
        cls.methods.count { it.kind == kind && !it.isKotlinDataClassGenerated }

    /** Methods with a body, excluding constructors, static initializers, lambdas and generated methods. */
    private fun behaviouralMethodCount(cls: Class): Int = cls.methods.count {
        it.instructionCount > 0 && it.name != "<init>" && it.name != "<clinit>" &&
            !it.isLambda && !it.isKotlinDataClassGenerated && !it.isGenerated
    }

    private fun ratio(count: Int, behavioural: Int): Double =
        if (behavioural == 0) Double.NaN else count.toDouble() / behavioural
}
