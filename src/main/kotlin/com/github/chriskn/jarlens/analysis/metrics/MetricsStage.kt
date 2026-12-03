package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.AnalysisStep
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Stage

/**
 * The Metrics stage: the values of every metric of the registry, one step per level, from the methods up to the JAR.
 * Each step runs the calculators of the categories that have metrics on its level (`analysis.metrics`), and a class
 * step reads the values of its methods, a package step those of its classes, the JAR step those of all of them.
 * The categories run one after another inside a step: the PO dropped the parallel runner (2026-11-15), so no step
 * per category is needed.
 */
object MetricsStage {
    /** The values of the methods of each class, by class name, in the order of `Class.methods`. */
    val METHOD_VALUES = ResultKey<Map<String, List<MetricValues>>>("methodValues")

    /** The values of every class, by class name. */
    val CLASS_VALUES = ResultKey<Map<String, MetricValues>>("classValues")

    /** The values of every package, by package name. */
    val PACKAGE_VALUES = ResultKey<Map<String, MetricValues>>("packageValues")

    /** The thresholds the analysis is judged with; an input of the pipeline. */
    val THRESHOLDS = ResultKey<ThresholdConfig>("thresholds")

    /** The values of the JAR. */
    val JAR_VALUES = ResultKey<MetricValues>("jarValues")

    /** The Metrics stage; it reads the packages, the code graph and the Structure results of the stages. */
    @Suppress("LongMethod") // one step per level, each with its inputs
    fun stage(): Stage = Stage(
        "Metrics",
        listOf(
            AnalysisStep("MethodValues", METHOD_VALUES, setOf(GraphStages.PACKAGES)) {
                methodValues(it[GraphStages.PACKAGES])
            },
            AnalysisStep(
                "ClassValues",
                CLASS_VALUES,
                setOf(
                    GraphStages.PACKAGES,
                    METHOD_VALUES,
                    GraphStages.CODE_GRAPH,
                    StructureStages.CLASS_CYCLE_COUNTS
                )
            ) {
                classValues(
                    it[GraphStages.PACKAGES],
                    it[GraphStages.CODE_GRAPH],
                    it[METHOD_VALUES],
                    it[StructureStages.CLASS_CYCLE_COUNTS]
                )
            },
            AnalysisStep(
                "PackageValues",
                PACKAGE_VALUES,
                setOf(
                    GraphStages.PACKAGES,
                    CLASS_VALUES,
                    METHOD_VALUES,
                    GraphStages.CODE_GRAPH,
                    StructureStages.PACKAGE_CYCLE_COUNTS,
                    THRESHOLDS
                )
            ) {
                packageValues(
                    it[GraphStages.PACKAGES],
                    it[GraphStages.CODE_GRAPH],
                    it[CLASS_VALUES],
                    it[METHOD_VALUES],
                    it[StructureStages.PACKAGE_CYCLE_COUNTS],
                    it[THRESHOLDS]
                )
            },
            AnalysisStep(
                "JarValues",
                JAR_VALUES,
                setOf(
                    GraphStages.PACKAGES,
                    CLASS_VALUES,
                    METHOD_VALUES,
                    PACKAGE_VALUES,
                    StructureStages.PACKAGE_CYCLES,
                    StructureStages.DSM_LAYERS,
                    StructureStages.DSM_CLUSTERS
                )
            ) {
                jarValues(
                    it[GraphStages.PACKAGES],
                    it[CLASS_VALUES],
                    it[METHOD_VALUES],
                    it[PACKAGE_VALUES],
                    it[StructureStages.PACKAGE_CYCLES],
                    it[StructureStages.DSM_LAYERS],
                    it[StructureStages.DSM_CLUSTERS]
                )
            }
        )
    )

    internal fun methodValues(packages: List<Package>): Map<String, List<MetricValues>> =
        packages.flatMap { it.classes }.associate { cls ->
            cls.name to cls.methods.map { method ->
                MetricValues.Builder(MetricLevel.METHOD).apply {
                    SizeMetrics.method(method, this)
                    ComplexityMetrics.method(method, this)
                    CouplingMetrics.method(method, this)
                }.build()
            }
        }

    internal fun classValues(
        packages: List<Package>,
        graph: CodeGraph,
        methods: Map<String, List<MetricValues>>,
        cycleCounts: Map<String, Int>
    ): Map<String, MetricValues> {
        return packages.flatMap { it.classes }.associate { cls ->
            val input = ClassInput(cls, methods.getValue(cls.name), graph, cycleCounts.getOrDefault(cls.name, 0))
            cls.name to MetricValues.Builder(MetricLevel.CLASS).apply {
                SizeMetrics.cls(input, this)
                ComplexityMetrics.cls(input, this)
                CouplingMetrics.cls(input, this)
                CohesionMetrics.cls(input, this)
                InheritanceMetrics.cls(input, this)
                RoleMetrics.cls(input, this)
                StructureMetrics.cls(input, this)
                VisibilityMetrics.cls(input, this)
            }.build()
        }
    }

    @Suppress("LongParameterList") // every input the package calculators read, plus the thresholds
    internal fun packageValues(
        packages: List<Package>,
        graph: CodeGraph,
        classes: Map<String, MetricValues>,
        methods: Map<String, List<MetricValues>>,
        cycleCounts: Map<String, Int>,
        thresholds: ThresholdConfig = ThresholdLoader.defaults()
    ): Map<String, MetricValues> {
        val afferent = HashMap<String, Int>()
        val efferent = HashMap<String, Int>()
        graph.packageDependencies().forEach {
            afferent.merge(it.to, it.classCount, Int::plus)
            efferent.merge(it.from, it.classCount, Int::plus)
        }
        return packages.associate { pkg ->
            val input = PackageInput(
                pkg,
                pkg.classes.map { classes.getValue(it.name) },
                pkg.classes.flatMap { methods.getValue(it.name) },
                graph,
                afferent.getOrDefault(pkg.name, 0),
                efferent.getOrDefault(pkg.name, 0),
                cycleCounts.getOrDefault(pkg.name, 0),
                thresholds
            )
            pkg.name to MetricValues.Builder(MetricLevel.PACKAGE).apply {
                SizeMetrics.pkg(input, this)
                ComplexityMetrics.pkg(input, this)
                CouplingMetrics.pkg(input, this)
                CohesionMetrics.pkg(input, this)
                RoleMetrics.pkg(input, this)
                DesignMetrics.pkg(input, this)
                StructureMetrics.pkg(input, this)
                VisibilityMetrics.pkg(input, this)
            }.build()
        }
    }

    @Suppress("LongParameterList") // every input the JAR calculators read
    internal fun jarValues(
        packages: List<Package>,
        classes: Map<String, MetricValues>,
        methods: Map<String, List<MetricValues>>,
        packageValues: Map<String, MetricValues>,
        packageCycles: List<List<String>>,
        layers: DsmLayers,
        clusters: DsmClusters
    ): MetricValues {
        val classList = packages.flatMap { it.classes }
        val input = JarInput(
            packages,
            classList.map { classes.getValue(it.name) },
            classList.flatMap { methods.getValue(it.name) },
            packageValues.values.toList(),
            packageCycles,
            layers,
            clusters
        )
        return MetricValues.Builder(MetricLevel.JAR).apply {
            SizeMetrics.jar(input, this)
            ComplexityMetrics.jar(input, this)
            CouplingMetrics.jar(input, this)
            CohesionMetrics.jar(input, this)
            DesignMetrics.jar(input, this)
            StructureMetrics.jar(input, this)
            VisibilityMetrics.jar(input, this)
        }.build()
    }
}
