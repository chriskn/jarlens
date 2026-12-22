package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.atfdClasses
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.incomingOf
import com.github.chriskn.jarlens.testdata.outgoingOf
import com.github.chriskn.jarlens.testdata.packageMetrics
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "fixtures.mergenested"

private fun analyze(mergeNested: Boolean): AnalysisResult.Success = FixtureJar.analyze(
    "fixtures/mergenested/app",
    "fixtures/mergenested/model",
    "fixtures/mergenested/other",
    mergeNested = mergeNested
)

private fun AnalysisResult.Success.efferent(cls: String) =
    outgoingOf(classNamed("$P.$cls")).mapTo(sortedSetOf()) { it.to.removePrefix("$P.") }

private fun AnalysisResult.Success.afferent(cls: String) =
    incomingOf(classNamed("$P.$cls")).mapTo(sortedSetOf()) { it.from.removePrefix("$P.") }

/**
 * `--merge-nested` folds a nested class into its top-level class together with its metrics, including the edges
 * pointing to it. Reader has no nested classes itself; Host is merged. Both refer only to Owner.Part.
 */
class MergeNestedRegressionTest : FunSpec({

    context("without --merge-nested") {
        val result = analyze(mergeNested = false)

        test("the readers depend on the nested class") {
            result.efferent("app.Reader") shouldBe sortedSetOf("model.Owner\$Part")
            result.afferent("model.Owner\$Part") shouldBe sortedSetOf("app.Reader", "model.Owner", "other.Host\$Inner")
        }
    }

    context("with --merge-nested") {
        val result = analyze(mergeNested = true)

        test("the nested class is not a class of its own; it is part of its top-level class") {
            result.packages.flatMap { it.classes }.map { it.name.removePrefix("$P.") }.toSet() shouldBe
                setOf("app.Reader", "model.Owner", "other.Host")
        }

        test("a reader without nested classes keeps its edge, now to the top-level class") {
            result.efferent("app.Reader") shouldBe sortedSetOf("model.Owner")
        }

        test("a merged reader has the same edge") {
            result.efferent("other.Host") shouldBe sortedSetOf("model.Owner")
        }

        test("the top-level class has both readers as afferent classes") {
            result.afferent("model.Owner") shouldBe sortedSetOf("app.Reader", "other.Host")
            result.valuesOf(result.classNamed("$P.model.Owner")).int(MetricMetadata.AFFERENT_COUPLING_CLASS) shouldBe 2
        }

        test("package coupling follows: app and other each depend on model") {
            result.packageMetrics.getValue("$P.app").efferentCoupling shouldBe 1
            result.packageMetrics.getValue("$P.other").efferentCoupling shouldBe 1
            result.packageMetrics.getValue("$P.model").afferentCoupling shouldBe 2
        }

        test("foreign data and calls of the reader point to the top-level class") {
            val reader = result.classNamed("$P.app.Reader")
            val read = reader.methods.single { it.name == "read" }

            read.foreignDataAccesses.map { it.owner } shouldBe listOf("$P.model.Owner")
            read.outgoingCalls.map { it.toClass }.toSet() shouldBe setOf("$P.model.Owner")
            reader.atfdClasses shouldBe 1
        }
    }

    context("with --merge-nested, a superclass that is a nested class (Child extends Outer.Base)") {
        val result = FixtureJar.analyze("fixtures/mergenested/inherited", mergeNested = true)

        test("a call of a method inherited from it reaches the top-level class") {
            val call = result.classNamed("$P.inherited.Caller").methods.single { it.name == "call" }

            call.outgoingCalls.map { it.toClass } shouldBe listOf("$P.inherited.Outer")
        }

        test("the DIT of the subclass still counts it") {
            result.classNamed("$P.inherited.Child").depthOfInheritance shouldBe 2
        }

        test("the subclass is a child of the top-level class") {
            result.classNamed("$P.inherited.Outer").numberOfChildren shouldBe 1
        }
    }
})
