package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.aPackage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class StructureMetricsTest : FunSpec({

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
