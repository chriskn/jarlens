package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ABSTRACTNESS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DISTANCE
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_DISTANCE
import com.github.chriskn.jarlens.model.metrics.MetricValues
import kotlin.math.abs

/** DESIGN: abstractness and the distance from the main sequence of a package. */
internal object DesignMetrics {
    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        val classes = input.pkg.classes
        // A = (abstract classes + interfaces) / classes; 0.0 for an empty package (kept quirk)
        val abstractness = if (classes.isEmpty()) {
            0.0
        } else {
            classes.count { it.isAbstract || it.isInterface }.toDouble() / classes.size
        }
        val instability = CouplingMetrics.instability(input.efferent, input.afferent)
        out[ABSTRACTNESS] = abstractness
        // D = |A + I - 1|, NaN for a package without coupling
        out[DISTANCE] = if (instability.isNaN()) Double.NaN else abs(abstractness + instability - 1.0)
    }

    /** The average distance of the packages that have one; NaN if none has. */
    fun jar(input: JarInput, out: MetricValues.Builder) {
        val distances = input.packageValues.map { it[DISTANCE] }.filter { !it.isNaN() }
        out[JAR_AVG_DISTANCE] = if (distances.isEmpty()) Double.NaN else distances.average()
    }
}
