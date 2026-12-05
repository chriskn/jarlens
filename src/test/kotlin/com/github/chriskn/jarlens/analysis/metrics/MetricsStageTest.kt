package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.run.AnalysisPipeline
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.StageMode
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageDependency
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * The Metrics stage: its steps, and the calculators on small hand-built packages whose values are worked out by
 * hand, including the empty cases.
 */
class MetricsStageTest : FunSpec({

    test("the Metrics stage has one step per level, from the methods up to the JAR, one after another") {
        val stage = MetricsStage.stage()

        stage.name shouldBe "Metrics"
        stage.mode shouldBe StageMode.SEQUENTIAL
        stage.steps.map { it.name } shouldBe listOf("MethodValues", "ClassValues", "PackageValues", "JarValues")
    }

    test("a step needs the values of the level below it") {
        val steps = MetricsStage.stage().steps.associateBy { it.name }

        steps.getValue("ClassValues").needs.contains(MetricsStage.METHOD_VALUES) shouldBe true
        steps.getValue("PackageValues").needs.contains(MetricsStage.CLASS_VALUES) shouldBe true
        steps.getValue("JarValues").needs.contains(MetricsStage.PACKAGE_VALUES) shouldBe true
    }

    test("every metric of the registry has a calculator: a built value holds all of them") {
        // The builders refuse a value set that misses a metric, so no value set can miss one;
        // here the count pins the registry size the calculators were written for.
        MetricLevel.entries.associateWith { level -> MetricMetadata.entries.count { it.level == level } } shouldBe
            mapOf(MetricLevel.METHOD to 14, MetricLevel.CLASS to 38, MetricLevel.PACKAGE to 24, MetricLevel.JAR to 36)
    }

    test("every value set of the fixture JAR has a value for every metric of its level") {
        val jar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
        val results = PipelineRunner().run(AnalysisPipeline().pipeline(jar.path))
            .shouldBeInstanceOf<PipelineRun.Completed>().results

        val levels = mapOf(
            MetricLevel.METHOD to results[MetricsStage.METHOD_VALUES].values.flatten(),
            MetricLevel.CLASS to results[MetricsStage.CLASS_VALUES].values.toList(),
            MetricLevel.PACKAGE to results[MetricsStage.PACKAGE_VALUES].values.toList(),
            MetricLevel.JAR to listOf(results[MetricsStage.JAR_VALUES])
        )
        levels.forEach { (level, values) ->
            values.shouldNotBeEmpty()
            values.forEach { it.level shouldBe level }
        }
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
})
