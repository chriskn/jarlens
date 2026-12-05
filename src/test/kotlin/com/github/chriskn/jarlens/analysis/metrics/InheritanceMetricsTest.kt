package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class InheritanceMetricsTest : FunSpec({

    test("depth of inheritance and number of children are the values of the class") {
        val cls = aClass("com.a.Leaf", depthOfInheritance = 3, numberOfChildren = 2)
        val results = metricsOf(listOf(aPackage("com.a", listOf(cls))))

        val values = results[MetricsStage.CLASS_VALUES].getValue("com.a.Leaf")
        values[MetricMetadata.DEPTH_OF_INHERITANCE] shouldBe 3.0
        values[MetricMetadata.NUMBER_OF_CHILDREN] shouldBe 2.0
    }
})
