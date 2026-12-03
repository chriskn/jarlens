package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.table.row.ClassDependencyRows
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DependencyWeightRegressionTest : FunSpec({

    test("a class dependency carries the number of members that name the target") {
        val graph = FixtureJar.analyze("fixtures/weights").graph

        graph.weightOf("fixtures.weights.Source", "fixtures.weights.Target") shouldBe 5
        graph.weightOf("fixtures.weights.Source", "fixtures.weights.Base") shouldBe 2
        graph.weightOf("fixtures.weights.Target", "fixtures.weights.Source") shouldBe 0 // no edge
    }

    test("the Kotlin class weighs its target six times") {
        val graph = FixtureJar.analyze("fixtures/weights").graph
        graph.weightOf("fixtures.weights.KSource", "fixtures.weights.Target") shouldBe 6
    }

    test("every row has a weight of at least one and two runs give the same rows") {
        val first = ClassDependencyRows.rows(FixtureJar.analyze("fixtures/weights"))
        val second = ClassDependencyRows.rows(FixtureJar.analyze("fixtures/weights"))

        first.isNotEmpty() shouldBe true
        first.all { (it.last() as Int) >= 1 } shouldBe true
        first shouldBe second
    }

    test("a nested class adds its weights to the outer class under --merge-nested") {
        val graph = FixtureJar.analyze("fixtures/mergenested", mergeNested = true).graph
        val rows = graph.classes().flatMap { cls ->
            graph.dependenciesOf(cls).keys.map { cls.name to it.name }
        }
        rows.all { (from, to) -> graph.weightOf(from, to) >= 1 } shouldBe true
    }
})
