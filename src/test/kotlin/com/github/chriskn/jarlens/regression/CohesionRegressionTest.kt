package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.testdata.lackOfCohesionOfMethods4
import com.github.chriskn.jarlens.testdata.tightClassCohesion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Regression tests for cohesion metrics, based on Java fixtures in src/test/java/fixtures/cohesion.
 */
class CohesionRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/cohesion")

    context("B9: LCOM4 links methods that call each other") {
        test("a method that reads state through a getter belongs to the getter's component") {
            result.classNamed("fixtures.cohesion.Getter").lackOfCohesionOfMethods4 shouldBe 1
        }

        test("unrelated field groups still form separate components") {
            result.classNamed("fixtures.cohesion.TwoGroups").lackOfCohesionOfMethods4 shouldBe 2
        }

        test("the generated equals, hashCode and toString of a record read its components and link them") {
            result.classNamed("fixtures.cohesion.Range").lackOfCohesionOfMethods4 shouldBe 1
        }
    }

    context("cohesion is measured on instance fields and is N/A without them") {
        test("TCC of a class without instance fields is N/A") {
            result.classNamed("fixtures.cohesion.StaticUtil").tightClassCohesion.shouldBeNaN()
        }

        test("static fields do not connect methods") {
            val counter = result.classNamed("fixtures.cohesion.StaticCounter")
            counter.lackOfCohesionOfMethods4 shouldBe 2
            counter.tightClassCohesion shouldBe 0.0
        }

        test("classes.json is valid JSON and writes null for N/A TCC") {
            val util = ReportJson.table(result, "classes")
                .single { it.getValue("class").jsonPrimitive.content == "fixtures.cohesion.StaticUtil" }
            util.getValue("tcc") shouldBe JsonNull
        }
    }
})
