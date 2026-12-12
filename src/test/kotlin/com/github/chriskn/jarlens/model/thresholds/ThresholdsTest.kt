package com.github.chriskn.jarlens.model.thresholds

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ThresholdsTest : FunSpec({

    context("every condition at and around its boundary") {
        val cases = listOf(
            Triple(Condition.GreaterThan(5.0), listOf(5.1, 6.0), listOf(5.0, 4.9)),
            Triple(Condition.GreaterOrEqual(5.0), listOf(5.0, 6.0), listOf(4.9)),
            Triple(Condition.LessThan(5.0), listOf(4.9, -1.0), listOf(5.0, 5.1)),
            Triple(Condition.LessOrEqual(5.0), listOf(5.0, 4.9), listOf(5.1)),
            Triple(Condition.Between(1.5, 4.0), listOf(1.5, 2.0, 4.0), listOf(1.49, 4.01)),
            Triple(Condition.Equals(3.0), listOf(3.0), listOf(2.99, 3.01)),
            Triple(Condition.Else, listOf(-1.0, 0.0, 1e9), emptyList())
        )
        cases.forEach { (condition, holds, fails) ->
            test(condition.toString()) {
                holds.forEach { condition.test(it) shouldBe true }
                fails.forEach { condition.test(it) shouldBe false }
            }
        }
    }

    context("a step rule") {
        val rule = StepRule(
            listOf(
                Step(Condition.GreaterThan(50.0), ThresholdColor.HIGH),
                Step(Condition.GreaterThan(20.0), ThresholdColor.MEDIUM),
                Step(Condition.Else, ThresholdColor.LOW)
            )
        )

        test("the first step that holds wins") {
            rule.evaluate(51.0) shouldBe ThresholdColor.HIGH
            rule.evaluate(50.0) shouldBe ThresholdColor.MEDIUM
            rule.evaluate(20.0) shouldBe ThresholdColor.LOW
        }

        test("a value no step holds for gets no outcome") {
            StepRule(listOf(Step(Condition.GreaterThan(5.0), "big"))).evaluate(1.0) shouldBe null
        }

        test("a value that is not a number gets the missing outcome, or none") {
            StepRule(rule.steps, missing = ThresholdColor.NONE).evaluate(Double.NaN) shouldBe ThresholdColor.NONE
            rule.evaluate(Double.NaN) shouldBe null
        }

        test("the band of a value is the place of its outcome in the outcomes, the missing one first") {
            val withMissing = StepRule(rule.steps, missing = ThresholdColor.NONE)

            withMissing.outcomes() shouldBe listOf(
                ThresholdColor.NONE, ThresholdColor.HIGH, ThresholdColor.MEDIUM, ThresholdColor.LOW
            )
            listOf(Double.NaN, 51.0, 50.0, 20.0).map { withMissing.bandOf(it) } shouldBe listOf(0, 1, 2, 3)
            listOf(51.0, 50.0, 20.0).map { rule.bandOf(it) } shouldBe listOf(0, 1, 2)
            rule.bandOf(Double.NaN) shouldBe null
            StepRule(listOf(Step(Condition.GreaterThan(5.0), "big"))).bandOf(1.0) shouldBe null
        }
    }

    context("a threshold") {
        val wmc = Threshold(
            colors = StepRule(
                listOf(
                    Step(Condition.GreaterThan(50.0), ThresholdColor.HIGH),
                    Step(Condition.GreaterThan(20.0), ThresholdColor.MEDIUM),
                    Step(Condition.Else, ThresholdColor.LOW)
                )
            ),
            acceptable = Condition.LessOrEqual(50.0),
            severity = StepRule(
                listOf(
                    Step(Condition.GreaterOrEqual(100.0), ThresholdSeverity.HIGH),
                    Step(Condition.GreaterOrEqual(75.0), ThresholdSeverity.MEDIUM),
                    Step(Condition.Else, ThresholdSeverity.LOW)
                )
            )
        )

        test("a value in the acceptable range has no severity") {
            wmc.evaluate(50.0) shouldBe ThresholdResult(ThresholdColor.MEDIUM, true, null, null, null)
        }

        test("a value outside the range is a violation with the severity of its band") {
            wmc.evaluate(51.0).severity shouldBe ThresholdSeverity.LOW
            wmc.evaluate(75.0).severity shouldBe ThresholdSeverity.MEDIUM
            wmc.evaluate(100.0).severity shouldBe ThresholdSeverity.HIGH
            wmc.evaluate(51.0).acceptable shouldBe false
        }

        test("a value that is not a number is acceptable: there is nothing to judge") {
            wmc.evaluate(Double.NaN) shouldBe ThresholdResult(ThresholdColor.NONE, true, null, null, null)
        }

        test("a metric without parts is not judged") {
            Threshold().evaluate(7.0) shouldBe ThresholdResult(ThresholdColor.NONE, true, null, null, null)
        }

        test("health points and a classification follow the value") {
            val accessorRatio = Threshold(
                healthPoints = StepRule(listOf(Step(Condition.Else, 5))),
                classification = StepRule(listOf(Step(Condition.GreaterOrEqual(0.5), "DATA_HOLDER")))
            )

            accessorRatio.evaluate(0.5) shouldBe ThresholdResult(ThresholdColor.NONE, true, null, 5, "DATA_HOLDER")
            accessorRatio.evaluate(0.49).classification shouldBe null
        }

        test("a severity is only asked for when the value is a violation") {
            val onlySeverity = Threshold(severity = StepRule(listOf(Step(Condition.Else, ThresholdSeverity.CRITICAL))))

            onlySeverity.evaluate(1.0).severity shouldBe null
            onlySeverity.copy(acceptable = Condition.LessThan(0.0)).evaluate(1.0).severity shouldBe
                ThresholdSeverity.CRITICAL
        }
    }

    test("the limit of a condition is the number it compares with, the lower end of a range, and none for else") {
        Condition.GreaterThan(5.0).limit shouldBe 5.0
        Condition.LessOrEqual(2.0).limit shouldBe 2.0
        Condition.Between(1.5, 4.0).limit shouldBe 1.5
        Condition.Equals(3.0).limit shouldBe 3.0
        Condition.Else.limit.isNaN() shouldBe true
    }
})
