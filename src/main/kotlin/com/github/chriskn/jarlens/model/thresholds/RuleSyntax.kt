package com.github.chriskn.jarlens.model.thresholds

/** A rule text that does not follow the syntax of [RuleSyntax]; the message says which text and why. */
class RuleSyntaxException(message: String) : IllegalArgumentException(message)

/**
 * The text form of conditions and step rules, as the threshold config writes them.
 *
 * A **condition** is one of `> 50`, `>= 50`, `< 1.5`, `<= 1.5`, `between 1.5 and 4.0` (both ends included),
 * `equals 3` or `else`. A **step** is a condition and an outcome: `"> 50: HIGH"`, `"else: LOW"`. A **step rule** is a
 * list of steps, checked in order, and may hold the step `"missing: NONE"` for values that are N/A.
 * Numbers are written with a dot.
 */
object RuleSyntax {
    private const val MISSING = "missing"

    fun parseCondition(text: String): Condition {
        val trimmed = text.trim()
        return when {
            trimmed == "else" -> Condition.Else
            trimmed.startsWith(">=") -> Condition.GreaterOrEqual(number(trimmed.removePrefix(">="), text))
            trimmed.startsWith("<=") -> Condition.LessOrEqual(number(trimmed.removePrefix("<="), text))
            trimmed.startsWith(">") -> Condition.GreaterThan(number(trimmed.removePrefix(">"), text))
            trimmed.startsWith("<") -> Condition.LessThan(number(trimmed.removePrefix("<"), text))
            trimmed.startsWith("equals ") -> Condition.Equals(number(trimmed.removePrefix("equals "), text))
            trimmed.startsWith("between ") -> between(trimmed.removePrefix("between "), text)
            else -> throw RuleSyntaxException(
                "Unknown condition '$text': use >, >=, <, <=, 'between A and B', 'equals N' or 'else'"
            )
        }
    }

    /** Parses [steps] into a rule; [outcome] turns the text after the colon into a value or fails with a message. */
    fun <T> parseRule(steps: List<String>, outcome: (String) -> T): StepRule<T> {
        var missing: T? = null
        val parsed = mutableListOf<Step<T>>()
        steps.forEach { text ->
            val colon = text.lastIndexOf(':')
            if (colon < 0) throw RuleSyntaxException("Malformed rule '$text': expected '<condition>: <outcome>'")
            val left = text.substring(0, colon).trim()
            val value = outcome(text.substring(colon + 1).trim())
            if (left == MISSING) missing = value else parsed.add(Step(parseCondition(left), value))
        }
        return StepRule(parsed, missing)
    }

    fun parseColor(text: String): ThresholdColor =
        enumOutcome(text, ThresholdColor.entries, "color")

    fun parseSeverity(text: String): ThresholdSeverity =
        enumOutcome(text, ThresholdSeverity.entries, "severity")

    fun parsePoints(text: String): Int =
        text.toIntOrNull() ?: throw RuleSyntaxException("Unknown health points '$text': expected a whole number")

    fun parseLabel(text: String): String =
        text.ifBlank { throw RuleSyntaxException("A classification must not be empty") }

    private fun <E : Enum<E>> enumOutcome(text: String, values: List<E>, what: String): E =
        values.firstOrNull { it.name == text }
            ?: throw RuleSyntaxException("Unknown $what '$text': use ${values.joinToString { it.name }}")

    private fun between(rest: String, whole: String): Condition {
        val parts = rest.split(" and ")
        if (parts.size != 2) throw RuleSyntaxException("Malformed condition '$whole': expected 'between A and B'")
        val from = number(parts[0], whole)
        val to = number(parts[1], whole)
        if (from > to) throw RuleSyntaxException("Malformed condition '$whole': $from is above $to")
        return Condition.Between(from, to)
    }

    private fun number(text: String, whole: String): Double =
        text.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: throw RuleSyntaxException("Malformed condition '$whole': '${text.trim()}' is not a number")
}
