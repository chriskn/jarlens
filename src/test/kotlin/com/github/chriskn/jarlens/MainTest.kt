package com.github.chriskn.jarlens

import com.github.ajalt.clikt.testing.test
import com.github.chriskn.jarlens.cli.AnalyzeCommand
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldMatch

class MainTest : FunSpec({

    context("Main entry point") {
        test("AnalyzeCommand can be invoked via main function") {
            // The main() function just delegates to AnalyzeCommand().main(args)
            // We verify this by testing AnalyzeCommand directly with the Clikt test utility
            val result = AnalyzeCommand().test("--help")

            result.statusCode shouldBe 0
            result.output shouldContain "jarlens"
        }

        test("AnalyzeCommand version works through main") {
            val result = AnalyzeCommand().test("--version")

            result.statusCode shouldBe 0
            result.output shouldMatch Regex(".*\\d+\\.\\d+\\.\\d+.*", RegexOption.DOT_MATCHES_ALL)
        }
    }
})
