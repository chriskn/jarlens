package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DesignMetricsTest : FunSpec({

    test("abstractness is the share of abstract classes and interfaces; the distance is |A + I - 1|") {
        val a = aPackage(
            "com.a",
            listOf(
                aClass("com.a.Api", isInterface = true),
                aClass("com.a.Base", isAbstract = true),
                aClass("com.a.Impl"),
                aClass("com.a.Other")
            )
        )
        val b = aPackage("com.b", listOf(aClass("com.b.User")))
        val results = metricsOf(listOf(a, b), listOf(aPackageDependency("com.a", "com.b")))

        val values = results[MetricsStage.PACKAGE_VALUES]
        values.getValue("com.a")[MetricMetadata.ABSTRACTNESS] shouldBe 0.5
        values.getValue("com.a")[MetricMetadata.INSTABILITY_PKG] shouldBe 1.0
        values.getValue("com.a")[MetricMetadata.DISTANCE] shouldBe 0.5
        values.getValue("com.b")[MetricMetadata.ABSTRACTNESS] shouldBe 0.0
        values.getValue("com.b")[MetricMetadata.INSTABILITY_PKG] shouldBe 0.0
        values.getValue("com.b")[MetricMetadata.DISTANCE] shouldBe 1.0
        results[MetricsStage.JAR_VALUES][MetricMetadata.JAR_AVG_DISTANCE] shouldBe 0.75
    }

    test("a package without coupling has no distance, and a JAR of such packages has no average distance") {
        val results = metricsOf(listOf(aPackage("com.a", listOf(aClass("com.a.A")))))

        results[MetricsStage.PACKAGE_VALUES].getValue("com.a")[MetricMetadata.DISTANCE].isNaN() shouldBe true
        results[MetricsStage.JAR_VALUES][MetricMetadata.JAR_AVG_DISTANCE].isNaN() shouldBe true
    }
})
