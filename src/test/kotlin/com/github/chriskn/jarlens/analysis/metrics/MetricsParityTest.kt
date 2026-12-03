@file:Suppress("WildcardImport", "NoWildcardImports") // the metric constants are the vocabulary of this test

package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.graph.GraphStages
import com.github.chriskn.jarlens.analysis.run.AnalysisPipeline
import com.github.chriskn.jarlens.analysis.structure.StructureStages
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.*
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.testdata.metricsOfLevel
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.math.abs

/**
 * The calculators of 18-04 step 3 give the values the getters, `PackageLevelMetrics` and `JarSummaryCalculator` gave,
 * on real JARs: the Java and Kotlin fixtures and an older jarlens JAR. The method getters went in 4a and the package
 * values are checked against the old formulas written out here; the class getters went in 4b, so the class values
 * are covered by the hand-checked class tests. The JAR values were identical to `JarSummaryCalculator` until 4c
 * replaced it by a mapping of them; now the JAR counts are checked against the elements.
 */
class MetricsParityTest : FunSpec({

    val jars = mapOf(
        "fixtures" to FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES).path,
        "jarlens.jar" to JarFixture.JAR_PATH
    )

    fun same(expected: Number, actual: Double) =
        if (expected.toDouble().isNaN()) actual.isNaN() else expected.toDouble() == actual

    /** The metrics whose value differs from [expected] (metric to expected value to actual value). */
    fun differences(values: MetricValues, expected: Map<MetricMetadata, Number>): List<String> =
        expected.filter { (metric, value) -> !same(value, values[metric]) }
            .map { (metric, value) -> "${metric.id}: expected $value, was ${values[metric]}" }

    fun methodExpected(m: Method): Map<MetricMetadata, Number> = mapOf(
        INSTRUCTION_COUNT to m.instructionCount, PARAMETER_COUNT to m.parameterCount,
        CYCLOMATIC_COMPLEXITY to m.cyclomaticComplexity, LOOP_COUNT to m.loopCount,
        MAX_LOOP_NESTING_DEPTH to m.maxLoopNestingDepth, MAX_STACK to m.maxStack, MAX_LOCALS to m.maxLocals,
        SWITCH_CASE_COUNT to m.switchCaseCount,
        DISTINCT_CALLED_CLASSES to
            m.outgoingCalls.filter { it.toClass != it.fromClass }.mapTo(mutableSetOf()) { it.toClass }.size,
        ATFD_METHOD to m.foreignDataAccesses.size,
        ATFD_RESOLVED_METHOD to (m.foreignDataAccesses + m.resolvedAccessorData).size,
        FAN_IN to m.incomingCalls.size, FAN_OUT to m.outgoingCalls.size,
        COUPLING_FACTOR to
            (
                if (m.incomingCalls.size + m.outgoingCalls.size == 0) {
                    Double.NaN
                } else {
                    m.outgoingCalls.size.toDouble() / (m.incomingCalls.size + m.outgoingCalls.size)
                }
                )
    )

    fun packageExpected(
        p: Package,
        results: Results
    ): Map<MetricMetadata, Number> {
        val classes = results[MetricsStage.CLASS_VALUES]
        val cycles = results[StructureStages.PACKAGE_CYCLE_COUNTS]
        val graph = results[GraphStages.CODE_GRAPH]
        val dependencies = graph.packageDependencies()
        val ca = dependencies.filter { it.to == p.name }.sumOf { it.classCount }
        val ce = dependencies.filter { it.from == p.name }.sumOf { it.classCount }
        val names = p.classes.map { it.name }.toSet()
        val internal = p.classes.sumOf { cls -> graph.dependenciesOf(cls.name).keys.count { it in names } }
        val abstractCount = p.classes.count { it.isAbstract || it.isInterface }
        val instability = if (ca + ce == 0) Double.NaN else ce.toDouble() / (ca + ce)
        val abstractness = if (p.classes.isEmpty()) 0.0 else abstractCount.toDouble() / p.classes.size
        val wmcs = p.classes.map { classes.getValue(it.name).int(WEIGHTED_METHODS_PER_CLASS) }
        val lcom4s = p.classes.map { classes.getValue(it.name).int(LCOM4) }
        val instructions = p.classes.map { classes.getValue(it.name).int(TOTAL_INSTRUCTION_COUNT_CLASS) }
        val cbos = p.classes.map { classes.getValue(it.name).int(COUPLING_BETWEEN_OBJECTS) }
        return mapOf(
            CLASS_COUNT to p.classes.size,
            PUBLIC_CLASS_COUNT to p.classes.count { it.visibility == Visibility.PUBLIC },
            NON_PRIVATE_CLASS_COUNT to p.classes.count { it.visibility != Visibility.PRIVATE },
            PROTECTED_CLASS_COUNT to p.classes.count { it.visibility == Visibility.PROTECTED },
            PACKAGE_PRIVATE_CLASS_COUNT to p.classes.count { it.visibility == Visibility.PACKAGE_PRIVATE },
            PRIVATE_CLASS_COUNT to p.classes.count { it.visibility == Visibility.PRIVATE },
            TOTAL_INSTRUCTION_COUNT_PKG to instructions.sum(),
            AVG_INSTRUCTION_COUNT_PKG to (if (instructions.isEmpty()) 0.0 else instructions.average()),
            MAX_INSTRUCTION_COUNT_PKG to (instructions.maxOrNull() ?: 0),
            AVG_CLASS_WMC to (if (wmcs.isEmpty()) 0.0 else wmcs.average()), MAX_CLASS_WMC to (wmcs.maxOrNull() ?: 0),
            AVG_LCOM4 to (if (lcom4s.isEmpty()) 0.0 else lcom4s.average()),
            MAX_METHOD_CC_PKG to (p.classes.flatMap { it.methods }.maxOfOrNull { it.cyclomaticComplexity } ?: 0),
            INTERNAL_DEPENDENCIES to internal,
            RELATIONAL_COHESION to (if (p.classes.isEmpty()) 0.0 else (internal + 1).toDouble() / p.classes.size),
            AFFERENT_COUPLING_PKG to ca, EFFERENT_COUPLING_PKG to ce, TOTAL_COUPLING_PKG to ca + ce,
            INSTABILITY_PKG to instability, ABSTRACTNESS to abstractness,
            DISTANCE to (if (instability.isNaN()) Double.NaN else abs(abstractness + instability - 1.0)),
            PKG_CYCLE_COUNT to cycles.getOrDefault(p.name, 0),
            AVG_CBO_PKG to (if (cbos.isEmpty()) 0.0 else cbos.average())
        )
    }

    jars.forEach { (name, path) ->
        context("on $name") {
            val results: Results = PipelineRunner().run(AnalysisPipeline().pipeline(path))
                .shouldBeInstanceOf<PipelineRun.Completed>().results
            val packages = results[GraphStages.PACKAGES]

            test("every method has the values of its getters") {
                packages.flatMap { it.classes }.flatMap { cls ->
                    cls.methods.mapIndexed { index, method ->
                        differences(
                            results[MetricsStage.METHOD_VALUES].getValue(cls.name)[index],
                            methodExpected(method)
                        )
                            .map { "${cls.name}#${method.signature} $it" }
                    }.flatten()
                }.shouldBeEmpty()
            }

            test("every package has the values the package getters and PackageLevelMetrics had") {
                packages.flatMap { pkg ->
                    differences(results[MetricsStage.PACKAGE_VALUES].getValue(pkg.name), packageExpected(pkg, results))
                        .map { "${pkg.name} $it" }
                }.shouldBeEmpty()
            }

            test("the JAR has the counts of its classes and methods, and the DSM results") {
                val classes = packages.flatMap { it.classes }
                val methods = classes.flatMap { it.methods }
                val values = results[MetricsStage.JAR_VALUES]
                differences(
                    values,
                    mapOf(
                        JAR_PACKAGES to packages.size, JAR_CLASSES to classes.size,
                        JAR_ABSTRACT_CLASSES to classes.count { it.isAbstract }, JAR_METHODS to methods.size,
                        JAR_INTERFACES to classes.count { it.isInterface }, JAR_ENUMS to classes.count { it.isEnum },
                        JAR_PUBLIC_METHODS to methods.count { it.visibility == Visibility.PUBLIC },
                        JAR_TOTAL_INSTRUCTIONS to methods.sumOf { it.instructionCount.toLong() },
                        JAR_CYCLES to results[StructureStages.PACKAGE_CYCLES].size,
                        JAR_MAX_METHOD_CC to (methods.maxOfOrNull { it.cyclomaticComplexity } ?: 0),
                        JAR_LAYER_QUALITY to results[StructureStages.DSM_LAYERS].layerQuality,
                        JAR_MODULARITY to results[StructureStages.DSM_CLUSTERS].modularity
                    )
                ).shouldBeEmpty()
            }

            test("every metric of every level has a value") {
                MetricLevel.entries.forEach { level ->
                    metricsOfLevel(level).size shouldBe MetricMetadata.entries.count { it.level == level }
                }
                results[MetricsStage.JAR_VALUES].level shouldBe MetricLevel.JAR
            }
        }
    }
})
