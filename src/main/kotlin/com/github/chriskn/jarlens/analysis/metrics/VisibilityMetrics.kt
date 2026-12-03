package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PACKAGE_PRIVATE_METHODS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PRIVATE_METHODS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PROTECTED_METHODS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PUBLIC_CLASSES_PERCENT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PUBLIC_METHODS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.NON_PRIVATE_CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.NON_PRIVATE_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PACKAGE_PRIVATE_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PRIVATE_CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PRIVATE_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PROTECTED_CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PROTECTED_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PUBLIC_CLASS_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PUBLIC_METHOD_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricValues

/** VISIBILITY: how many methods and classes are public, protected, package-private or private. */
internal object VisibilityMetrics {
    private const val PERCENT = 100

    fun cls(input: ClassInput, out: MetricValues.Builder) {
        val methods = input.cls.methods
        out[PUBLIC_METHOD_COUNT] = methods.count { it.visibility == Visibility.PUBLIC }
        out[NON_PRIVATE_METHOD_COUNT] = methods.count { it.visibility != Visibility.PRIVATE }
        out[PROTECTED_METHOD_COUNT] = methods.count { it.visibility == Visibility.PROTECTED }
        out[PACKAGE_PRIVATE_METHOD_COUNT] = methods.count { it.visibility == Visibility.PACKAGE_PRIVATE }
        out[PRIVATE_METHOD_COUNT] = methods.count { it.visibility == Visibility.PRIVATE }
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        val classes = input.pkg.classes
        out[PUBLIC_CLASS_COUNT] = classes.count { it.visibility == Visibility.PUBLIC }
        out[NON_PRIVATE_CLASS_COUNT] = classes.count { it.visibility != Visibility.PRIVATE }
        out[PROTECTED_CLASS_COUNT] = classes.count { it.visibility == Visibility.PROTECTED }
        out[PACKAGE_PRIVATE_CLASS_COUNT] = classes.count { it.visibility == Visibility.PACKAGE_PRIVATE }
        out[PRIVATE_CLASS_COUNT] = classes.count { it.visibility == Visibility.PRIVATE }
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val classes = input.packages.flatMap { it.classes }
        val methods = classes.flatMap { it.methods }
        out[JAR_PUBLIC_METHODS] = methods.count { it.visibility == Visibility.PUBLIC }
        out[JAR_PROTECTED_METHODS] = methods.count { it.visibility == Visibility.PROTECTED }
        out[JAR_PACKAGE_PRIVATE_METHODS] = methods.count { it.visibility == Visibility.PACKAGE_PRIVATE }
        out[JAR_PRIVATE_METHODS] = methods.count { it.visibility == Visibility.PRIVATE }
        out[JAR_PUBLIC_CLASSES_PERCENT] = if (classes.isEmpty()) {
            0.0
        } else {
            (classes.count { it.visibility == Visibility.PUBLIC }.toDouble() / classes.size) * PERCENT
        }
    }
}
