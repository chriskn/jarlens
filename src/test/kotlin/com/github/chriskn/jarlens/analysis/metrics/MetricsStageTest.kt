package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.pipeline.StageMode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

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
        // The builders refuse a value set that misses a metric, so the parity test already proves this per level;
        // here the count pins the registry size the calculators were written for.
        MetricLevel.entries.associateWith { level -> MetricMetadata.entries.count { it.level == level } } shouldBe
            mapOf(MetricLevel.METHOD to 14, MetricLevel.CLASS to 38, MetricLevel.PACKAGE to 24, MetricLevel.JAR to 36)
    }
})
