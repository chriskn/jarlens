package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig

/** What the class calculators read: the class, the values of its methods (in the order of `cls.methods`), the graph. */
internal class ClassInput(
    val cls: Class,
    val methods: List<MetricValues>,
    val graph: CodeGraph,
    val cycleCount: Int
)

/**
 * What the package calculators read: the package, the values of its classes (in the order of `pkg.classes`) and of all
 * their methods, and the inter-package class dependencies (Ca, Ce) from the package edges of the graph.
 */
@Suppress("LongParameterList") // one value per input the package calculators read
internal class PackageInput(
    val pkg: Package,
    val classes: List<MetricValues>,
    val methods: List<MetricValues>,
    val graph: CodeGraph,
    val afferent: Int,
    val efferent: Int,
    val cycleCount: Int,
    val thresholds: ThresholdConfig
)

/** What the JAR calculators read: every package with its values, and the Structure results of the JAR. */
@Suppress("LongParameterList") // one value per input the JAR calculators read
internal class JarInput(
    val packages: List<Package>,
    val classes: List<MetricValues>,
    val methods: List<MetricValues>,
    val packageValues: List<MetricValues>,
    val packageCycles: List<List<String>>,
    val layers: DsmLayers,
    val clusters: DsmClusters
)
