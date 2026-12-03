package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata.CLASS_CYCLE_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_CYCLES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_LAYER_QUALITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MODULARITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PACKAGES_IN_CYCLES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_PACKAGE_TANGLE_PERCENT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.PKG_CYCLE_COUNT
import com.github.chriskn.jarlens.model.metrics.MetricValues

/** STRUCTURE: how many cycles an element is part of, the tangle of the JAR, and the quality of the DSM orderings. */
internal object StructureMetrics {
    private const val PERCENT = 100

    fun cls(input: ClassInput, out: MetricValues.Builder) {
        out[CLASS_CYCLE_COUNT] = input.cycleCount
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        out[PKG_CYCLE_COUNT] = input.cycleCount
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val packagesInCycles = input.packageCycles.flatten().toSet().size
        out[JAR_CYCLES] = input.packageCycles.size
        out[JAR_PACKAGES_IN_CYCLES] = packagesInCycles
        out[JAR_PACKAGE_TANGLE_PERCENT] =
            if (input.packages.isEmpty()) 0.0 else (packagesInCycles.toDouble() / input.packages.size) * PERCENT
        out[JAR_LAYER_QUALITY] = input.layers.layerQuality
        out[JAR_MODULARITY] = input.clusters.modularity
    }
}
