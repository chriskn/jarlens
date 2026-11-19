package com.jarlens.architecture

import com.tngtech.archunit.library.freeze.ViolationLineMatcher

/**
 * Compares frozen violations like ArchUnit's default matcher (line numbers and the numbers of anonymous classes and
 * lambdas do not count) and also ignores the parameter lists of methods and constructors. A known violation stays
 * known when a refactoring changes a signature but keeps the dependency: the same member of the same class still uses
 * the same member of another package. Configured in `archunit.properties` (`freeze.lineMatcher`);
 * `tools/frozen_violations.py --since` compares the same way.
 */
class SignatureIgnoringLineMatcher : ViolationLineMatcher {
    override fun matches(lineFromFirstViolation: String, lineFromSecondViolation: String): Boolean =
        normalized(lineFromFirstViolation) == normalized(lineFromSecondViolation)

    internal companion object {
        private val PARENTHESES = Regex("""\([^()]*\)""")
        private val GENERATED_NUMBER = Regex("""\$\d+""")

        fun normalized(line: String): String = line.replace(PARENTHESES, "()").replace(GENERATED_NUMBER, "\\$0")
    }
}
