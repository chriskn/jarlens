package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * Regression tests for cycle reporting, based on Java fixtures in src/test/java/fixtures/cycles.
 */
class CycleRegressionTest : FunSpec({

    context("B3: cycle paths are closed by their own first node") {
        // zeta is written first, so detection starts at zeta and the path must be rotated to alpha
        val result = FixtureJar.analyze("fixtures/cycles/zeta", "fixtures/cycles/alpha")

        test("package cycle") {
            result.cycles shouldBe listOf(
                listOf("fixtures.cycles.alpha", "fixtures.cycles.zeta", "fixtures.cycles.alpha")
            )
        }

        test("class cycle") {
            result.classCycles shouldBe listOf(
                listOf("fixtures.cycles.alpha.A", "fixtures.cycles.zeta.Z", "fixtures.cycles.alpha.A")
            )
        }
    }

    context("B2: cycle detection is complete and independent of JAR entry order") {
        val p1 = "fixtures.cycles.p1"
        val p2 = "fixtures.cycles.p2"
        val p3 = "fixtures.cycles.p3"
        val expected = listOf(listOf(p1, p2, p3, p1), listOf(p1, p3, p1))

        test("both package cycles are reported") {
            val result = FixtureJar.analyze("fixtures/cycles/p1", "fixtures/cycles/p2", "fixtures/cycles/p3")
            result.cycles shouldContainExactlyInAnyOrder expected
        }

        test("reverse JAR entry order gives the same cycles") {
            val result = FixtureJar.analyze("fixtures/cycles/p3", "fixtures/cycles/p2", "fixtures/cycles/p1")
            result.cycles shouldContainExactlyInAnyOrder expected
        }
    }

    context("B15: cycle membership counts each cycle once per node") {
        // One cycle: alpha -> zeta -> alpha (classes alpha.A -> zeta.Z -> alpha.A)
        val result = FixtureJar.analyze("fixtures/cycles/zeta", "fixtures/cycles/alpha")

        test("classes.json and packages.json count the first node of a cycle once") {
            val packages = ReportJson.table(result, "packages")
            cycleCountOf(packages, "package", "fixtures.cycles.alpha") shouldBe 1
            cycleCountOf(packages, "package", "fixtures.cycles.zeta") shouldBe 1

            val classes = ReportJson.table(result, "classes")
            cycleCountOf(classes, "class", "fixtures.cycles.alpha.A") shouldBe 1
            cycleCountOf(classes, "class", "fixtures.cycles.zeta.Z") shouldBe 1
        }
    }
})

private fun cycleCountOf(items: List<JsonObject>, key: String, name: String): Int =
    items.single { it.getValue(key).jsonPrimitive.content == name }.getValue("cycles").jsonPrimitive.int
