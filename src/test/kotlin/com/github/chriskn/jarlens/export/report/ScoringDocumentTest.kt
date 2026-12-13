package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The scoring document: every input of the four health scores with its points and bands, and the grades. */
class ScoringDocumentTest : FunSpec({

    val result = anAnalysisResult(
        packages = listOf(
            aPackage("a", listOf(aClass("a.One", listOf(aMethod("m", cyclomaticComplexity = 30)))))
        )
    )
    val document = ScoringDocument.json(result)

    fun JsonObject.array(key: String) = getValue(key).jsonArray.map { it.jsonObject }

    test("the four scores and the overall score are the ones of the health calculator") {
        val health = result.health
        val components = document.array("components")

        components.map { it.getValue("id").jsonPrimitive.content } shouldContainExactly listOf(
            "couplingHealth", "complexityHealth", "cohesionHealth", "designQualityHealth"
        )
        components.map { it.getValue("score").jsonPrimitive.int } shouldContainExactly listOf(
            health.couplingHealth, health.complexityHealth, health.cohesionHealth, health.designQualityHealth
        )
        document.getValue("overall").jsonObject.getValue("score").jsonPrimitive.int shouldBe health.overallHealth
    }

    test("the points of a component are the points of its inputs, each with the band that matched") {
        document.array("components").forEach { component ->
            val inputs = component.array("inputs")
            inputs.sumOf { it.getValue("points").jsonPrimitive.int } shouldBe
                component.getValue("score").jsonPrimitive.int
            inputs.sumOf { it.getValue("maxPoints").jsonPrimitive.int } shouldBe
                component.getValue("maxPoints").jsonPrimitive.int
            inputs.forEach { input ->
                val bands = input.array("bands")
                bands[input.getValue("matched").jsonPrimitive.int].getValue("points").jsonPrimitive.int shouldBe
                    input.getValue("points").jsonPrimitive.int
            }
        }
    }

    test("the bands are written as the rules of the thresholds") {
        val inputs = document.array("components").flatMap { it.array("inputs") }.associateBy {
            it.getValue("id").jsonPrimitive.content
        }

        inputs.getValue("jarAvgCbo").array("bands").map {
            it.getValue("rule").jsonPrimitive.content to it.getValue("points").jsonPrimitive.int
        } shouldContainExactly listOf("< 5" to 30, "< 10" to 25, "< 15" to 15, "otherwise" to 5)
        inputs.getValue("jarAvgInstability").array("bands").first().getValue("rule").jsonPrimitive.content shouldBe
            "not defined"
    }

    test("the grade bands and the grades come from the classification rules") {
        document.array("gradeBands").map {
            it.getValue("rule").jsonPrimitive.content to it.getValue("label").jsonPrimitive.content
        } shouldContainExactly listOf(
            ">= 90" to "Excellent", ">= 70" to "Good", ">= 50" to "Acceptable", "otherwise" to "Poor"
        )
        val overall = document.getValue("overall").jsonObject
        overall.getValue("grade").jsonPrimitive.content shouldBe
            result.thresholds.evaluate("overallHealth", result.health.overallHealth.toDouble()).classification
    }
})
