package com.github.chriskn.jarlens.export.report

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlin.random.Random
import kotlin.system.measureTimeMillis

private const val HIBERNATE_NODES = 390
private const val HIBERNATE_EDGES = 6_681
private const val PASS_MARK_MILLIS = 3_000L

class LayeredLayoutTest : FunSpec({

    fun layout(ids: List<String>, vararg edges: Pair<String, String>) = LayeredLayout.layout(ids, edges.toList())

    fun overlaps(result: LayeredLayout.Result): Boolean {
        val points = result.positions.values.toList()
        return points.indices.any { i ->
            points.indices.any { j ->
                i < j &&
                    kotlin.math.abs(points[i].x - points[j].x) < LayeredLayout.NODE_WIDTH &&
                    kotlin.math.abs(points[i].y - points[j].y) < LayeredLayout.NODE_HEIGHT
            }
        }
    }

    test("what depends on another stands above it") {
        val result = layout(listOf("a", "b", "c"), "a" to "b", "b" to "c")

        result.positions.getValue("a").y shouldBeLessThan result.positions.getValue("b").y
        result.positions.getValue("b").y shouldBeLessThan result.positions.getValue("c").y
    }

    test("a cycle is laid out too, all nodes apart") {
        val result = layout(listOf("a", "b", "c"), "a" to "b", "b" to "c", "c" to "a")

        result.positions.size shouldBe 3
        overlaps(result) shouldBe false
        result.positions.getValue("a").y shouldBeLessThan result.positions.getValue("c").y
    }

    test("a self loop and an edge to an unknown node are ignored") {
        val result = layout(listOf("a", "b"), "a" to "a", "a" to "zzz", "a" to "b")

        result.positions.getValue("a").y shouldBeLessThan result.positions.getValue("b").y
    }

    test("a wide layer is folded into rows") {
        val ids = (1..100).map { "n$it" }
        val result = layout(ids)

        overlaps(result) shouldBe false
        result.width shouldBeLessThan 100 * LayeredLayout.NODE_WIDTH
        result.height shouldBeGreaterThan LayeredLayout.NODE_HEIGHT * 3
    }

    test("the picture is centred and its size holds every node") {
        val result = layout(listOf("a", "b", "c"), "a" to "b", "a" to "c")

        result.positions.values.forEach {
            (kotlin.math.abs(it.x) + LayeredLayout.NODE_WIDTH / 2) shouldBeLessThan result.width / 2 + 0.001
            (kotlin.math.abs(it.y) + LayeredLayout.NODE_HEIGHT / 2) shouldBeLessThan result.height / 2 + 0.001
        }
    }

    test("an empty level has an empty picture") {
        layout(emptyList()).width shouldBe 0.0
    }

    test("the same level gives the same picture") {
        val ids = (1..40).map { "n$it" }
        val random = Random(7)
        val edges = (1..120).map { ids[random.nextInt(40)] to ids[random.nextInt(40)] }
        val first = LayeredLayout.layout(ids, edges)
        val second = LayeredLayout.layout(ids, edges)

        ids.forEach {
            first.positions.getValue(it).x shouldBe second.positions.getValue(it).x
            first.positions.getValue(it).y shouldBe second.positions.getValue(it).y
        }
    }

    test("the size of the hibernate-core package graph is laid out under the pass mark of D4") {
        val ids = (1..HIBERNATE_NODES).map { "p$it" }
        val random = Random(1)
        val edges = (1..HIBERNATE_EDGES).map { ids[random.nextInt(ids.size)] to ids[random.nextInt(ids.size)] }
        var result: LayeredLayout.Result? = null

        val millis = measureTimeMillis { result = LayeredLayout.layout(ids, edges) }

        millis shouldBeLessThan PASS_MARK_MILLIS
        overlaps(result!!) shouldBe false
    }
})
