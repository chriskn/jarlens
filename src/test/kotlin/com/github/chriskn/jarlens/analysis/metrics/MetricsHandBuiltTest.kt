package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmClusterer
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmPartitioner
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aCodeGraph
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/** The calculators on small hand-built packages whose values are worked out by hand, including the empty cases. */
class MetricsHandBuiltTest : FunSpec({

    fun metricsOf(
        packages: List<Package>,
        dependencies: List<PackageDependency> = emptyList(),
        packageCycles: List<List<String>> = emptyList()
    ): Results {
        val input = PipelineInput.Builder()
            .with(GraphStages.PACKAGES, packages)
            .with(GraphStages.CODE_GRAPH, aCodeGraph(packages, dependencies))
            .with(StructureStages.CLASS_CYCLE_COUNTS, emptyMap())
            .with(
                StructureStages.PACKAGE_CYCLE_COUNTS,
                packageCycles.flatMap { it.toSet() }.groupingBy { it }.eachCount()
            )
            .with(StructureStages.PACKAGE_CYCLES, packageCycles)
            .with(StructureStages.DSM_LAYERS, DsmPartitioner().partitionByLayers(packages, dependencies))
            .with(StructureStages.DSM_CLUSTERS, DsmClusterer().clusterByModularity(packages, dependencies))
            .with(MetricsStage.THRESHOLDS, ThresholdLoader.defaults())
            .build()
        return PipelineRunner().run(Pipeline(listOf(MetricsStage.stage()), input))
            .shouldBeInstanceOf<PipelineRun.Completed>().results
    }

    test("a JAR without packages: counts are 0, averages 0.0, the average distance is NaN") {
        val jar = metricsOf(emptyList())[MetricsStage.JAR_VALUES]

        jar[MetricMetadata.JAR_PACKAGES] shouldBe 0.0
        jar[MetricMetadata.JAR_AVG_CA] shouldBe 0.0
        jar[MetricMetadata.JAR_AVG_WMC] shouldBe 0.0
        jar[MetricMetadata.JAR_AVG_INSTABILITY] shouldBe 0.0
        jar[MetricMetadata.JAR_PACKAGE_TANGLE_PERCENT] shouldBe 0.0
        jar[MetricMetadata.JAR_PUBLIC_CLASSES_PERCENT] shouldBe 0.0
        jar[MetricMetadata.JAR_AVG_DISTANCE].isNaN() shouldBe true
    }

    test("an empty package: the data class share is NaN, abstractness and cohesion 0.0, no distance") {
        val pkg = metricsOf(listOf(aPackage("com.a")))[MetricsStage.PACKAGE_VALUES].getValue("com.a")

        pkg[MetricMetadata.CLASS_COUNT] shouldBe 0.0
        pkg[MetricMetadata.DATA_CLASS_SHARE].isNaN() shouldBe true
        pkg[MetricMetadata.ABSTRACTNESS] shouldBe 0.0
        pkg[MetricMetadata.RELATIONAL_COHESION] shouldBe 0.0
        pkg[MetricMetadata.AVG_CBO_PKG] shouldBe 0.0
        pkg[MetricMetadata.INSTABILITY_PKG].isNaN() shouldBe true
        pkg[MetricMetadata.DISTANCE].isNaN() shouldBe true
    }

    test("a class without methods: no complexity, LCOM4 1, no TCC, no accessor ratio") {
        val cls = metricsOf(listOf(aPackage("com.a", listOf(aClass("com.a.A")))))[MetricsStage.CLASS_VALUES]
            .getValue("com.a.A")

        cls[MetricMetadata.WEIGHTED_METHODS_PER_CLASS] shouldBe 0.0
        cls[MetricMetadata.MAX_METHOD_COMPLEXITY] shouldBe 0.0
        cls[MetricMetadata.LCOM4] shouldBe 1.0
        cls[MetricMetadata.TIGHT_CLASS_COHESION].isNaN() shouldBe true
        cls[MetricMetadata.ACCESSOR_RATIO].isNaN() shouldBe true
        cls[MetricMetadata.INSTABILITY_CLASS].isNaN() shouldBe true
    }

    context("two packages, A (two methods) and an interface B in com.a, C in com.b, A depends on C") {
        val a = aClass(
            "com.a.A",
            methods = listOf(
                aMethod("m1", "(II)V", cyclomaticComplexity = 2, instructionCount = 10),
                aMethod("m2", "()V", cyclomaticComplexity = 3, instructionCount = 20, visibility = Visibility.PRIVATE)
            ),
            outgoingDependencies = setOf(aDependency("com.a.A", "com.b.C")),
            kind = ClassKind.CLASS
        )
        val b = aClass("com.a.B", isInterface = true, visibility = Visibility.PACKAGE_PRIVATE)
        val c = aClass("com.b.C", incomingDependencies = setOf(aDependency("com.a.A", "com.b.C")))
        val results = metricsOf(
            listOf(aPackage("com.a", listOf(a, b)), aPackage("com.b", listOf(c))),
            listOf(aPackageDependency("com.a", "com.b"))
        )

        test("the methods: size, complexity and the parameters of the descriptor") {
            val m1 = results[MetricsStage.METHOD_VALUES].getValue("com.a.A")[0]

            m1[MetricMetadata.INSTRUCTION_COUNT] shouldBe 10.0
            m1[MetricMetadata.PARAMETER_COUNT] shouldBe 2.0
            m1[MetricMetadata.CYCLOMATIC_COMPLEXITY] shouldBe 2.0
            m1[MetricMetadata.COUPLING_FACTOR].isNaN() shouldBe true
        }

        test("the class: WMC 5, 30 instructions, average 1 and maximum 2 parameters, Ce 1, instability 1") {
            val cls = results[MetricsStage.CLASS_VALUES].getValue("com.a.A")

            cls[MetricMetadata.WEIGHTED_METHODS_PER_CLASS] shouldBe 5.0
            cls[MetricMetadata.AVG_METHOD_COMPLEXITY] shouldBe 2.5
            cls[MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS] shouldBe 30.0
            cls[MetricMetadata.AVG_METHOD_PARAMETER_COUNT] shouldBe 1.0
            cls[MetricMetadata.MAX_METHOD_PARAMETER_COUNT] shouldBe 2.0
            cls[MetricMetadata.EFFERENT_COUPLING_CLASS] shouldBe 1.0
            cls[MetricMetadata.AFFERENT_COUPLING_CLASS] shouldBe 0.0
            cls[MetricMetadata.INSTABILITY_CLASS] shouldBe 1.0
            cls[MetricMetadata.COUPLING_BETWEEN_OBJECTS] shouldBe 1.0
            cls[MetricMetadata.PUBLIC_METHOD_COUNT] shouldBe 1.0
            cls[MetricMetadata.PRIVATE_METHOD_COUNT] shouldBe 1.0
        }

        test("the package com.a: two classes, one abstract, Ce 1, instability 1, distance 0.5") {
            val pkg = results[MetricsStage.PACKAGE_VALUES].getValue("com.a")

            pkg[MetricMetadata.CLASS_COUNT] shouldBe 2.0
            pkg[MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT] shouldBe 1.0
            pkg[MetricMetadata.ABSTRACTNESS] shouldBe 0.5
            pkg[MetricMetadata.EFFERENT_COUPLING_PKG] shouldBe 1.0
            pkg[MetricMetadata.INSTABILITY_PKG] shouldBe 1.0
            pkg[MetricMetadata.DISTANCE] shouldBe 0.5
            pkg[MetricMetadata.MAX_METHOD_CC_PKG] shouldBe 3.0
        }

        test("the JAR: two packages, 30 instructions, average Ce 0.5, 50 % public classes") {
            val jar = results[MetricsStage.JAR_VALUES]

            jar[MetricMetadata.JAR_PACKAGES] shouldBe 2.0
            jar[MetricMetadata.JAR_CLASSES] shouldBe 3.0
            jar[MetricMetadata.JAR_INTERFACES] shouldBe 1.0
            jar[MetricMetadata.JAR_TOTAL_INSTRUCTIONS] shouldBe 30.0
            jar[MetricMetadata.JAR_AVG_CE] shouldBe 0.5
            jar[MetricMetadata.JAR_MAX_CE] shouldBe 1.0
            jar[MetricMetadata.JAR_MIN_INSTABILITY] shouldBe 0.0
            jar[MetricMetadata.JAR_MAX_INSTABILITY] shouldBe 1.0
            jar[MetricMetadata.JAR_PUBLIC_CLASSES_PERCENT] shouldBe (2.0 / 3.0) * 100
            jar[MetricMetadata.JAR_CYCLES] shouldBe 0.0
        }
    }

    test("cycles: a package in two cycles counts twice, the tangle is the share of packages in cycles") {
        val packages = listOf(aPackage("com.a"), aPackage("com.b"), aPackage("com.c"), aPackage("com.d"))
        val results = metricsOf(
            packages,
            packageCycles = listOf(listOf("com.a", "com.b", "com.a"), listOf("com.a", "com.c", "com.a"))
        )

        results[MetricsStage.PACKAGE_VALUES].getValue("com.a")[MetricMetadata.PKG_CYCLE_COUNT] shouldBe 2.0
        results[MetricsStage.PACKAGE_VALUES].getValue("com.d")[MetricMetadata.PKG_CYCLE_COUNT] shouldBe 0.0
        results[MetricsStage.JAR_VALUES][MetricMetadata.JAR_CYCLES] shouldBe 2.0
        results[MetricsStage.JAR_VALUES][MetricMetadata.JAR_PACKAGES_IN_CYCLES] shouldBe 3.0
        results[MetricsStage.JAR_VALUES][MetricMetadata.JAR_PACKAGE_TANGLE_PERCENT] shouldBe 75.0
    }
})
