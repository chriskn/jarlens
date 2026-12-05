package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.run.AnalysisPipeline
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/** The Metrics stage after the stages that feed it, on the Java fixture JAR. */
class MetricsStageIntegrationTest : FunSpec({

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
})
