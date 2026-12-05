package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageDependency
import com.github.chriskn.jarlens.testdata.packageMetrics
import com.github.chriskn.jarlens.testdata.structureOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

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

    context("package design values of an assembled analysis") {
        test("abstractness is abstract and interface count over total class count") {
            val abstractClass = aClass("com.a.AbstractFoo", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val iface = aClass("com.a.IFoo", emptyList(), emptySet(), emptySet(), isInterface = true)
            val concrete = aClass("com.a.Concrete", emptyList(), emptySet(), emptySet())

            val pkg = Package("com.a", listOf(abstractClass, iface, concrete))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // 2 abstract/interface out of 3 total → A = 2/3
            success.packageMetrics["com.a"]!!.abstractness shouldBe (2.0 / 3.0)
        }

        test("distance from main sequence is absolute value of abstractness plus instability minus 1") {
            val dep = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package A: A=0.0 (concrete), I=1.0 (only outgoing) → D = |0 + 1 - 1| = 0.0
            success.packageMetrics["com.a"]!!.distance shouldBe 0.0

            // Package B: A=0.0 (concrete), I=0.0 (only incoming) → D = |0 + 0 - 1| = 1.0
            success.packageMetrics["com.b"]!!.distance shouldBe 1.0
        }

        test("distance is NaN when instability is NaN") {
            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkg = Package("com.a", listOf(classA))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packageMetrics["com.a"]!!.distance.isNaN() shouldBe true
        }
    }
})
