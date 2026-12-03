package com.github.chriskn.jarlens.model.thresholds

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class RuleSyntaxTest : FunSpec({

    context("conditions") {
        mapOf(
            "> 50" to Condition.GreaterThan(50.0),
            ">= 0.5" to Condition.GreaterOrEqual(0.5),
            "< 1.5" to Condition.LessThan(1.5),
            "<= 1.5" to Condition.LessOrEqual(1.5),
            "<=1.5" to Condition.LessOrEqual(1.5),
            "between 1.5 and 4.0" to Condition.Between(1.5, 4.0),
            "equals 3" to Condition.Equals(3.0),
            "else" to Condition.Else,
            "  else  " to Condition.Else,
            "> -2" to Condition.GreaterThan(-2.0)
        ).forEach { (text, expected) ->
            test("'$text'") { RuleSyntax.parseCondition(text) shouldBe expected }
        }

        mapOf(
            "!= 3" to "Unknown condition",
            "> many" to "'many' is not a number",
            "> NaN" to "is not a number",
            "between 1 and" to "expected 'between A and B'",
            "between 1 to 2" to "expected 'between A and B'",
            "between 4 and 1" to "is above",
            "equals x" to "is not a number",
            "" to "Unknown condition"
        ).forEach { (text, message) ->
            test("'$text' is refused") {
                shouldThrow<RuleSyntaxException> { RuleSyntax.parseCondition(text) }.message shouldContain message
            }
        }
    }

    context("step rules") {
        test("steps keep their order and the missing step sets the outcome for N/A") {
            val rule = RuleSyntax.parseRule(
                listOf("> 50: HIGH", "> 20: MEDIUM", "else: LOW", "missing: NONE"),
                RuleSyntax::parseColor
            )

            rule.steps.map { it.outcome } shouldBe
                listOf(ThresholdColor.HIGH, ThresholdColor.MEDIUM, ThresholdColor.LOW)
            rule.missing shouldBe ThresholdColor.NONE
            rule.evaluate(30.0) shouldBe ThresholdColor.MEDIUM
        }

        test("every kind of outcome") {
            RuleSyntax.parseRule(listOf("else: CRITICAL"), RuleSyntax::parseSeverity).evaluate(1.0) shouldBe
                ThresholdSeverity.CRITICAL
            RuleSyntax.parseRule(listOf(">= 1: 25"), RuleSyntax::parsePoints).evaluate(2.0) shouldBe 25
            RuleSyntax.parseRule(listOf(">= 90: Excellent"), RuleSyntax::parseLabel).evaluate(95.0) shouldBe "Excellent"
        }

        test("a rule without a colon is refused with its text") {
            shouldThrow<RuleSyntaxException> { RuleSyntax.parseRule(listOf("> 50 HIGH"), RuleSyntax::parseColor) }
                .message shouldContain "Malformed rule '> 50 HIGH'"
        }

        test("an unknown color, severity or points value names the choices") {
            shouldThrow<RuleSyntaxException> { RuleSyntax.parseColor("RED") }.message shouldContain
                "NONE, LOW, MEDIUM, HIGH"
            shouldThrow<RuleSyntaxException> { RuleSyntax.parseSeverity("BAD") }.message shouldContain "CRITICAL"
            shouldThrow<RuleSyntaxException> { RuleSyntax.parsePoints("ten") }.message shouldContain "whole number"
            shouldThrow<RuleSyntaxException> { RuleSyntax.parseLabel(" ") }.message shouldContain "must not be empty"
        }
    }
})
